package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.background.BackgroundMonitorManager
import com.example.background.CleaningNotifier
import com.example.background.ContactChangeObserver
import com.example.data.CleanerPreferencesRepository
import com.example.data.CleanerSettingsState
import com.example.engine.ContactsProviderRepository
import com.example.engine.DuplicateCleanerEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AutoCleanerApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val prefsRepo by lazy { CleanerPreferencesRepository(this) }
    val contactsRepo by lazy { ContactsProviderRepository(this) }
    val cleanerEngine by lazy { DuplicateCleanerEngine(contactsRepo, prefsRepo) }
    val monitorManager by lazy { BackgroundMonitorManager(this, prefsRepo) }
    val notifier by lazy { CleaningNotifier(this) }

    val contactChangeObserver by lazy {
        ContactChangeObserver(
            context = this,
            scope = appScope,
            isWithinCooldown = { cleanerEngine.isWithinSelfWriteCooldown() },
            onContactsChanged = {
                val settings = prefsRepo.getCurrentSettings()
                if (settings.backgroundMonitoringEnabled && settings.autoScanOnChangeEnabled && hasContactsPermission()) {
                    val result = try {
                        cleanerEngine.scanAndClean(
                            cleanDuplicates = settings.autoCleanEnabled,
                            onProgress = { progress ->
                                if (settings.notificationsEnabled) {
                                    notifier.updateLiveCleaningProgress(progress)
                                }
                            }
                        )
                    } finally {
                        notifier.cancelLiveProgressNotification()
                    }
                    if ((result.duplicatesRemovedCount > 0 || result.lockedCount > 0) &&
                        settings.notificationsEnabled
                    ) {
                        notifier.notifyDuplicatesCleaned(
                            removedCount = result.duplicatesRemovedCount,
                            targetCount = result.detectedBeforeCleanCount,
                            totalContactsBefore = result.totalContactsBefore,
                            lockedCount = result.lockedCount
                        )
                    }
                }
            }
        )
    }

    override fun onCreate() {
        super.onCreate()
        notifier.ensureChannel()
        appScope.launch {
            val settings = prefsRepo.getCurrentSettings()
            syncPermanentMonitorNotification(settings)
            monitorManager.syncSchedule(settings, resetTimer = false)
            if (hasContactsPermission()) {
                contactChangeObserver.register()
            }
        }
    }

    fun syncPermanentMonitorNotification(settings: CleanerSettingsState) {
        notifier.showOrCancelPermanentMonitorNotification(
            enabled = settings.backgroundMonitoringEnabled,
            intervalMinutes = settings.scanIntervalMinutes,
            hasContactsPermission = hasContactsPermission()
        )
    }

    fun registerObserverIfPermitted() {
        if (hasContactsPermission()) {
            contactChangeObserver.register()
        }
    }

    fun hasContactsPermission(): Boolean {
        val read = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        val write = ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        return read && write
    }

    companion object {
        fun from(context: Context): AutoCleanerApplication =
            context.applicationContext as AutoCleanerApplication
    }
}
