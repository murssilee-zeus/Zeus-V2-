package com.zeus.v2

/**
 * Automatic preamp / headroom.
 *
 * - Preamp (auto): cancels the loudest EQ boost so the EQ never adds level.
 * - Headroom (auto): leaves room for the sub that Epicenter adds. Epicenter's
 *   output grows with its input, so a hot input saturates it and the final
 *   limiter flattens the "rrrr". The curve is calibrated so Power 7.2 with
 *   Drive 48 % gives about -8 dB.
 *
 * Both functions are pure, so the UI and the engine always agree.
 */
object ZeusAutoGain {
    const val HEADPHONE_EPICENTER_DB = 3.7f // Epicenter already runs 35 % lower in headphone mode.

    fun preampDb(bands: List<EqBand>, subBoostDb: Float): Float {
        val maxBand = bands
            .filter { it.enabled && it.filterType != EqBand.FilterType.BYPASS }
            .maxOfOrNull { it.gain } ?: 0f
        val boost = maxBand.coerceAtLeast(0f) + subBoostDb.coerceAtLeast(0f)
        return (-boost).coerceIn(-24f, 0f)
    }

    fun headroomDb(
        epicenterActive: Boolean,
        epicenterPower: Float,
        epicenterDrive: Float,
        headphoneMode: Boolean
    ): Float {
        if (!epicenterActive) return 0f
        val power = epicenterPower.coerceIn(0f, 12f) / 12f
        val drive = epicenterDrive.coerceIn(0f, 100f) / 100f
        var db = 12f * power * (1f + drive * 0.25f)
        if (headphoneMode) db -= HEADPHONE_EPICENTER_DB
        return (-db).coerceIn(-12f, 0f)
    }
}
