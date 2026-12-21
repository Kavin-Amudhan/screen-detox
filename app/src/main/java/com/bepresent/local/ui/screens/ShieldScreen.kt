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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.data.db.ScheduleEntity
import com.bepresent.local.data.usage.InstalledAppInfo
import com.bepresent.local.data.usage.UsageStatsRepository
import com.bepresent.local.ui.components.AppIconBadge
import com.bepresent.local.ui.components.PrimaryPillButton
import com.bepresent.local.ui.components.SectionCard
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import com.bepresent.local.viewmodel.MainUiState
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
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

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sageColor = if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)
    val coralColor = if (isDark) OledColors.AuraCoral else Color(0xFFC25252)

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
    val mihonIcon = uiState.mihonInstalledInfo?.icon
        ?: uiState.mihonApp?.let { installedByPkg[it.packageName]?.icon }
    val instagramIcon = installedByPkg[UsageStatsRepository.PKG_INSTAGRAM]?.icon
    val youtubeIcon = installedByPkg[UsageStatsRepository.PKG_YOUTUBE]?.icon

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
                text = "Shield",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // 1. QUICK SHIELDS (Single unified grouped surface with hairline dividers)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKicker("QUICK SHIELDS")

                SectionCard {
                    // Mihon Quick Block
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppIconBadge(
                            icon = mihonIcon,
                            appName = mihonDisplayName,
                            size = 36.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mihonDisplayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    !mihonFound -> "Not detected · select reader"
                                    mihonBlocked -> "Blocked right now"
                                    else -> "One-tap quick block"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (mihonBlocked) coralColor else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (mihonFound) {
                            EditorialSwitch(
                                checked = mihonBlocked,
                                onCheckedChange = onToggleMihonQuickBlock,
                                destructive = true
                            )
                        } else {
                            TextButton(
                                onClick = {
                                    pickingForMihonQuickBlock = true
                                    showAppPicker = true
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = "Select",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = sageColor
                                )
                            }
                        }
                    }

                    EditorialHairline(modifier = Modifier.padding(vertical = 13.dp))

                    // Instagram Reels Blocker
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppIconBadge(
                            icon = instagramIcon,
                            appName = "Instagram",
                            size = 36.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Instagram Reels",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Blocks feed, keeps DMs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        EditorialSwitch(
                            checked = uiState.settings.reelsBlockerEnabled,
                            onCheckedChange = onToggleReelsBlocker
                        )
                    }

                    EditorialHairline(modifier = Modifier.padding(vertical = 13.dp))

                    // YouTube Shorts Blocker
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppIconBadge(
                            icon = youtubeIcon,
                            appName = "YouTube",
                            size = 36.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "YouTube Shorts",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Blocks feed, keeps videos",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        EditorialSwitch(
                            checked = uiState.settings.shortsBlockerEnabled,
                            onCheckedChange = onToggleShortsBlocker
                        )
                    }
                }
            }
        }

        // 2. SCHEDULES (Unified grouped list)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorialKicker("SCHEDULES")
                    Text(
                        text = "+ Add",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                editingSchedule = null
                                showScheduleEditor = true
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                SectionCard {
                    if (uiState.schedules.isEmpty()) {
                        Text(
                            text = "No schedules yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EditorialChoicePill(
                                text = "+ Bedtime 22:30–07:00",
                                selected = false,
                                onClick = {
                                    onUpsertSchedule(
                                        ScheduleEntity(
                                            name = "Bedtime",
                                            startHour = 22,
                                            startMinute = 30,
                                            endHour = 7,
                                            endMinute = 0,
                                            daysOfWeekMask = 0b1111111,
                                            strictMode = false,
                                            enabled = true
                                        )
                                    )
                                }
                            )
                            EditorialChoicePill(
                                text = "+ Focus 09:00–12:00",
                                selected = false,
                                onClick = {
                                    onUpsertSchedule(
                                        ScheduleEntity(
                                            name = "Morning Focus",
                                            startHour = 9,
                                            startMinute = 0,
                                            endHour = 12,
                                            endMinute = 0,
                                            daysOfWeekMask = 0b0011111,
                                            strictMode = false,
                                            enabled = true
                                        )
                                    )
                                }
                            )
                        }
                    } else {
                        uiState.schedules.forEachIndexed { index, schedule ->
                            ScheduleListRow(
                                schedule = schedule,
                                onClick = {
                                    editingSchedule = schedule
                                    showScheduleEditor = true
                                },
                                onToggle = { enabled -> onToggleSchedule(schedule, enabled) }
                            )
                            if (index < uiState.schedules.lastIndex) {
                                EditorialHairline(modifier = Modifier.padding(vertical = 13.dp))
                            }
                        }
                    }
                }
            }
        }

        // 3. APP RULES (Unified grouped list with real icons + compact summaries)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorialKicker("APP RULES")
                    Text(
                        text = "+ Add App",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                pickingForMihonQuickBlock = false
                                showAppPicker = true
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                SectionCard {
                    if (uiState.monitoredApps.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    pickingForMihonQuickBlock = false
                                    showAppPicker = true
                                }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Add apps to configure pauses & limits",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add app",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        uiState.monitoredApps.forEachIndexed { index, rule ->
                            MonitoredAppListRow(
                                rule = rule,
                                installedInfo = installedByPkg[rule.packageName],
                                onClick = { editingApp = rule }
                            )
                            if (index < uiState.monitoredApps.lastIndex) {
                                EditorialHairline(modifier = Modifier.padding(start = 50.dp, top = 12.dp, bottom = 12.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Searchable App Picker Sheet
    if (showAppPicker) {
        AppPickerBottomSheet(
            installedApps = uiState.installedApps,
            monitoredByPkg = monitoredByPkg,
            title = if (pickingForMihonQuickBlock) "Select Reader App" else "Add App",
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

    // Per-App Rule Editor Sheet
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

    // Schedule Editor Sheet
    if (showScheduleEditor) {
        ScheduleEditorBottomSheet(
            initialSchedule = editingSchedule,
            monitoredApps = uiState.monitoredApps,
            installedApps = uiState.installedApps,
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
private fun ScheduleListRow(
    schedule: ScheduleEntity,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val coralColor = if (isDark) OledColors.AuraCoral else Color(0xFFC25252)
    val mutedDay = if (isDark) OledColors.TextTertiary else Color(0xFFB5B8C0)
    val dayLetters = listOf("M", "T", "W", "T", "F", "S", "S")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = schedule.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (schedule.strictMode) {
                    Text(
                        text = "STRICT",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = coralColor
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${formatHourMinute(schedule.startHour, schedule.startMinute)} – ${formatHourMinute(schedule.endHour, schedule.endMinute)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    dayLetters.forEachIndexed { idx, letter ->
                        val active = (schedule.daysOfWeekMask and (1 shl idx)) != 0
                        Text(
                            text = letter,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (active) MaterialTheme.colorScheme.onSurface else mutedDay
                        )
                    }
                }
            }
        }

        EditorialSwitch(
            checked = schedule.enabled,
            onCheckedChange = onToggle,
            destructive = schedule.strictMode
        )
    }
}

@Composable
private fun MonitoredAppListRow(
    rule: MonitoredAppEntity,
    installedInfo: InstalledAppInfo?,
    onClick: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val coralColor = if (isDark) OledColors.AuraCoral else Color(0xFFC25252)

    val summary = remember(rule) {
        if (rule.alwaysExempt) {
            "Always exempt"
        } else {
            buildList {
                if (rule.quickBlocked) add("Blocked")
                if (rule.dailyTimeLimitMinutes > 0) add("${formatMinutes(rule.dailyTimeLimitMinutes)}/day")
                if (rule.dailyOpenLimit > 0) add("${rule.dailyOpenLimit} opens")
                if (rule.doomscrollNudgeMinutes > 0) add("${rule.doomscrollNudgeMinutes}m nudge")
                if (rule.mindfulPauseEnabled) add("Pause")
                if (isEmpty() && rule.isDistracting) add("Focus shield")
            }.joinToString(" · ").ifEmpty { "Tracked" }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppIconBadge(
            icon = installedInfo?.icon,
            appName = rule.displayName,
            size = 38.dp
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = rule.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = if (rule.quickBlocked) coralColor else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "Edit rule",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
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
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hairline = if (isDark) OledColors.BorderSubtle else OledColors.HairlineLight
    val cardBg = if (isDark) OledColors.CardSurface else Color.White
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
        containerColor = editorialSheetBackground(isDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        text = "Search apps",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                    unfocusedBorderColor = hairline,
                    focusedContainerColor = cardBg,
                    unfocusedContainerColor = cardBg
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .padding(bottom = 20.dp),
                shape = RoundedCornerShape(20.dp),
                color = cardBg,
                border = BorderStroke(0.5.dp, hairline)
            ) {
                LazyColumn(contentPadding = PaddingValues(vertical = 4.dp)) {
                    itemsIndexed(filtered, key = { _, app -> app.packageName }) { index, app ->
                        val alreadyMonitored = app.packageName in monitoredByPkg
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectApp(app) }
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppIconBadge(
                                icon = app.icon,
                                appName = app.displayName,
                                size = 36.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (app.isMihon || app.isSuggestedDistracting) {
                                    Text(
                                        text = if (app.isMihon) "Mihon" else "Suggested",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = if (alreadyMonitored) "Edit" else "Add",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (alreadyMonitored) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                        if (index < filtered.lastIndex) {
                            EditorialHairline(modifier = Modifier.padding(start = 64.dp, end = 16.dp))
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
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val coralColor = if (isDark) OledColors.AuraCoral else Color(0xFFC25252)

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
        containerColor = editorialSheetBackground(isDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppIconBadge(
                    icon = installedInfo?.icon,
                    appName = initialRule.displayName,
                    size = 42.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = initialRule.displayName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = initialRule.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Primary Toggles in one unified card
            SectionCard {
                RuleToggleRow(
                    title = "Quick Block",
                    subtitle = "Block immediately when opened",
                    checked = quickBlocked,
                    enabled = !alwaysExempt,
                    destructive = true,
                    onCheckedChange = { quickBlocked = it }
                )
                EditorialHairline(modifier = Modifier.padding(vertical = 12.dp))
                RuleToggleRow(
                    title = "Focus Sessions",
                    subtitle = "Include in focus blocks & distracting time",
                    checked = isDistracting,
                    enabled = !alwaysExempt,
                    onCheckedChange = { isDistracting = it }
                )
                EditorialHairline(modifier = Modifier.padding(vertical = 12.dp))
                RuleToggleRow(
                    title = "Mindful Pause",
                    subtitle = "Breathing check before opening",
                    checked = mindfulPauseEnabled,
                    enabled = !alwaysExempt,
                    onCheckedChange = { mindfulPauseEnabled = it }
                )
            }

            // Daily Time Limit
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorialKicker("DAILY TIME LIMIT")
                    Text(
                        text = if (dailyTimeLimitMinutes == 0) "Off" else formatMinutes(dailyTimeLimitMinutes),
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Slider(
                    value = dailyTimeLimitMinutes.toFloat(),
                    onValueChange = { raw ->
                        dailyTimeLimitMinutes = ((raw / 5f).roundToInt() * 5).coerceIn(0, 180)
                    },
                    enabled = !alwaysExempt,
                    valueRange = 0f..180f,
                    colors = SliderDefaults.colors(
                        thumbColor = if (isDark) OledColors.IvoryButton else Color(0xFF121417),
                        activeTrackColor = if (isDark) OledColors.IvoryButton else Color(0xFF121417),
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    timeLimitPresets.forEach { mins ->
                        EditorialChoicePill(
                            text = if (mins == 0) "Off" else "${mins}m",
                            selected = dailyTimeLimitMinutes == mins,
                            enabled = !alwaysExempt,
                            onClick = { dailyTimeLimitMinutes = mins }
                        )
                    }
                }
            }

            // Daily Open Limit
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorialKicker("DAILY OPEN LIMIT")
                    Text(
                        text = if (dailyOpenLimit == 0) "Off" else "$dailyOpenLimit / day",
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    openLimitPresets.forEach { opens ->
                        EditorialChoicePill(
                            text = if (opens == 0) "Off" else "$opens",
                            selected = dailyOpenLimit == opens,
                            enabled = !alwaysExempt,
                            onClick = { dailyOpenLimit = opens }
                        )
                    }
                }
            }

            // Continuous Doomscrolling Nudge
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorialKicker("CONTINUOUS NUDGE")
                    Text(
                        text = if (doomscrollNudgeMinutes == 0) "Off" else "${doomscrollNudgeMinutes}m",
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    nudgePresets.forEach { mins ->
                        EditorialChoicePill(
                            text = if (mins == 0) "Off" else "${mins}m",
                            selected = doomscrollNudgeMinutes == mins,
                            enabled = !alwaysExempt,
                            onClick = { doomscrollNudgeMinutes = mins }
                        )
                    }
                }
            }

            // Always Exempt
            SectionCard {
                RuleToggleRow(
                    title = "Always Exempt",
                    subtitle = "Never block, even in Strict Mode",
                    checked = alwaysExempt,
                    enabled = true,
                    onCheckedChange = { exempt ->
                        alwaysExempt = exempt
                        if (exempt) {
                            quickBlocked = false
                            isDistracting = false
                            mindfulPauseEnabled = false
                        }
                    }
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PrimaryPillButton(
                    text = "Save Rule",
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
                    }
                )
                if (isExisting) {
                    TextButton(onClick = onRemove) {
                        Text(
                            text = "Remove app",
                            style = MaterialTheme.typography.labelMedium,
                            color = coralColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RuleToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    destructive: Boolean = false,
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
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        EditorialSwitch(
            checked = checked,
            enabled = enabled,
            destructive = destructive,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditorBottomSheet(
    initialSchedule: ScheduleEntity?,
    monitoredApps: List<MonitoredAppEntity>,
    installedApps: List<InstalledAppInfo>,
    onDismiss: () -> Unit,
    onSave: (ScheduleEntity) -> Unit,
    onDelete: (() -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hairline = if (isDark) OledColors.BorderSubtle else OledColors.HairlineLight
    val cardBg = if (isDark) OledColors.CardSurface else Color.White
    val coralColor = if (isDark) OledColors.AuraCoral else Color(0xFFC25252)

    var name by remember(initialSchedule) { mutableStateOf(initialSchedule?.name ?: "Bedtime") }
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

    val installedByPkg = remember(installedApps) { installedApps.associateBy { it.packageName } }
    val dayLabels = listOf("M", "T", "W", "T", "F", "S", "S")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = editorialSheetBackground(isDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = if (initialSchedule == null) "New Schedule" else "Edit Schedule",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Quick Presets
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EditorialChoicePill(
                    text = "Bedtime 22:30–07:00",
                    selected = false,
                    onClick = {
                        name = "Bedtime"
                        startHour = 22; startMinute = 30; endHour = 7; endMinute = 0
                        daysMask = 0b1111111
                    }
                )
                EditorialChoicePill(
                    text = "Focus 09:00–12:00",
                    selected = false,
                    onClick = {
                        name = "Morning Focus"
                        startHour = 9; startMinute = 0; endHour = 12; endMinute = 0
                        daysMask = 0b0011111
                    }
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Schedule name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                    unfocusedBorderColor = hairline,
                    focusedContainerColor = cardBg,
                    unfocusedContainerColor = cardBg
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Time Window
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { pickingStartTime = true }
                            .padding(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EditorialKicker("STARTS")
                        Text(
                            text = formatHourMinute(startHour, startMinute),
                            style = MaterialTheme.typography.headlineMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .size(width = 0.5.dp, height = 38.dp)
                            .background(hairline)
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { pickingEndTime = true }
                            .padding(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EditorialKicker("ENDS")
                        Text(
                            text = formatHourMinute(endHour, endMinute),
                            style = MaterialTheme.typography.headlineMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Days of Week
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorialKicker("DAYS")
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Every day",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.clickable { daysMask = 0b1111111 }
                        )
                        Text(
                            text = "Weekdays",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        selected && isDark -> OledColors.IvoryButton
                                        selected -> Color(0xFF121417)
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                )
                                .clickable {
                                    val next = if (selected) daysMask and bit.inv() else daysMask or bit
                                    if (next != 0) daysMask = next
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = when {
                                    selected && isDark -> OledColors.IvoryOnButton
                                    selected -> Color(0xFFF6F5F0)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            // Strict Mode Switch
            SectionCard {
                RuleToggleRow(
                    title = "Strict Mode",
                    subtitle = "Locked window · 2m + phrase emergency escape",
                    checked = strictMode,
                    enabled = true,
                    destructive = true,
                    onCheckedChange = { strictMode = it }
                )
            }

            // Target Apps Scope
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKicker("SHIELDED APPS")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorialChoicePill(
                        text = "All distracting",
                        selected = !useCustomTargets,
                        onClick = { useCustomTargets = false }
                    )
                    EditorialChoicePill(
                        text = "Specific apps",
                        selected = useCustomTargets,
                        onClick = { useCustomTargets = true }
                    )
                }

                AnimatedVisibility(visible = useCustomTargets) {
                    val candidates = monitoredApps.filter { !it.alwaysExempt }
                    if (candidates.isEmpty()) {
                        Text(
                            text = "Add apps in Shield first to pick individual targets.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            candidates.forEach { app ->
                                val picked = app.packageName in selectedTargets
                                Surface(
                                    shape = CircleShape,
                                    color = when {
                                        picked && isDark -> OledColors.IvoryButton
                                        picked -> Color(0xFF121417)
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            selectedTargets = if (picked) {
                                                selectedTargets - app.packageName
                                            } else {
                                                selectedTargets + app.packageName
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        AppIconBadge(
                                            icon = installedByPkg[app.packageName]?.icon,
                                            appName = app.displayName,
                                            size = 22.dp
                                        )
                                        Text(
                                            text = app.displayName,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = when {
                                                picked && isDark -> OledColors.IvoryOnButton
                                                picked -> Color(0xFFF6F5F0)
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PrimaryPillButton(
                    text = "Save Schedule",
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
                    }
                )
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(
                            text = "Delete schedule",
                            style = MaterialTheme.typography.labelMedium,
                            color = coralColor
                        )
                    }
                }
            }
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
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge
            )
        },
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
                Text(
                    text = "Set",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

internal fun formatHourMinute(hour: Int, minute: Int): String =
    String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
