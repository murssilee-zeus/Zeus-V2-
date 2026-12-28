package com.zeus.v2

/**
 * Presets del tablero. Cada uno tiene su propia curva.
 * Bandas: 20, 31.5, 50, 75, 105, 160, 250, 400, 630, 1k, 1.6k, 2.5k, 4k, 6.3k, 10k, 20k Hz.
 * Rangos probados por la usuaria: Sub/Sismo 30–48 Hz con power máximo 7.2, preamp de -6.9 a -8.1.
 */
private class Dash(
    val curve: FloatArray,
    val preamp: Float,
    val sub: Float = 0f,
    val subHz: Float = 36f,
    val power: Float = 0f,
    val drive: Float = 0f,
    val depth: Float = 0f,
    val harmonics: Float = 0f,
    val epicHz: Float = 36f,
    val sweep: Float = 72f,
    val bass: Float = 0f,
    val punch: Float = 0f,
    val width: Float = 35f
)

private fun eq(vararg gains: Float) = gains

private val HIRES = listOf(
    // HiFi Studio: casi plano, solo un poco de aire.
    Dash(eq(0f,0f,0f,0f,0f,0f,0f,0f,0f,0f,0f,.5f,.5f,1f,1.5f,1.5f), -2.5f),
    // Audiófilo: detalle y brillo.
    Dash(eq(.5f,1f,.5f,0f,0f,-.5f,-1f,-.5f,0f,0f,.5f,1f,2f,2.5f,3f,3.5f), -4.3f),
    // Clásico: graves suaves y agudos redondos.
    Dash(eq(0f,.5f,1f,1f,1.5f,1f,.5f,0f,0f,0f,-.5f,-.5f,0f,.5f,1f,1.5f), -2.5f),
    // Jazz: cálido, medios presentes, agudo relajado.
    Dash(eq(0f,.5f,1.5f,2.5f,3f,2f,1f,0f,0f,.5f,1f,.5f,-1f,-1.5f,-1f,-.5f), -3.8f),
    // Rock: graves y presencia, medios recortados.
    Dash(eq(1f,2f,3f,3.5f,2.5f,.5f,-1.5f,-2f,-1f,0f,1.5f,3f,3.5f,2.5f,2f,1.5f), -4.3f),
    // Vocal: la voz al frente.
    Dash(eq(-3f,-3f,-2f,-1.5f,-1f,-.5f,0f,.5f,1.5f,3f,4f,4f,2.5f,1f,0f,-.5f), -4.8f)
)

private val HYBRID = listOf(
    // Balanced
    Dash(eq(1f,1.5f,1.5f,1f,.5f,0f,0f,0f,0f,0f,.5f,1f,1f,1f,1.5f,1f), -5.5f,
        sub = 2f, subHz = 40f, power = 2.5f, drive = 30f, depth = 30f, harmonics = 18f, epicHz = 40f, bass = 10f),
    // Dynamic
    Dash(eq(2f,3f,3.5f,2f,.5f,-1f,-1.5f,-1f,0f,.5f,1.5f,2.5f,3f,3f,3f,2.5f), -6.9f,
        sub = 3.5f, subHz = 45f, power = 4f, drive = 50f, depth = 35f, harmonics = 30f, epicHz = 42f, sweep = 85f, bass = 15f, punch = 30f),
    // Warm
    Dash(eq(1f,2f,2.5f,3f,3.5f,3f,2f,1f,0f,-.5f,-1f,-1.5f,-2f,-2f,-2.5f,-3f), -6.5f,
        sub = 3f, subHz = 36f, power = 3f, drive = 35f, depth = 50f, harmonics = 12f, epicHz = 36f, bass = 20f),
    // Punchy
    Dash(eq(0f,1f,3.5f,4.5f,3f,0f,-2f,-2.5f,-1.5f,0f,1f,2f,2f,1.5f,1f,.5f), -6.9f,
        sub = 4.5f, subHz = 48f, power = 4.5f, drive = 55f, depth = 30f, harmonics = 34f, epicHz = 44f, sweep = 90f, bass = 15f, punch = 45f),
    // Clear
    Dash(eq(-1f,-.5f,0f,0f,-1f,-2f,-2f,-1f,0f,1f,2.5f,3f,3.5f,3.5f,3f,2.5f), -5f,
        sub = 1f, subHz = 40f, power = 1.5f, drive = 25f, depth = 25f, harmonics = 28f, epicHz = 40f),
    // Versatile
    Dash(eq(1.5f,2.5f,2f,1.5f,1f,0f,-.5f,0f,0f,0f,1f,1.5f,2f,1.5f,2f,1.5f), -6f,
        sub = 2.5f, subHz = 38f, power = 3f, drive = 40f, depth = 40f, harmonics = 22f, epicHz = 38f, bass = 10f)
)

private val SPATIAL = listOf(
    // Wide
    Dash(eq(0f,.5f,1f,.5f,0f,0f,-.5f,-1f,-.5f,0f,1f,1.5f,2f,2.5f,2.5f,2f), -3.5f, width = 70f),
    // 3D Surround
    Dash(eq(1f,1.5f,1.5f,1f,0f,-1f,-2f,-2f,-1f,0f,1.5f,2.5f,3.5f,3f,3.5f,3f), -4.5f, width = 90f),
    // Cinematic: con sub para películas.
    Dash(eq(3f,3.5f,2.5f,1.5f,.5f,0f,-1f,-1f,0f,1f,2f,1.5f,.5f,0f,1f,1f), -6.9f,
        sub = 4f, subHz = 34f, width = 80f),
    // Immersive
    Dash(eq(2f,2.5f,2f,1f,0f,0f,-1f,-1.5f,-1f,-.5f,.5f,1f,2f,3.5f,4f,4f), -6.9f,
        sub = 2.5f, subHz = 36f, width = 95f),
    // Ambient: suave y lejano.
    Dash(eq(.5f,1f,1f,1f,1f,.5f,0f,-.5f,-1.5f,-2f,-2f,-1f,0f,1f,2f,2.5f), -3.5f, width = 60f),
    // Live Room
    Dash(eq(0f,0f,.5f,1.5f,2f,1.5f,.5f,0f,.5f,1.5f,2f,2.5f,1.5f,.5f,0f,-.5f), -3.5f, width = 48f)
)

private val EPICENTER = listOf(
    // Deep Bass
    Dash(eq(2f,3f,2f,.5f,0f,0f,-.5f,-.5f,0f,0f,0f,.5f,.5f,.5f,.5f,0f), -7.5f,
        sub = 6f, subHz = 32f, power = 6.5f, drive = 45f, depth = 60f, harmonics = 20f, epicHz = 30f, sweep = 64f, bass = 25f),
    // Punch
    Dash(eq(-1f,0f,2.5f,3f,2f,-.5f,-2f,-1.5f,-.5f,0f,1f,2f,1.5f,1f,.5f,0f), -6.9f,
        sub = 4.5f, subHz = 48f, power = 5.5f, drive = 55f, depth = 35f, harmonics = 32f, epicHz = 44f, sweep = 90f, bass = 20f, punch = 45f),
    // Rumble: la combinación que ya sonaba con "rrrr".
    Dash(eq(1f,2.5f,2.5f,1f,0f,0f,0f,0f,0f,0f,0f,0f,.5f,.5f,.5f,0f), -7.2f,
        sub = 5.5f, subHz = 36f, power = 7.2f, drive = 48f, depth = 40f, harmonics = 27f, epicHz = 36f, sweep = 72f, bass = 20f),
    // Bass Boost
    Dash(eq(1f,2f,3f,2.5f,2f,1f,0f,0f,0f,0f,0f,.5f,1f,1f,1f,.5f), -7f,
        sub = 5f, subHz = 42f, power = 5f, drive = 40f, depth = 45f, harmonics = 18f, epicHz = 40f, sweep = 80f, bass = 35f),
    // Boom
    Dash(eq(2f,3f,3f,2f,1f,-.5f,-1.5f,-1.5f,-.5f,0f,.5f,1f,1f,1f,.5f,0f), -8.1f,
        sub = 7.2f, subHz = 38f, power = 7.5f, drive = 60f, depth = 55f, harmonics = 35f, epicHz = 34f, sweep = 76f, bass = 30f, punch = 25f),
    // Subsonic
    Dash(eq(3f,3f,1f,-.5f,-1f,-.5f,0f,0f,0f,0f,0f,0f,0f,0f,0f,0f), -7.8f,
        sub = 6.6f, subHz = 30f, power = 6f, drive = 42f, depth = 70f, harmonics = 12f, epicHz = 30f, sweep = 56f, bass = 15f)
)

fun applyDashPreset(vm: EqViewModel, p: PunchViewModel, group: Int, index: Int) {
    val preset = listOf(HIRES, HYBRID, SPATIAL, EPICENTER)[group][index]
    val bands = createDefaultBands().mapIndexed { i, b -> b.copy(gain = preset.curve[i], enabled = true) }
    vm.bands.clear()
    vm.bands.addAll(bands)
    vm.selectBand(0)

    // El preamp del preset manda: los modos automáticos lo cambiarían.
    vm.preampAuto = false
    vm.headroomAuto = false
    vm.headroomTrim = 0f
    vm.preamp = preset.preamp
    vm.subBoost = preset.sub
    vm.subFrequencyHz = preset.subHz
    p.updateSubSismoEnabled(preset.sub > 0f)

    vm.spatialEnabled = group == 2
    vm.hiResEnabled = group == 0 || group == 1
    vm.hiResEpicenterEnabled = group == 1
    vm.spatialWidth = preset.width
    vm.compressorMultibandEnabled = group != 0 || index > 1
    vm.limiterEnabled = true
    vm.limiterThreshold = if (group == 3) -1.2f else -2f

    p.updateEpicenterEnabled(preset.power > 0f)
    p.updateEpicenterAmount(preset.power)
    if (preset.power > 0f) {
        p.updateEpicenterDrive(preset.drive)
        p.updateEpicenterDepth(preset.depth)
        p.updateEpicenterHarmonics(preset.harmonics)
        p.updateEpicenterFrequency(preset.epicHz)
        p.updateEpicenterSweep(preset.sweep)
    }
    p.updateBassAmount(preset.bass)
    p.updateBassHarmonics(preset.bass)
    p.updateBassPunchEnabled(preset.punch > 0f)
    p.updatePunchAmount(preset.punch)
}
