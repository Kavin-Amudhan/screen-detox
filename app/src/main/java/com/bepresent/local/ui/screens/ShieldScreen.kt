package com.bepresent.local.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.data.db.ScheduleEntity
import com.bepresent.local.data.usage.InstalledAppInfo
import com.bepresent.local.data.usage.UsageStatsRepository
import com.bepresent.local.ui.components.SectionCard
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.viewmodel.MainUiState
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShieldScreen(
    uiState: MainUiState,
    onToggleMihonQuickBlock: (Boolean) -> Unit,
    onToggleReelsBlocker: (Boolean) -> Unit,
    onToggleShortsBlocker: (Boolean) -> Unit,
    onUpsertMonitoredApp: (MonitoredAppEntity) -> Unit,
    onRemoveMonitoredApp: (String) -> Unit,
    onUpsertSchedule: (ScheduleEntity) -> Unit,
    onToggleSchedule: (ScheduleEntity, Boolean) -> Unit,
    onDeleteSchedule: (ScheduleEntity) -> Unit
) {
    var showAppPicker by remember { mutableStateOf(false) }
    var pickingForMihonQuickBlock by remember { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<MonitoredAppEntity?>(null) }
    var editingSchedule by remember { mutableStateOf<ScheduleEntity?>(null) }
    var showScheduleEditor by remember { mutableStateOf(false) }

    val installedByPkg = remember(uiState.installedApps) {
        uiState.installedApps.associateBy { it.packageName }
    }
    val monitoredByPkg = remember(uiState.monitoredApps) {
        uiState.monitoredApps.associateBy { it.packageName }
    }

    val mihonFound = uiState.mihonApp != null || uiState.mihonInstalledInfo != null
    val mihonBlocked = uiState.mihonApp?.quickBlocked == true
    val mihonDisplayName = uiState.mihonApp?.displayName
        ?: uiState.mihonInstalledInfo?.displayName
        ?: "Mihon"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Screen Header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Shield",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Quick blockers, recurring detox schedules, and per-app mindful rules.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 1. Quick Shields Card
        item {
            SectionCard {
                Text(
                    text = "Quick Shields",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dp))

                // Mihon Quick Block Row
                if (mihonFound) {
                    QuickShieldToggleRow(
                        icon = Icons.Rounded.AutoStories,
                        accent = OledColors.AuraViolet,
                        title = "$mihonDisplayName Quick Block",
                        subtitle = if (mihonBlocked) {
                            "Blocked right now — toggle off anytime"
                        } else {
                            "One-tap full shield for manga & reader sessions"
                        },
                        checked = mihonBlocked,
                        onCheckedChange = onToggleMihonQuickBlock
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(OledColors.AuraViolet.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoStories,
                                contentDescription = null,
                                tint = OledColors.AuraViolet,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mihon Quick Block",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Mihon not detected yet — pick your reader app to shield",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                pickingForMihonQuickBlock = true
                                showAppPicker = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Pick App", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                )

                // Instagram Reels Blocker
                QuickShieldToggleRow(
                    icon = Icons.Rounded.SlowMotionVideo,
                    accent = OledColors.AuraCoral,
                    title = "Instagram Reels Blocker",
                    subtitle = "Exits Reels automatically while keeping DMs & posts usable",
                    checked = uiState.settings.reelsBlockerEnabled,
                    onCheckedChange = onToggleReelsBlocker
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                )

                // YouTube Shorts Blocker
                QuickShieldToggleRow(
                    icon = Icons.Rounded.PlayCircleOutline,
                    accent = OledColors.AuraCyan,
                    title = "YouTube Shorts Blocker",
                    subtitle = "Exits Shorts feed automatically while keeping full videos",
                    checked = uiState.settings.shortsBlockerEnabled,
                    onCheckedChange = onToggleShortsBlocker
                )
            }
        }

        // 2. Recurring Schedules Section Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Recurring Schedules",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Automatic daily or overnight detox windows",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FilledTonalButton(
                    onClick = {
                        editingSchedule = null
                        showScheduleEditor = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Schedules List or Preset Quick-Add Card
        if (uiState.schedules.isEmpty()) {
            item {
                SectionCard {
                    Text(
                        text = "No schedules yet",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Start fast with a calm preset:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                onUpsertSchedule(
                                    ScheduleEntity(
                                        name = "Bedtime Wind-Down",
                                        startHour = 22,
                                        startMinute = 30,
                                        endHour = 7,
                                        endMinute = 0,
                                        daysOfWeekMask = 0b1111111,
                                        strictMode = false,
                                        enabled = true
                                    )
                                )
                            },
                            label = { Text("+ Bedtime 22:30–07:00") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                onUpsertSchedule(
                                    ScheduleEntity(
                                        name = "Study / Work",
                                        startHour = 9,
                                        startMinute = 0,
                                        endHour = 12,
                                        endMinute = 0,
                                        daysOfWeekMask = 0b0011111,
                                        strictMode = false,
                                        enabled = true
                                    )
                                )
                            },
                            label = { Text("+ Study 09:00–12:00") }
                        )
                    }
                }
            }
        } else {
            items(uiState.schedules, key = { it.id }) { schedule ->
                ScheduleItemCard(
                    schedule = schedule,
                    onClick = {
                        editingSchedule = schedule
                        showScheduleEditor = true
                    },
                    onToggle = { enabled -> onToggleSchedule(schedule, enabled) },
                    onDelete = { onDeleteSchedule(schedule) }
                )
            }
        }

        // 3. Monitored Apps & Per-App Rules Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Monitored Apps & Rules",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Tap any app to configure pause, daily limits, & nudges",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = {
                        pickingForMihonQuickBlock = false
                        showAppPicker = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OledColors.AuraCyan,
                        contentColor = Color(0xFF041016)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Add App",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (uiState.monitoredApps.isEmpty()) {
            item {
                SectionCard {
                    Text(
                        text = "No apps monitored yet",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap '+ Add App' to shield Mihon, Instagram, YouTube, or any distracting app on your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(uiState.monitoredApps, key = { it.packageName }) { appRule ->
                MonitoredAppRuleCard(
                    rule = appRule,
                    installedInfo = installedByPkg[appRule.packageName],
                    onClick = { editingApp = appRule }
                )
            }
        }
    }

    // Add App Picker Bottom Sheet
    if (showAppPicker) {
        AppPickerBottomSheet(
            installedApps = uiState.installedApps,
            monitoredByPkg = monitoredByPkg,
            title = if (pickingForMihonQuickBlock) "Select Mihon / Reader App" else "Add App to Shield",
            onDismiss = {
                showAppPicker = false
                pickingForMihonQuickBlock = false
            },
            onSelectApp = { appInfo ->
                val existing = monitoredByPkg[appInfo.packageName]
                val initialRule = existing?.let {
                    if (pickingForMihonQuickBlock) it.copy(quickBlocked = true) else it
                } ?: MonitoredAppEntity(
                    packageName = appInfo.packageName,
                    displayName = appInfo.displayName,
                    quickBlocked = pickingForMihonQuickBlock,
                    isDistracting = true,
                    mindfulPauseEnabled = true,
                    dailyTimeLimitMinutes = 0,
                    dailyOpenLimit = 0,
                    doomscrollNudgeMinutes = 15,
                    alwaysExempt = false
                )
                showAppPicker = false
                if (pickingForMihonQuickBlock) {
                    pickingForMihonQuickBlock = false
                    onUpsertMonitoredApp(initialRule)
                } else {
                    editingApp = initialRule
                }
            }
        )
    }

    // Per-App Rule Editor Bottom Sheet
    editingApp?.let { currentRule ->
        AppRuleEditorBottomSheet(
            initialRule = currentRule,
            installedInfo = installedByPkg[currentRule.packageName],
            isExisting = currentRule.packageName in monitoredByPkg,
            onDismiss = { editingApp = null },
            onSave = { updated ->
                onUpsertMonitoredApp(updated)
                editingApp = null
            },
            onRemove = {
                onRemoveMonitoredApp(currentRule.packageName)
                editingApp = null
            }
        )
    }

    // Schedule Editor Bottom Sheet
    if (showScheduleEditor) {
        ScheduleEditorBottomSheet(
            initialSchedule = editingSchedule,
            monitoredApps = uiState.monitoredApps,
            onDismiss = {
                showScheduleEditor = false
                editingSchedule = null
            },
            onSave = { updated ->
                onUpsertSchedule(updated)
                showScheduleEditor = false
                editingSchedule = null
            },
            onDelete = editingSchedule?.let { sched ->
                {
                    onDeleteSchedule(sched)
                    showScheduleEditor = false
                    editingSchedule = null
                }
            }
        )
    }
}

@Composable
private fun QuickShieldToggleRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = if (checked) 0.22f else 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF041016),
                checkedTrackColor = accent
            )
        )
    }
}

@Composable
private fun ScheduleItemCard(
    schedule: ScheduleEntity,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val accent = if (schedule.strictMode) OledColors.AuraCoral else OledColors.AuraCyan

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (schedule.enabled) {
                accent.copy(alpha = 0.42f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = if (schedule.enabled) 0.16f else 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (schedule.strictMode) Icons.Rounded.Lock else Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = if (schedule.enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = schedule.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (schedule.strictMode) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = OledColors.AuraCoral.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "Strict",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = OledColors.AuraCoral,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${formatHourMinute(schedule.startHour, schedule.startMinute)} – ${formatHourMinute(schedule.endHour, schedule.endMinute)}  •  ${formatDaysMask(schedule.daysOfWeekMask)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete schedule",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }

            Switch(
                checked = schedule.enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = if (schedule.strictMode) Color.White else Color(0xFF041016),
                    checkedTrackColor = accent
                )
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonitoredAppRuleCard(
    rule: MonitoredAppEntity,
    installedInfo: InstalledAppInfo?,
    onClick: () -> Unit
) {
    val badges = buildList {
        if (rule.alwaysExempt) {
            add("Always Exempt" to OledColors.AuraBlue)
        } else {
            if (rule.quickBlocked) add("Quick Blocked" to OledColors.AuraCoral)
            if (rule.isDistracting) add("Focus Shield" to OledColors.AuraCyan)
            if (rule.mindfulPauseEnabled) add("Pause" to OledColors.AuraViolet)
            if (rule.dailyTimeLimitMinutes > 0) add("${formatMinutes(rule.dailyTimeLimitMinutes)}/day" to OledColors.AuraAmber)
            if (rule.dailyOpenLimit > 0) add("${rule.dailyOpenLimit} opens" to OledColors.AuraAmber)
            if (rule.doomscrollNudgeMinutes > 0) add("Nudge ${rule.doomscrollNudgeMinutes}m" to OledColors.AuraBlue)
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (rule.quickBlocked) {
                OledColors.AuraCoral.copy(alpha = 0.50f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppIconBadge(
                icon = installedInfo?.icon,
                displayName = rule.displayName,
                packageKey = rule.packageName,
                size = 42.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = rule.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (badges.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        badges.forEach { (label, color) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = color.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = color,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Edit rule",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPickerBottomSheet(
    installedApps: List<InstalledAppInfo>,
    monitoredByPkg: Map<String, MonitoredAppEntity>,
    title: String,
    onDismiss: () -> Unit,
    onSelectApp: (InstalledAppInfo) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    val filtered = remember(installedApps, query) {
        val q = query.trim().lowercase()
        val base = if (q.isEmpty()) {
            installedApps
        } else {
            installedApps.filter {
                it.displayName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
        base.sortedWith(
            compareByDescending<InstalledAppInfo> { it.isMihon }
                .thenByDescending {
                    it.packageName == UsageStatsRepository.PKG_INSTAGRAM ||
                        it.packageName == UsageStatsRepository.PKG_YOUTUBE
                }
                .thenByDescending { it.isSuggestedDistracting }
                .thenBy { it.displayName.lowercase() }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search installed apps...") },
                leadingIcon = {
                    Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OledColors.AuraCyan,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                ),
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    val alreadyMonitored = app.packageName in monitoredByPkg
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectApp(app) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppIconBadge(
                                icon = app.icon,
                                displayName = app.displayName,
                                packageKey = app.packageName,
                                size = 38.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val tag = when {
                                    app.isMihon -> "Mihon Detected"
                                    app.packageName == UsageStatsRepository.PKG_INSTAGRAM -> "Instagram"
                                    app.packageName == UsageStatsRepository.PKG_YOUTUBE -> "YouTube"
                                    app.isSuggestedDistracting -> "Suggested"
                                    else -> app.packageName
                                }
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (app.isMihon) OledColors.AuraViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (alreadyMonitored) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = OledColors.AuraCyan.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "Edit",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OledColors.AuraCyan,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Add",
                                    tint = OledColors.AuraCyan
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AppRuleEditorBottomSheet(
    initialRule: MonitoredAppEntity,
    installedInfo: InstalledAppInfo?,
    isExisting: Boolean,
    onDismiss: () -> Unit,
    onSave: (MonitoredAppEntity) -> Unit,
    onRemove: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var quickBlocked by remember(initialRule) { mutableStateOf(initialRule.quickBlocked) }
    var isDistracting by remember(initialRule) { mutableStateOf(initialRule.isDistracting) }
    var mindfulPauseEnabled by remember(initialRule) { mutableStateOf(initialRule.mindfulPauseEnabled) }
    var dailyTimeLimitMinutes by remember(initialRule) { mutableIntStateOf(initialRule.dailyTimeLimitMinutes) }
    var dailyOpenLimit by remember(initialRule) { mutableIntStateOf(initialRule.dailyOpenLimit) }
    var doomscrollNudgeMinutes by remember(initialRule) { mutableIntStateOf(initialRule.doomscrollNudgeMinutes) }
    var alwaysExempt by remember(initialRule) { mutableStateOf(initialRule.alwaysExempt) }

    val timeLimitPresets = listOf(0, 15, 30, 45, 60, 90, 120)
    val openLimitPresets = listOf(0, 3, 5, 10, 15, 20)
    val nudgePresets = listOf(0, 10, 15, 20, 30, 45)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // App Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppIconBadge(
                    icon = installedInfo?.icon,
                    displayName = initialRule.displayName,
                    packageKey = initialRule.packageName,
                    size = 44.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = initialRule.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = initialRule.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Toggle Controls
            RuleSwitchRow(
                title = "Quick Block",
                subtitle = "Immediately block this app whenever opened",
                checked = quickBlocked,
                enabled = !alwaysExempt,
                accent = OledColors.AuraCoral,
                onCheckedChange = { quickBlocked = it }
            )

            RuleSwitchRow(
                title = "Include in Focus Sessions",
                subtitle = "Blocks during Focus Sessions, Schedules & counts toward distracting share",
                checked = isDistracting,
                enabled = !alwaysExempt,
                accent = OledColors.AuraCyan,
                onCheckedChange = { isDistracting = it }
            )

            RuleSwitchRow(
                title = "Fast Awareness Pause",
                subtitle = "Show brief breathing pause + live today stats before opening",
                checked = mindfulPauseEnabled,
                enabled = !alwaysExempt,
                accent = OledColors.AuraViolet,
                onCheckedChange = { mindfulPauseEnabled = it }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            // Daily Time Limit
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Daily Time Limit",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (dailyTimeLimitMinutes == 0) "Off" else formatMinutes(dailyTimeLimitMinutes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (dailyTimeLimitMinutes > 0) OledColors.AuraAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Slider(
                    value = dailyTimeLimitMinutes.toFloat(),
                    onValueChange = { raw ->
                        val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(0, 180)
                        dailyTimeLimitMinutes = snapped
                    },
                    enabled = !alwaysExempt,
                    valueRange = 0f..180f,
                    colors = SliderDefaults.colors(
                        thumbColor = OledColors.AuraAmber,
                        activeTrackColor = OledColors.AuraAmber
                    )
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    timeLimitPresets.forEach { mins ->
                        FilterChip(
                            selected = dailyTimeLimitMinutes == mins,
                            enabled = !alwaysExempt,
                            onClick = { dailyTimeLimitMinutes = mins },
                            label = { Text(if (mins == 0) "Off" else "${mins}m") }
                        )
                    }
                }
            }

            // Daily Open Limit
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Daily Open Limit",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (dailyOpenLimit == 0) "Off" else "$dailyOpenLimit opens/day",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (dailyOpenLimit > 0) OledColors.AuraAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    openLimitPresets.forEach { opens ->
                        FilterChip(
                            selected = dailyOpenLimit == opens,
                            enabled = !alwaysExempt,
                            onClick = { dailyOpenLimit = opens },
                            label = { Text(if (opens == 0) "Off" else "$opens") }
                        )
                    }
                }
            }

            // Continuous Doomscrolling Nudge
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Continuous Doomscrolling Nudge",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (doomscrollNudgeMinutes == 0) "Off" else "${doomscrollNudgeMinutes}m",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (doomscrollNudgeMinutes > 0) OledColors.AuraBlue else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    nudgePresets.forEach { mins ->
                        FilterChip(
                            selected = doomscrollNudgeMinutes == mins,
                            enabled = !alwaysExempt,
                            onClick = { doomscrollNudgeMinutes = mins },
                            label = { Text(if (mins == 0) "Off" else "${mins}m") }
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            // Always Exempt
            RuleSwitchRow(
                title = "Always Exempt",
                subtitle = "Never block or pause this app, even during Strict Mode",
                checked = alwaysExempt,
                enabled = true,
                accent = OledColors.AuraBlue,
                onCheckedChange = { exempt ->
                    alwaysExempt = exempt
                    if (exempt) {
                        quickBlocked = false
                        isDistracting = false
                        mindfulPauseEnabled = false
                    }
                }
            )

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isExisting) {
                    OutlinedButton(
                        onClick = onRemove,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, OledColors.AuraCoral.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Remove", color = OledColors.AuraCoral, fontWeight = FontWeight.SemiBold)
                    }
                }
                Button(
                    onClick = {
                        onSave(
                            initialRule.copy(
                                quickBlocked = quickBlocked,
                                isDistracting = isDistracting,
                                mindfulPauseEnabled = mindfulPauseEnabled,
                                dailyTimeLimitMinutes = dailyTimeLimitMinutes,
                                dailyOpenLimit = dailyOpenLimit,
                                doomscrollNudgeMinutes = doomscrollNudgeMinutes,
                                alwaysExempt = alwaysExempt
                            )
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OledColors.AuraCyan,
                        contentColor = Color(0xFF041016)
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                ) {
                    Text("Save Rule", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun RuleSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = if (accent == OledColors.AuraCoral) Color.White else Color(0xFF041016),
                checkedTrackColor = accent
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditorBottomSheet(
    initialSchedule: ScheduleEntity?,
    monitoredApps: List<MonitoredAppEntity>,
    onDismiss: () -> Unit,
    onSave: (ScheduleEntity) -> Unit,
    onDelete: (() -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(initialSchedule) { mutableStateOf(initialSchedule?.name ?: "Bedtime Wind-Down") }
    var startHour by remember(initialSchedule) { mutableIntStateOf(initialSchedule?.startHour ?: 22) }
    var startMinute by remember(initialSchedule) { mutableIntStateOf(initialSchedule?.startMinute ?: 30) }
    var endHour by remember(initialSchedule) { mutableIntStateOf(initialSchedule?.endHour ?: 7) }
    var endMinute by remember(initialSchedule) { mutableIntStateOf(initialSchedule?.endMinute ?: 0) }
    var daysMask by remember(initialSchedule) { mutableIntStateOf(initialSchedule?.daysOfWeekMask ?: 0b1111111) }
    var strictMode by remember(initialSchedule) { mutableStateOf(initialSchedule?.strictMode ?: false) }
    var useCustomTargets by remember(initialSchedule) {
        mutableStateOf(initialSchedule?.targetPackages()?.isNotEmpty() == true)
    }
    var selectedTargets by remember(initialSchedule) {
        mutableStateOf(initialSchedule?.targetPackages() ?: emptySet())
    }

    var pickingStartTime by remember { mutableStateOf(false) }
    var pickingEndTime by remember { mutableStateOf(false) }

    val dayLabels = listOf("M", "T", "W", "T", "F", "S", "S")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (initialSchedule == null) "New Schedule" else "Edit Schedule",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Quick Presets
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = {
                        name = "Bedtime Wind-Down"
                        startHour = 22; startMinute = 30; endHour = 7; endMinute = 0
                        daysMask = 0b1111111
                    },
                    label = { Text("Bedtime 22:30–07:00") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        name = "Study / Work"
                        startHour = 9; startMinute = 0; endHour = 12; endMinute = 0
                        daysMask = 0b0011111
                    },
                    label = { Text("Study/Work 09:00–12:00") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        name = "Morning Calm"
                        startHour = 6; startMinute = 30; endHour = 8; endMinute = 30
                        daysMask = 0b1111111
                    },
                    label = { Text("Morning 06:30–08:30") }
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Schedule Name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = OledColors.AuraCyan,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Start & End Time Pickers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TimeBoxButton(
                    label = "Start",
                    timeText = formatHourMinute(startHour, startMinute),
                    onClick = { pickingStartTime = true },
                    modifier = Modifier.weight(1f)
                )
                TimeBoxButton(
                    label = "End",
                    timeText = formatHourMinute(endHour, endMinute),
                    onClick = { pickingEndTime = true },
                    modifier = Modifier.weight(1f)
                )
            }

            // Days of Week Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Active Days",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Every day",
                            style = MaterialTheme.typography.labelSmall,
                            color = OledColors.AuraCyan,
                            modifier = Modifier.clickable { daysMask = 0b1111111 }
                        )
                        Text(
                            text = "Weekdays",
                            style = MaterialTheme.typography.labelSmall,
                            color = OledColors.AuraCyan,
                            modifier = Modifier.clickable { daysMask = 0b0011111 }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    dayLabels.forEachIndexed { idx, letter ->
                        val bit = 1 shl idx
                        val selected = (daysMask and bit) != 0
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) OledColors.AuraCyan else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable {
                                    val next = if (selected) daysMask and bit.inv() else daysMask or bit
                                    if (next != 0) daysMask = next
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color(0xFF041016) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Strict Mode Switch
            RuleSwitchRow(
                title = "Strict Mode",
                subtitle = "No quick unlock during this window; requires 2-min + phrase emergency escape",
                checked = strictMode,
                enabled = true,
                accent = OledColors.AuraCoral,
                onCheckedChange = { strictMode = it }
            )

            // Target Apps Scope
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Shielded Apps",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !useCustomTargets,
                        onClick = { useCustomTargets = false },
                        label = { Text("All Distracting") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = useCustomTargets,
                        onClick = { useCustomTargets = true },
                        label = { Text("Specific Apps") },
                        modifier = Modifier.weight(1f)
                    )
                }

                AnimatedVisibility(visible = useCustomTargets) {
                    val candidates = monitoredApps.filter { !it.alwaysExempt }
                    if (candidates.isEmpty()) {
                        Text(
                            text = "Add monitored apps first to pick specific targets.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            candidates.forEach { app ->
                                val picked = app.packageName in selectedTargets
                                FilterChip(
                                    selected = picked,
                                    onClick = {
                                        selectedTargets = if (picked) {
                                            selectedTargets - app.packageName
                                        } else {
                                            selectedTargets + app.packageName
                                        }
                                    },
                                    leadingIcon = if (picked) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else null,
                                    label = { Text(app.displayName, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            }

            // Save / Delete Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (onDelete != null) {
                    OutlinedButton(
                        onClick = onDelete,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, OledColors.AuraCoral.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Delete", color = OledColors.AuraCoral, fontWeight = FontWeight.SemiBold)
                    }
                }

                Button(
                    onClick = {
                        val csv = if (useCustomTargets && selectedTargets.isNotEmpty()) {
                            selectedTargets.joinToString(",")
                        } else {
                            ""
                        }
                        onSave(
                            ScheduleEntity(
                                id = initialSchedule?.id ?: 0L,
                                name = name.trim().ifBlank { "Detox Schedule" },
                                startHour = startHour,
                                startMinute = startMinute,
                                endHour = endHour,
                                endMinute = endMinute,
                                daysOfWeekMask = daysMask.takeIf { it != 0 } ?: 0b1111111,
                                strictMode = strictMode,
                                enabled = initialSchedule?.enabled ?: true,
                                targetPackagesCsv = csv
                            )
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OledColors.AuraCyan,
                        contentColor = Color(0xFF041016)
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                ) {
                    Text("Save Schedule", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (pickingStartTime) {
        SimpleTimePickerDialog(
            title = "Start Time",
            initialHour = startHour,
            initialMinute = startMinute,
            onDismiss = { pickingStartTime = false },
            onConfirm = { h, m ->
                startHour = h
                startMinute = m
                pickingStartTime = false
            }
        )
    }

    if (pickingEndTime) {
        SimpleTimePickerDialog(
            title = "End Time",
            initialHour = endHour,
            initialMinute = endMinute,
            onDismiss = { pickingEndTime = false },
            onConfirm = { h, m ->
                endHour = h
                endMinute = m
                pickingEndTime = false
            }
        )
    }
}

@Composable
private fun TimeBoxButton(
    label: String,
    timeText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = timeText,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = OledColors.AuraCyan
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SimpleTimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) {
                Text("Set", color = OledColors.AuraCyan, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

internal fun formatHourMinute(hour: Int, minute: Int): String =
    String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

private fun formatDaysMask(mask: Int): String {
    if (mask == 0b1111111) return "Every day"
    if (mask == 0b0011111) return "Weekdays"
    if (mask == 0b1100000) return "Weekends"
    val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    return names.filterIndexed { idx, _ -> (mask and (1 shl idx)) != 0 }.joinToString(", ")
}
