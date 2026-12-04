package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ScanFrequencyOption
import com.example.ui.MainUiState
import com.example.ui.components.BatteryExemptionCard
import com.example.ui.components.CleanOutcomeSummaryCard
import com.example.ui.components.CleanerCard
import com.example.ui.components.MetricStatCard
import com.example.ui.components.PermissionRequiredCard
import com.example.ui.components.ScanProgressBanner
import com.example.ui.components.StatusBanner
import com.example.ui.components.StorageSourceBadge
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurfaceTint
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCardElevated
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    uiState: MainUiState,
    onScanNow: () -> Unit,
    onGrantPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onAllowBackgroundUse: () -> Unit,
    onNavigateToDuplicates: () -> Unit,
    onOpenSyncSettings: () -> Unit,
    onOpenTelegram: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings
    val frequencyLabel = ScanFrequencyOption.fromMinutes(settings.scanIntervalMinutes).label
    val monitoringActive = uiState.hasContactsPermission && settings.backgroundMonitoringEnabled

    val pulseTransition = rememberInfiniteTransition(label = "radar_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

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
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto Contact Cleaner",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "On-device zero-retention protection",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (monitoringActive) EmeraldSurfaceTint else NavyCardElevated,
                        border = BorderStroke(
                            1.dp,
                            if (monitoringActive) EmeraldPrimary.copy(alpha = 0.5f) else NavyBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (monitoringActive) EmeraldBright else AmberWarning)
                            )
                            Text(
                                text = if (monitoringActive) "LIVE" else "PAUSED",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (monitoringActive) EmeraldBright else AmberWarning,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Status Banner
            if (!uiState.statusBannerMessage.isNullOrBlank()) {
                item {
                    StatusBanner(
                        message = uiState.statusBannerMessage,
                        isError = uiState.statusBannerIsError,
                        onDismiss = onDismissBanner
                    )
                }
            }

            // Permission Gate
            if (!uiState.hasContactsPermission) {
                item {
                    PermissionRequiredCard(
                        onGrantPermissions = onGrantPermissions,
                        onOpenSettings = onOpenAppSettings
                    )
                }
            }

            // Battery Optimization Banner for reliable 10m background monitoring
            if (uiState.hasContactsPermission &&
                settings.backgroundMonitoringEnabled &&
                !uiState.isIgnoringBatteryOptimizations
            ) {
                item {
                    BatteryExemptionCard(onAllowBackgroundUse = onAllowBackgroundUse)
                }
            }

            // Hero Background Monitor & Scan Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(DeepNavy, EmeraldDeep.copy(alpha = 0.45f), DeepNavy)
                            )
                        )
                        .padding(1.dp)
                ) {
                    CleanerCard(
                        containerColor = DeepNavy.copy(alpha = 0.92f),
                        borderColor = EmeraldPrimary.copy(alpha = 0.35f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .scale(if (monitoringActive) pulseScale else 1f)
                                    .clip(CircleShape)
                                    .background(
                                        if (monitoringActive) EmeraldSurfaceTint else NavyCardElevated
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Radar,
                                    contentDescription = "Background monitor status",
                                    tint = if (monitoringActive) EmeraldBright else AmberWarning,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        !uiState.hasContactsPermission -> "Monitoring Waiting for Permission"
                                        settings.backgroundMonitoringEnabled -> "Background Guard Active"
                                        else -> "Background Guard Paused"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = if (settings.backgroundMonitoringEnabled) {
                                        "$frequencyLabel • Auto-Clean ${if (settings.autoCleanEnabled) "ON" else "OFF"} • Zero contact data saved in app"
                                    } else {
                                        "Enable Background Monitoring in Settings for automatic duplicate checks."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (settings.backgroundMonitoringEnabled && settings.nextScheduledRunMs > System.currentTimeMillis()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            val minsRemaining = ((settings.nextScheduledRunMs - System.currentTimeMillis()) / 60_000L)
                                .coerceAtLeast(1L)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = EmeraldSurfaceTint.copy(alpha = 0.65f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Next scheduled background check",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmeraldBright
                                    )
                                    Text(
                                        text = "~${minsRemaining}m",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EmeraldBright,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        ScanProgressBanner(
                            isScanning = uiState.isScanning,
                            progress = uiState.scanProgress,
                            cleaningProgress = uiState.cleaningProgress
                        )
                        if (uiState.isScanning) {
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        // Large Scan Now CTA
                        Button(
                            onClick = onScanNow,
                            enabled = !uiState.isScanning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("scan_now_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimary,
                                contentColor = Color(0xFF022C22)
                            )
                        ) {
                            if (uiState.isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                    color = Color(0xFF022C22)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Scanning Contacts…",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.CleaningServices,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Scan Now",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Last Clean Summary ("Cleaned X out of Y • out of Z total contacts")
            val activeOutcome = uiState.lastCleanOutcome
            if (activeOutcome != null && (activeOutcome.cleanedCount > 0 || activeOutcome.lockedCount > 0)) {
                item {
                    CleanOutcomeSummaryCard(
                        cleanedCount = activeOutcome.cleanedCount,
                        targetCount = activeOutcome.targetCount,
                        totalContactsBefore = activeOutcome.totalContactsBefore,
                        remainingContacts = activeOutcome.remainingContacts,
                        lockedCount = activeOutcome.lockedCount,
                        actionLabel = activeOutcome.actionLabel,
                        failureReason = activeOutcome.failureReason,
                        lockedSources = activeOutcome.lockedSources,
                        onOpenSyncSettings = onOpenSyncSettings,
                        onOpenAppPermissions = onOpenAppSettings,
                        onOpenTelegram = onOpenTelegram
                    )
                }
            } else if (settings.lastRunRemovedCount > 0) {
                item {
                    CleanOutcomeSummaryCard(
                        cleanedCount = settings.lastRunRemovedCount,
                        targetCount = settings.lastRunTargetCount.coerceAtLeast(settings.lastRunRemovedCount),
                        totalContactsBefore = settings.lastRunTotalBefore,
                        remainingContacts = settings.lastRunRemainingAfter.takeIf { it > 0 } ?: settings.lastTotalContacts,
                        actionLabel = "duplicate entries",
                        onOpenSyncSettings = onOpenSyncSettings,
                        onOpenAppPermissions = onOpenAppSettings,
                        onOpenTelegram = onOpenTelegram
                    )
                }
            }

            // 2x2 Dashboard Metrics Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricStatCard(
                            title = "Total Contacts",
                            value = settings.lastTotalContacts.toString(),
                            subtitle = "${uiState.allRawContacts.size} raw entries",
                            icon = Icons.Filled.Contacts,
                            accentColor = CyanInfo,
                            modifier = Modifier.weight(1f)
                        )
                        MetricStatCard(
                            title = "Duplicates Detected",
                            value = settings.lastDuplicatesDetected.toString(),
                            subtitle = if (settings.lastDuplicatesDetected > 0) "Tap Review tab" else "Address book clean",
                            icon = Icons.Filled.ContentCopy,
                            accentColor = AmberWarning,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricStatCard(
                            title = "Duplicates Removed",
                            value = settings.totalDuplicatesRemoved.toString(),
                            subtitle = if (settings.lastRunRemovedCount > 0) {
                                "Last: ${settings.lastRunRemovedCount}/${settings.lastRunTargetCount.coerceAtLeast(settings.lastRunRemovedCount)} of ${settings.lastRunTotalBefore.takeIf { it > 0 } ?: settings.lastTotalContacts}"
                            } else {
                                "Cumulative total"
                            },
                            icon = Icons.Filled.AutoDelete,
                            accentColor = EmeraldBright,
                            modifier = Modifier.weight(1f)
                        )
                        MetricStatCard(
                            title = "Last Scan Time",
                            value = formatShortTime(settings.lastScanTimestampMs),
                            subtitle = formatShortDate(settings.lastScanTimestampMs),
                            icon = Icons.Filled.Schedule,
                            accentColor = EmeraldPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Where Contacts Are Saved (Storage Locations Card)
            item {
                CleanerCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Storage,
                                contentDescription = "Where contacts are saved",
                                tint = EmeraldBright,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Where Contacts Are Saved",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        if (uiState.allRawContacts.isNotEmpty()) {
                            TextButton(onClick = onNavigateToDuplicates) {
                                Text("Inspect", color = EmeraldBright)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    if (uiState.storageBreakdown.isEmpty()) {
                        Text(
                            text = if (uiState.hasContactsPermission) {
                                "Tap Scan Now to inspect which accounts and storage locations hold your contacts."
                            } else {
                                "Grant Contacts access to view Google, Device, SIM, and synced account counts."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            uiState.storageBreakdown.forEach { summary ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StorageSourceBadge(
                                        label = summary.label,
                                        sourceType = summary.sourceType,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = "${summary.count} contacts",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Privacy Guarantee Card
            item {
                CleanerCard(
                    containerColor = EmeraldSurfaceTint.copy(alpha = 0.35f),
                    borderColor = EmeraldPrimary.copy(alpha = 0.25f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Local privacy guarantee",
                            tint = EmeraldBright,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = "Zero Contact Retention & 100% Local",
                                style = MaterialTheme.typography.titleSmall,
                                color = EmeraldBright
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Contacts are processed strictly in device memory and never uploaded or stored inside this app. If a deleted duplicate reappears, it is automatically cleaned again.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatShortTime(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Never"
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestampMs))
}

private fun formatShortDate(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Tap Scan Now"
    return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestampMs))
}
