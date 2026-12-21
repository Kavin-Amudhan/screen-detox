package com.bepresent.local.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bepresent.local.data.usage.HistoricalDayPoint
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import kotlin.math.ceil

/**
 * Minimal editorial bar chart for 7-day and 30-day screen time trends.
 * Tap any bar to highlight it and inspect exact day totals at top right.
 */
@Composable
fun DailyTrendBarChart(
    points: List<HistoricalDayPoint>,
    goalMinutes: Int,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val safeGoal = goalMinutes.coerceAtLeast(30)
    var selectedIndex by remember(points.size) { mutableIntStateOf(points.lastIndex.coerceAtLeast(-1)) }

    val animProgress = remember(points) { Animatable(0f) }
    LaunchedEffect(points) {
        animProgress.snapTo(0f)
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
        )
    }

    val hairlineColor = if (isDark) Color(0x10FFFFFF) else Color(0x10000000)
    val zeroStubColor = if (isDark) Color(0x1AFFFFFF) else Color(0x18000000)
    val goalLineColor = if (isDark) Color(0x66F3F3EF) else Color(0x55121417)
    val onGoalColor = if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)
    val overGoalColor = if (isDark) OledColors.AuraCoral else Color(0xFFC25252)
    val distractingOverlayColor = if (isDark) OledColors.AuraViolet else Color(0xFF6A5E8F)
    val labelMuted = if (isDark) OledColors.TextTertiary else Color(0xFF8B909B)

    Column(modifier = modifier.fillMaxWidth()) {
        if (points.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "History will appear once usage is recorded",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            return
        }

        val activeIdx = selectedIndex.coerceIn(0, points.lastIndex)
        val activePoint = points[activeIdx]

        // Quiet editorial header: goal context on left, tapped day readout on right
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column {
                Text(
                    text = "DAILY TREND",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Goal · ${formatMinutes(safeGoal)}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = labelMuted
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${activePoint.shortLabel} · ${formatMinutes(activePoint.totalMinutes)}",
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                val subtitle = if (activePoint.distractingMinutes > 0) {
                    "${formatMinutes(activePoint.distractingMinutes)} distracting"
                } else if (activePoint.totalMinutes <= safeGoal) {
                    "Within goal"
                } else {
                    "Over goal"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = if (activePoint.totalMinutes <= safeGoal) onGoalColor else overGoalColor
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        val rawMax = maxOf(
            points.maxOfOrNull { it.totalMinutes } ?: 0,
            safeGoal
        )
        val chartMaxMinutes = run {
            val padded = (rawMax * 1.15f).toInt().coerceAtLeast(60)
            val step = if (padded > 180) 60 else 30
            ceil(padded / step.toFloat()).toInt() * step
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            Column(
                modifier = Modifier
                    .height(152.dp)
                    .width(34.dp)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = formatMinutes(chartMaxMinutes),
                    style = MaterialTheme.typography.bodySmall.tabular().copy(fontSize = 10.sp),
                    color = labelMuted
                )
                Text(
                    text = formatMinutes(chartMaxMinutes / 2),
                    style = MaterialTheme.typography.bodySmall.tabular().copy(fontSize = 10.sp),
                    color = labelMuted
                )
                Text(
                    text = "0m",
                    style = MaterialTheme.typography.bodySmall.tabular().copy(fontSize = 10.sp),
                    color = labelMuted
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .pointerInput(points) {
                            detectTapGestures { tapOffset ->
                                if (points.isNotEmpty() && size.width > 0) {
                                    val slotWidth = size.width.toFloat() / points.size.toFloat()
                                    selectedIndex = (tapOffset.x / slotWidth)
                                        .toInt()
                                        .coerceIn(0, points.lastIndex)
                                }
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@Canvas

                    val count = points.size
                    val slotWidth = w / count.toFloat()
                    val barFraction = if (count <= 10) 0.42f else 0.56f
                    val barWidth = (slotWidth * barFraction).coerceIn(3.dp.toPx(), 18.dp.toPx())
                    val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

                    // Whisper-thin horizontal reference hairlines
                    listOf(0f, 0.5f, 1f).forEach { ratio ->
                        drawLine(
                            color = hairlineColor,
                            start = Offset(0f, h * ratio),
                            end = Offset(w, h * ratio),
                            strokeWidth = 0.75.dp.toPx()
                        )
                    }

                    // Slim matte bars
                    points.forEachIndexed { idx, pt ->
                        val xLeft = idx * slotWidth + (slotWidth - barWidth) / 2f
                        val isSelected = idx == activeIdx
                        val totalRatio = (pt.totalMinutes.toFloat() / chartMaxMinutes.toFloat())
                            .coerceIn(0f, 1f) * animProgress.value
                        val barHeight = (h * totalRatio).coerceAtLeast(
                            if (pt.totalMinutes > 0) 3.dp.toPx() else 0f
                        )

                        if (barHeight > 0f) {
                            val topY = h - barHeight
                            val baseTone = if (pt.totalMinutes <= safeGoal) onGoalColor else overGoalColor
                            val barColor = if (isSelected) baseTone else baseTone.copy(alpha = 0.40f)

                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(xLeft, topY),
                                size = Size(barWidth, barHeight),
                                cornerRadius = corner
                            )

                            // Subtle distracting share indicator at the base of the bar
                            val clampedDistracting = pt.distractingMinutes.coerceIn(0, pt.totalMinutes)
                            if (clampedDistracting > 0) {
                                val distH = (h * (clampedDistracting.toFloat() / chartMaxMinutes.toFloat()) * animProgress.value)
                                    .coerceIn(2.dp.toPx(), barHeight)
                                drawRoundRect(
                                    color = distractingOverlayColor.copy(alpha = if (isSelected) 0.55f else 0.25f),
                                    topLeft = Offset(xLeft, h - distH),
                                    size = Size(barWidth, distH),
                                    cornerRadius = corner
                                )
                            }
                        } else {
                            drawRoundRect(
                                color = zeroStubColor,
                                topLeft = Offset(xLeft, h - 2.dp.toPx()),
                                size = Size(barWidth, 2.dp.toPx()),
                                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                            )
                        }
                    }

                    // Delicate dashed goal line
                    val goalRatio = (safeGoal.toFloat() / chartMaxMinutes.toFloat()).coerceIn(0f, 1f)
                    val goalY = h * (1f - goalRatio)
                    drawLine(
                        color = goalLineColor,
                        start = Offset(0f, goalY),
                        end = Offset(w, goalY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (points.size <= 10) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        points.forEachIndexed { idx, pt ->
                            val isSelected = idx == activeIdx
                            Text(
                                text = pt.shortLabel,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall.tabular().copy(
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    labelMuted
                                },
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    val labelIndices = listOf(
                        0,
                        points.size / 4,
                        points.size / 2,
                        (points.size * 3) / 4,
                        points.lastIndex
                    ).distinct()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        labelIndices.forEach { idx ->
                            Text(
                                text = points[idx].shortLabel,
                                style = MaterialTheme.typography.bodySmall.tabular().copy(fontSize = 10.sp),
                                color = labelMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Minimal 24-hour editorial bar chart highlighting peak hours today.
 * Tap any hour bar to inspect exact hour and minutes at top right.
 */
@Composable
fun HourlyUsageChart(
    hourlyMinutes: List<Int>,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val buckets = remember(hourlyMinutes) {
        List(24) { hour -> hourlyMinutes.getOrElse(hour) { 0 }.coerceAtLeast(0) }
    }
    val peakMinutes = buckets.maxOrNull() ?: 0
    val peakHour = if (peakMinutes > 0) buckets.indexOfFirst { it == peakMinutes } else -1

    var selectedHour by remember(hourlyMinutes) { mutableIntStateOf(peakHour) }

    val animProgress = remember(hourlyMinutes) { Animatable(0f) }
    LaunchedEffect(hourlyMinutes) {
        animProgress.snapTo(0f)
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 540, easing = FastOutSlowInEasing)
        )
    }

    val hairlineColor = if (isDark) Color(0x10FFFFFF) else Color(0x10000000)
    val zeroStubColor = if (isDark) Color(0x1AFFFFFF) else Color(0x18000000)
    val baseBarColor = if (isDark) OledColors.AuraBlue else Color(0xFF4A67B0)
    val peakBarColor = if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)
    val heavyBarColor = if (isDark) OledColors.AuraAmber else Color(0xFFB57F2A)
    val labelMuted = if (isDark) OledColors.TextTertiary else Color(0xFF8B909B)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column {
                Text(
                    text = "HOURLY RHYTHM",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (peakMinutes > 0) {
                        "Peak · ${formatHourShort(peakHour)}"
                    } else {
                        "Today"
                    },
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = labelMuted
                )
            }

            if (selectedHour in 0..23 && buckets[selectedHour] > 0) {
                val mins = buckets[selectedHour]
                val isPeak = selectedHour == peakHour
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${formatHourShort(selectedHour)} · ${formatMinutes(mins)}",
                        style = MaterialTheme.typography.titleSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isPeak) "Peak hour" else "${formatHourShort(selectedHour)} – ${formatHourShort((selectedHour + 1) % 24)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = if (isPeak) peakBarColor else labelMuted
                    )
                }
            } else {
                Text(
                    text = "0m",
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    color = labelMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        val scaleMax = maxOf(peakMinutes, 30)

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
                .pointerInput(buckets) {
                    detectTapGestures { tapOffset ->
                        if (size.width > 0) {
                            val slotW = size.width / 24f
                            selectedHour = (tapOffset.x / slotW).toInt().coerceIn(0, 23)
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val slotW = w / 24f
            val barW = (slotW * 0.54f).coerceIn(3.dp.toPx(), 10.dp.toPx())
            val corner = CornerRadius(barW / 2f, barW / 2f)

            listOf(0f, 0.5f, 1f).forEach { r ->
                drawLine(
                    color = hairlineColor,
                    start = Offset(0f, h * r),
                    end = Offset(w, h * r),
                    strokeWidth = 0.75.dp.toPx()
                )
            }

            buckets.forEachIndexed { hour, mins ->
                val x = hour * slotW + (slotW - barW) / 2f
                val isSelected = hour == selectedHour
                val isPeak = hour == peakHour && peakMinutes > 0

                if (mins > 0) {
                    val ratio = (mins.toFloat() / scaleMax.toFloat()).coerceIn(0f, 1f) * animProgress.value
                    val barH = (h * ratio).coerceAtLeast(3.dp.toPx())
                    val topY = h - barH

                    val tone = when {
                        mins >= 40 -> heavyBarColor
                        isPeak -> peakBarColor
                        else -> baseBarColor
                    }
                    val color = when {
                        isSelected -> tone
                        selectedHour in 0..23 -> tone.copy(alpha = 0.36f)
                        else -> tone.copy(alpha = 0.78f)
                    }

                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, topY),
                        size = Size(barW, barH),
                        cornerRadius = corner
                    )
                } else {
                    drawRoundRect(
                        color = zeroStubColor,
                        topLeft = Offset(x, h - 2.dp.toPx()),
                        size = Size(barW, 2.dp.toPx()),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("12a", "6a", "12p", "6p", "11p").forEach { marker ->
                Text(
                    text = marker,
                    style = MaterialTheme.typography.bodySmall.tabular().copy(fontSize = 10.sp),
                    color = labelMuted
                )
            }
        }
    }
}

private fun formatHourShort(hour: Int): String {
    val h = ((hour % 24) + 24) % 24
    return when {
        h == 0 -> "12 AM"
        h < 12 -> "$h AM"
        h == 12 -> "12 PM"
        else -> "${h - 12} PM"
    }
}
