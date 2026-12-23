package com.rohit.voicepause.audio

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.rohit.voicepause.Settings
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class VadProcessor :
    AudioCapture.AudioFrameListener,
    SpeechStateMachine.SpeechStateListener {

    companion object {
        private const val TAG = "VoicePause/VadProc"
        private const val NEAR_FACTOR = 1.6f

        // Circular buffer for ML validation and speaker verification (1.5s at 16kHz)
        private const val ML_BUFFER_SIZE = 24_000
        private const val ML_INFERENCE_INTERVAL_MS = 500L
        private const val VALIDATION_STALE_TIMEOUT_MS = 5_000L
    }

    interface VadProcessorListener {
        fun onSpeechDetected(rms: Int, isNear: Boolean)
        fun onVadError(error: String)
        fun onAudioLevel(rms: Int, isSpeechDetected: Boolean) {}
    }

    private val vadWrapper = WebRtcVadWrapper()
    private val audioCapture = AudioCapture()
    private lateinit var speechStateMachine: SpeechStateMachine
    private var speechClassifier: SpeechClassifier? = null
    private var speakerVerifier: SpeakerVerifier? = null
    private var mlExecutor: ExecutorService? = null

    // ===== ACTIVE PARAMETERS =====
    @Volatile
    private var minSpeechMs = 400L
    @Volatile
    private var minVoiceEnergy = 300
    @Volatile
    private var vadAggressiveness = 2

    // ===== STATE =====
    private val isRunning = AtomicBoolean(false)
    private val isValidating = AtomicBoolean(false)
    @Volatile
    private var isReleased = false
    @Volatile
    private var listener: VadProcessorListener? = null
    private var appContext: Context? = null

    @Volatile
    private var lastRms = 0
    @Volatile
    private var lastIsNear = false

    // Synchronized ring buffer for ML & speaker verification
    private val mlBufferLock = Any()
    private val mlBuffer = ShortArray(ML_BUFFER_SIZE)
    private var mlBufferPtr = 0
    private var lastLevelEmitMs = 0L

    // Validation verdict state (monotonic SystemClock.elapsedRealtime)
    @Volatile
    private var lastValidationAttemptMs = 0L
    @Volatile
    private var lastAcceptedMs = 0L
    @Volatile
    private var lastValidationAccepted = false

    // ======================
    // INIT
    // ======================

    fun initialize(
        context: Context,
        listener: VadProcessorListener,
        profile: AudioProfile
    ): Boolean {
        val ctx = context.applicationContext
        this.appContext = ctx
        this.listener = listener
        this.isReleased = false

        minSpeechMs = profile.resolveMinSpeechMs(Settings.getCustomMinSpeechMs(ctx))
        minVoiceEnergy = profile.resolveMinVoiceEnergy(Settings.getCustomMinEnergy(ctx))
        vadAggressiveness = profile.resolveVadAggressiveness(Settings.getCustomVadMode(ctx))

        if (!vadWrapper.initialize(AudioCapture.SAMPLE_RATE, vadAggressiveness)) {
            listener.onVadError("VAD init failed")
            return false
        }

        speechStateMachine = SpeechStateMachine(vadWrapper, this)
        speechStateMachine.configure(minSpeechMs)

        if (!audioCapture.initialize(this)) {
            listener.onVadError("AudioCapture init failed")
            return false
        }

        if (Settings.isMlValidationEnabled(ctx)) {
            speechClassifier = SpeechClassifier(ctx).takeIf { it.initialize() }
                ?: run {
                    Log.w(TAG, "ML Classifier failed to initialize, falling back to VAD-only")
                    null
                }
        }

        // Speaker Verification (Module 8) is marked "Coming Soon" — skip loading speaker.onnx
        // until the ONNX memory/lifecycle fixes are completed.
        speakerVerifier = null

        mlExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "VoicePauseMlWorker").apply { isDaemon = true }
        }

        Log.i(
            TAG,
            "Initialized: Profile=${profile.displayName} " +
                "speech=$minSpeechMs energy=$minVoiceEnergy vad=$vadAggressiveness " +
                "ML=${speechClassifier != null} SPK=coming_soon"
        )

        return true
    }

    // ======================
    // CUSTOM / LIVE APPLY
    // ======================

    fun applyCustomProfile(
        minSpeech: Long,
        minEnergy: Int,
        vadMode: Int,
        sensitivity: Float
    ) {
        val safeSensitivity = if (sensitivity.isFinite() && sensitivity > 0f) sensitivity else 1.0f
        minSpeechMs = (minSpeech / safeSensitivity)
            .toLong()
            .coerceIn(Settings.MIN_SPEECH_MS, Settings.MAX_SPEECH_MS)
        minVoiceEnergy = minEnergy.coerceIn(Settings.MIN_ENERGY, Settings.MAX_ENERGY)
        vadAggressiveness = vadMode.coerceIn(Settings.MIN_VAD_MODE, Settings.MAX_VAD_MODE)

        vadWrapper.setAggressiveness(vadAggressiveness)
        if (::speechStateMachine.isInitialized) {
            speechStateMachine.configure(minSpeechMs)
        }

        Log.i(
            TAG,
            "[CONFIG APPLIED] speech=$minSpeechMs energy=$minVoiceEnergy vad=$vadAggressiveness"
        )
    }

    // ======================
    // CONTROL
    // ======================

    fun start(): Boolean {
        if (isReleased) return false
        if (!audioCapture.startCapture()) {
            listener?.onVadError("Start capture failed")
            return false
        }

        resetValidationState()
        synchronized(mlBufferLock) {
            mlBuffer.fill(0)
            mlBufferPtr = 0
        }
        speechStateMachine.reset()
        speechStateMachine.configure(minSpeechMs)
        isRunning.set(true)

        Log.i(TAG, "Started")
        return true
    }

    fun stop() {
        isRunning.set(false)
        resetValidationState()
        audioCapture.stopCapture()
        if (::speechStateMachine.isInitialized) {
            speechStateMachine.reset()
        }
        Log.i(TAG, "Stopped")
    }

    fun release() {
        isReleased = true
        stop()
        mlExecutor?.let { exec ->
            exec.shutdownNow()
            try {
                // Wait briefly so in-flight TFLite/ONNX inference finishes before closing native sessions.
                exec.awaitTermination(500L, TimeUnit.MILLISECONDS)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        mlExecutor = null
        audioCapture.release()
        vadWrapper.destroy()
        speechClassifier?.release()
        speechClassifier = null
        speakerVerifier?.release()
        speakerVerifier = null
        listener = null
        appContext = null
    }

    fun isRunning(): Boolean = isRunning.get()

    private fun resetValidationState() {
        lastValidationAttemptMs = 0L
        lastAcceptedMs = 0L
        lastValidationAccepted = false
    }

    // ======================
    // AUDIO CALLBACK (runs on AudioCaptureThread)
    // ======================

    override fun onAudioFrame(audioFrame: ShortArray, timestamp: Long) {
        if (!isRunning.get() || isReleased) return

        updateMlBuffer(audioFrame)

        val rms = AudioFeatureExtractor.calculateRms(audioFrame)
        val hasEnergy = rms >= minVoiceEnergy
        lastRms = rms
        if (hasEnergy) {
            lastIsNear = rms >= (minVoiceEnergy * NEAR_FACTOR)
        }

        // Always advance the FSM so silent frames cancel pending/end active speech.
        speechStateMachine.processFrame(audioFrame, timestamp, hasEnergy = hasEnergy)

        // Emit throttled telemetry (~16 Hz) for the Live Monitor filter visualizer.
        if (timestamp - lastLevelEmitMs >= 60L) {
            lastLevelEmitMs = timestamp
            val speechNow = lastValidationAccepted &&
                (SystemClock.elapsedRealtime() - lastAcceptedMs < ML_INFERENCE_INTERVAL_MS * 2)
            listener?.onAudioLevel(rms, speechNow)
        }
    }

    private fun updateMlBuffer(frame: ShortArray) {
        if (frame.isEmpty() || frame.size > ML_BUFFER_SIZE) return

        synchronized(mlBufferLock) {
            val remaining = ML_BUFFER_SIZE - mlBufferPtr
            if (frame.size <= remaining) {
                System.arraycopy(frame, 0, mlBuffer, mlBufferPtr, frame.size)
                mlBufferPtr = (mlBufferPtr + frame.size) % ML_BUFFER_SIZE
            } else {
                System.arraycopy(frame, 0, mlBuffer, mlBufferPtr, remaining)
                val leftover = frame.size - remaining
                System.arraycopy(frame, remaining, mlBuffer, 0, leftover)
                mlBufferPtr = leftover
            }
        }
    }

    private fun getLatestAudioForMl(windowSamples: Int = ML_BUFFER_SIZE): ShortArray {
        val count = windowSamples.coerceIn(AudioCapture.FRAME_SIZE_SAMPLES, ML_BUFFER_SIZE)
        val result = ShortArray(count)

        synchronized(mlBufferLock) {
            val startOffset = (mlBufferPtr - count + ML_BUFFER_SIZE) % ML_BUFFER_SIZE
            val lenToEnd = ML_BUFFER_SIZE - startOffset
            if (count <= lenToEnd) {
                System.arraycopy(mlBuffer, startOffset, result, 0, count)
            } else {
                System.arraycopy(mlBuffer, startOffset, result, 0, lenToEnd)
                System.arraycopy(mlBuffer, 0, result, lenToEnd, count - lenToEnd)
            }
        }
        return result
    }

    override fun onCaptureError(error: String) {
        listener?.onVadError(error)
        stop()
    }

    // ======================
    // SPEECH CALLBACKS
    // ======================

    override fun onSpeechStarted() {
        validateAndNotifyAsync()
    }

    override fun onSpeechActive() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastValidationAttemptMs >= ML_INFERENCE_INTERVAL_MS) {
            validateAndNotifyAsync()
        } else if (lastValidationAccepted && now - lastAcceptedMs < ML_INFERENCE_INTERVAL_MS * 2) {
            // Only emit fast-path notifications when the most recent verdict was actually accepted.
            emitIfActive(lastRms, lastIsNear)
        }
    }

    override fun onSpeechEnded() {
        resetValidationState()
        Log.d(TAG, "Speech ended")
    }

    private fun validateAndNotifyAsync() {
        if (!isRunning.get() || isReleased) return

        val ctx = appContext ?: return
        val classifier = speechClassifier
        val verifier = speakerVerifier
        val mlEnabled = classifier != null && Settings.isMlValidationEnabled(ctx)
        val spkEnabled = verifier != null && Settings.isSpeakerVerificationEnabled(ctx)

        if (!mlEnabled && !spkEnabled) {
            val now = SystemClock.elapsedRealtime()
            lastValidationAttemptMs = now
            lastAcceptedMs = now
            lastValidationAccepted = true
            emitIfActive(lastRms, lastIsNear)
            return
        }

        val now = SystemClock.elapsedRealtime()
        // Prevent piling up ML tasks or blocking AudioCaptureThread (with stale guard if callback dropped)
        if (!isValidating.compareAndSet(false, true)) {
            if (now - lastValidationAttemptMs < VALIDATION_STALE_TIMEOUT_MS) return
            Log.w(TAG, "Previous validation timed out — resetting guard")
        }

        lastValidationAttemptMs = now
        val snapshotRms = lastRms
        val snapshotIsNear = lastIsNear
        val onset = speechStateMachine.getSpeechStartTime()
        val mlWindow = if (mlEnabled) getLatestAudioForMl(ML_BUFFER_SIZE) else null
        val spkWindow = if (spkEnabled) {
            val speechElapsedMs = if (onset > 0L) (now - onset).coerceAtLeast(0L) else 400L
            val targetMs = (speechElapsedMs + 100L).coerceIn(500L, 1_500L)
            val targetSamples = ((targetMs * AudioCapture.SAMPLE_RATE) / 1000L).toInt()
            getLatestAudioForMl(targetSamples)
        } else {
            null
        }

        val executor = mlExecutor
        if (executor == null || executor.isShutdown) {
            isValidating.set(false)
            return
        }

        try {
            executor.execute {
                var releaseGuardInFinally = true
                try {
                    if (!isRunning.get() || isReleased) return@execute

                    if (mlEnabled && mlWindow != null) {
                        val confirmed = classifier!!.confirmSpeech(mlWindow)
                        if (!confirmed) {
                            lastValidationAccepted = false
                            Log.d(TAG, "[ML] Rejected VAD trigger (False Positive)")
                            return@execute
                        }
                    }

                    if (!isRunning.get() || isReleased) return@execute

                    if (spkEnabled && spkWindow != null) {
                        // Keep isValidating true until async speaker verification returns.
                        releaseGuardInFinally = false
                        verifier!!.verify(spkWindow) { isUser ->
                            try {
                                if (!isRunning.get() || isReleased) return@verify
                                if (isUser) {
                                    lastAcceptedMs = SystemClock.elapsedRealtime()
                                    lastValidationAccepted = true
                                    emitIfActive(snapshotRms, snapshotIsNear)
                                } else {
                                    lastValidationAccepted = false
                                    Log.d(TAG, "[SPK] Rejected Speech (Not the registered user)")
                                }
                            } finally {
                                isValidating.set(false)
                            }
                        }
                    } else {
                        lastAcceptedMs = SystemClock.elapsedRealtime()
                        lastValidationAccepted = true
                        emitIfActive(snapshotRms, snapshotIsNear)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Validation pipeline error: ${e.message}", e)
                    lastValidationAccepted = false
                } finally {
                    if (releaseGuardInFinally) {
                        isValidating.set(false)
                    }
                }
            }
        } catch (e: Exception) {
            isValidating.set(false)
            Log.w(TAG, "ML executor rejected task: ${e.message}")
        }
    }

    private fun emitIfActive(rms: Int, isNear: Boolean) {
        if (isRunning.get() && !isReleased) {
            listener?.onSpeechDetected(rms, isNear)
        }
    }
}
