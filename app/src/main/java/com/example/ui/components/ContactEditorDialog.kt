package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ContactEditDraft
import com.example.data.RawContactRecord
import com.example.ui.theme.AmberSurfaceTint
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralDelete
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyCardElevated

@Composable
fun ContactEditorDialog(
    record: RawContactRecord,
    onDismiss: () -> Unit,
    onSave: (ContactEditDraft) -> Unit,
    onOpenInPhone: (Long) -> Unit
) {
    var displayName by remember(record.rawContactId) {
        mutableStateOf(record.displayName)
    }
    val phones = remember(record.rawContactId) {
        mutableStateListOf<String>().apply {
            val initial = record.phones.map { it.number }
            if (initial.isEmpty()) add("") else addAll(initial)
        }
    }
    val emails = remember(record.rawContactId) {
        mutableStateListOf<String>().apply {
            val initial = record.emails.map { it.address }
            if (initial.isEmpty()) add("") else addAll(initial)
        }
    }
    var organization by remember(record.rawContactId) {
        mutableStateOf(record.organization.orEmpty())
    }
    var notes by remember(record.rawContactId) {
        mutableStateOf(record.notes.joinToString("\n"))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCardElevated,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Edit Contact",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StorageSourceBadge(
                        label = record.storageLocation.label,
                        sourceType = record.storageLocation.type
                    )
                    ReadOnlyStatusPill(isReadOnly = record.isReadOnly)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (record.isReadOnly) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AmberSurfaceTint,
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "This synced contact is marked OS read-only by Android. Saving may be blocked by the sync app — you can also open it in your Phone app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberWarning,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = editorFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_name_input")
                )

                Text(
                    text = "Phone Numbers",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldBright
                )
                phones.forEachIndexed { index, value ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = value,
                            onValueChange = { phones[index] = it },
                            label = { Text("Phone ${index + 1}") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = editorFieldColors(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_phone_input_$index")
                        )
                        if (phones.size > 1) {
                            IconButton(
                                onClick = { phones.removeAt(index) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove phone",
                                    tint = CoralDelete
                                )
                            }
                        }
                    }
                }
                TextButton(
                    onClick = { phones.add("") },
                    modifier = Modifier.testTag("editor_add_phone_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = EmeraldBright,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Phone Number", color = EmeraldBright)
                }

                Text(
                    text = "Email Addresses",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldBright
                )
                emails.forEachIndexed { index, value ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = value,
                            onValueChange = { emails[index] = it },
                            label = { Text("Email ${index + 1}") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = editorFieldColors(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_email_input_$index")
                        )
                        if (emails.size > 1) {
                            IconButton(
                                onClick = { emails.removeAt(index) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove email",
                                    tint = CoralDelete
                                )
                            }
                        }
                    }
                }
                TextButton(
                    onClick = { emails.add("") },
                    modifier = Modifier.testTag("editor_add_email_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = EmeraldBright,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Email", color = EmeraldBright)
                }

                OutlinedTextField(
                    value = organization,
                    onValueChange = { organization = it },
                    label = { Text("Company / Organization") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = editorFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_org_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    colors = editorFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_notes_input")
                )

                OutlinedButton(
                    onClick = { onOpenInPhone(record.contactId) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("editor_open_in_phone_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, NavyBorder)
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open in Phone Contacts")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        ContactEditDraft(
                            rawContactId = record.rawContactId,
                            displayName = displayName,
                            phones = phones.toList(),
                            emails = emails.toList(),
                            organization = organization,
                            notes = notes
                        )
                    )
                },
                modifier = Modifier.testTag("save_contact_edits_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = Color(0xFF022C22)
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.Save,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save to Phone", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun editorFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = EmeraldPrimary,
    unfocusedBorderColor = NavyBorder,
    focusedContainerColor = NavyCard,
    unfocusedContainerColor = NavyCard
)
