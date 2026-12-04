package com.example

import com.example.data.EmailEntry
import com.example.data.PhoneEntry
import com.example.data.PreferredKeepRule
import com.example.data.RawContactRecord
import com.example.data.StorageLocation
import com.example.data.StorageSourceType
import com.example.engine.DuplicateDetector
import com.example.engine.PhoneNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuplicateDetectorTest {

    private fun makeContact(
        rawId: Long,
        contactId: Long = rawId,
        name: String,
        phones: List<String> = emptyList(),
        emails: List<String> = emptyList(),
        sourceType: StorageSourceType = StorageSourceType.DEVICE,
        sourceLabel: String = "Device Storage"
    ): RawContactRecord {
        return RawContactRecord(
            rawContactId = rawId,
            contactId = contactId,
            displayName = name,
            storageLocation = StorageLocation(sourceType, sourceLabel, null, null),
            phones = phones.map {
                PhoneEntry(
                    number = it,
                    normalized = PhoneNormalizer.normalizeRaw(it),
                    canonicalKey = PhoneNormalizer.canonicalMatchKey(it),
                    type = 2,
                    customLabel = null
                )
            },
            emails = emails.map {
                EmailEntry(
                    address = it,
                    normalized = PhoneNormalizer.normalizeEmail(it),
                    type = 1,
                    customLabel = null
                )
            },
            addresses = emptyList(),
            notes = emptyList(),
            organization = null,
            jobTitle = null,
            photoDataId = null
        )
    }

    @Test
    fun detectsDuplicatesWithSamePhoneAndDifferentNames() {
        val c1 = makeContact(
            rawId = 1,
            name = "Alex",
            phones = listOf("+91 98765 43210"),
            sourceType = StorageSourceType.GOOGLE,
            sourceLabel = "Google (alex@gmail.com)"
        )
        val c2 = makeContact(
            rawId = 2,
            name = "Alex Work",
            phones = listOf("09876543210"),
            sourceType = StorageSourceType.DEVICE
        )
        val groups = DuplicateDetector.detectDuplicates(
            rawContacts = listOf(c1, c2),
            excludedContactIds = emptySet(),
            preferredKeepRule = PreferredKeepRule.GOOGLE_FIRST
        )
        assertEquals(1, groups.size)
        assertEquals(1L, groups.first().selectedKeepRawId)
        assertEquals(listOf(2L), groups.first().deleteRawIds)
    }

    @Test
    fun doesNotDeleteContactsWithSimilarNamesButDifferentNumbers() {
        val c1 = makeContact(rawId = 1, name = "John Smith", phones = listOf("555-111-2222"))
        val c2 = makeContact(rawId = 2, name = "John Smith Jr", phones = listOf("555-333-4444"))
        val groups = DuplicateDetector.detectDuplicates(
            rawContacts = listOf(c1, c2),
            excludedContactIds = emptySet(),
            preferredKeepRule = PreferredKeepRule.GOOGLE_FIRST
        )
        assertTrue(groups.isEmpty())
    }

    @Test
    fun respectsDifferentCountryCodesWithSameTrailingDigits() {
        assertFalse(PhoneNormalizer.areNumbersCompatible("+12345678901", "+442345678901"))
        assertTrue(PhoneNormalizer.areNumbersCompatible("+919876543210", "09876543210"))
    }

    @Test
    fun deleteBatchResultTracksDeletedAndLockedCounts() {
        val outcome = com.example.data.DeleteBatchResult(
            deletedRawIds = setOf(10L, 11L, 12L),
            lockedRawIds = setOf(20L, 21L)
        )
        assertEquals(3, outcome.deletedCount)
        assertEquals(2, outcome.lockedCount)
    }

    @Test
    fun contactEditDraftStoresUpdatedValues() {
        val draft = com.example.data.ContactEditDraft(
            rawContactId = 42L,
            displayName = "Raj Sharma",
            phones = listOf("+919876543210"),
            emails = listOf("raj@example.com"),
            organization = "Acme",
            notes = "Primary contact"
        )
        assertEquals(42L, draft.rawContactId)
        assertEquals("Raj Sharma", draft.displayName)
        assertEquals(1, draft.phones.size)
        assertEquals("Acme", draft.organization)
    }
}
