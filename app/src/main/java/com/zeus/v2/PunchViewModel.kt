package com.zeus.v2

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel

/** State holder for the real Audio Framework bass controls. */
class PunchViewModel(application: Application) : AndroidViewModel(application) {
    companion object {
        private const val PREFS = "zeus_punch"
        private const val KEY_AMOUNT = "amount"
        private const val KEY_CENTER = "center"
        private const val KEY_Q = "q"
        private const val KEY_BASS_AMOUNT = "bass_amount"
        private const val KEY_BASS_FREQUENCY = "bass_frequency"
        private const val KEY_BASS_MONO = "bass_mono"
        private const val KEY_BASS_HARMONICS = "bass_harmonics"
        private const val KEY_EPIC_AMOUNT = "epicenter_amount"
        private const val KEY_EPIC_POWER_SCALE = "epicenter_power_scale_v1"
        private const val KEY_EPIC_DRIVE = "epicenter_drive"
        private const val KEY_EPIC_DEPTH = "epicenter_depth"
        private const val KEY_EPIC_HARMONICS = "epicenter_harmonics"
        private const val KEY_EPIC_FREQ = "epicenter_frequency"
        private const val KEY_EPIC_SWEEP = "epicenter_sweep"
        private const val KEY_EPIC_HEADPHONE_MODE = "epicenter_headphone_mode"
    }

    var amount by mutableFloatStateOf(PunchPreset.DEFAULT)
        private set
    var centerHz by mutableFloatStateOf(49.6f)
        private set
    var q by mutableFloatStateOf(1.20f)
        private set
    var bassAmount by mutableFloatStateOf(0f)
        private set
    var bassFrequencyHz by mutableFloatStateOf(45f)
        private set
    /** Requested bass-centering mode. Stock DynamicsProcessing has no channel-summing primitive. */
    var bassMono by mutableStateOf(true)
        private set
    var bassHarmonics by mutableFloatStateOf(0f)
    var epicenterAmount by mutableFloatStateOf(0f)
    var epicenterDrive by mutableFloatStateOf(0f)
    var epicenterDepth by mutableFloatStateOf(0f)
    var epicenterHarmonics by mutableFloatStateOf(0f)
    var epicenterFrequencyHz by mutableFloatStateOf(23f)
        private set
    var epicenterSweepHz by mutableFloatStateOf(72f)
        private set
    var epicenterHeadphoneMode by mutableStateOf(false)
        private set
    var epicenterEnabled by mutableStateOf(true)
        private set
    var subSismoEnabled by mutableStateOf(true)
        private set
    var bassPunchEnabled by mutableStateOf(true)
        private set

    var meterMasterRmsDbfs by mutableFloatStateOf(-120f)
        private set
    var meterPeakDbfs by mutableFloatStateOf(-120f)
        private set
    var meterSubRmsDbfs by mutableFloatStateOf(-120f)
        private set
    var meterEpicenterRmsDbfs by mutableFloatStateOf(-120f)
        private set

    fun updateMeters(masterRmsDbfs: Float, peakDbfs: Float, subRmsDbfs: Float, epicenterRmsDbfs: Float) {
        meterMasterRmsDbfs = masterRmsDbfs.coerceIn(-120f, 0f)
        meterPeakDbfs = peakDbfs.coerceIn(-120f, 0f)
        meterSubRmsDbfs = subRmsDbfs.coerceIn(-120f, 0f)
        meterEpicenterRmsDbfs = epicenterRmsDbfs.coerceIn(-120f, 0f)
    }

    fun updatePunchAmount(value: Float) { amount = value.coerceIn(0f, 100f) }
    fun updatePunchCenter(value: Float) { centerHz = value.coerceIn(35f, 65f) }
    fun updatePunchQ(value: Float) { q = value.coerceIn(0.5f, 3.0f) }
    fun updateBassAmount(value: Float) { bassAmount = value.coerceIn(0f, 100f) }
    fun updateBassFrequency(value: Float) { bassFrequencyHz = value.coerceIn(25f, 120f) }
    fun updateBassMono(value: Boolean) { bassMono = value }
    fun updateBassHarmonics(value: Float) { bassHarmonics = value.coerceIn(0f, 100f) }
    fun updateEpicenterEnabled(value: Boolean) { epicenterEnabled = value }
    fun updateSubSismoEnabled(value: Boolean) { subSismoEnabled = value }
    fun updateBassPunchEnabled(value: Boolean) { bassPunchEnabled = value }
    fun updateEpicenterAmount(value: Float) { epicenterAmount = value.coerceIn(0f, 12f) }
    fun updateEpicenterDrive(value: Float) { epicenterDrive = value.coerceIn(0f, 100f) }
    fun updateEpicenterDepth(value: Float) { epicenterDepth = value.coerceIn(0f, 100f) }
    fun updateEpicenterHarmonics(value: Float) { epicenterHarmonics = value.coerceIn(0f, 100f) }
    fun updateEpicenterFrequency(value: Float) { epicenterFrequencyHz = value.coerceIn(18f, 150f) }
    fun updateEpicenterSweep(value: Float) { epicenterSweepHz = value.coerceIn(30f, 200f) }
    fun updateEpicenterHeadphoneMode(value: Boolean) { epicenterHeadphoneMode = value }

    fun loadSaved() {
        val prefs = getApplication<Application>().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        amount = prefs.getFloat(KEY_AMOUNT, PunchPreset.DEFAULT).coerceIn(0f, 100f)
        centerHz = prefs.getFloat(KEY_CENTER, 49.6f).coerceIn(35f, 65f)
        q = prefs.getFloat(KEY_Q, 1.20f).coerceIn(0.5f, 3.0f)
        bassAmount = prefs.getFloat(KEY_BASS_AMOUNT, 0f).coerceIn(0f, 100f)
        bassFrequencyHz = prefs.getFloat(KEY_BASS_FREQUENCY, 45f).coerceIn(25f, 120f)
        bassMono = prefs.getBoolean(KEY_BASS_MONO, true)
        bassHarmonics = prefs.getFloat(KEY_BASS_HARMONICS, 0f).coerceIn(0f, 100f)
        val oldEpicenterPower = prefs.getFloat(KEY_EPIC_AMOUNT, 0f)
        epicenterAmount = if (prefs.getBoolean(KEY_EPIC_POWER_SCALE, false)) oldEpicenterPower.coerceIn(0f, 12f) else (oldEpicenterPower.coerceIn(0f, 100f) * 0.12f).coerceIn(0f, 12f)
        epicenterDrive = prefs.getFloat(KEY_EPIC_DRIVE, 0f).coerceIn(0f, 100f)
        epicenterDepth = prefs.getFloat(KEY_EPIC_DEPTH, 0f).coerceIn(0f, 100f)
        epicenterHarmonics = prefs.getFloat(KEY_EPIC_HARMONICS, 0f).coerceIn(0f, 100f)
        epicenterFrequencyHz = prefs.getFloat(KEY_EPIC_FREQ, 23f).coerceIn(18f, 150f)
        epicenterSweepHz = prefs.getFloat(KEY_EPIC_SWEEP, 80f).coerceIn(30f, 200f)
        epicenterHeadphoneMode = prefs.getBoolean(KEY_EPIC_HEADPHONE_MODE, false)
        epicenterEnabled = prefs.getBoolean("epicenter_enabled", true)
        subSismoEnabled = prefs.getBoolean("sub_sismo_enabled", true)
        bassPunchEnabled = prefs.getBoolean("bass_punch_enabled", true)
    }

    fun save() {
        getApplication<Application>().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_AMOUNT, amount)
            .putFloat(KEY_CENTER, centerHz)
            .putFloat(KEY_Q, q)
            .putFloat(KEY_BASS_AMOUNT, bassAmount)
            .putFloat(KEY_BASS_FREQUENCY, bassFrequencyHz)
            .putBoolean(KEY_BASS_MONO, bassMono)
            .putFloat(KEY_BASS_HARMONICS, bassHarmonics)
            .putFloat(KEY_EPIC_AMOUNT, epicenterAmount)
            .putBoolean(KEY_EPIC_POWER_SCALE, true)
            .putFloat(KEY_EPIC_DRIVE, epicenterDrive)
            .putFloat(KEY_EPIC_DEPTH, epicenterDepth)
            .putFloat(KEY_EPIC_HARMONICS, epicenterHarmonics)
            .putFloat(KEY_EPIC_FREQ, epicenterFrequencyHz)
            .putFloat(KEY_EPIC_SWEEP, epicenterSweepHz)
            .putBoolean(KEY_EPIC_HEADPHONE_MODE, epicenterHeadphoneMode)
            .putBoolean("epicenter_enabled", epicenterEnabled)
            .putBoolean("sub_sismo_enabled", subSismoEnabled)
            .putBoolean("bass_punch_enabled", bassPunchEnabled)
            .apply()
    }
}
