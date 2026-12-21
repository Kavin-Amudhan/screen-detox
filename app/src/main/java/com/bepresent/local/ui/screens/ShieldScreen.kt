package com.bepresent.local.ui.screens

import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.data.usage.InstalledAppInfo
import com.bepresent.local.data.usage.UsageStatsRepository
import com.bepresent.local.ui.components.AppIconBadge
import com.bepresent.local.ui.components.PrimaryPillButton
import com.bepresent.local.ui.components.SectionCard
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import com.bepresent.local.viewmodel.GuardedAppLiveStatus
import com.bepresent.local.viewmodel.MainUiState

@Composable
fun ShieldScreen(
    uiState: MainUiState,
    onUpsertMonitoredApp: (MonitoredAppEntity) -> Unit,
    onRemoveMonitoredApp: (String) -> Unit
) {
    var showAppPicker by remember { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<Pair<MonitoredAppEntity, Drawable?>?>(null) }

    val installedByPkg = remember(uiState.installedApps) {
        uiState.installedApps.associateBy { it.packageName }
    }
    val monitoredByPkg = remember(uiState.monitoredApps) {
        uiState.monitoredApps.associateBy { it.packageName }
    }
    val breathCycles = uiState.settings.pauseBreathCycles

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Header + Plain-English 1-Line Subtitle
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Guarded Apps",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Pauses you with $breathCycles slow breaths before opening · Banking apps are never touched.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Unified Guarded Apps List
        item {
            SectionCard {
                if (uiState.perAppLiveLimits.isEmpty()) {
                    Text(
                        text = "No guarded apps yet. Tap below to choose an app.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    uiState.perAppLiveLimits.forEachIndexed { index, status ->
                        GuardedAppRow(
                            status = status,
                            breathCycles = breathCycles,
                            onClick = {
                                editingApp = status.entity to (status.icon ?: installedByPkg[status.entity.packageName]?.icon)
                            }
                        )
                        if (index < uiState.perAppLiveLimits.lastIndex) {
                            EditorialHairline(
                                modifier = Modifier.padding(start = 50.dp, top = 13.dp, bottom = 13.dp)
                            )
                        }
                    }
                }
            }
        }

        // Clean Primary CTA to Guard Another App
        item {
            PrimaryPillButton(
                text = "+ Guard Another App",
                onClick = { showAppPicker = true }
            )
        }
    }

    // Searchable App Picker Bottom Sheet (banking/payment/system apps already filtered out)
    if (showAppPicker) {
        AppPickerBottomSheet(
            installedApps = uiState.installedApps,
            monitoredByPkg = monitoredByPkg,
            onDismiss = { showAppPicker = false },
            onSelectApp = { appInfo ->
                showAppPicker = false
                val existing = monitoredByPkg[appInfo.packageName]
                val initial = existing ?: MonitoredAppEntity(
                    packageName = appInfo.packageName,
                    displayName = appInfo.displayName,
                    quickBlocked = false,
                    isDistracting = true,
                    mindfulPauseEnabled = true,
                    dailyTimeLimitMinutes = 45,
                    dailyOpenLimit = 10,
                    doomscrollNudgeMinutes = 0,
                    alwaysExempt = false
                )
                editingApp = initial to appInfo.icon
            }
        )
    }

    // Dead-Simple 3-Row App Limit Editor Bottom Sheet
    editingApp?.let { (rule, icon) ->
        GuardedAppLimitSheet(
            initialRule = rule,
            icon = icon,
            breathCycles = breathCycles,
            isExisting = rule.packageName in monitoredByPkg,
            onDismiss = { editingApp = null },
            onSave = { updated ->
                onUpsertMonitoredApp(updated)
                editingApp = null
            },
            onRemove = {
                onRemoveMonitoredApp(rule.packageName)
                editingApp = null
            }
        )
    }
}

@Composable
private fun GuardedAppRow(
    status: GuardedAppLiveStatus,
    breathCycles: Int,
    onClick: () -> Unit
) {
    val rule = status.entity
    val summary = remember(rule, breathCycles) {
        buildList {
            if (rule.dailyTimeLimitMinutes > 0) add("${formatMinutes(rule.dailyTimeLimitMinutes)}/day")
            if (rule.dailyOpenLimit > 0) add("${rule.dailyOpenLimit} opens")
            if (rule.mindfulPauseEnabled) add("$breathCycles-breath wait")
        }.joinToString(" · ").ifEmpty { "No limits set" }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppIconBadge(
            icon = status.icon,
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "Edit limits",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun GuardedAppLimitSheet(
    initialRule: MonitoredAppEntity,
    icon: Drawable?,
    breathCycles: Int,
    isExisting: Boolean,
    onDismiss: () -> Unit,
    onSave: (MonitoredAppEntity) -> Unit,
    onRemove: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val coralColor = if (isDark) OledColors.AuraCoral else Color(0xFFC25252)

    var dailyTimeLimitMinutes by remember(initialRule) { mutableIntStateOf(initialRule.dailyTimeLimitMinutes) }
    var dailyOpenLimit by remember(initialRule) { mutableIntStateOf(initialRule.dailyOpenLimit) }
    var mindfulPauseEnabled by remember(initialRule) { mutableStateOf(initialRule.mindfulPauseEnabled) }

    val timePresets = listOf(30 to "30m", 45 to "45m", 60 to "1h", 90 to "1h 30m", 0 to "Off")
    val openPresets = listOf(5 to "5", 10 to "10", 15 to "15", 20 to "20", 0 to "Off")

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
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // App Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppIconBadge(
                    icon = icon,
                    appName = initialRule.displayName,
                    size = 42.dp
                )
                Text(
                    text = initialRule.displayName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Row 1: Daily Time Limit
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Daily Time Limit",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (dailyTimeLimitMinutes == 0) "Off" else formatMinutes(dailyTimeLimitMinutes),
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    timePresets.forEach { (minutes, label) ->
                        EditorialChoicePill(
                            text = label,
                            selected = dailyTimeLimitMinutes == minutes,
                            onClick = { dailyTimeLimitMinutes = minutes }
                        )
                    }
                }
            }

            // Row 2: Daily Opens Limit
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Daily Opens Limit",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (dailyOpenLimit == 0) "Off" else "$dailyOpenLimit opens",
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    openPresets.forEach { (opens, label) ->
                        EditorialChoicePill(
                            text = label,
                            selected = dailyOpenLimit == opens,
                            onClick = { dailyOpenLimit = opens }
                        )
                    }
                }
            }

            // Row 3: Breathing Wait Before Opening
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Breathing Wait Before Opening",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$breathCycles slow breaths before opening",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    EditorialSwitch(
                        checked = mindfulPauseEnabled,
                        onCheckedChange = { mindfulPauseEnabled = it }
                    )
                }
            }

            // Plain explanation of 2-min -> 5-min limit rule
            Text(
                text = "Over the limit? Wait 2 minutes for 5 extra minutes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Save + Stop guarding actions
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PrimaryPillButton(
                    text = "Save",
                    onClick = {
                        onSave(
                            initialRule.copy(
                                dailyTimeLimitMinutes = dailyTimeLimitMinutes,
                                dailyOpenLimit = dailyOpenLimit,
                                mindfulPauseEnabled = mindfulPauseEnabled,
                                isDistracting = true,
                                quickBlocked = false,
                                alwaysExempt = false,
                                doomscrollNudgeMinutes = 0
                            )
                        )
                    }
                )
                if (isExisting) {
                    TextButton(onClick = onRemove) {
                        Text(
                            text = "Stop guarding",
                            style = MaterialTheme.typography.labelMedium,
                            color = coralColor
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPickerBottomSheet(
    installedApps: List<InstalledAppInfo>,
    monitoredByPkg: Map<String, MonitoredAppEntity>,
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
            compareByDescending<InstalledAppInfo> {
                it.packageName == UsageStatsRepository.PKG_INSTAGRAM ||
                    it.packageName == UsageStatsRepository.PKG_YOUTUBE ||
                    it.isMihon ||
                    UsageStatsRepository.isRedditPackage(it.packageName, it.displayName)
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Guard Another App",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Banking, UPI, and essential apps are automatically hidden.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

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
                if (filtered.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No matching apps found",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(vertical = 4.dp)) {
                        itemsIndexed(filtered, key = { _, app -> app.packageName }) { index, app ->
                            val alreadyGuarded = app.packageName in monitoredByPkg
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
                                Text(
                                    text = app.displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (alreadyGuarded) "Edit" else "Guard",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (alreadyGuarded) {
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
}
