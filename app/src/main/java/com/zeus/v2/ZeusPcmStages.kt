package com.zeus.v2

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Float32 input stage for the single PCM bus.
 * Applies preamp/headroom and the user's parametric EQ before bass generation.
 */
internal class ZeusPcmInputStage(private val sampleRate: Int) {
    private data class StereoFilter(val left: Filter, val right: Filter)

    private var filters: List<StereoFilter> = emptyList()
    private var inputGain = 1f
    private var cleanGain = 1f

    fun configure(
        settings: EqSettings,
        punch: Float,
        pipelineEnabled: Boolean,
        lowShelfEnabled: Boolean,
        peakEnabled: Boolean,
        highShelfEnabled: Boolean
    ) {
        setInputGain(settings, punch)
        configureEq(settings, pipelineEnabled, lowShelfEnabled, peakEnabled, highShelfEnabled)
    }

    fun setInputGain(settings: EqSettings, punch: Float) {
        val punchReserve = PunchControl.midBassGain(punch) * 0.65f
        val bassReserve = settings.bassAmount.coerceIn(0f, 100f) * 0.008f +
            settings.bassHarmonics.coerceIn(0f, 100f) * 0.003f
        // Hi-Res y Spatial: solo preamp/headroom, sin las reservas de Punch y Bass.
        cleanGain = dbToLinear(settings.preGain.coerceIn(-30f, 12f))
        inputGain = dbToLinear((settings.preGain - punchReserve - bassReserve).coerceIn(-30f, 12f))
    }

    fun configureEq(
        settings: EqSettings,
        pipelineEnabled: Boolean,
        lowShelfEnabled: Boolean,
        peakEnabled: Boolean,
        highShelfEnabled: Boolean
    ) {
        if (!pipelineEnabled) {
            filters = emptyList()
            return
        }

        val built = ArrayList<StereoFilter>(settings.bands.size)
        for (band in settings.bands) {
            if (!band.enabled || band.filterType == EqBand.FilterType.BYPASS) continue
            val allowed = when (band.filterType) {
                EqBand.FilterType.LOW_SHELF, EqBand.FilterType.LOW_PASS -> lowShelfEnabled
                EqBand.FilterType.HIGH_SHELF, EqBand.FilterType.HIGH_PASS -> highShelfEnabled
                EqBand.FilterType.PEAK, EqBand.FilterType.NOTCH, EqBand.FilterType.BAND_PASS -> peakEnabled
                EqBand.FilterType.BYPASS -> false
            }
            if (!allowed) continue
            val type = when (band.filterType) {
                EqBand.FilterType.LOW_SHELF -> Filter.Type.LOW_SHELF
                EqBand.FilterType.HIGH_SHELF -> Filter.Type.HIGH_SHELF
                EqBand.FilterType.PEAK -> Filter.Type.PEAK
                EqBand.FilterType.LOW_PASS -> Filter.Type.LOW_PASS
                EqBand.FilterType.HIGH_PASS -> Filter.Type.HIGH_PASS
                EqBand.FilterType.NOTCH -> Filter.Type.NOTCH
                EqBand.FilterType.BAND_PASS -> Filter.Type.BAND_PASS
                EqBand.FilterType.BYPASS -> continue
            }
            built += StereoFilter(
                Filter(band.frequency, band.gain, band.q, type, sampleRate),
                Filter(band.frequency, band.gain, band.q, type, sampleRate)
            )
        }
        filters = built
    }

    fun process(buffer: FloatArray, size: Int = buffer.size) {
        val n = size.coerceIn(0, buffer.size - buffer.size % 2)
        if (n < 2) return
        var i = 0
        while (i < n) {
            var left = (if (buffer[i].isFinite()) buffer[i] else 0f) * inputGain
            var right = (if (buffer[i + 1].isFinite()) buffer[i + 1] else 0f) * inputGain
            for (filter in filters) {
                left = filter.left.process(left)
                right = filter.right.process(right)
            }
            buffer[i] = left
            buffer[i + 1] = right
            i += 2
        }
    }

    /** Aplica preamp/headroom sin tocar el tono (sin EQ). */
    fun processGainOnly(buffer: FloatArray, size: Int = buffer.size) {
        val n = size.coerceIn(0, buffer.size - buffer.size % 2)
        for (i in 0 until n) buffer[i] *= cleanGain
    }

    fun reset() {
        filters.forEach { it.left.reset(); it.right.reset() }
    }

    private fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)

    private class Filter(
        frequency: Float,
        gainDb: Float,
        q: Float,
        type: Type,
        sampleRate: Int
    ) {
        enum class Type { PEAK, LOW_SHELF, HIGH_SHELF, LOW_PASS, HIGH_PASS, NOTCH, BAND_PASS }

        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var z1 = 0.0
        private var z2 = 0.0

        init {
            val sr = sampleRate.coerceIn(8000, 192000).toDouble()
            val fc = frequency.coerceIn(1f, (sr * 0.45).toFloat()).toDouble()
            val omega = 2.0 * Math.PI * fc / sr
            val sn = kotlin.math.sin(omega)
            val cs = kotlin.math.cos(omega)
            val qv = q.coerceIn(0.1f, 40f).toDouble()
            val alpha = sn / (2.0 * qv)
            val a = 10.0.pow(gainDb.coerceIn(-30f, 30f) / 40.0)
            val sqrtA = sqrt(a)
            val shelfSlope = q.coerceIn(0.1f, 10f).toDouble()
            val shelfTerm = ((a + 1.0 / a) * (1.0 / shelfSlope - 1.0) + 2.0).coerceAtLeast(0.0)
            val shelfAlpha = sn / 2.0 * sqrt(shelfTerm)
            val two = 2.0 * sqrtA * shelfAlpha

            when (type) {
                Type.PEAK -> {
                    b0 = 1.0 + alpha * a; b1 = -2.0 * cs; b2 = 1.0 - alpha * a
                    val a0 = 1.0 + alpha / a
                    a1 = -2.0 * cs; a2 = 1.0 - alpha / a
                    normalize(a0)
                }
                Type.LOW_SHELF -> {
                    b0 = a * ((a + 1.0) - (a - 1.0) * cs + two)
                    b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cs)
                    b2 = a * ((a + 1.0) - (a - 1.0) * cs - two)
                    val a0 = (a + 1.0) + (a - 1.0) * cs + two
                    a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cs)
                    a2 = (a + 1.0) + (a - 1.0) * cs - two
                    normalize(a0)
                }
                Type.HIGH_SHELF -> {
                    b0 = a * ((a + 1.0) + (a - 1.0) * cs + two)
                    b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cs)
                    b2 = a * ((a + 1.0) + (a - 1.0) * cs - two)
                    val a0 = (a + 1.0) - (a - 1.0) * cs + two
                    a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cs)
                    a2 = (a + 1.0) - (a - 1.0) * cs - two
                    normalize(a0)
                }
                Type.LOW_PASS -> {
                    b0 = (1.0 - cs) / 2.0; b1 = 1.0 - cs; b2 = (1.0 - cs) / 2.0
                    val a0 = 1.0 + alpha
                    a1 = -2.0 * cs; a2 = 1.0 - alpha
                    normalize(a0)
                }
                Type.HIGH_PASS -> {
                    b0 = (1.0 + cs) / 2.0; b1 = -(1.0 + cs); b2 = (1.0 + cs) / 2.0
                    val a0 = 1.0 + alpha
                    a1 = -2.0 * cs; a2 = 1.0 - alpha
                    normalize(a0)
                }
                Type.NOTCH -> {
                    b0 = 1.0; b1 = -2.0 * cs; b2 = 1.0
                    val a0 = 1.0 + alpha
                    a1 = -2.0 * cs; a2 = 1.0 - alpha
                    normalize(a0)
                }
                Type.BAND_PASS -> {
                    b0 = alpha; b1 = 0.0; b2 = -alpha
                    val a0 = 1.0 + alpha
                    a1 = -2.0 * cs; a2 = 1.0 - alpha
                    normalize(a0)
                }
            }
        }

        private fun normalize(a0: Double) {
            if (!a0.isFinite() || abs(a0) < 1e-12) {
                b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
            } else {
                b0 /= a0; b1 /= a0; b2 /= a0; a1 /= a0; a2 /= a0
            }
        }

        fun process(input: Float): Float {
            val x = input.toDouble()
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y.toFloat()
        }

        fun reset() { z1 = 0.0; z2 = 0.0 }
    }
}

/**
 * Stereo-linked 4x inter-sample peak limiter with a 5 ms lookahead buffer.
 * Catmull-Rom interpolation estimates peaks between samples; the same gain is
 * applied to L/R to preserve the stereo image. Fixed latency is about 5 ms.
 */
internal class ZeusPcmTruePeakLimiter(private val sampleRate: Int) {
    private val lookaheadFrames = (sampleRate * 0.005f).toInt().coerceAtLeast(1)
    private val delayFrames = lookaheadFrames + 2
    private var delayL = FloatArray(delayFrames)
    private var delayR = FloatArray(delayFrames)
    private var workL = FloatArray(0)
    private var workR = FloatArray(0)
    private var intervalPeaks = FloatArray(0)
    private var deque = IntArray(0)
    private var gain = 1f
    private var thresholdDb = -2.5f
    private var ratio = 20f
    private val hardCeilingLinear = dbToLinear(-0.3f)
    private var postGain = 1f
    private var releaseCoeff = exp(-1.0 / (sampleRate * 0.120)).toFloat()
    var enabled = true

    fun configure(settings: EqSettings) {
        enabled = settings.limiterEnabled
        thresholdDb = settings.limiterThreshold.coerceIn(-30f, 0f)
        ratio = settings.limiterRatio.coerceIn(1f, 50f)
        postGain = dbToLinear(settings.limiterPostGain.coerceIn(-12f, 12f))
        val releaseMs = settings.limiterRelease.coerceIn(20f, 1000f)
        releaseCoeff = exp(-1.0 / (sampleRate * (releaseMs / 1000.0))).toFloat()
    }

    fun process(buffer: FloatArray, size: Int = buffer.size) {
        val samples = size.coerceIn(0, buffer.size - buffer.size % 2)
        val frames = samples / 2
        if (frames == 0) return
        ensureCapacity(frames + delayFrames, frames + lookaheadFrames)

        System.arraycopy(delayL, 0, workL, 0, delayFrames)
        System.arraycopy(delayR, 0, workR, 0, delayFrames)
        var i = 0
        while (i < frames) {
            workL[delayFrames + i] = if (buffer[i * 2].isFinite()) buffer[i * 2] else 0f
            workR[delayFrames + i] = if (buffer[i * 2 + 1].isFinite()) buffer[i * 2 + 1] else 0f
            i++
        }

        val peakCount = frames + lookaheadFrames
        i = 0
        while (i < peakCount) {
            intervalPeaks[i] = maxOf(
                interpolatedPeak(workL, i) * postGain,
                interpolatedPeak(workR, i) * postGain
            )
            i++
        }

        // Seed the monotonic deque with the first lookahead window.
        var head = 0
        var tail = 0
        i = 0
        while (i <= lookaheadFrames && i < peakCount) {
            while (tail > head && intervalPeaks[deque[tail - 1]] <= intervalPeaks[i]) tail--
            deque[tail++] = i
            i++
        }

        i = 0
        while (i < frames) {
            while (head < tail && deque[head] < i) head++
            val peak = if (head < tail) intervalPeaks[deque[head]] else 0f
            val peakDb = 20f * log10(peak.coerceAtLeast(1e-9f))
            val overDb = peakDb - thresholdDb
            val softReductionDb = if (overDb > 0f) overDb - overDb / ratio else 0f
            val ratioGain = dbToLinear(-softReductionDb)
            val ceilingGain = if (peak > hardCeilingLinear) hardCeilingLinear / peak else 1f
            val target = if (enabled) minOf(ratioGain, ceilingGain) else 1f
            if (target < gain) gain = target
            else gain = releaseCoeff * gain + (1f - releaseCoeff)

            val outGain = if (enabled) postGain * gain else 1f
            buffer[i * 2] = workL[i] * outGain
            buffer[i * 2 + 1] = workR[i] * outGain

            val nextIndex = i + lookaheadFrames + 1
            if (nextIndex < peakCount) {
                if (tail >= deque.size) {
                    val active = tail - head
                    System.arraycopy(deque, head, deque, 0, active)
                    head = 0
                    tail = active
                }
                while (tail > head && intervalPeaks[deque[tail - 1]] <= intervalPeaks[nextIndex]) tail--
                deque[tail++] = nextIndex
            }
            i++
        }

        System.arraycopy(workL, frames, delayL, 0, delayFrames)
        System.arraycopy(workR, frames, delayR, 0, delayFrames)
    }

    fun reset() {
        delayL.fill(0f); delayR.fill(0f)
        gain = 1f
    }

    private fun ensureCapacity(workSize: Int, peakSize: Int) {
        if (workL.size < workSize) workL = FloatArray(workSize)
        if (workR.size < workSize) workR = FloatArray(workSize)
        if (intervalPeaks.size < peakSize) intervalPeaks = FloatArray(peakSize)
        if (deque.size < peakSize) deque = IntArray(peakSize)
    }

    private fun interpolatedPeak(data: FloatArray, index: Int): Float {
        val p0 = data[(index - 1).coerceAtLeast(0)]
        val p1 = data[index]
        val p2 = data[index + 1]
        val p3 = data[index + 2]
        var peak = maxOf(abs(p1), abs(p2))
        val t1 = 0.25f
        val t2 = 0.50f
        val t3 = 0.75f
        peak = maxOf(peak, abs(catmull(p0, p1, p2, p3, t1)))
        peak = maxOf(peak, abs(catmull(p0, p1, p2, p3, t2)))
        peak = maxOf(peak, abs(catmull(p0, p1, p2, p3, t3)))
        return peak
    }

    private fun catmull(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
        val t2 = t * t
        val t3 = t2 * t
        return 0.5f * (
            2f * p1 + (-p0 + p2) * t +
                (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 +
                (-p0 + 3f * p1 - 3f * p2 + p3) * t3
            )
    }

    private fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)
}
