package com.rohit.voicepause.audio

import android.content.Context
import android.util.Log
import com.rohit.voicepause.BuildConfig
import com.rohit.voicepause.Settings
import org.tensorflow.lite.support.audio.TensorAudio
import org.tensorflow.lite.task.audio.classifier.AudioClassifier
import org.tensorflow.lite.task.core.BaseOptions
import java.util.Locale

/**
 * ML-based speech classifier using TFLite (YAMNet).
 * Provides a secondary validation layer to reduce false positives from VAD.
 */
class SpeechClassifier(context: Context) {

    companion object {
        private const val TAG = "VoicePause/ML"
        private const val MODEL_FILE = "yamnet.tflite"
        private const val MAX_RESULTS = 15

        // Strict labels for actual human speaking.
        private val SPEECH_LABELS = listOf("Speech", "Conversation", "Narration")
        private val EXCLUDED_SPEECH_LABELS = listOf("Speech synthesizer")

        // Non-speech human vocalizations and noises to reject.
        // Intentionally excludes "Music" so speaking while music plays still validates.
        private val IGNORE_LABELS = listOf(
            "Cough", "Sneeze", "Laughter", "Chuckle",
            "Throat clearing", "Sniff", "Screaming",
            "Shout", "Yell", "Crying", "Whistling",
            "Snoring", "Gasp", "Singing", "Humming",
            "Rapping", "Chant", "Yodeling", "Whimper",
            "Groan", "Grunt", "Burping", "Hiccup"
        )
    }

    private val appContext = context.applicationContext
    private val lock = Any()
    private var classifier: AudioClassifier? = null
    private var tensorAudio: TensorAudio? = null
    private var inputWindow: ShortArray? = null
    private var requiredSamples: Int = 0
    private var isInitialized = false
    private var consecutiveErrors = 0

    fun initialize(): Boolean {
        synchronized(lock) {
            if (isInitialized) return true

            return try {
                val options = AudioClassifier.AudioClassifierOptions.builder()
                    .setBaseOptions(
                        BaseOptions.builder()
                            .setNumThreads(2)
                            .build()
                    )
                    .setMaxResults(MAX_RESULTS)
                    .build()

                val createdClassifier = AudioClassifier.createFromFileAndOptions(
                    appContext,
                    MODEL_FILE,
                    options
                )
                val createdTensor = createdClassifier.createInputTensorAudio()
                val flatSize = createdTensor.tensorBuffer.flatSize.coerceAtLeast(1)

                classifier = createdClassifier
                tensorAudio = createdTensor
                requiredSamples = flatSize
                inputWindow = ShortArray(flatSize)
                consecutiveErrors = 0
                isInitialized = true

                Log.i(TAG, "ML Neural Filter Ready (requiredSamples=$flatSize)")
                true
            } catch (e: Exception) {
                Log.e(TAG, "ML Init Failed: ${e.message}", e)
                false
            }
        }
    }

    /**
     * Validates if the provided audio buffer contains actual human speech.
     *
     * @return true if speech is confirmed and not a cough/sneeze/singing/noise.
     */
    fun confirmSpeech(audioData: ShortArray): Boolean {
        if (audioData.isEmpty()) return false

        synchronized(lock) {
            val currentClassifier = classifier
            val currentTensor = tensorAudio
            val window = inputWindow
            if (!isInitialized || currentClassifier == null || currentTensor == null || window == null) {
                return true // Fallback to VAD-only mode
            }

            return try {
                // Fill full window with the most recent audio (zero-padded on the left if short)
                // so stale samples from an earlier utterance never leak across reused TensorAudio.
                window.fill(0)
                if (audioData.size >= requiredSamples) {
                    System.arraycopy(
                        audioData,
                        audioData.size - requiredSamples,
                        window,
                        0,
                        requiredSamples
                    )
                } else {
                    System.arraycopy(
                        audioData,
                        0,
                        window,
                        requiredSamples - audioData.size,
                        audioData.size
                    )
                }

                currentTensor.load(window)

                val results = currentClassifier.classify(currentTensor)
                val allCategories = results?.flatMap { it.categories } ?: emptyList()

                val speechCategory = allCategories
                    .filter { cat ->
                        SPEECH_LABELS.any { cat.label.contains(it, ignoreCase = true) } &&
                            EXCLUDED_SPEECH_LABELS.none { cat.label.contains(it, ignoreCase = true) }
                    }
                    .maxByOrNull { it.score }
                val speechScore = speechCategory?.score ?: 0f

                val ignoreCategory = allCategories
                    .filter { cat -> IGNORE_LABELS.any { cat.label.contains(it, ignoreCase = true) } }
                    .maxByOrNull { it.score }
                val ignoreScore = ignoreCategory?.score ?: 0f

                val threshold = Settings.getMlConfidenceThreshold(appContext)
                val isConfirmed = speechScore >= threshold && speechScore > ignoreScore
                consecutiveErrors = 0

                if (BuildConfig.DEBUG) {
                    if (isConfirmed) {
                        Log.d(
                            TAG,
                            String.format(
                                Locale.US,
                                "[ML] CONFIRMED: Speech(%.2f) > Ignore(%.2f)",
                                speechScore,
                                ignoreScore
                            )
                        )
                    } else if (ignoreScore > speechScore && ignoreScore > 0.1f) {
                        Log.d(
                            TAG,
                            String.format(
                                Locale.US,
                                "[ML] REJECTED: Likely %s (%.2f)",
                                ignoreCategory?.label ?: "unknown",
                                ignoreScore
                            )
                        )
                    } else if (speechScore < threshold) {
                        Log.d(
                            TAG,
                            String.format(Locale.US, "[ML] REJECTED: Low confidence (%.2f)", speechScore)
                        )
                    }
                }

                isConfirmed
            } catch (e: Exception) {
                consecutiveErrors++
                Log.e(TAG, "Inference Error (#$consecutiveErrors): ${e.message}", e)
                true // Fail-open fallback so transient ML errors don't silence pause detection
            }
        }
    }

    fun release() {
        synchronized(lock) {
            classifier?.close()
            classifier = null
            tensorAudio = null
            inputWindow = null
            requiredSamples = 0
            consecutiveErrors = 0
            isInitialized = false
            Log.i(TAG, "ML Filter Released")
        }
    }
}
