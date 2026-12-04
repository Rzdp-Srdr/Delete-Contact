package com.example.background

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.AutoCleanerApplication

class ContactScanWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = AutoCleanerApplication.from(applicationContext)
        val settings = app.prefsRepo.getCurrentSettings()
        val trigger = inputData.getString(KEY_TRIGGER) ?: TRIGGER_INTERVAL

        if (!settings.backgroundMonitoringEnabled) {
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

        if (hasRead && hasWrite) {
            val skipDueToSelfWrite = trigger == TRIGGER_CONTENT_CHANGE &&
                app.cleanerEngine.isWithinSelfWriteCooldown()

            if (!skipDueToSelfWrite) {
                val shouldRun = when (trigger) {
                    TRIGGER_CONTENT_CHANGE -> settings.autoScanOnChangeEnabled
                    else -> settings.scanIntervalMinutes > 0
                }
                if (shouldRun) {
                    val result = app.cleanerEngine.scanAndClean(
                        cleanDuplicates = settings.autoCleanEnabled
                    )
                    if (result.duplicatesRemovedCount > 0 && settings.notificationsEnabled) {
                        app.notifier.notifyDuplicatesCleaned(
                            removedCount = result.duplicatesRemovedCount,
                            targetCount = result.detectedBeforeCleanCount,
                            totalContactsBefore = result.totalContactsBefore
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

        return Result.success()
    }

    companion object {
        const val KEY_TRIGGER = "scan_trigger"
        const val TRIGGER_INTERVAL = "interval"
        const val TRIGGER_CONTENT_CHANGE = "content_change"
    }
}
