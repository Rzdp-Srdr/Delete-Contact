package com.example.background

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.AutoCleanerApplication
import com.example.data.CleaningProgress

class ContactScanWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = AutoCleanerApplication.from(applicationContext)
        val settings = app.prefsRepo.getCurrentSettings()
        val trigger = inputData.getString(KEY_TRIGGER) ?: TRIGGER_INTERVAL

        if (!settings.backgroundMonitoringEnabled) {
            app.notifier.showOrCancelPermanentMonitorNotification(
                enabled = false,
                intervalMinutes = settings.scanIntervalMinutes,
                hasContactsPermission = false
            )
            return Result.success()
        }

        val hasRead = ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        val hasWrite = ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.WRITE_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        val hasContactsPermission = hasRead && hasWrite

        app.notifier.showOrCancelPermanentMonitorNotification(
            enabled = true,
            intervalMinutes = settings.scanIntervalMinutes,
            hasContactsPermission = hasContactsPermission
        )

        if (hasContactsPermission) {
            val skipDueToSelfWrite = trigger == TRIGGER_CONTENT_CHANGE &&
                app.cleanerEngine.isWithinSelfWriteCooldown()

            if (!skipDueToSelfWrite) {
                val shouldRun = when (trigger) {
                    TRIGGER_CONTENT_CHANGE -> settings.autoScanOnChangeEnabled
                    else -> settings.scanIntervalMinutes > 0
                }
                if (shouldRun) {
                    runCatching {
                        setForeground(
                            app.notifier.createForegroundInfo(
                                CleaningProgress(
                                    phaseLabel = "Scanning contacts for duplicates…",
                                    processedCount = 0,
                                    cleanedCount = 0,
                                    lockedCount = 0,
                                    targetCount = 0,
                                    totalContacts = 0,
                                    fraction = 0.05f
                                )
                            )
                        )
                    }

                    val result = try {
                        app.cleanerEngine.scanAndClean(
                            cleanDuplicates = settings.autoCleanEnabled,
                            onProgress = { progress ->
                                if (settings.notificationsEnabled) {
                                    app.notifier.updateLiveCleaningProgress(progress)
                                }
                            }
                        )
                    } finally {
                        app.notifier.cancelLiveProgressNotification()
                    }

                    if ((result.duplicatesRemovedCount > 0 || result.lockedCount > 0) &&
                        settings.notificationsEnabled
                    ) {
                        app.notifier.notifyDuplicatesCleaned(
                            removedCount = result.duplicatesRemovedCount,
                            targetCount = result.detectedBeforeCleanCount,
                            totalContactsBefore = result.totalContactsBefore,
                            lockedCount = result.lockedCount
                        )
                    }
                }
            }
        }

        // Continuously reschedule the next check (e.g., every 10 minutes) and re-arm content trigger
        if (trigger == TRIGGER_INTERVAL && settings.scanIntervalMinutes > 0) {
            app.monitorManager.scheduleIntervalRun(
                intervalMinutes = settings.scanIntervalMinutes,
                replaceExisting = true
            )
        } else if (trigger == TRIGGER_CONTENT_CHANGE && settings.autoScanOnChangeEnabled) {
            app.monitorManager.armContentUriTrigger(replaceExisting = true)
        }

        app.notifier.showOrCancelPermanentMonitorNotification(
            enabled = true,
            intervalMinutes = settings.scanIntervalMinutes,
            hasContactsPermission = hasContactsPermission
        )

        return Result.success()
    }

    companion object {
        const val KEY_TRIGGER = "scan_trigger"
        const val TRIGGER_INTERVAL = "interval"
        const val TRIGGER_CONTENT_CHANGE = "content_change"
    }
}
