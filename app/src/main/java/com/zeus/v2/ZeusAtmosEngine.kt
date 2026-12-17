package com.zeus.v2

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign
import kotlin.math.tanh

/**
 * Stereo spatial widener (mid/side). It cannot recover Atmos objects from the
 * stereo capture. The mid (voice, kick, bass) keeps its place; only the side
 * signal above the bass is widened and given short delays for depth, so a mono
 * sum of the output equals the mono sum of the input (apart from the trim).
 * No allocations while processing.
 */
class ZeusAtmosEngine(private val sampleRate: Int = 44100) {
    var atmosImmersion: Float = 0.8f
        set(value) { field = value.coerceIn(0f, 1f) }

    private val delayA = (sampleRate * 0.0113f).toInt().coerceAtLeast(1)
    private val delayB = (sampleRate * 0.0191f).toInt().coerceAtLeast(2)
    private val delayLine = FloatArray(delayB + 1)
    private var index = 0

    private val bassAlpha = alpha(180f)
    private val airAlpha = alpha(6000f)
    private var sideLow1 = 0f
    private var sideLow2 = 0f
    private var ambienceLow = 0f
    private var amount = 0f
    private var shortScratch = FloatArray(0)

    private fun alpha(hz: Float): Float =
        1f - exp((-2.0 * Math.PI * hz / sampleRate).toFloat())

    /** Float32 interleaved stereo, in place. The master limiter handles peaks. */
    fun processAtmosPCM(pcmBuffer: FloatArray, size: Int = pcmBuffer.size) {
        val count = size.coerceIn(0, pcmBuffer.size - pcmBuffer.size % 2)
        val target = atmosImmersion
        var i = 0
        while (i < count) {
            amount += 0.001f * (target - amount)
            val left = pcmBuffer[i]
            val right = pcmBuffer[i + 1]
            val mid = (left + right) * 0.5f
            val side = (left - right) * 0.5f

            sideLow1 += bassAlpha * (side - sideLow1)
            val high1 = side - sideLow1
            sideLow2 += bassAlpha * (high1 - sideLow2)
            val sideHigh = high1 - sideLow2

            delayLine[index] = sideHigh
            val a = delayLine[(index - delayA + delayLine.size) % delayLine.size]
            val b = delayLine[(index - delayB + delayLine.size) % delayLine.size]
            index = (index + 1) % delayLine.size
            ambienceLow += airAlpha * ((a - b) - ambienceLow)

            val wideSide = side + sideHigh * (0.9f * amount) + ambienceLow * (0.35f * amount)
            val trim = 1f - 0.15f * amount
            pcmBuffer[i] = (mid + wideSide) * trim
            pcmBuffer[i + 1] = (mid - wideSide) * trim
            i += 2
        }
    }

    /** PCM16 path: there is no limiter after it, so clip softly here. */
    fun processAtmosPCM(pcmBuffer: ShortArray, size: Int = pcmBuffer.size) {
        val count = size.coerceIn(0, pcmBuffer.size - pcmBuffer.size % 2)
        if (shortScratch.size < count) shortScratch = FloatArray(count)
        for (i in 0 until count) shortScratch[i] = pcmBuffer[i] / 32768f
        processAtmosPCM(shortScratch, count)
        for (i in 0 until count) {
            pcmBuffer[i] = (softClip(shortScratch[i]) * 32767f).toInt().toShort()
        }
    }

    fun reset() {
        delayLine.fill(0f)
        index = 0
        sideLow1 = 0f
        sideLow2 = 0f
        ambienceLow = 0f
        amount = 0f
    }

    private fun softClip(x: Float): Float {
        val a = abs(x)
        if (a <= 0.90f) return x
        return sign(x) * (0.90f + 0.10f * tanh((a - 0.90f) / 0.10f))
    }
}
