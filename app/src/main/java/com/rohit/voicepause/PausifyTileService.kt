package com.rohit.voicepause

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

/**
 * Android Quick Settings tile for toggling Pausify voice monitoring from the shade.
 * Stateless by design: always reads real service state & permission status on bind/tap.
 */
class PausifyTileService : TileService() {

    companion object {
        private const val TAG = "VoicePause/QSTile"

        fun requestTileSync(context: Context) {
            val appCtx = context.applicationContext
            try {
                requestListeningState(
                    appCtx,
                    ComponentName(appCtx, PausifyTileService::class.java)
                )
            } catch (e: Exception) {
                Log.w(TAG, "requestListeningState failed: ${e.message}")
            }
        }

        fun canPromptAddTile(): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        fun promptAddTile(context: Context, onResult: (Int) -> Unit) {
            val appCtx = context.applicationContext
            val manager = appCtx.getSystemService(StatusBarManager::class.java) ?: run {
                onResult(StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED)
                return
            }
            manager.requestAddTileService(
                ComponentName(appCtx, PausifyTileService::class.java),
                appCtx.getString(R.string.qs_tile_label),
                Icon.createWithResource(appCtx, R.drawable.ic_qs_tile),
                ContextCompat.getMainExecutor(appCtx)
            ) { resultCode ->
                onResult(resultCode)
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        syncTile()
    }

    override fun onClick() {
        super.onClick()
        // Non-sensitive media toggle: allow direct lock-screen toggling per spec §3.4.
        if (!hasRecordAudioPermission()) {
            syncTile()
            openActivityAndCollapse(MainActivity::class.java)
            return
        }

        val isRunning = VoiceMonitorService.isRunningFlow.value
        if (isRunning) {
            stopService(Intent(this, VoiceMonitorService::class.java))
            updateTileUi(isRunning = false, hasPermission = true)
        } else {
            // Do NOT optimistically paint STATE_ACTIVE — wait for VoiceMonitorService to
            // actually enter foreground and call requestTileSync().
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // Android 14+ blocks starting microphone FGS directly from TileService.onClick()
                // (missing while-in-use foreground state). Launch a 1-frame translucent trampoline.
                openActivityAndCollapse(TileStartActivity::class.java)
            } else {
                val started = startMonitorServiceSafely()
                if (!started) {
                    updateTileUi(isRunning = false, hasPermission = hasRecordAudioPermission())
                    openActivityAndCollapse(MainActivity::class.java)
                }
            }
        }
    }

    private fun syncTile() {
        updateTileUi(
            isRunning = VoiceMonitorService.isRunningFlow.value,
            hasPermission = hasRecordAudioPermission()
        )
    }

    private fun updateTileUi(isRunning: Boolean, hasPermission: Boolean) {
        val tile = qsTile ?: return
        val profileName = Settings.getSelectedProfile(applicationContext).displayName

        tile.label = getString(R.string.qs_tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_tile)

        when {
            !hasPermission -> {
                // Keep STATE_INACTIVE (clickable) so tapping opens the app to grant permission.
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Setup needed"
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    tile.stateDescription = "Permission required"
                }
                tile.contentDescription = "Pausify requires microphone permission"
            }

            isRunning -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = profileName
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    tile.stateDescription = "Active"
                }
                tile.contentDescription = "Pausify monitoring active, $profileName profile"
            }

            else -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Off"
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    tile.stateDescription = "Stopped"
                }
                tile.contentDescription = "Pausify monitoring stopped"
            }
        }

        tile.updateTile()
    }

    private fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    private fun startMonitorServiceSafely(): Boolean {
        val intent = Intent(this, VoiceMonitorService::class.java)
        return try {
            ContextCompat.startForegroundService(this, intent)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot start monitoring (permission): ${e.message}")
            false
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                Log.w(TAG, "Foreground service start blocked from tile: ${e.message}")
            } else {
                Log.e(TAG, "Tile start error: ${e.message}", e)
            }
            false
        }
    }

    private fun openActivityAndCollapse(target: Class<*>) {
        val intent = Intent(this, target).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                target.name.hashCode(),
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
