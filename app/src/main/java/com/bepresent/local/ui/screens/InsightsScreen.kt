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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bepresent.local.data.usage.AppUsageStat
import com.bepresent.local.data.usage.HistoricalDayPoint
import com.bepresent.local.data.usage.InstalledAppInfo
import com.bepresent.local.ui.components.DailyTrendBarChart
import com.bepresent.local.ui.components.HourlyUsageChart
import com.bepresent.local.ui.components.SectionCard
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.viewmodel.MainUiState
import java.util.Locale

private enum class InsightsRange(val label: String) {
    TODAY("Today"),
    DAYS_7("7 Days"),
    DAYS_30("30 Days")
}

@Composable
fun InsightsScreen(
    uiState: MainUiState,
    onOpenSettings: () -> Unit
) {
    var selectedRange by rememberSaveable { mutableStateOf(InsightsRange.TODAY) }

    val installedByPkg = remember(uiState.installedApps) {
        uiState.installedApps.associateBy { it.packageName }
    }
    val distractingPkgs = remember(uiState.monitoredApps) {
        uiState.monitoredApps.filter { it.isDistracting && !it.alwaysExempt }.map { it.packageName }.toSet()
    }

    val hourlyMinutes = uiState.todayUsage?.hourlyMinutes ?: List(24) { 0 }
    val peakHourEntry = remember(hourlyMinutes) {
        hourlyMinutes.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0 }
    }

    val activeHistory: List<HistoricalDayPoint> = when (selectedRange) {
        InsightsRange.TODAY -> emptyList()
        InsightsRange.DAYS_7 -> uiState.history7d
        InsightsRange.DAYS_30 -> uiState.history30d
    }

    val topApps = uiState.todayUsage?.perAppUsage.orEmpty()
    val maxAppMillis = topApps.firstOrNull()?.totalTimeMillis?.coerceAtLeast(1L) ?: 1L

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
                    text = "Insights",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Local usage patterns, presence wins, and daily progress.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Segmented Toggle: Today | 7 Days | 30 Days
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    InsightsRange.entries.forEach { range ->
                        val selected = selectedRange == range
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) OledColors.AuraCyan.copy(alpha = 0.18f) else Color.Transparent
                                )
                                .clickable { selectedRange = range }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = range.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) OledColors.AuraCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Usage Access Missing Banner
        if (!uiState.hasUsageAccess) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = OledColors.AuraAmber.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, OledColors.AuraAmber.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenSettings)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = OledColors.AuraAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Grant Usage Access in Settings to view exact hourly charts and top app screen time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Chart Card (HourlyUsageChart for Today, DailyTrendBarChart for 7d/30d)
        item {
            SectionCard {
                when (selectedRange) {
                    InsightsRange.TODAY -> {
                        val totalMins = uiState.todayUsage?.totalMinutes ?: 0
                        val distractingMins = uiState.todayUsage?.distractingMinutes ?: 0

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(
                                    text = "Hourly Activity (Today)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${formatMinutes(totalMins)} total • ${formatMinutes(distractingMins)} distracting",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (peakHourEntry != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = OledColors.AuraBlue.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "Peak %02d:00 (%dm)",
                                            peakHourEntry.index,
                                            peakHourEntry.value
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OledColors.AuraBlue,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        HourlyUsageChart(
                            hourlyMinutes = hourlyMinutes,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    InsightsRange.DAYS_7, InsightsRange.DAYS_30 -> {
                        val nonZeroDays = activeHistory.filter { it.totalMinutes > 0 }
                        val avgMinutes = if (nonZeroDays.isNotEmpty()) {
                            nonZeroDays.sumOf { it.totalMinutes } / nonZeroDays.size
                        } else {
                            0
                        }
                        val daysMet = activeHistory.count {
                            it.goalMet || (it.totalMinutes > 0 && it.totalMinutes <= uiState.settings.dailyGoalMinutes)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(
                                    text = if (selectedRange == InsightsRange.DAYS_7) {
                                        "7-Day Screen Time Trend"
                                    } else {
                                        "30-Day Screen Time Trend"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Daily avg ${formatMinutes(avgMinutes)} • Goal ${formatMinutes(uiState.settings.dailyGoalMinutes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = OledColors.AuraCyan.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = "$daysMet/${activeHistory.size} on goal",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = OledColors.AuraCyan,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        DailyTrendBarChart(
                            points = activeHistory,
                            goalMinutes = uiState.settings.dailyGoalMinutes,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Summary Metric Cards (2x2 Grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Presence Summary",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    InsightMetricCard(
                        icon = Icons.Rounded.PhoneAndroid,
                        accent = OledColors.AuraBlue,
                        title = "Phone Pickups",
                        value = uiState.todayPickups.toString(),
                        caption = "unlocks today",
                        modifier = Modifier.weight(1f)
                    )
                    InsightMetricCard(
                        icon = Icons.Rounded.AutoAwesome,
                        accent = OledColors.AuraCyan,
                        title = "\"Stay Present\" Wins",
                        value = uiState.todayStayPresentCount.toString(),
                        caption = "mindful exits today",
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    InsightMetricCard(
                        icon = Icons.Rounded.CenterFocusStrong,
                        accent = OledColors.AuraViolet,
                        title = "Focus Completed",
                        value = formatMinutes(uiState.todayFocusMinutes),
                        caption = "deep focus today",
                        modifier = Modifier.weight(1f)
                    )
                    InsightMetricCard(
                        icon = Icons.Rounded.HourglassBottom,
                        accent = OledColors.AuraAmber,
                        title = "Est. Time Saved",
                        value = formatMinutes(uiState.scoreBreakdown.estimatedMinutesSaved),
                        caption = "vs ${formatMinutes(uiState.settings.baselineDailyMinutes)} baseline",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Top Apps Usage List
        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Top Apps Today",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${topApps.size} used",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (topApps.isEmpty()) {
                    Text(
                        text = if (uiState.hasUsageAccess) {
                            "No significant app usage recorded yet today."
                        } else {
                            "Enable Usage Access in Settings to see per-app usage and open counts."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val displayedApps = topApps.take(15)
                    displayedApps.forEachIndexed { index, stat ->
                        TopAppUsageRow(
                            stat = stat,
                            installedInfo = installedByPkg[stat.packageName],
                            isDistracting = stat.packageName in distractingPkgs,
                            relativeFraction = (stat.totalTimeMillis.toFloat() / maxAppMillis.toFloat()).coerceIn(0.03f, 1f)
                        )
                        if (index < displayedApps.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 10.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightMetricCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(accent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TopAppUsageRow(
    stat: AppUsageStat,
    installedInfo: InstalledAppInfo?,
    isDistracting: Boolean,
    relativeFraction: Float
) {
    val timeLabel = if (stat.totalMinutes > 0) formatMinutes(stat.totalMinutes) else "<1m"
    val openLabel = if (stat.openCount == 1) "1 open" else "${stat.openCount} opens"
    val barColor = if (isDistracting) OledColors.AuraCoral else OledColors.AuraCyan

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppIconBadge(
                icon = installedInfo?.icon,
                displayName = stat.displayName,
                packageKey = stat.packageName,
                size = 38.dp
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stat.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isDistracting) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = OledColors.AuraCoral.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Distracting",
                                style = MaterialTheme.typography.labelSmall,
                                color = OledColors.AuraCoral,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = openLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = timeLabel,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(relativeFraction)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(barColor.copy(alpha = 0.85f))
            )
        }
    }
}
