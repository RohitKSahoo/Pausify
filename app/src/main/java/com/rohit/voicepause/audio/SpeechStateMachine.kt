package com.rohit.voicepause.audio

import android.util.Log
import kotlin.math.max

class SpeechStateMachine(
    private val vadWrapper: WebRtcVadWrapper,
    private val listener: SpeechStateListener
) {

    companion object {
        private const val TAG = "SpeechStateMachine"
        private const val DEFAULT_MIN_SPEECH_MS = 400L

        // Tolerate brief consonant closures/micro-pauses (20ms/frame)
        private const val PENDING_SILENCE_HANGOVER_FRAMES = 3  // 60ms
        private const val ACTIVE_SILENCE_HANGOVER_FRAMES = 6   // 120ms
    }

    interface SpeechStateListener {
        fun onSpeechStarted()
        fun onSpeechActive()
        fun onSpeechEnded()
    }

    private enum class State {
        IDLE,
        SPEECH_PENDING,
        SPEECH_ACTIVE
    }

    private var state = State.IDLE
    private var speechStartTime = 0L
    private var minSpeechDurationMs = DEFAULT_MIN_SPEECH_MS
    private var silenceFrames = 0

    fun configure(minSpeechMs: Long = minSpeechDurationMs) {
        minSpeechDurationMs = max(100L, minSpeechMs)
        Log.d(TAG, "Configured → minSpeechMs=$minSpeechDurationMs")
    }

    fun getMinSpeechMs(): Long = minSpeechDurationMs

    fun getSpeechStartTime(): Long = speechStartTime

    fun reset() {
        state = State.IDLE
        speechStartTime = 0L
        silenceFrames = 0
    }

    /**
     * Always invoke for every audio frame (including silence) so pending/active states
     * transition back to IDLE reliably.
     */
    fun processFrame(audioFrame: ShortArray, timestamp: Long, hasEnergy: Boolean = true) {
        val isSpeech = if (!hasEnergy) {
            false
        } else {
            try {
                vadWrapper.processFrame(audioFrame)
            } catch (e: Exception) {
                Log.e(TAG, "VAD error", e)
                false
            }
        }

        when (state) {
            State.IDLE -> {
                if (isSpeech) {
                    state = State.SPEECH_PENDING
                    speechStartTime = timestamp
                    silenceFrames = 0
                    Log.d(TAG, "→ SPEECH_PENDING")
                }
            }

            State.SPEECH_PENDING -> {
                if (isSpeech) {
                    silenceFrames = 0
                    if (timestamp - speechStartTime >= minSpeechDurationMs) {
                        state = State.SPEECH_ACTIVE
                        Log.d(TAG, "→ SPEECH_ACTIVE (confirmed)")
                        listener.onSpeechStarted()
                    }
                } else {
                    silenceFrames++
                    if (silenceFrames >= PENDING_SILENCE_HANGOVER_FRAMES) {
                        state = State.IDLE
                        speechStartTime = 0L
                        silenceFrames = 0
                        Log.d(TAG, "→ IDLE (pending cancelled)")
                    }
                }
            }

            State.SPEECH_ACTIVE -> {
                if (isSpeech) {
                    silenceFrames = 0
                    listener.onSpeechActive()
                } else {
                    silenceFrames++
                    if (silenceFrames >= ACTIVE_SILENCE_HANGOVER_FRAMES) {
                        state = State.IDLE
                        speechStartTime = 0L
                        silenceFrames = 0
                        Log.d(TAG, "→ IDLE (speech ended)")
                        listener.onSpeechEnded()
                    }
                }
            }
        }
    }
}
