package com.zeus.v2

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Four-motor Epicenter exciter.
 * Four independent detector/envelope motors feed one phase-coherent centered
 * infrabass oscillator. Motor energy is summed directly, never auto-normalized.
 */
class ZeusEpicenterQuad(private val sampleRate: Int) {
    @Volatile var enabled: Boolean = true
    @Volatile var lastSubRmsDbfs: Float = -120f
        private set

    @Volatile var headphoneMode: Boolean = false
        set(value) { if (field != value) { field = value; reset() } }

    private val detectors = Array(4) { Biquad(sampleRate) }
    private val envelopes = FloatArray(4)
    private val weights = floatArrayOf(0.34f, 0.29f, 0.22f, 0.15f)
    private val sensitivities = floatArrayOf(1.00f, 0.96f, 0.88f, 0.80f)

    private var amount = 0f
    private var drive = 0f
    private var depth = 0f
    private var harmonics = 0f
    private var targetHz = 30f
    private var sweepHz = 80f
    private var phase = 0.0
    private var holdSamples = 0
    private var holdEnvelope = 0f
    private var subEnvelope = 0f
    private var shortScratch = FloatArray(0)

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
        targetHz = frequencyHz.coerceIn(18f, 150f)
        this.sweepHz = sweepHz.coerceIn(30f, 200f)

        // Four distinct input windows: infragrave, subgrave, impact and upper bass.
        val s = this.sweepHz
        detectors[0].bandPass((s * 0.30f).coerceIn(18f, 48f), 0.95f)
        detectors[1].bandPass((s * 0.48f).coerceIn(22f, 72f), 0.90f)
        detectors[2].bandPass((s * 0.72f).coerceIn(28f, 105f), 0.85f)
        detectors[3].bandPass(s.coerceIn(35f, 145f), 0.80f)
    }

    fun processStereo(pcm: FloatArray, size: Int = pcm.size) {
        if (!enabled || amount <= 0f) { lastSubRmsDbfs = -120f; return }
        val n = size.coerceIn(0, pcm.size - pcm.size % 2)
        if (n < 2) return

        val sr = sampleRate.coerceIn(8000, 192000).toDouble()
        val attack = (1.0 - exp(-1.0 / (sr * 0.006))).toFloat()
        val release = (1.0 - exp(-1.0 / (sr * (0.12 + depth * 0.20)))).toFloat()
        val subRelease = (1.0 - exp(-1.0 / (sr * (0.24 + depth * 0.38)))).toFloat()
        val holdAttack = (1.0 - exp(-1.0 / (sr * 0.012))).toFloat()
        val holdRelease = (1.0 - exp(-1.0 / (sr * (0.20 + depth * 0.12)))).toFloat()
        val holdLength = (sr * (0.055 + depth * 0.14)).toInt()

        // Higher low-level sensitivity lets quiet bass passages excite the motors.
        val detectorGain = 78f + drive * 82f
        // No division by motor count and no adaptive normalization after summing.
        val outputGain = (0.78f + amount * 1.62f + drive * 0.82f) *
            (0.82f + depth * 0.42f) * if (headphoneMode) 0.52f else 1f

        var energy = 0.0
        var count = 0

        for (i in 0 until n step 2) {
            val left = pcm[i]
            val right = pcm[i + 1]
            val mono = (left + right) * 0.5f
            var motorSum = 0f

            // Each motor has an independent detector, envelope and sensitivity.
            for (motor in 0..3) {
                val detected = abs(detectors[motor].process(mono))
                val old = envelopes[motor]
                val coefficient = if (detected > old) attack else release
                val envelope = old + coefficient * (detected - old)
                envelopes[motor] = envelope

                val softKnee = sqrt(envelope.coerceAtLeast(0f) * 8f) * (0.48f + drive * 0.55f)
                val driven = (envelope * detectorGain * sensitivities[motor] + softKnee)
                    .coerceIn(0f, 1f)
                motorSum += driven * weights[motor]
            }

            if (motorSum > 0.00065f) holdSamples = holdLength
            else if (holdSamples > 0) holdSamples--

            val holdTarget = if (holdSamples > 0) 1f else 0.62f
            holdEnvelope += (if (holdTarget > holdEnvelope) holdAttack else holdRelease) *
                (holdTarget - holdEnvelope)
            val targetEnvelope = (motorSum * holdEnvelope).coerceIn(0f, 1f)
            subEnvelope += (if (targetEnvelope > subEnvelope) attack else subRelease) *
                (targetEnvelope - subEnvelope)

            // One coherent oscillator prevents cancellation between motor phases.
            phase += 2.0 * PI * targetHz / sr
            if (phase >= 2.0 * PI) phase -= 2.0 * PI
            val fundamental = sin(phase).toFloat() * subEnvelope * outputGain
            val harmonicTexture = fundamental * abs(fundamental) * harmonics * 0.32f
            val generated = tanh((fundamental + harmonicTexture).toDouble()).toFloat()

            // Preserve the source mix; only the added sub is reduced if there is
            // insufficient instantaneous headroom. True Peak remains downstream.
            val upper = minOf(0.999f - left, 0.999f - right)
            val lower = maxOf(-0.999f - left, -0.999f - right)
            val safeAdd = generated.coerceIn(lower, upper)
            pcm[i] = left + safeAdd
            pcm[i + 1] = right + safeAdd

            energy += generated.toDouble() * generated
            count++
        }

        lastSubRmsDbfs = if (count > 0 && energy > 1e-18)
            (20.0 * log10(sqrt(energy / count))).toFloat().coerceIn(-120f, 0f)
        else -120f
    }

    fun processStereo(pcm: ShortArray, size: Int = pcm.size) {
        if (!enabled || amount <= 0f) { lastSubRmsDbfs = -120f; return }
        val n = size.coerceIn(0, pcm.size - pcm.size % 2)
        if (n < 2) return
        if (shortScratch.size < n) shortScratch = FloatArray(n)
        for (i in 0 until n) shortScratch[i] = pcm[i] / 32768f
        processStereo(shortScratch, n)
        for (i in 0 until n) {
            pcm[i] = (shortScratch[i].coerceIn(-1f, 0.999969f) * 32768f).toInt().toShort()
        }
    }

    fun reset() {
        detectors.forEach { it.reset() }
        envelopes.fill(0f)
        phase = 0.0
        holdSamples = 0
        holdEnvelope = 0f
        subEnvelope = 0f
        lastSubRmsDbfs = -120f
    }
}
