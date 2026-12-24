package com.zeus.v2

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * ULTRA 64: alternative to "multiband compressor + true-peak limiter", computed
 * entirely in Double. Epicenter and the bass stages run before it, untouched.
 *
 * - 18 Hz subsonic filter: removes inaudible energy that eats headroom.
 * - Phase-aligned 4-band LR4 tree: with no compression the sum is flat.
 * - Same compressor controls the user already has.
 * - Look-ahead limiter with ramped attack and 40 ms hold, so the gain does not
 *   move inside a bass cycle (that movement is what smears the "rrrr").
 *
 * configure*() may be called from any thread; process() only from the audio
 * thread and it never allocates.
 */
class ZeusUltra64(sampleRate: Int) {
    private val sr = sampleRate.coerceIn(8000, 192000).toDouble()

    private class Comp(
        val cross: DoubleArray, val enabled: Boolean, val thr: DoubleArray, val ratio: DoubleArray,
        val knee: DoubleArray, val attack: DoubleArray, val release: DoubleArray,
        val pre: DoubleArray, val post: DoubleArray
    )

    private class Lim(val enabled: Boolean, val thr: Double, val ratio: Double, val post: Double, val release: Double)

    @Volatile private var comp: Comp? = null
    @Volatile private var lim = Lim(true, -2.5, 20.0, 1.0, coeff(120.0))
    private var applied: Comp? = null

    fun configureCompressor(
        enabled: Boolean, c1: Float, c2: Float, c3: Float,
        thresholds: FloatArray, ratios: FloatArray, knees: FloatArray,
        attacks: FloatArray, releases: FloatArray, preGains: FloatArray, postGains: FloatArray
    ) {
        val f1 = c1.toDouble().coerceIn(20.0, sr * 0.20)
        val f2 = c2.toDouble().coerceIn(f1 + 50.0, sr * 0.35)
        val f3 = c3.toDouble().coerceIn(f2 + 50.0, sr * 0.45 - 20.0)
        fun arr(a: FloatArray, lo: Double, hi: Double) = DoubleArray(4) { a[it].toDouble().coerceIn(lo, hi) }
        val att = arr(attacks, 0.5, 200.0)
        val rel = arr(releases, 10.0, 1000.0)
        val pre = arr(preGains, -12.0, 12.0)
        val post = arr(postGains, -12.0, 12.0)
        comp = Comp(
            doubleArrayOf(f1, f2, f3), enabled,
            arr(thresholds, -60.0, 0.0), arr(ratios, 1.0, 24.0), arr(knees, 0.0, 20.0),
            DoubleArray(4) { coeff(att[it]) }, DoubleArray(4) { coeff(rel[it]) },
            DoubleArray(4) { db(pre[it]) }, DoubleArray(4) { db(post[it]) }
        )
    }

    fun configureLimiter(enabled: Boolean, threshold: Float, ratio: Float, postGainDb: Float, releaseMs: Float) {
        lim = Lim(
            enabled,
            threshold.toDouble().coerceIn(-30.0, 0.0),
            ratio.toDouble().coerceIn(1.0, 50.0),
            db(postGainDb.toDouble().coerceIn(-12.0, 12.0)),
            coeff(releaseMs.toDouble().coerceIn(20.0, 1000.0))
        )
    }

    // ---- filters ----
    private class Biquad {
        private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0
        private var a1 = 0.0; private var a2 = 0.0
        private var z1 = 0.0; private var z2 = 0.0

        /** type: 0 low-pass, 1 high-pass, 2 all-pass. Butterworth Q. */
        fun set(type: Int, hz: Double, sr: Double) {
            val w = 2.0 * PI * hz / sr
            val c = cos(w)
            val alpha = sin(w) / sqrt(2.0)
            val a0 = 1.0 + alpha
            when (type) {
                0 -> { b0 = (1.0 - c) / 2.0; b1 = 1.0 - c; b2 = b0 }
                1 -> { b0 = (1.0 + c) / 2.0; b1 = -(1.0 + c); b2 = b0 }
                else -> { b0 = 1.0 - alpha; b1 = -2.0 * c; b2 = 1.0 + alpha }
            }
            b0 /= a0; b1 /= a0; b2 /= a0
            a1 = -2.0 * c / a0
            a2 = (1.0 - alpha) / a0
        }

        fun run(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }

        fun reset() { z1 = 0.0; z2 = 0.0 }
    }

    /** Per channel filter set. */
    private class Split {
        val sub = Biquad()
        val midLp = Array(2) { Biquad() }; val midHp = Array(2) { Biquad() }
        val loLp = Array(2) { Biquad() }; val loHp = Array(2) { Biquad() }
        val hiLp = Array(2) { Biquad() }; val hiHp = Array(2) { Biquad() }
        val apLow = Biquad(); val apHigh = Biquad()
        val band = DoubleArray(4)

        fun set(f: DoubleArray, sr: Double) {
            sub.set(1, 18.0, sr)
            for (i in 0..1) {
                loLp[i].set(0, f[0], sr); loHp[i].set(1, f[0], sr)
                midLp[i].set(0, f[1], sr); midHp[i].set(1, f[1], sr)
                hiLp[i].set(0, f[2], sr); hiHp[i].set(1, f[2], sr)
            }
            apLow.set(2, f[2], sr)
            apHigh.set(2, f[0], sr)
        }

        fun run(input: Double) {
            val x = sub.run(input)
            val low = apLow.run(midLp[1].run(midLp[0].run(x)))
            val high = apHigh.run(midHp[1].run(midHp[0].run(x)))
            band[0] = loLp[1].run(loLp[0].run(low))
            band[1] = loHp[1].run(loHp[0].run(low))
            band[2] = hiLp[1].run(hiLp[0].run(high))
            band[3] = hiHp[1].run(hiHp[0].run(high))
        }

        fun reset() {
            sub.reset(); apLow.reset(); apHigh.reset()
            for (i in 0..1) {
                loLp[i].reset(); loHp[i].reset(); midLp[i].reset()
                midHp[i].reset(); hiLp[i].reset(); hiHp[i].reset()
            }
        }
    }

    private val left = Split()
    private val right = Split()
    private val grDb = DoubleArray(4)

    // ---- limiter state ----
    private val look = (sr * 0.005).toInt().coerceAtLeast(8)
    private val holdFrames = (sr * 0.040).toInt()
    private val ceiling = db(-0.3)
    private val delayL = DoubleArray(look)
    private val delayR = DoubleArray(look)
    private var pos = 0
    // Sliding minimum of the required gain over the look-ahead window.
    private val qGain = DoubleArray(look + 2)
    private val qFrame = LongArray(look + 2)
    private var qHead = 0
    private var qSize = 0
    private var frame = 0L
    // Held/released gain, then averaged over the window to ramp the attack.
    private var env = 1.0
    private var hold = 0
    private val avg = DoubleArray(look) { 1.0 }
    private var avgSum = look.toDouble()
    private val histL = DoubleArray(4)
    private val histR = DoubleArray(4)

    fun reset() {
        left.reset(); right.reset(); grDb.fill(0.0)
        delayL.fill(0.0); delayR.fill(0.0); avg.fill(1.0); histL.fill(0.0); histR.fill(0.0)
        avgSum = look.toDouble(); env = 1.0; hold = 0; pos = 0
        qHead = 0; qSize = 0; frame = 0L
    }

    fun process(buffer: FloatArray, size: Int = buffer.size) {
        val c = comp ?: return
        if (c !== applied) {
            val old = applied
            if (old == null || !old.cross.contentEquals(c.cross)) {
                left.set(c.cross, sr)
                right.set(c.cross, sr)
            }
            applied = c
        }
        val l = lim
        val n = size.coerceIn(0, buffer.size - buffer.size % 2)
        var i = 0
        while (i < n) {
            val inL = buffer[i]
            val inR = buffer[i + 1]
            // One NaN would stay inside the filters forever.
            left.run(if (inL.isFinite()) inL.toDouble() else 0.0)
            right.run(if (inR.isFinite()) inR.toDouble() else 0.0)

            var outL = 0.0
            var outR = 0.0
            for (b in 0 until 4) {
                val bl = left.band[b]
                val br = right.band[b]
                var g = 1.0
                if (c.enabled) {
                    val power = (bl * bl + br * br) * 0.5 * c.pre[b] * c.pre[b]
                    val level = 10.0 * log10(max(power, 1e-12))
                    val target = reduction(level - c.thr[b], c.ratio[b], c.knee[b])
                    val k = if (target < grDb[b]) c.attack[b] else c.release[b]
                    grDb[b] = target + (grDb[b] - target) * k
                    g = db(grDb[b]) * c.post[b]
                }
                outL += bl * g
                outR += br * g
            }
            limit(outL * l.post, outR * l.post, l, buffer, i)
            i += 2
        }
    }

    /** Gain change in dB (<= 0) with a continuous soft knee. */
    private fun reduction(over: Double, ratio: Double, knee: Double): Double {
        val slope = 1.0 / ratio - 1.0
        if (over <= -knee / 2.0) return 0.0
        if (over >= knee / 2.0) return slope * over
        val x = over + knee / 2.0
        return slope * x * x / (2.0 * knee)
    }

    private fun limit(inL: Double, inR: Double, l: Lim, out: FloatArray, at: Int) {
        val peak = max(truePeak(histL, inL), truePeak(histR, inR))
        var need = 1.0
        if (l.enabled && peak > 0.0) {
            val over = 20.0 * log10(peak) - l.thr
            if (over > 0.0) need = db(over / l.ratio - over)
            need = min(need, ceiling / peak)
        }

        // The sample being written leaves the delay `look` frames from now.
        val cap = qGain.size
        while (qSize > 0 && qGain[(qHead + qSize - 1) % cap] >= need) qSize--
        qGain[(qHead + qSize) % cap] = need
        qFrame[(qHead + qSize) % cap] = frame
        qSize++
        // Window covers the peak estimate too, which trails the input by 2 frames.
        while (qFrame[qHead] < frame - look) { qHead = (qHead + 1) % cap; qSize-- }
        frame++
        val floor = qGain[qHead]

        if (floor <= env) {
            env = floor
            hold = holdFrames
        } else if (hold > 0) {
            hold--
        } else {
            env = floor + (env - floor) * l.release
        }

        avgSum += env - avg[pos]
        avg[pos] = env
        var gain = avgSum / look

        val outL = delayL[pos]
        val outR = delayR[pos]
        delayL[pos] = inL
        delayR[pos] = inR
        pos++
        if (pos == look) {
            pos = 0
            var s = 0.0
            for (v in avg) s += v
            avgSum = s // no drift
        }

        if (!l.enabled) gain = 1.0
        var yl = outL * gain
        var yr = outR * gain
        if (l.enabled) {
            yl = yl.coerceIn(-ceiling, ceiling)
            yr = yr.coerceIn(-ceiling, ceiling)
        }
        out[at] = yl.toFloat()
        out[at + 1] = yr.toFloat()
    }

    /** Catmull-Rom estimate of the peak between the two middle samples. */
    private fun truePeak(h: DoubleArray, x: Double): Double {
        h[0] = h[1]; h[1] = h[2]; h[2] = h[3]; h[3] = x
        val p0 = h[0]; val p1 = h[1]; val p2 = h[2]; val p3 = h[3]
        var peak = max(abs(x), max(abs(p1), abs(p2)))
        var t = 0.25
        while (t < 1.0) {
            val v = 0.5 * (2.0 * p1 + (p2 - p0) * t +
                (2.0 * p0 - 5.0 * p1 + 4.0 * p2 - p3) * t * t +
                (3.0 * p1 - p0 - 3.0 * p2 + p3) * t * t * t)
            peak = max(peak, abs(v))
            t += 0.25
        }
        return peak
    }

    private fun db(v: Double) = 10.0.pow(v / 20.0)
    private fun coeff(ms: Double) = exp(-1.0 / (sr * ms / 1000.0))
}
