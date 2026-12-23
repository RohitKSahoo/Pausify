package com.rohit.voicepause.audio

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * High-performance audio capture for real-time voice activity detection.
 *
 * Captures 16kHz mono PCM audio in 20ms frames using VOICE_RECOGNITION source
 * and monotonic timestamps.
 */
class AudioCapture {

    companion object {
        private const val TAG = "AudioCapture"

        const val SAMPLE_RATE = 16000
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        const val FRAME_DURATION_MS = 20

        // 16kHz * 20ms = 320 samples (640 bytes)
        const val FRAME_SIZE_SAMPLES = (SAMPLE_RATE * FRAME_DURATION_MS) / 1000
        const val FRAME_SIZE_BYTES = FRAME_SIZE_SAMPLES * 2

        private const val ZERO_READ_SLEEP_MS = 5L
        private const val MAX_CONSECUTIVE_ZERO_READS = 200 // ~1s stalled HAL
    }

    interface AudioFrameListener {
        fun onAudioFrame(audioFrame: ShortArray, timestamp: Long)
        fun onCaptureError(error: String)
    }

    @Volatile
    private var audioRecord: AudioRecord? = null
    private var captureThread: Thread? = null
    private val isCapturing = AtomicBoolean(false)
    @Volatile
    private var frameListener: AudioFrameListener? = null
    private var bufferSizeBytes = 0

    fun initialize(listener: AudioFrameListener): Boolean {
        if (isCapturing.get()) {
            Log.w(TAG, "Audio capture already running")
            return false
        }

        // Prevent leaking native AudioRecord handles on re-initialization / retry.
        cleanup()
        frameListener = listener

        try {
            val minBufferSize = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT
            )

            if (minBufferSize == AudioRecord.ERROR_BAD_VALUE || minBufferSize == AudioRecord.ERROR) {
                Log.e(TAG, "Invalid audio configuration")
                frameListener?.onCaptureError("Invalid audio configuration")
                return false
            }

            bufferSizeBytes = maxOf(minBufferSize, FRAME_SIZE_BYTES * 4)

            var record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT,
                bufferSizeBytes
            )

            // Fallback to MIC only if VOICE_RECOGNITION fails to initialize on exotic hardware.
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                Log.w(TAG, "VOICE_RECOGNITION init failed, falling back to MIC")
                record = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    CHANNEL_CONFIG,
                    AUDIO_FORMAT,
                    bufferSizeBytes
                )
            }

            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                Log.e(TAG, "AudioRecord initialization failed")
                frameListener?.onCaptureError("AudioRecord initialization failed")
                return false
            }

            audioRecord = record
            Log.d(TAG, "AudioCapture initialized: ${SAMPLE_RATE}Hz, buffer=${bufferSizeBytes}bytes")
            return true
        } catch (e: SecurityException) {
            Log.e(TAG, "Microphone permission denied", e)
            frameListener?.onCaptureError("Microphone permission denied")
            cleanup()
            return false
        } catch (e: Exception) {
            Log.e(TAG, "AudioCapture initialization failed", e)
            frameListener?.onCaptureError("AudioCapture initialization failed: ${e.message}")
            cleanup()
            return false
        }
    }

    fun startCapture(): Boolean {
        val record = audioRecord
        if (record == null) {
            Log.e(TAG, "AudioRecord not initialized")
            frameListener?.onCaptureError("AudioRecord not initialized")
            return false
        }

        if (isCapturing.get()) {
            Log.w(TAG, "Audio capture already running")
            return true
        }

        return try {
            record.startRecording()

            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                Log.e(TAG, "Failed to start audio recording")
                frameListener?.onCaptureError("Failed to start audio recording")
                false
            } else {
                isCapturing.set(true)
                captureThread = Thread(::captureLoop, "AudioCaptureThread").apply {
                    start()
                }
                Log.d(TAG, "Audio capture started")
                true
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start audio capture", e)
            frameListener?.onCaptureError("Failed to start capture: ${e.message}")
            isCapturing.set(false)
            false
        }
    }

    fun stopCapture() {
        if (!isCapturing.getAndSet(false)) {
            return
        }

        Log.d(TAG, "Stopping audio capture")

        // Stop AudioRecord BEFORE joining so any blocked native read() returns promptly.
        try {
            audioRecord?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping AudioRecord", e)
        }

        captureThread?.let { thread ->
            try {
                thread.join(1_000L)
                if (thread.isAlive) {
                    Log.w(TAG, "Capture thread did not stop gracefully")
                    thread.interrupt()
                }
            } catch (e: InterruptedException) {
                Log.w(TAG, "Interrupted while waiting for capture thread")
                Thread.currentThread().interrupt()
            }
        }
        captureThread = null

        Log.d(TAG, "Audio capture stopped")
    }

    fun release() {
        stopCapture()
        cleanup()
        frameListener = null
        Log.d(TAG, "AudioCapture released")
    }

    fun isCapturing(): Boolean = isCapturing.get()

    private fun captureLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        Log.d(TAG, "Audio capture loop started")

        val tempBuffer = ShortArray(FRAME_SIZE_SAMPLES * 2)
        var samplesInBuffer = 0
        var consecutiveZeroReads = 0
        var lastEmittedTimestamp = 0L

        try {
            while (isCapturing.get()) {
                val record = audioRecord ?: break

                val samplesRead = record.read(
                    tempBuffer,
                    samplesInBuffer,
                    tempBuffer.size - samplesInBuffer
                )

                when {
                    samplesRead > 0 -> {
                        consecutiveZeroReads = 0
                        samplesInBuffer += samplesRead
                        val now = SystemClock.elapsedRealtime()
                        val framesReady = samplesInBuffer / FRAME_SIZE_SAMPLES
                        // Spread timestamps across a multi-frame read burst so FSM duration math stays accurate.
                        var frameTimestamp = maxOf(
                            lastEmittedTimestamp + FRAME_DURATION_MS,
                            now - (framesReady - 1L).coerceAtLeast(0L) * FRAME_DURATION_MS
                        )

                        while (samplesInBuffer >= FRAME_SIZE_SAMPLES) {
                            val frame = tempBuffer.copyOfRange(0, FRAME_SIZE_SAMPLES)

                            val remainingSamples = samplesInBuffer - FRAME_SIZE_SAMPLES
                            if (remainingSamples > 0) {
                                System.arraycopy(
                                    tempBuffer, FRAME_SIZE_SAMPLES,
                                    tempBuffer, 0,
                                    remainingSamples
                                )
                            }
                            samplesInBuffer = remainingSamples

                            lastEmittedTimestamp = frameTimestamp
                            frameListener?.onAudioFrame(frame, frameTimestamp)
                            frameTimestamp += FRAME_DURATION_MS
                        }
                    }

                    samplesRead == AudioRecord.ERROR_INVALID_OPERATION -> {
                        if (isCapturing.get()) {
                            Log.e(TAG, "AudioRecord invalid operation")
                            frameListener?.onCaptureError("AudioRecord invalid operation")
                        }
                        break
                    }

                    samplesRead == AudioRecord.ERROR_BAD_VALUE -> {
                        Log.e(TAG, "AudioRecord bad value")
                        frameListener?.onCaptureError("AudioRecord bad value")
                        break
                    }

                    samplesRead == AudioRecord.ERROR_DEAD_OBJECT -> {
                        Log.e(TAG, "AudioRecord dead object")
                        frameListener?.onCaptureError("AudioRecord dead object")
                        break
                    }

                    samplesRead == 0 -> {
                        consecutiveZeroReads++
                        if (consecutiveZeroReads >= MAX_CONSECUTIVE_ZERO_READS) {
                            Log.e(TAG, "AudioRecord stalled returning 0 samples")
                            frameListener?.onCaptureError("Microphone stream stalled")
                            break
                        }
                        Thread.sleep(ZERO_READ_SLEEP_MS)
                    }

                    else -> {
                        Log.w(TAG, "Unexpected AudioRecord.read() result: $samplesRead")
                    }
                }
            }
        } catch (e: InterruptedException) {
            Log.d(TAG, "Capture loop interrupted")
        } catch (e: Exception) {
            if (isCapturing.get()) {
                Log.e(TAG, "Error in capture loop", e)
                frameListener?.onCaptureError("Capture loop error: ${e.message}")
            }
        }

        Log.d(TAG, "Audio capture loop ended")
    }

    private fun cleanup() {
        val record = audioRecord
        audioRecord = null
        try {
            record?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing AudioRecord", e)
        }
    }
}
