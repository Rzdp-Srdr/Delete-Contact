package com.example.engine

import com.example.data.CleanerPreferencesRepository
import com.example.data.DuplicateGroup
import com.example.data.ScanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class DuplicateCleanerEngine(
    private val contactsRepo: ContactsProviderRepository,
    private val prefsRepo: CleanerPreferencesRepository
) {
    private val scanMutex = Mutex()

    @Volatile
    var lastSelfWriteTimestampMs: Long = 0L
        private set

    fun isWithinSelfWriteCooldown(nowMs: Long = System.currentTimeMillis()): Boolean {
        return (nowMs - lastSelfWriteTimestampMs) in 0L until SELF_WRITE_COOLDOWN_MS
    }

    /**
     * Scans device contacts in memory without modifying or deleting anything.
     * No contact details are ever stored inside the app.
     */
    suspend fun scanOnly(
        onProgress: ((Float) -> Unit)? = null
    ): ScanResult = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            onProgress?.invoke(0.15f)
            val settings = prefsRepo.getCurrentSettings()
            val rawContacts = contactsRepo.readAllRawContacts()
            onProgress?.invoke(0.55f)

            val groups = DuplicateDetector.detectDuplicates(
                rawContacts = rawContacts,
                excludedContactIds = settings.excludedContactIds,
                preferredKeepRule = settings.preferredKeepRule
            )
            onProgress?.invoke(0.85f)

            val storageBreakdown = DuplicateDetector.summarizeStorageLocations(rawContacts)
            val totalDistinctContacts = rawContacts.map { it.contactId }.distinct().size
            val detectedDuplicateEntries = groups.sumOf { it.deleteRawIds.size }
            val now = System.currentTimeMillis()

            prefsRepo.recordScanOutcome(
                totalContacts = totalDistinctContacts,
                duplicatesDetected = detectedDuplicateEntries,
                removedInThisRun = 0,
                scanTimestampMs = now
            )
            onProgress?.invoke(1f)

            ScanResult(
                totalContacts = totalDistinctContacts,
                totalRawContacts = rawContacts.size,
                duplicateGroups = groups,
                storageBreakdown = storageBreakdown,
                allRawContacts = rawContacts,
                duplicatesDetectedCount = detectedDuplicateEntries,
                duplicatesRemovedCount = 0,
                scanTimestampMs = now
            )
        }
    }

    /**
     * Scans contacts and, when [cleanDuplicates] is true, merges unique fields into the
     * primary contact and deletes all extra duplicate entries.
     */
    suspend fun scanAndClean(
        cleanDuplicates: Boolean,
        onProgress: ((Float) -> Unit)? = null
    ): ScanResult = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            onProgress?.invoke(0.1f)
            val settings = prefsRepo.getCurrentSettings()
            val rawContacts = contactsRepo.readAllRawContacts()
            onProgress?.invoke(0.4f)

            val groups = DuplicateDetector.detectDuplicates(
                rawContacts = rawContacts,
                excludedContactIds = settings.excludedContactIds,
                preferredKeepRule = settings.preferredKeepRule
            )
            onProgress?.invoke(0.6f)

            var removedCount = 0
            if (cleanDuplicates && groups.isNotEmpty()) {
                lastSelfWriteTimestampMs = System.currentTimeMillis()
                val totalGroups = groups.size.coerceAtLeast(1)
                groups.forEachIndexed { index, group ->
                    val keep = group.keepEntry
                    val deletes = group.deleteEntries
                    if (keep != null && deletes.isNotEmpty()) {
                        contactsRepo.mergeUniqueFieldsIntoKeep(keep, deletes)
                        removedCount += contactsRepo.deleteRawContacts(group.deleteRawIds)
                    }
                    onProgress?.invoke(0.6f + (0.3f * (index + 1) / totalGroups))
                }
                lastSelfWriteTimestampMs = System.currentTimeMillis()
            }

            val updatedRawContacts = if (removedCount > 0) {
                contactsRepo.readAllRawContacts()
            } else {
                rawContacts
            }
            val remainingGroups = if (removedCount > 0) {
                DuplicateDetector.detectDuplicates(
                    rawContacts = updatedRawContacts,
                    excludedContactIds = settings.excludedContactIds,
                    preferredKeepRule = settings.preferredKeepRule
                )
            } else {
                groups
            }

            val storageBreakdown = DuplicateDetector.summarizeStorageLocations(updatedRawContacts)
            val totalDistinctContacts = updatedRawContacts.map { it.contactId }.distinct().size
            val detectedRemaining = remainingGroups.sumOf { it.deleteRawIds.size }
            val now = System.currentTimeMillis()

            prefsRepo.recordScanOutcome(
                totalContacts = totalDistinctContacts,
                duplicatesDetected = detectedRemaining,
                removedInThisRun = removedCount,
                scanTimestampMs = now
            )
            onProgress?.invoke(1f)

            ScanResult(
                totalContacts = totalDistinctContacts,
                totalRawContacts = updatedRawContacts.size,
                duplicateGroups = remainingGroups,
                storageBreakdown = storageBreakdown,
                allRawContacts = updatedRawContacts,
                duplicatesDetectedCount = detectedRemaining,
                duplicatesRemovedCount = removedCount,
                scanTimestampMs = now
            )
        }
    }

    /**
     * Applies user's explicit "Select All Except One to Save" choices across duplicate groups.
     */
    suspend fun cleanSelectedGroups(groups: List<DuplicateGroup>): Int = withContext(Dispatchers.IO) {
        if (groups.isEmpty()) return@withContext 0
        scanMutex.withLock {
            var removedCount = 0
            lastSelfWriteTimestampMs = System.currentTimeMillis()
            for (group in groups) {
                val keep = group.keepEntry ?: continue
                val deletes = group.deleteEntries
                if (deletes.isEmpty()) continue
                contactsRepo.mergeUniqueFieldsIntoKeep(keep, deletes)
                removedCount += contactsRepo.deleteRawContacts(group.deleteRawIds)
            }
            lastSelfWriteTimestampMs = System.currentTimeMillis()

            val settings = prefsRepo.getCurrentSettings()
            val refreshed = contactsRepo.readAllRawContacts()
            val remainingGroups = DuplicateDetector.detectDuplicates(
                rawContacts = refreshed,
                excludedContactIds = settings.excludedContactIds,
                preferredKeepRule = settings.preferredKeepRule
            )
            prefsRepo.recordScanOutcome(
                totalContacts = refreshed.map { it.contactId }.distinct().size,
                duplicatesDetected = remainingGroups.sumOf { it.deleteRawIds.size },
                removedInThisRun = removedCount,
                scanTimestampMs = System.currentTimeMillis()
            )
            removedCount
        }
    }

    /**
     * Deletes specific raw contacts explicitly marked as "Delete" by the user.
     */
    suspend fun deleteMarkedContacts(rawContactIds: List<Long>): Int = withContext(Dispatchers.IO) {
        if (rawContactIds.isEmpty()) return@withContext 0
        scanMutex.withLock {
            lastSelfWriteTimestampMs = System.currentTimeMillis()
            val removed = contactsRepo.deleteRawContacts(rawContactIds)
            lastSelfWriteTimestampMs = System.currentTimeMillis()

            val settings = prefsRepo.getCurrentSettings()
            val refreshed = contactsRepo.readAllRawContacts()
            val remainingGroups = DuplicateDetector.detectDuplicates(
                rawContacts = refreshed,
                excludedContactIds = settings.excludedContactIds,
                preferredKeepRule = settings.preferredKeepRule
            )
            prefsRepo.recordScanOutcome(
                totalContacts = refreshed.map { it.contactId }.distinct().size,
                duplicatesDetected = remainingGroups.sumOf { it.deleteRawIds.size },
                removedInThisRun = removed,
                scanTimestampMs = System.currentTimeMillis()
            )
            removed
        }
    }

    companion object {
        private const val SELF_WRITE_COOLDOWN_MS = 15_000L
    }
}
