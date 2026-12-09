package com.zeus.v2

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.Parcelable
import android.util.Log
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shizuku UserService. This class runs under the Shizuku shell/root identity,
 * not the app UID. Hidden AudioPolicy APIs are accessed reflectively here so
 * the normal application process does not need hidden-API exemptions.
 *
 * The mix is UID-scoped and LOOP_BACK-only. No RENDER flag is ever added.
 */
class ZeusAudioPolicyUserService(private val context: Context) : Binder() {
    companion object {
        private const val TAG = "ZeusPolicyUserSvc"
        private const val DESCRIPTOR = "com.zeus.v2.IAudioPolicyLoopback"
        private const val TRANSACTION_START = IBinder.FIRST_CALL_TRANSACTION + 40
        private const val TRANSACTION_STOP = IBinder.FIRST_CALL_TRANSACTION + 41
        private const val TRANSACTION_DESTROY = 16777115
        private const val ROUTE_FLAG_LOOP_BACK = 2
        private const val FRAMES_PER_READ = 960
    }

    @Volatile private var audioManager: AudioManager? = null
    @Volatile private var audioPolicy: Any? = null
    @Volatile private var audioMix: Any? = null
    @Volatile private var audioRecord: AudioRecord? = null
    @Volatile private var pipeWriter: ParcelFileDescriptor? = null
    @Volatile private var captureThread: Thread? = null
    private val running = AtomicBoolean(false)

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        if (code == TRANSACTION_START) {
            data.enforceInterface(DESCRIPTOR)
            val packageName = data.readString() ?: throw IllegalArgumentException("Missing source package")
            val sampleRate = data.readInt()
            try {
                val readEnd = startCapture(packageName, sampleRate)
                reply?.writeNoException()
                readEnd.writeToParcel(reply!!, Parcelable.PARCELABLE_WRITE_RETURN_VALUE)
                return true
            } catch (t: Throwable) {
                Log.e(TAG, "AudioPolicy loopback start failed", t)
                reply?.writeException(t as? Exception ?: RuntimeException(t))
                return true
            }
        }
        if (code == TRANSACTION_STOP) {
            data.enforceInterface(DESCRIPTOR)
            stopCapture()
            reply?.writeNoException()
            return true
        }
        if (code == TRANSACTION_DESTROY) {
            stopCapture()
            Thread {
                try { Thread.sleep(80) } catch (_: InterruptedException) {}
                System.exit(0)
            }.start()
            reply?.writeNoException()
            return true
        }
        return super.onTransact(code, data, reply, flags)
    }

    @Synchronized
    private fun startCapture(packageName: String, sampleRate: Int): ParcelFileDescriptor {
        stopCapture()
        require(sampleRate in 44100..96000) { "Unsupported sample rate: $sampleRate" }

        val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
        val sourceUid = appInfo.uid
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()

        val ruleClass = Class.forName("android.media.audiopolicy.AudioMixingRule")
        val ruleBuilderClass = Class.forName("android.media.audiopolicy.AudioMixingRule\$Builder")
        val ruleBuilder = ruleBuilderClass.getDeclaredConstructor().newInstance()
        val uidRule = ruleClass.getField("RULE_MATCH_UID").getInt(null)
        // UID rules use addMixRule(rule, property), with an Integer UID.
        ruleBuilderClass.getMethod(
            "addMixRule",
            Int::class.javaPrimitiveType,
            Any::class.java
        ).invoke(ruleBuilder, uidRule, Integer.valueOf(sourceUid))
        val rule = ruleBuilderClass.getMethod("build").invoke(ruleBuilder)

        val mixClass = Class.forName("android.media.audiopolicy.AudioMix")
        val mixBuilderClass = Class.forName("android.media.audiopolicy.AudioMix\$Builder")
        val mixBuilder = mixBuilderClass.getConstructor(ruleClass).newInstance(rule)
        mixBuilderClass.getMethod("setFormat", AudioFormat::class.java).invoke(mixBuilder, format)
        mixBuilderClass.getMethod("setRouteFlags", Int::class.javaPrimitiveType)
            .invoke(mixBuilder, ROUTE_FLAG_LOOP_BACK)
        val mix = mixBuilderClass.getMethod("build").invoke(mixBuilder)

        val policyClass = Class.forName("android.media.audiopolicy.AudioPolicy")
        val policyBuilderClass = Class.forName("android.media.audiopolicy.AudioPolicy\$Builder")
        val policyBuilder = policyBuilderClass.getConstructor(Context::class.java).newInstance(context)
        policyBuilderClass.getMethod("addMix", mixClass).invoke(policyBuilder, mix)
        val policy = policyBuilderClass.getMethod("build").invoke(policyBuilder)

        val register = AudioManager::class.java.getMethod("registerAudioPolicy", policyClass)
        val registration = register.invoke(manager, policy)
        if (registration == null) {
            throw IllegalStateException("AudioPolicy registration returned null")
        }

        val record = policyClass.getMethod("createAudioRecordSink", mixClass).invoke(policy, mix) as? AudioRecord
            ?: throw IllegalStateException("AudioPolicy did not create an AudioRecord sink")
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw IllegalStateException("Loopback AudioRecord is not initialized")
        }

        val pipe = ParcelFileDescriptor.createPipe()
        try {
            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw IllegalStateException("Loopback recorder did not enter recording state")
            }
            audioManager = manager
            audioPolicy = policy
            audioMix = mix
            audioRecord = record
            pipeWriter = pipe[1]
            running.set(true)
            captureThread = Thread({ pump(record, pipe[1], sampleRate) }, "ZeusPolicyCapture").also {
                it.priority = Thread.MAX_PRIORITY
                it.start()
            }
            Log.i(TAG, "LOOP_BACK-only policy registered for $packageName uid=$sourceUid sr=$sampleRate")
            return pipe[0]
        } catch (t: Throwable) {
            try { record.stop() } catch (_: Throwable) {}
            record.release()
            try { pipe[0].close() } catch (_: Throwable) {}
            try { pipe[1].close() } catch (_: Throwable) {}
            unregister(manager, policy, policyClass)
            throw t
        }
    }

    private fun pump(record: AudioRecord, writerFd: ParcelFileDescriptor, sampleRate: Int) {
        val samples = FloatArray(FRAMES_PER_READ * 2)
        val bytes = ByteArray(samples.size * 4)
        val byteBuffer = ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder())
        try {
            FileOutputStream(writerFd.fileDescriptor).use { output ->
                while (running.get()) {
                    val count = record.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
                    if (count < 0) throw IllegalStateException("AudioRecord.read=$count")
                    if (count == 0) continue
                    byteBuffer.clear()
                    for (i in 0 until count) byteBuffer.putFloat(samples[i])
                    output.write(bytes, 0, count * 4)
                }
            }
        } catch (t: Throwable) {
            if (running.get()) Log.e(TAG, "Loopback pipe stopped unexpectedly", t)
        } finally {
            // If the pipe or AudioRecord dies unexpectedly while the mix is
            // still active, unregister it immediately so Tidal is not stranded
            // on a silent loopback route.
            val failedWhileActive = running.getAndSet(false)
            if (failedWhileActive) {
                Thread({ stopCapture() }, "ZeusPolicyEmergencyUnregister").start()
            }
        }
    }

    @Synchronized
    private fun stopCapture() {
        running.set(false)
        val record = audioRecord
        try { record?.stop() } catch (_: Throwable) {}
        try { captureThread?.join(700) } catch (_: InterruptedException) {}
        try { record?.release() } catch (_: Throwable) {}
        try { pipeWriter?.close() } catch (_: Throwable) {}
        val manager = audioManager
        val policy = audioPolicy
        if (manager != null && policy != null) {
            unregister(manager, policy, policy.javaClass)
        }
        audioRecord = null
        captureThread = null
        pipeWriter = null
        audioPolicy = null
        audioMix = null
        audioManager = null
    }

    private fun unregister(manager: AudioManager, policy: Any, policyClass: Class<*>) {
        try {
            AudioManager::class.java.getMethod("unregisterAudioPolicy", policyClass)
                .invoke(manager, policy)
        } catch (t: Throwable) {
            Log.e(TAG, "CRITICAL: unregisterAudioPolicy failed", t)
        }
    }
}
