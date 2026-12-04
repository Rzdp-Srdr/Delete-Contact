package com.example.engine

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract
import android.util.Log
import com.example.data.ContactEditDraft
import com.example.data.DeleteBatchResult
import com.example.data.EmailEntry
import com.example.data.ExcludedContactDisplay
import com.example.data.PhoneEntry
import com.example.data.PostalEntry
import com.example.data.RawContactRecord
import com.example.data.StorageLocation
import com.example.data.StorageSourceType

class ContactsProviderRepository(private val context: Context) {

    private val resolver: ContentResolver = context.contentResolver

    fun readAllRawContacts(): List<RawContactRecord> {
        val rawHolders = LinkedHashMap<Long, MutableRawBuilder>()

        val rawProjection = arrayOf(
            ContactsContract.RawContacts._ID,
            ContactsContract.RawContacts.CONTACT_ID,
            ContactsContract.RawContacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.RawContacts.ACCOUNT_TYPE,
            ContactsContract.RawContacts.ACCOUNT_NAME,
            ContactsContract.RawContacts.DELETED,
            ContactsContract.RawContacts.RAW_CONTACT_IS_READ_ONLY
        )

        resolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            rawProjection,
            "${ContactsContract.RawContacts.DELETED} = 0",
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
            val contactIdIdx = cursor.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)
            val nameIdx = cursor.getColumnIndex(ContactsContract.RawContacts.DISPLAY_NAME_PRIMARY)
            val accTypeIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
            val accNameIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
            val readOnlyIdx = cursor.getColumnIndex(ContactsContract.RawContacts.RAW_CONTACT_IS_READ_ONLY)

            while (cursor.moveToNext()) {
                val rawId = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                val contactId = if (contactIdIdx >= 0) cursor.getLong(contactIdIdx) else -1L
                if (contactId <= 0L) continue
                val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                val accountType = if (accTypeIdx >= 0) cursor.getString(accTypeIdx) else null
                val accountName = if (accNameIdx >= 0) cursor.getString(accNameIdx) else null
                val isReadOnly = if (readOnlyIdx >= 0) cursor.getInt(readOnlyIdx) == 1 else false

                rawHolders[rawId] = MutableRawBuilder(
                    rawContactId = rawId,
                    contactId = contactId,
                    displayName = displayName,
                    storageLocation = resolveStorageLocation(accountType, accountName),
                    isReadOnly = isReadOnly
                )
            }
        }

        if (rawHolders.isEmpty()) return emptyList()

        val dataProjection = arrayOf(
            ContactsContract.Data._ID,
            ContactsContract.Data.RAW_CONTACT_ID,
            ContactsContract.Data.MIMETYPE,
            ContactsContract.Data.DATA1,
            ContactsContract.Data.DATA2,
            ContactsContract.Data.DATA3,
            ContactsContract.Data.DATA4
        )

        resolver.query(
            ContactsContract.Data.CONTENT_URI,
            dataProjection,
            null,
            null,
            null
        )?.use { cursor ->
            val dataIdIdx = cursor.getColumnIndex(ContactsContract.Data._ID)
            val rawIdIdx = cursor.getColumnIndex(ContactsContract.Data.RAW_CONTACT_ID)
            val mimeIdx = cursor.getColumnIndex(ContactsContract.Data.MIMETYPE)
            val d1Idx = cursor.getColumnIndex(ContactsContract.Data.DATA1)
            val d2Idx = cursor.getColumnIndex(ContactsContract.Data.DATA2)
            val d3Idx = cursor.getColumnIndex(ContactsContract.Data.DATA3)
            val d4Idx = cursor.getColumnIndex(ContactsContract.Data.DATA4)

            while (cursor.moveToNext()) {
                val rawId = if (rawIdIdx >= 0) cursor.getLong(rawIdIdx) else continue
                val holder = rawHolders[rawId] ?: continue
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else continue
                val dataId = if (dataIdIdx >= 0) cursor.getLong(dataIdIdx) else -1L
                val d1 = if (d1Idx >= 0) cursor.getString(d1Idx) else null
                val d2 = if (d2Idx >= 0) cursor.getInt(d2Idx) else 0
                val d3 = if (d3Idx >= 0) cursor.getString(d3Idx) else null
                val d4 = if (d4Idx >= 0) cursor.getString(d4Idx) else null

                when (mime) {
                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                        val number = d1?.trim().orEmpty()
                        val normalized = PhoneNormalizer.normalizeRaw(number)
                        val key = PhoneNormalizer.canonicalMatchKey(number)
                        if (number.isNotEmpty() && key.isNotEmpty()) {
                            holder.phones.add(
                                PhoneEntry(
                                    number = number,
                                    normalized = normalized,
                                    canonicalKey = key,
                                    type = d2,
                                    customLabel = d3
                                )
                            )
                        }
                    }

                    ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE -> {
                        val address = d1?.trim().orEmpty()
                        val normalized = PhoneNormalizer.normalizeEmail(address)
                        if (address.isNotEmpty()) {
                            holder.emails.add(
                                EmailEntry(
                                    address = address,
                                    normalized = normalized,
                                    type = d2,
                                    customLabel = d3
                                )
                            )
                        }
                    }

                    ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE -> {
                        val addr = d1?.trim().orEmpty()
                        if (addr.isNotEmpty()) {
                            holder.addresses.add(
                                PostalEntry(
                                    formattedAddress = addr,
                                    normalized = addr.lowercase().replace(Regex("\\s+"), " "),
                                    type = d2,
                                    customLabel = d3
                                )
                            )
                        }
                    }

                    ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE -> {
                        val note = d1?.trim().orEmpty()
                        if (note.isNotEmpty()) {
                            holder.notes.add(note)
                        }
                    }

                    ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> {
                        if (holder.organization.isNullOrBlank() && !d1.isNullOrBlank()) {
                            holder.organization = d1.trim()
                        }
                        if (holder.jobTitle.isNullOrBlank() && !d4.isNullOrBlank()) {
                            holder.jobTitle = d4.trim()
                        }
                    }

                    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> {
                        if (holder.displayName.isBlank() && !d1.isNullOrBlank()) {
                            holder.displayName = d1.trim()
                        }
                    }

                    ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE -> {
                        if (holder.photoDataId == null && dataId > 0L) {
                            holder.photoDataId = dataId
                        }
                    }
                }
            }
        }

        return rawHolders.values
            .filter { it.phones.isNotEmpty() || it.emails.isNotEmpty() || it.displayName.isNotBlank() }
            .map { it.build() }
    }

    /**
     * Merges unique phones, emails, addresses, notes, organization, and photo from [duplicates]
     * into [keep] before deleting the duplicate raw contacts.
     */
    fun mergeUniqueFieldsIntoKeep(keep: RawContactRecord, duplicates: List<RawContactRecord>) {
        if (duplicates.isEmpty() || keep.isReadOnly) return

        val ops = ArrayList<ContentProviderOperation>()
        val existingPhoneKeys = keep.phones.map { it.canonicalKey }.toMutableSet()
        val existingEmails = keep.emails.map { it.normalized }.toMutableSet()
        val existingAddresses = keep.addresses.map { it.normalized }.toMutableSet()
        val existingNotes = keep.notes.map { it.trim().lowercase() }.toMutableSet()
        var hasOrg = !keep.organization.isNullOrBlank()
        var hasPhoto = keep.hasPhoto

        for (dup in duplicates) {
            for (phone in dup.phones) {
                if (existingPhoneKeys.add(phone.canonicalKey)) {
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValue(ContactsContract.Data.RAW_CONTACT_ID, keep.rawContactId)
                            .withValue(
                                ContactsContract.Data.MIMETYPE,
                                ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                            )
                            .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone.number)
                            .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, phone.type)
                            .apply {
                                if (!phone.customLabel.isNullOrBlank()) {
                                    withValue(ContactsContract.CommonDataKinds.Phone.LABEL, phone.customLabel)
                                }
                            }
                            .build()
                    )
                }
            }

            for (email in dup.emails) {
                if (existingEmails.add(email.normalized)) {
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValue(ContactsContract.Data.RAW_CONTACT_ID, keep.rawContactId)
                            .withValue(
                                ContactsContract.Data.MIMETYPE,
                                ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
                            )
                            .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email.address)
                            .withValue(ContactsContract.CommonDataKinds.Email.TYPE, email.type)
                            .apply {
                                if (!email.customLabel.isNullOrBlank()) {
                                    withValue(ContactsContract.CommonDataKinds.Email.LABEL, email.customLabel)
                                }
                            }
                            .build()
                    )
                }
            }

            for (address in dup.addresses) {
                if (existingAddresses.add(address.normalized)) {
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValue(ContactsContract.Data.RAW_CONTACT_ID, keep.rawContactId)
                            .withValue(
                                ContactsContract.Data.MIMETYPE,
                                ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE
                            )
                            .withValue(
                                ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS,
                                address.formattedAddress
                            )
                            .withValue(ContactsContract.CommonDataKinds.StructuredPostal.TYPE, address.type)
                            .build()
                    )
                }
            }

            for (note in dup.notes) {
                if (existingNotes.add(note.trim().lowercase())) {
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValue(ContactsContract.Data.RAW_CONTACT_ID, keep.rawContactId)
                            .withValue(
                                ContactsContract.Data.MIMETYPE,
                                ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE
                            )
                            .withValue(ContactsContract.CommonDataKinds.Note.NOTE, note)
                            .build()
                    )
                }
            }

            if (!hasOrg && !dup.organization.isNullOrBlank()) {
                hasOrg = true
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, keep.rawContactId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Organization.COMPANY, dup.organization)
                        .apply {
                            if (!dup.jobTitle.isNullOrBlank()) {
                                withValue(ContactsContract.CommonDataKinds.Organization.TITLE, dup.jobTitle)
                            }
                        }
                        .build()
                )
            }

            if (!hasPhoto && dup.photoDataId != null) {
                val photoBytes = loadPhotoBytes(dup.photoDataId)
                if (photoBytes != null && photoBytes.isNotEmpty()) {
                    hasPhoto = true
                    ops.add(
                        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                            .withValue(ContactsContract.Data.RAW_CONTACT_ID, keep.rawContactId)
                            .withValue(
                                ContactsContract.Data.MIMETYPE,
                                ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE
                            )
                            .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, photoBytes)
                            .build()
                    )
                }
            }
        }

        if (ops.isNotEmpty()) {
            applyOpsInBatches(ops)
        }
    }

    /**
     * Deletes [chunkIds] aggressively across all Android Contacts Provider & SIM pathways without
     * letting one OS-locked entry poison the rest of the batch. Captures any concrete OS failure
     * reason (e.g., SecurityException on read-only sync accounts) for user feedback.
     */
    fun deleteRawContactsWithFallback(
        chunkIds: List<Long>,
        allTargetRawIds: Set<Long>,
        rawLookup: Map<Long, RawContactRecord>,
        rawByContactId: Map<Long, List<RawContactRecord>>
    ): DeleteBatchResult {
        if (chunkIds.isEmpty()) return DeleteBatchResult(emptySet(), emptySet())

        val distinctChunk = chunkIds.distinct()
        val anyReadOnly = distinctChunk.any { rawLookup[it]?.isReadOnly == true }
        var firstFailureReason: String? = null

        fun captureError(throwable: Throwable?) {
            if (firstFailureReason == null && throwable != null) {
                val simple = throwable::class.java.simpleName
                val msg = throwable.localizedMessage?.takeIf { it.isNotBlank() } ?: "Operation rejected by OS"
                firstFailureReason = "$simple: $msg"
                Log.w(TAG, "Contact delete attempt failed: $firstFailureReason", throwable)
            }
        }

        // Fast batch path only when none are known read-only
        if (!anyReadOnly && distinctChunk.size > 1) {
            val ops = ArrayList<ContentProviderOperation>(distinctChunk.size)
            distinctChunk.forEach { rawId ->
                val uri = ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawId)
                ops.add(ContentProviderOperation.newDelete(uri).build())
            }
            val batchResult = runCatching {
                resolver.applyBatch(ContactsContract.AUTHORITY, ops)
            }
            if (batchResult.isFailure) {
                captureError(batchResult.exceptionOrNull())
            } else {
                val stillActive = filterStillActiveRawIds(distinctChunk)
                if (stillActive.isEmpty()) {
                    return DeleteBatchResult(
                        deletedRawIds = distinctChunk.toSet(),
                        lockedRawIds = emptySet()
                    )
                }
            }
        }

        val lookupKeysByContactId = loadLookupKeysByContactId(
            distinctChunk.mapNotNull { rawLookup[it]?.contactId }.distinct()
        )

        // Per-item multi-strategy fallback so one OS-locked item never blocks others
        val deletedIds = LinkedHashSet<Long>()
        val lockedIds = LinkedHashSet<Long>()

        for (rawId in distinctChunk) {
            if (!isRawContactActive(rawId)) {
                deletedIds.add(rawId)
                continue
            }

            val record = rawLookup[rawId]
            val accountName = record?.storageLocation?.accountName
            val accountType = record?.storageLocation?.accountType
            val stdUri = ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawId)
            val idWhere = "${ContactsContract.RawContacts._ID} = ?"
            val idArgs = arrayOf(rawId.toString())

            // Strategy 1: Standard RawContacts appended-ID delete (preserves Google sync deletions)
            runCatching { resolver.delete(stdUri, null, null) }
                .onFailure(::captureError)
            if (!isRawContactActive(rawId)) {
                deletedIds.add(rawId)
                continue
            }

            // Strategy 2: Standard RawContacts selection delete (_id = ?)
            runCatching { resolver.delete(ContactsContract.RawContacts.CONTENT_URI, idWhere, idArgs) }
                .onFailure(::captureError)
            if (!isRawContactActive(rawId)) {
                deletedIds.add(rawId)
                continue
            }

            // Strategy 3: Aggregated Contacts Lookup URI / Contact URI delete when all siblings are targeted
            if (record != null) {
                val siblings = rawByContactId[record.contactId].orEmpty()
                val actualActiveSiblings = queryActiveRawIdsForContact(record.contactId)
                val allSiblingsTargeted = siblings.all { it.rawContactId in allTargetRawIds } &&
                    actualActiveSiblings.all { it in allTargetRawIds }

                if (allSiblingsTargeted) {
                    val lookupKey = lookupKeysByContactId[record.contactId]
                    if (!lookupKey.isNullOrBlank()) {
                        val lookupUri = ContactsContract.Contacts.getLookupUri(record.contactId, lookupKey)
                        if (lookupUri != null) {
                            runCatching { resolver.delete(lookupUri, null, null) }
                                .onFailure(::captureError)
                            if (!isRawContactActive(rawId)) {
                                deletedIds.add(rawId)
                                continue
                            }
                        }
                    }
                    val contactUri = ContentUris.withAppendedId(
                        ContactsContract.Contacts.CONTENT_URI,
                        record.contactId
                    )
                    runCatching { resolver.delete(contactUri, null, null) }
                        .onFailure(::captureError)
                    if (!isRawContactActive(rawId)) {
                        deletedIds.add(rawId)
                        continue
                    }
                } else {
                    // Split this raw contact from kept siblings via AggregationExceptions, then try lookup delete
                    val otherSiblings = actualActiveSiblings.filter { it != rawId }
                    if (otherSiblings.isNotEmpty()) {
                        setAggregationException(
                            rawId = rawId,
                            otherRawIds = otherSiblings,
                            type = ContactsContract.AggregationExceptions.TYPE_KEEP_SEPARATE
                        )
                        val splitContactId = queryContactIdForRaw(rawId)
                        if (splitContactId != null && splitContactId != record.contactId) {
                            val splitLookupKey = loadLookupKeysByContactId(listOf(splitContactId))[splitContactId]
                            val splitUri = if (!splitLookupKey.isNullOrBlank()) {
                                ContactsContract.Contacts.getLookupUri(splitContactId, splitLookupKey)
                            } else {
                                ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, splitContactId)
                            }
                            if (splitUri != null) {
                                runCatching { resolver.delete(splitUri, null, null) }
                                    .onFailure(::captureError)
                            }
                        }
                        if (!isRawContactActive(rawId)) {
                            deletedIds.add(rawId)
                            continue
                        } else {
                            // Restore automatic aggregation if OS still blocked deletion
                            setAggregationException(
                                rawId = rawId,
                                otherRawIds = otherSiblings,
                                type = ContactsContract.AggregationExceptions.TYPE_AUTOMATIC
                            )
                        }
                    }
                }
            }

            // Strategy 4: CALLER_IS_SYNCADAPTER=true via RawContacts.CONTENT_URI + selection (with & without account params)
            val syncBaseBuilder = ContactsContract.RawContacts.CONTENT_URI.buildUpon()
                .appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true")
            val syncNoAccountUri = syncBaseBuilder.build()
            val syncWithAccountUri = syncBaseBuilder.apply {
                if (!accountName.isNullOrBlank()) {
                    appendQueryParameter(ContactsContract.RawContacts.ACCOUNT_NAME, accountName)
                }
                if (!accountType.isNullOrBlank()) {
                    appendQueryParameter(ContactsContract.RawContacts.ACCOUNT_TYPE, accountType)
                }
            }.build()

            if (!accountType.isNullOrBlank()) {
                runCatching { resolver.delete(syncWithAccountUri, idWhere, idArgs) }
                    .onFailure(::captureError)
                if (!isRawContactActive(rawId)) {
                    deletedIds.add(rawId)
                    continue
                }
            }

            runCatching { resolver.delete(syncNoAccountUri, idWhere, idArgs) }
                .onFailure(::captureError)
            if (!isRawContactActive(rawId)) {
                deletedIds.add(rawId)
                continue
            }

            // Strategy 5: CALLER_IS_SYNCADAPTER=true on appended-ID URI (+ optional account params)
            val syncIdUri = stdUri.buildUpon()
                .appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true")
                .apply {
                    if (!accountName.isNullOrBlank()) {
                        appendQueryParameter(ContactsContract.RawContacts.ACCOUNT_NAME, accountName)
                    }
                    if (!accountType.isNullOrBlank()) {
                        appendQueryParameter(ContactsContract.RawContacts.ACCOUNT_TYPE, accountType)
                    }
                }
                .build()

            runCatching {
                val cv = ContentValues().apply {
                    put(ContactsContract.RawContacts.RAW_CONTACT_IS_READ_ONLY, 0)
                }
                resolver.update(syncIdUri, cv, null, null)
            }.onFailure(::captureError)

            runCatching { resolver.delete(syncIdUri, null, null) }
                .onFailure(::captureError)
            if (!isRawContactActive(rawId)) {
                deletedIds.add(rawId)
                continue
            }

            // Strategy 6: Purge child Data rows via CALLER_IS_SYNCADAPTER=true, then mark DELETED=1 & remove RawContact
            val syncDataUri = ContactsContract.Data.CONTENT_URI.buildUpon()
                .appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true")
                .build()
            runCatching {
                resolver.delete(
                    syncDataUri,
                    "${ContactsContract.Data.RAW_CONTACT_ID} = ?",
                    idArgs
                )
                resolver.delete(syncNoAccountUri, idWhere, idArgs)
                resolver.delete(stdUri, null, null)
            }.onFailure(::captureError)
            if (!isRawContactActive(rawId)) {
                deletedIds.add(rawId)
                continue
            }

            // Strategy 7: Direct SIM ICC phonebook deletion for SIM contacts (content://icc/adn)
            val isSim = record?.storageLocation?.type == StorageSourceType.SIM ||
                accountType?.contains("sim", ignoreCase = true) == true ||
                accountType?.contains("icc", ignoreCase = true) == true
            if (isSim && record != null) {
                deleteFromSimIcc(record)
                runCatching { resolver.delete(syncNoAccountUri, idWhere, idArgs) }
                runCatching { resolver.delete(stdUri, null, null) }
                if (!isRawContactActive(rawId)) {
                    deletedIds.add(rawId)
                    continue
                }
            }

            lockedIds.add(rawId)
        }

        return DeleteBatchResult(
            deletedRawIds = deletedIds,
            lockedRawIds = lockedIds,
            failureReason = if (lockedIds.isNotEmpty()) {
                firstFailureReason ?: "ContactsProvider returned 0 rows (account read-only or OS protected)"
            } else {
                null
            }
        )
    }

    fun deleteRawContacts(rawContactIds: List<Long>): Int {
        if (rawContactIds.isEmpty()) return 0
        val all = readAllRawContacts()
        val lookup = all.associateBy { it.rawContactId }
        val byContact = all.groupBy { it.contactId }
        val targetSet = rawContactIds.toSet()
        var totalDeleted = 0
        rawContactIds.distinct().chunked(10).forEach { chunk ->
            totalDeleted += deleteRawContactsWithFallback(
                chunkIds = chunk,
                allTargetRawIds = targetSet,
                rawLookup = lookup,
                rawByContactId = byContact
            ).deletedCount
        }
        return totalDeleted
    }

    /**
     * Saves in-app contact edits (display name, phones, emails, organization, notes) directly
     * into the device Contacts Provider, retrying with CALLER_IS_SYNCADAPTER if marked read-only.
     */
    fun updateRawContact(draft: ContactEditDraft): Result<Unit> {
        val buildOps: (android.net.Uri) -> ArrayList<ContentProviderOperation> = { dataUri ->
            val rawId = draft.rawContactId
            val ops = ArrayList<ContentProviderOperation>()

            ops.add(
                ContentProviderOperation.newDelete(dataUri)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                        arrayOf(
                            rawId.toString(),
                            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                        )
                    )
                    .build()
            )
            if (draft.displayName.isNotBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(dataUri)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                        )
                        .withValue(
                            ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME,
                            draft.displayName.trim()
                        )
                        .build()
                )
            }

            ops.add(
                ContentProviderOperation.newDelete(dataUri)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                        arrayOf(
                            rawId.toString(),
                            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                        )
                    )
                    .build()
            )
            draft.phones.map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { number ->
                ops.add(
                    ContentProviderOperation.newInsert(dataUri)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, number)
                        .withValue(
                            ContactsContract.CommonDataKinds.Phone.TYPE,
                            ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                        )
                        .build()
                )
            }

            ops.add(
                ContentProviderOperation.newDelete(dataUri)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                        arrayOf(
                            rawId.toString(),
                            ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
                        )
                    )
                    .build()
            )
            draft.emails.map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { email ->
                ops.add(
                    ContentProviderOperation.newInsert(dataUri)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email)
                        .withValue(
                            ContactsContract.CommonDataKinds.Email.TYPE,
                            ContactsContract.CommonDataKinds.Email.TYPE_HOME
                        )
                        .build()
                )
            }

            ops.add(
                ContentProviderOperation.newDelete(dataUri)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                        arrayOf(
                            rawId.toString(),
                            ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE
                        )
                    )
                    .build()
            )
            if (draft.organization.isNotBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(dataUri)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE
                        )
                        .withValue(
                            ContactsContract.CommonDataKinds.Organization.COMPANY,
                            draft.organization.trim()
                        )
                        .build()
                )
            }

            ops.add(
                ContentProviderOperation.newDelete(dataUri)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
                        arrayOf(
                            rawId.toString(),
                            ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE
                        )
                    )
                    .build()
            )
            if (draft.notes.isNotBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(dataUri)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Note.NOTE, draft.notes.trim())
                        .build()
                )
            }

            ops
        }

        val stdResult = runCatching {
            resolver.applyBatch(ContactsContract.AUTHORITY, buildOps(ContactsContract.Data.CONTENT_URI))
            Unit
        }
        if (stdResult.isSuccess) return stdResult

        val syncDataUri = ContactsContract.Data.CONTENT_URI.buildUpon()
            .appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true")
            .build()
        return runCatching {
            resolver.applyBatch(ContactsContract.AUTHORITY, buildOps(syncDataUri))
            Unit
        }
    }

    private fun deleteFromSimIcc(record: RawContactRecord) {
        val candidateUris = listOf(
            "content://icc/adn",
            "content://icc/adn/subId/0",
            "content://icc/adn/subId/1",
            "content://icc/adn/subId/2"
        )
        val nameVariants = listOfNotNull(
            record.displayName.takeIf { it.isNotBlank() }?.replace("'", "''")
        )
        val numberVariants = record.phones.flatMap { p ->
            listOf(p.number, p.normalized).map { it.replace("'", "''") }.filter { it.isNotBlank() }
        }.distinct()

        for (uriString in candidateUris) {
            val uri = android.net.Uri.parse(uriString)
            for (name in nameVariants) {
                for (num in numberVariants) {
                    runCatching {
                        resolver.delete(uri, "tag='$name' AND number='$num'", null)
                    }
                    runCatching {
                        resolver.delete(uri, "name='$name' AND number='$num'", null)
                    }
                }
            }
            for (num in numberVariants) {
                runCatching {
                    resolver.delete(uri, "number='$num'", null)
                }
            }
        }
    }

    private fun loadLookupKeysByContactId(contactIds: List<Long>): Map<Long, String> {
        if (contactIds.isEmpty()) return emptyMap()
        val map = HashMap<Long, String>()
        contactIds.chunked(200).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            val args = chunk.map { it.toString() }.toTypedArray()
            runCatching {
                resolver.query(
                    ContactsContract.Contacts.CONTENT_URI,
                    arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY),
                    "${ContactsContract.Contacts._ID} IN ($placeholders)",
                    args,
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                    val keyIdx = cursor.getColumnIndex(ContactsContract.Contacts.LOOKUP_KEY)
                    while (cursor.moveToNext()) {
                        if (idIdx >= 0 && keyIdx >= 0) {
                            val id = cursor.getLong(idIdx)
                            val key = cursor.getString(keyIdx)
                            if (!key.isNullOrBlank()) {
                                map[id] = key
                            }
                        }
                    }
                }
            }
        }
        return map
    }

    private fun queryActiveRawIdsForContact(contactId: Long): List<Long> {
        val list = mutableListOf<Long>()
        runCatching {
            resolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts._ID),
                "${ContactsContract.RawContacts.CONTACT_ID} = ? AND ${ContactsContract.RawContacts.DELETED} = 0",
                arrayOf(contactId.toString()),
                null
            )?.use { cursor ->
                val idx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
                while (cursor.moveToNext()) {
                    if (idx >= 0) list.add(cursor.getLong(idx))
                }
            }
        }
        return list
    }

    private fun queryContactIdForRaw(rawContactId: Long): Long? {
        return runCatching {
            resolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts.CONTACT_ID),
                "${ContactsContract.RawContacts._ID} = ? AND ${ContactsContract.RawContacts.DELETED} = 0",
                arrayOf(rawContactId.toString()),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)
                    if (idx >= 0) cursor.getLong(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun setAggregationException(rawId: Long, otherRawIds: List<Long>, type: Int) {
        if (otherRawIds.isEmpty()) return
        val ops = ArrayList<ContentProviderOperation>(otherRawIds.size)
        otherRawIds.forEach { otherId ->
            val id1 = minOf(rawId, otherId)
            val id2 = maxOf(rawId, otherId)
            ops.add(
                ContentProviderOperation.newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
                    .withValue(ContactsContract.AggregationExceptions.TYPE, type)
                    .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, id1)
                    .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, id2)
                    .build()
            )
        }
        runCatching { resolver.applyBatch(ContactsContract.AUTHORITY, ops) }
    }

    private fun isRawContactActive(rawContactId: Long): Boolean {
        return filterStillActiveRawIds(listOf(rawContactId)).isNotEmpty()
    }

    private fun filterStillActiveRawIds(rawContactIds: List<Long>): Set<Long> {
        if (rawContactIds.isEmpty()) return emptySet()
        val placeholders = rawContactIds.joinToString(",") { "?" }
        val args = rawContactIds.map { it.toString() }.toTypedArray()
        val active = HashSet<Long>()
        resolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID),
            "${ContactsContract.RawContacts._ID} IN ($placeholders) AND ${ContactsContract.RawContacts.DELETED} = 0",
            args,
            null
        )?.use { cursor ->
            val idx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
            while (cursor.moveToNext()) {
                if (idx >= 0) active.add(cursor.getLong(idx))
            }
        }
        return active
    }

    fun resolveContactIdFromLookupUri(contactUri: android.net.Uri): Long? {
        return resolver.query(
            contactUri,
            arrayOf(ContactsContract.Contacts._ID),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                if (idx >= 0) cursor.getLong(idx) else null
            } else {
                null
            }
        }
    }

    fun resolveExcludedContactDisplays(excludedIds: Set<Long>): List<ExcludedContactDisplay> {
        if (excludedIds.isEmpty()) return emptyList()
        val all = readAllRawContacts().groupBy { it.contactId }
        return excludedIds.mapNotNull { id ->
            val group = all[id] ?: return@mapNotNull null
            val first = group.first()
            ExcludedContactDisplay(
                contactId = id,
                displayName = first.displayName.ifBlank { "Unnamed Contact" },
                storageLabel = first.storageLocation.label
            )
        }
    }

    private fun loadPhotoBytes(photoDataId: Long): ByteArray? {
        val uri = ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, photoDataId)
        return resolver.query(
            uri,
            arrayOf(ContactsContract.CommonDataKinds.Photo.PHOTO),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Photo.PHOTO)
                if (idx >= 0) cursor.getBlob(idx) else null
            } else {
                null
            }
        }
    }

    private fun applyOpsInBatches(ops: List<ContentProviderOperation>) {
        ops.chunked(100).forEach { chunk ->
            try {
                resolver.applyBatch(ContactsContract.AUTHORITY, ArrayList(chunk))
            } catch (e: Exception) {
                Log.e(TAG, "Error applying contact batch update", e)
            }
        }
    }

    private fun resolveStorageLocation(accountType: String?, accountName: String?): StorageLocation {
        val typeLower = accountType?.lowercase().orEmpty()
        val cleanName = accountName?.takeIf { it.isNotBlank() }

        return when {
            typeLower == "com.google" -> StorageLocation(
                type = StorageSourceType.GOOGLE,
                label = if (cleanName != null) "Google ($cleanName)" else "Google Account",
                accountName = cleanName,
                accountType = accountType
            )

            typeLower.contains("sim") -> StorageLocation(
                type = StorageSourceType.SIM,
                label = "SIM Card",
                accountName = cleanName,
                accountType = accountType
            )

            typeLower.contains("whatsapp") -> StorageLocation(
                type = StorageSourceType.WHATSAPP,
                label = if (cleanName != null) "WhatsApp ($cleanName)" else "WhatsApp",
                accountName = cleanName,
                accountType = accountType
            )

            typeLower.contains("telegram") -> StorageLocation(
                type = StorageSourceType.TELEGRAM,
                label = "Telegram",
                accountName = cleanName,
                accountType = accountType
            )

            accountType.isNullOrBlank() ||
                typeLower.contains("local") ||
                typeLower.contains("phone") ||
                typeLower == "com.android.contacts" -> StorageLocation(
                type = StorageSourceType.DEVICE,
                label = "Device Storage",
                accountName = cleanName,
                accountType = accountType
            )

            else -> {
                val friendly = accountType.substringAfterLast('.').replaceFirstChar { it.uppercase() }
                StorageLocation(
                    type = StorageSourceType.OTHER,
                    label = if (cleanName != null) "$friendly ($cleanName)" else friendly,
                    accountName = cleanName,
                    accountType = accountType
                )
            }
        }
    }

    private class MutableRawBuilder(
        val rawContactId: Long,
        val contactId: Long,
        var displayName: String,
        val storageLocation: StorageLocation,
        val isReadOnly: Boolean
    ) {
        val phones = mutableListOf<PhoneEntry>()
        val emails = mutableListOf<EmailEntry>()
        val addresses = mutableListOf<PostalEntry>()
        val notes = mutableListOf<String>()
        var organization: String? = null
        var jobTitle: String? = null
        var photoDataId: Long? = null

        fun build() = RawContactRecord(
            rawContactId = rawContactId,
            contactId = contactId,
            displayName = displayName.ifBlank { phones.firstOrNull()?.number ?: emails.firstOrNull()?.address ?: "Unnamed Contact" },
            storageLocation = storageLocation,
            phones = phones.distinctBy { it.canonicalKey },
            emails = emails.distinctBy { it.normalized },
            addresses = addresses.distinctBy { it.normalized },
            notes = notes.distinct(),
            organization = organization,
            jobTitle = jobTitle,
            photoDataId = photoDataId,
            isReadOnly = isReadOnly
        )
    }

    companion object {
        private const val TAG = "ContactsProviderRepo"
    }
}
