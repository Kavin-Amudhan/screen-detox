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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bepresent.local.data.prefs.ThemeMode
import com.bepresent.local.service.StrictDeviceAdminReceiver
import com.bepresent.local.ui.components.SectionCard
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.OledColors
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
    onUpdatePauseDuration: (Int) -> Unit,
    onRefreshPermissions: () -> Unit,
    onExportBackupJson: suspend () -> String,
    onImportBackupJson: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = uiState.settings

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
                    if (result.isSuccess) "Local backup exported" else "Export failed: ${result.exceptionOrNull()?.message}",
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

    val permissionReadyCount = listOf(
        uiState.hasUsageAccess,
        uiState.hasOverlayPermission,
        uiState.isAccessibilityEnabled,
        uiState.isBatteryOptimizationIgnored,
        uiState.hasNotificationPermission
    ).count { it }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Goals, mindful friction, permissions, theme & 100% local backup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 1. Daily Goal & Baseline
        item {
            SectionCard {
                Text(
                    text = "Goals & Baseline",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(14.dp))

                // Daily Screen-Time Goal
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Daily Screen-Time Goal",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Target for Present Score & streaks",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = formatMinutes(goalSliderValue.roundToInt()),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = OledColors.AuraCyan
                    )
                }

                Slider(
                    value = goalSliderValue,
                    onValueChange = { raw ->
                        goalSliderValue = (((raw / 15f).roundToInt()) * 15).coerceIn(30, 480).toFloat()
                    },
                    onValueChangeFinished = {
                        onUpdateDailyGoal(goalSliderValue.roundToInt())
                    },
                    valueRange = 30f..480f,
                    colors = SliderDefaults.colors(
                        thumbColor = OledColors.AuraCyan,
                        activeTrackColor = OledColors.AuraCyan
                    )
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                )

                // Pre-Detox Baseline
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Daily Baseline",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Previous average used to estimate Time Saved",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = formatMinutes(baselineSliderValue.roundToInt()),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = OledColors.AuraViolet
                    )
                }

                Slider(
                    value = baselineSliderValue,
                    onValueChange = { raw ->
                        baselineSliderValue = (((raw / 15f).roundToInt()) * 15).coerceIn(60, 720).toFloat()
                    },
                    onValueChangeFinished = {
                        onUpdateBaselineMinutes(baselineSliderValue.roundToInt())
                    },
                    valueRange = 60f..720f,
                    colors = SliderDefaults.colors(
                        thumbColor = OledColors.AuraViolet,
                        activeTrackColor = OledColors.AuraViolet
                    )
                )
            }
        }

        // 2. Evening Recap & Mindful Friction
        item {
            SectionCard {
                Text(
                    text = "Recap & Mindful Friction",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dp))

                // Evening Recap Toggle & Time
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Evening Recap Notification",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Calm summary of screen time, score & streak",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.eveningRecapEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateEveningRecap(enabled, settings.eveningRecapHour, settings.eveningRecapMinute)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF041016),
                            checkedTrackColor = OledColors.AuraCyan
                        )
                    )
                }

                if (settings.eveningRecapEnabled) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showRecapTimePicker = true }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = OledColors.AuraCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Recap Time",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = formatHourMinute(settings.eveningRecapHour, settings.eveningRecapMinute),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = OledColors.AuraCyan
                            )
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 14.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                )

                // Normal Unlock Delay (15s / 20s / 30s)
                Text(
                    text = "Normal Unlock Delay",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Countdown required before temporary 5-minute access in Normal mode",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 20, 30).forEach { seconds ->
                        FilterChip(
                            selected = settings.normalUnlockDelaySeconds == seconds,
                            onClick = { onUpdateNormalUnlockDelay(seconds) },
                            label = { Text("${seconds}s") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OledColors.AuraCyan.copy(alpha = 0.2f),
                                selectedLabelColor = OledColors.AuraCyan
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Fast Awareness Pause Duration (5s / 8s / 10s)
                Text(
                    text = "Fast Awareness Pause Duration",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Breathing circle wait before entering distracting apps during normal hours",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 8, 10).forEach { seconds ->
                        FilterChip(
                            selected = settings.pauseDurationSeconds == seconds,
                            onClick = { onUpdatePauseDuration(seconds) },
                            label = { Text("${seconds}s") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OledColors.AuraViolet.copy(alpha = 0.2f),
                                selectedLabelColor = OledColors.AuraViolet
                            )
                        )
                    }
                }
            }
        }

        // 3. Strict Mode Uninstall Guard (Device Admin)
        item {
            SectionCard {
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
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (uiState.isDeviceAdminActive) {
                                        OledColors.AuraCyan.copy(alpha = 0.16f)
                                    } else {
                                        OledColors.AuraAmber.copy(alpha = 0.14f)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = null,
                                tint = if (uiState.isDeviceAdminActive) OledColors.AuraCyan else OledColors.AuraAmber,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = "Strict Mode Uninstall Guard",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    StatusBadgePill(
                        isReady = uiState.isDeviceAdminActive,
                        readyText = "Protected",
                        pendingText = "Off"
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Uses Android Device Admin so BePresent Local cannot be impulsively uninstalled during a Strict Mode session or schedule.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))

                if (!uiState.isDeviceAdminActive) {
                    Button(
                        onClick = {
                            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                                putExtra(
                                    DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                                    StrictDeviceAdminReceiver.componentName(context)
                                )
                                putExtra(
                                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                    "Prevents impulsive uninstall of BePresent Local while Strict Mode is active."
                                )
                            }
                            runCatching { deviceAdminLauncher.launch(intent) }.onFailure {
                                Toast.makeText(context, "Unable to open Device Admin prompt", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OledColors.AuraCyan,
                            contentColor = Color(0xFF041016)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Enable Uninstall Guard", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                            runCatching {
                                dpm.removeActiveAdmin(StrictDeviceAdminReceiver.componentName(context))
                                onRefreshPermissions()
                            }
                        },
                        enabled = !isStrictSessionRunning,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isStrictSessionRunning) {
                                MaterialTheme.colorScheme.outlineVariant
                            } else {
                                OledColors.AuraCoral.copy(alpha = 0.55f)
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isStrictSessionRunning) {
                                "Locked during active Strict Focus"
                            } else {
                                "Deactivate Uninstall Guard"
                            },
                            color = if (isStrictSessionRunning) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                OledColors.AuraCoral
                            }
                        )
                    }
                }
            }
        }

        // 4. Permissions & Samsung One UI Battery Health Check
        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Permissions & One UI Health",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$permissionReadyCount of 5 checks ready",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (permissionReadyCount == 5) OledColors.AuraCyan else OledColors.AuraAmber
                        )
                    }
                    TextButton(onClick = onRefreshPermissions) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = OledColors.AuraCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Re-check", color = OledColors.AuraCyan)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                SettingsPermissionRow(
                    icon = Icons.Rounded.QueryStats,
                    title = "Usage Access",
                    subtitle = "Accurate screen time, hourly charts & app opens",
                    isReady = uiState.hasUsageAccess,
                    onClick = { openUsageAccessSettings(context) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
                )

                SettingsPermissionRow(
                    icon = Icons.Rounded.Layers,
                    title = "Display Over Other Apps",
                    subtitle = "Shows breathing pause & focus lock screen",
                    isReady = uiState.hasOverlayPermission,
                    onClick = { openOverlaySettings(context) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
                )

                SettingsPermissionRow(
                    icon = Icons.Rounded.AccessibilityNew,
                    title = "Accessibility Shield",
                    subtitle = "Samsung One UI: Installed apps → BePresent Local Shield",
                    isReady = uiState.isAccessibilityEnabled,
                    onClick = { openAccessibilitySettings(context) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
                )

                SettingsPermissionRow(
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = "Battery Unrestricted (One UI)",
                    subtitle = "Prevent Galaxy Device Care from sleeping the shield",
                    isReady = uiState.isBatteryOptimizationIgnored,
                    onClick = { openBatteryOptimizationSettings(context) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
                )

                SettingsPermissionRow(
                    icon = Icons.Rounded.Notifications,
                    title = "Notifications",
                    subtitle = "Evening Recap daily summary notification",
                    isReady = uiState.hasNotificationPermission,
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

        // 5. Appearance / Theme Mode
        item {
            val currentTheme = settings.resolvedThemeMode()
            SectionCard {
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Calm OLED Dark uses true black to save battery on AMOLED screens.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val options = listOf(
                        ThemeMode.OLED_DARK to "Calm OLED Dark",
                        ThemeMode.LIGHT to "Light",
                        ThemeMode.SYSTEM to "System"
                    )
                    options.forEach { (mode, title) ->
                        FilterChip(
                            selected = currentTheme == mode,
                            onClick = { onUpdateThemeMode(mode) },
                            label = { Text(title) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OledColors.AuraCyan.copy(alpha = 0.2f),
                                selectedLabelColor = OledColors.AuraCyan
                            )
                        )
                    }
                }
            }
        }

        // 6. 100% Local JSON Backup
        item {
            SectionCard {
                Text(
                    text = "100% Local Backup",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Your rules, schedules, streaks, and settings never leave your device. Export or restore a local JSON snapshot anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            val fileName = "bepresent-local-backup-${LocalDate.now()}.json"
                            exportBackupLauncher.launch(fileName)
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OledColors.AuraCyan,
                            contentColor = Color(0xFF041016)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Upload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export JSON", fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = {
                            importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, OledColors.AuraCyan.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = OledColors.AuraCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import JSON", color = OledColors.AuraCyan, fontWeight = FontWeight.SemiBold)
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
private fun SettingsPermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isReady: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isReady) OledColors.AuraCyan else OledColors.AuraAmber,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        StatusBadgePill(
            isReady = isReady,
            readyText = "Ready",
            pendingText = "Fix"
        )
    }
}

@Composable
private fun StatusBadgePill(
    isReady: Boolean,
    readyText: String,
    pendingText: String
) {
    val color = if (isReady) Color(0xFF34D399) else OledColors.AuraAmber
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.16f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (isReady) readyText else pendingText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = color
            )
        }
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
