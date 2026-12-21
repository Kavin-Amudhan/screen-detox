package com.bepresent.local.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bepresent.local.data.usage.AppUsageStat
import com.bepresent.local.data.usage.HistoricalDayPoint
import com.bepresent.local.data.usage.InstalledAppInfo
import com.bepresent.local.ui.components.AppIconBadge
import com.bepresent.local.ui.components.DailyTrendBarChart
import com.bepresent.local.ui.components.HourlyUsageChart
import com.bepresent.local.ui.components.SectionCard
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import com.bepresent.local.viewmodel.MainUiState

private enum class InsightsRange(val label: String) {
    TODAY("Today"),
    DAYS_7("7D"),
    DAYS_30("30D")
}

@Composable
fun InsightsScreen(
    uiState: MainUiState,
    onOpenSettings: () -> Unit
) {
    var selectedRange by rememberSaveable { mutableStateOf(InsightsRange.TODAY) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hairline = if (isDark) OledColors.BorderSubtle else OledColors.HairlineLight
    val amberColor = if (isDark) OledColors.AuraAmber else Color(0xFFB57F2A)

    val installedByPkg = remember(uiState.installedApps) {
        uiState.installedApps.associateBy { it.packageName }
    }
    val distractingPkgs = remember(uiState.monitoredApps) {
        uiState.monitoredApps.filter { it.isDistracting && !it.alwaysExempt }.map { it.packageName }.toSet()
    }

    val hourlyMinutes = uiState.todayUsage?.hourlyMinutes ?: List(24) { 0 }
    val activeHistory: List<HistoricalDayPoint> = when (selectedRange) {
        InsightsRange.TODAY -> emptyList()
        InsightsRange.DAYS_7 -> uiState.history7d
        InsightsRange.DAYS_30 -> uiState.history30d
    }

    val topApps = uiState.todayUsage?.perAppUsage.orEmpty()
    val maxAppMillis = topApps.firstOrNull()?.totalTimeMillis?.coerceAtLeast(1L) ?: 1L

    val todayTotalMinutes = uiState.todayUsage?.totalMinutes ?: 0
    val todayDistractingMinutes = uiState.todayUsage?.distractingMinutes ?: 0
    val periodAvgMinutes = remember(activeHistory) {
        val nonZero = activeHistory.filter { it.totalMinutes > 0 }
        if (nonZero.isEmpty()) 0 else nonZero.sumOf { it.totalMinutes } / nonZero.size
    }
    val periodDaysOnGoal = remember(activeHistory, uiState.settings.dailyGoalMinutes) {
        activeHistory.count {
            it.goalMet || (it.totalMinutes > 0 && it.totalMinutes <= uiState.settings.dailyGoalMinutes)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Header + Sleek Segmented Pill Control
        item {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = "Insights",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )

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
                        InsightsRange.entries.forEach { range ->
                            val selected = selectedRange == range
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
                                    .clickable { selectedRange = range }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = range.label,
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

        // Compact Usage Access Nudge if missing
        if (!uiState.hasUsageAccess) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isDark) OledColors.CardSurface else Color.White,
                    border = BorderStroke(0.5.dp, amberColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenSettings)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(amberColor)
                        )
                        Text(
                            text = "Enable Usage Access to populate charts",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Hero Tabular Readout (cleanly on canvas above chart)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                EditorialKicker(
                    when (selectedRange) {
                        InsightsRange.TODAY -> "SCREEN TIME TODAY"
                        InsightsRange.DAYS_7 -> "7-DAY DAILY AVERAGE"
                        InsightsRange.DAYS_30 -> "30-DAY DAILY AVERAGE"
                    }
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = formatMinutes(
                            if (selectedRange == InsightsRange.TODAY) todayTotalMinutes else periodAvgMinutes
                        ),
                        style = MaterialTheme.typography.displayMedium.tabular(),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (selectedRange != InsightsRange.TODAY) {
                        Text(
                            text = "/ day",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 7.dp)
                        )
                    }
                }
                Text(
                    text = if (selectedRange == InsightsRange.TODAY) {
                        "${formatMinutes(todayDistractingMinutes)} distracting · ${formatMinutes(uiState.scoreBreakdown.estimatedMinutesSaved)} saved"
                    } else {
                        "$periodDaysOnGoal of ${activeHistory.size} days within ${formatMinutes(uiState.settings.dailyGoalMinutes)} goal"
                    },
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Interactive Chart Surface
        item {
            SectionCard {
                when (selectedRange) {
                    InsightsRange.TODAY -> {
                        HourlyUsageChart(
                            hourlyMinutes = hourlyMinutes,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    InsightsRange.DAYS_7, InsightsRange.DAYS_30 -> {
                        DailyTrendBarChart(
                            points = activeHistory,
                            goalMinutes = uiState.settings.dailyGoalMinutes,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Minimal 2×2 Metric Strip (single unified card with hairline grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKicker("TODAY'S SIGNALS")

                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MetricGridCell(
                            label = "PICKUPS",
                            value = uiState.todayPickups.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .width(0.5.dp)
                                .height(42.dp)
                                .background(hairline)
                        )
                        MetricGridCell(
                            label = "RESISTED",
                            value = uiState.todayStayPresentCount.toString(),
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 16.dp)
                        )
                    }

                    EditorialHairline(modifier = Modifier.padding(vertical = 14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MetricGridCell(
                            label = "FOCUS",
                            value = formatMinutes(uiState.todayFocusMinutes),
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .width(0.5.dp)
                                .height(42.dp)
                                .background(hairline)
                        )
                        MetricGridCell(
                            label = "SAVED",
                            value = formatMinutes(uiState.scoreBreakdown.estimatedMinutesSaved),
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 16.dp)
                        )
                    }
                }
            }
        }

        // Top Apps List (Real app icons + thin proportional usage bar)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorialKicker("TOP APPS TODAY")
                    if (topApps.isNotEmpty()) {
                        Text(
                            text = "${topApps.size} used",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                SectionCard {
                    if (topApps.isEmpty()) {
                        Text(
                            text = if (uiState.hasUsageAccess) {
                                "No app usage recorded yet today."
                            } else {
                                "Grant Usage Access in Settings to view per-app time."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val displayedApps = topApps.take(15)
                        displayedApps.forEachIndexed { index, stat ->
                            TopAppEditorialRow(
                                stat = stat,
                                installedInfo = installedByPkg[stat.packageName],
                                isDistracting = stat.packageName in distractingPkgs,
                                relativeFraction = (stat.totalTimeMillis.toFloat() / maxAppMillis.toFloat())
                                    .coerceIn(0.03f, 1f)
                            )
                            if (index < displayedApps.lastIndex) {
                                EditorialHairline(modifier = Modifier.padding(start = 48.dp, top = 12.dp, bottom = 12.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricGridCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                letterSpacing = 1.2.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.tabular(),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun TopAppEditorialRow(
    stat: AppUsageStat,
    installedInfo: InstalledAppInfo?,
    isDistracting: Boolean,
    relativeFraction: Float
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val barColor = when {
        isDistracting && isDark -> OledColors.AuraCoral
        isDistracting -> Color(0xFFC25252)
        isDark -> OledColors.AuraCyan
        else -> Color(0xFF2A7A5F)
    }
    val timeLabel = if (stat.totalMinutes > 0) formatMinutes(stat.totalMinutes) else "<1m"
    val openLabel = if (stat.openCount == 1) "1 open" else "${stat.openCount} opens"

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppIconBadge(
            icon = installedInfo?.icon,
            appName = stat.displayName,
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stat.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "· $openLabel",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(relativeFraction)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(barColor.copy(alpha = 0.82f))
                )
            }
        }
    }
}
