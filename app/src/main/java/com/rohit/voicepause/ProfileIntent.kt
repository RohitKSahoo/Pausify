package com.rohit.voicepause

/**
 * Legacy broadcast constants kept for external compatibility.
 * In-process profile updates now flow directly via [Settings.settingsVersion]
 * and [VoiceMonitorService].
 */
@Deprecated("In-process profile changes are observed via Settings.settingsVersion")
object ProfileIntent {
    const val ACTION_PROFILE_CHANGED =
        "com.rohit.voicepause.ACTION_PROFILE_CHANGED"

    const val EXTRA_PROFILE_NAME = "extra_profile_name"
}
