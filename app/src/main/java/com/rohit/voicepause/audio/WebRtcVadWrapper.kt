package com.rohit.voicepause.audio

import com.konovalov.vad.webrtc.VadWebRTC
import com.konovalov.vad.webrtc.config.FrameSize
import com.konovalov.vad.webrtc.config.Mode
import com.konovalov.vad.webrtc.config.SampleRate

/**
 * Voice Activity Detector backed by native WebRTC GMM VAD (com.github.gkonovalov.android-vad:webrtc).
 *
 * Falls back cleanly to a mode-scaled energy + ZCR heuristic when native libraries are
 * unavailable (e.g., host JVM unit tests).
 */
class WebRtcVadWrapper {

    companion object {
        private const val MIN_MODE = 0
        private const val MAX_MODE = 3

        private const val IMPULSE_SPIKE_MULTIPLIER = 8.0
        private const val SPEECH_CORE_ZCR_MIN = 0.02f
        private const val SPEECH_CORE_ZCR_MAX = 0.16f
    }

    private val lock = Any()
    @Volatile
    private var initialized = false
    @Volatile
    private var aggressiveness = 2
    private var sampleRateHz = AudioCapture.SAMPLE_RATE
    private var nativeVad: VadWebRTC? = null
    private var lastRms = 0.0

    fun initialize(sampleRate: Int, aggressiveness: Int = 2): Boolean {
        synchronized(lock) {
            closeNative()
            sampleRateHz = sampleRate
            this.aggressiveness = aggressiveness.coerceIn(MIN_MODE, MAX_MODE)
            lastRms = 0.0
            nativeVad = createNativeVad(sampleRateHz, this.aggressiveness)
            initialized = true
            return true
        }
    }

    fun setAggressiveness(mode: Int) {
        val clamped = mode.coerceIn(MIN_MODE, MAX_MODE)
        synchronized(lock) {
            if (clamped == aggressiveness && nativeVad != null) return
            aggressiveness = clamped
            if (initialized && nativeVad != null) {
                closeNative()
                nativeVad = createNativeVad(sampleRateHz, clamped)
            }
        }
    }

    fun processFrame(audioFrame: ShortArray): Boolean {
        check(initialized) { "WebRtcVadWrapper is not initialized" }
        if (audioFrame.isEmpty()) return false

        synchronized(lock) {
            val vad = nativeVad
            if (vad != null && audioFrame.size == AudioCapture.FRAME_SIZE_SAMPLES) {
                return try {
                    vad.isSpeech(audioFrame)
                } catch (_: Throwable) {
                    processFallbackHeuristic(audioFrame)
                }
            }
            return processFallbackHeuristic(audioFrame)
        }
    }

    fun isReady(): Boolean = initialized

    fun destroy() {
        synchronized(lock) {
            initialized = false
            lastRms = 0.0
            closeNative()
        }
    }

    private fun createNativeVad(sampleRate: Int, mode: Int): VadWebRTC? {
        // FrameSize.FRAME_SIZE_320 corresponds to 20ms frames at 16kHz.
        if (sampleRate != AudioCapture.SAMPLE_RATE) return null
        val vadMode = when (mode) {
            0 -> Mode.NORMAL
            1 -> Mode.LOW_BITRATE
            2 -> Mode.AGGRESSIVE
            else -> Mode.VERY_AGGRESSIVE
        }
        return try {
            VadWebRTC(
                sampleRate = SampleRate.SAMPLE_RATE_16K,
                frameSize = FrameSize.FRAME_SIZE_320,
                mode = vadMode
            )
        } catch (_: Throwable) {
            // Host JVM unit tests or unsupported architectures fall back to heuristic VAD.
            null
        }
    }

    private fun closeNative() {
        try {
            nativeVad?.close()
        } catch (_: Throwable) {
            // Ignore close errors during teardown
        }
        nativeVad = null
    }

    private fun processFallbackHeuristic(audioFrame: ShortArray): Boolean {
        val rms = AudioFeatureExtractor.calculateRmsDouble(audioFrame)
        val zcr = AudioFeatureExtractor.calculateZCR(audioFrame)

        val energyThreshold = when (aggressiveness) {
            0 -> 100.0
            1 -> 160.0
            2 -> 240.0
            else -> 340.0
        }
        val zcrMin = when (aggressiveness) {
            0 -> 0.01f
            1 -> 0.015f
            2 -> 0.02f
            else -> 0.025f
        }
        val zcrMax = when (aggressiveness) {
            0 -> 0.24f
            1 -> 0.20f
            2 -> 0.18f
            else -> 0.16f
        }

        if (rms < energyThreshold) {
            lastRms = rms
            return false
        }

        val isExtremeSpike = lastRms > energyThreshold && rms > lastRms * IMPULSE_SPIKE_MULTIPLIER
        val inSpeechCoreZcr = zcr in SPEECH_CORE_ZCR_MIN..SPEECH_CORE_ZCR_MAX
        if (isExtremeSpike && !inSpeechCoreZcr) {
            lastRms = rms
            return false
        }

        lastRms = rms
        return zcr in zcrMin..zcrMax
    }
}
