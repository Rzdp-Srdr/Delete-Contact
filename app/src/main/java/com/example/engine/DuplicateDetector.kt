package com.example.engine

import com.example.data.DuplicateGroup
import com.example.data.PreferredKeepRule
import com.example.data.RawContactRecord
import com.example.data.StorageSourceSummary
import com.example.data.StorageSourceType

object DuplicateDetector {

    fun detectDuplicates(
        rawContacts: List<RawContactRecord>,
        excludedContactIds: Set<Long>,
        preferredKeepRule: PreferredKeepRule
    ): List<DuplicateGroup> {
        val eligible = rawContacts.filter { it.contactId !in excludedContactIds }
        if (eligible.size < 2) return emptyList()

        val parent = IntArray(eligible.size) { it }
        fun find(i: Int): Int {
            var root = i
            while (parent[root] != root) {
                parent[root] = parent[parent[root]]
                root = parent[root]
            }
            return root
        }
        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }

        // 1. Group by canonical normalized phone number (even when display names differ).
        val phoneBuckets = LinkedHashMap<String, MutableList<Pair<Int, String>>>()
        eligible.forEachIndexed { idx, record ->
            for (phone in record.phones) {
                if (phone.canonicalKey.isNotEmpty()) {
                    phoneBuckets.getOrPut(phone.canonicalKey) { mutableListOf() }
                        .add(idx to phone.normalized)
                }
            }
        }

        val groupReasons = HashMap<Int, Pair<String, String>>()
        for ((key, occurrences) in phoneBuckets) {
            if (occurrences.size < 2) continue
            val firstIdx = occurrences.first().first
            val firstNorm = occurrences.first().second
            for (i in 1 until occurrences.size) {
                val (otherIdx, otherNorm) = occurrences[i]
                if (firstIdx != otherIdx && PhoneNormalizer.areNumbersCompatible(firstNorm, otherNorm)) {
                    union(firstIdx, otherIdx)
                    groupReasons.putIfAbsent(find(firstIdx), "Matched by phone number" to firstNorm)
                }
            }
        }

        // 2. For contacts that have NO phone numbers, only match when BOTH exact normalized email
        //    AND exact normalized display name match (avoiding uncertain matches).
        val noPhoneEmailNameBuckets = LinkedHashMap<String, MutableList<Int>>()
        eligible.forEachIndexed { idx, record ->
            if (record.phones.isEmpty() && record.emails.isNotEmpty()) {
                val normName = PhoneNormalizer.normalizeName(record.displayName)
                if (normName.isNotBlank()) {
                    for (email in record.emails) {
                        if (email.normalized.isNotBlank()) {
                            val compositeKey = "$normName|${email.normalized}"
                            noPhoneEmailNameBuckets.getOrPut(compositeKey) { mutableListOf() }.add(idx)
                        }
                    }
                }
            }
        }

        for ((_, indices) in noPhoneEmailNameBuckets) {
            if (indices.size < 2) continue
            val firstIdx = indices.first()
            val emailDisplay = eligible[firstIdx].emails.firstOrNull()?.address ?: ""
            for (i in 1 until indices.size) {
                if (firstIdx != indices[i]) {
                    union(firstIdx, indices[i])
                    groupReasons.putIfAbsent(
                        find(firstIdx),
                        "Matched by exact name & email" to emailDisplay
                    )
                }
            }
        }

        // Collect connected components of size >= 2.
        val components = LinkedHashMap<Int, MutableList<RawContactRecord>>()
        eligible.forEachIndexed { idx, record ->
            val root = find(idx)
            components.getOrPut(root) { mutableListOf() }.add(record)
        }

        val groups = mutableListOf<DuplicateGroup>()
        for ((root, entries) in components) {
            if (entries.size < 2) continue
            val sortedEntries = entries.sortedWith(
                compareByDescending<RawContactRecord> { scoreForRule(it, preferredKeepRule) }
                    .thenBy { it.rawContactId }
            )
            val keep = sortedEntries.first()
            val reasonPair = groupReasons[root] ?: findReason(sortedEntries)
            val groupKey = "grp_${keep.rawContactId}_${reasonPair.second}"
            groups.add(
                DuplicateGroup(
                    groupKey = groupKey,
                    matchReason = reasonPair.first,
                    matchValueDisplay = reasonPair.second,
                    entries = sortedEntries,
                    selectedKeepRawId = keep.rawContactId
                )
            )
        }

        return groups.sortedByDescending { it.entries.size }
    }

    fun summarizeStorageLocations(rawContacts: List<RawContactRecord>): List<StorageSourceSummary> {
        val grouped = rawContacts.groupBy { it.storageLocation.label }
        return grouped.entries.map { (label, list) ->
            StorageSourceSummary(
                label = label,
                sourceType = list.first().storageLocation.type,
                count = list.size
            )
        }.sortedByDescending { it.count }
    }

    private fun findReason(entries: List<RawContactRecord>): Pair<String, String> {
        val phoneCounts = LinkedHashMap<String, Pair<Int, String>>()
        for (e in entries) {
            for (p in e.phones) {
                val cur = phoneCounts[p.canonicalKey]
                phoneCounts[p.canonicalKey] = ((cur?.first ?: 0) + 1) to (cur?.second ?: p.number)
            }
        }
        val bestPhone = phoneCounts.values.maxByOrNull { it.first }
        if (bestPhone != null && bestPhone.first >= 2) {
            return "Matched by phone number" to bestPhone.second
        }
        val email = entries.firstNotNullOfOrNull { it.emails.firstOrNull()?.address } ?: "Same contact"
        return "Matched by exact name & email" to email
    }

    private fun scoreForRule(record: RawContactRecord, rule: PreferredKeepRule): Int {
        val sourceBonus = when (rule) {
            PreferredKeepRule.GOOGLE_FIRST -> when (record.storageLocation.type) {
                StorageSourceType.GOOGLE -> 100
                StorageSourceType.DEVICE -> 50
                StorageSourceType.SIM -> 20
                else -> 10
            }
            PreferredKeepRule.DEVICE_FIRST -> when (record.storageLocation.type) {
                StorageSourceType.DEVICE -> 100
                StorageSourceType.GOOGLE -> 60
                StorageSourceType.SIM -> 30
                else -> 10
            }
            PreferredKeepRule.MOST_COMPLETE -> 0
        }
        return sourceBonus + record.richnessScore
    }
}
