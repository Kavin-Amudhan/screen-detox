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
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bepresent.local.ui.theme.OledColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Multi-layered animated OLED aura orb displaying the user's live Present Score (0-100),
 * reacting dynamically to Focus and Strict Focus sessions.
 */
@Composable
fun ProgressOrb(
    score: Int,
    isFocusActive: Boolean,
    isStrictFocus: Boolean,
    statusLabel: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val clampedScore = score.coerceIn(0, 100)
    val animatedScore by animateIntAsState(
        targetValue = clampedScore,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "orbScoreInt"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = clampedScore / 100f,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "orbProgressFloat"
    )

    val targetPrimary = when {
        isStrictFocus -> OledColors.AuraCoral
        isFocusActive -> OledColors.AuraBlue
        clampedScore >= 85 -> OledColors.AuraCyan
        clampedScore >= 70 -> OledColors.AuraBlue
        clampedScore >= 50 -> OledColors.AuraViolet
        clampedScore >= 30 -> OledColors.AuraAmber
        else -> OledColors.AuraCoral
    }
    val targetSecondary = when {
        isStrictFocus -> OledColors.AuraViolet
        isFocusActive -> OledColors.AuraCyan
        clampedScore >= 85 -> OledColors.AuraBlue
        clampedScore >= 70 -> OledColors.AuraCyan
        clampedScore >= 50 -> OledColors.AuraBlue
        clampedScore >= 30 -> OledColors.AuraViolet
        else -> OledColors.AuraAmber
    }
    val targetTertiary = when {
        isStrictFocus -> OledColors.AuraAmber
        isFocusActive -> OledColors.AuraViolet
        clampedScore >= 70 -> OledColors.AuraViolet
        else -> OledColors.AuraCyan
    }

    val primaryColor by animateColorAsState(
        targetValue = targetPrimary,
        animationSpec = tween(durationMillis = 700),
        label = "orbPrimaryColor"
    )
    val secondaryColor by animateColorAsState(
        targetValue = targetSecondary,
        animationSpec = tween(durationMillis = 700),
        label = "orbSecondaryColor"
    )
    val tertiaryColor by animateColorAsState(
        targetValue = targetTertiary,
        animationSpec = tween(durationMillis = 700),
        label = "orbTertiaryColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "orbAuraTransition")
    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isFocusActive) 3400 else 4800,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbBreathScale"
    )
    val orbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 15000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbOrbitAngle"
    )
    val counterAngle by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 23000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbCounterAngle"
    )
    val haloAlpha by infiniteTransition.animateFloat(
        initialValue = 0.24f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbHaloAlpha"
    )

    val eyebrowText = when {
        isStrictFocus -> "STRICT LOCK"
        isFocusActive -> "FOCUS ACTIVE"
        else -> "PRESENT SCORE"
    }

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(252.dp)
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

                // Layer 1: Wide ambient OLED bloom fading cleanly to transparent
                val haloRadius = (maxRadius * 0.94f * breathScale).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to primaryColor.copy(alpha = haloAlpha * 0.75f),
                        0.52f to secondaryColor.copy(alpha = haloAlpha * 0.36f),
                        0.78f to tertiaryColor.copy(alpha = haloAlpha * 0.14f),
                        1.0f to Color.Transparent,
                        center = center,
                        radius = haloRadius
                    ),
                    radius = maxRadius,
                    center = center
                )

                val ringRadius = (maxRadius * 0.80f).coerceAtLeast(1f)
                val ringTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
                val ringSize = Size(ringRadius * 2f, ringRadius * 2f)
                val ringStrokePx = 7.dp.toPx()

                // Layer 2: Subtle rotating outer orbital aura ring
                rotate(degrees = orbitAngle, pivot = center) {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            0.0f to primaryColor.copy(alpha = 0.05f),
                            0.28f to primaryColor.copy(alpha = 0.55f),
                            0.55f to secondaryColor.copy(alpha = 0.12f),
                            0.82f to tertiaryColor.copy(alpha = 0.42f),
                            1.0f to primaryColor.copy(alpha = 0.05f),
                            center = center
                        ),
                        radius = ringRadius + 7.dp.toPx(),
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }

                // Layer 3: Counter-rotating delicate inner shimmer ring
                rotate(degrees = counterAngle, pivot = center) {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            0.0f to Color.Transparent,
                            0.35f to secondaryColor.copy(alpha = 0.32f),
                            0.65f to Color.Transparent,
                            0.90f to primaryColor.copy(alpha = 0.25f),
                            1.0f to Color.Transparent,
                            center = center
                        ),
                        radius = (ringRadius - 10.dp.toPx()).coerceAtLeast(1f),
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }

                // Layer 4: Dark obsidian inner sphere with breathing internal nebula glow
                val coreRadius = (ringRadius - 12.dp.toPx()).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color(0xFF10192D),
                        0.72f to Color(0xFF070C17),
                        1.0f to Color(0xFF04070E),
                        center = Offset(center.x - coreRadius * 0.22f, center.y - coreRadius * 0.26f),
                        radius = (coreRadius * 1.35f).coerceAtLeast(1f)
                    ),
                    radius = coreRadius,
                    center = center
                )

                // Soft drifting internal aura clouds inside the obsidian core
                val rad1 = orbitAngle * (PI / 180.0)
                val cloud1Center = Offset(
                    x = center.x + (cos(rad1) * coreRadius * 0.28f).toFloat(),
                    y = center.y + (sin(rad1) * coreRadius * 0.28f).toFloat()
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.22f),
                            Color.Transparent
                        ),
                        center = cloud1Center,
                        radius = (coreRadius * 0.72f * breathScale).coerceAtLeast(1f)
                    ),
                    radius = coreRadius,
                    center = center
                )

                val rad2 = (counterAngle + 140f) * (PI / 180.0)
                val cloud2Center = Offset(
                    x = center.x + (cos(rad2) * coreRadius * 0.32f).toFloat(),
                    y = center.y + (sin(rad2) * coreRadius * 0.32f).toFloat()
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            secondaryColor.copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = cloud2Center,
                        radius = (coreRadius * 0.65f).coerceAtLeast(1f)
                    ),
                    radius = coreRadius,
                    center = center
                )

                // Hairline inner rim reflection
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.14f),
                            primaryColor.copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        start = Offset(center.x - coreRadius, center.y - coreRadius),
                        end = Offset(center.x + coreRadius, center.y + coreRadius)
                    ),
                    radius = coreRadius,
                    center = center,
                    style = Stroke(width = 1.2.dp.toPx())
                )

                // Layer 5: Precision score track + glowing sweep arc
                drawArc(
                    color = OledColors.BorderSubtle.copy(alpha = 0.65f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = ringTopLeft,
                    size = ringSize,
                    style = Stroke(width = ringStrokePx, cap = StrokeCap.Round)
                )

                val sweepDegrees = (animatedProgress * 360f).coerceAtLeast(if (clampedScore > 0) 4f else 0f)
                if (sweepDegrees > 0f) {
                    val arcBrush = Brush.sweepGradient(
                        0.0f to primaryColor,
                        0.35f to secondaryColor,
                        0.72f to tertiaryColor,
                        1.0f to primaryColor,
                        center = center
                    )

                    // Soft bloom underneath the progress arc
                    rotate(degrees = -90f, pivot = center) {
                        drawArc(
                            brush = arcBrush,
                            startAngle = 0f,
                            sweepAngle = sweepDegrees,
                            useCenter = false,
                            topLeft = ringTopLeft,
                            size = ringSize,
                            alpha = 0.32f,
                            style = Stroke(width = ringStrokePx * 2.15f, cap = StrokeCap.Round)
                        )
                        // Crisp foreground progress arc
                        drawArc(
                            brush = arcBrush,
                            startAngle = 0f,
                            sweepAngle = sweepDegrees,
                            useCenter = false,
                            topLeft = ringTopLeft,
                            size = ringSize,
                            style = Stroke(width = ringStrokePx, cap = StrokeCap.Round)
                        )
                    }

                    // Luminous comet dot at the leading edge of the progress arc
                    val tipRad = (sweepDegrees - 90f) * (PI / 180.0)
                    val tipOffset = Offset(
                        x = center.x + (cos(tipRad) * ringRadius).toFloat(),
                        y = center.y + (sin(tipRad) * ringRadius).toFloat()
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryColor.copy(alpha = 0.72f),
                                Color.Transparent
                            ),
                            center = tipOffset,
                            radius = 12.dp.toPx()
                        ),
                        radius = 12.dp.toPx(),
                        center = tipOffset
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 3.5.dp.toPx(),
                        center = tipOffset
                    )
                }
            }

            // Center Typography Overlay (always over dark obsidian core for OLED clarity)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                Text(
                    text = eyebrowText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.6.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = primaryColor.copy(alpha = 0.92f),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = animatedScore.toString(),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 56.sp,
                        lineHeight = 60.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = OledColors.TextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(primaryColor.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = primaryColor,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Tap for breakdown",
                    style = MaterialTheme.typography.labelSmall,
                    color = OledColors.TextSecondary.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
