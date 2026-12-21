package com.bepresent.local.ui.overlay

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bepresent.local.BePresentApp
import com.bepresent.local.data.db.PauseEventEntity
import com.bepresent.local.data.prefs.ThemeMode
import com.bepresent.local.engine.RuntimeSessionState
import com.bepresent.local.ui.components.AppIconBadge
import com.bepresent.local.ui.components.PrimaryPillButton
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.BePresentTheme
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import com.bepresent.local.widget.BePresentWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val DeepObsidianCanvas = Color(0xFF050608)
private const val DEFAULT_PAUSE_CYCLES = 8
private const val DEFAULT_PAUSE_CYCLE_SECONDS = 8

private enum class BreathPhase {
    INHALE,
    EXHALE,
    COMPLETE
}

private data class FastPausePayload(
    val packageName: String,
    val appName: String,
    val appIcon: Drawable?,
    val todayOpens: Int,
    val openLimit: Int,
    val todayUsedMinutes: Int,
    val timeLimitMinutes: Int,
    val pauseCycles: Int,
    val pauseCycleSeconds: Int,
    val launchNonce: Long
)

class FastAwarenessPauseActivity : ComponentActivity() {

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var payloadState by mutableStateOf<FastPausePayload?>(null)
    private var actionTaken = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep the display gently awake across all 8 x 8s breathing cycles
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        payloadState = parseIntent(intent)

        setContent {
            BePresentTheme(themeMode = ThemeMode.OLED_DARK) {
                val payload = payloadState ?: return@BePresentTheme
                FastAwarenessPauseScreen(
                    payload = payload,
                    onStayPresent = { handleStayPresent(payload) },
                    onContinue = { handleContinue(payload) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        actionTaken = false
        payloadState = parseIntent(intent)
    }

    private fun parseIntent(intent: Intent?): FastPausePayload {
        val pkg = intent?.getStringExtra(OverlayIntentContract.EXTRA_PACKAGE_NAME).orEmpty()
        val rawName = intent?.getStringExtra(OverlayIntentContract.EXTRA_APP_NAME).orEmpty()
        val appName = rawName.ifBlank {
            pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }.ifBlank { "this app" }
        }
        val appIcon = if (pkg.isNotBlank()) {
            runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull()
        } else {
            null
        }
        val opens = (intent?.getIntExtra(OverlayIntentContract.EXTRA_TODAY_OPENS, 0) ?: 0)
            .coerceAtLeast(0)
        val openLimit = (intent?.getIntExtra(OverlayIntentContract.EXTRA_OPEN_LIMIT, 0) ?: 0)
            .coerceAtLeast(0)
        val usedMinutes = (intent?.getIntExtra(OverlayIntentContract.EXTRA_TODAY_USED_MINUTES, 0) ?: 0)
            .coerceAtLeast(0)
        val timeLimitMinutes = (intent?.getIntExtra(OverlayIntentContract.EXTRA_TIME_LIMIT_MINUTES, 0) ?: 0)
            .coerceAtLeast(0)
        val cycles = (intent?.getIntExtra(OverlayIntentContract.EXTRA_PAUSE_CYCLES, DEFAULT_PAUSE_CYCLES)
            ?: DEFAULT_PAUSE_CYCLES).coerceIn(1, 20)
        val cycleSeconds = (intent?.getIntExtra(
            OverlayIntentContract.EXTRA_PAUSE_CYCLE_SECONDS,
            DEFAULT_PAUSE_CYCLE_SECONDS
        ) ?: DEFAULT_PAUSE_CYCLE_SECONDS).coerceIn(2, 30)

        return FastPausePayload(
            packageName = pkg,
            appName = appName,
            appIcon = appIcon,
            todayOpens = opens,
            openLimit = openLimit,
            todayUsedMinutes = usedMinutes,
            timeLimitMinutes = timeLimitMinutes,
            pauseCycles = cycles,
            pauseCycleSeconds = cycleSeconds,
            launchNonce = System.nanoTime()
        )
    }

    private fun handleStayPresent(payload: FastPausePayload) {
        if (actionTaken) return
        actionTaken = true

        if (payload.packageName.isNotBlank()) {
            RuntimeSessionState.clearApprovedSession(payload.packageName)
        }
        logOutcomeAsync(payload.packageName, PauseEventEntity.OUTCOME_STAY_PRESENT, refreshWidget = true)
        navigateHomeAndFinish()
    }

    private fun handleContinue(payload: FastPausePayload) {
        if (actionTaken) return
        actionTaken = true

        val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        if (payload.packageName.isNotBlank()) {
            RuntimeSessionState.approveActiveSession(payload.packageName)
            RuntimeSessionState.recordLocalOpen(payload.packageName, todayKey)
        }
        RuntimeSessionState.lastOverlayLaunchMillis = System.currentTimeMillis()
        logOutcomeAsync(payload.packageName, PauseEventEntity.OUTCOME_CONTINUE, refreshWidget = false)
        finish()
    }

    private fun logOutcomeAsync(packageName: String, outcome: String, refreshWidget: Boolean) {
        val appContext = applicationContext
        backgroundScope.launch {
            val app = appContext as? BePresentApp ?: return@launch
            runCatching {
                app.database.pauseEventDao().insert(
                    PauseEventEntity(
                        dateKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
                        packageName = packageName,
                        outcome = outcome,
                        timestampMillis = System.currentTimeMillis()
                    )
                )
            }
            if (refreshWidget) {
                runCatching { BePresentWidget.refreshAll(appContext) }
            }
        }
    }

    private fun navigateHomeAndFinish() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { startActivity(homeIntent) }
        finish()
    }
}

@Composable
private fun FastAwarenessPauseScreen(
    payload: FastPausePayload,
    onStayPresent: () -> Unit,
    onContinue: () -> Unit
) {
    // Intercept Back press so it always acts as "Stay Present" and never leaks into the app.
    BackHandler(enabled = true) {
        onStayPresent()
    }

    val context = LocalContext.current
    val view = LocalView.current

    val totalCycles = payload.pauseCycles
    val cycleSeconds = payload.pauseCycleSeconds
    val cycleDurationMs = remember(cycleSeconds) { cycleSeconds * 1000L }
    val totalDurationMs = remember(totalCycles, cycleDurationMs) { totalCycles * cycleDurationMs }

    var elapsedTotalMs by remember(payload.launchNonce) { mutableLongStateOf(0L) }

    // VSYNC-aligned continuous clock for silky 90Hz Super AMOLED petal expansion/contraction
    LaunchedEffect(payload.launchNonce, totalDurationMs) {
        val startElapsedMs = SystemClock.elapsedRealtime()
        while (true) {
            withFrameMillis {
                elapsedTotalMs = (SystemClock.elapsedRealtime() - startElapsedMs).coerceAtMost(totalDurationMs)
            }
            if (elapsedTotalMs >= totalDurationMs) break
        }
    }

    val isCompleted = elapsedTotalMs >= totalDurationMs
    val completedCyclesCount = if (isCompleted) {
        totalCycles
    } else {
        (elapsedTotalMs / cycleDurationMs).toInt().coerceIn(0, totalCycles)
    }
    val currentCycleIndex = if (isCompleted) {
        totalCycles - 1
    } else {
        completedCyclesCount.coerceIn(0, totalCycles - 1)
    }
    val elapsedInCycleMs = if (isCompleted) cycleDurationMs else elapsedTotalMs % cycleDurationMs
    val cycleFraction = (elapsedInCycleMs.toFloat() / cycleDurationMs.toFloat()).coerceIn(0f, 1f)

    val phase = when {
        isCompleted -> BreathPhase.COMPLETE
        cycleFraction < 0.5f -> BreathPhase.INHALE
        else -> BreathPhase.EXHALE
    }

    // Smooth sinusoidal expansion during first half (4s inhale) and contraction during second half (4s exhale)
    val breathOpenness = when (phase) {
        BreathPhase.INHALE -> {
            val t = (cycleFraction / 0.5f).coerceIn(0f, 1f)
            (0.5 - 0.5 * cos(t * PI)).toFloat()
        }
        BreathPhase.EXHALE -> {
            val t = ((cycleFraction - 0.5f) / 0.5f).coerceIn(0f, 1f)
            (0.5 + 0.5 * cos(t * PI)).toFloat()
        }
        BreathPhase.COMPLETE -> 0.28f
    }

    // Resets cleanly 8..7..6..5..4..3..2..1 for each breath cycle
    val cycleSecondsRemaining = if (isCompleted) {
        0
    } else {
        ((cycleDurationMs - elapsedInCycleMs + 999L) / 1000L).toInt().coerceIn(1, cycleSeconds)
    }

    val totalRemainingSeconds = if (isCompleted) {
        0
    } else {
        ((totalDurationMs - elapsedTotalMs + 999L) / 1000L).toInt().coerceAtLeast(1)
    }

    // Subtle haptic tick on every Breathe in / Breathe out transition and completion
    LaunchedEffect(payload.launchNonce, currentCycleIndex, phase) {
        when (phase) {
            BreathPhase.INHALE -> triggerSubtleHaptic(context, view, durationMs = 18L, amplitude = 58)
            BreathPhase.EXHALE -> triggerSubtleHaptic(context, view, durationMs = 16L, amplitude = 48)
            BreathPhase.COMPLETE -> triggerSubtleHaptic(context, view, durationMs = 28L, amplitude = 82)
        }
    }

    val quietStatsLine = remember(
        payload.todayOpens,
        payload.openLimit,
        payload.todayUsedMinutes,
        payload.timeLimitMinutes
    ) {
        buildPauseStatsLine(
            todayOpens = payload.todayOpens,
            openLimit = payload.openLimit,
            todayUsedMinutes = payload.todayUsedMinutes,
            timeLimitMinutes = payload.timeLimitMinutes
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepObsidianCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Quiet editorial top header: real app icon + app name + live quota line
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 18.dp)
            ) {
                AppIconBadge(
                    icon = payload.appIcon,
                    appName = payload.appName,
                    size = 48.dp
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = payload.appName,
                    style = MaterialTheme.typography.titleLarge,
                    color = OledColors.TextPrimary,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = quietStatsLine,
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = OledColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
            }

            // Centerpiece: Organic 6-petal breathing halo + 8s cycle countdown + 8 progress dots
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                BotanicalBreathingHalo(
                    breathOpenness = breathOpenness,
                    cycleFraction = if (isCompleted) 1f else cycleFraction,
                    secondsRemaining = cycleSecondsRemaining,
                    isCompleted = isCompleted
                )

                Spacer(modifier = Modifier.height(26.dp))

                AnimatedContent(
                    targetState = phase,
                    transitionSpec = {
                        fadeIn(tween(340, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(260, easing = FastOutSlowInEasing))
                    },
                    label = "breathPrompt"
                ) { activePhase ->
                    val promptText = when (activePhase) {
                        BreathPhase.INHALE -> "Breathe in"
                        BreathPhase.EXHALE -> "Breathe out"
                        BreathPhase.COMPLETE -> "Ready to choose"
                    }
                    Text(
                        text = promptText,
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (activePhase == BreathPhase.COMPLETE) {
                            OledColors.AuraCyan
                        } else {
                            OledColors.TextPrimary
                        },
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (isCompleted) {
                        "$totalCycles breaths complete"
                    } else {
                        "Breath ${currentCycleIndex + 1} of $totalCycles"
                    },
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = OledColors.TextSecondary,
                    letterSpacing = 0.2.sp
                )

                Spacer(modifier = Modifier.height(20.dp))

                BreathCycleDots(
                    totalCycles = totalCycles,
                    completedCycles = completedCyclesCount,
                    activeCycleIndex = currentCycleIndex,
                    isCompleted = isCompleted,
                    breathOpenness = breathOpenness
                )
            }

            // Bottom tactile controls: Ivory Stay Present CTA + locked/unlocked Open button
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PrimaryPillButton(
                    text = "Stay Present",
                    onClick = onStayPresent
                )

                Spacer(modifier = Modifier.height(12.dp))

                val openButtonLabel = if (isCompleted) {
                    "Open ${payload.appName}"
                } else {
                    "Open ${payload.appName} in ${totalRemainingSeconds}s · Breath ${currentCycleIndex + 1} of $totalCycles"
                }

                OutlinedButton(
                    onClick = onContinue,
                    enabled = isCompleted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = CircleShape,
                    border = BorderStroke(
                        width = 0.5.dp,
                        color = if (isCompleted) OledColors.BorderSubtle else Color.Transparent
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isCompleted) OledColors.CardSurface else Color.Transparent,
                        contentColor = OledColors.TextPrimary,
                        disabledContainerColor = Color.Transparent,
                        disabledContentColor = OledColors.TextTertiary
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = openButtonLabel,
                        style = MaterialTheme.typography.labelLarge.tabular(),
                        fontWeight = if (isCompleted) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun BotanicalBreathingHalo(
    breathOpenness: Float,
    cycleFraction: Float,
    secondsRemaining: Int,
    isCompleted: Boolean
) {
    Box(
        modifier = Modifier.size(264.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            if (minDim <= 0f) return@Canvas

            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = minDim / 2f

            // 1. Subtle atmospheric obsidian luminance behind the petals
            val ambientAlpha = 0.04f + 0.09f * breathOpenness
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to OledColors.AuraCyan.copy(alpha = ambientAlpha),
                    0.55f to OledColors.AuraBlue.copy(alpha = ambientAlpha * 0.45f),
                    1.0f to Color.Transparent,
                    center = center,
                    radius = maxRadius
                ),
                radius = maxRadius,
                center = center
            )

            // 2. Organic 6-petal translucent botanical bloom
            val petalCount = 6
            val petalRadius = maxRadius * (0.25f + 0.14f * breathOpenness)
            val petalDistance = maxRadius * (0.04f + 0.22f * breathOpenness)
            val rotationDeg = -90f + 36f * breathOpenness

            for (i in 0 until petalCount) {
                val angleRad = (rotationDeg + i * (360f / petalCount)) * (PI / 180.0)
                val petalCenter = Offset(
                    x = center.x + cos(angleRad).toFloat() * petalDistance,
                    y = center.y + sin(angleRad).toFloat() * petalDistance
                )
                val petalTint = if (i % 2 == 0) OledColors.AuraCyan else OledColors.AuraBlue
                val petalAlpha = if (isCompleted) 0.14f else (0.10f + 0.09f * breathOpenness)

                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to petalTint.copy(alpha = petalAlpha * 1.15f),
                        0.72f to petalTint.copy(alpha = petalAlpha * 0.65f),
                        1.0f to petalTint.copy(alpha = 0.02f),
                        center = petalCenter,
                        radius = petalRadius.coerceAtLeast(1f)
                    ),
                    radius = petalRadius,
                    center = petalCenter,
                    blendMode = BlendMode.Screen
                )
            }

            // Soft quiet inner obsidian core for crisp numeral contrast
            val coreRadius = maxRadius * (0.28f + 0.06f * breathOpenness)
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to DeepObsidianCanvas.copy(alpha = 0.60f),
                    0.75f to DeepObsidianCanvas.copy(alpha = 0.26f),
                    1.0f to Color.Transparent,
                    center = center,
                    radius = coreRadius
                ),
                radius = coreRadius,
                center = center
            )

            // 3. Delicate outer cadence ring sweeping cleanly across each 8-second cycle
            val ringRadius = maxRadius * 0.87f
            val ringTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
            val ringSize = Size(ringRadius * 2f, ringRadius * 2f)

            drawCircle(
                color = Color(0x14FFFFFF),
                radius = ringRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            val sweepDeg = (cycleFraction * 360f).coerceIn(0f, 360f)
            if (sweepDeg > 0.5f) {
                val strokePx = 2.5.dp.toPx()
                val arcBrush = Brush.sweepGradient(
                    0.0f to OledColors.AuraCyan.copy(alpha = 0.55f),
                    0.5f to OledColors.AuraCyan.copy(alpha = 0.85f),
                    1.0f to OledColors.IvoryButton.copy(alpha = 0.92f),
                    center = center
                )
                rotate(degrees = -90f, pivot = center) {
                    drawArc(
                        brush = arcBrush,
                        startAngle = 0f,
                        sweepAngle = sweepDeg,
                        useCenter = false,
                        topLeft = ringTopLeft,
                        size = ringSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
        }

        // Centerpiece: calm tabular 8..1 second timer (or check mark once all 8 breaths finish)
        AnimatedContent(
            targetState = isCompleted,
            transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(240)) },
            label = "haloCenter"
        ) { done ->
            if (done) {
                Surface(
                    shape = CircleShape,
                    color = OledColors.AuraCyan.copy(alpha = 0.14f),
                    border = BorderStroke(0.75.dp, OledColors.AuraCyan.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Breathing pause complete",
                        tint = OledColors.AuraCyan,
                        modifier = Modifier
                            .padding(14.dp)
                            .size(30.dp)
                    )
                }
            } else {
                Text(
                    text = secondsRemaining.toString(),
                    style = MaterialTheme.typography.displayLarge.tabular().copy(
                        fontSize = 58.sp,
                        lineHeight = 62.sp,
                        fontWeight = FontWeight.ExtraLight,
                        letterSpacing = (-1.5).sp
                    ),
                    color = OledColors.TextPrimary
                )
            }
        }
    }
}

@Composable
private fun BreathCycleDots(
    totalCycles: Int,
    completedCycles: Int,
    activeCycleIndex: Int,
    isCompleted: Boolean,
    breathOpenness: Float
) {
    val spacing = if (totalCycles <= 10) 10.dp else 6.dp
    Row(
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until totalCycles) {
            val isDone = isCompleted || i < completedCycles
            val isActive = !isCompleted && i == activeCycleIndex

            val dotSize by animateDpAsState(
                targetValue = when {
                    isActive -> 10.dp
                    isDone -> 7.dp
                    else -> 6.dp
                },
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                label = "dotSize_$i"
            )
            val dotColor by animateColorAsState(
                targetValue = when {
                    isDone -> OledColors.AuraCyan
                    isActive -> OledColors.IvoryButton
                    else -> Color(0x26FFFFFF)
                },
                animationSpec = tween(durationMillis = 280),
                label = "dotColor_$i"
            )

            if (isActive) {
                Box(
                    modifier = Modifier.size(dotSize),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val r = size.minDimension / 2f
                        drawCircle(
                            color = OledColors.AuraCyan.copy(alpha = 0.25f + 0.45f * breathOpenness),
                            radius = r,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                        drawCircle(
                            color = dotColor,
                            radius = r * (0.42f + 0.22f * breathOpenness)
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }
    }
}

private fun buildPauseStatsLine(
    todayOpens: Int,
    openLimit: Int,
    todayUsedMinutes: Int,
    timeLimitMinutes: Int
): String {
    val openPart = if (openLimit > 0) {
        val nextOpen = (todayOpens + 1).coerceAtLeast(1)
        "Open $nextOpen of $openLimit"
    } else {
        val shownOpens = todayOpens.coerceAtLeast(0)
        if (shownOpens == 1) "1 open today" else "$shownOpens opens today"
    }

    val timePart = if (timeLimitMinutes > 0) {
        "${formatMinutes(todayUsedMinutes)} / ${formatMinutes(timeLimitMinutes)} today"
    } else {
        "${formatMinutes(todayUsedMinutes)} today"
    }

    return "$openPart · $timePart"
}

private fun triggerSubtleHaptic(
    context: Context,
    view: View,
    durationMs: Long,
    amplitude: Int
) {
    val vibrated = runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator != null && vibrator.hasVibrator()) {
            val resolvedAmplitude = if (vibrator.hasAmplitudeControl()) {
                amplitude.coerceIn(1, 255)
            } else {
                VibrationEffect.DEFAULT_AMPLITUDE
            }
            vibrator.vibrate(VibrationEffect.createOneShot(durationMs, resolvedAmplitude))
            true
        } else {
            false
        }
    }.getOrDefault(false)

    if (!vibrated) {
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }
}
