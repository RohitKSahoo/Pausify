package com.rohit.voicepause.audio

import android.content.Context
import android.util.Log
import com.rohit.voicepause.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.sqrt

class VoiceEnrollmentManager(
    private val context: Context,
    private val speakerVerifier: SpeakerVerifier
) : AudioCapture.AudioFrameListener {

    companion object {
        private const val TAG = "VoicePause/Enrollment"
        private const val ENROLLMENT_DURATION_MS = 20000L // 20s
        const val CHUNK_SIZE = SpeakerVerifier.IDEAL_SAMPLES // 24000 samples (1.5s at 16kHz)
        private const val ENERGY_THRESHOLD = 350 // Min energy to consider a chunk valid speech
        private const val MIN_REQUIRED_CHUNKS = 3
        private const val CONSISTENCY_THRESHOLD = 0.60f // Pairwise cosine similarity floor
    }

    private val audioCapture = AudioCapture()
    private val _status = MutableStateFlow<EnrollmentStatus>(EnrollmentStatus.Idle)
    val status = _status.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress = _progress.asStateFlow()

    private val _voiceEnergy = MutableStateFlow(0)
    val voiceEnergy = _voiceEnergy.asStateFlow()

    private val _chunkCount = MutableStateFlow(0)
    val chunkCount = _chunkCount.asStateFlow()

    private val collectedEmbeddings = mutableListOf<FloatArray>()
    
    private var audioAccumulator = ShortArray(CHUNK_SIZE * 2)
    private var accumulatorPtr = 0
    
    private var startTime = 0L
    private var enrollmentJob: Job? = null

    sealed class EnrollmentStatus {
        object Idle : EnrollmentStatus()
        object Recording : EnrollmentStatus()
        object Processing : EnrollmentStatus()
        object Success : EnrollmentStatus()
        data class Error(val message: String) : EnrollmentStatus()
    }

    fun startEnrollment() {
        if (speakerVerifier.generateEmbedding(ShortArray(CHUNK_SIZE)) == null) {
            _status.value = EnrollmentStatus.Error("Speaker model failed to initialize. Check assets/speaker.onnx.")
            return
        }

        if (!audioCapture.initialize(this)) {
            _status.value = EnrollmentStatus.Error("Microphone initialization failed.")
            return
        }

        if (!audioCapture.startCapture()) {
            _status.value = EnrollmentStatus.Error("Could not start microphone recording.")
            return
        }

        collectedEmbeddings.clear()
        accumulatorPtr = 0
        startTime = System.currentTimeMillis()
        _status.value = EnrollmentStatus.Recording
        _progress.value = 0f
        _chunkCount.value = 0
        _voiceEnergy.value = 0

        enrollmentJob = CoroutineScope(Dispatchers.Default).launch {
            while (System.currentTimeMillis() - startTime < ENROLLMENT_DURATION_MS) {
                val elapsed = System.currentTimeMillis() - startTime
                _progress.value = elapsed.toFloat() / ENROLLMENT_DURATION_MS
                delay(100)
            }
            stopAndProcess()
        }
    }

    fun stopEnrollment() {
        enrollmentJob?.cancel()
        stopAndProcess()
    }

    private fun stopAndProcess() {
        if (_status.value != EnrollmentStatus.Recording) return
        
        audioCapture.stopCapture()
        _status.value = EnrollmentStatus.Processing
        _voiceEnergy.value = 0

        CoroutineScope(Dispatchers.Default).launch {
            try {
                if (collectedEmbeddings.size < MIN_REQUIRED_CHUNKS) {
                    val msg = if (collectedEmbeddings.isEmpty()) {
                        "No voice detected. Please speak clearly at normal volume."
                    } else {
                        "Insufficient voice samples collected (${collectedEmbeddings.size}/$MIN_REQUIRED_CHUNKS). Please read longer/louder."
                    }
                    _status.value = EnrollmentStatus.Error(msg)
                    return@launch
                }

                // Enrollment Quality Gate: Pairwise similarity consistency check
                var pairCount = 0
                var totalSimilarity = 0.0
                for (i in 0 until collectedEmbeddings.size) {
                    for (j in i + 1 until collectedEmbeddings.size) {
                        totalSimilarity += speakerVerifier.calculateCosineSimilarity(
                            collectedEmbeddings[i],
                            collectedEmbeddings[j]
                        )
                        pairCount++
                    }
                }
                val avgSimilarity = if (pairCount > 0) (totalSimilarity / pairCount).toFloat() else 0f
                Log.i(TAG, "Enrollment consistency: avgPairwiseSim=%.3f across %d chunks".format(avgSimilarity, collectedEmbeddings.size))

                if (avgSimilarity < CONSISTENCY_THRESHOLD) {
                    _status.value = EnrollmentStatus.Error(
                        "Voice samples inconsistent (similarity=%.2f). Too much background noise or multiple voices. Please retry in a quieter room.".format(avgSimilarity)
                    )
                    return@launch
                }

                // Average embeddings and L2-normalize
                val avgEmbedding = averageEmbeddings(collectedEmbeddings)
                Settings.setUserEmbedding(context, avgEmbedding)
                Settings.setSpeakerVerificationEnabled(context, true)

                Log.i(TAG, "Enrollment complete! Enrolled voiceprint saved. Chunks: ${collectedEmbeddings.size}, consistency: %.2f".format(avgSimilarity))
                _status.value = EnrollmentStatus.Success
            } catch (e: Exception) {
                Log.e(TAG, "Enrollment processing failed", e)
                _status.value = EnrollmentStatus.Error("Enrollment processing failed: ${e.message}")
            }
        }
    }

    override fun onAudioFrame(audioFrame: ShortArray, timestamp: Long) {
        if (_status.value != EnrollmentStatus.Recording) return

        val rms = calculateRms(audioFrame)
        _voiceEnergy.value = rms

        // Fill accumulator efficiently
        val toCopy = minOf(audioFrame.size, audioAccumulator.size - accumulatorPtr)
        System.arraycopy(audioFrame, 0, audioAccumulator, accumulatorPtr, toCopy)
        accumulatorPtr += toCopy

        // Process chunk once enough samples have been buffered
        if (accumulatorPtr >= CHUNK_SIZE) {
            val chunk = audioAccumulator.copyOfRange(0, CHUNK_SIZE)
            
            // Shift remainder forward
            val remaining = accumulatorPtr - CHUNK_SIZE
            System.arraycopy(audioAccumulator, CHUNK_SIZE, audioAccumulator, 0, remaining)
            accumulatorPtr = remaining

            // Energy gate: ensure chunk contains audible speech, not silence
            val chunkRms = calculateRms(chunk)
            if (chunkRms > ENERGY_THRESHOLD) {
                val embedding = speakerVerifier.generateEmbedding(chunk)
                if (embedding != null) {
                    collectedEmbeddings.add(embedding)
                    _chunkCount.value = collectedEmbeddings.size
                    Log.d(TAG, "Collected voice chunk #${collectedEmbeddings.size} (RMS=$chunkRms)")
                }
            } else {
                Log.d(TAG, "Skipped low-energy chunk (RMS=$chunkRms)")
            }
        }
    }

    private fun calculateRms(frame: ShortArray): Int {
        var sum = 0.0
        for (s in frame) {
            sum += s * s
        }
        return sqrt(sum / frame.size).toInt()
    }

    override fun onCaptureError(error: String) {
        Log.e(TAG, "Capture Error: $error")
        _status.value = EnrollmentStatus.Error(error)
        audioCapture.stopCapture()
    }

    private fun averageEmbeddings(embeddings: List<FloatArray>): FloatArray {
        val size = embeddings[0].size
        val avg = FloatArray(size)
        for (emb in embeddings) {
            for (i in 0 until size) {
                avg[i] += emb[i]
            }
        }
        for (i in 0 until size) {
            avg[i] /= embeddings.size
        }

        // L2 normalize the averaged vector
        var sumSq = 0.0
        for (v in avg) {
            sumSq += v * v
        }
        val norm = sqrt(sumSq).toFloat()
        if (norm > 1e-6f) {
            for (i in 0 until size) {
                avg[i] /= norm
            }
        }
        return avg
    }
}
