package com.bepresent.local.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.bepresent.local.ui.screens.HomeScreen
import com.bepresent.local.ui.screens.InsightsScreen
import com.bepresent.local.ui.screens.SettingsScreen
import com.bepresent.local.ui.screens.ShieldScreen
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.viewmodel.MainUiState
import com.bepresent.local.viewmodel.MainViewModel

enum class AppDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    SHIELD("shield", "Shield", Icons.Rounded.Shield, Icons.Outlined.Shield),
    INSIGHTS("insights", "Insights", Icons.Rounded.Insights, Icons.Outlined.Insights),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
}

@Composable
fun AppNavigation(
    viewModel: MainViewModel,
    uiState: MainUiState,
    openFocusSheetSignal: Int,
    onFocusSheetSignalConsumed: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingOpenFocusSheet by remember { mutableStateOf(false) }

    fun navigateToTab(destination: AppDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(openFocusSheetSignal) {
        if (openFocusSheetSignal > 0) {
            pendingOpenFocusSheet = true
            onFocusSheetSignalConsumed()
            if (currentRoute != AppDestination.HOME.route) {
                navigateToTab(AppDestination.HOME)
            }
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val message = uiState.statusMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    AppDestination.entries.forEach { destination ->
                        val selected = currentRoute == destination.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateToTab(destination) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                    contentDescription = destination.label
                                )
                            },
                            label = {
                                Text(
                                    text = destination.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = OledColors.AuraCyan,
                                selectedTextColor = OledColors.AuraCyan,
                                indicatorColor = OledColors.AuraCyan.copy(alpha = 0.14f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppDestination.HOME.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(AppDestination.HOME.route) {
                HomeScreen(
                    uiState = uiState,
                    openFocusSheetImmediately = pendingOpenFocusSheet,
                    onOpenFocusSheetHandled = { pendingOpenFocusSheet = false },
                    onStartFocusSession = { label, durationMinutes, strictMode, targets ->
                        viewModel.startFocusSession(label, durationMinutes, strictMode, targets)
                    },
                    onCancelNormalFocus = { viewModel.cancelNormalFocusSession() },
                    onRefreshAll = { viewModel.refreshAll() },
                    onOpenSettings = { navigateToTab(AppDestination.SETTINGS) },
                    onOpenShield = { navigateToTab(AppDestination.SHIELD) }
                )
            }

            composable(AppDestination.SHIELD.route) {
                ShieldScreen(
                    uiState = uiState,
                    onToggleMihonQuickBlock = { viewModel.toggleMihonQuickBlock(it) },
                    onToggleReelsBlocker = { viewModel.toggleReelsBlocker(it) },
                    onToggleShortsBlocker = { viewModel.toggleShortsBlocker(it) },
                    onUpsertMonitoredApp = { viewModel.upsertMonitoredApp(it) },
                    onRemoveMonitoredApp = { viewModel.removeMonitoredApp(it) },
                    onUpsertSchedule = { viewModel.upsertSchedule(it) },
                    onToggleSchedule = { schedule, enabled -> viewModel.toggleSchedule(schedule, enabled) },
                    onDeleteSchedule = { viewModel.deleteSchedule(it) }
                )
            }

            composable(AppDestination.INSIGHTS.route) {
                InsightsScreen(
                    uiState = uiState,
                    onOpenSettings = { navigateToTab(AppDestination.SETTINGS) }
                )
            }

            composable(AppDestination.SETTINGS.route) {
                SettingsScreen(
                    uiState = uiState,
                    onUpdateDailyGoal = { viewModel.updateDailyGoal(it) },
                    onUpdateBaselineMinutes = { viewModel.updateBaselineMinutes(it) },
                    onUpdateThemeMode = { viewModel.updateThemeMode(it) },
                    onUpdateEveningRecap = { enabled, hour, minute ->
                        viewModel.updateEveningRecap(enabled, hour, minute)
                    },
                    onUpdateNormalUnlockDelay = { viewModel.updateNormalUnlockDelay(it) },
                    onUpdatePauseDuration = { viewModel.updatePauseDuration(it) },
                    onRefreshPermissions = { viewModel.refreshPermissions() },
                    onExportBackupJson = { viewModel.exportBackupJson() },
                    onImportBackupJson = { viewModel.importBackupJson(it) }
                )
            }
        }
    }
}
