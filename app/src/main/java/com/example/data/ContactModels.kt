package com.example.data

enum class StorageSourceType(val displayName: String) {
    GOOGLE("Google Account"),
    DEVICE("Device Storage"),
    SIM("SIM Card"),
    WHATSAPP("WhatsApp"),
    TELEGRAM("Telegram"),
    OTHER("Synced Account")
}

data class StorageLocation(
    val type: StorageSourceType,
    val label: String,
    val accountName: String?,
    val accountType: String?
)

data class PhoneEntry(
    val number: String,
    val normalized: String,
    val canonicalKey: String,
    val type: Int,
    val customLabel: String?
)

data class EmailEntry(
    val address: String,
    val normalized: String,
    val type: Int,
    val customLabel: String?
)

data class PostalEntry(
    val formattedAddress: String,
    val normalized: String,
    val type: Int,
    val customLabel: String?
)

data class RawContactRecord(
    val rawContactId: Long,
    val contactId: Long,
    val displayName: String,
    val storageLocation: StorageLocation,
    val phones: List<PhoneEntry>,
    val emails: List<EmailEntry>,
    val addresses: List<PostalEntry>,
    val notes: List<String>,
    val organization: String?,
    val jobTitle: String?,
    val photoDataId: Long?,
    val isReadOnly: Boolean = false
) {
    val hasPhoto: Boolean get() = photoDataId != null
    val richnessScore: Int
        get() = (if (displayName.isNotBlank()) 2 else 0) +
            (phones.size * 3) +
            (emails.size * 2) +
            addresses.size +
            notes.size +
            (if (!organization.isNullOrBlank()) 1 else 0) +
            (if (hasPhoto) 4 else 0)
}

data class DuplicateGroup(
    val groupKey: String,
    val matchReason: String,
    val matchValueDisplay: String,
    val entries: List<RawContactRecord>,
    val selectedKeepRawId: Long
) {
    val keepEntry: RawContactRecord?
        get() = entries.firstOrNull { it.rawContactId == selectedKeepRawId }

    val deleteEntries: List<RawContactRecord>
        get() = entries.filter { it.rawContactId != selectedKeepRawId }

    val deleteRawIds: List<Long>
        get() = deleteEntries.map { it.rawContactId }
}

data class StorageSourceSummary(
    val label: String,
    val sourceType: StorageSourceType,
    val count: Int
)

data class CleaningProgress(
    val phaseLabel: String,
    val processedCount: Int,
    val cleanedCount: Int,
    val lockedCount: Int,
    val targetCount: Int,
    val totalContacts: Int,
    val fraction: Float
)

data class CleanOutcomeSummary(
    val cleanedCount: Int,
    val lockedCount: Int,
    val targetCount: Int,
    val totalContactsBefore: Int,
    val remainingContacts: Int,
    val actionLabel: String,
    val failureReason: String? = null,
    val lockedSources: List<StorageSourceType> = emptyList()
)

data class DeleteBatchResult(
    val deletedRawIds: Set<Long>,
    val lockedRawIds: Set<Long>,
    val failureReason: String? = null
) {
    val deletedCount: Int get() = deletedRawIds.size
    val lockedCount: Int get() = lockedRawIds.size
}

data class ContactEditDraft(
    val rawContactId: Long,
    val displayName: String,
    val phones: List<String>,
    val emails: List<String>,
    val organization: String,
    val notes: String
)

data class ScanResult(
    val totalContacts: Int,
    val totalContactsBefore: Int,
    val totalRawContacts: Int,
    val duplicateGroups: List<DuplicateGroup>,
    val storageBreakdown: List<StorageSourceSummary>,
    val allRawContacts: List<RawContactRecord>,
    val duplicatesDetectedCount: Int,
    val detectedBeforeCleanCount: Int,
    val duplicatesRemovedCount: Int,
    val lockedCount: Int = 0,
    val failureReason: String? = null,
    val lockedSources: List<StorageSourceType> = emptyList(),
    val scanTimestampMs: Long
)

enum class PreferredKeepRule(val label: String, val description: String) {
    GOOGLE_FIRST("Prefer Google Account", "Keeps Google-synced contacts over local or SIM copies"),
    MOST_COMPLETE("Most Complete Contact", "Keeps the entry with the most phone numbers, emails, and photo"),
    DEVICE_FIRST("Prefer Device Storage", "Keeps local phone contacts over synced copies")
}

enum class ScanFrequencyOption(val minutes: Int, val label: String) {
    TEN_MINUTES(10, "Every 10 minutes"),
    FIFTEEN_MINUTES(15, "Every 15 minutes"),
    ONE_HOUR(60, "Every 1 hour"),
    SIX_HOURS(360, "Every 6 hours"),
    DAILY(1440, "Once a day"),
    MANUAL_ONLY(0, "Manual only");

    companion object {
        fun fromMinutes(minutes: Int): ScanFrequencyOption {
            return entries.firstOrNull { it.minutes == minutes } ?: TEN_MINUTES
        }
    }
}

data class ExcludedContactDisplay(
    val contactId: Long,
    val displayName: String,
    val storageLabel: String
)
