package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ContactEditDraft
import com.example.data.DuplicateGroup
import com.example.data.PreferredKeepRule
import com.example.data.RawContactRecord
import com.example.ui.MainUiState
import com.example.ui.components.CleanOutcomeSummaryCard
import com.example.ui.components.CleanerCard
import com.example.ui.components.ContactEditorDialog
import com.example.ui.components.PermissionRequiredCard
import com.example.ui.components.ReadOnlyStatusPill
import com.example.ui.components.ScanProgressBanner
import com.example.ui.components.StatusBanner
import com.example.ui.components.StorageSourceBadge
import com.example.ui.theme.CoralDelete
import com.example.ui.theme.CoralSurfaceTint
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurfaceTint
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyCardElevated

@Composable
fun DuplicatesScreen(
    uiState: MainUiState,
    onRefreshScan: () -> Unit,
    onSelectKeepInGroup: (String, Long) -> Unit,
    onApplyKeepRule: (PreferredKeepRule) -> Unit,
    onCleanReviewedDuplicates: () -> Unit,
    onToggleManualDelete: (Long) -> Unit,
    onSelectAllExceptOneToSave: (Long, List<RawContactRecord>) -> Unit,
    onSelectAllVisibleForDelete: (List<RawContactRecord>) -> Unit,
    onDeselectVisibleFromDelete: (List<RawContactRecord>) -> Unit,
    onClearManualSelection: () -> Unit,
    onDeleteManuallyMarked: () -> Unit,
    onSaveEditedContact: (ContactEditDraft) -> Unit,
    onOpenPhoneContact: (Long) -> Unit,
    onOpenSyncSettings: () -> Unit,
    onOpenTelegram: () -> Unit,
    onGrantPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedStorageFilter by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var confirmCleanDuplicatesDialog by remember { mutableStateOf(false) }
    var confirmManualDeleteDialog by remember { mutableStateOf(false) }
    var editingRecord by remember { mutableStateOf<RawContactRecord?>(null) }

    val totalGroupDeletions = uiState.duplicateGroups.sumOf { it.deleteRawIds.size }
    val storageLabels = remember(uiState.storageBreakdown) {
        listOf("All") + uiState.storageBreakdown.map { it.label }
    }
    val filteredManualContacts = remember(
        uiState.allRawContacts,
        selectedStorageFilter,
        searchQuery
    ) {
        uiState.allRawContacts.filter { record ->
            val matchesStorage = selectedStorageFilter == "All" ||
                record.storageLocation.label == selectedStorageFilter
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                record.displayName.lowercase().contains(q) ||
                record.phones.any { it.number.lowercase().contains(q) } ||
                record.storageLocation.label.lowercase().contains(q)
            matchesStorage && matchesQuery
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Duplicates & Storage",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Choose one contact to save, mark others as delete",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onRefreshScan,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_duplicates_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Rescan contacts",
                        tint = EmeraldBright
                    )
                }
            }

            if (!uiState.hasContactsPermission) {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    PermissionRequiredCard(
                        onGrantPermissions = onGrantPermissions,
                        onOpenSettings = onOpenAppSettings
                    )
                }
                return@Column
            }

            if (!uiState.statusBannerMessage.isNullOrBlank()) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    StatusBanner(
                        message = uiState.statusBannerMessage,
                        isError = uiState.statusBannerIsError,
                        onDismiss = onDismissBanner
                    )
                }
            }

            if (uiState.isScanning) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    ScanProgressBanner(
                        isScanning = true,
                        progress = uiState.scanProgress,
                        cleaningProgress = uiState.cleaningProgress
                    )
                }
            } else {
                val outcome = uiState.lastCleanOutcome
                if (outcome != null && (outcome.cleanedCount > 0 || outcome.lockedCount > 0)) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        CleanOutcomeSummaryCard(
                            cleanedCount = outcome.cleanedCount,
                            targetCount = outcome.targetCount,
                            totalContactsBefore = outcome.totalContactsBefore,
                            remainingContacts = outcome.remainingContacts,
                            lockedCount = outcome.lockedCount,
                            actionLabel = outcome.actionLabel,
                            failureReason = outcome.failureReason,
                            lockedSources = outcome.lockedSources,
                            onOpenSyncSettings = onOpenSyncSettings,
                            onOpenAppPermissions = onOpenAppSettings,
                            onOpenTelegram = onOpenTelegram
                        )
                    }
                }
            }

            // Segmented Switch: Duplicate Groups vs By Storage / Manual
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.testTag("tab_duplicate_groups")
                ) {
                    Text("Duplicates (${uiState.duplicateGroups.size})")
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.testTag("tab_all_storage")
                ) {
                    Text("By Storage (${uiState.allRawContacts.size})")
                }
            }

            if (selectedTab == 0) {
                // Quick Bulk Keep Rules
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PreferredKeepRule.entries.forEach { rule ->
                        val selected = uiState.settings.preferredKeepRule == rule
                        FilterChip(
                            selected = selected,
                            onClick = { onApplyKeepRule(rule) },
                            label = { Text(rule.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldSurfaceTint,
                                selectedLabelColor = EmeraldBright
                            )
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (uiState.duplicateGroups.isEmpty()) {
                        item {
                            CleanerCard {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DoneAll,
                                        contentDescription = "No duplicates",
                                        tint = EmeraldBright,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "No Duplicate Contacts Found",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "All scanned contacts have unique phone numbers. Background monitoring will keep checking automatically.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = uiState.duplicateGroups,
                            key = { it.groupKey }
                        ) { group ->
                            DuplicateGroupCard(
                                group = group,
                                onSelectKeep = { keepRawId ->
                                    onSelectKeepInGroup(group.groupKey, keepRawId)
                                },
                                onEditEntry = { entry -> editingRecord = entry }
                            )
                        }
                    }
                }

                if (totalGroupDeletions > 0) {
                    Surface(
                        color = NavyCardElevated,
                        border = BorderStroke(1.dp, NavyBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$totalGroupDeletions marked as Delete",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CoralDelete
                                )
                                Text(
                                    text = "Unique numbers & emails merge into kept contact",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Button(
                                onClick = { confirmCleanDuplicatesDialog = true },
                                enabled = !uiState.isScanning,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("clean_marked_duplicates_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = Color(0xFF022C22)
                                )
                            ) {
                                Text("Clean ($totalGroupDeletions)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                // All Contacts by Storage Location + "Select All Except One to Save" + "Change as Delete"
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search name, number, or account…") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search contacts"
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldPrimary,
                        unfocusedBorderColor = NavyBorder,
                        focusedContainerColor = NavyCard,
                        unfocusedContainerColor = NavyCard
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("storage_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.FilterList,
                        contentDescription = "Filter by storage",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    storageLabels.forEach { label ->
                        FilterChip(
                            selected = selectedStorageFilter == label,
                            onClick = { selectedStorageFilter = label },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldSurfaceTint,
                                selectedLabelColor = EmeraldBright
                            )
                        )
                    }
                }

                if (filteredManualContacts.isNotEmpty()) {
                    val selectedVisibleCount = filteredManualContacts.count {
                        it.rawContactId in uiState.manualDeleteRawIds
                    }
                    val allVisibleSelected = selectedVisibleCount == filteredManualContacts.size
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (selectedVisibleCount > 0) {
                                "$selectedVisibleCount / ${filteredManualContacts.size} selected"
                            } else {
                                "Showing ${filteredManualContacts.size} contacts"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selectedVisibleCount > 0) CoralDelete else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                if (allVisibleSelected) {
                                    onDeselectVisibleFromDelete(filteredManualContacts)
                                } else {
                                    onSelectAllVisibleForDelete(filteredManualContacts)
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("select_all_storage_button"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (allVisibleSelected) EmeraldPrimary else CoralDelete.copy(alpha = 0.6f)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SelectAll,
                                contentDescription = null,
                                tint = if (allVisibleSelected) EmeraldBright else CoralDelete,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (allVisibleSelected) {
                                    "Deselect All"
                                } else {
                                    "Select All (${filteredManualContacts.size})"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (allVisibleSelected) EmeraldBright else CoralDelete
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = filteredManualContacts,
                        key = { it.rawContactId }
                    ) { record ->
                        val isMarkedDelete = record.rawContactId in uiState.manualDeleteRawIds
                        val isSavedOne = uiState.manualSavedRawId == record.rawContactId
                        ManualStorageContactRow(
                            record = record,
                            isMarkedDelete = isMarkedDelete,
                            isSavedOne = isSavedOne,
                            onToggleDelete = { onToggleManualDelete(record.rawContactId) },
                            onSaveOnlyThis = {
                                onSelectAllExceptOneToSave(record.rawContactId, filteredManualContacts)
                            },
                            onEditContact = { editingRecord = record }
                        )
                    }
                }

                if (uiState.manualDeleteRawIds.isNotEmpty()) {
                    Surface(
                        color = NavyCardElevated,
                        border = BorderStroke(1.dp, CoralDelete.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${uiState.manualDeleteRawIds.size} marked as Delete",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CoralDelete
                                )
                                Text(
                                    text = if (uiState.manualSavedRawId != null) {
                                        "1 contact chosen to save; others selected to delete"
                                    } else {
                                        "Selected contacts will be deleted permanently"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = onClearManualSelection) {
                                Text("Clear")
                            }
                            Button(
                                onClick = { confirmManualDeleteDialog = true },
                                enabled = !uiState.isScanning,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("delete_marked_contacts_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = CoralDelete)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteSweep,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Delete", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmCleanDuplicatesDialog) {
        AlertDialog(
            onDismissRequest = { confirmCleanDuplicatesDialog = false },
            containerColor = NavyCardElevated,
            title = { Text("Clean $totalGroupDeletions Duplicate Contacts?") },
            text = {
                Text(
                    "Unique phone numbers, emails, notes, and photos will be merged into your chosen Save contact in each group, and the extra duplicate entries will be deleted without saving a copy inside this app."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmCleanDuplicatesDialog = false
                        onCleanReviewedDuplicates()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimary,
                        contentColor = Color(0xFF022C22)
                    )
                ) {
                    Text("Merge & Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCleanDuplicatesDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (confirmManualDeleteDialog) {
        AlertDialog(
            onDismissRequest = { confirmManualDeleteDialog = false },
            containerColor = NavyCardElevated,
            title = { Text("Delete ${uiState.manualDeleteRawIds.size} Selected Contacts?") },
            text = {
                Text(
                    "The marked contacts will be deleted from your device Contacts Provider. No copy is stored inside this app."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmManualDeleteDialog = false
                        onDeleteManuallyMarked()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralDelete)
                ) {
                    Text("Delete Contacts")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmManualDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val recordToEdit = editingRecord
    if (recordToEdit != null) {
        ContactEditorDialog(
            record = recordToEdit,
            onDismiss = { editingRecord = null },
            onSave = { draft ->
                editingRecord = null
                onSaveEditedContact(draft)
            },
            onOpenInPhone = { contactId ->
                editingRecord = null
                onOpenPhoneContact(contactId)
            }
        )
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicateGroup,
    onSelectKeep: (Long) -> Unit,
    onEditEntry: (RawContactRecord) -> Unit
) {
    CleanerCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.matchValueDisplay,
                    style = MaterialTheme.typography.titleMedium,
                    color = EmeraldBright
                )
                Text(
                    text = "${group.matchReason} • Tap one contact to SAVE, others become DELETE",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            group.entries.forEach { entry ->
                val isKeep = entry.rawContactId == group.selectedKeepRawId
                val borderColor = if (isKeep) EmeraldPrimary else CoralDelete.copy(alpha = 0.45f)
                val bgColor = if (isKeep) EmeraldSurfaceTint.copy(alpha = 0.55f) else CoralSurfaceTint.copy(alpha = 0.35f)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectKeep(entry.rawContactId) }
                        .testTag("duplicate_entry_${entry.rawContactId}"),
                    shape = RoundedCornerShape(14.dp),
                    color = bgColor,
                    border = BorderStroke(1.dp, borderColor)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isKeep) Icons.Filled.CheckCircle else Icons.Filled.Delete,
                            contentDescription = if (isKeep) "Save contact" else "Delete duplicate",
                            tint = if (isKeep) EmeraldBright else CoralDelete,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StorageSourceBadge(
                                    label = entry.storageLocation.label,
                                    sourceType = entry.storageLocation.type
                                )
                                ReadOnlyStatusPill(isReadOnly = entry.isReadOnly)
                            }
                            if (entry.phones.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = entry.phones.joinToString(" • ") { it.number },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (entry.emails.isNotEmpty()) {
                                Text(
                                    text = entry.emails.joinToString(" • ") { it.address },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = { onEditEntry(entry) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("edit_duplicate_${entry.rawContactId}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Edit contact",
                                tint = EmeraldBright,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isKeep) EmeraldPrimary else CoralDelete.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = if (isKeep) "SAVE ONE" else "DELETE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isKeep) Color(0xFF022C22) else CoralDelete,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualStorageContactRow(
    record: RawContactRecord,
    isMarkedDelete: Boolean,
    isSavedOne: Boolean,
    onToggleDelete: () -> Unit,
    onSaveOnlyThis: () -> Unit,
    onEditContact: () -> Unit
) {
    val border = when {
        isSavedOne -> EmeraldPrimary
        isMarkedDelete -> CoralDelete.copy(alpha = 0.55f)
        else -> NavyBorder
    }
    val bg = when {
        isSavedOne -> EmeraldSurfaceTint.copy(alpha = 0.45f)
        isMarkedDelete -> CoralSurfaceTint.copy(alpha = 0.35f)
        else -> NavyCard
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StorageSourceBadge(
                            label = record.storageLocation.label,
                            sourceType = record.storageLocation.type
                        )
                        ReadOnlyStatusPill(isReadOnly = record.isReadOnly)
                    }
                    if (record.phones.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = record.phones.joinToString(" • ") { it.number },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onEditContact,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("edit_storage_${record.rawContactId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Edit contact",
                        tint = EmeraldBright,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onToggleDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("toggle_delete_${record.rawContactId}")
                ) {
                    Icon(
                        imageVector = if (isMarkedDelete) Icons.Filled.Delete else Icons.Filled.RadioButtonUnchecked,
                        contentDescription = if (isMarkedDelete) "Marked as Delete" else "Mark as Delete",
                        tint = if (isMarkedDelete) CoralDelete else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSaveOnlyThis,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .testTag("save_only_this_${record.rawContactId}"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isSavedOne) EmeraldPrimary else NavyBorder
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = EmeraldBright,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isSavedOne) "Saved (Others Delete)" else "Save Only This",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldBright
                    )
                }
                OutlinedButton(
                    onClick = onToggleDelete,
                    modifier = Modifier
                        .height(42.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isMarkedDelete) CoralDelete else NavyBorder
                    )
                ) {
                    Text(
                        text = if (isMarkedDelete) "Marked Delete" else "Set Delete",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isMarkedDelete) CoralDelete else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
