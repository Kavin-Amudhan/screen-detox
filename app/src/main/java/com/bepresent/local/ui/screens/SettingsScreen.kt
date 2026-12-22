package com.bepresent.local.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bepresent.local.data.prefs.ThemeMode
import com.bepresent.local.ui.components.SectionCard
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import com.bepresent.local.viewmodel.MainUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onUpdateDailyGoal: (Int) -> Unit,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onUpdatePauseBreathing: (cycles: Int, cycleSeconds: Int) -> Unit,
    onRefreshPermissions: () -> Unit
) {
    val context = LocalContext.current
    val settings = uiState.settings
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hairline = if (isDark) OledColors.BorderSubtle else OledColors.HairlineLight
    val sageColor = if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)

    val totalPauseSeconds = settings.pauseBreathCycles.toLong() * settings.pauseCycleSeconds.toLong()
    val goalPresets = listOf(90, 120, 150, 180, 240)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Clean Top Bar with Back Arrow + Settings
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // Card 1 — Protection
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKicker("PROTECTION")

                SectionCard {
                    PermissionStatusRow(
                        title = "See app usage",
                        subtitle = "Required to detect guarded apps",
                        isGranted = uiState.hasUsageAccess,
                        onClick = {
                            openUsageAccessSettings(context)
                            onRefreshPermissions()
                        }
                    )
                    EditorialHairline(modifier = Modifier.padding(vertical = 13.dp))

                    PermissionStatusRow(
                        title = "Show breathing screen",
                        subtitle = "Required to pause before opening",
                        isGranted = uiState.hasOverlayPermission,
                        onClick = {
                            openOverlaySettings(context)
                            onRefreshPermissions()
                        }
                    )
                    EditorialHairline(modifier = Modifier.padding(vertical = 13.dp))

                    PermissionStatusRow(
                        title = "Run smoothly in background",
                        subtitle = "Prevents battery sleep on Samsung",
                        isGranted = uiState.isBatteryOptimizationIgnored,
                        isOptional = true,
                        onClick = {
                            openBatteryOptimizationSettings(context)
                            onRefreshPermissions()
                        }
                    )

                    EditorialHairline(modifier = Modifier.padding(vertical = 13.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = sageColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Banking & payment apps (like GPay) are always skipped.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Card 2 — Breathing Wait
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKicker("BREATHING WAIT")

                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Before opening a guarded app",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${settings.pauseBreathCycles} breaths × ${settings.pauseCycleSeconds}s = ${formatTotalPauseSeconds(totalPauseSeconds)} total",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = sageColor
                        )
                    }

                    EditorialHairline(modifier = Modifier.padding(vertical = 14.dp))

                    // Breaths Stepper (>= 1, uncapped)
                    StepperSettingRow(
                        title = "Breaths",
                        valueText = "${settings.pauseBreathCycles}",
                        canDecrease = settings.pauseBreathCycles > 1,
                        onDecreaseByFive = {
                            onUpdatePauseBreathing(
                                (settings.pauseBreathCycles - 5).coerceAtLeast(1),
                                settings.pauseCycleSeconds
                            )
                        },
                        onDecrease = {
                            onUpdatePauseBreathing(
                                (settings.pauseBreathCycles - 1).coerceAtLeast(1),
                                settings.pauseCycleSeconds
                            )
                        },
                        onIncrease = {
                            onUpdatePauseBreathing(
                                settings.pauseBreathCycles + 1,
                                settings.pauseCycleSeconds
                            )
                        },
                        onIncreaseByFive = {
                            onUpdatePauseBreathing(
                                settings.pauseBreathCycles + 5,
                                settings.pauseCycleSeconds
                            )
                        }
                    )

                    EditorialHairline(modifier = Modifier.padding(vertical = 14.dp))

                    // Seconds per breath Stepper (>= 2, uncapped)
                    StepperSettingRow(
                        title = "Seconds per breath",
                        valueText = "${settings.pauseCycleSeconds}s",
                        canDecrease = settings.pauseCycleSeconds > 2,
                        onDecreaseByFive = {
                            onUpdatePauseBreathing(
                                settings.pauseBreathCycles,
                                (settings.pauseCycleSeconds - 5).coerceAtLeast(2)
                            )
                        },
                        onDecrease = {
                            onUpdatePauseBreathing(
                                settings.pauseBreathCycles,
                                (settings.pauseCycleSeconds - 1).coerceAtLeast(2)
                            )
                        },
                        onIncrease = {
                            onUpdatePauseBreathing(
                                settings.pauseBreathCycles,
                                settings.pauseCycleSeconds + 1
                            )
                        },
                        onIncreaseByFive = {
                            onUpdatePauseBreathing(
                                settings.pauseBreathCycles,
                                settings.pauseCycleSeconds + 5
                            )
                        }
                    )
                }
            }
        }

        // Card 3 — Daily Screen Goal
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKicker("DAILY SCREEN GOAL")

                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Target screen time",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = formatMinutes(settings.dailyGoalMinutes),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        goalPresets.forEach { preset ->
                            EditorialChoicePill(
                                text = formatMinutes(preset),
                                selected = settings.dailyGoalMinutes == preset,
                                onClick = { onUpdateDailyGoal(preset) }
                            )
                        }
                    }
                }
            }
        }

        // Card 4 — Appearance
        item {
            val currentTheme = settings.resolvedThemeMode()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKicker("APPEARANCE")

                Surface(
                    shape = CircleShape,
                    color = if (isDark) OledColors.CardSurface else Color(0xFFEBEAE3),
                    border = BorderStroke(0.5.dp, hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val options = listOf(
                            ThemeMode.OLED_DARK to "Dark",
                            ThemeMode.LIGHT to "Light",
                            ThemeMode.SYSTEM to "Auto"
                        )
                        options.forEach { (mode, title) ->
                            val selected = currentTheme == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            selected && isDark -> OledColors.IvoryButton
                                            selected -> Color.White
                                            else -> Color.Transparent
                                        }
                                    )
                                    .clickable { onUpdateThemeMode(mode) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = when {
                                        selected && isDark -> OledColors.IvoryOnButton
                                        selected -> Color(0xFF121417)
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepperSettingRow(
    title: String,
    valueText: String,
    canDecrease: Boolean,
    onDecreaseByFive: () -> Unit,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onIncreaseByFive: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StepperTextPill(
                label = "−5",
                enabled = canDecrease,
                onClick = onDecreaseByFive
            )
            StepperCircleButton(
                icon = Icons.Rounded.Remove,
                contentDescription = "Decrease $title",
                enabled = canDecrease,
                onClick = onDecrease
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleLarge.tabular(),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(min = 44.dp)
            )
            StepperCircleButton(
                icon = Icons.Rounded.Add,
                contentDescription = "Increase $title",
                enabled = true,
                onClick = onIncrease
            )
            StepperTextPill(
                label = "+5",
                enabled = true,
                onClick = onIncreaseByFive
            )
        }
    }
}

@Composable
private fun StepperTextPill(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 42.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            }
        )
    }
}

private fun formatTotalPauseSeconds(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hours = safe / 3600L
    val mins = (safe % 3600L) / 60L
    val secs = safe % 60L
    return when {
        hours > 0L -> "${hours}h ${mins}m ${secs}s"
        mins > 0L -> "${mins}m ${secs}s"
        else -> "${secs}s"
    }
}

@Composable
private fun StepperCircleButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            },
            modifier = Modifier.size(17.dp)
        )
    }
}

internal fun openUsageAccessSettings(context: Context) {
    val specific = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallback = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(specific) }
        .onFailure { runCatching { context.startActivity(fallback) } }
}

internal fun openOverlaySettings(context: Context) {
    val specific = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallback = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(specific) }
        .onFailure { runCatching { context.startActivity(fallback) } }
}

internal fun openBatteryOptimizationSettings(context: Context) {
    val direct = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val appDetails = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(direct) }
        .onFailure {
            runCatching { context.startActivity(fallback) }
                .onFailure { runCatching { context.startActivity(appDetails) } }
        }
}
