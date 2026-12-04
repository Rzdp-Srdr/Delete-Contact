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
    cleaningProgress: com.example.data.CleaningProgress? = null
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
                val rightBadge = if (cleaningProgress != null && cleaningProgress.targetCount > 0) {
                    "${cleaningProgress.cleanedCount} / ${cleaningProgress.targetCount} • ${(animatedProgress * 100).toInt()}%"
                } else {
                    "${(animatedProgress * 100).toInt()}%"
                }
                Text(
                    text = rightBadge,
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldBright
                )
            }
            if (cleaningProgress != null && cleaningProgress.totalContacts > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Out of ${cleaningProgress.totalContacts} total contacts on device",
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
    actionLabel: String = "duplicate entries",
    modifier: Modifier = Modifier
) {
    if (cleanedCount <= 0) return
    val safeTarget = targetCount.coerceAtLeast(cleanedCount).coerceAtLeast(1)
    val ratio = (cleanedCount.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f)

    CleanerCard(
        modifier = modifier.testTag("clean_outcome_summary_card"),
        containerColor = EmeraldSurfaceTint.copy(alpha = 0.55f),
        borderColor = EmeraldPrimary.copy(alpha = 0.45f)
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
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Cleanup breakdown",
                    tint = EmeraldBright,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Cleaned $cleanedCount out of $safeTarget $actionLabel",
                    style = MaterialTheme.typography.titleSmall,
                    color = EmeraldBright,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "${(ratio * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = EmeraldBright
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
            color = EmeraldBright,
            trackColor = NavyBorder
        )
    }
}
