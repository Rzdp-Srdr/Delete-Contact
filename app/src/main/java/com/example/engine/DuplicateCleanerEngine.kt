package com.example.engine

import com.example.data.CleanOutcomeSummary
import com.example.data.CleanerPreferencesRepository
import com.example.data.CleaningProgress
import com.example.data.ContactEditDraft
import com.example.data.DuplicateGroup
import com.example.data.ScanResult
import com.example.data.StorageSourceType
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

    suspend fun scanOnly(
        onProgress: ((CleaningProgress) -> Unit)? = null
    ): ScanResult = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            onProgress?.invoke(
                CleaningProgress("Reading Contacts Provider…", 0, 0, 0, 0, 0, 0.15f)
            )
            val settings = prefsRepo.getCurrentSettings()
            val rawContacts = contactsRepo.readAllRawContacts()
            val totalDistinctContacts = rawContacts.map { it.contactId }.distinct().size
            onProgress?.invoke(
                CleaningProgress("Detecting duplicates…", 0, 0, 0, 0, totalDistinctContacts, 0.55f)
            )

            val groups = DuplicateDetector.detectDuplicates(
                rawContacts = rawContacts,
                excludedContactIds = settings.excludedContactIds,
                preferredKeepRule = settings.preferredKeepRule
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
                CleaningProgress(
                    phaseLabel = "Scan complete",
                    processedCount = detectedDuplicateEntries,
                    cleanedCount = 0,
                    lockedCount = 0,
                    targetCount = detectedDuplicateEntries,
                    totalContacts = totalDistinctContacts,
                    fraction = 1f
                )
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
                lockedCount = 0,
                scanTimestampMs = now
            )
        }
    }

    suspend fun scanAndClean(
        cleanDuplicates: Boolean,
        onProgress: ((CleaningProgress) -> Unit)? = null
    ): ScanResult = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            onProgress?.invoke(
                CleaningProgress("Reading Contacts Provider…", 0, 0, 0, 0, 0, 0.08f)
            )
            val settings = prefsRepo.getCurrentSettings()
            val rawContacts = contactsRepo.readAllRawContacts()
            val totalDistinctBefore = rawContacts.map { it.contactId }.distinct().size
            val rawLookup = rawContacts.associateBy { it.rawContactId }
            val rawByContactId = rawContacts.groupBy { it.contactId }

            onProgress?.invoke(
                CleaningProgress("Checking phone numbers…", 0, 0, 0, 0, totalDistinctBefore, 0.2f)
            )

            val groups = DuplicateDetector.detectDuplicates(
                rawContacts = rawContacts,
                excludedContactIds = settings.excludedContactIds,
                preferredKeepRule = settings.preferredKeepRule
            )
            val targetDuplicateCount = groups.sumOf { it.deleteRawIds.size }
            val allTargetRawIds = groups.flatMap { it.deleteRawIds }.toSet()

            var processedCount = 0
            var removedCount = 0
            var lockedCount = 0
            var firstFailureReason: String? = null
            val lockedSources = LinkedHashSet<StorageSourceType>()

            if (cleanDuplicates && groups.isNotEmpty()) {
                val safeTarget = targetDuplicateCount.coerceAtLeast(1)
                onProgress?.invoke(
                    CleaningProgress(
                        phaseLabel = "Cleaning 0 / $targetDuplicateCount duplicates…",
                        processedCount = 0,
                        cleanedCount = 0,
                        lockedCount = 0,
                        targetCount = targetDuplicateCount,
                        totalContacts = totalDistinctBefore,
                        fraction = 0.25f
                    )
                )

                lastSelfWriteTimestampMs = System.currentTimeMillis()
                groups.forEach { group ->
                    val keep = group.keepEntry
                    val deletes = group.deleteEntries
                    if (keep != null && deletes.isNotEmpty()) {
                        contactsRepo.mergeUniqueFieldsIntoKeep(keep, deletes)
                        val batchOutcome = contactsRepo.deleteRawContactsWithFallback(
                            chunkIds = group.deleteRawIds,
                            allTargetRawIds = allTargetRawIds,
                            rawLookup = rawLookup,
                            rawByContactId = rawByContactId
                        )
                        processedCount += group.deleteRawIds.size
                        removedCount += batchOutcome.deletedCount
                        lockedCount += batchOutcome.lockedCount
                        if (firstFailureReason == null && batchOutcome.failureReason != null) {
                            firstFailureReason = batchOutcome.failureReason
                        }
                        batchOutcome.lockedRawIds.forEach { id ->
                            rawLookup[id]?.storageLocation?.type?.let { lockedSources.add(it) }
                        }
                    }
                    onProgress?.invoke(
                        CleaningProgress(
                            phaseLabel = "Cleaning $processedCount / $targetDuplicateCount ($removedCount deleted)…",
                            processedCount = processedCount,
                            cleanedCount = removedCount,
                            lockedCount = lockedCount,
                            targetCount = targetDuplicateCount,
                            totalContacts = totalDistinctBefore,
                            fraction = 0.25f + (0.7f * processedCount.coerceAtMost(safeTarget) / safeTarget)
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
                    processedCount = targetDuplicateCount,
                    cleanedCount = removedCount,
                    lockedCount = lockedCount,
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
                lockedCount = lockedCount,
                failureReason = firstFailureReason,
                lockedSources = lockedSources.toList(),
                scanTimestampMs = now
            )
        }
    }

    suspend fun cleanSelectedGroups(
        groups: List<DuplicateGroup>,
        onProgress: ((CleaningProgress) -> Unit)? = null
    ): CleanOutcomeSummary = withContext(Dispatchers.IO) {
        if (groups.isEmpty()) {
            return@withContext CleanOutcomeSummary(0, 0, 0, 0, 0, "duplicate entries")
        }
        scanMutex.withLock {
            val beforeRaw = contactsRepo.readAllRawContacts()
            val totalContactsBefore = beforeRaw.map { it.contactId }.distinct().size
            val rawLookup = beforeRaw.associateBy { it.rawContactId }
            val rawByContactId = beforeRaw.groupBy { it.contactId }
            val targetCount = groups.sumOf { it.deleteRawIds.size }
            val allTargetRawIds = groups.flatMap { it.deleteRawIds }.toSet()
            val safeTarget = targetCount.coerceAtLeast(1)

            onProgress?.invoke(
                CleaningProgress(
                    phaseLabel = "Cleaning 0 / $targetCount duplicates…",
                    processedCount = 0,
                    cleanedCount = 0,
                    lockedCount = 0,
                    targetCount = targetCount,
                    totalContacts = totalContactsBefore,
                    fraction = 0.05f
                )
            )

            var processedCount = 0
            var removedCount = 0
            var lockedCount = 0
            var firstFailureReason: String? = null
            val lockedSources = LinkedHashSet<StorageSourceType>()
            lastSelfWriteTimestampMs = System.currentTimeMillis()
            for (group in groups) {
                val keep = group.keepEntry ?: continue
                val deletes = group.deleteEntries
                if (deletes.isEmpty()) continue
                contactsRepo.mergeUniqueFieldsIntoKeep(keep, deletes)
                val outcome = contactsRepo.deleteRawContactsWithFallback(
                    chunkIds = group.deleteRawIds,
                    allTargetRawIds = allTargetRawIds,
                    rawLookup = rawLookup,
                    rawByContactId = rawByContactId
                )
                processedCount += group.deleteRawIds.size
                removedCount += outcome.deletedCount
                lockedCount += outcome.lockedCount
                if (firstFailureReason == null && outcome.failureReason != null) {
                    firstFailureReason = outcome.failureReason
                }
                outcome.lockedRawIds.forEach { id ->
                    rawLookup[id]?.storageLocation?.type?.let { lockedSources.add(it) }
                }
                onProgress?.invoke(
                    CleaningProgress(
                        phaseLabel = "Cleaning $processedCount / $targetCount ($removedCount deleted)…",
                        processedCount = processedCount,
                        cleanedCount = removedCount,
                        lockedCount = lockedCount,
                        targetCount = targetCount,
                        totalContacts = totalContactsBefore,
                        fraction = 0.05f + (0.9f * processedCount.coerceAtMost(safeTarget) / safeTarget)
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
                    processedCount = targetCount,
                    cleanedCount = removedCount,
                    lockedCount = lockedCount,
                    targetCount = targetCount,
                    totalContacts = totalContactsBefore,
                    fraction = 1f
                )
            )

            CleanOutcomeSummary(
                cleanedCount = removedCount,
                lockedCount = lockedCount,
                targetCount = targetCount,
                totalContactsBefore = totalContactsBefore,
                remainingContacts = remainingContacts,
                actionLabel = "duplicate entries",
                failureReason = firstFailureReason,
                lockedSources = lockedSources.toList()
            )
        }
    }

    suspend fun deleteMarkedContacts(
        rawContactIds: List<Long>,
        onProgress: ((CleaningProgress) -> Unit)? = null
    ): CleanOutcomeSummary = withContext(Dispatchers.IO) {
        if (rawContactIds.isEmpty()) {
            return@withContext CleanOutcomeSummary(0, 0, 0, 0, 0, "marked contacts")
        }
        scanMutex.withLock {
            val beforeRaw = contactsRepo.readAllRawContacts()
            val totalContactsBefore = beforeRaw.map { it.contactId }.distinct().size
            val rawLookup = beforeRaw.associateBy { it.rawContactId }
            val rawByContactId = beforeRaw.groupBy { it.contactId }
            val distinctIds = rawContactIds.distinct()
            val allTargetRawIds = distinctIds.toSet()
            val targetCount = distinctIds.size
            val safeTarget = targetCount.coerceAtLeast(1)

            onProgress?.invoke(
                CleaningProgress(
                    phaseLabel = "Deleting 0 / $targetCount marked contacts…",
                    processedCount = 0,
                    cleanedCount = 0,
                    lockedCount = 0,
                    targetCount = targetCount,
                    totalContacts = totalContactsBefore,
                    fraction = 0.05f
                )
            )

            var processedCount = 0
            var removedTotal = 0
            var lockedTotal = 0
            var firstFailureReason: String? = null
            val lockedSources = LinkedHashSet<StorageSourceType>()
            lastSelfWriteTimestampMs = System.currentTimeMillis()
            distinctIds.chunked(5).forEach { chunk ->
                val batchOutcome = contactsRepo.deleteRawContactsWithFallback(
                    chunkIds = chunk,
                    allTargetRawIds = allTargetRawIds,
                    rawLookup = rawLookup,
                    rawByContactId = rawByContactId
                )
                processedCount += chunk.size
                removedTotal += batchOutcome.deletedCount
                lockedTotal += batchOutcome.lockedCount
                if (firstFailureReason == null && batchOutcome.failureReason != null) {
                    firstFailureReason = batchOutcome.failureReason
                }
                batchOutcome.lockedRawIds.forEach { id ->
                    rawLookup[id]?.storageLocation?.type?.let { lockedSources.add(it) }
                }
                onProgress?.invoke(
                    CleaningProgress(
                        phaseLabel = "Deleting $processedCount / $targetCount ($removedTotal deleted)…",
                        processedCount = processedCount,
                        cleanedCount = removedTotal,
                        lockedCount = lockedTotal,
                        targetCount = targetCount,
                        totalContacts = totalContactsBefore,
                        fraction = 0.05f + (0.9f * processedCount.coerceAtMost(safeTarget) / safeTarget)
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
                    processedCount = targetCount,
                    cleanedCount = removedTotal,
                    lockedCount = lockedTotal,
                    targetCount = targetCount,
                    totalContacts = totalContactsBefore,
                    fraction = 1f
                )
            )

            CleanOutcomeSummary(
                cleanedCount = removedTotal,
                lockedCount = lockedTotal,
                targetCount = targetCount,
                totalContactsBefore = totalContactsBefore,
                remainingContacts = remainingContacts,
                actionLabel = "marked contacts",
                failureReason = firstFailureReason,
                lockedSources = lockedSources.toList()
            )
        }
    }

    suspend fun updateContact(draft: ContactEditDraft): Result<Unit> = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            lastSelfWriteTimestampMs = System.currentTimeMillis()
            val result = contactsRepo.updateRawContact(draft)
            lastSelfWriteTimestampMs = System.currentTimeMillis()
            result
        }
    }

    companion object {
        private const val SELF_WRITE_COOLDOWN_MS = 15_000L
    }
}
