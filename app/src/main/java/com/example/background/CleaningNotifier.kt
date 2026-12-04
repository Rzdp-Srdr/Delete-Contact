package com.example.background

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ForegroundInfo
import com.example.MainActivity
import com.example.R
import com.example.data.CleaningProgress

class CleaningNotifier(private val context: Context) {

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val resultsChannel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = context.getString(R.string.notification_channel_desc)
                }
                manager.createNotificationChannel(resultsChannel)
            }

            if (manager.getNotificationChannel(CHANNEL_ONGOING_ID) == null) {
                val ongoingChannel = NotificationChannel(
                    CHANNEL_ONGOING_ID,
                    context.getString(R.string.notification_channel_ongoing_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notification_channel_ongoing_desc)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(ongoingChannel)
            }

            if (manager.getNotificationChannel(CHANNEL_PROGRESS_ID) == null) {
                val progressChannel = NotificationChannel(
                    CHANNEL_PROGRESS_ID,
                    context.getString(R.string.notification_channel_progress_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notification_channel_progress_desc)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(progressChannel)
            }
        }
    }

    fun showOrCancelPermanentMonitorNotification(
        enabled: Boolean,
        intervalMinutes: Int,
        hasContactsPermission: Boolean = true
    ) {
        ensureChannel()
        val notificationManager = NotificationManagerCompat.from(context)
        if (!enabled) {
            notificationManager.cancel(ONGOING_NOTIFICATION_ID)
            return
        }
        if (!hasNotificationPermission()) return

        val scheduleLabel = when {
            !hasContactsPermission ->
                "Background guard ready — grant Contacts permission to start scanning."
            intervalMinutes > 0 ->
                "Running in background • checks every $intervalMinutes min & on contact changes"
            else ->
                "Running in background • checks automatically when contacts change"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ONGOING_ID)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle("Auto Contact Cleaner is active")
            .setContentText(scheduleLabel)
            .setStyle(NotificationCompat.BigTextStyle().bigText(scheduleLabel))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(createLaunchPendingIntent())
            .build()

        notificationManager.notify(ONGOING_NOTIFICATION_ID, notification)
    }

    fun createForegroundInfo(progress: CleaningProgress): ForegroundInfo {
        ensureChannel()
        val notification = buildLiveProgressNotification(progress)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                PROGRESS_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(PROGRESS_NOTIFICATION_ID, notification)
        }
    }

    fun updateLiveCleaningProgress(progress: CleaningProgress) {
        ensureChannel()
        if (!hasNotificationPermission()) return
        NotificationManagerCompat.from(context)
            .notify(PROGRESS_NOTIFICATION_ID, buildLiveProgressNotification(progress))
    }

    fun cancelLiveProgressNotification() {
        NotificationManagerCompat.from(context).cancel(PROGRESS_NOTIFICATION_ID)
    }

    private fun buildLiveProgressNotification(progress: CleaningProgress): Notification {
        val pct = (progress.fraction.coerceIn(0f, 1f) * 100).toInt()
        val hasTargets = progress.targetCount > 0
        val safeProcessed = if (hasTargets) {
            progress.processedCount.coerceIn(0, progress.targetCount)
        } else {
            0
        }

        val title = if (hasTargets) {
            "Cleaning Contacts • $safeProcessed/${progress.targetCount} ($pct%)"
        } else {
            "Scanning Contacts • $pct%"
        }

        val detail = if (hasTargets) {
            buildString {
                append("$safeProcessed / ${progress.targetCount} processed")
                append(" • ${progress.cleanedCount} deleted")
                if (progress.lockedCount > 0) {
                    append(" • ${progress.lockedCount} OS-locked")
                }
                if (progress.totalContacts > 0) {
                    append(" (out of ${progress.totalContacts} contacts)")
                }
            }
        } else {
            progress.phaseLabel
        }

        return NotificationCompat.Builder(context, CHANNEL_PROGRESS_ID)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(
                if (hasTargets) progress.targetCount else 100,
                if (hasTargets) safeProcessed else pct,
                false
            )
            .setContentIntent(createLaunchPendingIntent())
            .build()
    }

    fun notifyDuplicatesCleaned(
        removedCount: Int,
        targetCount: Int = removedCount,
        totalContactsBefore: Int = 0,
        lockedCount: Int = 0
    ) {
        if (removedCount <= 0 && lockedCount <= 0) return
        ensureChannel()
        if (!hasNotificationPermission()) return

        val title = if (removedCount > 0) {
            context.getString(R.string.notification_cleaned_title)
        } else {
            "Duplicate check complete ($lockedCount OS-locked)"
        }

        val scopeText = buildString {
            if (totalContactsBefore > 0) {
                append("Cleaned $removedCount out of $targetCount duplicates (from $totalContactsBefore contacts).")
            } else {
                append("Cleaned $removedCount out of $targetCount duplicate entries.")
            }
            if (lockedCount > 0) {
                append(" $lockedCount synced entries are OS read-only and skipped.")
            } else {
                append(" Primary contact details were preserved safely.")
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_shield)
            .setContentTitle(title)
            .setContentText(scopeText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(scopeText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(createLaunchPendingIntent())
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun createLaunchPendingIntent(): PendingIntent {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val CHANNEL_ID = "auto_cleaner_results"
        const val CHANNEL_ONGOING_ID = "auto_cleaner_monitor_status"
        const val CHANNEL_PROGRESS_ID = "auto_cleaner_live_progress"
        private const val ONGOING_NOTIFICATION_ID = 4101
        private const val NOTIFICATION_ID = 4102
        private const val PROGRESS_NOTIFICATION_ID = 4103
    }
}
