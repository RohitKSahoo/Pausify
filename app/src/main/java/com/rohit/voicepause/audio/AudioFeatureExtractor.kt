package com.rohit.voicepause.audio

import kotlin.math.sqrt

/**
 * Deterministic DSP features extracted from raw 16-bit PCM frames.
 */
object AudioFeatureExtractor {

    /**
     * Pre-emphasis filter: y[n] = x[n] - 0.97 * x[n-1]
     * Boosts high frequencies where speech consonants (s, t, f) live.
     */
    fun applyPreEmphasis(samples: ShortArray): FloatArray {
        if (samples.isEmpty()) return FloatArray(0)
        val output = FloatArray(samples.size)
        output[0] = samples[0].toFloat()
        for (i in 1 until samples.size) {
            output[i] = samples[i] - 0.97f * samples[i - 1]
        }
        return output
    }

    /**
     * Zero Crossing Rate (ZCR): how often the signal crosses 0 per sample.
     * Speech: moderate ZCR. Thumps: very low ZCR. White noise/hiss: very high ZCR.
     */
    fun calculateZCR(samples: ShortArray): Float {
        if (samples.size < 2) return 0f
        var crossings = 0
        for (i in 1 until samples.size) {
            val curr = samples[i]
            val prev = samples[i - 1]
            if ((curr >= 0 && prev < 0) || (curr < 0 && prev >= 0)) {
                crossings++
            }
        }
        return crossings.toFloat() / samples.size
    }

    fun calculateRmsDouble(samples: ShortArray): Double {
        if (samples.isEmpty()) return 0.0
        var sum = 0.0
        for (s in samples) {
            sum += s.toDouble() * s.toDouble()
        }
        return sqrt(sum / samples.size)
    }

    fun calculateRms(samples: ShortArray): Int = calculateRmsDouble(samples).toInt()
}
