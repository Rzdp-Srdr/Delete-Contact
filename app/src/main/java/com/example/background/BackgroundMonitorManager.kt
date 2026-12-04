package com.example.background

import android.content.Context
import android.provider.ContactsContract
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.CleanerPreferencesRepository
import com.example.data.CleanerSettingsState
import java.util.concurrent.TimeUnit

class BackgroundMonitorManager(
    private val context: Context,
    private val prefsRepo: CleanerPreferencesRepository
) {
    private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }

    suspend fun syncSchedule(settings: CleanerSettingsState, resetTimer: Boolean = false) {
        if (!settings.backgroundMonitoringEnabled) {
            workManager.cancelUniqueWork(WORK_NAME_INTERVAL_SCAN)
            workManager.cancelUniqueWork(WORK_NAME_CONTENT_CHANGE)
            prefsRepo.setNextScheduledRunMs(0L)
            return
        }

        if (settings.scanIntervalMinutes > 0) {
            scheduleIntervalRun(
                intervalMinutes = settings.scanIntervalMinutes,
                replaceExisting = resetTimer
            )
        } else {
            workManager.cancelUniqueWork(WORK_NAME_INTERVAL_SCAN)
            prefsRepo.setNextScheduledRunMs(0L)
        }

        if (settings.autoScanOnChangeEnabled) {
            armContentUriTrigger(replaceExisting = false)
        } else {
            workManager.cancelUniqueWork(WORK_NAME_CONTENT_CHANGE)
        }
    }

    suspend fun scheduleIntervalRun(intervalMinutes: Int, replaceExisting: Boolean) {
        if (intervalMinutes <= 0) {
            workManager.cancelUniqueWork(WORK_NAME_INTERVAL_SCAN)
            prefsRepo.setNextScheduledRunMs(0L)
            return
        }

        val delayMinutes = intervalMinutes.toLong().coerceAtLeast(1L)
        val policy = if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP

        val request = OneTimeWorkRequestBuilder<ContactScanWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setInputData(workDataOf(ContactScanWorker.KEY_TRIGGER to ContactScanWorker.TRIGGER_INTERVAL))
            .addTag(TAG_BACKGROUND_MONITOR)
            .build()

        workManager.enqueueUniqueWork(WORK_NAME_INTERVAL_SCAN, policy, request)
        val nextRunAt = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(delayMinutes)
        prefsRepo.setNextScheduledRunMs(nextRunAt)
    }

    fun armContentUriTrigger(replaceExisting: Boolean) {
        val constraints = Constraints.Builder()
            .addContentUriTrigger(ContactsContract.Contacts.CONTENT_URI, true)
            .setTriggerContentUpdateDelay(5, TimeUnit.SECONDS)
            .setTriggerContentMaxDelay(20, TimeUnit.SECONDS)
            .build()

        val request = OneTimeWorkRequestBuilder<ContactScanWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(ContactScanWorker.KEY_TRIGGER to ContactScanWorker.TRIGGER_CONTENT_CHANGE))
            .addTag(TAG_CONTENT_OBSERVER)
            .build()

        val policy = if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        workManager.enqueueUniqueWork(WORK_NAME_CONTENT_CHANGE, policy, request)
    }

    companion object {
        const val WORK_NAME_INTERVAL_SCAN = "auto_contact_cleaner_interval_scan"
        const val WORK_NAME_CONTENT_CHANGE = "auto_contact_cleaner_content_change"
        const val TAG_BACKGROUND_MONITOR = "auto_cleaner_interval"
        const val TAG_CONTENT_OBSERVER = "auto_cleaner_content_change"
    }
}
