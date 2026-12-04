package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAddDisabled
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.PreferredKeepRule
import com.example.data.ScanFrequencyOption
import com.example.ui.MainUiState
import com.example.ui.components.CleanerCard
import com.example.ui.components.StatusBanner
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurfaceTint
import com.example.ui.theme.NavyBorder

@Composable
fun SettingsScreen(
    uiState: MainUiState,
    onToggleAutoClean: (Boolean) -> Unit,
    onToggleBackgroundMonitoring: (Boolean) -> Unit,
    onToggleAutoScanOnChange: (Boolean) -> Unit,
    onSelectFrequency: (Int) -> Unit,
    onSelectKeepRule: (PreferredKeepRule) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onAllowBackgroundUse: () -> Unit,
    onPickExcludedContact: () -> Unit,
    onRemoveExcludedContact: (Long) -> Unit,
    onNavigateToCredits: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Configure 10-minute background monitoring and cleanup rules",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!uiState.statusBannerMessage.isNullOrBlank()) {
                item {
                    StatusBanner(
                        message = uiState.statusBannerMessage,
                        isError = uiState.statusBannerIsError,
                        onDismiss = onDismissBanner
                    )
                }
            }

            // Automation Toggles
            item {
                CleanerCard {
                    Text(
                        text = "Automation & Monitoring",
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldBright
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsSwitchRow(
                        icon = Icons.Filled.CleaningServices,
                        title = "Automatic Cleaning",
                        subtitle = "Automatically merge unique fields and delete confirmed duplicates repeatedly",
                        checked = settings.autoCleanEnabled,
                        onCheckedChange = onToggleAutoClean,
                        testTag = "switch_auto_clean"
                    )
                    HorizontalDivider(color = NavyBorder, modifier = Modifier.padding(vertical = 8.dp))

                    SettingsSwitchRow(
                        icon = Icons.Filled.Schedule,
                        title = "Background Monitoring",
                        subtitle = "Runs scheduled WorkManager checks even when the app is closed",
                        checked = settings.backgroundMonitoringEnabled,
                        onCheckedChange = onToggleBackgroundMonitoring,
                        testTag = "switch_background_monitoring"
                    )
                    HorizontalDivider(color = NavyBorder, modifier = Modifier.padding(vertical = 8.dp))

                    SettingsSwitchRow(
                        icon = Icons.Filled.Sync,
                        title = "Scan Contacts Automatically",
                        subtitle = "Triggers cleanup whenever new contacts or duplicates are added",
                        checked = settings.autoScanOnChangeEnabled,
                        onCheckedChange = onToggleAutoScanOnChange,
                        testTag = "switch_auto_scan_change"
                    )
                }
            }

            // Background Permission & Battery Exemption
            item {
                CleanerCard(
                    borderColor = if (uiState.isIgnoringBatteryOptimizations) {
                        EmeraldPrimary.copy(alpha = 0.45f)
                    } else {
                        AmberWarning.copy(alpha = 0.45f)
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BatteryChargingFull,
                            contentDescription = "Background execution permission",
                            tint = if (uiState.isIgnoringBatteryOptimizations) EmeraldBright else AmberWarning
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Background Execution Permission",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (uiState.isIgnoringBatteryOptimizations) {
                                    "Unrestricted background battery access is granted for reliable 10-minute checks."
                                } else {
                                    "Battery optimization is currently active. Allow unrestricted background use for 10-minute cycles."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onAllowBackgroundUse,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_battery_permission_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (uiState.isIgnoringBatteryOptimizations) EmeraldSurfaceTint else AmberWarning,
                            contentColor = if (uiState.isIgnoringBatteryOptimizations) EmeraldBright else Color(0xFF1E1300)
                        )
                    ) {
                        Text(
                            text = if (uiState.isIgnoringBatteryOptimizations) {
                                "Background Use Allowed (Review)"
                            } else {
                                "Allow Background Use"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Scan Frequency
            item {
                CleanerCard {
                    Text(
                        text = "Scan Frequency",
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldBright
                    )
                    Text(
                        text = "Android battery savers or manufacturer task killers may defer background jobs if restricted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    ScanFrequencyOption.entries.forEach { option ->
                        val selected = settings.scanIntervalMinutes == option.minutes
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectFrequency(option.minutes) }
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                                .testTag("frequency_option_${option.minutes}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (selected) Icons.Filled.RadioButtonChecked else Icons.Filled.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (selected) EmeraldBright else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (selected) EmeraldBright else MaterialTheme.colorScheme.onBackground,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            // Preferred Storage to Keep
            item {
                CleanerCard {
                    Text(
                        text = "Preferred Contact to Save",
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldBright
                    )
                    Text(
                        text = "When background cleaning keeps one contact and deletes duplicates, prioritize:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    PreferredKeepRule.entries.forEach { rule ->
                        val selected = settings.preferredKeepRule == rule
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectKeepRule(rule) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (selected) Icons.Filled.RadioButtonChecked else Icons.Filled.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (selected) EmeraldBright else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = rule.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (selected) EmeraldBright else MaterialTheme.colorScheme.onBackground,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                                Text(
                                    text = rule.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Notifications
            item {
                CleanerCard {
                    Text(
                        text = "Notifications",
                        style = MaterialTheme.typography.titleMedium,
                        color = EmeraldBright
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingsSwitchRow(
                        icon = Icons.Filled.Notifications,
                        title = "Cleanup Alerts",
                        subtitle = "Show notification with how many duplicates were removed",
                        checked = settings.notificationsEnabled,
                        onCheckedChange = onToggleNotifications,
                        testTag = "switch_notifications"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenNotificationSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_notification_channel_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, NavyBorder)
                    ) {
                        Text("System Notification Settings")
                    }
                }
            }

            // Excluded Contacts (Opaque ID only — zero contact data saved)
            item {
                CleanerCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PersonAddDisabled,
                                contentDescription = "Excluded contacts",
                                tint = EmeraldBright
                            )
                            Column {
                                Text(
                                    text = "Excluded Contacts",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Protected from automatic scanning (ID only)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    if (uiState.excludedContacts.isEmpty()) {
                        Text(
                            text = "No excluded contacts. Any duplicate found will be cleaned repeatedly if it reappears.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            uiState.excludedContacts.forEach { excluded ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = excluded.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = excluded.storageLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveExcludedContact(excluded.contactId) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove exclusion"
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onPickExcludedContact,
                        enabled = uiState.hasContactsPermission,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pick_excluded_contact_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, NavyBorder)
                    ) {
                        Text("Pick Contact to Exclude")
                    }
                }
            }

            // Zero-Storage & Recovery Note
            item {
                CleanerCard(
                    containerColor = EmeraldSurfaceTint.copy(alpha = 0.28f),
                    borderColor = EmeraldPrimary.copy(alpha = 0.25f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PrivacyTip,
                            contentDescription = "Privacy & recovery notice",
                            tint = EmeraldBright
                        )
                        Column {
                            Text(
                                text = "Zero Contact Storage Policy",
                                style = MaterialTheme.typography.titleSmall,
                                color = EmeraldBright
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Deleted contacts are intentionally NOT saved inside this app. For Google-synced contacts, deleted entries may still be recoverable in Google Contacts Trash.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Credits & Developer Attribution
            item {
                CleanerCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = "Credits and Developer",
                            tint = EmeraldBright,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Credits & Developer",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Developed by Raj • v${com.example.BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onNavigateToCredits,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_credits_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f))
                    ) {
                        Text("View Credits Page", color = EmeraldBright, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (checked) EmeraldBright else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF022C22),
                checkedTrackColor = EmeraldPrimary,
                uncheckedBorderColor = NavyBorder
            )
        )
    }
}
