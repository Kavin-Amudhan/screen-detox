package com.bepresent.local.ui.screens

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bepresent.local.data.prefs.ThemeMode
import com.bepresent.local.service.StrictDeviceAdminReceiver
import com.bepresent.local.ui.components.SectionCard
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import com.bepresent.local.viewmodel.MainUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: MainUiState,
    onUpdateDailyGoal: (Int) -> Unit,
    onUpdateBaselineMinutes: (Int) -> Unit,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onUpdateEveningRecap: (enabled: Boolean, hour: Int, minute: Int) -> Unit,
    onUpdateNormalUnlockDelay: (Int) -> Unit,
    onUpdatePauseBreathing: (cycles: Int, cycleSeconds: Int) -> Unit,
    onRefreshPermissions: () -> Unit,
    onExportBackupJson: suspend () -> String,
    onImportBackupJson: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = uiState.settings

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hairline = if (isDark) OledColors.BorderSubtle else OledColors.HairlineLight
    val sageColor = if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)
    val coralColor = if (isDark) OledColors.AuraCoral else Color(0xFFC25252)

    var goalSliderValue by remember(settings.dailyGoalMinutes) {
        mutableFloatStateOf(settings.dailyGoalMinutes.toFloat())
    }
    var baselineSliderValue by remember(settings.baselineDailyMinutes) {
        mutableFloatStateOf(settings.baselineDailyMinutes.toFloat())
    }
    var showRecapTimePicker by remember { mutableStateOf(false) }

    val deviceAdminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshPermissions()
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshPermissions()
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    val json = onExportBackupJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                            stream.flush()
                        } ?: error("Unable to open destination file")
                    }
                }
                Toast.makeText(
                    context,
                    if (result.isSuccess) "Local backup exported" else "Export failed",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }.getOrNull()
                }
                if (!text.isNullOrBlank()) {
                    onImportBackupJson(text)
                } else {
                    Toast.makeText(context, "Could not read backup file", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val isStrictSessionRunning = uiState.activeFocusSession?.let {
        it.strictMode && System.currentTimeMillis() < it.plannedEndTimeMillis
    } == true

    val totalPauseSeconds = settings.pauseBreathCycles * settings.pauseCycleSeconds

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Editorial Screen Title
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // 1. MINDFUL PAUSE (8 breaths × 8s = 64s + Normal Unlock Delay)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKicker("MINDFUL PAUSE")

                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Breathing cadence",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${settings.pauseBreathCycles} breaths × ${settings.pauseCycleSeconds}s = ${totalPauseSeconds}s",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = sageColor
                            )
                        }

                        // Fine +/- stepper for breath cycles (1..20)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StepperIconButton(
                                icon = Icons.Rounded.Remove,
                                contentDescription = "Decrease breaths",
                                enabled = settings.pauseBreathCycles > 1,
                                onClick = {
                                    onUpdatePauseBreathing(
                                        (settings.pauseBreathCycles - 1).coerceAtLeast(1),
                                        settings.pauseCycleSeconds
                                    )
                                }
                            )
                            Text(
                                text = "${settings.pauseBreathCycles}",
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            StepperIconButton(
                                icon = Icons.Rounded.Add,
                                contentDescription = "Increase breaths",
                                enabled = settings.pauseBreathCycles < 20,
                                onClick = {
                                    onUpdatePauseBreathing(
                                        (settings.pauseBreathCycles + 1).coerceAtMost(20),
                                        settings.pauseCycleSeconds
                                    )
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Breath cycles",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(3, 5, 8, 10, 12).forEach { cycles ->
                            EditorialChoicePill(
                                text = "$cycles",
                                selected = settings.pauseBreathCycles == cycles,
                                onClick = { onUpdatePauseBreathing(cycles, settings.pauseCycleSeconds) }
                            )
                        }
                    }

                    EditorialHairline(modifier = Modifier.padding(vertical = 14.dp))

                    Text(
                        text = "Seconds per breath",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(6, 8, 10, 12).forEach { seconds ->
                            EditorialChoicePill(
                                text = "${seconds}s",
                                selected = settings.pauseCycleSeconds == seconds,
                                onClick = { onUpdatePauseBreathing(settings.pauseBreathCycles, seconds) }
                            )
                        }
                    }

                    EditorialHairline(modifier = Modifier.padding(vertical = 14.dp))

                    Text(
                        text = "Normal unlock delay",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 20, 30).forEach { seconds ->
                            EditorialChoicePill(
                                text = "${seconds}s",
                                selected = settings.normalUnlockDelaySeconds == seconds,
                                onClick = { onUpdateNormalUnlockDelay(seconds) }
                            )
                        }
                    }
                }
            }
        }

        // 2. DAILY GOAL & RECAP
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKicker("GOALS & RECAP")

                SectionCard {
                    // Daily Goal
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Daily goal",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = formatMinutes(goalSliderValue.roundToInt()),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Slider(
                        value = goalSliderValue,
                        onValueChange = { raw ->
                            goalSliderValue = (((raw / 15f).roundToInt()) * 15).coerceIn(30, 480).toFloat()
                        },
                        onValueChangeFinished = { onUpdateDailyGoal(goalSliderValue.roundToInt()) },
                        valueRange = 30f..480f,
                        colors = SliderDefaults.colors(
                            thumbColor = if (isDark) OledColors.IvoryButton else Color(0xFF121417),
                            activeTrackColor = if (isDark) OledColors.IvoryButton else Color(0xFF121417),
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    )

                    EditorialHairline(modifier = Modifier.padding(vertical = 10.dp))

                    // Baseline
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Baseline",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Used to estimate time saved",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = formatMinutes(baselineSliderValue.roundToInt()),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Slider(
                        value = baselineSliderValue,
                        onValueChange = { raw ->
                            baselineSliderValue = (((raw / 15f).roundToInt()) * 15).coerceIn(60, 720).toFloat()
                        },
                        onValueChangeFinished = { onUpdateBaselineMinutes(baselineSliderValue.roundToInt()) },
                        valueRange = 60f..720f,
                        colors = SliderDefaults.colors(
                            thumbColor = if (isDark) OledColors.IvoryButton else Color(0xFF121417),
                            activeTrackColor = if (isDark) OledColors.IvoryButton else Color(0xFF121417),
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    )

                    EditorialHairline(modifier = Modifier.padding(vertical = 12.dp))

                    // Evening Recap
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Evening recap",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (settings.eveningRecapEnabled) {
                                    "Daily at ${formatHourMinute(settings.eveningRecapHour, settings.eveningRecapMinute)}"
                                } else {
                                    "Off"
                                },
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable(enabled = settings.eveningRecapEnabled) {
                                    showRecapTimePicker = true
                                }
                            )
                        }
                        if (settings.eveningRecapEnabled) {
                            Text(
                                text = formatHourMinute(settings.eveningRecapHour, settings.eveningRecapMinute),
                                style = MaterialTheme.typography.labelLarge.tabular(),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .clip(CircleShape)
                                    .clickable { showRecapTimePicker = true }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        EditorialSwitch(
                            checked = settings.eveningRecapEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateEveningRecap(enabled, settings.eveningRecapHour, settings.eveningRecapMinute)
                            }
                        )
                    }
                }
            }
        }

        // 3. STRICT MODE & DEVICE ADMIN
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKicker("STRICT MODE")

                SectionCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isStrictSessionRunning) {
                                if (!uiState.isDeviceAdminActive) {
                                    val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                                        putExtra(
                                            DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                                            StrictDeviceAdminReceiver.componentName(context)
                                        )
                                        putExtra(
                                            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                            "Prevents uninstall of BePresent Local during active Strict Mode sessions."
                                        )
                                    }
                                    runCatching { deviceAdminLauncher.launch(intent) }.onFailure {
                                        Toast.makeText(context, "Unable to open Device Admin", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                                    runCatching {
                                        dpm.removeActiveAdmin(StrictDeviceAdminReceiver.componentName(context))
                                        onRefreshPermissions()
                                    }
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Uninstall Guard",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    uiState.isDeviceAdminActive && isStrictSessionRunning -> "Active · Locked during Strict Focus"
                                    uiState.isDeviceAdminActive -> "Active · Tap to deactivate"
                                    else -> "Device Admin prevents impulsive uninstall"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = if (uiState.isDeviceAdminActive) "Active" else "Enable",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = when {
                                uiState.isDeviceAdminActive && isStrictSessionRunning -> coralColor
                                uiState.isDeviceAdminActive -> sageColor
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }

        // 4. SYSTEM HEALTH (Permissions & Samsung One UI Battery)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorialKicker("SYSTEM HEALTH")
                    Text(
                        text = "Refresh",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onRefreshPermissions)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                SectionCard {
                    PermissionCheckRow(
                        title = "Usage Access",
                        subtitle = "Screen time & daily limits",
                        isGranted = uiState.hasUsageAccess,
                        onClick = { openUsageAccessSettings(context) }
                    )
                    EditorialHairline(modifier = Modifier.padding(vertical = 12.dp))

                    PermissionCheckRow(
                        title = "Display Over Apps",
                        subtitle = "Breathing pause & focus shield",
                        isGranted = uiState.hasOverlayPermission,
                        onClick = { openOverlaySettings(context) }
                    )
                    EditorialHairline(modifier = Modifier.padding(vertical = 12.dp))

                    PermissionCheckRow(
                        title = "Accessibility Shield",
                        subtitle = "Installed apps → BePresent Local Shield",
                        isGranted = uiState.isAccessibilityEnabled,
                        onClick = { openAccessibilitySettings(context) }
                    )
                    EditorialHairline(modifier = Modifier.padding(vertical = 12.dp))

                    PermissionCheckRow(
                        title = "Unrestricted Battery",
                        subtitle = "Keep shield active on Samsung One UI",
                        isGranted = uiState.isBatteryOptimizationIgnored,
                        onClick = { openBatteryOptimizationSettings(context) }
                    )
                    EditorialHairline(modifier = Modifier.padding(vertical = 12.dp))

                    PermissionCheckRow(
                        title = "Notifications",
                        subtitle = "Evening recap notification",
                        isGranted = uiState.hasNotificationPermission,
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !uiState.hasNotificationPermission) {
                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                openNotificationSettings(context)
                            }
                        }
                    )
                }
            }
        }

        // 5. APPEARANCE (3-segment Dark / Light / System)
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
                            ThemeMode.SYSTEM to "System"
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
                                    .padding(vertical = 9.dp),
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

        // 6. LOCAL BACKUP
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKicker("LOCAL BACKUP")

                SectionCard {
                    Text(
                        text = "100% on-device. Export or restore your rules and history as JSON anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(CircleShape)
                                .clickable {
                                    exportBackupLauncher.launch("bepresent-local-backup-${LocalDate.now()}.json")
                                },
                            shape = CircleShape,
                            color = if (isDark) OledColors.IvoryButton else Color(0xFF121417)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Export JSON",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isDark) OledColors.IvoryOnButton else Color(0xFFF6F5F0)
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(CircleShape)
                                .clickable {
                                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                            shape = CircleShape,
                            color = Color.Transparent,
                            border = BorderStroke(0.5.dp, hairline)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Import JSON",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRecapTimePicker) {
        SimpleTimePickerDialog(
            title = "Evening Recap Time",
            initialHour = settings.eveningRecapHour,
            initialMinute = settings.eveningRecapMinute,
            onDismiss = { showRecapTimePicker = false },
            onConfirm = { hour, minute ->
                onUpdateEveningRecap(settings.eveningRecapEnabled, hour, minute)
                showRecapTimePicker = false
            }
        )
    }
}

@Composable
private fun StepperIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier.size(16.dp)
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

internal fun openAccessibilitySettings(context: Context) {
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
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

internal fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallback = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
        .onFailure { runCatching { context.startActivity(fallback) } }
}
