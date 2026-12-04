package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CleaningProgress
import com.example.data.StorageSourceType
import com.example.ui.theme.AmberSurfaceTint
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralDelete
import com.example.ui.theme.CoralSurfaceTint
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.CyanSurfaceTint
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurfaceTint
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyCardElevated

@Composable
fun CleanerCard(
    modifier: Modifier = Modifier,
    containerColor: Color = NavyCard,
    borderColor: Color = NavyBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            content = content
        )
    }
}

@Composable
fun StorageSourceBadge(
    label: String,
    sourceType: StorageSourceType,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon) = when (sourceType) {
        StorageSourceType.GOOGLE -> Triple(CyanSurfaceTint, CyanInfo, Icons.Filled.CloudDone)
        StorageSourceType.DEVICE -> Triple(EmeraldSurfaceTint, EmeraldBright, Icons.Filled.PhoneAndroid)
        StorageSourceType.SIM -> Triple(AmberSurfaceTint, AmberWarning, Icons.Filled.SimCard)
        StorageSourceType.WHATSAPP -> Triple(EmeraldSurfaceTint, EmeraldPrimary, Icons.Filled.Sync)
        StorageSourceType.TELEGRAM -> Triple(CyanSurfaceTint, CyanInfo, Icons.Filled.Sync)
        StorageSourceType.OTHER -> Triple(NavyCardElevated, MaterialTheme.colorScheme.onSurfaceVariant, Icons.Filled.AccountCircle)
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ReadOnlyStatusPill(
    isReadOnly: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (isReadOnly) AmberSurfaceTint else EmeraldSurfaceTint.copy(alpha = 0.7f)
    val fg = if (isReadOnly) AmberWarning else EmeraldBright
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isReadOnly) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(11.dp)
                )
            }
            Text(
                text = if (isReadOnly) "OS Read-Only" else "Editable",
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
fun MetricStatCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    CleanerCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor.copy(alpha = 0.9f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PermissionRequiredCard(
    onGrantPermissions: () -> Unit,
    onOpenSettings: () -> Unit
) {
    CleanerCard(
        containerColor = NavyCardElevated,
        borderColor = AmberWarning.copy(alpha = 0.45f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(AmberSurfaceTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Permissions required",
                    tint = AmberWarning
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Contacts Permission Needed",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "100% on-device processing. Zero internet access.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldBright
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Grant Contacts permission so Auto Contact Cleaner can read storage accounts, merge unique numbers, and remove duplicates locally. No contact data is ever uploaded or saved inside the app.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onGrantPermissions,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("grant_permissions_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text("Grant Access", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("open_app_settings_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, NavyBorder)
            ) {
                Text("Settings")
            }
        }
    }
}

@Composable
fun BatteryExemptionCard(
    onAllowBackgroundUse: () -> Unit
) {
    CleanerCard(
        containerColor = AmberSurfaceTint.copy(alpha = 0.45f),
        borderColor = AmberWarning.copy(alpha = 0.4f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.BatteryAlert,
                contentDescription = "Background battery optimization",
                tint = AmberWarning,
                modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Allow Unrestricted Background Use",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Required for reliable 10-minute background duplicate checks when the app is closed. Device OEM battery savers may still restrict background work if disabled.",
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
                .testTag("allow_background_use_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AmberWarning,
                contentColor = Color(0xFF1E1300)
            )
        ) {
            Text("Allow Background Use", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun StatusBanner(
    message: String?,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(visible = !message.isNullOrBlank()) {
        if (!message.isNullOrBlank()) {
            val bg = if (isError) CoralSurfaceTint else EmeraldSurfaceTint
            val accent = if (isError) CoralDelete else EmeraldBright
            val icon = if (isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = bg,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) {
                        Text("OK", color = accent)
                    }
                }
            }
        }
    }
}

@Composable
fun ScanProgressBanner(
    isScanning: Boolean,
    progress: Float,
    cleaningProgress: CleaningProgress? = null
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 250),
        label = "scan_progress"
    )
    AnimatedVisibility(visible = isScanning) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(EmeraldSurfaceTint, NavyCardElevated)
                    )
                )
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = cleaningProgress?.phaseLabel ?: "Scanning Contacts Provider…",
                    style = MaterialTheme.typography.titleSmall,
                    color = EmeraldBright,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                val pct = (animatedProgress * 100).toInt()
                val rightBadge = if (cleaningProgress != null && cleaningProgress.targetCount > 0) {
                    "${cleaningProgress.processedCount} / ${cleaningProgress.targetCount} • $pct%"
                } else {
                    "$pct%"
                }
                Text(
                    text = rightBadge,
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldBright,
                    fontWeight = FontWeight.Bold
                )
            }
            if (cleaningProgress != null && (cleaningProgress.totalContacts > 0 || cleaningProgress.lockedCount > 0)) {
                Spacer(modifier = Modifier.height(4.dp))
                val detailLine = buildString {
                    if (cleaningProgress.totalContacts > 0) {
                        append("Out of ${cleaningProgress.totalContacts} total contacts on device")
                    }
                    if (cleaningProgress.lockedCount > 0) {
                        if (isNotEmpty()) append(" • ")
                        append("${cleaningProgress.lockedCount} OS-locked")
                    }
                }
                Text(
                    text = detailLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = EmeraldPrimary,
                trackColor = NavyBorder
            )
        }
    }
}

@Composable
fun CleanOutcomeSummaryCard(
    cleanedCount: Int,
    targetCount: Int,
    totalContactsBefore: Int,
    remainingContacts: Int,
    lockedCount: Int = 0,
    actionLabel: String = "duplicate entries",
    failureReason: String? = null,
    lockedSources: List<StorageSourceType> = emptyList(),
    onOpenSyncSettings: (() -> Unit)? = null,
    onOpenAppPermissions: (() -> Unit)? = null,
    onOpenTelegram: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (cleanedCount <= 0 && lockedCount <= 0) return
    val safeTarget = targetCount.coerceAtLeast(cleanedCount + lockedCount).coerceAtLeast(1)
    val ratio = (cleanedCount.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f)
    val allLocked = cleanedCount == 0 && lockedCount > 0
    val accent = if (allLocked) AmberWarning else EmeraldBright
    val tint = if (allLocked) AmberSurfaceTint.copy(alpha = 0.55f) else EmeraldSurfaceTint.copy(alpha = 0.55f)
    val border = if (allLocked) AmberWarning.copy(alpha = 0.45f) else EmeraldPrimary.copy(alpha = 0.45f)

    CleanerCard(
        modifier = modifier.testTag("clean_outcome_summary_card"),
        containerColor = tint,
        borderColor = border
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (allLocked) Icons.Filled.WarningAmber else Icons.Filled.CheckCircle,
                    contentDescription = "Cleanup breakdown",
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Cleaned $cleanedCount out of $safeTarget $actionLabel",
                    style = MaterialTheme.typography.titleSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "${(ratio * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
        if (totalContactsBefore > 0) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Out of $totalContactsBefore total contacts • $remainingContacts remaining",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = accent,
            trackColor = NavyBorder
        )
        if (lockedCount > 0) {
            Spacer(modifier = Modifier.height(10.dp))
            val sourceLabel = if (lockedSources.isNotEmpty()) {
                lockedSources.joinToString(", ") { it.displayName }
            } else {
                "synced accounts (e.g. Telegram/WhatsApp)"
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AmberSurfaceTint.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "$lockedCount entries from $sourceLabel were blocked by Android OS as read-only. In Telegram, disable Settings → Privacy & Security → Sync Contacts → Delete Synced Contacts; or on Xiaomi/Vivo/Oppo check App Permissions → Modify & Delete Contacts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberWarning
                    )
                    if (!failureReason.isNullOrBlank()) {
                        Text(
                            text = "OS detail: $failureReason",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (StorageSourceType.TELEGRAM in lockedSources && onOpenTelegram != null) {
                        OutlinedButton(
                            onClick = onOpenTelegram,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .testTag("open_telegram_button"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = "Open Telegram (Disable Sync Contacts)",
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberWarning
                            )
                        }
                    }
                    if (onOpenSyncSettings != null || onOpenAppPermissions != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onOpenSyncSettings != null) {
                                OutlinedButton(
                                    onClick = onOpenSyncSettings,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .testTag("open_sync_settings_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f))
                                ) {
                                    Text(
                                        text = "Sync Settings",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AmberWarning
                                    )
                                }
                            }
                            if (onOpenAppPermissions != null) {
                                OutlinedButton(
                                    onClick = onOpenAppPermissions,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .testTag("open_permissions_shortcut_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f))
                                ) {
                                    Text(
                                        text = "App Permissions",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AmberWarning
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
