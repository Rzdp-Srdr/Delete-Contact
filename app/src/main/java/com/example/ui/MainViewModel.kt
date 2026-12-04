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
import com.example.data.CleanerSettingsState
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
            _uiState.update { it.copy(isScanning = true, scanProgress = 0.1f) }
            runCatching {
                cleanerEngine.scanOnly { progress ->
                    _uiState.update { it.copy(scanProgress = progress) }
                }
            }.onSuccess { result ->
                _uiState.update { state ->
                    state.copy(
                        isScanning = false,
                        scanProgress = 1f,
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
                    statusBannerMessage = null,
                    statusBannerIsError = false
                )
            }

            runCatching {
                cleanerEngine.scanAndClean(cleanDuplicates = autoClean) { progress ->
                    _uiState.update { it.copy(scanProgress = progress) }
                }
            }.onSuccess { result ->
                if (result.duplicatesRemovedCount > 0 && _uiState.value.settings.notificationsEnabled) {
                    notifier.notifyDuplicatesCleaned(result.duplicatesRemovedCount)
                }
                val message = when {
                    result.duplicatesRemovedCount > 0 ->
                        "Duplicate contacts detected and cleaned successfully. ${result.duplicatesRemovedCount} removed."
                    result.duplicatesDetectedCount > 0 && !autoClean ->
                        "Found ${result.duplicatesDetectedCount} duplicate entries ready for your review."
                    else ->
                        "Scan complete. No duplicate contacts found across ${result.totalContacts} contacts."
                }
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanProgress = 1f,
                        duplicateGroups = result.duplicateGroups,
                        storageBreakdown = result.storageBreakdown,
                        allRawContacts = result.allRawContacts,
                        manualDeleteRawIds = emptySet(),
                        manualSavedRawId = null,
                        statusBannerMessage = message,
                        statusBannerIsError = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanProgress = 0f,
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
            _uiState.update { it.copy(isScanning = true, scanProgress = 0.3f) }
            runCatching {
                val removed = cleanerEngine.cleanSelectedGroups(groups)
                if (removed > 0 && _uiState.value.settings.notificationsEnabled) {
                    notifier.notifyDuplicatesCleaned(removed)
                }
                val refreshed = cleanerEngine.scanOnly { p ->
                    _uiState.update { it.copy(scanProgress = 0.5f + p * 0.5f) }
                }
                removed to refreshed
            }.onSuccess { (removed, refreshed) ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanProgress = 1f,
                        duplicateGroups = refreshed.duplicateGroups,
                        storageBreakdown = refreshed.storageBreakdown,
                        allRawContacts = refreshed.allRawContacts,
                        statusBannerMessage = "Merged details and removed $removed duplicate contact entries.",
                        statusBannerIsError = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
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

    fun deleteManuallyMarkedContacts() {
        val toDelete = _uiState.value.manualDeleteRawIds.toList()
        if (toDelete.isEmpty() || _uiState.value.isScanning) return

        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, scanProgress = 0.35f) }
            runCatching {
                val removed = cleanerEngine.deleteMarkedContacts(toDelete)
                if (removed > 0 && _uiState.value.settings.notificationsEnabled) {
                    notifier.notifyDuplicatesCleaned(removed)
                }
                val refreshed = cleanerEngine.scanOnly { p ->
                    _uiState.update { it.copy(scanProgress = 0.5f + p * 0.5f) }
                }
                removed to refreshed
            }.onSuccess { (removed, refreshed) ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanProgress = 1f,
                        duplicateGroups = refreshed.duplicateGroups,
                        storageBreakdown = refreshed.storageBreakdown,
                        allRawContacts = refreshed.allRawContacts,
                        manualDeleteRawIds = emptySet(),
                        manualSavedRawId = null,
                        statusBannerMessage = "Deleted $removed marked contact entries.",
                        statusBannerIsError = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        statusBannerMessage = "Delete failed: ${err.localizedMessage ?: "Unknown error"}",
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
            monitorManager.syncSchedule(updated, resetTimer = true)
        }
    }

    fun setPreferredKeepRule(rule: PreferredKeepRule) {
        applyKeepRuleToAllGroups(rule)
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setNotificationsEnabled(enabled) }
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
