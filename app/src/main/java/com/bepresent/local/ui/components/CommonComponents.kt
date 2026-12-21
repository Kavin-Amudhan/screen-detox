package com.bepresent.local.ui.components

import android.graphics.drawable.Drawable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.bepresent.local.engine.PresentScoreBreakdown
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import java.util.Locale

/**
 * Flat matte editorial container with a whisper-thin 0.5dp hairline border and zero drop shadow.
 */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val surfaceColor = if (isDark) OledColors.CardSurface else Color.White
    val hairlineColor = if (isDark) OledColors.BorderSubtle else OledColors.HairlineLight

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = surfaceColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(width = 0.5.dp, color = hairlineColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            content = content
        )
    }
}

/**
 * Tactile 54dp editorial pill button: warm ivory on matte obsidian in dark mode,
 * deep charcoal ink on alabaster paper in light mode.
 */
@Composable
fun PrimaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val containerColor = when {
        destructive && isDark -> OledColors.AuraCoral
        destructive && !isDark -> Color(0xFFC25252)
        isDark -> OledColors.IvoryButton
        else -> Color(0xFF121417)
    }
    val contentColor = when {
        destructive && isDark -> Color(0xFF170909)
        destructive && !isDark -> Color.White
        isDark -> OledColors.IvoryOnButton
        else -> Color(0xFFF6F5F0)
    }
    val disabledContainerColor = if (isDark) Color(0xFF1D2028) else Color(0xFFE6E4DC)
    val disabledContentColor = if (isDark) OledColors.TextTertiary else Color(0xFF9A9FA8)

    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = disabledContainerColor,
            disabledContentColor = disabledContentColor
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp,
            disabledElevation = 0.dp
        ),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 0.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.1).sp
            ),
            maxLines = 1
        )
    }
}

/**
 * Renders a real installed Android app icon via a cached BitmapPainter,
 * falling back cleanly to a matte rounded initial if the icon is unavailable.
 */
@Composable
fun AppIconBadge(
    icon: Drawable?,
    appName: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val pxSize = with(density) { size.roundToPx().coerceIn(48, 192) }
    val painter = remember(icon, pxSize) {
        icon?.let { drawable ->
            runCatching {
                drawable.toBitmap(width = pxSize, height = pxSize).asImageBitmap()
            }.getOrNull()?.let { BitmapPainter(it) }
        }
    }
    val shape = RoundedCornerShape((size.value * 0.26f).dp)

    if (painter != null) {
        Image(
            painter = painter,
            contentDescription = appName,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape)
        )
    } else {
        val initial = appName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/**
 * Quiet editorial breakdown of today's 0-100 Present Score.
 */
@Composable
fun ScoreBreakdownCard(
    breakdown: PresentScoreBreakdown,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accent = scoreAccentColor(breakdown.totalScore, isDark)
    val dividerColor = if (isDark) OledColors.BorderSubtle else OledColors.HairlineLight

    SectionCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SCORE BREAKDOWN",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = breakdown.statusLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = breakdown.totalScore.toString(),
                    style = MaterialTheme.typography.headlineMedium.tabular(),
                    color = accent,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = " / 100",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        BreakdownMeterRow(
            title = "Daily goal",
            earned = breakdown.goalPoints,
            max = 50,
            barColor = if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)
        )

        Spacer(modifier = Modifier.height(16.dp))

        BreakdownMeterRow(
            title = "Mindful app ratio",
            earned = breakdown.focusRatioPoints,
            max = 25,
            barColor = if (isDark) OledColors.AuraBlue else Color(0xFF4C68B0)
        )

        Spacer(modifier = Modifier.height(16.dp))

        BreakdownMeterRow(
            title = "Active presence",
            earned = breakdown.habitBonusPoints,
            max = 25,
            barColor = if (isDark) OledColors.AuraViolet else Color(0xFF6A5E8F)
        )

        Spacer(modifier = Modifier.height(18.dp))
        HorizontalDivider(thickness = 0.5.dp, color = dividerColor)
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Time reclaimed today",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formatMinutes(breakdown.estimatedMinutesSaved),
                style = MaterialTheme.typography.titleSmall.tabular(),
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun BreakdownMeterRow(
    title: String,
    earned: Int,
    max: Int,
    barColor: Color
) {
    val targetFraction = if (max > 0) (earned.toFloat() / max.toFloat()).coerceIn(0f, 1f) else 0f
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "breakdownMeter_$title"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$earned / $max",
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            if (animatedFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedFraction)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(barColor)
                )
            }
        }
    }
}

internal fun scoreAccentColor(score: Int, isDark: Boolean = true): Color = if (isDark) {
    when {
        score >= 85 -> OledColors.AuraCyan
        score >= 70 -> OledColors.AuraBlue
        score >= 50 -> OledColors.AuraViolet
        score >= 30 -> OledColors.AuraAmber
        else -> OledColors.AuraCoral
    }
} else {
    when {
        score >= 85 -> Color(0xFF2A7A5F)
        score >= 70 -> Color(0xFF4A67B0)
        score >= 50 -> Color(0xFF6A5E8F)
        score >= 30 -> Color(0xFFB57F2A)
        else -> Color(0xFFC25252)
    }
}

/**
 * Formats a duration in whole minutes into compact human-readable form (e.g. "0m", "45m", "2h", "2h 15m").
 */
fun formatMinutes(minutes: Int): String {
    val safe = minutes.coerceAtLeast(0)
    val hours = safe / 60
    val mins = safe % 60
    return when {
        hours <= 0 -> "${mins}m"
        mins == 0 -> "${hours}h"
        else -> "${hours}h ${mins}m"
    }
}

/**
 * Formats remaining milliseconds into a live countdown string ("MM:SS" or "H:MM:SS").
 */
fun formatCountdown(remainingMillis: Long): String {
    val clamped = remainingMillis.coerceAtLeast(0L)
    val totalSeconds = if (clamped == 0L) 0L else (clamped + 999L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
