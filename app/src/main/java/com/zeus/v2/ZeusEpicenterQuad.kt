package com.zeus.v2

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Four parallel Epicenter exciters. Every detector reads the untouched input
 * mono signal; generated components are summed once into a centered L/R bus.
 */
class ZeusEpicenterQuad(private val sampleRate: Int) {
    @Volatile var enabled: Boolean = true
    @Volatile var lastSubRmsDbfs: Float = -120f
        private set

    @Volatile var headphoneMode: Boolean = false
        set(value) { if (field != value) { field = value; reset() } }

    private val detectors = Array(4) { Biquad(sampleRate) }
    private val envelopes = FloatArray(4)
    private val phases = DoubleArray(4)
    private val frequencies = floatArrayOf(23f, 35f, 51f, 78f)
    private var shortScratch = FloatArray(0)
    private val weights = floatArrayOf(1.00f, 0.92f, 0.72f, 0.38f)
    private var amount = 0f
    private var drive = 0f
    private var depth = 0f
    private var harmonics = 0f
    private var targetInfrabassHz = 23f
    private var sweepHz = 80f

    fun configure(
        epicenterPercent: Float,
        drivePercent: Float,
        depthPercent: Float,
        harmonicsPercent: Float,
        frequencyHz: Float,
        sweepHz: Float
    ) {
        amount = epicenterPercent.coerceIn(0f, 100f) / 100f
        drive = drivePercent.coerceIn(0f, 100f) / 100f
        depth = depthPercent.coerceIn(0f, 100f) / 100f
        harmonics = harmonicsPercent.coerceIn(0f, 100f) / 100f
        targetInfrabassHz = frequencyHz.coerceIn(18f, 150f)
        this.sweepHz = sweepHz.coerceIn(30f, 200f)

        frequencies[0] = targetInfrabassHz
        frequencies[1] = (targetInfrabassHz * 1.35f).coerceAtMost(200f)
        frequencies[2] = (targetInfrabassHz * 1.75f).coerceAtMost(200f)
        frequencies[3] = (targetInfrabassHz * 2.20f).coerceAtMost(200f)

        // Four distinct detector windows. The previous 30 Hz floor made
        // motors 1 and 2 use the same detector for common sweep settings.
        val centers = floatArrayOf(
            minOf(this.sweepHz, maxOf(18f, this.sweepHz * 0.30f)),
            minOf(this.sweepHz, maxOf(18f, this.sweepHz * 0.48f)),
            minOf(this.sweepHz, maxOf(18f, this.sweepHz * 0.72f)),
            this.sweepHz
        )
        val qs = floatArrayOf(0.95f, 0.90f, 0.85f, 0.80f)
        for (i in 0..3) detectors[i].bandPass(centers[i], qs[i])
    }

    fun processStereo(pcm: FloatArray, size: Int = pcm.size) {
        if (!enabled || amount <= 0f) { lastSubRmsDbfs = -120f; return }
        val n = size.coerceIn(0, pcm.size - pcm.size % 2)
        val sr = sampleRate.coerceAtLeast(8000).toDouble()
        val attack = (1.0 - exp(-1.0 / (sr * 0.007))).toFloat()
        // Musical sustain with a controlled tail, not a continuous drone.
        val release = (1.0 - exp(-1.0 / (sr * (0.42 + depth * 0.58)))).toFloat()
        val driveScale = 55f + drive * 75f
        val masterGain = (0.58f + amount * 1.48f + drive * 0.90f) *
            (if (headphoneMode) 0.48f else 1f)
        var energy = 0.0
        var count = 0

        for (i in 0 until n step 2) {
            val left = pcm[i]
            val right = pcm[i + 1]
            val sourceMono = (left + right) * 0.5f
            var generated = 0f

            for (motor in 0..3) {
                val bandEnergy = abs(detectors[motor].process(sourceMono))
                val coeff = if (bandEnergy > envelopes[motor]) attack else release
                envelopes[motor] += coeff * (bandEnergy - envelopes[motor])
                val env = envelopes[motor].coerceAtLeast(0f)

                // A stronger low-level response gives quiet bass notes a chance
                // to trigger, while drive still scales strong musical transients.
                val softKnee = sqrt(env * 10f) * (0.55f + drive * 0.75f)
                val excitation = (env * driveScale + softKnee).coerceIn(0f, 1f)

                phases[motor] += 2.0 * PI * frequencies[motor] / sr
                if (phases[motor] >= 2.0 * PI) phases[motor] -= 2.0 * PI
                val oscillator = sin(phases[motor]).toFloat()
                generated += oscillator * excitation * weights[motor]
            }

            val normalized = generated * 0.72f * masterGain * (0.90f + depth * 0.58f)
            val harmonicTexture = normalized * abs(normalized) * harmonics * 0.34f
            val summed = tanh((normalized + harmonicTexture).toDouble()).toFloat()

            // Soft-clip L/R independently instead of hard-gating the shared
            // sub signal when either source channel is near full scale.
            // The shared PCM limiter is the only final clipping stage.
            pcm[i] = left + summed
            pcm[i + 1] = right + summed

            energy += summed.toDouble() * summed
            count++
        }

        lastSubRmsDbfs = if (count > 0 && energy > 0.0)
            (20.0 * log10(sqrt(energy / count))).toFloat().coerceIn(-120f, 0f)
        else -120f
    }

    fun processStereo(pcm: ShortArray, size: Int = pcm.size) {
        if (!enabled || amount <= 0f) { lastSubRmsDbfs = -120f; return }
        val n = size.coerceIn(0, pcm.size - pcm.size % 2)
        if (shortScratch.size < n) shortScratch = FloatArray(n)
        for (i in 0 until n) shortScratch[i] = pcm[i] / 32768f
        processStereo(shortScratch, n)
        for (i in 0 until n) pcm[i] = (shortScratch[i].coerceIn(-1f, 0.999969f) * 32768f).toInt().toShort()
    }

    private fun softClip(value: Float): Float {
        val magnitude = abs(value)
        if (magnitude <= 0.92f) return value
        val shaped = 0.92f + 0.08f *
            (tanh(((magnitude - 0.92f) / 0.08f).toDouble()).toFloat() / tanh(1.0).toFloat())
        return if (value < 0f) -shaped else shaped
    }

    fun reset() {
        detectors.forEach { it.reset() }
        envelopes.fill(0f)
        phases.fill(0.0)
        lastSubRmsDbfs = -120f
    }
}
