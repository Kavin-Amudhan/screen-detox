package com.bepresent.local.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bepresent.local.data.usage.HistoricalDayPoint
import com.bepresent.local.ui.theme.OledColors
import kotlin.math.ceil

/**
 * Custom Canvas bar chart for 7-day or 30-day screen time trends with a dashed daily goal line
 * and distracting-usage overlay.
 */
@Composable
fun DailyTrendBarChart(
    points: List<HistoricalDayPoint>,
    goalMinutes: Int,
    modifier: Modifier = Modifier
) {
    val safeGoal = goalMinutes.coerceAtLeast(30)
    var selectedIndex by remember(points.size) { mutableIntStateOf(points.lastIndex.coerceAtLeast(-1)) }

    val animProgress = remember(points) { Animatable(0f) }
    LaunchedEffect(points) {
        animProgress.snapTo(0f)
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
        )
    }

    val outlineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val mutedBarBg = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)

    Column(modifier = modifier.fillMaxWidth()) {
        if (points.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Usage history will appear once screen-time data is recorded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            return
        }

        val activeIdx = selectedIndex.coerceIn(0, points.lastIndex)
        val activePoint = points[activeIdx]

        // Interactive header pill showing selected day details + goal legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${activePoint.shortLabel} • ${formatMinutes(activePoint.totalMinutes)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val statusText = if (activePoint.totalMinutes <= safeGoal) "Within goal" else "Over goal"
                val distractingPart = if (activePoint.distractingMinutes > 0) {
                    " • ${formatMinutes(activePoint.distractingMinutes)} distracting"
                } else {
                    ""
                }
                Text(
                    text = "$statusText$distractingPart",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (activePoint.totalMinutes <= safeGoal) OledColors.AuraCyan else OledColors.AuraAmber
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(OledColors.AuraCyan.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Goal ${formatMinutes(safeGoal)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OledColors.AuraCyan,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        val rawMax = maxOf(
            points.maxOfOrNull { it.totalMinutes } ?: 0,
            safeGoal
        )
        // Round scale up to clean 30-min or 60-min ceiling with headroom above goal
        val chartMaxMinutes = run {
            val padded = (rawMax * 1.18f).toInt().coerceAtLeast(60)
            val step = if (padded > 180) 60 else 30
            ceil(padded / step.toFloat()).toInt() * step
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            // Y-axis reference labels
            Column(
                modifier = Modifier
                    .height(156.dp)
                    .width(34.dp)
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = formatMinutes(chartMaxMinutes),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatMinutes(chartMaxMinutes / 2),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "0m",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(156.dp)
                        .pointerInput(points) {
                            detectTapGestures { tapOffset ->
                                if (points.isNotEmpty() && size.width > 0) {
                                    val slotWidth = size.width.toFloat() / points.size.toFloat()
                                    val tapped = (tapOffset.x / slotWidth).toInt()
                                        .coerceIn(0, points.lastIndex)
                                    selectedIndex = tapped
                                }
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@Canvas
                    val count = points.size
                    val slotWidth = w / count.toFloat()
                    val barFraction = if (count <= 10) 0.54f else 0.64f
                    val barWidth = (slotWidth * barFraction).coerceIn(3.dp.toPx(), 26.dp.toPx())
                    val corner = CornerRadius(
                        x = (barWidth / 2f).coerceAtMost(7.dp.toPx()),
                        y = (barWidth / 2f).coerceAtMost(7.dp.toPx())
                    )

                    // Subtle horizontal gridlines (top, mid, bottom)
                    listOf(0f, 0.5f, 1f).forEach { ratio ->
                        val y = h * ratio
                        drawLine(
                            color = outlineColor,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Bars
                    points.forEachIndexed { idx, pt ->
                        val xLeft = idx * slotWidth + (slotWidth - barWidth) / 2f
                        val isSelected = idx == activeIdx

                        // Subtle highlight column behind selected bar
                        if (isSelected) {
                            drawRoundRect(
                                color = OledColors.AuraBlue.copy(alpha = 0.09f),
                                topLeft = Offset(idx * slotWidth + 1.dp.toPx(), 0f),
                                size = Size((slotWidth - 2.dp.toPx()).coerceAtLeast(1f), h),
                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                            )
                        }

                        val totalRatio = (pt.totalMinutes.toFloat() / chartMaxMinutes.toFloat())
                            .coerceIn(0f, 1f) * animProgress.value
                        val barHeight = (h * totalRatio).coerceAtLeast(
                            if (pt.totalMinutes > 0) 3.dp.toPx() else 0f
                        )

                        if (barHeight > 0f) {
                            val topY = h - barHeight
                            val overRatio = pt.totalMinutes.toFloat() / safeGoal.toFloat()
                            val topColor = when {
                                pt.totalMinutes <= safeGoal -> OledColors.AuraCyan
                                overRatio <= 1.3f -> OledColors.AuraAmber
                                else -> OledColors.AuraCoral
                            }
                            val bottomColor = when {
                                pt.totalMinutes <= safeGoal -> OledColors.AuraBlue.copy(alpha = 0.65f)
                                overRatio <= 1.3f -> OledColors.AuraAmber.copy(alpha = 0.45f)
                                else -> OledColors.AuraCoral.copy(alpha = 0.48f)
                            }

                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        if (isSelected) topColor else topColor.copy(alpha = 0.85f),
                                        bottomColor
                                    ),
                                    startY = topY,
                                    endY = h
                                ),
                                topLeft = Offset(xLeft, topY),
                                size = Size(barWidth, barHeight),
                                cornerRadius = corner
                            )

                            // Distracting share inner bar at base
                            val clampedDistracting = pt.distractingMinutes.coerceIn(0, pt.totalMinutes)
                            if (clampedDistracting > 0) {
                                val distHeight = (h * (clampedDistracting.toFloat() / chartMaxMinutes.toFloat()) * animProgress.value)
                                    .coerceIn(2.dp.toPx(), barHeight)
                                drawRoundRect(
                                    color = OledColors.AuraViolet.copy(alpha = if (isSelected) 0.72f else 0.50f),
                                    topLeft = Offset(xLeft, h - distHeight),
                                    size = Size(barWidth, distHeight),
                                    cornerRadius = corner
                                )
                            }
                        } else {
                            // Tiny baseline stub for 0-min days
                            drawRoundRect(
                                color = mutedBarBg,
                                topLeft = Offset(xLeft, h - 2.dp.toPx()),
                                size = Size(barWidth, 2.dp.toPx()),
                                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                            )
                        }
                    }

                    // Dashed daily goal line on top of bars
                    val goalRatio = (safeGoal.toFloat() / chartMaxMinutes.toFloat()).coerceIn(0f, 1f)
                    val goalY = h * (1f - goalRatio)
                    drawLine(
                        color = OledColors.AuraCyan.copy(alpha = 0.85f),
                        start = Offset(0f, goalY),
                        end = Offset(w, goalY),
                        strokeWidth = 1.6.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // X-axis labels (all for 7d, cleanly sampled for 30d)
                if (points.size <= 10) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        points.forEachIndexed { idx, pt ->
                            val isSelected = idx == activeIdx
                            Text(
                                text = pt.shortLabel,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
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
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Compact legend row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChartLegendDot(color = OledColors.AuraCyan, label = "On Goal")
            ChartLegendDot(color = OledColors.AuraCoral, label = "Over Goal")
            ChartLegendDot(color = OledColors.AuraViolet, label = "Distracting")
        }
    }
}

/**
 * 24-hour OLED bar chart highlighting peak screen-time hours across today.
 */
@Composable
fun HourlyUsageChart(
    hourlyMinutes: List<Int>,
    modifier: Modifier = Modifier
) {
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
            animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing)
        )
    }

    val outlineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val emptyTickColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectedHour in 0..23 && buckets[selectedHour] > 0) {
                val mins = buckets[selectedHour]
                val isPeak = selectedHour == peakHour
                Text(
                    text = "${formatHourLabel(selectedHour)} – ${formatHourLabel((selectedHour + 1) % 24)} • ${formatMinutes(mins)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isPeak) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(OledColors.AuraViolet.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "Peak Hour",
                            style = MaterialTheme.typography.labelSmall,
                            color = OledColors.AuraViolet,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                Text(
                    text = if (peakMinutes > 0) {
                        "Peak: ${formatHourLabel(peakHour)} (${formatMinutes(peakMinutes)})"
                    } else {
                        "No hourly usage recorded yet today"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val scaleMax = maxOf(peakMinutes, 30)

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp)
                .pointerInput(buckets) {
                    detectTapGestures { tapOffset ->
                        if (size.width > 0) {
                            val slotW = size.width / 24f
                            val hour = (tapOffset.x / slotW).toInt().coerceIn(0, 23)
                            selectedHour = hour
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val slotW = w / 24f
            val barW = (slotW * 0.62f).coerceIn(3.dp.toPx(), 12.dp.toPx())
            val corner = CornerRadius(barW / 2f, barW / 2f)

            // Reference lines at 50% and 100%
            listOf(0f, 0.5f, 1f).forEach { r ->
                drawLine(
                    color = outlineColor,
                    start = Offset(0f, h * r),
                    end = Offset(w, h * r),
                    strokeWidth = 1.dp.toPx()
                )
            }

            buckets.forEachIndexed { hour, mins ->
                val x = hour * slotW + (slotW - barW) / 2f
                val isSelected = hour == selectedHour
                val isPeak = hour == peakHour && peakMinutes > 0

                if (isSelected) {
                    drawRoundRect(
                        color = OledColors.AuraViolet.copy(alpha = 0.12f),
                        topLeft = Offset(hour * slotW, 0f),
                        size = Size(slotW, h),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }

                if (mins > 0) {
                    val ratio = (mins.toFloat() / scaleMax.toFloat()).coerceIn(0f, 1f) * animProgress.value
                    val barH = (h * ratio).coerceAtLeast(3.dp.toPx())
                    val topY = h - barH

                    val topColor = when {
                        isPeak && mins >= 35 -> OledColors.AuraCoral
                        isPeak -> OledColors.AuraViolet
                        mins >= 35 -> OledColors.AuraAmber
                        else -> OledColors.AuraCyan
                    }
                    val bottomColor = when {
                        isPeak -> OledColors.AuraBlue.copy(alpha = 0.58f)
                        else -> OledColors.AuraBlue.copy(alpha = 0.45f)
                    }

                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                if (isSelected || isPeak) topColor else topColor.copy(alpha = 0.82f),
                                bottomColor
                            ),
                            startY = topY,
                            endY = h
                        ),
                        topLeft = Offset(x, topY),
                        size = Size(barW, barH),
                        cornerRadius = corner
                    )
                } else {
                    drawRoundRect(
                        color = emptyTickColor,
                        topLeft = Offset(x, h - 2.dp.toPx()),
                        size = Size(barW, 2.dp.toPx()),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("12a", "6a", "12p", "6p", "11p").forEach { marker ->
                Text(
                    text = marker,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatHourLabel(hour: Int): String {
    val h = ((hour % 24) + 24) % 24
    return when {
        h == 0 -> "12 AM"
        h < 12 -> "$h AM"
        h == 12 -> "12 PM"
        else -> "${h - 12} PM"
    }
}
