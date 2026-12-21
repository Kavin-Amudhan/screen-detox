package com.bepresent.local.ui.overlay

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bepresent.local.data.prefs.ThemeMode
import com.bepresent.local.engine.LimitReason
import com.bepresent.local.engine.RuntimeSessionState
import com.bepresent.local.ui.components.AppIconBadge
import com.bepresent.local.ui.components.PrimaryPillButton
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.BePresentTheme
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import java.util.Locale

private val LimitObsidianCanvas = Color(0xFF050608)
private const val DEFAULT_TEMP_WAIT_SECONDS = 120
private const val DEFAULT_TEMP_GRANT_MINUTES = 5

private enum class LimitOverlayStage {
    LIMIT_REACHED,
    TEMP_ACCESS_WAIT
}

private data class LimitOverlayPayload(
    val packageName: String,
    val appName: String,
    val appIcon: Drawable?,
    val limitReason: LimitReason,
    val title: String,
    val subtitle: String,
    val todayUsedMinutes: Int,
    val timeLimitMinutes: Int,
    val todayOpens: Int,
    val openLimit: Int,
    val tempWaitSeconds: Int,
    val tempGrantMinutes: Int,
    val launchNonce: Long
)

class BlockOverlayActivity : ComponentActivity() {

    private var payloadState by mutableStateOf<LimitOverlayPayload?>(null)
    private var actionTaken = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        payloadState = parseIntent(intent)

        setContent {
            BePresentTheme(themeMode = ThemeMode.OLED_DARK) {
                val payload = payloadState ?: return@BePresentTheme

                // System Back press ALWAYS sends user cleanly to Home so they never leak into a blocked app.
                BackHandler(enabled = true) {
                    navigateHomeAndFinish()
                }

                LimitReachedFlow(
                    payload = payload,
                    onStayPresent = { navigateHomeAndFinish() },
                    onGrantTempAccess = { handleGrantTempAccess(payload) }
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

    private fun parseIntent(intent: Intent?): LimitOverlayPayload {
        val pkg = intent?.getStringExtra(OverlayIntentContract.EXTRA_PACKAGE_NAME).orEmpty()
        val rawName = intent?.getStringExtra(OverlayIntentContract.EXTRA_APP_NAME).orEmpty()
        val appName = rawName.ifBlank {
            pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }.ifBlank { "This app" }
        }
        val appIcon = if (pkg.isNotBlank()) {
            runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull()
        } else {
            null
        }
        val reasonRaw = intent?.getStringExtra(OverlayIntentContract.EXTRA_LIMIT_REASON).orEmpty()
        val reason = runCatching { LimitReason.valueOf(reasonRaw) }
            .getOrDefault(LimitReason.DAILY_TIME_LIMIT)
        val todayUsed = (intent?.getIntExtra(OverlayIntentContract.EXTRA_TODAY_USED_MINUTES, 0) ?: 0)
            .coerceAtLeast(0)
        val timeLimit = (intent?.getIntExtra(OverlayIntentContract.EXTRA_TIME_LIMIT_MINUTES, 0) ?: 0)
            .coerceAtLeast(0)
        val todayOpens = (intent?.getIntExtra(OverlayIntentContract.EXTRA_TODAY_OPENS, 0) ?: 0)
            .coerceAtLeast(0)
        val openLimit = (intent?.getIntExtra(OverlayIntentContract.EXTRA_OPEN_LIMIT, 0) ?: 0)
            .coerceAtLeast(0)
        val title = intent?.getStringExtra(OverlayIntentContract.EXTRA_LIMIT_TITLE).orEmpty()
            .ifBlank { "Daily limit reached" }
        val subtitle = intent?.getStringExtra(OverlayIntentContract.EXTRA_LIMIT_SUBTITLE).orEmpty()
            .ifBlank {
                defaultSubtitleFor(
                    reason = reason,
                    appName = appName,
                    todayUsedMinutes = todayUsed,
                    timeLimitMinutes = timeLimit,
                    todayOpens = todayOpens,
                    openLimit = openLimit
                )
            }
        val tempWaitSeconds = (intent?.getIntExtra(
            OverlayIntentContract.EXTRA_TEMP_WAIT_SECONDS,
            DEFAULT_TEMP_WAIT_SECONDS
        ) ?: DEFAULT_TEMP_WAIT_SECONDS).coerceIn(10, 600)
        val tempGrantMinutes = (intent?.getIntExtra(
            OverlayIntentContract.EXTRA_TEMP_GRANT_MINUTES,
            DEFAULT_TEMP_GRANT_MINUTES
        ) ?: DEFAULT_TEMP_GRANT_MINUTES).coerceIn(1, 30)

        return LimitOverlayPayload(
            packageName = pkg,
            appName = appName,
            appIcon = appIcon,
            limitReason = reason,
            title = title,
            subtitle = subtitle,
            todayUsedMinutes = todayUsed,
            timeLimitMinutes = timeLimit,
            todayOpens = todayOpens,
            openLimit = openLimit,
            tempWaitSeconds = tempWaitSeconds,
            tempGrantMinutes = tempGrantMinutes,
            launchNonce = System.nanoTime()
        )
    }

    private fun handleGrantTempAccess(payload: LimitOverlayPayload) {
        if (actionTaken) return
        actionTaken = true

        if (payload.packageName.isNotBlank()) {
            RuntimeSessionState.grantTempAccess(payload.packageName, payload.tempGrantMinutes)
            RuntimeSessionState.approveActiveSession(payload.packageName)
        }
        RuntimeSessionState.lastOverlayLaunchMillis = System.currentTimeMillis()
        finish()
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
private fun LimitReachedFlow(
    payload: LimitOverlayPayload,
    onStayPresent: () -> Unit,
    onGrantTempAccess: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var stage by remember(payload.launchNonce) { mutableStateOf(LimitOverlayStage.LIMIT_REACHED) }
    var isResumed by remember { mutableStateOf(true) }
    var elapsedWaitMs by remember(payload.launchNonce) { mutableLongStateOf(0L) }
    var wasResetByBackground by remember(payload.launchNonce) { mutableStateOf(false) }

    val totalWaitMs = remember(payload.tempWaitSeconds) { payload.tempWaitSeconds * 1000L }
    val isWaitComplete = elapsedWaitMs >= totalWaitMs

    // Keep screen awake during the uninterrupted 2-minute countdown
    KeepScreenOnEffect(
        context = context,
        keepOn = stage == LimitOverlayStage.TEMP_ACCESS_WAIT && !isWaitComplete
    )

    // Reset 2-minute countdown cleanly if user leaves the screen (ON_STOP) before it reaches 0:00
    DisposableEffect(lifecycleOwner, payload.launchNonce) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_STOP -> {
                    isResumed = false
                    if (stage == LimitOverlayStage.TEMP_ACCESS_WAIT && elapsedWaitMs < totalWaitMs) {
                        elapsedWaitMs = 0L
                        wasResetByBackground = true
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Smooth VSYNC-aligned uninterrupted 2-minute wait loop
    LaunchedEffect(stage, isResumed, payload.launchNonce, totalWaitMs) {
        if (stage != LimitOverlayStage.TEMP_ACCESS_WAIT || !isResumed) return@LaunchedEffect
        if (elapsedWaitMs >= totalWaitMs) return@LaunchedEffect

        val startElapsedMs = SystemClock.elapsedRealtime() - elapsedWaitMs
        while (isResumed && stage == LimitOverlayStage.TEMP_ACCESS_WAIT) {
            withFrameMillis {
                elapsedWaitMs = (SystemClock.elapsedRealtime() - startElapsedMs).coerceAtMost(totalWaitMs)
            }
            if (elapsedWaitMs >= totalWaitMs) break
        }
    }

    // Gentle haptic cue when 2-minute wait completes
    LaunchedEffect(isWaitComplete, stage) {
        if (stage == LimitOverlayStage.TEMP_ACCESS_WAIT && isWaitComplete) {
            triggerCompletionHaptic(context, view)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LimitObsidianCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        AnimatedContent(
            targetState = stage,
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(220)) },
            label = "limitOverlayStage"
        ) { currentStage ->
            when (currentStage) {
                LimitOverlayStage.LIMIT_REACHED -> {
                    LimitReachedMainView(
                        payload = payload,
                        onStayPresent = onStayPresent,
                        onRequestMoreTime = {
                            elapsedWaitMs = 0L
                            wasResetByBackground = false
                            stage = LimitOverlayStage.TEMP_ACCESS_WAIT
                        }
                    )
                }

                LimitOverlayStage.TEMP_ACCESS_WAIT -> {
                    val remainingSeconds = if (isWaitComplete) {
                        0
                    } else {
                        ((totalWaitMs - elapsedWaitMs + 999L) / 1000L).toInt().coerceAtLeast(1)
                    }
                    val progress = (elapsedWaitMs.toFloat() / totalWaitMs.toFloat()).coerceIn(0f, 1f)

                    TempAccessWaitView(
                        payload = payload,
                        remainingSeconds = remainingSeconds,
                        progress = progress,
                        isComplete = isWaitComplete,
                        wasResetByBackground = wasResetByBackground,
                        onStayPresent = onStayPresent,
                        onOpenForTempMinutes = onGrantTempAccess,
                        onCancelWait = {
                            elapsedWaitMs = 0L
                            wasResetByBackground = false
                            stage = LimitOverlayStage.LIMIT_REACHED
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LimitReachedMainView(
    payload: LimitOverlayPayload,
    onStayPresent: () -> Unit,
    onRequestMoreTime: () -> Unit
) {
    val isOpenLimit = payload.limitReason == LimitReason.DAILY_OPEN_LIMIT
    val kickerText = if (isOpenLimit) "DAILY OPEN LIMIT" else "DAILY TIME LIMIT"

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Quiet top eyebrow
        KickerLabel(
            text = kickerText,
            dotColor = OledColors.AuraAmber,
            modifier = Modifier.padding(top = 20.dp)
        )

        // Centerpiece: Real app icon + title + clear quota stat
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            AppIconBadge(
                icon = payload.appIcon,
                appName = payload.appName,
                size = 58.dp
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = payload.title,
                style = MaterialTheme.typography.headlineMedium,
                color = OledColors.TextPrimary,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = payload.subtitle,
                style = MaterialTheme.typography.bodyLarge.tabular(),
                color = OledColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            val heroStat = buildHeroStat(payload)
            if (heroStat != null) {
                Spacer(modifier = Modifier.height(28.dp))
                Text(
                    text = heroStat.first,
                    style = MaterialTheme.typography.displayMedium.tabular().copy(
                        fontSize = 48.sp,
                        lineHeight = 52.sp,
                        fontWeight = FontWeight.ExtraLight
                    ),
                    color = OledColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = heroStat.second,
                    style = MaterialTheme.typography.bodySmall,
                    color = OledColors.TextTertiary
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "Limits reset at midnight.",
                style = MaterialTheme.typography.bodySmall,
                color = OledColors.TextTertiary
            )
        }

        // Bottom controls: Prominent Ivory "Stay Present" + subtle "Need 5 more minutes?"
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

            Spacer(modifier = Modifier.height(10.dp))

            TextButton(
                onClick = onRequestMoreTime,
                modifier = Modifier.height(46.dp)
            ) {
                Text(
                    text = "Need ${payload.tempGrantMinutes} more minutes?",
                    style = MaterialTheme.typography.labelLarge,
                    color = OledColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun TempAccessWaitView(
    payload: LimitOverlayPayload,
    remainingSeconds: Int,
    progress: Float,
    isComplete: Boolean,
    wasResetByBackground: Boolean,
    onStayPresent: () -> Unit,
    onOpenForTempMinutes: () -> Unit,
    onCancelWait: () -> Unit
) {
    val waitLabel = formatWaitDurationWords(payload.tempWaitSeconds)

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Quiet top header with app icon
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 18.dp)
        ) {
            KickerLabel(
                text = "TEMPORARY ACCESS",
                dotColor = if (isComplete) OledColors.AuraCyan else OledColors.AuraAmber
            )
            Spacer(modifier = Modifier.height(16.dp))
            AppIconBadge(
                icon = payload.appIcon,
                appName = payload.appName,
                size = 44.dp
            )
        }

        // Centerpiece: Precision radial countdown ring 2:00 -> 0:00
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier.size(238.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val minDim = size.minDimension
                    if (minDim <= 0f) return@Canvas

                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = minDim / 2f - 10.dp.toPx()
                    val topLeft = Offset(center.x - radius, center.y - radius)
                    val arcSize = Size(radius * 2f, radius * 2f)

                    // Subtle matte track hairline
                    drawCircle(
                        color = Color(0x14FFFFFF),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )

                    val sweepDeg = (progress * 360f).coerceIn(0f, 360f)
                    if (sweepDeg > 0.5f) {
                        val arcBrush = Brush.sweepGradient(
                            0.0f to (if (isComplete) OledColors.AuraCyan else OledColors.AuraAmber).copy(alpha = 0.6f),
                            0.65f to if (isComplete) OledColors.AuraCyan else OledColors.AuraAmber,
                            1.0f to OledColors.IvoryButton,
                            center = center
                        )
                        rotate(degrees = -90f, pivot = center) {
                            drawArc(
                                brush = arcBrush,
                                startAngle = 0f,
                                sweepAngle = sweepDeg,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }

                AnimatedContent(
                    targetState = isComplete,
                    transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(220)) },
                    label = "waitRingCenter"
                ) { done ->
                    if (done) {
                        Surface(
                            shape = CircleShape,
                            color = OledColors.AuraCyan.copy(alpha = 0.14f),
                            border = BorderStroke(0.75.dp, OledColors.AuraCyan.copy(alpha = 0.55f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Wait complete",
                                tint = OledColors.AuraCyan,
                                modifier = Modifier
                                    .padding(14.dp)
                                    .size(30.dp)
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formatWaitClock(remainingSeconds),
                                style = MaterialTheme.typography.displayLarge.tabular().copy(
                                    fontSize = 54.sp,
                                    lineHeight = 58.sp,
                                    fontWeight = FontWeight.ExtraLight,
                                    letterSpacing = (-1.4).sp
                                ),
                                color = OledColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "uninterrupted",
                                style = MaterialTheme.typography.bodySmall,
                                color = OledColors.TextSecondary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            Text(
                text = if (isComplete) {
                    "${payload.tempGrantMinutes} extra minutes ready"
                } else {
                    "Wait $waitLabel to unlock ${payload.tempGrantMinutes} extra minutes. Leaving this screen resets the timer."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isComplete) OledColors.AuraCyan else OledColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            if (wasResetByBackground && !isComplete) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Timer reset when you left this screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OledColors.AuraAmber,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Bottom controls: Always-available Stay Present + Unlocked "Open <App> for 5 minutes"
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

            if (isComplete) {
                OutlinedButton(
                    onClick = onOpenForTempMinutes,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = CircleShape,
                    border = BorderStroke(0.75.dp, OledColors.AuraCyan.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = OledColors.CardSurface,
                        contentColor = OledColors.TextPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = "Open ${payload.appName} for ${payload.tempGrantMinutes} minutes",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            } else {
                TextButton(
                    onClick = onCancelWait,
                    modifier = Modifier.height(44.dp)
                ) {
                    Text(
                        text = "Back",
                        style = MaterialTheme.typography.labelLarge,
                        color = OledColors.TextTertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun KickerLabel(
    text: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp),
            color = OledColors.TextSecondary
        )
    }
}

@Composable
private fun KeepScreenOnEffect(context: Context, keepOn: Boolean) {
    DisposableEffect(context, keepOn) {
        val window = context.findHostActivity()?.window
        if (keepOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

private fun buildHeroStat(payload: LimitOverlayPayload): Pair<String, String>? = when (payload.limitReason) {
    LimitReason.DAILY_TIME_LIMIT -> {
        if (payload.timeLimitMinutes > 0) {
            "${formatMinutes(payload.todayUsedMinutes)} / ${formatMinutes(payload.timeLimitMinutes)}" to "used today"
        } else {
            null
        }
    }
    LimitReason.DAILY_OPEN_LIMIT -> {
        if (payload.openLimit > 0) {
            "${payload.todayOpens} / ${payload.openLimit}" to "opens today"
        } else {
            null
        }
    }
}

private fun defaultSubtitleFor(
    reason: LimitReason,
    appName: String,
    todayUsedMinutes: Int,
    timeLimitMinutes: Int,
    todayOpens: Int,
    openLimit: Int
): String = when (reason) {
    LimitReason.DAILY_TIME_LIMIT -> {
        if (timeLimitMinutes > 0) {
            "${formatMinutes(todayUsedMinutes)} / ${formatMinutes(timeLimitMinutes)} used on $appName today"
        } else {
            "You've reached today's time limit for $appName."
        }
    }
    LimitReason.DAILY_OPEN_LIMIT -> {
        if (openLimit > 0) {
            "$todayOpens / $openLimit opens used on $appName today"
        } else {
            "You've reached today's open limit for $appName."
        }
    }
}

private fun formatWaitClock(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%d:%02d", mins, secs)
}

private fun formatWaitDurationWords(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(1)
    return if (safe % 60 == 0) {
        val mins = safe / 60
        if (mins == 1) "1 minute" else "$mins minutes"
    } else {
        "$safe seconds"
    }
}

private fun triggerCompletionHaptic(context: Context, view: View) {
    val vibrated = runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator != null && vibrator.hasVibrator()) {
            val amp = if (vibrator.hasAmplitudeControl()) 80 else VibrationEffect.DEFAULT_AMPLITUDE
            vibrator.vibrate(VibrationEffect.createOneShot(26L, amp))
            true
        } else {
            false
        }
    }.getOrDefault(false)

    if (!vibrated) {
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
