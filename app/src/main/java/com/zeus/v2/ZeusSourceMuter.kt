package com.zeus.v2

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.audiofx.DynamicsProcessing
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Mutes the original playback of other apps while the PCM route replays it.
 *
 * Finds their audio sessions with "dumpsys audio" and attaches a muted
 * DynamicsProcessing effect to each one. Needs the DUMP permission, granted once:
 *   pm grant com.zeus.v2 android.permission.DUMP
 * Releasing the effects (or the process dying) restores the original sound.
 */
class ZeusSourceMuter(
    private val context: Context,
    private val onStatus: (String) -> Unit
) {
    private val muted = HashMap<Int, DynamicsProcessing>()
    private var executor: ScheduledExecutorService? = null
    private var stopped = false
    private var lastStatus = ""
    private var scanPending = false
    private val audioManager = context.getSystemService(AudioManager::class.java)

    // Scan when playback changes instead of polling constantly.
    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            requestScan()
        }
    }

    private val uidPattern = Regex("""u/pid:(\d+)/\d+""")
    private val usagePattern = Regex("""usage=(USAGE_\w+)""")
    private val sessionPattern = Regex("""sessionId:(\d+)""")
    private val capturedUsages = setOf("USAGE_MEDIA", "USAGE_GAME", "USAGE_UNKNOWN")

    @Synchronized
    fun start() {
        if (executor != null) return
        if (context.checkSelfPermission(Manifest.permission.DUMP) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            report("Zeus activo • falta permiso DUMP para silenciar la original")
            return
        }
        stopped = false
        executor = Executors.newSingleThreadScheduledExecutor().also {
            // Slow safety scan in case a change is not reported.
            it.scheduleWithFixedDelay({ refresh() }, 0, 10, TimeUnit.SECONDS)
        }
        audioManager.registerAudioPlaybackCallback(playbackCallback, Handler(Looper.getMainLooper()))
    }

    @Synchronized
    private fun requestScan() {
        val worker = executor ?: return
        if (scanPending) return
        scanPending = true
        worker.schedule({
            synchronized(this) { scanPending = false }
            refresh()
        }, 200, TimeUnit.MILLISECONDS)
    }

    @Synchronized
    fun stop() {
        stopped = true
        scanPending = false
        audioManager.unregisterAudioPlaybackCallback(playbackCallback)
        executor?.shutdownNow()
        executor = null
        muted.values.forEach { release(it) }
        muted.clear()
    }

    private fun refresh() {
        try {
            val dump = java.lang.ProcessBuilder("/system/bin/dumpsys", "audio")
                .redirectErrorStream(true)
                .start()
            val text = dump.inputStream.bufferedReader().use { it.readText() }
            dump.waitFor()
            apply(findSessions(text))
        } catch (t: Throwable) {
            Log.w(TAG, "Session scan failed: " + t.message)
        }
    }

    private fun findSessions(dump: String): Set<Int> {
        val sessions = HashSet<Int>()
        for (line in dump.lineSequence()) {
            if (!line.contains("AudioPlaybackConfiguration piid:")) continue
            val uid = uidPattern.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            // Never mute Zeus itself or system sounds.
            if (uid == Process.myUid() || uid < Process.FIRST_APPLICATION_UID) continue
            val usage = usagePattern.find(line)?.groupValues?.get(1) ?: continue
            if (usage !in capturedUsages) continue
            val session = sessionPattern.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            if (session > 0) sessions.add(session)
        }
        return sessions
    }

    @Synchronized
    private fun apply(sessions: Set<Int>) {
        if (stopped) return

        val gone = muted.keys.filter { it !in sessions }
        for (session in gone) muted.remove(session)?.let { release(it) }

        for (session in sessions) {
            if (session in muted) continue
            try {
                val effect = DynamicsProcessing(Int.MAX_VALUE, session, null)
                effect.setInputGainAllChannelsTo(-200f)
                effect.enabled = true
                muted[session] = effect
            } catch (t: Throwable) {
                Log.w(TAG, "Cannot mute session $session: " + t.message)
            }
        }
        report("Zeus activo • PCM → True Peak • originales silenciadas: " + muted.size)
    }

    private fun release(effect: DynamicsProcessing) {
        try {
            effect.enabled = false
            effect.release()
        } catch (t: Throwable) {
            Log.w(TAG, "Release failed: " + t.message)
        }
    }

    private fun report(status: String) {
        if (status == lastStatus) return
        lastStatus = status
        onStatus(status)
    }

    private companion object {
        const val TAG = "ZeusMuter"
    }
}