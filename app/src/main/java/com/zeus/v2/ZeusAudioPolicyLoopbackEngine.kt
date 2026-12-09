package com.zeus.v2

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.Parcelable
import android.util.Log
import rikka.shizuku.Shizuku
import java.io.FileInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Experimental privileged playback route:
 * Tidal UID -> AudioPolicy LOOP_BACK-only (Shizuku UserService) -> PCM Float pipe
 * -> Zeus DSP -> app-owned AudioTrack.
 *
 * This route intentionally does not request MediaProjection and never sets RENDER.
 */
class ZeusAudioPolicyLoopbackEngine(
    private val context: Context,
    private val audioEngine: AudioEngine,
    private val sampleRate: Int = 48000,
    private val sourcePackage: String = "com.aspiro.tidal"
) {
    companion object {
        private const val TAG = "ZeusPolicyLoopback"
        private const val DESCRIPTOR = "com.zeus.v2.IAudioPolicyLoopback"
        private const val TRANSACTION_START = IBinder.FIRST_CALL_TRANSACTION + 40
        private const val TRANSACTION_STOP = IBinder.FIRST_CALL_TRANSACTION + 41
        private const val FRAMES_PER_BUFFER = 960
        private const val BIND_TIMEOUT_SECONDS = 8L
    }

    @Volatile var running = false
        private set
    @Volatile var capturedSamples = 0L
        private set
    @Volatile var playedSamples = 0L
        private set

    private val stopping = AtomicBoolean(false)
    private val firstAudioLock = Object()
    @Volatile private var hasReceivedAudio = false
    private var remoteBinder: IBinder? = null
    private var userServiceConnection: ServiceConnection? = null
    private var userServiceArgs: Shizuku.UserServiceArgs? = null
    private var pipe: ParcelFileDescriptor? = null
    private var input: FileInputStream? = null
    private var outputTrack: AudioTrack? = null
    private var worker: Thread? = null

    fun start(): Boolean {
        if (running) return true
        if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Shizuku unavailable or permission not granted")
            return false
        }
        val shizukuUid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
        if (shizukuUid != 0 && shizukuUid != 2000) {
            Log.w(TAG, "Unsupported Shizuku identity uid=$shizukuUid")
            return false
        }

        return try {
            val binder = bindUserService() ?: throw IllegalStateException("Shizuku UserService bind timeout")
            remoteBinder = binder

            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .build()
            val minBuffer = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_FLOAT
            )
            if (minBuffer <= 0) throw IllegalStateException("Invalid AudioTrack buffer=$minBuffer")

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE)
                        .build()
                )
                .setAudioFormat(format)
                .setBufferSizeInBytes(maxOf(minBuffer * 2, FRAMES_PER_BUFFER * 2 * 4 * 2))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                throw IllegalStateException("Float AudioTrack initialization failed")
            }
            outputTrack = track

            val sourcePipe = requestCapture(binder)
            pipe = sourcePipe
            input = FileInputStream(sourcePipe.fileDescriptor)

            audioEngine.enablePcmAtmos(sampleRate)
            track.play()
            stopping.set(false)
            hasReceivedAudio = false
            running = true
            worker = Thread({ pump(input!!, track) }, "ZeusPolicyPcmIO").also {
                it.priority = Thread.MAX_PRIORITY
                it.start()
            }
            Log.i(TAG, "Experimental AudioPolicy LOOP_BACK-only route started for $sourcePackage")
            true
        } catch (t: Throwable) {
            Log.e(TAG, "AudioPolicy route unavailable; caller may use PCM capture fallback", t)
            stop()
            false
        }
    }

    private fun bindUserService(): IBinder? {
        val latch = CountDownLatch(1)
        var connected: IBinder? = null
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                connected = service
                latch.countDown()
            }
            override fun onServiceDisconnected(name: ComponentName?) {
                connected = null
                running = false
                Log.e(TAG, "Shizuku AudioPolicy service disconnected")
            }
        }
        val args = Shizuku.UserServiceArgs(
            ComponentName(context, ZeusAudioPolicyUserService::class.java)
        ).daemon(false).version(1).processNameSuffix("zeus_audio_policy").debuggable(true)
        userServiceArgs = args
        userServiceConnection = connection
        Shizuku.bindUserService(args, connection)
        if (!latch.await(BIND_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            runCatching { Shizuku.unbindUserService(args, connection, true) }
            userServiceConnection = null
            userServiceArgs = null
            return null
        }
        return connected
    }

    private fun requestCapture(binder: IBinder): ParcelFileDescriptor {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(DESCRIPTOR)
            data.writeString(sourcePackage)
            data.writeInt(sampleRate)
            val ok = binder.transact(TRANSACTION_START, data, reply, 0)
            if (!ok) throw IllegalStateException("AudioPolicy service rejected START transaction")
            reply.readException()
            return ParcelFileDescriptor.CREATOR.createFromParcel(reply)
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    /** Wait for real PCM frames; a registered but empty policy is not success. */
    fun awaitFirstAudio(timeoutMs: Long = 6000L): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        synchronized(firstAudioLock) {
            while (running && !hasReceivedAudio) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0L) break
                firstAudioLock.wait(remaining)
            }
        }
        return hasReceivedAudio
    }

    private fun pump(source: FileInputStream, track: AudioTrack) {
        val byteCount = FRAMES_PER_BUFFER * 2 * 4
        val bytes = ByteArray(byteCount)
        val inputFloats = FloatArray(FRAMES_PER_BUFFER * 2)
        val outputFloats = FloatArray(FRAMES_PER_BUFFER * 2)
        try {
            while (running && !stopping.get()) {
                var offset = 0
                while (offset < bytes.size && running && !stopping.get()) {
                    val count = source.read(bytes, offset, bytes.size - offset)
                    if (count < 0) return
                    if (count == 0) continue
                    offset += count
                }
                if (offset != bytes.size) break

                val buffer = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.nativeOrder())
                for (i in inputFloats.indices) inputFloats[i] = buffer.float
                audioEngine.processPcmStereo(inputFloats, inputFloats.size)
                capturedSamples += inputFloats.size.toLong()
                if (!hasReceivedAudio) {
                    hasReceivedAudio = true
                    synchronized(firstAudioLock) { firstAudioLock.notifyAll() }
                }

                var remaining = inputFloats.size
                while (remaining > 0 && running && !stopping.get()) {
                    val ready = audioEngine.readProcessedPcm(outputFloats, remaining)
                    if (ready <= 0) {
                        Thread.yield()
                        continue
                    }
                    val written = track.write(outputFloats, 0, ready, AudioTrack.WRITE_BLOCKING)
                    if (written <= 0) throw IllegalStateException("AudioTrack.write=$written")
                    remaining -= written
                    playedSamples += written.toLong()
                }
            }
        } catch (t: Throwable) {
            if (running && !stopping.get()) Log.e(TAG, "PCM loopback stream failed", t)
        } finally {
            val failedWhileActive = running && !stopping.get()
            running = false
            synchronized(firstAudioLock) { firstAudioLock.notifyAll() }
            if (failedWhileActive) {
                // If the app-side pipe/output fails, release the privileged
                // route too; never leave the source redirected into silence.
                Thread({ stop() }, "ZeusPolicyClientEmergencyStop").start()
            }
        }
    }

    fun stop() {
        if (!stopping.compareAndSet(false, true) && !running) return
        running = false
        synchronized(firstAudioLock) { firstAudioLock.notifyAll() }
        val binder = remoteBinder
        if (binder != null) {
            runCatching {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    binder.transact(TRANSACTION_STOP, data, reply, 0)
                    reply.readException()
                } finally {
                    data.recycle()
                    reply.recycle()
                }
            }.onFailure { Log.w(TAG, "Remote policy stop: ${it.message}") }
        }
        try { input?.close() } catch (_: Throwable) {}
        try { pipe?.close() } catch (_: Throwable) {}
        try { worker?.join(700) } catch (_: InterruptedException) {}
        worker = null
        input = null
        pipe = null
        try { outputTrack?.pause() } catch (_: Throwable) {}
        try { outputTrack?.flush() } catch (_: Throwable) {}
        try { outputTrack?.release() } catch (_: Throwable) {}
        outputTrack = null
        audioEngine.disablePcmAtmos()

        val args = userServiceArgs
        val connection = userServiceConnection
        if (args != null) {
            runCatching { Shizuku.unbindUserService(args, connection, true) }
                .onFailure { Log.w(TAG, "Unbind Shizuku service: ${it.message}") }
        }
        remoteBinder = null
        userServiceArgs = null
        userServiceConnection = null
        stopping.set(false)
        Log.i(TAG, "AudioPolicy route OFF captured=$capturedSamples played=$playedSamples")
    }
}
