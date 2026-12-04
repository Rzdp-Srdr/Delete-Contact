package com.example.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AutoCleanerApplication
import com.example.data.CleanOutcomeSummary
import com.example.data.CleanerSettingsState
import com.example.data.CleaningProgress
import com.example.data.ContactEditDraft
import com.example.data.DuplicateGroup
import com.example.data.ExcludedContactDisplay
import com.example.data.PreferredKeepRule
import com.example.data.RawContactRecord
import com.example.data.StorageSourceSummary
import com.example.engine.DuplicateDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MainUiState(
    val settings: CleanerSettingsState = CleanerSettingsState(),
    val hasContactsPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isIgnoringBatteryOptimizations: Boolean = false,
    val isScanning: Boolean = false,
    val scanProgress: Float = 0f,
    val cleaningProgress: CleaningProgress? = null,
    val lastCleanOutcome: CleanOutcomeSummary? = null,
    val duplicateGroups: List<DuplicateGroup> = emptyList(),
    val storageBreakdown: List<StorageSourceSummary> = emptyList(),
    val allRawContacts: List<RawContactRecord> = emptyList(),
    val manualDeleteRawIds: Set<Long> = emptySet(),
    val manualSavedRawId: Long? = null,
    val excludedContacts: List<ExcludedContactDisplay> = emptyList(),
    val statusBannerMessage: String? = null,
    val statusBannerIsError: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = AutoCleanerApplication.from(application)
    private val prefsRepo = app.prefsRepo
    private val contactsRepo = app.contactsRepo
    private val cleanerEngine = app.cleanerEngine
    private val monitorManager = app.monitorManager
    private val notifier = app.notifier

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        refreshSystemState()
        viewModelScope.launch {
            prefsRepo.settingsFlow.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
                app.syncPermanentMonitorNotification(settings)
                if (_uiState.value.hasContactsPermission) {
                    refreshExcludedContacts(settings.excludedContactIds)
                }
            }
        }
        if (hasContactsPermission()) {
            app.registerObserverIfPermitted()
            refreshContactsSnapshot()
        }
    }

    fun refreshSystemState() {
        val contactsGranted = hasContactsPermission()
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                app,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val powerManager = app.getSystemService(PowerManager::class.java)
        val batteryExempt = powerManager?.isIgnoringBatteryOptimizations(app.packageName) ?: false

        val previouslyGranted = _uiState.value.hasContactsPermission
        _uiState.update {
            it.copy(
                hasContactsPermission = contactsGranted,
                hasNotificationPermission = notifGranted,
                isIgnoringBatteryOptimizations = batteryExempt
            )
        }
        app.syncPermanentMonitorNotification(_uiState.value.settings)
        if (contactsGranted) {
            app.registerObserverIfPermitted()
            if (!previouslyGranted || _uiState.value.allRawContacts.isEmpty()) {
                refreshContactsSnapshot()
            }
        }
    }

    fun refreshContactsSnapshot() {
        if (!hasContactsPermission() || _uiState.value.isScanning) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanning = true,
                    scanProgress = 0.1f,
                    cleaningProgress = null
                )
            }
            runCatching {
                cleanerEngine.scanOnly { progress ->
                    _uiState.update {
                        it.copy(
                            scanProgress = progress.fraction,
                            cleaningProgress = progress
                        )
                    }
                }
            }.onSuccess { result ->
                _uiState.update { state ->
                    state.copy(
                        isScanning = false,
                        scanProgress = 1f,
                        cleaningProgress = null,
                        duplicateGroups = result.duplicateGroups,
                        storageBreakdown = result.storageBreakdown,
                        allRawContacts = result.allRawContacts,
                        manualDeleteRawIds = emptySet(),
                        manualSavedRawId = null
                    )
                }
                refreshExcludedContacts(_uiState.value.settings.excludedContactIds)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanProgress = 0f,
                        cleaningProgress = null,
                        statusBannerMessage = "Scan failed: ${err.localizedMessage ?: "Unable to read contacts"}",
                        statusBannerIsError = true
                    )
                }
            }
        }
    }

    fun scanNow() {
        if (!hasContactsPermission()) {
            _uiState.update {
                it.copy(
                    statusBannerMessage = "Contacts permission is required before scanning.",
                    statusBannerIsError = true
                )
            }
            return
        }
        if (_uiState.value.isScanning) return

        viewModelScope.launch {
            val autoClean = _uiState.value.settings.autoCleanEnabled
            _uiState.update {
                it.copy(
                    isScanning = true,
                    scanProgress = 0.08f,
                    cleaningProgress = null,
                    statusBannerMessage = null,
                    statusBannerIsError = false
                )
            }

            runCatching {
                try {
                    cleanerEngine.scanAndClean(cleanDuplicates = autoClean) { progress ->
                        _uiState.update {
                            it.copy(
                                scanProgress = progress.fraction,
                                cleaningProgress = progress
                            )
                        }
                        if (autoClean && _uiState.value.settings.notificationsEnabled && progress.targetCount > 0) {
                            notifier.updateLiveCleaningProgress(progress)
                        }
                    }
                } finally {
                    notifier.cancelLiveProgressNotification()
                }
            }.onSuccess { result ->
                if ((result.duplicatesRemovedCount > 0 || result.lockedCount > 0) &&
                    _uiState.value.settings.notificationsEnabled
                ) {
                    notifier.notifyDuplicatesCleaned(
                        removedCount = result.duplicatesRemovedCount,
                        targetCount = result.detectedBeforeCleanCount,
                        totalContactsBefore = result.totalContactsBefore,
                        lockedCount = result.lockedCount
                    )
                }
                val outcome = if (result.duplicatesRemovedCount > 0 || result.lockedCount > 0) {
                    CleanOutcomeSummary(
                        cleanedCount = result.duplicatesRemovedCount,
                        lockedCount = result.lockedCount,
                        targetCount = result.detectedBeforeCleanCount,
                        totalContactsBefore = result.totalContactsBefore,
                        remainingContacts = result.totalContacts,
                        actionLabel = "duplicate entries",
                        failureReason = result.failureReason,
                        lockedSources = result.lockedSources
                    )
                } else {
                    _uiState.value.lastCleanOutcome
                }
                val lockedSuffix = if (result.lockedCount > 0) {
                    " • ${result.lockedCount} OS-locked (${result.failureReason ?: "account read-only"})"
                } else {
                    ""
                }
                val message = when {
                    result.duplicatesRemovedCount > 0 ->
                        "Cleaned ${result.duplicatesRemovedCount} out of ${result.detectedBeforeCleanCount} duplicates (from ${result.totalContactsBefore} contacts • ${result.totalContacts} remaining)$lockedSuffix."
                    result.lockedCount > 0 ->
                        "0 / ${result.detectedBeforeCleanCount} deleted — ${result.lockedCount} blocked by Android OS (${result.failureReason ?: "read-only sync"})."
                    result.duplicatesDetectedCount > 0 && !autoClean ->
                        "Found ${result.duplicatesDetectedCount} duplicate entries out of ${result.totalContacts} contacts ready for your review."
                    else ->
                        "Scan complete. 0 duplicates found out of ${result.totalContacts} contacts."
                }
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanProgress = 1f,
                        cleaningProgress = null,
                        lastCleanOutcome = outcome,
                        duplicateGroups = result.duplicateGroups,
                        storageBreakdown = result.storageBreakdown,
                        allRawContacts = result.allRawContacts,
                        manualDeleteRawIds = emptySet(),
                        manualSavedRawId = null,
                        statusBannerMessage = message,
                        statusBannerIsError = result.duplicatesRemovedCount == 0 && result.lockedCount > 0
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanProgress = 0f,
                        cleaningProgress = null,
                        statusBannerMessage = "Could not complete scan: ${err.localizedMessage ?: "Unknown error"}",
                        statusBannerIsError = true
                    )
                }
            }
        }
    }

    /**
     * In a duplicate group, marks [keepRawId] as SAVE ONE and automatically sets all others as DELETE.
     */
    fun selectKeepInGroup(groupKey: String, keepRawId: Long) {
        _uiState.update { state ->
            val updated = state.duplicateGroups.map { grp ->
                if (grp.groupKey == groupKey) grp.copy(selectedKeepRawId = keepRawId) else grp
            }
            state.copy(duplicateGroups = updated)
        }
    }

    fun applyKeepRuleToAllGroups(rule: PreferredKeepRule) {
        viewModelScope.launch {
            prefsRepo.setPreferredKeepRule(rule)
            val currentRaw = _uiState.value.allRawContacts
            if (currentRaw.isNotEmpty()) {
                val recomputed = DuplicateDetector.detectDuplicates(
                    rawContacts = currentRaw,
                    excludedContactIds = _uiState.value.settings.excludedContactIds,
                    preferredKeepRule = rule
                )
                _uiState.update {
                    it.copy(
                        duplicateGroups = recomputed,
                        statusBannerMessage = "Updated keep selection to: ${rule.label}",
                        statusBannerIsError = false
                    )
                }
            }
        }
    }

    fun cleanReviewedDuplicates() {
        val groups = _uiState.value.duplicateGroups
        if (groups.isEmpty() || _uiState.value.isScanning) return

        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, scanProgress = 0.05f, cleaningProgress = null) }
            runCatching {
                val outcome = try {
                    cleanerEngine.cleanSelectedGroups(groups) { progress ->
                        _uiState.update {
                            it.copy(
                                scanProgress = progress.fraction * 0.85f,
                                cleaningProgress = progress
                            )
                        }
                        if (_uiState.value.settings.notificationsEnabled) {
                            notifier.updateLiveCleaningProgress(progress)
                        }
                    }
                } finally {
                    notifier.cancelLiveProgressNotification()
                }
                if ((outcome.cleanedCount > 0 || outcome.lockedCount > 0) &&
                    _uiState.value.settings.notificationsEnabled
                ) {
                    notifier.notifyDuplicatesCleaned(
                        removedCount = outcome.cleanedCount,
                        targetCount = outcome.targetCount,
                        totalContactsBefore = outcome.totalContactsBefore,
                        lockedCount = outcome.lockedCount
                    )
                }
                val refreshed = cleanerEngine.scanOnly { p ->
                    _uiState.update {
                        it.copy(scanProgress = 0.85f + p.fraction * 0.15f)
                    }
                }
                outcome to refreshed
            }.onSuccess { (outcome, refreshed) ->
                val lockedSuffix = if (outcome.lockedCount > 0) {
                    " • ${outcome.lockedCount} blocked by OS (${outcome.failureReason ?: "account read-only"})"
                } else {
                    ""
                }
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanProgress = 1f,
                        cleaningProgress = null,
                        lastCleanOutcome = outcome,
                        duplicateGroups = refreshed.duplicateGroups,
                        storageBreakdown = refreshed.storageBreakdown,
                        allRawContacts = refreshed.allRawContacts,
                        statusBannerMessage = "Cleaned ${outcome.cleanedCount} out of ${outcome.targetCount} duplicates (from ${outcome.totalContactsBefore} contacts • ${outcome.remainingContacts} remaining)$lockedSuffix.",
                        statusBannerIsError = outcome.cleanedCount == 0 && outcome.lockedCount > 0
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        cleaningProgress = null,
                        statusBannerMessage = "Cleanup failed: ${err.localizedMessage ?: "Unknown error"}",
                        statusBannerIsError = true
                    )
                }
            }
        }
    }

    fun toggleManualDelete(rawContactId: Long) {
        _uiState.update { state ->
            val next = state.manualDeleteRawIds.toMutableSet()
            if (!next.add(rawContactId)) {
                next.remove(rawContactId)
            }
            val nextSaved = if (state.manualSavedRawId == rawContactId) null else state.manualSavedRawId
            state.copy(manualDeleteRawIds = next, manualSavedRawId = nextSaved)
        }
    }

    /**
     * Selects ALL contacts in [visibleList] as DELETE except [keepRawId], which is chosen to SAVE ONE.
     */
    fun selectAllExceptOneToSave(keepRawId: Long, visibleList: List<RawContactRecord>) {
        val deleteIds = visibleList
            .map { it.rawContactId }
            .filter { it != keepRawId }
            .toSet()
        _uiState.update {
            it.copy(
                manualSavedRawId = keepRawId,
                manualDeleteRawIds = deleteIds,
                statusBannerMessage = "1 contact selected to keep; ${deleteIds.size} marked as Delete.",
                statusBannerIsError = false
            )
        }
    }

    fun clearManualSelection() {
        _uiState.update { it.copy(manualDeleteRawIds = emptySet(), manualSavedRawId = null) }
    }

    fun selectAllVisibleForDelete(visibleList: List<RawContactRecord>) {
        if (visibleList.isEmpty()) return
        val visibleIds = visibleList.map { it.rawContactId }
        _uiState.update { state ->
            val updated = state.manualDeleteRawIds.toMutableSet().apply { addAll(visibleIds) }
            state.copy(
                manualDeleteRawIds = updated,
                manualSavedRawId = null,
                statusBannerMessage = "Selected all ${visibleIds.size} contacts in current view for deletion.",
                statusBannerIsError = false
            )
        }
    }

    fun deselectVisibleFromDelete(visibleList: List<RawContactRecord>) {
        if (visibleList.isEmpty()) return
        val visibleIds = visibleList.map { it.rawContactId }.toSet()
        _uiState.update { state ->
            val updated = state.manualDeleteRawIds - visibleIds
            val nextSaved = if (state.manualSavedRawId in visibleIds) null else state.manualSavedRawId
            state.copy(
                manualDeleteRawIds = updated,
                manualSavedRawId = nextSaved
            )
        }
    }

    fun deleteManuallyMarkedContacts() {
        val toDelete = _uiState.value.manualDeleteRawIds.toList()
        if (toDelete.isEmpty() || _uiState.value.isScanning) return

        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, scanProgress = 0.05f, cleaningProgress = null) }
            runCatching {
                val outcome = try {
                    cleanerEngine.deleteMarkedContacts(toDelete) { progress ->
                        _uiState.update {
                            it.copy(
                                scanProgress = progress.fraction * 0.85f,
                                cleaningProgress = progress
                            )
                        }
                        if (_uiState.value.settings.notificationsEnabled) {
                            notifier.updateLiveCleaningProgress(progress)
                        }
                    }
                } finally {
                    notifier.cancelLiveProgressNotification()
                }
                if ((outcome.cleanedCount > 0 || outcome.lockedCount > 0) &&
                    _uiState.value.settings.notificationsEnabled
                ) {
                    notifier.notifyDuplicatesCleaned(
                        removedCount = outcome.cleanedCount,
                        targetCount = outcome.targetCount,
                        totalContactsBefore = outcome.totalContactsBefore,
                        lockedCount = outcome.lockedCount
                    )
                }
                val refreshed = cleanerEngine.scanOnly { p ->
                    _uiState.update {
                        it.copy(scanProgress = 0.85f + p.fraction * 0.15f)
                    }
                }
                outcome to refreshed
            }.onSuccess { (outcome, refreshed) ->
                val lockedSuffix = if (outcome.lockedCount > 0) {
                    " • ${outcome.lockedCount} blocked by OS (${outcome.failureReason ?: "account read-only"})"
                } else {
                    ""
                }
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanProgress = 1f,
                        cleaningProgress = null,
                        lastCleanOutcome = outcome,
                        duplicateGroups = refreshed.duplicateGroups,
                        storageBreakdown = refreshed.storageBreakdown,
                        allRawContacts = refreshed.allRawContacts,
                        manualDeleteRawIds = emptySet(),
                        manualSavedRawId = null,
                        statusBannerMessage = "Deleted ${outcome.cleanedCount} out of ${outcome.targetCount} marked contacts (from ${outcome.totalContactsBefore} contacts • ${outcome.remainingContacts} remaining)$lockedSuffix.",
                        statusBannerIsError = outcome.cleanedCount == 0 && outcome.lockedCount > 0
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        cleaningProgress = null,
                        statusBannerMessage = "Delete failed: ${err.localizedMessage ?: "Unknown error"}",
                        statusBannerIsError = true
                    )
                }
            }
        }
    }

    fun saveEditedContact(draft: ContactEditDraft) {
        if (!hasContactsPermission() || _uiState.value.isScanning) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, scanProgress = 0.25f) }
            val result = cleanerEngine.updateContact(draft)
            result.onSuccess {
                runCatching { cleanerEngine.scanOnly() }
                    .onSuccess { refreshed ->
                        _uiState.update { state ->
                            state.copy(
                                isScanning = false,
                                scanProgress = 1f,
                                cleaningProgress = null,
                                duplicateGroups = refreshed.duplicateGroups,
                                storageBreakdown = refreshed.storageBreakdown,
                                allRawContacts = refreshed.allRawContacts,
                                statusBannerMessage = "Saved changes for \"${draft.displayName.ifBlank { "Contact" }}\" to your phone contacts.",
                                statusBannerIsError = false
                            )
                        }
                    }
                    .onFailure {
                        _uiState.update {
                            it.copy(
                                isScanning = false,
                                scanProgress = 1f,
                                cleaningProgress = null,
                                statusBannerMessage = "Contact changes saved to phone.",
                                statusBannerIsError = false
                            )
                        }
                    }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanProgress = 0f,
                        cleaningProgress = null,
                        statusBannerMessage = "Could not save edits (entry may be OS read-only): ${err.localizedMessage ?: "Permission denied"}",
                        statusBannerIsError = true
                    )
                }
            }
        }
    }

    fun setAutoCleanEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoCleanEnabled(enabled) }
    }

    fun setBackgroundMonitoringEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setBackgroundMonitoringEnabled(enabled)
            val updated = prefsRepo.getCurrentSettings()
            app.syncPermanentMonitorNotification(updated)
            monitorManager.syncSchedule(updated, resetTimer = true)
        }
    }

    fun setAutoScanOnChangeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAutoScanOnChangeEnabled(enabled)
            val updated = prefsRepo.getCurrentSettings()
            monitorManager.syncSchedule(updated, resetTimer = false)
        }
    }

    fun setScanIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            prefsRepo.setScanIntervalMinutes(minutes)
            val updated = prefsRepo.getCurrentSettings()
            app.syncPermanentMonitorNotification(updated)
            monitorManager.syncSchedule(updated, resetTimer = true)
        }
    }

    fun setPreferredKeepRule(rule: PreferredKeepRule) {
        applyKeepRuleToAllGroups(rule)
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setNotificationsEnabled(enabled)
            val updated = prefsRepo.getCurrentSettings()
            app.syncPermanentMonitorNotification(updated)
        }
    }

    fun addExcludedContactByUri(uri: Uri) {
        if (!hasContactsPermission()) return
        viewModelScope.launch(Dispatchers.IO) {
            val contactId = contactsRepo.resolveContactIdFromLookupUri(uri)
            if (contactId != null) {
                prefsRepo.addExcludedContactId(contactId)
                refreshExcludedContacts(prefsRepo.getCurrentSettings().excludedContactIds)
                _uiState.update {
                    it.copy(
                        statusBannerMessage = "Contact excluded from automatic scanning.",
                        statusBannerIsError = false
                    )
                }
            }
        }
    }

    fun removeExcludedContactId(contactId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.removeExcludedContactId(contactId)
            refreshExcludedContacts(prefsRepo.getCurrentSettings().excludedContactIds)
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    private fun refreshExcludedContacts(excludedIds: Set<Long>) {
        viewModelScope.launch {
            val displays = withContext(Dispatchers.IO) {
                runCatching { contactsRepo.resolveExcludedContactDisplays(excludedIds) }
                    .getOrDefault(emptyList())
            }
            _uiState.update { it.copy(excludedContacts = displays) }
        }
    }

    private fun hasContactsPermission(): Boolean {
        val read = ContextCompat.checkSelfPermission(app, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        val write = ContextCompat.checkSelfPermission(app, Manifest.permission.WRITE_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        return read && write
    }
}
