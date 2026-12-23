package com.rohit.voicepause.audio

import android.content.Context
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.rohit.voicepause.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

class SpeakerVerifier(private val context: Context) {

    companion object {
        private const val TAG = "VoicePause/SpeakerVer"
        private const val MODEL_FILE = "speaker.onnx"
        const val MIN_SAMPLES = 8000
        const val IDEAL_SAMPLES = 24000 // 1.5 seconds at 16kHz
    }

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private val scope = CoroutineScope(Dispatchers.Default)
    private val isVerifying = AtomicBoolean(false)

    fun initialize(): Boolean {
        return try {
            ortEnv = OrtEnvironment.getEnvironment()
            val sessionOptions = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
                try {
                    addNnapi()
                    Log.i(TAG, "NNAPI acceleration requested for ONNX speaker verification")
                } catch (e: Exception) {
                    Log.d(TAG, "NNAPI unavailable or unsupported on this device: ${e.message}")
                }
            }
            val modelBytes = context.assets.open(MODEL_FILE).readBytes()
            ortSession = ortEnv?.createSession(modelBytes, sessionOptions)
            Log.i(TAG, "ONNX Speaker Model loaded successfully (${modelBytes.size / 1024} KB)")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load ONNX model: ${e.message}")
            false
        }
    }

    /**
     * Verifies if the speaker in the audio buffer matches the enrolled user.
     * Guarded against concurrent runs to minimize CPU and battery footprint.
     */
    fun verify(audioBuffer: ShortArray, onResult: (Boolean) -> Unit) {
        if (!Settings.isSpeakerVerificationEnabled(context)) {
            onResult(true) // Fallback: allow all speech if disabled
            return
        }

        val userEmbedding = Settings.getUserEmbedding(context)
        if (userEmbedding == null || ortSession == null) {
            Log.d(TAG, "Fallback: No user embedding enrolled or model not loaded")
            onResult(true) // Fallback to Plan 1 (speech detection without voice filter)
            return
        }

        // Drop frame if an inference is already running
        if (!isVerifying.compareAndSet(false, true)) {
            Log.d(TAG, "Skipping frame: verification already in flight")
            return
        }

        scope.launch {
            val startTime = System.currentTimeMillis()
            var isUser = true
            try {
                val currentEmbedding = generateEmbedding(audioBuffer)
                if (currentEmbedding != null) {
                    val similarity = calculateCosineSimilarity(currentEmbedding, userEmbedding)
                    val threshold = Settings.getSpeakerThreshold(context)
                    val accepted = similarity >= threshold
                    
                    val latencyMs = System.currentTimeMillis() - startTime
                    val status = if (accepted) "ACCEPT" else "REJECT"
                    Log.i(TAG, "[SPK] similarity=%.2f (thresh=%.2f, latency=%dms) → %s".format(similarity, threshold, latencyMs, status))
                    
                    isUser = accepted
                } else {
                    Log.w(TAG, "[SPK] Embedding generation failed, fallback to ACCEPT")
                    isUser = true
                }
            } catch (e: Exception) {
                Log.e(TAG, "Inference error: ${e.message}")
                isUser = true // Fallback
            } finally {
                isVerifying.set(false)
            }

            withContext(Dispatchers.Main) {
                onResult(isUser)
            }
        }
    }

    /**
     * Generates a normalized 192-dimensional embedding for the provided audio buffer.
     * Compatible with the ECAPA-TDNN ONNX model architecture.
     */
    fun generateEmbedding(audioBuffer: ShortArray): FloatArray? {
        val session = ortSession ?: return null
        val env = ortEnv ?: return null

        // 1. Preprocess: Pad/Trim to IDEAL_SAMPLES (24000) and normalize PCM to [-1.0, 1.0]
        val processedBuffer = FloatArray(IDEAL_SAMPLES)
        for (i in 0 until IDEAL_SAMPLES) {
            if (i < audioBuffer.size) {
                processedBuffer[i] = audioBuffer[i].toFloat() / 32768f
            } else {
                processedBuffer[i] = 0f
            }
        }

        // 2. Prepare Input Tensors:
        // 'wav': shape [1, 24000] (raw audio)
        // 'lens': shape [1] (proportion of audio, 1.0 = full frame)
        val wavShape = longArrayOf(1, IDEAL_SAMPLES.toLong())
        val wavTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(processedBuffer), wavShape)
        
        val lensShape = longArrayOf(1)
        val lensTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(1.0f)), lensShape)

        val inputs = HashMap<String, OnnxTensor>()
        inputs["wav"] = wavTensor
        inputs["lens"] = lensTensor

        return try {
            val output = session.run(inputs)
            val rawValue = output[0].value
            val rawEmbedding: FloatArray? = when (rawValue) {
                is Array<*> -> {
                    val first = rawValue.firstOrNull()
                    when (first) {
                        is Array<*> -> (first.firstOrNull() as? FloatArray)
                        is FloatArray -> first
                        else -> null
                    }
                }
                else -> null
            }

            if (rawEmbedding != null && rawEmbedding.isNotEmpty()) {
                normalizeVector(rawEmbedding)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "ONNX Inference failed: ${e.message}")
            null
        } finally {
            wavTensor.close()
            lensTensor.close()
        }
    }

    /**
     * Computes the cosine similarity between two L2-normalized vectors via dot product.
     */
    fun calculateCosineSimilarity(vec1: FloatArray, vec2: FloatArray): Float {
        if (vec1.size != vec2.size || vec1.isEmpty()) return 0f
        var dotProduct = 0f
        for (i in vec1.indices) {
            dotProduct += vec1[i] * vec2[i]
        }
        return dotProduct
    }

    private fun normalizeVector(vec: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vec) {
            sumSq += v * v
        }
        val norm = sqrt(sumSq).toFloat()
        if (norm <= 1e-6f) return vec

        val normalized = FloatArray(vec.size)
        for (i in vec.indices) {
            normalized[i] = vec[i] / norm
        }
        return normalized
    }

    fun release() {
        ortSession?.close()
        ortEnv?.close()
        ortSession = null
        ortEnv = null
    }
}
