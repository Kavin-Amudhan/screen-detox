package com.bepresent.local.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    APPS("apps", "Apps", Icons.Rounded.GridView, Icons.Outlined.GridView),
    STATS("stats", "Stats", Icons.Rounded.BarChart, Icons.Outlined.BarChart)
}

private const val ROUTE_SETTINGS = "settings"

@Composable
fun AppNavigation(
    viewModel: MainViewModel,
    uiState: MainUiState
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val showDock = currentRoute != ROUTE_SETTINGS

    fun navigateToTab(destination: AppDestination) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openSettings() {
        navController.navigate(ROUTE_SETTINGS) {
            launchSingleTop = true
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        NavHost(
            navController = navController,
            startDestination = AppDestination.HOME.route,
            modifier = Modifier.fillMaxSize()
        ) {
            composable(AppDestination.HOME.route) {
                HomeScreen(
                    uiState = uiState,
                    onUpsertMonitoredApp = { viewModel.upsertMonitoredApp(it) },
                    onRemoveMonitoredApp = { viewModel.removeMonitoredApp(it) },
                    onOpenApps = { navigateToTab(AppDestination.APPS) },
                    onOpenSettings = { openSettings() }
                )
            }

            composable(AppDestination.APPS.route) {
                ShieldScreen(
                    uiState = uiState,
                    onUpsertMonitoredApp = { viewModel.upsertMonitoredApp(it) },
                    onRemoveMonitoredApp = { viewModel.removeMonitoredApp(it) }
                )
            }

            composable(AppDestination.STATS.route) {
                InsightsScreen(
                    uiState = uiState,
                    onOpenSettings = { openSettings() }
                )
            }

            composable(ROUTE_SETTINGS) {
                SettingsScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onUpdateDailyGoal = { viewModel.updateDailyGoal(it) },
                    onUpdateThemeMode = { viewModel.updateThemeMode(it) },
                    onUpdatePauseBreathing = { cycles, cycleSeconds ->
                        viewModel.updatePauseBreathing(cycles, cycleSeconds)
                    },
                    onRefreshPermissions = { viewModel.refreshPermissionsAndEnsureGuard() }
                )
            }
        }

        if (showDock) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(104.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                                MaterialTheme.colorScheme.background
                            )
                        )
                    )
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = if (showDock) 86.dp else 20.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(14.dp),
                containerColor = if (isDark) OledColors.ElevatedSurface else Color(0xFF121417),
                contentColor = if (isDark) OledColors.TextPrimary else Color(0xFFF6F5F0)
            )
        }

        if (showDock) {
            FloatingBottomDock(
                currentRoute = currentRoute,
                isDark = isDark,
                onSelect = { navigateToTab(it) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 36.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun FloatingBottomDock(
    currentRoute: String?,
    isDark: Boolean,
    onSelect: (AppDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val dockSurface = if (isDark) OledColors.ElevatedSurface else Color.White
    val hairline = if (isDark) OledColors.BorderSubtle else OledColors.HairlineLight
    val activePillBg = if (isDark) Color(0x16FFFFFF) else Color(0x0D000000)
    val activeInk = MaterialTheme.colorScheme.onSurface
    val inactiveInk = if (isDark) OledColors.TextTertiary else Color(0xFF8B909B)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(62.dp),
        shape = CircleShape,
        color = dockSurface,
        border = BorderStroke(0.5.dp, hairline),
        tonalElevation = 0.dp,
        shadowElevation = if (isDark) 0.dp else 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AppDestination.entries.forEach { destination ->
                val selected = currentRoute == destination.route
                val tint by animateColorAsState(
                    targetValue = if (selected) activeInk else inactiveInk,
                    animationSpec = tween(durationMillis = 180),
                    label = "dockTint_${destination.route}"
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) activePillBg else Color.Transparent,
                    animationSpec = tween(durationMillis = 180),
                    label = "dockPill_${destination.route}"
                )
                val interactionSource = remember { MutableInteractionSource() }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(pillColor)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onSelect(destination) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                            contentDescription = destination.label,
                            tint = tint,
                            modifier = Modifier.size(21.dp)
                        )
                        Text(
                            text = destination.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.2.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = tint,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
