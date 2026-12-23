package com.rohit.voicepause.audio

enum class AudioProfile(
    val id: String,
    val displayName: String,

    // How aggressive the VAD noise rejection is (0 = least aggressive, 3 = most aggressive)
    val vadAggressiveness: Int,

    // How long speech must be present before it counts
    val minSpeechMs: Long,

    // Minimum loudness (RMS) required to accept speech
    val minVoiceEnergy: Int,

    // Default hold time after last detected voice before resuming media
    val pauseHoldMs: Long,

    val isCustom: Boolean = false
) {

    QUIET(
        id = "quiet",
        displayName = "Quiet",
        vadAggressiveness = 1,
        minSpeechMs = 100L,
        minVoiceEnergy = 300,
        pauseHoldMs = 3_000L
    ),

    BUSY(
        id = "busy",
        displayName = "Busy",
        vadAggressiveness = 2,
        minSpeechMs = 450L,
        minVoiceEnergy = 400,
        pauseHoldMs = 5_000L
    ),

    TRAFFIC(
        id = "traffic",
        displayName = "Outdoors",
        vadAggressiveness = 3,
        minSpeechMs = 700L,
        minVoiceEnergy = 1_000,
        pauseHoldMs = 7_000L
    ),

    /**
     * User-tuned profile.
     * Raw fields are sentinels; always resolve via the helper methods below.
     */
    CUSTOM(
        id = "custom",
        displayName = "Custom",
        vadAggressiveness = -1,
        minSpeechMs = -1L,
        minVoiceEnergy = -1,
        pauseHoldMs = -1L,
        isCustom = true
    );

    fun resolveMinVoiceEnergy(customMinEnergy: Int): Int =
        if (isCustom) customMinEnergy else minVoiceEnergy

    fun resolveMinSpeechMs(customMinSpeechMs: Long): Long =
        if (isCustom) customMinSpeechMs else minSpeechMs

    fun resolveVadAggressiveness(customVadMode: Int): Int =
        if (isCustom) customVadMode else vadAggressiveness

    fun resolvePauseHoldMs(customPauseMs: Long): Long =
        if (isCustom) customPauseMs else pauseHoldMs

    companion object {
        fun fromStorage(raw: String?): AudioProfile {
            if (raw.isNullOrBlank()) return BUSY
            return entries.firstOrNull {
                it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
            } ?: BUSY
        }
    }
}
