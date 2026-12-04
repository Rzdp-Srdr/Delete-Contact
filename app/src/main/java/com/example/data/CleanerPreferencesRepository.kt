package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.cleanerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "auto_contact_cleaner_prefs"
)

data class CleanerSettingsState(
    val autoCleanEnabled: Boolean = true,
    val backgroundMonitoringEnabled: Boolean = true,
    val autoScanOnChangeEnabled: Boolean = true,
    val scanIntervalMinutes: Int = 10,
    val preferredKeepRule: PreferredKeepRule = PreferredKeepRule.GOOGLE_FIRST,
    val notificationsEnabled: Boolean = true,
    val lastScanTimestampMs: Long = 0L,
    val lastTotalContacts: Int = 0,
    val lastDuplicatesDetected: Int = 0,
    val totalDuplicatesRemoved: Int = 0,
    val lastRunRemovedCount: Int = 0,
    val lastRunTargetCount: Int = 0,
    val lastRunTotalBefore: Int = 0,
    val lastRunRemainingAfter: Int = 0,
    val nextScheduledRunMs: Long = 0L,
    val excludedContactIds: Set<Long> = emptySet()
)

/**
 * Stores ONLY configuration toggles, aggregate counters, and opaque numeric contact IDs.
 * Never persists any personal contact names, phone numbers, emails, or backups inside the app.
 */
class CleanerPreferencesRepository(private val context: Context) {

    private object Keys {
        val AUTO_CLEAN_ENABLED = booleanPreferencesKey("auto_clean_enabled")
        val BACKGROUND_MONITORING_ENABLED = booleanPreferencesKey("background_monitoring_enabled")
        val AUTO_SCAN_ON_CHANGE = booleanPreferencesKey("auto_scan_on_change")
        val SCAN_INTERVAL_MINUTES = intPreferencesKey("scan_interval_minutes")
        val PREFERRED_KEEP_RULE = stringPreferencesKey("preferred_keep_rule")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val LAST_SCAN_TIMESTAMP_MS = longPreferencesKey("last_scan_timestamp_ms")
        val LAST_TOTAL_CONTACTS = intPreferencesKey("last_total_contacts")
        val LAST_DUPLICATES_DETECTED = intPreferencesKey("last_duplicates_detected")
        val TOTAL_DUPLICATES_REMOVED = intPreferencesKey("total_duplicates_removed")
        val LAST_RUN_REMOVED_COUNT = intPreferencesKey("last_run_removed_count")
        val LAST_RUN_TARGET_COUNT = intPreferencesKey("last_run_target_count")
        val LAST_RUN_TOTAL_BEFORE = intPreferencesKey("last_run_total_before")
        val LAST_RUN_REMAINING_AFTER = intPreferencesKey("last_run_remaining_after")
        val NEXT_SCHEDULED_RUN_MS = longPreferencesKey("next_scheduled_run_ms")
        val EXCLUDED_CONTACT_IDS = stringSetPreferencesKey("excluded_contact_ids")
    }

    val settingsFlow: Flow<CleanerSettingsState> = context.cleanerDataStore.data.map { prefs ->
        val ruleName = prefs[Keys.PREFERRED_KEEP_RULE] ?: PreferredKeepRule.GOOGLE_FIRST.name
        val rule = runCatching { PreferredKeepRule.valueOf(ruleName) }
            .getOrDefault(PreferredKeepRule.GOOGLE_FIRST)
        val excluded = prefs[Keys.EXCLUDED_CONTACT_IDS]
            ?.mapNotNull { it.toLongOrNull() }
            ?.toSet()
            ?: emptySet()

        CleanerSettingsState(
            autoCleanEnabled = prefs[Keys.AUTO_CLEAN_ENABLED] ?: true,
            backgroundMonitoringEnabled = prefs[Keys.BACKGROUND_MONITORING_ENABLED] ?: true,
            autoScanOnChangeEnabled = prefs[Keys.AUTO_SCAN_ON_CHANGE] ?: true,
            scanIntervalMinutes = prefs[Keys.SCAN_INTERVAL_MINUTES] ?: 10,
            preferredKeepRule = rule,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            lastScanTimestampMs = prefs[Keys.LAST_SCAN_TIMESTAMP_MS] ?: 0L,
            lastTotalContacts = prefs[Keys.LAST_TOTAL_CONTACTS] ?: 0,
            lastDuplicatesDetected = prefs[Keys.LAST_DUPLICATES_DETECTED] ?: 0,
            totalDuplicatesRemoved = prefs[Keys.TOTAL_DUPLICATES_REMOVED] ?: 0,
            lastRunRemovedCount = prefs[Keys.LAST_RUN_REMOVED_COUNT] ?: 0,
            lastRunTargetCount = prefs[Keys.LAST_RUN_TARGET_COUNT] ?: 0,
            lastRunTotalBefore = prefs[Keys.LAST_RUN_TOTAL_BEFORE] ?: 0,
            lastRunRemainingAfter = prefs[Keys.LAST_RUN_REMAINING_AFTER] ?: 0,
            nextScheduledRunMs = prefs[Keys.NEXT_SCHEDULED_RUN_MS] ?: 0L,
            excludedContactIds = excluded
        )
    }

    suspend fun getCurrentSettings(): CleanerSettingsState = settingsFlow.first()

    suspend fun setAutoCleanEnabled(enabled: Boolean) {
        context.cleanerDataStore.edit { it[Keys.AUTO_CLEAN_ENABLED] = enabled }
    }

    suspend fun setBackgroundMonitoringEnabled(enabled: Boolean) {
        context.cleanerDataStore.edit { it[Keys.BACKGROUND_MONITORING_ENABLED] = enabled }
    }

    suspend fun setAutoScanOnChangeEnabled(enabled: Boolean) {
        context.cleanerDataStore.edit { it[Keys.AUTO_SCAN_ON_CHANGE] = enabled }
    }

    suspend fun setScanIntervalMinutes(minutes: Int) {
        context.cleanerDataStore.edit { it[Keys.SCAN_INTERVAL_MINUTES] = minutes }
    }

    suspend fun setPreferredKeepRule(rule: PreferredKeepRule) {
        context.cleanerDataStore.edit { it[Keys.PREFERRED_KEEP_RULE] = rule.name }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.cleanerDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setNextScheduledRunMs(timestampMs: Long) {
        context.cleanerDataStore.edit { it[Keys.NEXT_SCHEDULED_RUN_MS] = timestampMs }
    }

    suspend fun recordScanOutcome(
        totalContacts: Int,
        duplicatesDetected: Int,
        removedInThisRun: Int,
        targetToCleanInThisRun: Int = 0,
        totalContactsBeforeClean: Int = totalContacts,
        scanTimestampMs: Long
    ) {
        context.cleanerDataStore.edit { prefs ->
            prefs[Keys.LAST_TOTAL_CONTACTS] = totalContacts
            prefs[Keys.LAST_DUPLICATES_DETECTED] = duplicatesDetected
            prefs[Keys.LAST_SCAN_TIMESTAMP_MS] = scanTimestampMs
            if (removedInThisRun > 0) {
                val prevTotal = prefs[Keys.TOTAL_DUPLICATES_REMOVED] ?: 0
                prefs[Keys.TOTAL_DUPLICATES_REMOVED] = prevTotal + removedInThisRun
                prefs[Keys.LAST_RUN_REMOVED_COUNT] = removedInThisRun
                prefs[Keys.LAST_RUN_TARGET_COUNT] = targetToCleanInThisRun.coerceAtLeast(removedInThisRun)
                prefs[Keys.LAST_RUN_TOTAL_BEFORE] = totalContactsBeforeClean.coerceAtLeast(totalContacts)
                prefs[Keys.LAST_RUN_REMAINING_AFTER] = totalContacts
            }
        }
    }

    suspend fun addExcludedContactId(contactId: Long) {
        context.cleanerDataStore.edit { prefs ->
            val current = prefs[Keys.EXCLUDED_CONTACT_IDS]?.toMutableSet() ?: mutableSetOf()
            current.add(contactId.toString())
            prefs[Keys.EXCLUDED_CONTACT_IDS] = current
        }
    }

    suspend fun removeExcludedContactId(contactId: Long) {
        context.cleanerDataStore.edit { prefs ->
            val current = prefs[Keys.EXCLUDED_CONTACT_IDS]?.toMutableSet() ?: mutableSetOf()
            current.remove(contactId.toString())
            prefs[Keys.EXCLUDED_CONTACT_IDS] = current
        }
    }
}
