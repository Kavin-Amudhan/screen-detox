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
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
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
import kotlinx.coroutines.withContext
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
        // Keep the display awake across the entire mindful breathing session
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
            ?: DEFAULT_PAUSE_CYCLES).coerceAtLeast(1)
        val cycleSeconds = (intent?.getIntExtra(
            OverlayIntentContract.EXTRA_PAUSE_CYCLE_SECONDS,
            DEFAULT_PAUSE_CYCLE_SECONDS
        ) ?: DEFAULT_PAUSE_CYCLE_SECONDS).coerceAtLeast(2)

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
        val appContext = applicationContext
        backgroundScope.launch {
            val app = appContext as? BePresentApp ?: return@launch
            runCatching {
                app.database.pauseEventDao().insert(
                    PauseEventEntity(
                        dateKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
                        packageName = payload.packageName,
                        outcome = PauseEventEntity.OUTCOME_STAY_PRESENT,
                        timestampMillis = System.currentTimeMillis()
                    )
                )
            }
            runCatching { BePresentWidget.refreshAll(appContext) }
        }
        navigateHomeAndFinish()
    }

    private fun handleContinue(payload: FastPausePayload) {
        if (actionTaken) return
        actionTaken = true

        val todayKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val appContext = applicationContext

        // Record confirmed open cleanly in Room + RuntimeSessionState before exiting into the app
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                val app = appContext as? BePresentApp
                if (app != null && payload.packageName.isNotBlank()) {
                    runCatching {
                        app.database.pauseEventDao().insert(
                            PauseEventEntity(
                                dateKey = todayKey,
                                packageName = payload.packageName,
                                outcome = PauseEventEntity.OUTCOME_CONTINUE,
                                timestampMillis = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
            if (payload.packageName.isNotBlank()) {
                RuntimeSessionState.recordLocalOpen(payload.packageName, todayKey)
                RuntimeSessionState.approveActiveSession(payload.packageName)
            }
            RuntimeSessionState.lastOverlayLaunchMillis = System.currentTimeMillis()
            finish()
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
    val cycleDurationMs = remember(payload.pauseCycleSeconds) { payload.pauseCycleSeconds.toLong() * 1000L }
    val totalDurationMs = remember(totalCycles, cycleDurationMs) { totalCycles.toLong() * cycleDurationMs }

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
    val currentCycleIndex = if (isCompleted) {
        totalCycles - 1
    } else {
        (elapsedTotalMs / cycleDurationMs).toInt().coerceIn(0, totalCycles - 1)
    }
    val elapsedInCycleMs = if (isCompleted) cycleDurationMs else elapsedTotalMs % cycleDurationMs
    val cycleFraction = (elapsedInCycleMs.toFloat() / cycleDurationMs.toFloat()).coerceIn(0f, 1f)

    val phase = when {
        isCompleted -> BreathPhase.COMPLETE
        cycleFraction < 0.5f -> BreathPhase.INHALE
        else -> BreathPhase.EXHALE
    }

    // Smooth sinusoidal expansion during first half (inhale) and contraction during second half (exhale)
    val breathOpenness = when (phase) {
        BreathPhase.INHALE -> {
            val t = (cycleFraction / 0.5f).coerceIn(0f, 1f)
            (0.5 - 0.5 * cos(t * PI)).toFloat()
        }
        BreathPhase.EXHALE -> {
            val t = ((cycleFraction - 0.5f) / 0.5f).coerceIn(0f, 1f)
            (0.5 + 0.5 * cos(t * PI)).toFloat()
        }
        BreathPhase.COMPLETE -> 0.30f
    }

    // Soft haptic tick on every Breathe in / Breathe out transition and completion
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
            // Quiet top header: real app icon + app name + subtle opens/time stat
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

            // Centerpiece: pure serene breathing circle with NO numeric timers or counters
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                SereneBreathingCircle(
                    breathOpenness = breathOpenness,
                    isCompleted = isCompleted
                )

                Spacer(modifier = Modifier.height(30.dp))

                AnimatedContent(
                    targetState = phase,
                    transitionSpec = {
                        fadeIn(tween(380, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(280, easing = FastOutSlowInEasing))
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
                        fontWeight = FontWeight.Light,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Bottom tactile controls: Ivory Stay Present CTA + timer-free locked/unlocked button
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
                        text = if (isCompleted) "Open ${payload.appName}" else "Breathe to continue",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isCompleted) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SereneBreathingCircle(
    breathOpenness: Float,
    isCompleted: Boolean
) {
    Box(
        modifier = Modifier.size(276.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            if (minDim <= 0f) return@Canvas

            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = minDim / 2f

            // 1. Soft atmospheric radial breath luminance
            val ambientAlpha = 0.05f + 0.11f * breathOpenness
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

            // 2. Organic 6-petal translucent botanical breathing bloom
            val petalCount = 6
            val petalRadius = maxRadius * (0.24f + 0.16f * breathOpenness)
            val petalDistance = maxRadius * (0.04f + 0.23f * breathOpenness)
            val rotationDeg = -90f + 38f * breathOpenness

            for (i in 0 until petalCount) {
                val angleRad = (rotationDeg + i * (360f / petalCount)) * (PI / 180.0)
                val petalCenter = Offset(
                    x = center.x + cos(angleRad).toFloat() * petalDistance,
                    y = center.y + sin(angleRad).toFloat() * petalDistance
                )
                val petalTint = if (i % 2 == 0) OledColors.AuraCyan else OledColors.AuraBlue
                val petalAlpha = if (isCompleted) 0.16f else (0.11f + 0.10f * breathOpenness)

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

            // 3. Whisper-thin breathing boundary ring expanding & contracting gently with the petals
            val breathingRingRadius = maxRadius * (0.34f + 0.46f * breathOpenness)
            drawCircle(
                color = OledColors.AuraCyan.copy(alpha = 0.10f + 0.16f * breathOpenness),
                radius = breathingRingRadius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        if (isCompleted) {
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
        "Open $nextOpen / $openLimit"
    } else {
        val shownOpens = todayOpens.coerceAtLeast(0)
        if (shownOpens == 1) "1 open" else "$shownOpens opens"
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
