package com.zeus.v2

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Epicenter-style bass restorer: tracks the bass note that is playing and
 * generates it one octave down (flip-flop divider), following its dynamics.
 *
 * The class name and public API are kept so AudioEngine needs no changes.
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

    // Source band: the bass notes that will be copied one octave down.
    private val sourceHp = Biquad(sampleRate)
    private val sourceLp1 = Biquad(sampleRate)
    private val sourceLp2 = Biquad(sampleRate)

    // Cleans the divided signal so only the new sub remains.
    private val subLp1 = Biquad(sampleRate)
    private val subLp2 = Biquad(sampleRate)
    private val subHp = Biquad(sampleRate)

    private val sr = sampleRate.coerceIn(8000, 192000).toDouble()
    private var envelope = 0f
    private var gate = 0f
    private var sign = 1f
    private var signSmooth = 1f
    private var armed = false
    private var sinceFlip = 0

    private var gain = 0f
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
            // Sweep: highest bass note that gets an octave added below.
            val top = (p.sweepHz * 1.3f).coerceIn(90f, 170f)
            sourceHp.highPass(45f, 0.707f)
            sourceLp1.lowPass(top, 0.707f)
            sourceLp2.lowPass(top, 0.707f)
            // Frequency: how high the generated sub is allowed to reach.
            val subTop = (p.targetHz + 50f).coerceIn(75f, 95f)
            subLp1.lowPass(subTop, 0.707f)
            subLp2.lowPass(subTop, 0.707f)
            subHp.highPass(22f, 0.707f)
            active = p
        }
        return p
    }

    private fun clearState() {
        sourceHp.reset()
        sourceLp1.reset()
        sourceLp2.reset()
        subLp1.reset()
        subLp2.reset()
        subHp.reset()
        envelope = 0f
        gate = 0f
        sign = 1f
        signSmooth = 1f
        armed = false
        sinceFlip = 0
        gain = 0f
    }

    private fun coefficient(seconds: Double): Float =
        (1.0 - exp(-1.0 / (sr * seconds))).toFloat()

    fun processStereo(pcm: FloatArray, size: Int = pcm.size) {
        val p = applyPending()
        val n = size.coerceIn(0, pcm.size - pcm.size % 2)
        if (n < 2) return

        val targetGain = if (!enabled || p.amount <= 0f) 0f else
            p.amount * (if (classicPunch) 9f else 10.5f) * (1f + p.drive * 0.6f) * (0.85f + p.depth * 0.3f) *
                (if (headphoneMode) 0.65f else 1f)

        if (targetGain == 0f && gain < 0.0001f) {
            if (gain != 0f || envelope != 0f) clearState()
            lastSubRmsDbfs = -120f
            return
        }

        val attack = coefficient(0.004)
        val release = coefficient(0.08 + p.depth * 0.15)
        val smooth = coefficient(0.020)
        val edge = coefficient(0.001)
        // Ignore crossings faster than 160 Hz (false triggers).
        val minPeriod = (sr / 160.0).toInt()

        var energy = 0.0
        var count = 0

        var i = 0
        while (i + 1 < n) {
            val left = pcm[i]
            val right = pcm[i + 1]
            val raw = (left + right) * 0.5f
            val mono = if (raw.isNaN() || raw.isInfinite()) 0f else raw
            val bass = sourceLp2.process(sourceLp1.process(sourceHp.process(mono)))

            val level = abs(bass)
            envelope += (if (level > envelope) attack else release) * (level - envelope)
            gate += smooth * ((if (envelope > 0.003f) 1f else 0f) - gate)

            // Flip on every other zero crossing: half the frequency.
            if (sinceFlip < minPeriod) sinceFlip++
            if (bass < -envelope * 0.3f) armed = true
            if (armed && bass >= 0f && sinceFlip >= minPeriod) {
                sign = -sign
                armed = false
                sinceFlip = 0
            }
            signSmooth += edge * (sign - signSmooth)

            var sub = subHp.process(subLp2.process(subLp1.process(bass * signSmooth)))

            gain += smooth * (targetGain - gain)
            harm += smooth * (p.harmonics - harm)
            sub *= gain * gate
            // Even harmonics help small speakers suggest the low note.
            val shaped = sub + sub * abs(sub) * harm * 0.6f
            val generated = if (classicPunch) tanh(shaped) else softKnee(shaped)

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

    /** A/B: the Epicenter curve and level of 13 Dec (plain tanh, 9x). */
    @Volatile var classicPunch = false

    /**
     * Linear up to KNEE, then a smooth tanh roll-off that still ends at +/-1.
     * Plain tanh already bends the signal at ~0.3, which flattened the sub's
     * dynamics (the "rrrr" texture) when Power was high. This keeps the
     * texture intact until the sub is really loud.
     */
    private fun softKnee(x: Float): Float {
        val a = abs(x)
        if (a <= KNEE) return x
        val shaped = KNEE + (1f - KNEE) * tanh((a - KNEE) / (1f - KNEE))
        return if (x < 0f) -shaped else shaped
    }

    private companion object {
        const val KNEE = 0.55f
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
