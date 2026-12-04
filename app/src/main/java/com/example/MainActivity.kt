package com.example

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.MainViewModel
import com.example.ui.screens.CreditsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DuplicatesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AutoContactCleanerTheme
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurfaceTint
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCardElevated
import com.example.ui.theme.ObsidianBlack
import kotlinx.serialization.Serializable

@Serializable
sealed interface AppRoute {
    @Serializable
    data object Dashboard : AppRoute

    @Serializable
    data object Duplicates : AppRoute

    @Serializable
    data object Settings : AppRoute

    @Serializable
    data object Credits : AppRoute
}

private data class NavItem(
    val route: AppRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AutoContactCleanerTheme {
                AutoContactCleanerRoot()
            }
        }
    }
}

@Composable
fun AutoContactCleanerRoot(
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    var showWelcomePopup by rememberSaveable { mutableStateOf(true) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshSystemState()
    }

    val excludeContactPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { uri ->
        if (uri != null) {
            viewModel.addExcludedContactByUri(uri)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSystemState()
    }

    val requestAllPermissions: () -> Unit = {
        val perms = buildList {
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.WRITE_CONTACTS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionLauncher.launch(perms)
    }

    val openAppSettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    val openSyncSettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_SYNC_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    val openTelegram: () -> Unit = {
        val pm = context.packageManager
        val launchIntent = pm.getLaunchIntentForPackage("org.telegram.messenger")
            ?: pm.getLaunchIntentForPackage("org.telegram.messenger.web")
            ?: pm.getLaunchIntentForPackage("org.thunderdog.challegram")
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(launchIntent) }
        } else {
            openSyncSettings()
        }
    }

    val openPhoneContact: (Long) -> Unit = { contactId ->
        val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    val openNotificationSettings: () -> Unit = {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)
    }

    val requestBatteryExemption: () -> Unit = {
        val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(directIntent)
        }.onFailure {
            val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    val navItems = listOf(
        NavItem(
            route = AppRoute.Dashboard,
            label = "Dashboard",
            selectedIcon = Icons.Filled.Dashboard,
            unselectedIcon = Icons.Outlined.Dashboard,
            testTag = "nav_dashboard"
        ),
        NavItem(
            route = AppRoute.Duplicates,
            label = "Duplicates",
            selectedIcon = Icons.Filled.ContentCopy,
            unselectedIcon = Icons.Outlined.ContentCopy,
            testTag = "nav_duplicates"
        ),
        NavItem(
            route = AppRoute.Settings,
            label = "Settings",
            selectedIcon = Icons.Filled.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            testTag = "nav_settings"
        )
    )

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isCreditsRoute = currentDestination?.hasRoute(AppRoute.Credits::class) == true
    val duplicateCount = uiState.duplicateGroups.sumOf { it.deleteRawIds.size }

    val navigateTo: (AppRoute) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail && !isCreditsRoute) {
                    NavigationBar(
                        containerColor = DeepNavy,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any {
                                it.hasRoute(item.route::class)
                            } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                modifier = Modifier.testTag(item.testTag),
                                icon = {
                                    if (item.route is AppRoute.Duplicates && duplicateCount > 0) {
                                        BadgedBox(
                                            badge = { Badge { Text(duplicateCount.toString()) } }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    }
                                },
                                label = { Text(item.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = EmeraldBright,
                                    selectedTextColor = EmeraldBright,
                                    indicatorColor = EmeraldSurfaceTint,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && !isCreditsRoute) {
                    NavigationRail(containerColor = DeepNavy) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any {
                                it.hasRoute(item.route::class)
                            } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                modifier = Modifier.testTag(item.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = EmeraldBright,
                                    selectedTextColor = EmeraldBright,
                                    indicatorColor = EmeraldSurfaceTint
                                )
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppRoute.Dashboard,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<AppRoute.Dashboard> {
                        DashboardScreen(
                            uiState = uiState,
                            onScanNow = viewModel::scanNow,
                            onGrantPermissions = requestAllPermissions,
                            onOpenAppSettings = openAppSettings,
                            onAllowBackgroundUse = requestBatteryExemption,
                            onNavigateToDuplicates = { navigateTo(AppRoute.Duplicates) },
                            onOpenSyncSettings = openSyncSettings,
                            onOpenTelegram = openTelegram,
                            onDismissBanner = viewModel::dismissBanner
                        )
                    }
                    composable<AppRoute.Duplicates> {
                        DuplicatesScreen(
                            uiState = uiState,
                            onRefreshScan = viewModel::refreshContactsSnapshot,
                            onSelectKeepInGroup = viewModel::selectKeepInGroup,
                            onApplyKeepRule = viewModel::applyKeepRuleToAllGroups,
                            onCleanReviewedDuplicates = viewModel::cleanReviewedDuplicates,
                            onToggleManualDelete = viewModel::toggleManualDelete,
                            onSelectAllExceptOneToSave = viewModel::selectAllExceptOneToSave,
                            onSelectAllVisibleForDelete = viewModel::selectAllVisibleForDelete,
                            onDeselectVisibleFromDelete = viewModel::deselectVisibleFromDelete,
                            onClearManualSelection = viewModel::clearManualSelection,
                            onDeleteManuallyMarked = viewModel::deleteManuallyMarkedContacts,
                            onSaveEditedContact = viewModel::saveEditedContact,
                            onOpenPhoneContact = openPhoneContact,
                            onOpenSyncSettings = openSyncSettings,
                            onOpenTelegram = openTelegram,
                            onGrantPermissions = requestAllPermissions,
                            onOpenAppSettings = openAppSettings,
                            onDismissBanner = viewModel::dismissBanner
                        )
                    }
                    composable<AppRoute.Settings> {
                        SettingsScreen(
                            uiState = uiState,
                            onToggleAutoClean = viewModel::setAutoCleanEnabled,
                            onToggleBackgroundMonitoring = viewModel::setBackgroundMonitoringEnabled,
                            onToggleAutoScanOnChange = viewModel::setAutoScanOnChangeEnabled,
                            onSelectFrequency = viewModel::setScanIntervalMinutes,
                            onSelectKeepRule = viewModel::setPreferredKeepRule,
                            onToggleNotifications = viewModel::setNotificationsEnabled,
                            onOpenNotificationSettings = openNotificationSettings,
                            onAllowBackgroundUse = requestBatteryExemption,
                            onPickExcludedContact = { excludeContactPicker.launch(null) },
                            onRemoveExcludedContact = viewModel::removeExcludedContactId,
                            onNavigateToCredits = { navController.navigate(AppRoute.Credits) },
                            onDismissBanner = viewModel::dismissBanner
                        )
                    }
                    composable<AppRoute.Credits> {
                        CreditsScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    if (showWelcomePopup) {
        WelcomeAttributionDialog(
            onDismiss = { showWelcomePopup = false },
            onViewCredits = {
                showWelcomePopup = false
                navController.navigate(AppRoute.Credits) {
                    launchSingleTop = true
                }
            }
        )
    }
}

@Composable
private fun WelcomeAttributionDialog(
    onDismiss: () -> Unit,
    onViewCredits: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("welcome_attribution_dialog"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = NavyCardElevated),
            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(EmeraldSurfaceTint),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Verified,
                        contentDescription = "Developed by Raj",
                        tint = EmeraldBright,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = EmeraldSurfaceTint,
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "${stringResource(R.string.app_name)} • v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldBright,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.welcome_popup_message),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onViewCredits,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("welcome_view_credits_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, NavyBorder)
                    ) {
                        Text("View Credits")
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("welcome_continue_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = Color(0xFF022C22)
                        )
                    ) {
                        Text("Continue", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
