package com.rohit.voicepause

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.rohit.voicepause.audio.AudioProfile
import com.rohit.voicepause.audio.VadProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

class VoiceMonitorService : Service(), VadProcessor.VadProcessorListener {

    enum class ServiceState {
        STOPPED,
        STARTING,
        RUNNING,
        STOPPING
    }

    enum class MediaActionState {
        IDLE,
        PLAYING,
        DUCKED,
        PAUSED
    }

    data class LiveSignalState(
        val micRms: Int = 0,
        val speechDetected: Boolean = false,
        val mediaActive: Boolean = false,
        val mediaAction: MediaActionState = MediaActionState.IDLE,
        val duckLevelPercent: Int = 30,
        val minVoiceEnergy: Int = 400,
        val outputGainRatio: Float = 1f
    )

    private data class ActiveConfig(
        val settingsVersion: Long,
        val profile: AudioProfile,
        val minSpeechMs: Long,
        val minVoiceEnergy: Int,
        val vadMode: Int,
        val sensitivity: Float,
        val pauseHoldMs: Long,
        val duckVolume: Boolean,
        val duckLevelPercent: Int,
        val autoResume: Boolean,
        val engineMode: Int,
        val mlValidationEnabled: Boolean
    )

    companion object {
        private const val TAG = "VoicePause/Service"

        const val ACTION_SERVICE_STARTED = "com.rohit.voicepause.ACTION_SERVICE_STARTED"
        const val ACTION_SERVICE_STOPPED = "com.rohit.voicepause.ACTION_SERVICE_STOPPED"
        private const val ACTION_STOP_SERVICE = "com.rohit.voicepause.ACTION_STOP_SERVICE"

        private const val CHANNEL_ID = "voice_pause_channel"
        private const val NOTIFICATION_ID = 100
        private const val AUTO_STOP_TIMEOUT_MS = 60_000L
        private const val VAD_IDLE_GRACE_MS = 5_000L
        private const val MONITOR_INTERVAL_MS = 1_000L
        private const val ADAPTIVE_AMBIENT_FACTOR = 1.1f
        private const val STRICT_AMBIENT_FACTOR = 1.0f
        private const val VOLUME_RESTORE_TOTAL_MS = 800L
        private const val MIN_RESTORE_STEP_MS = 80L
        private const val MAX_RESTORE_STEP_MS = 250L

        private val _serviceStateFlow = MutableStateFlow(ServiceState.STOPPED)
        val serviceStateFlow: StateFlow<ServiceState> = _serviceStateFlow.asStateFlow()

        private val _isRunningFlow = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunningFlow.asStateFlow()

        private val _liveSignalFlow = MutableStateFlow(LiveSignalState())
        val liveSignalFlow: StateFlow<LiveSignalState> = _liveSignalFlow.asStateFlow()

        fun updateRunningState(isRunning: Boolean) {
            _isRunningFlow.value = isRunning
            _serviceStateFlow.value = if (isRunning) ServiceState.RUNNING else ServiceState.STOPPED
            if (!isRunning) {
                _liveSignalFlow.value = LiveSignalState()
            }
        }
    }

    // ===== SYSTEM =====
    private lateinit var audioManager: AudioManager
    private lateinit var notificationManager: NotificationManager

    // ===== THREADING (all mutable state below is confined to workerHandler) =====
    private lateinit var workerThread: HandlerThread
    private lateinit var workerHandler: Handler

    @Volatile
    private var isShuttingDown = false
    private var isForeground = false
    private var startedBroadcastSent = false
    private var stoppedBroadcastSent = false
    private var vadInitialized = false
    private var vadProcessor: VadProcessor? = null

    @Volatile
    private var activeConfig: ActiveConfig? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    @Volatile
    private var pausedByVoice = false
    @Volatile
    private var duckedByStreamVolume = false
    @Volatile
    private var isRestoringVolume = false
    @Volatile
    private var originalMusicVolume: Int? = null
    @Volatile
    private var appliedDuckedVolume: Int? = null
    private var lastMusicActiveTime = 0L
    private var resumeRunnable: Runnable? = null
    private var restoreStepRunnable: Runnable? = null

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (isShuttingDown || !::workerHandler.isInitialized) return@OnAudioFocusChangeListener
        workerHandler.post {
            if (isShuttingDown) return@post
            when (focusChange) {
                AudioManager.AUDIOFOCUS_LOSS,
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    if (pausedByVoice || audioFocusRequest != null) {
                        Log.i(TAG, "[FOCUS] Lost audio focus ($focusChange) → resetting paused state")
                        cancelScheduledResume()
                        pausedByVoice = false
                        audioFocusRequest = null
                        updateNotification("Listening (${activeConfig?.profile?.displayName ?: "Ready"})")
                    }
                }
            }
        }
    }

    // ======================
    // SERVICE LIFECYCLE
    // ======================

    override fun onCreate() {
        super.onCreate()

        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannel()

        workerThread = HandlerThread("VoicePauseWorker")
        workerThread.start()
        workerHandler = Handler(workerThread.looper)

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "[SERVICE CREATED]")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_SERVICE) {
            stopServiceGracefully("Manual stop (notification)")
            return START_NOT_STICKY
        }

        if (!hasRecordAudioPermission()) {
            Log.e(TAG, "[SERVICE] RECORD_AUDIO missing → refusing to start")
            stopServiceGracefully("Missing RECORD_AUDIO")
            return START_NOT_STICKY
        }

        val initialConfig = resolveActiveConfig()
        if (!promoteToForeground("Starting (${initialConfig.profile.displayName})...")) {
            stopServiceGracefully("Foreground start failed")
            return START_NOT_STICKY
        }

        if (_serviceStateFlow.value == ServiceState.STOPPED) {
            _serviceStateFlow.value = ServiceState.STARTING
        }

        isShuttingDown = false

        // Offload VAD + TFLite/ONNX initialization to worker thread to avoid main-thread ANR.
        workerHandler.post {
            if (isShuttingDown) return@post
            startOrRefreshOnWorker()
        }

        // Never auto-restart a microphone FGS from background on Android 14+.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        Log.i(TAG, "[SERVICE DESTROYED]")
        isShuttingDown = true

        if (::workerHandler.isInitialized) {
            workerHandler.removeCallbacksAndMessages(null)
        }

        if (::workerThread.isInitialized) {
            workerThread.quitSafely()
            try {
                // Wait briefly for any in-flight worker callback before releasing native ML/audio objects.
                workerThread.join(1_000L)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }

        // Release audio resources safely after worker thread stops
        val processorToRelease = vadProcessor
        vadProcessor = null
        vadInitialized = false
        processorToRelease?.release()

        cancelVolumeRestoreRamp()
        restoreStreamVolumeImmediately()
        abandonAudioFocus()
        pausedByVoice = false
        resumeRunnable = null

        if (isForeground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isForeground = false
        }

        updateRunningState(false)
        emitStoppedBroadcastOnce()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    private fun promoteToForeground(text: String): Boolean {
        return try {
            val notification = createNotification(text)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForeground = true
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "[FOREGROUND] SecurityException: ${e.message}")
            false
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                Log.e(TAG, "[FOREGROUND] Start not allowed: ${e.message}")
            } else {
                Log.e(TAG, "[FOREGROUND] Failed: ${e.message}", e)
            }
            false
        }
    }

    // ======================
    // WORKER INITIALIZATION & CONFIG HOT-RELOAD
    // ======================

    private fun resolveActiveConfig(): ActiveConfig {
        val ctx = applicationContext
        val profile = Settings.getSelectedProfile(ctx)
        val sensitivity = Settings.getCustomVoiceSensitivity(ctx)
        val baseMinSpeechMs = profile.resolveMinSpeechMs(Settings.getCustomMinSpeechMs(ctx))
        val minVoiceEnergy = profile.resolveMinVoiceEnergy(Settings.getCustomMinEnergy(ctx))
        val engineMode = Settings.getEngineMode(ctx)
        val baseVadMode = profile.resolveVadAggressiveness(Settings.getCustomVadMode(ctx))
        val vadMode = if (engineMode == Settings.MODE_STRICT_SILENCE) {
            Settings.MAX_VAD_MODE
        } else {
            baseVadMode
        }

        return ActiveConfig(
            settingsVersion = Settings.settingsVersion.value,
            profile = profile,
            minSpeechMs = baseMinSpeechMs,
            minVoiceEnergy = minVoiceEnergy,
            vadMode = vadMode,
            sensitivity = sensitivity,
            pauseHoldMs = Settings.getCustomPauseDurationMs(ctx),
            duckVolume = Settings.isDuckVolumeEnabled(ctx),
            duckLevelPercent = Settings.getDuckLevelPercent(ctx),
            autoResume = Settings.isAutoResumeEnabled(ctx),
            engineMode = engineMode,
            mlValidationEnabled = Settings.isMlValidationEnabled(ctx)
        )
    }

    private fun startOrRefreshOnWorker() {
        val newConfig = resolveActiveConfig()

        if (!vadInitialized) {
            activeConfig = newConfig
            lastMusicActiveTime = System.currentTimeMillis()

            if (!initializeVad(newConfig)) {
                stopServiceOnWorker("VAD init failed")
                return
            }

            updateRunningState(true)
            emitStartedBroadcastOnce()
            updateNotification("Listening (${newConfig.profile.displayName})")
            Log.i(TAG, "[SERVICE STARTED] profile=${newConfig.profile.displayName}, pauseHoldMs=${newConfig.pauseHoldMs}")
        } else if (activeConfig?.settingsVersion != newConfig.settingsVersion) {
            applyConfigChangeOnWorker(newConfig)
        }

        // Prevent duplicate polling loops on repeated onStartCommand()
        workerHandler.removeCallbacks(musicMonitorLoop)
        workerHandler.post(musicMonitorLoop)
    }

    private fun initializeVad(config: ActiveConfig): Boolean {
        val processor = VadProcessor()
        if (!processor.initialize(applicationContext, this, config.profile)) {
            processor.release()
            return false
        }

        processor.applyCustomProfile(
            minSpeech = config.minSpeechMs,
            minEnergy = config.minVoiceEnergy,
            vadMode = config.vadMode,
            sensitivity = config.sensitivity
        )

        vadProcessor = processor
        vadInitialized = true
        return true
    }

    private fun applyConfigChangeOnWorker(newConfig: ActiveConfig) {
        val previous = activeConfig
        activeConfig = newConfig

        if (previous == null) return

        val needsReinit = previous.mlValidationEnabled != newConfig.mlValidationEnabled
        if (needsReinit) {
            Log.i(TAG, "[CONFIG RELOAD] Reinitializing VAD (ML=${newConfig.mlValidationEnabled})")
            cancelScheduledResume()
            vadProcessor?.release()
            vadProcessor = null
            vadInitialized = false

            if (!initializeVad(newConfig)) {
                stopServiceOnWorker("VAD reload failed")
                return
            }
        } else {
            vadProcessor?.applyCustomProfile(
                minSpeech = newConfig.minSpeechMs,
                minEnergy = newConfig.minVoiceEnergy,
                vadMode = newConfig.vadMode,
                sensitivity = newConfig.sensitivity
            )
            Log.i(
                TAG,
                "[CONFIG HOT-APPLIED] profile=${newConfig.profile.displayName} " +
                    "speech=${newConfig.minSpeechMs}ms energy=${newConfig.minVoiceEnergy} " +
                    "vad=${newConfig.vadMode} sens=${newConfig.sensitivity} " +
                    "hold=${newConfig.pauseHoldMs}ms duck=${newConfig.duckVolume} " +
                    "duckLevel=${newConfig.duckLevelPercent}% " +
                    "autoResume=${newConfig.autoResume} mode=${newConfig.engineMode}"
            )
        }

        // If ducking mode or percentage changed live while currently ducked, update cleanly.
        if (pausedByVoice) {
            if (!newConfig.duckVolume && duckedByStreamVolume) {
                cancelVolumeRestoreRamp()
                restoreStreamVolumeImmediately()
                pausedByVoice = false
                cancelScheduledResume()
            } else if (newConfig.duckVolume && duckedByStreamVolume &&
                previous.duckLevelPercent != newConfig.duckLevelPercent
            ) {
                cancelVolumeRestoreRamp()
                applyStreamDuckLevel(newConfig.duckLevelPercent)
            }
        }

        if (!newConfig.autoResume) {
            cancelScheduledResume()
        }

        val status = if (pausedByVoice) {
            if (newConfig.duckVolume) "Voice detected – Volume ducked (${newConfig.duckLevelPercent}%)"
            else "Voice detected – Music paused"
        } else {
            "Listening (${newConfig.profile.displayName})"
        }
        updateNotification(status)
    }

    // ======================
    // MUSIC MONITOR LOOP (runs on workerHandler)
    // ======================

    private val musicMonitorLoop = object : Runnable {
        override fun run() {
            if (isShuttingDown) return

            val latestVersion = Settings.settingsVersion.value
            if (activeConfig?.settingsVersion != latestVersion) {
                applyConfigChangeOnWorker(resolveActiveConfig())
                if (isShuttingDown) return
            }

            val processor = vadProcessor ?: return
            val now = System.currentTimeMillis()
            val inNormalAudioMode = audioManager.mode == AudioManager.MODE_NORMAL

            if (!inNormalAudioMode) {
                // Do not hold mic or audio focus during phone/VoIP calls.
                if (processor.isRunning()) {
                    processor.stop()
                    Log.d(TAG, "[MONITOR] VAD paused (call/VoIP mode=${audioManager.mode})")
                }
                if (pausedByVoice || audioFocusRequest != null || duckedByStreamVolume) {
                    cancelScheduledResume()
                    cancelVolumeRestoreRamp()
                    restoreStreamVolumeImmediately()
                    abandonAudioFocus()
                    pausedByVoice = false
                }
                workerHandler.postDelayed(this, MONITOR_INTERVAL_MS)
                return
            }

            val musicPlaying = audioManager.isMusicActive

            if (musicPlaying || pausedByVoice) {
                lastMusicActiveTime = now
                if (!processor.isRunning()) {
                    processor.start()
                    Log.d(TAG, "[MONITOR] VAD started")
                }
            } else {
                val idleMs = now - lastMusicActiveTime

                // Grace period avoids thrashing AudioRecord during track skips/buffering.
                if (processor.isRunning() && idleMs >= VAD_IDLE_GRACE_MS) {
                    processor.stop()
                    Log.d(TAG, "[MONITOR] VAD stopped (music inactive ${idleMs}ms)")
                }

                if (idleMs >= AUTO_STOP_TIMEOUT_MS) {
                    stopServiceOnWorker("Auto-stop (no media for ${AUTO_STOP_TIMEOUT_MS / 1000}s)")
                    return
                }
            }

            workerHandler.postDelayed(this, MONITOR_INTERVAL_MS)
        }
    }

    // ======================
    // AUDIO CONTROL (runs on workerHandler)
    // ======================

    private fun pauseMusic(config: ActiveConfig): Boolean {
        if (pausedByVoice) {
            // If user starts speaking again mid-restore ramp, snap back down instantly.
            if (isRestoringVolume && duckedByStreamVolume) {
                cancelVolumeRestoreRamp()
                applyStreamDuckLevel(config.duckLevelPercent)
            }
            return true
        }
        if (audioManager.mode != AudioManager.MODE_NORMAL) return false

        // Relative STREAM_MUSIC ducking honors exact user percentage when volume isn't fixed.
        if (config.duckVolume && !audioManager.isVolumeFixed) {
            return duckStreamVolume(config.duckLevelPercent)
        }

        val focusGain = if (config.duckVolume) {
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
        } else {
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
        }

        val request = AudioFocusRequest.Builder(focusGain)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(audioFocusChangeListener, workerHandler)
            .build()

        val result = audioManager.requestAudioFocus(request)
        if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            audioFocusRequest = request
            pausedByVoice = true
            val label = if (config.duckVolume) {
                "Voice detected – Volume ducked"
            } else {
                "Voice detected – Music paused"
            }
            Log.i(TAG, "[AUDIO] Focus granted (duck=${config.duckVolume})")
            updateNotification(label)
            return true
        }

        Log.w(TAG, "[AUDIO] Focus request denied/delayed (result=$result)")
        return false
    }

    private fun duckStreamVolume(percent: Int): Boolean {
        return try {
            cancelVolumeRestoreRamp()
            val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            // Keep originalMusicVolume untouched if already saved during an interrupted restore.
            val baseVolume = originalMusicVolume ?: current
            val target = (baseVolume * (percent / 100f)).roundToInt().coerceIn(0, baseVolume)
            originalMusicVolume = baseVolume
            appliedDuckedVolume = target
            duckedByStreamVolume = true
            isRestoringVolume = false
            pausedByVoice = true
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            Log.i(TAG, "[AUDIO] Ducked STREAM_MUSIC $baseVolume → $target ($percent%)")
            updateNotification("Voice detected – Volume ducked ($percent%)")
            emitLiveSignal(micRms = _liveSignalFlow.value.micRms, speechDetected = true)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "[AUDIO] Cannot adjust STREAM_MUSIC volume: ${e.message}")
            originalMusicVolume = null
            appliedDuckedVolume = null
            duckedByStreamVolume = false
            isRestoringVolume = false
            pausedByVoice = false
            false
        }
    }

    private fun applyStreamDuckLevel(percent: Int) {
        val original = originalMusicVolume ?: return
        try {
            val target = (original * (percent / 100f)).roundToInt().coerceIn(0, original)
            appliedDuckedVolume = target
            isRestoringVolume = false
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            Log.i(TAG, "[AUDIO] Updated ducked STREAM_MUSIC $original → $target ($percent%)")
            emitLiveSignal(micRms = _liveSignalFlow.value.micRms, speechDetected = true)
        } catch (e: SecurityException) {
            Log.w(TAG, "[AUDIO] Cannot update ducked volume: ${e.message}")
        }
    }

    private fun cancelVolumeRestoreRamp() {
        restoreStepRunnable?.let { workerHandler.removeCallbacks(it) }
        restoreStepRunnable = null
        isRestoringVolume = false
    }

    /**
     * Smoothly ramps STREAM_MUSIC back up 1 step at a time while preserving user manual overrides.
     */
    private fun startGradualVolumeRestore() {
        if (!duckedByStreamVolume) return
        val original = originalMusicVolume
        val applied = appliedDuckedVolume
        if (original == null) {
            clearDuckTracking()
            pausedByVoice = false
            return
        }

        val current = try {
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        } catch (e: SecurityException) {
            clearDuckTracking()
            pausedByVoice = false
            return
        }

        // Respect manual hardware volume changes made while ducked.
        if (applied != null && current != applied) {
            Log.i(TAG, "[AUDIO] User changed volume manually ($current != $applied) → keeping user level")
            clearDuckTracking()
            pausedByVoice = false
            updateNotification("Listening (${activeConfig?.profile?.displayName ?: "Ready"})")
            return
        }

        if (current >= original) {
            clearDuckTracking()
            pausedByVoice = false
            updateNotification("Listening (${activeConfig?.profile?.displayName ?: "Ready"})")
            emitLiveSignal(micRms = _liveSignalFlow.value.micRms, speechDetected = false)
            return
        }

        cancelVolumeRestoreRamp()
        isRestoringVolume = true
        val stepsRemaining = (original - current).coerceAtLeast(1)
        val stepDelayMs = (VOLUME_RESTORE_TOTAL_MS / stepsRemaining)
            .coerceIn(MIN_RESTORE_STEP_MS, MAX_RESTORE_STEP_MS)

        val stepTask = object : Runnable {
            override fun run() {
                if (isShuttingDown || !duckedByStreamVolume) {
                    clearDuckTracking()
                    return
                }
                val targetOriginal = originalMusicVolume ?: run {
                    clearDuckTracking()
                    pausedByVoice = false
                    return
                }
                try {
                    val nowVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    if (appliedDuckedVolume != null && nowVol != appliedDuckedVolume) {
                        Log.i(TAG, "[AUDIO] Manual volume change during restore ($nowVol != $appliedDuckedVolume) → stopping ramp")
                        clearDuckTracking()
                        pausedByVoice = false
                        updateNotification("Listening (${activeConfig?.profile?.displayName ?: "Ready"})")
                        return
                    }

                    val nextVol = (nowVol + 1).coerceAtMost(targetOriginal)
                    appliedDuckedVolume = nextVol
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                    emitLiveSignal(micRms = _liveSignalFlow.value.micRms, speechDetected = false)

                    if (nextVol >= targetOriginal) {
                        Log.i(TAG, "[AUDIO] Volume smoothly restored → $targetOriginal")
                        clearDuckTracking()
                        pausedByVoice = false
                        updateNotification("Listening (${activeConfig?.profile?.displayName ?: "Ready"})")
                    } else {
                        workerHandler.postDelayed(this, stepDelayMs)
                    }
                } catch (e: SecurityException) {
                    Log.w(TAG, "[AUDIO] Failed during volume restore ramp: ${e.message}")
                    clearDuckTracking()
                    pausedByVoice = false
                }
            }
        }
        restoreStepRunnable = stepTask
        workerHandler.postDelayed(stepTask, stepDelayMs)
    }

    private fun restoreStreamVolumeImmediately() {
        cancelVolumeRestoreRamp()
        if (!duckedByStreamVolume) return
        val original = originalMusicVolume
        val applied = appliedDuckedVolume
        clearDuckTracking()

        if (original == null) return
        try {
            val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (applied == null || current == applied) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, original, 0)
                Log.i(TAG, "[AUDIO] Restored STREAM_MUSIC volume → $original")
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "[AUDIO] Failed restoring STREAM_MUSIC volume: ${e.message}")
        }
    }

    private fun clearDuckTracking() {
        cancelVolumeRestoreRamp()
        duckedByStreamVolume = false
        originalMusicVolume = null
        appliedDuckedVolume = null
    }

    private fun scheduleResume(config: ActiveConfig) {
        if (!config.autoResume) {
            cancelScheduledResume()
            return
        }

        cancelScheduledResume()
        val runnable = Runnable {
            if (!isShuttingDown) resumeMusic()
        }
        resumeRunnable = runnable
        workerHandler.postDelayed(runnable, config.pauseHoldMs)

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "[AUDIO] Resume scheduled in ${config.pauseHoldMs}ms")
        }
    }

    private fun cancelScheduledResume() {
        resumeRunnable?.let { workerHandler.removeCallbacks(it) }
        resumeRunnable = null
    }

    private fun resumeMusic() {
        cancelScheduledResume()
        if (!pausedByVoice) return

        if (duckedByStreamVolume) {
            // Keep ducking instantaneous, restore volume smoothly step-by-step.
            startGradualVolumeRestore()
            return
        }

        abandonAudioFocus()
        pausedByVoice = false

        Log.i(TAG, "[AUDIO] Media resumed (reason=SILENCE_TIMEOUT)")
        updateNotification("Listening (${activeConfig?.profile?.displayName ?: "Ready"})")
        emitLiveSignal(micRms = _liveSignalFlow.value.micRms, speechDetected = false)
    }

    private fun abandonAudioFocus() {
        audioFocusRequest?.let {
            audioManager.abandonAudioFocusRequest(it)
            audioFocusRequest = null
        }
    }

    // ======================
    // VAD CALLBACKS (marshalled to workerHandler)
    // ======================

    override fun onSpeechDetected(rms: Int, isNear: Boolean) {
        if (isShuttingDown || !::workerHandler.isInitialized) return
        workerHandler.post {
            if (isShuttingDown) return@post
            handleSpeechOnWorker(rms, isNear)
        }
    }

    private fun handleSpeechOnWorker(rms: Int, isNear: Boolean) {
        val config = activeConfig ?: return
        val ambientFactor = if (config.engineMode == Settings.MODE_STRICT_SILENCE) {
            STRICT_AMBIENT_FACTOR
        } else {
            ADAPTIVE_AMBIENT_FACTOR
        }
        val ambientLimit = (config.minVoiceEnergy * ambientFactor).toInt()

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "[VAD] Voice → rms=$rms near=$isNear ambientLimit=$ambientLimit paused=$pausedByVoice")
        }

        if (!pausedByVoice) {
            if (!isNear) return
            if (!pauseMusic(config)) return
        } else {
            if (rms < ambientLimit) return
            // New sustained speech while volume is ramping back up → drop instantly back to ducked level.
            if (isRestoringVolume && duckedByStreamVolume) {
                cancelVolumeRestoreRamp()
                applyStreamDuckLevel(config.duckLevelPercent)
            }
        }

        scheduleResume(config)
    }

    override fun onAudioLevel(rms: Int, isSpeechDetected: Boolean) {
        if (isShuttingDown) return
        emitLiveSignal(micRms = rms, speechDetected = isSpeechDetected)
    }

    private fun emitLiveSignal(micRms: Int, speechDetected: Boolean) {
        val config = activeConfig
        val musicActive = audioManager.isMusicActive
        val action = when {
            duckedByStreamVolume -> MediaActionState.DUCKED
            pausedByVoice -> MediaActionState.PAUSED
            musicActive -> MediaActionState.PLAYING
            else -> MediaActionState.IDLE
        }
        val gainRatio = when (action) {
            MediaActionState.PAUSED -> 0f
            MediaActionState.IDLE -> 0f
            MediaActionState.PLAYING -> 1f
            MediaActionState.DUCKED -> {
                val orig = originalMusicVolume
                val cur = appliedDuckedVolume
                if (orig != null && orig > 0 && cur != null) {
                    (cur.toFloat() / orig.toFloat()).coerceIn(0f, 1f)
                } else {
                    ((config?.duckLevelPercent ?: 30) / 100f).coerceIn(0f, 1f)
                }
            }
        }
        _liveSignalFlow.value = LiveSignalState(
            micRms = micRms,
            speechDetected = speechDetected,
            mediaActive = musicActive,
            mediaAction = action,
            duckLevelPercent = config?.duckLevelPercent ?: 30,
            minVoiceEnergy = config?.minVoiceEnergy ?: 400,
            outputGainRatio = gainRatio
        )
    }

    override fun onVadError(error: String) {
        if (isShuttingDown || !::workerHandler.isInitialized) return
        workerHandler.post {
            if (isShuttingDown) return@post
            Log.e(TAG, "[VAD ERROR] $error")
            stopServiceOnWorker("VAD error: $error")
        }
    }

    // ======================
    // SERVICE STOP & BROADCASTS
    // ======================

    private fun stopServiceOnWorker(reason: String) {
        if (isShuttingDown) return
        isShuttingDown = true
        Log.i(TAG, "[SERVICE STOP] reason=$reason")

        _serviceStateFlow.value = ServiceState.STOPPING
        workerHandler.removeCallbacksAndMessages(null)
        cancelScheduledResume()

        vadProcessor?.stop()
        restoreStreamVolumeImmediately()
        abandonAudioFocus()
        pausedByVoice = false

        stopSelf()
    }

    private fun stopServiceGracefully(reason: String) {
        if (isShuttingDown) return
        isShuttingDown = true
        Log.i(TAG, "[SERVICE STOP] reason=$reason")

        _serviceStateFlow.value = ServiceState.STOPPING
        if (::workerHandler.isInitialized) {
            workerHandler.removeCallbacksAndMessages(null)
        }
        vadProcessor?.stop()
        restoreStreamVolumeImmediately()
        abandonAudioFocus()
        pausedByVoice = false

        if (isForeground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isForeground = false
        }
        updateRunningState(false)
        emitStoppedBroadcastOnce()
        stopSelf()
    }

    private fun emitStartedBroadcastOnce() {
        if (startedBroadcastSent) return
        startedBroadcastSent = true
        stoppedBroadcastSent = false
        sendBroadcast(Intent(ACTION_SERVICE_STARTED).setPackage(packageName))
        PausifyTileService.requestTileSync(applicationContext)
    }

    private fun emitStoppedBroadcastOnce() {
        if (stoppedBroadcastSent) return
        stoppedBroadcastSent = true
        startedBroadcastSent = false
        sendBroadcast(Intent(ACTION_SERVICE_STOPPED).setPackage(packageName))
        PausifyTileService.requestTileSync(applicationContext)
    }

    // ======================
    // NOTIFICATION
    // ======================

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pausify Monitoring",
                NotificationManager.IMPORTANCE_LOW
            )
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(text: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            1,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, VoiceMonitorService::class.java)
            .setAction(ACTION_STOP_SERVICE)
        val stopPendingIntent = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Pausify Active")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppPendingIntent)
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    private fun updateNotification(text: String) {
        if (!isForeground) return
        try {
            notificationManager.notify(NOTIFICATION_ID, createNotification(text))
        } catch (e: SecurityException) {
            Log.w(TAG, "[NOTIFY] Permission missing: ${e.message}")
        }
    }
}
