package com.rohit.voicepause.updater

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rohit.voicepause.MainActivity
import com.rohit.voicepause.R

/**
 * Zero-dependency daily background update checker using Android JobScheduler.
 * Shares ETag + cached JSON + skipped/notified version state with UpdateManager.
 */
class UpdateCheckJobService : JobService() {

    companion object {
        private const val TAG = "VoicePause/UpdateJob"
        private const val JOB_ID = 4401
        private const val CHANNEL_ID = "pausify_updates"
        private const val NOTIFICATION_ID = 2001
        private const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1_000L

        const val EXTRA_TRIGGER_UPDATE_CHECK = "trigger_update_check"

        fun schedule(context: Context) {
            val appCtx = context.applicationContext
            val scheduler = appCtx.getSystemService(JobScheduler::class.java) ?: return
            if (scheduler.getPendingJob(JOB_ID) != null) return

            val component = ComponentName(appCtx, UpdateCheckJobService::class.java)
            val jobInfo = JobInfo.Builder(JOB_ID, component)
                .setPeriodic(CHECK_INTERVAL_MS)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setRequiresBatteryNotLow(true)
                .setPersisted(true)
                .build()

            val result = scheduler.schedule(jobInfo)
            Log.d(TAG, "Scheduled daily update check job (result=$result)")
        }
    }

    @Volatile
    private var workerThread: Thread? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        workerThread = Thread({
            try {
                when (val result = UpdateManager.checkForUpdates(applicationContext, force = false)) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        val info = result.info
                        if (UpdateManager.getNotifiedVersion(applicationContext) != info.latestVersion) {
                            postUpdateNotification(info)
                            UpdateManager.markNotifiedVersion(applicationContext, info.latestVersion)
                        }
                    }
                    else -> Unit
                }
            } catch (e: Exception) {
                Log.w(TAG, "Background update check failed: ${e.message}")
            } finally {
                jobFinished(params, false)
            }
        }, "PausifyUpdateJob").apply { start() }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        workerThread?.interrupt()
        workerThread = null
        return true
    }

    private fun postUpdateNotification(info: UpdateInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "App Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            manager.createNotificationChannel(channel)
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TRIGGER_UPDATE_CHECK, true)
        }
        val pi = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Pausify v${info.latestVersion} available")
            .setContentText("Tap to review changelog and update.")
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification blocked: ${e.message}")
        }
    }
}
