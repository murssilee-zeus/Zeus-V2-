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
 *
 * Threading: configure(), reset() and the public flags may be used from any
 * thread; changes are applied by the audio thread at the start of each block.
 */
class ZeusEpicenterQuad(private val sampleRate: Int) {
    @Volatile var enabled: Boolean = true
    @Volatile var lastSubRmsDbfs: Float = -120f
        private set
    @Volatile var headphoneMode: Boolean = false

    private data class Params(
        val amount: Float = 0f,
        val drive: Float = 0f,
        val depth: Float = 0f,
        val harmonics: Float = 0f,
        val targetHz: Float = 30f,
        val sweepHz: Float = 80f
    )

    @Volatile private var pending = Params()
    @Volatile private var resetRequested = false
    private var active: Params? = null

    private val detectors = Array(4) { Biquad(sampleRate) }
    private val envelopes = FloatArray(4)
    private val weights = floatArrayOf(0.34f, 0.29f, 0.22f, 0.15f)
    private val sensitivities = floatArrayOf(1.00f, 0.96f, 0.88f, 0.80f)

    private val sr = sampleRate.coerceIn(8000, 192000).toDouble()
    private var phase = 0.0
    private var subEnvelope = 0f

    // Smoothed controls (no zipper noise or clicks on changes).
    private var gain = 0f
    private var freq = 30f
    private var harm = 0f
    private var shortScratch = FloatArray(0)

    fun configure(
        epicenterPercent: Float,
        drivePercent: Float,
        depthPercent: Float,
        harmonicsPercent: Float,
        frequencyHz: Float,
        sweepHz: Float
    ) {
        pending = Params(
            amount = epicenterPercent.coerceIn(0f, 100f) / 100f,
            drive = drivePercent.coerceIn(0f, 100f) / 100f,
            depth = depthPercent.coerceIn(0f, 100f) / 100f,
            harmonics = harmonicsPercent.coerceIn(0f, 100f) / 100f,
            targetHz = frequencyHz.coerceIn(18f, 150f),
            sweepHz = sweepHz.coerceIn(30f, 200f)
        )
    }

    fun reset() {
        resetRequested = true
        lastSubRmsDbfs = -120f
    }

    private fun applyPending(): Params {
        if (resetRequested) {
            resetRequested = false
            clearState()
        }
        val p = pending
        if (p !== active) {
            if (p.sweepHz != active?.sweepHz) {
                // Four input windows: infragrave, subgrave, impact and upper bass.
                val s = p.sweepHz
                detectors[0].bandPass((s * 0.30f).coerceIn(18f, 48f), 0.95f)
                detectors[1].bandPass((s * 0.48f).coerceIn(22f, 72f), 0.90f)
                detectors[2].bandPass((s * 0.72f).coerceIn(28f, 105f), 0.85f)
                detectors[3].bandPass(s.coerceIn(35f, 145f), 0.80f)
            }
            active = p
        }
        return p
    }

    private fun clearState() {
        detectors.forEach { it.reset() }
        envelopes.fill(0f)
        phase = 0.0
        subEnvelope = 0f
        gain = 0f
    }

    private fun coefficient(seconds: Double): Float =
        (1.0 - exp(-1.0 / (sr * seconds))).toFloat()

    fun processStereo(pcm: FloatArray, size: Int = pcm.size) {
        val p = applyPending()
        val n = size.coerceIn(0, pcm.size - pcm.size % 2)
        if (n < 2) return

        val targetGain = if (!enabled || p.amount <= 0f) 0f else
            p.amount * (0.8f + p.drive * 0.4f) * (0.85f + p.depth * 0.3f) *
                (if (headphoneMode) 0.52f else 1f)

        // Bypass only after the fade-out has finished.
        if (targetGain == 0f && gain < 0.0001f) {
            if (gain != 0f || subEnvelope != 0f) clearState()
            lastSubRmsDbfs = -120f
            return
        }

        val attack = coefficient(0.006)
        val release = coefficient(0.12 + p.depth * 0.20)
        val subRelease = coefficient(0.24 + p.depth * 0.38)
        val smooth = coefficient(0.020)
        val detectorGain = 1.5f + p.drive * 2.5f

        var energy = 0.0
        var count = 0

        var i = 0
        while (i + 1 < n) {
            val left = pcm[i]
            val right = pcm[i + 1]
            val raw = (left + right) * 0.5f
            // A single NaN/Inf would poison the filters permanently.
            val mono = if (raw.isNaN() || raw.isInfinite()) 0f else raw
            var motorSum = 0f

            for (motor in 0..3) {
                val detected = abs(detectors[motor].process(mono))
                val old = envelopes[motor]
                val c = if (detected > old) attack else release
                val envelope = old + c * (detected - old)
                envelopes[motor] = envelope

                // Gate near -50 dBFS, then follow the input level.
                val driven = if (envelope < 0.003f) 0f else
                    (envelope * detectorGain * sensitivities[motor]).coerceAtMost(1f)
                motorSum += driven * weights[motor]
            }

            subEnvelope += (if (motorSum > subEnvelope) attack else subRelease) *
                (motorSum - subEnvelope)
            gain += smooth * (targetGain - gain)
            freq += smooth * (p.targetHz - freq)
            harm += smooth * (p.harmonics - harm)

            // One coherent oscillator prevents cancellation between motor phases.
            phase += 2.0 * PI * freq / sr
            if (phase >= 2.0 * PI) phase -= 2.0 * PI
            val fundamental = sin(phase).toFloat() * subEnvelope * gain
            val texture = fundamental * abs(fundamental) * harm * 0.32f
            val generated = tanh(fundamental + texture)

            // No clipping here: the master limiter downstream handles headroom.
            pcm[i] = left + generated
            pcm[i + 1] = right + generated

            energy += generated.toDouble() * generated
            count++
            i += 2
        }

        lastSubRmsDbfs = if (energy > 1e-18)
            (20.0 * log10(sqrt(energy / count))).toFloat().coerceIn(-120f, 0f)
        else -120f
    }

    fun processStereo(pcm: ShortArray, size: Int = pcm.size) {
        val n = size.coerceIn(0, pcm.size - pcm.size % 2)
        if (n < 2) return
        if (shortScratch.size < n) shortScratch = FloatArray(n)
        for (i in 0 until n) shortScratch[i] = pcm[i] / 32768f
        processStereo(shortScratch, n)
        for (i in 0 until n) {
            pcm[i] = (shortScratch[i].coerceIn(-1f, 0.999969f) * 32768f).toInt().toShort()
        }
    }
}
