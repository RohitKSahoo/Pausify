package com.rohit.voicepause.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class WebRtcVadWrapperTest {

    private fun speechLikeSineFrame(amplitude: Double, frequencyHz: Double = 400.0): ShortArray {
        val sampleRate = 16000.0
        return ShortArray(320) { i ->
            (amplitude * sin(2.0 * PI * frequencyHz * i / sampleRate)).toInt().toShort()
        }
    }

    @Test(expected = IllegalStateException::class)
    fun processFrameThrowsWhenUninitialized() {
        val vad = WebRtcVadWrapper()
        vad.processFrame(ShortArray(320))
    }

    @Test
    fun silenceAndEmptyFramesReturnFalse() {
        val vad = WebRtcVadWrapper()
        vad.initialize(16000, aggressiveness = 1)
        assertFalse(vad.processFrame(ShortArray(0)))
        assertFalse(vad.processFrame(ShortArray(320)))
    }

    @Test
    fun aggressivenessScalesEnergyThreshold() {
        val vad = WebRtcVadWrapper()
        // Peak ~300 -> RMS ~212 (above mode 0/1 thresholds, below mode 2/3 thresholds)
        val softSpeech = speechLikeSineFrame(amplitude = 300.0)

        vad.initialize(16000, aggressiveness = 0)
        assertTrue(vad.processFrame(softSpeech))

        vad.setAggressiveness(3)
        assertFalse(vad.processFrame(softSpeech))
    }

    @Test
    fun loudSpeechOnsetAfterQuietBackgroundIsNotClipped() {
        val vad = WebRtcVadWrapper()
        vad.initialize(16000, aggressiveness = 2)

        val quietFrame = speechLikeSineFrame(amplitude = 260.0)
        val loudOnset = speechLikeSineFrame(amplitude = 4000.0)

        // Warm up lastRms then jump sharply into speech-like ZCR
        vad.processFrame(quietFrame)
        assertTrue(vad.processFrame(loudOnset))
    }
}
