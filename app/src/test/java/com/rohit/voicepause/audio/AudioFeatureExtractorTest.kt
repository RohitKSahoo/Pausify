package com.rohit.voicepause.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioFeatureExtractorTest {

    @Test
    fun emptyAndShortInputsAreSafe() {
        assertEquals(0, AudioFeatureExtractor.applyPreEmphasis(ShortArray(0)).size)
        assertEquals(0f, AudioFeatureExtractor.calculateZCR(ShortArray(0)), 0.0001f)
        assertEquals(0f, AudioFeatureExtractor.calculateZCR(shortArrayOf(100)), 0.0001f)
        assertEquals(0.0, AudioFeatureExtractor.calculateRmsDouble(ShortArray(0)), 0.0001)
        assertEquals(0, AudioFeatureExtractor.calculateRms(ShortArray(0)))
    }

    @Test
    fun rmsMatchesConstantAmplitudeSignal() {
        val frame = ShortArray(320) { 1000 }
        assertEquals(1000, AudioFeatureExtractor.calculateRms(frame))
        assertEquals(1000.0, AudioFeatureExtractor.calculateRmsDouble(frame), 0.001)
    }

    @Test
    fun zcrCountsSignChangesAccurately() {
        val alternating = ShortArray(100) { if (it % 2 == 0) 500 else -500 }
        assertEquals(0.99f, AudioFeatureExtractor.calculateZCR(alternating), 0.001f)

        val flatPositive = ShortArray(100) { 500 }
        assertEquals(0f, AudioFeatureExtractor.calculateZCR(flatPositive), 0.001f)
    }

    @Test
    fun preEmphasisAppliesCoefficient() {
        val out = AudioFeatureExtractor.applyPreEmphasis(shortArrayOf(1000, 1000))
        assertEquals(1000f, out[0], 0.01f)
        assertEquals(30f, out[1], 0.01f)
    }
}
