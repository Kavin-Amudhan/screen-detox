package com.bepresent.local.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Refined ambient obsidian Presence Halo inspired by Apple Mindfulness and Oura:
 * soft breathing atmospheric glow, subtle shimmering orbital sheen, fine horological
 * inner ticks, crisp sweeping gradient arc, and calm tabular typography.
 */
@Composable
fun ProgressOrb(
    score: Int,
    statusLabel: String,
    modifier: Modifier = Modifier,
    isFocusActive: Boolean = false,
    isStrictFocus: Boolean = false,
    onClick: () -> Unit = {}
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val clampedScore = score.coerceIn(0, 100)

    val animatedScore by animateIntAsState(
        targetValue = clampedScore,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "presenceScoreInt"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = clampedScore / 100f,
        animationSpec = tween(durationMillis = 820, easing = FastOutSlowInEasing),
        label = "presenceProgressFloat"
    )

    val targetAccent = when {
        isStrictFocus -> if (isDark) OledColors.AuraCoral else Color(0xFFC25252)
        isFocusActive -> if (isDark) OledColors.AuraBlue else Color(0xFF4A67B0)
        else -> scoreAccentColor(clampedScore, isDark)
    }
    val arcTailColor by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 650),
        label = "presenceAccent"
    )
    val arcHeadColor = if (isDark) OledColors.IvoryButton else targetAccent

    val infiniteTransition = rememberInfiniteTransition(label = "presenceHaloBreath")
    val breathProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "presenceBreath"
    )
    val shimmerRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 24000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "presenceShimmer"
    )

    val eyebrowText = when {
        isStrictFocus -> "STRICT LOCK"
        isFocusActive -> "FOCUS ACTIVE"
        else -> "PRESENT SCORE"
    }

    val trackColor = if (isDark) Color(0x14FFFFFF) else Color(0x14000000)
    val subtleTickColor = if (isDark) Color(0x18FFFFFF) else Color(0x16000000)
    val innerHairlineColor = if (isDark) Color(0x10FFFFFF) else Color(0x0E000000)
    val primaryInk = MaterialTheme.colorScheme.onBackground
    val secondaryInk = MaterialTheme.colorScheme.onSurfaceVariant

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(248.dp)
                .clip(CircleShape)
                .semantics {
                    contentDescription = "$eyebrowText $clampedScore out of 100, $statusLabel"
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val minDim = size.minDimension
                if (minDim <= 0f) return@Canvas

                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = (minDim / 2f).coerceAtLeast(1f)
                val ringRadius = (maxRadius * 0.82f).coerceAtLeast(1f)
                val ringTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
                val ringSize = Size(ringRadius * 2f, ringRadius * 2f)
                val strokePx = 5.dp.toPx()

                // 1. Soft breathing atmospheric obsidian halo
                val glowAlpha = if (isDark) {
                    0.075f + 0.065f * breathProgress
                } else {
                    0.045f + 0.035f * breathProgress
                }
                val glowRadius = (maxRadius * (0.90f + 0.09f * breathProgress)).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to arcTailColor.copy(alpha = glowAlpha),
                        0.56f to arcTailColor.copy(alpha = glowAlpha * 0.42f),
                        1.0f to Color.Transparent,
                        center = center,
                        radius = glowRadius
                    ),
                    radius = maxRadius,
                    center = center
                )

                // 2. Whisper-subtle slowly rotating breathing shimmer outside the precision ring
                if (isDark) {
                    rotate(degrees = shimmerRotation, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                0.0f to Color.Transparent,
                                0.18f to arcTailColor.copy(alpha = 0.14f + 0.08f * breathProgress),
                                0.36f to Color.Transparent,
                                0.68f to OledColors.IvoryButton.copy(alpha = 0.08f + 0.04f * breathProgress),
                                0.84f to Color.Transparent,
                                1.0f to Color.Transparent,
                                center = center
                            ),
                            radius = (ringRadius + 7.dp.toPx()).coerceAtLeast(1f),
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }

                // 3. Delicate inner architectural hairline
                val innerCircleRadius = (ringRadius - 14.dp.toPx()).coerceAtLeast(1f)
                drawCircle(
                    color = innerHairlineColor,
                    radius = innerCircleRadius,
                    center = center,
                    style = Stroke(width = 0.75.dp.toPx())
                )

                // 4. Precision 60-step horological tick dial
                val tickCount = 60
                val tickOuter = (ringRadius - 8.dp.toPx()).coerceAtLeast(1f)
                val tickInnerMinor = (ringRadius - 11.dp.toPx()).coerceAtLeast(1f)
                val tickInnerMajor = (ringRadius - 12.5.dp.toPx()).coerceAtLeast(1f)
                val activeTicks = (animatedProgress * tickCount).toInt()
                val tickStrokePx = 0.9.dp.toPx()

                for (i in 0 until tickCount) {
                    val angleDeg = -90f + (i * 360f / tickCount)
                    val angleRad = angleDeg * (PI / 180.0)
                    val cosA = cos(angleRad).toFloat()
                    val sinA = sin(angleRad).toFloat()
                    val isMajor = i % 5 == 0
                    val innerR = if (isMajor) tickInnerMajor else tickInnerMinor
                    val isActive = i < activeTicks

                    drawLine(
                        color = when {
                            isActive && isMajor -> arcTailColor.copy(alpha = 0.50f)
                            isActive -> arcTailColor.copy(alpha = 0.26f)
                            isMajor -> subtleTickColor.copy(alpha = subtleTickColor.alpha * 1.4f)
                            else -> subtleTickColor
                        },
                        start = Offset(center.x + cosA * innerR, center.y + sinA * innerR),
                        end = Offset(center.x + cosA * tickOuter, center.y + sinA * tickOuter),
                        strokeWidth = tickStrokePx,
                        cap = StrokeCap.Round
                    )
                }

                // 5. Matte background track
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = ringTopLeft,
                    size = ringSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                // 6. Crisp sweeping presence gradient arc
                val sweepDegrees = (animatedProgress * 360f).coerceAtLeast(
                    if (clampedScore > 0) 3f else 0f
                )
                if (sweepDegrees > 0f) {
                    val endStop = (sweepDegrees / 360f).coerceIn(0.06f, 1f)
                    val arcBrush = if (endStop >= 0.98f) {
                        Brush.sweepGradient(
                            0.0f to arcTailColor.copy(alpha = 0.72f),
                            0.62f to arcTailColor,
                            1.0f to arcHeadColor,
                            center = center
                        )
                    } else {
                        Brush.sweepGradient(
                            0.0f to arcTailColor.copy(alpha = 0.72f),
                            (endStop * 0.65f) to arcTailColor,
                            endStop to arcHeadColor,
                            (endStop + 0.01f).coerceAtMost(1.0f) to arcTailColor.copy(alpha = 0.72f),
                            1.0f to arcTailColor.copy(alpha = 0.72f),
                            center = center
                        )
                    }

                    rotate(degrees = -90f, pivot = center) {
                        if (isDark) {
                            drawArc(
                                brush = arcBrush,
                                startAngle = 0f,
                                sweepAngle = sweepDegrees,
                                useCenter = false,
                                topLeft = ringTopLeft,
                                size = ringSize,
                                alpha = 0.16f + 0.06f * breathProgress,
                                style = Stroke(width = strokePx * 2.2f, cap = StrokeCap.Round)
                            )
                        }
                        drawArc(
                            brush = arcBrush,
                            startAngle = 0f,
                            sweepAngle = sweepDegrees,
                            useCenter = false,
                            topLeft = ringTopLeft,
                            size = ringSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                }
            }

            // Editorial centerpiece typography with generous negative space
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 28.dp)
            ) {
                Text(
                    text = eyebrowText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 1.8.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = if (isFocusActive || isStrictFocus) arcTailColor else secondaryInk,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = animatedScore.toString(),
                    style = MaterialTheme.typography.displayLarge.tabular().copy(
                        fontSize = 64.sp,
                        lineHeight = 68.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-2.6).sp
                    ),
                    color = primaryInk,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 0.1.sp
                    ),
                    color = if (isDark) arcTailColor.copy(alpha = 0.9f) else secondaryInk,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }
}
