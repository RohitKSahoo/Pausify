package com.rohit.voicepause

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.rohit.voicepause.audio.AudioProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object Settings {

    private const val TAG = "VoicePause/Settings"
    private const val PREFS_NAME = "voice_pause_prefs"
    private const val CURRENT_PREFS_VERSION = 2

    // ===== ENGINE MODES =====
    const val MODE_ADAPTIVE_FOCUS = 1
    const val MODE_STRICT_SILENCE = 2

    // ===== VALIDATION BOUNDS =====
    const val MIN_PAUSE_SEC = 1
    const val MAX_PAUSE_SEC = 60
    const val MIN_SENSITIVITY = 0.1f
    const val MAX_SENSITIVITY = 2.0f
    const val MIN_SPEECH_MS = 100L
    const val MAX_SPEECH_MS = 2_000L
    const val MIN_ENERGY = 50
    const val MAX_ENERGY = 5_000
    const val MIN_VAD_MODE = 0
    const val MAX_VAD_MODE = 3
    const val MIN_ML_THRESHOLD = 0.05f
    const val MAX_ML_THRESHOLD = 0.95f
    const val MIN_SPEAKER_THRESHOLD = 0.30f
    const val MAX_SPEAKER_THRESHOLD = 0.95f
    const val MIN_DUCK_PERCENT = 10
    const val MAX_DUCK_PERCENT = 90

    // ===== KEYS =====
    private const val KEY_PREFS_VERSION = "prefs_version"
    private const val KEY_SERVICE_RUNNING = "service_running"
    private const val KEY_SELECTED_PROFILE = "selected_audio_profile"
    private const val KEY_VISUALIZER_STYLE = "visualizer_style"
    private const val KEY_DUCK_VOLUME = "duck_volume_enabled"
    private const val KEY_DUCK_LEVEL_PERCENT = "duck_level_percent"
    private const val KEY_AUTO_RESUME = "auto_resume_enabled"
    private const val KEY_ENGINE_MODE = "engine_mode"

    // ML Specific
    private const val KEY_ML_VALIDATION_ENABLED = "ml_validation_enabled"
    private const val KEY_ML_CONFIDENCE_THRESHOLD = "ml_confidence_threshold"

    // Speaker Verification Specific
    private const val KEY_SPEAKER_VERIFICATION_ENABLED = "speaker_verification_enabled"
    private const val KEY_USER_EMBEDDING = "user_embedding"
    private const val KEY_SPEAKER_THRESHOLD = "speaker_similarity_threshold"

    // ===== CUSTOM PROFILE KEYS =====
    private const val KEY_CUSTOM_PAUSE_SEC = "custom_pause_sec"
    private const val KEY_CUSTOM_SENSITIVITY = "custom_voice_sensitivity"
    private const val KEY_CUSTOM_MIN_SPEECH = "custom_min_speech_ms"
    private const val KEY_CUSTOM_MIN_ENERGY = "custom_min_energy"
    private const val KEY_CUSTOM_VAD_MODE = "custom_vad_mode"

    // ===== DEFAULTS =====
    private const val DEFAULT_CUSTOM_PAUSE_SEC = 3
    private const val DEFAULT_CUSTOM_SENSITIVITY = 1.0f
    private const val DEFAULT_CUSTOM_MIN_SPEECH = 250L
    private const val DEFAULT_CUSTOM_MIN_ENERGY = 400
    private const val DEFAULT_CUSTOM_VAD_MODE = 2
    private const val DEFAULT_DUCK_VOLUME = true
    private const val DEFAULT_DUCK_LEVEL_PERCENT = 30
    private const val DEFAULT_VISUALIZER_STYLE = "sphere"
    private const val DEFAULT_AUTO_RESUME = true
    private const val DEFAULT_ENGINE_MODE = MODE_ADAPTIVE_FOCUS
    private const val DEFAULT_ML_VALIDATION_ENABLED = true
    private const val DEFAULT_ML_CONFIDENCE_THRESHOLD = 0.35f
    private const val DEFAULT_SPEAKER_VERIFICATION_ENABLED = false
    private const val DEFAULT_SPEAKER_THRESHOLD = 0.68f

    // Reactive bump counter so UI and service react immediately without polling
    private val _settingsVersion = MutableStateFlow(0L)
    val settingsVersion: StateFlow<Long> = _settingsVersion.asStateFlow()

    // In-memory cache for parsed embedding to avoid CSV splitting on every inference
    private val embeddingLock = Any()
    @Volatile
    private var embeddingCacheLoaded = false
    @Volatile
    private var cachedEmbedding: FloatArray? = null

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun bumpVersion() {
        _settingsVersion.value = _settingsVersion.value + 1L
    }

    private fun logDebug(message: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, message)
    }

    private fun sanitizeFloat(value: Float, min: Float, max: Float, fallback: Float): Float =
        if (value.isFinite()) value.coerceIn(min, max) else fallback

    private fun sanitizeEngineMode(mode: Int): Int =
        if (mode == MODE_STRICT_SILENCE) MODE_STRICT_SILENCE else MODE_ADAPTIVE_FOCUS

    // ======================
    // PROFILE SELECTION
    // ======================

    fun getSelectedProfile(context: Context): AudioProfile {
        val raw = prefs(context).getString(KEY_SELECTED_PROFILE, AudioProfile.BUSY.id)
        return AudioProfile.fromStorage(raw)
    }

    fun setSelectedProfile(context: Context, profile: AudioProfile) {
        prefs(context).edit()
            .putString(KEY_SELECTED_PROFILE, profile.id)
            .apply()
        bumpVersion()
        PausifyTileService.requestTileSync(context)
        logDebug("[SET] Selected profile → ${profile.displayName}")
    }

    fun getVisualizerStyle(context: Context): String =
        prefs(context).getString(KEY_VISUALIZER_STYLE, DEFAULT_VISUALIZER_STYLE) ?: DEFAULT_VISUALIZER_STYLE

    fun setVisualizerStyle(context: Context, styleId: String) {
        prefs(context).edit().putString(KEY_VISUALIZER_STYLE, styleId).apply()
        bumpVersion()
    }

    // ======================
    // SERVICE STATE (in-memory single source of truth)
    // ======================

    fun isServiceRunning(@Suppress("UNUSED_PARAMETER") context: Context): Boolean =
        VoiceMonitorService.isRunningFlow.value

    fun setServiceRunning(@Suppress("UNUSED_PARAMETER") context: Context, running: Boolean) {
        // Keep runtime state in memory only so force-stop/crash never leaves stale disk state.
        VoiceMonitorService.updateRunningState(running)
        logDebug("[SERVICE] running=$running")
    }

    // ======================
    // ENGINE SETTINGS (DUCK, RESUME, MODE)
    // ======================

    fun isDuckVolumeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DUCK_VOLUME, DEFAULT_DUCK_VOLUME)

    fun setDuckVolumeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DUCK_VOLUME, enabled).apply()
        bumpVersion()
    }

    fun getDuckLevelPercent(context: Context): Int =
        prefs(context).getInt(KEY_DUCK_LEVEL_PERCENT, DEFAULT_DUCK_LEVEL_PERCENT)
            .coerceIn(MIN_DUCK_PERCENT, MAX_DUCK_PERCENT)

    fun setDuckLevelPercent(context: Context, percent: Int) {
        val safe = percent.coerceIn(MIN_DUCK_PERCENT, MAX_DUCK_PERCENT)
        prefs(context).edit().putInt(KEY_DUCK_LEVEL_PERCENT, safe).apply()
        bumpVersion()
        logDebug("[DUCK] targetLevel=$safe%")
    }

    fun isAutoResumeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_RESUME, DEFAULT_AUTO_RESUME)

    fun setAutoResumeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_RESUME, enabled).apply()
        bumpVersion()
    }

    fun getEngineMode(context: Context): Int =
        sanitizeEngineMode(prefs(context).getInt(KEY_ENGINE_MODE, DEFAULT_ENGINE_MODE))

    fun setEngineMode(context: Context, mode: Int) {
        prefs(context).edit().putInt(KEY_ENGINE_MODE, sanitizeEngineMode(mode)).apply()
        bumpVersion()
    }

    // ======================
    // ML SETTINGS
    // ======================

    fun isMlValidationEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ML_VALIDATION_ENABLED, DEFAULT_ML_VALIDATION_ENABLED)

    fun setMlValidationEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ML_VALIDATION_ENABLED, enabled).apply()
        bumpVersion()
    }

    fun getMlConfidenceThreshold(context: Context): Float =
        sanitizeFloat(
            prefs(context).getFloat(KEY_ML_CONFIDENCE_THRESHOLD, DEFAULT_ML_CONFIDENCE_THRESHOLD),
            MIN_ML_THRESHOLD,
            MAX_ML_THRESHOLD,
            DEFAULT_ML_CONFIDENCE_THRESHOLD
        )

    fun setMlConfidenceThreshold(context: Context, threshold: Float) {
        val safe = sanitizeFloat(threshold, MIN_ML_THRESHOLD, MAX_ML_THRESHOLD, DEFAULT_ML_CONFIDENCE_THRESHOLD)
        prefs(context).edit().putFloat(KEY_ML_CONFIDENCE_THRESHOLD, safe).apply()
        bumpVersion()
    }

    // ======================
    // SPEAKER VERIFICATION SETTINGS
    // ======================

    fun isSpeakerVerificationEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SPEAKER_VERIFICATION_ENABLED, DEFAULT_SPEAKER_VERIFICATION_ENABLED)

    fun setSpeakerVerificationEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SPEAKER_VERIFICATION_ENABLED, enabled).apply()
        bumpVersion()
    }

    fun getSpeakerThreshold(context: Context): Float =
        sanitizeFloat(
            prefs(context).getFloat(KEY_SPEAKER_THRESHOLD, DEFAULT_SPEAKER_THRESHOLD),
            MIN_SPEAKER_THRESHOLD,
            MAX_SPEAKER_THRESHOLD,
            DEFAULT_SPEAKER_THRESHOLD
        )

    fun setSpeakerThreshold(context: Context, threshold: Float) {
        val safe = sanitizeFloat(threshold, MIN_SPEAKER_THRESHOLD, MAX_SPEAKER_THRESHOLD, DEFAULT_SPEAKER_THRESHOLD)
        prefs(context).edit().putFloat(KEY_SPEAKER_THRESHOLD, safe).apply()
        bumpVersion()
    }

    fun getUserEmbedding(context: Context): FloatArray? {
        synchronized(embeddingLock) {
            if (embeddingCacheLoaded) {
                return cachedEmbedding?.copyOf()
            }
            val parsed = parseEmbedding(prefs(context).getString(KEY_USER_EMBEDDING, null))
            cachedEmbedding = parsed
            embeddingCacheLoaded = true
            return parsed?.copyOf()
        }
    }

    fun setUserEmbedding(context: Context, embedding: FloatArray) {
        if (!isValidEmbedding(embedding)) {
            Log.w(TAG, "[SET] Rejected invalid user embedding (empty or non-finite)")
            return
        }
        val encoded = embedding.joinToString(",")
        prefs(context).edit().putString(KEY_USER_EMBEDDING, encoded).apply()
        synchronized(embeddingLock) {
            cachedEmbedding = embedding.copyOf()
            embeddingCacheLoaded = true
        }
        bumpVersion()
    }

    /**
     * Atomically stores the enrolled embedding and updates the verification toggle.
     */
    fun saveEnrollment(context: Context, embedding: FloatArray, enableVerification: Boolean = true): Boolean {
        if (!isValidEmbedding(embedding)) {
            Log.w(TAG, "[ENROLL] Rejected invalid embedding")
            return false
        }
        val encoded = embedding.joinToString(",")
        prefs(context).edit()
            .putString(KEY_USER_EMBEDDING, encoded)
            .putBoolean(KEY_SPEAKER_VERIFICATION_ENABLED, enableVerification)
            .apply()
        synchronized(embeddingLock) {
            cachedEmbedding = embedding.copyOf()
            embeddingCacheLoaded = true
        }
        bumpVersion()
        return true
    }

    fun clearUserEmbedding(context: Context) {
        prefs(context).edit().remove(KEY_USER_EMBEDDING).apply()
        synchronized(embeddingLock) {
            cachedEmbedding = null
            embeddingCacheLoaded = true
        }
        bumpVersion()
    }

    private fun parseEmbedding(encoded: String?): FloatArray? {
        if (encoded.isNullOrBlank()) return null
        return try {
            val parts = encoded.split(",")
            if (parts.isEmpty()) return null
            val result = FloatArray(parts.size)
            for (i in parts.indices) {
                val value = parts[i].toFloat()
                if (!value.isFinite()) return null
                result[i] = value
            }
            result
        } catch (e: NumberFormatException) {
            Log.w(TAG, "Corrupted user embedding ignored: ${e.message}")
            null
        }
    }

    private fun isValidEmbedding(embedding: FloatArray): Boolean =
        embedding.isNotEmpty() && embedding.all { it.isFinite() }

    // ======================
    // CUSTOM: PAUSE
    // ======================

    fun getCustomPauseDurationMs(context: Context): Long {
        val sec = prefs(context).getInt(KEY_CUSTOM_PAUSE_SEC, DEFAULT_CUSTOM_PAUSE_SEC)
            .coerceIn(MIN_PAUSE_SEC, MAX_PAUSE_SEC)
        return sec * 1000L
    }

    fun setCustomPauseSeconds(context: Context, sec: Int) {
        val safe = sec.coerceIn(MIN_PAUSE_SEC, MAX_PAUSE_SEC)
        prefs(context).edit().putInt(KEY_CUSTOM_PAUSE_SEC, safe).apply()
        bumpVersion()
        logDebug("[CUSTOM] pause set=$safe s")
    }

    // ======================
    // CUSTOM: SENSITIVITY
    // ======================

    fun getCustomVoiceSensitivity(context: Context): Float =
        sanitizeFloat(
            prefs(context).getFloat(KEY_CUSTOM_SENSITIVITY, DEFAULT_CUSTOM_SENSITIVITY),
            MIN_SENSITIVITY,
            MAX_SENSITIVITY,
            DEFAULT_CUSTOM_SENSITIVITY
        )

    fun setCustomVoiceSensitivity(context: Context, value: Float) {
        val safe = sanitizeFloat(value, MIN_SENSITIVITY, MAX_SENSITIVITY, DEFAULT_CUSTOM_SENSITIVITY)
        prefs(context).edit().putFloat(KEY_CUSTOM_SENSITIVITY, safe).apply()
        bumpVersion()
        logDebug("[CUSTOM] sensitivity=$safe")
    }

    // ======================
    // CUSTOM: MIN SPEECH
    // ======================

    fun getCustomMinSpeechMs(context: Context): Long =
        prefs(context).getLong(KEY_CUSTOM_MIN_SPEECH, DEFAULT_CUSTOM_MIN_SPEECH)
            .coerceIn(MIN_SPEECH_MS, MAX_SPEECH_MS)

    fun setCustomMinSpeechMs(context: Context, ms: Long) {
        val safe = ms.coerceIn(MIN_SPEECH_MS, MAX_SPEECH_MS)
        prefs(context).edit().putLong(KEY_CUSTOM_MIN_SPEECH, safe).apply()
        bumpVersion()
        logDebug("[CUSTOM] minSpeech=$safe")
    }

    // ======================
    // CUSTOM: ENERGY
    // ======================

    fun getCustomMinEnergy(context: Context): Int =
        prefs(context).getInt(KEY_CUSTOM_MIN_ENERGY, DEFAULT_CUSTOM_MIN_ENERGY)
            .coerceIn(MIN_ENERGY, MAX_ENERGY)

    fun setCustomMinEnergy(context: Context, energy: Int) {
        val safe = energy.coerceIn(MIN_ENERGY, MAX_ENERGY)
        prefs(context).edit().putInt(KEY_CUSTOM_MIN_ENERGY, safe).apply()
        bumpVersion()
        logDebug("[CUSTOM] minEnergy=$safe")
    }

    // ======================
    // CUSTOM: VAD MODE
    // ======================

    fun getCustomVadMode(context: Context): Int =
        prefs(context).getInt(KEY_CUSTOM_VAD_MODE, DEFAULT_CUSTOM_VAD_MODE)
            .coerceIn(MIN_VAD_MODE, MAX_VAD_MODE)

    fun setCustomVadMode(context: Context, mode: Int) {
        val safe = mode.coerceIn(MIN_VAD_MODE, MAX_VAD_MODE)
        prefs(context).edit().putInt(KEY_CUSTOM_VAD_MODE, safe).apply()
        bumpVersion()
        logDebug("[CUSTOM] vadMode=$safe")
    }

    // ======================
    // RESET & MIGRATION
    // ======================

    /**
     * Atomically resets all persisted preferences back to defaults.
     */
    fun resetAll(context: Context) {
        prefs(context).edit()
            .clear()
            .putInt(KEY_PREFS_VERSION, CURRENT_PREFS_VERSION)
            .apply()
        synchronized(embeddingLock) {
            cachedEmbedding = null
            embeddingCacheLoaded = true
        }
        bumpVersion()
        logDebug("[RESET] All preferences cleared")
    }

    fun migrate(context: Context) {
        val p = prefs(context)
        val version = p.getInt(KEY_PREFS_VERSION, 0)
        if (version >= CURRENT_PREFS_VERSION) return

        val editor = p.edit()
        // Drop stale persisted runtime flag from v1
        editor.remove(KEY_SERVICE_RUNNING)
        // Normalize stored profile enum name to stable lowercase ID
        val storedProfile = p.getString(KEY_SELECTED_PROFILE, null)
        if (storedProfile != null) {
            editor.putString(KEY_SELECTED_PROFILE, AudioProfile.fromStorage(storedProfile).id)
        }
        // Reset default auto-resume to true if it was never explicitly tuned during migration
        if (version < 2 && !p.contains(KEY_AUTO_RESUME)) {
            editor.putBoolean(KEY_AUTO_RESUME, DEFAULT_AUTO_RESUME)
        }
        editor.putInt(KEY_PREFS_VERSION, CURRENT_PREFS_VERSION).apply()
        logDebug("[MIGRATION] Upgraded prefs $version → $CURRENT_PREFS_VERSION")
    }
}
