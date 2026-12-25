package com.rohit.voicepause

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Translucent, zero-animation trampoline Activity launched from PausifyTileService.
 * On Android 14+ (API 34+), starting a foregroundServiceType="microphone" service
 * requires an eligible foreground window; TileService.onClick() alone is blocked.
 */
class TileStartActivity : Activity() {

    companion object {
        private const val TAG = "VoicePause/TileStart"
        private const val POLL_INTERVAL_MS = 40L
        private const val MAX_WAIT_MS = 1_000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private var startTimeMs = 0L

    private val waitForForeground = object : Runnable {
        override fun run() {
            val state = VoiceMonitorService.serviceStateFlow.value
            val elapsed = System.currentTimeMillis() - startTimeMs
            if (state == VoiceMonitorService.ServiceState.STARTING ||
                state == VoiceMonitorService.ServiceState.RUNNING ||
                elapsed >= MAX_WAIT_MS
            ) {
                finish()
                disableTransitions()
            } else {
                handler.postDelayed(this, POLL_INTERVAL_MS)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        disableTransitions()
        super.onCreate(savedInstanceState)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            try {
                ContextCompat.startForegroundService(
                    this,
                    Intent(this, VoiceMonitorService::class.java)
                )
                // Keep the invisible window alive until startForeground(..., MICROPHONE) completes
                // so Android 14/15 does not revoke while-in-use state mid-launch.
                startTimeMs = System.currentTimeMillis()
                handler.postDelayed(waitForForeground, POLL_INTERVAL_MS)
                return
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start VoiceMonitorService from trampoline: ${e.message}", e)
                PausifyTileService.requestTileSync(this)
            }
        } else {
            // Permission missing → open MainActivity so user can grant it.
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            )
            PausifyTileService.requestTileSync(this)
        }

        finish()
        disableTransitions()
    }

    override fun onDestroy() {
        handler.removeCallbacks(waitForForeground)
        super.onDestroy()
    }

    private fun disableTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
