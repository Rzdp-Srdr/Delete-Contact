package com.example.engine

import com.example.data.CleanOutcomeSummary
import com.example.data.CleanerPreferencesRepository
import com.example.data.CleaningProgress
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
        onProgress: ((CleaningProgress) -> Unit)? = null
    ): ScanResult = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            onProgress?.invoke(CleaningProgress("Reading Contacts Provider…", 0, 0, 0, 0.15f))
            val settings = prefsRepo.getCurrentSettings()
            val rawContacts = contactsRepo.readAllRawContacts()
            val totalDistinctContacts = rawContacts.map { it.contactId }.distinct().size
            onProgress?.invoke(
                CleaningProgress("Detecting duplicates…", 0, 0, totalDistinctContacts, 0.55f)
            )

            val groups = DuplicateDetector.detectDuplicates(
                rawContacts = rawContacts,
                excludedContactIds = settings.excludedContactIds,
                preferredKeepRule = settings.preferredKeepRule
            )
            onProgress?.invoke(
                CleaningProgress("Summarizing storage sources…", 0, 0, totalDistinctContacts, 0.85f)
            )

            val storageBreakdown = DuplicateDetector.summarizeStorageLocations(rawContacts)
            val detectedDuplicateEntries = groups.sumOf { it.deleteRawIds.size }
            val now = System.currentTimeMillis()

            prefsRepo.recordScanOutcome(
                totalContacts = totalDistinctContacts,
                duplicatesDetected = detectedDuplicateEntries,
                removedInThisRun = 0,
                scanTimestampMs = now
            )
            onProgress?.invoke(
                CleaningProgress("Scan complete", 0, detectedDuplicateEntries, totalDistinctContacts, 1f)
            )

            ScanResult(
                totalContacts = totalDistinctContacts,
                totalContactsBefore = totalDistinctContacts,
                totalRawContacts = rawContacts.size,
                duplicateGroups = groups,
                storageBreakdown = storageBreakdown,
                allRawContacts = rawContacts,
                duplicatesDetectedCount = detectedDuplicateEntries,
                detectedBeforeCleanCount = detectedDuplicateEntries,
                duplicatesRemovedCount = 0,
                scanTimestampMs = now
            )
        }
    }

    /**
     * Scans contacts and, when [cleanDuplicates] is true, merges unique fields into the
     * primary contact and deletes all extra duplicate entries while emitting live X-out-of-Y progress.
     */
    suspend fun scanAndClean(
        cleanDuplicates: Boolean,
        onProgress: ((CleaningProgress) -> Unit)? = null
    ): ScanResult = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            onProgress?.invoke(CleaningProgress("Reading Contacts Provider…", 0, 0, 0, 0.1f))
            val settings = prefsRepo.getCurrentSettings()
            val rawContacts = contactsRepo.readAllRawContacts()
            val totalDistinctBefore = rawContacts.map { it.contactId }.distinct().size
            onProgress?.invoke(
                CleaningProgress("Checking phone numbers…", 0, 0, totalDistinctBefore, 0.35f)
            )

            val groups = DuplicateDetector.detectDuplicates(
                rawContacts = rawContacts,
                excludedContactIds = settings.excludedContactIds,
                preferredKeepRule = settings.preferredKeepRule
            )
            val targetDuplicateCount = groups.sumOf { it.deleteRawIds.size }
            onProgress?.invoke(
                CleaningProgress(
                    phaseLabel = if (cleanDuplicates && targetDuplicateCount > 0) {
                        "Cleaning 0 / $targetDuplicateCount duplicates…"
                    } else {
                        "Finalizing scan…"
                    },
                    cleanedCount = 0,
                    targetCount = targetDuplicateCount,
                    totalContacts = totalDistinctBefore,
                    fraction = 0.5f
                )
            )

            var removedCount = 0
            if (cleanDuplicates && groups.isNotEmpty()) {
                lastSelfWriteTimestampMs = System.currentTimeMillis()
                val safeTarget = targetDuplicateCount.coerceAtLeast(1)
                groups.forEach { group ->
                    val keep = group.keepEntry
                    val deletes = group.deleteEntries
                    if (keep != null && deletes.isNotEmpty()) {
                        contactsRepo.mergeUniqueFieldsIntoKeep(keep, deletes)
                        removedCount += contactsRepo.deleteRawContacts(group.deleteRawIds)
                    }
                    onProgress?.invoke(
                        CleaningProgress(
                            phaseLabel = "Cleaning $removedCount / $targetDuplicateCount duplicates…",
                            cleanedCount = removedCount,
                            targetCount = targetDuplicateCount,
                            totalContacts = totalDistinctBefore,
                            fraction = 0.5f + (0.4f * removedCount.coerceAtMost(safeTarget) / safeTarget)
                        )
                    )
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
            val totalDistinctAfter = updatedRawContacts.map { it.contactId }.distinct().size
            val detectedRemaining = remainingGroups.sumOf { it.deleteRawIds.size }
            val now = System.currentTimeMillis()

            prefsRepo.recordScanOutcome(
                totalContacts = totalDistinctAfter,
                duplicatesDetected = detectedRemaining,
                removedInThisRun = removedCount,
                targetToCleanInThisRun = targetDuplicateCount,
                totalContactsBeforeClean = totalDistinctBefore,
                scanTimestampMs = now
            )
            onProgress?.invoke(
                CleaningProgress(
                    phaseLabel = "Completed",
                    cleanedCount = removedCount,
                    targetCount = targetDuplicateCount,
                    totalContacts = totalDistinctBefore,
                    fraction = 1f
                )
            )

            ScanResult(
                totalContacts = totalDistinctAfter,
                totalContactsBefore = totalDistinctBefore,
                totalRawContacts = updatedRawContacts.size,
                duplicateGroups = remainingGroups,
                storageBreakdown = storageBreakdown,
                allRawContacts = updatedRawContacts,
                duplicatesDetectedCount = detectedRemaining,
                detectedBeforeCleanCount = targetDuplicateCount,
                duplicatesRemovedCount = removedCount,
                scanTimestampMs = now
            )
        }
    }

    /**
     * Applies user's explicit "Select All Except One to Save" choices across duplicate groups,
     * emitting live progress and returning a full out-of-what / how-much summary.
     */
    suspend fun cleanSelectedGroups(
        groups: List<DuplicateGroup>,
        onProgress: ((CleaningProgress) -> Unit)? = null
    ): CleanOutcomeSummary = withContext(Dispatchers.IO) {
        if (groups.isEmpty()) {
            return@withContext CleanOutcomeSummary(0, 0, 0, 0, "Duplicates")
        }
        scanMutex.withLock {
            val beforeRaw = contactsRepo.readAllRawContacts()
            val totalContactsBefore = beforeRaw.map { it.contactId }.distinct().size
            val targetCount = groups.sumOf { it.deleteRawIds.size }
            val safeTarget = targetCount.coerceAtLeast(1)

            onProgress?.invoke(
                CleaningProgress(
                    phaseLabel = "Cleaning 0 / $targetCount duplicates…",
                    cleanedCount = 0,
                    targetCount = targetCount,
                    totalContacts = totalContactsBefore,
                    fraction = 0.1f
                )
            )

            var removedCount = 0
            lastSelfWriteTimestampMs = System.currentTimeMillis()
            for (group in groups) {
                val keep = group.keepEntry ?: continue
                val deletes = group.deleteEntries
                if (deletes.isEmpty()) continue
                contactsRepo.mergeUniqueFieldsIntoKeep(keep, deletes)
                removedCount += contactsRepo.deleteRawContacts(group.deleteRawIds)
                onProgress?.invoke(
                    CleaningProgress(
                        phaseLabel = "Cleaning $removedCount / $targetCount duplicates…",
                        cleanedCount = removedCount,
                        targetCount = targetCount,
                        totalContacts = totalContactsBefore,
                        fraction = 0.1f + (0.8f * removedCount.coerceAtMost(safeTarget) / safeTarget)
                    )
                )
            }
            lastSelfWriteTimestampMs = System.currentTimeMillis()

            val settings = prefsRepo.getCurrentSettings()
            val refreshed = contactsRepo.readAllRawContacts()
            val remainingContacts = refreshed.map { it.contactId }.distinct().size
            val remainingGroups = DuplicateDetector.detectDuplicates(
                rawContacts = refreshed,
                excludedContactIds = settings.excludedContactIds,
                preferredKeepRule = settings.preferredKeepRule
            )
            prefsRepo.recordScanOutcome(
                totalContacts = remainingContacts,
                duplicatesDetected = remainingGroups.sumOf { it.deleteRawIds.size },
                removedInThisRun = removedCount,
                targetToCleanInThisRun = targetCount,
                totalContactsBeforeClean = totalContactsBefore,
                scanTimestampMs = System.currentTimeMillis()
            )
            onProgress?.invoke(
                CleaningProgress(
                    phaseLabel = "Cleaned $removedCount / $targetCount duplicates",
                    cleanedCount = removedCount,
                    targetCount = targetCount,
                    totalContacts = totalContactsBefore,
                    fraction = 1f
                )
            )

            CleanOutcomeSummary(
                cleanedCount = removedCount,
                targetCount = targetCount,
                totalContactsBefore = totalContactsBefore,
                remainingContacts = remainingContacts,
                actionLabel = "duplicate entries"
            )
        }
    }

    /**
     * Deletes specific raw contacts explicitly marked as "Delete" by the user in chunks,
     * emitting live progress and returning a full out-of-what / how-much summary.
     */
    suspend fun deleteMarkedContacts(
        rawContactIds: List<Long>,
        onProgress: ((CleaningProgress) -> Unit)? = null
    ): CleanOutcomeSummary = withContext(Dispatchers.IO) {
        if (rawContactIds.isEmpty()) {
            return@withContext CleanOutcomeSummary(0, 0, 0, 0, "marked contacts")
        }
        scanMutex.withLock {
            val beforeRaw = contactsRepo.readAllRawContacts()
            val totalContactsBefore = beforeRaw.map { it.contactId }.distinct().size
            val distinctIds = rawContactIds.distinct()
            val targetCount = distinctIds.size
            val safeTarget = targetCount.coerceAtLeast(1)

            onProgress?.invoke(
                CleaningProgress(
                    phaseLabel = "Deleting 0 / $targetCount marked contacts…",
                    cleanedCount = 0,
                    targetCount = targetCount,
                    totalContacts = totalContactsBefore,
                    fraction = 0.1f
                )
            )

            var removedTotal = 0
            lastSelfWriteTimestampMs = System.currentTimeMillis()
            distinctIds.chunked(10).forEach { chunk ->
                removedTotal += contactsRepo.deleteRawContacts(chunk)
                onProgress?.invoke(
                    CleaningProgress(
                        phaseLabel = "Deleting $removedTotal / $targetCount marked contacts…",
                        cleanedCount = removedTotal,
                        targetCount = targetCount,
                        totalContacts = totalContactsBefore,
                        fraction = 0.1f + (0.8f * removedTotal.coerceAtMost(safeTarget) / safeTarget)
                    )
                )
            }
            lastSelfWriteTimestampMs = System.currentTimeMillis()

            val settings = prefsRepo.getCurrentSettings()
            val refreshed = contactsRepo.readAllRawContacts()
            val remainingContacts = refreshed.map { it.contactId }.distinct().size
            val remainingGroups = DuplicateDetector.detectDuplicates(
                rawContacts = refreshed,
                excludedContactIds = settings.excludedContactIds,
                preferredKeepRule = settings.preferredKeepRule
            )
            prefsRepo.recordScanOutcome(
                totalContacts = remainingContacts,
                duplicatesDetected = remainingGroups.sumOf { it.deleteRawIds.size },
                removedInThisRun = removedTotal,
                targetToCleanInThisRun = targetCount,
                totalContactsBeforeClean = totalContactsBefore,
                scanTimestampMs = System.currentTimeMillis()
            )
            onProgress?.invoke(
                CleaningProgress(
                    phaseLabel = "Deleted $removedTotal / $targetCount marked contacts",
                    cleanedCount = removedTotal,
                    targetCount = targetCount,
                    totalContacts = totalContactsBefore,
                    fraction = 1f
                )
            )

            CleanOutcomeSummary(
                cleanedCount = removedTotal,
                targetCount = targetCount,
                totalContactsBefore = totalContactsBefore,
                remainingContacts = remainingContacts,
                actionLabel = "marked contacts"
            )
        }
    }

    companion object {
        private const val SELF_WRITE_COOLDOWN_MS = 15_000L
    }
}
