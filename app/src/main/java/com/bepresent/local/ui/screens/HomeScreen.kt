package com.bepresent.local.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bepresent.local.R
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.ui.components.AppIconBadge
import com.bepresent.local.ui.components.ProgressOrb
import com.bepresent.local.ui.components.ScoreBreakdownCard
import com.bepresent.local.ui.components.SectionCard
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import com.bepresent.local.viewmodel.GuardedAppLiveStatus
import com.bepresent.local.viewmodel.MainUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: MainUiState,
    onUpsertMonitoredApp: (MonitoredAppEntity) -> Unit,
    onRemoveMonitoredApp: (String) -> Unit,
    onOpenApps: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    var showScoreBreakdownSheet by rememberSaveable { mutableStateOf(false) }
    var editingAppStatus by remember { mutableStateOf<GuardedAppLiveStatus?>(null) }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hairline = if (isDark) OledColors.BorderSubtle else OledColors.HairlineLight
    val cardBg = if (isDark) OledColors.CardSurface else Color.White
    val sageColor = if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)
    val amberColor = if (isDark) OledColors.AuraAmber else Color(0xFFB57F2A)
    val coralColor = if (isDark) OledColors.AuraCoral else Color(0xFFC25252)

    val todayUsedMinutes = uiState.todayUsage?.totalMinutes ?: 0
    val goalMinutes = uiState.settings.dailyGoalMinutes.coerceAtLeast(30)
    val goalFraction = (todayUsedMinutes.toFloat() / goalMinutes.toFloat()).coerceIn(0f, 1.25f)
    val animatedProgress by animateFloatAsState(
        targetValue = goalFraction.coerceAtMost(1f),
        animationSpec = tween(durationMillis = 550),
        label = "home_goal_progress"
    )

    val needsSetup = !uiState.hasUsageAccess || !uiState.hasOverlayPermission

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Minimal Editorial Header: BePresent wordmark + Streak pill + Settings gear
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(28.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF090B0E),
                        border = BorderStroke(0.5.dp, hairline)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_foreground),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Text(
                        text = "BePresent",
                        style = MaterialTheme.typography.titleLarge.copy(letterSpacing = (-0.3).sp),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Compact Streak Pill
                    Surface(
                        shape = CircleShape,
                        color = cardBg,
                        border = BorderStroke(0.5.dp, hairline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = "Streak",
                                tint = amberColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${uiState.currentStreak}d",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Sleek Top-Right Settings Gear
                    Surface(
                        shape = CircleShape,
                        color = cardBg,
                        border = BorderStroke(0.5.dp, hairline),
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onOpenSettings)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Settings",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // One-tap Turn on BePresent card ONLY when a core permission is missing
        if (needsSetup) {
            item {
                val missingText = if (!uiState.hasUsageAccess) {
                    "Tap to allow seeing app usage"
                } else {
                    "Tap to allow showing the breathing screen"
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = amberColor.copy(alpha = if (isDark) 0.12f else 0.10f),
                    border = BorderStroke(0.5.dp, amberColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            if (!uiState.hasUsageAccess) {
                                openUsageAccessSettings(context)
                            } else {
                                openOverlaySettings(context)
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(amberColor)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Turn on BePresent",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = missingText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = amberColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Hero Centerpiece: Refined Presence Halo
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                ProgressOrb(
                    score = uiState.scoreBreakdown.totalScore,
                    statusLabel = uiState.scoreBreakdown.statusLabel,
                    onClick = { showScoreBreakdownSheet = true }
                )
            }
        }

        // Today's Screen Time Strip
        item {
            val isOverGoal = todayUsedMinutes > goalMinutes
            val barColor = when {
                isOverGoal -> coralColor
                goalFraction >= 0.85f -> amberColor
                else -> sageColor
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKicker("TODAY'S SCREEN TIME")

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = formatMinutes(todayUsedMinutes),
                            style = MaterialTheme.typography.displaySmall.tabular(),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "/ ${formatMinutes(goalMinutes)} goal",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 5.dp)
                        )
                    }

                    if (isOverGoal) {
                        Text(
                            text = "+${formatMinutes(todayUsedMinutes - goalMinutes)} over",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = coralColor,
                            modifier = Modifier.padding(bottom = 5.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress.coerceAtLeast(if (todayUsedMinutes > 0) 0.02f else 0f))
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(barColor)
                    )
                }
            }
        }

        // Guarded Today Unified Card (real icons + live time/open bars)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorialKicker("GUARDED TODAY")
                    Text(
                        text = "Edit all",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onOpenApps)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                SectionCard {
                    if (uiState.perAppLiveLimits.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenApps)
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Add apps to guard in the Apps tab",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        uiState.perAppLiveLimits.forEachIndexed { index, status ->
                            GuardedTodayRow(
                                status = status,
                                onClick = { editingAppStatus = status }
                            )
                            if (index < uiState.perAppLiveLimits.lastIndex) {
                                EditorialHairline(
                                    modifier = Modifier.padding(start = 48.dp, top = 13.dp, bottom = 13.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quiet 3-Column Hairline Footer: Pickups | Stayed Present | Saved
        item {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                EditorialHairline()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuietStatColumn(
                        value = uiState.todayPickups.toString(),
                        label = "PICKUPS",
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .height(28.dp)
                            .background(hairline)
                    )
                    QuietStatColumn(
                        value = uiState.todayStayPresentCount.toString(),
                        label = "STAYED PRESENT",
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .height(28.dp)
                            .background(hairline)
                    )
                    QuietStatColumn(
                        value = formatMinutes(uiState.scoreBreakdown.estimatedMinutesSaved),
                        label = "SAVED",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // Score Breakdown Modal Sheet
    if (showScoreBreakdownSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showScoreBreakdownSheet = false },
            sheetState = sheetState,
            containerColor = editorialSheetBackground(isDark)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                ScoreBreakdownCard(breakdown = uiState.scoreBreakdown)
            }
        }
    }

    // Quick 3-Row App Limit Editor right from Home
    editingAppStatus?.let { status ->
        GuardedAppLimitSheet(
            initialRule = status.entity,
            icon = status.icon,
            breathCycles = uiState.settings.pauseBreathCycles,
            isExisting = true,
            onDismiss = { editingAppStatus = null },
            onSave = { updated ->
                onUpsertMonitoredApp(updated)
                editingAppStatus = null
            },
            onRemove = {
                onRemoveMonitoredApp(status.entity.packageName)
                editingAppStatus = null
            }
        )
    }
}

@Composable
private fun GuardedTodayRow(
    status: GuardedAppLiveStatus,
    onClick: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sageColor = if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)
    val amberColor = if (isDark) OledColors.AuraAmber else Color(0xFFB57F2A)
    val coralColor = if (isDark) OledColors.AuraCoral else Color(0xFFC25252)

    val entity = status.entity
    val timeRatio = if (entity.dailyTimeLimitMinutes > 0) {
        (status.usedMinutes.toFloat() / entity.dailyTimeLimitMinutes.toFloat()).coerceIn(0f, 1f)
    } else if (entity.dailyOpenLimit > 0) {
        (status.openCount.toFloat() / entity.dailyOpenLimit.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val barColor = when {
        status.isLimitReached -> amberColor
        timeRatio >= 0.85f -> amberColor
        else -> sageColor
    }

    val timeSummary = if (entity.dailyTimeLimitMinutes > 0) {
        "${formatMinutes(status.usedMinutes)} / ${formatMinutes(entity.dailyTimeLimitMinutes)}"
    } else {
        formatMinutes(status.usedMinutes)
    }
    val openSummary = if (entity.dailyOpenLimit > 0) {
        "${status.openCount} / ${entity.dailyOpenLimit} opens"
    } else {
        "${status.openCount} opens"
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
            appName = entity.displayName,
            size = 36.dp
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = entity.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (status.hasActiveTempAccess) {
                        Surface(
                            shape = CircleShape,
                            color = sageColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "5m pass",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = sageColor,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    } else if (status.isLimitReached) {
                        Surface(
                            shape = CircleShape,
                            color = amberColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Limit hit",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (status.isTimeLimitReached) coralColor else amberColor,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = timeSummary,
                        style = MaterialTheme.typography.titleSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = openSummary,
                        style = MaterialTheme.typography.bodySmall.tabular().copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                if (timeRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(timeRatio.coerceAtLeast(0.03f))
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(barColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuietStatColumn(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.tabular(),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                letterSpacing = 1.1.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
