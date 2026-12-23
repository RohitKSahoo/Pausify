package com.rohit.voicepause

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveMediaInfo(
    val packageName: String,
    val appName: String,
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val albumArt: Bitmap? = null
)

/**
 * Optional NotificationListenerService that exposes the currently active media session
 * (app package, icon source, title, artist, album art) for the Live Monitor screen.
 */
class MediaSessionListenerService : NotificationListenerService() {

    companion object {
        private const val TAG = "VoicePause/MediaSess"

        private val _activeMediaFlow = MutableStateFlow<ActiveMediaInfo?>(null)
        val activeMediaFlow: StateFlow<ActiveMediaInfo?> = _activeMediaFlow.asStateFlow()

        fun isAccessGranted(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

        fun refreshSnapshot(context: Context) {
            if (!isAccessGranted(context)) {
                _activeMediaFlow.value = null
                return
            }
            try {
                val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
                val component = ComponentName(context, MediaSessionListenerService::class.java)
                val controllers = manager.getActiveSessions(component)
                _activeMediaFlow.value = pickBestMedia(context, controllers)
            } catch (e: SecurityException) {
                Log.w(TAG, "Notification access unavailable: ${e.message}")
                _activeMediaFlow.value = null
            }
        }

        fun loadAppIcon(context: Context, packageName: String): Drawable? = try {
            context.packageManager.getApplicationIcon(packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

        private fun pickBestMedia(context: Context, controllers: List<MediaController>): ActiveMediaInfo? {
            if (controllers.isEmpty()) return null
            val chosen = controllers.firstOrNull {
                it.playbackState?.state == PlaybackState.STATE_PLAYING
            } ?: controllers.firstOrNull {
                it.playbackState?.state == PlaybackState.STATE_PAUSED ||
                    it.playbackState?.state == PlaybackState.STATE_BUFFERING
            } ?: controllers.first()

            val pkg = chosen.packageName
            val appName = try {
                val info = context.packageManager.getApplicationInfo(pkg, 0)
                context.packageManager.getApplicationLabel(info).toString()
            } catch (_: PackageManager.NameNotFoundException) {
                pkg
            }
            val meta = chosen.metadata
            val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?: appName
            val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ?: ""
            val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            val isPlaying = chosen.playbackState?.state == PlaybackState.STATE_PLAYING

            return ActiveMediaInfo(
                packageName = pkg,
                appName = appName,
                title = title,
                artist = artist,
                isPlaying = isPlaying,
                albumArt = art
            )
        }
    }

    private var sessionManager: MediaSessionManager? = null
    private var activeControllers: List<MediaController> = emptyList()

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            updateFromControllers(activeControllers)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            updateFromControllers(activeControllers)
        }
    }

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attachCallbacks(controllers ?: emptyList())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        try {
            val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            sessionManager = manager
            val component = ComponentName(this, MediaSessionListenerService::class.java)
            manager.addOnActiveSessionsChangedListener(sessionsChangedListener, component)
            attachCallbacks(manager.getActiveSessions(component))
        } catch (e: SecurityException) {
            Log.w(TAG, "Unable to attach media session listener: ${e.message}")
        }
    }

    override fun onListenerDisconnected() {
        detachCallbacks()
        try {
            sessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        } catch (_: Exception) {
        }
        sessionManager = null
        _activeMediaFlow.value = null
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        detachCallbacks()
        try {
            sessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        } catch (_: Exception) {
        }
        sessionManager = null
        super.onDestroy()
    }

    private fun attachCallbacks(controllers: List<MediaController>) {
        detachCallbacks()
        activeControllers = controllers
        for (controller in controllers) {
            try {
                controller.registerCallback(controllerCallback)
            } catch (_: Exception) {
            }
        }
        updateFromControllers(controllers)
    }

    private fun detachCallbacks() {
        for (controller in activeControllers) {
            try {
                controller.unregisterCallback(controllerCallback)
            } catch (_: Exception) {
            }
        }
        activeControllers = emptyList()
    }

    private fun updateFromControllers(controllers: List<MediaController>) {
        _activeMediaFlow.value = pickBestMedia(applicationContext, controllers)
    }
}
