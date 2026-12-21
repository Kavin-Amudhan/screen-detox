package com.bepresent.local.ui.overlay

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bepresent.local.BePresentApp
import com.bepresent.local.data.db.PauseEventEntity
import com.bepresent.local.data.prefs.ThemeMode
import com.bepresent.local.engine.RuntimeSessionState
import com.bepresent.local.ui.theme.BePresentTheme
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.widget.BePresentWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private data class FastPausePayload(
    val packageName: String,
    val appName: String,
    val todayOpens: Int,
    val todayUsedMinutes: Int,
    val pauseSeconds: Int,
    val cooldownSeconds: Int,
    val launchNonce: Long
)

class FastAwarenessPauseActivity : ComponentActivity() {

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var payloadState by mutableStateOf<FastPausePayload?>(null)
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
        val opens = (intent?.getIntExtra(OverlayIntentContract.EXTRA_TODAY_OPENS, 1) ?: 1).coerceAtLeast(1)
        val usedMinutes = (intent?.getIntExtra(OverlayIntentContract.EXTRA_TODAY_USED_MINUTES, 0) ?: 0).coerceAtLeast(0)
        val pauseSeconds = (intent?.getIntExtra(OverlayIntentContract.EXTRA_PAUSE_SECONDS, 5) ?: 5).coerceIn(1, 30)
        val cooldownSeconds = (intent?.getIntExtra(OverlayIntentContract.EXTRA_PAUSE_COOLDOWN_SECONDS, 90) ?: 90).coerceAtLeast(15)

        return FastPausePayload(
            packageName = pkg,
            appName = appName,
            todayOpens = opens,
            todayUsedMinutes = usedMinutes,
            pauseSeconds = pauseSeconds,
            cooldownSeconds = cooldownSeconds,
            launchNonce = System.nanoTime()
        )
    }

    private fun handleStayPresent(payload: FastPausePayload) {
        if (actionTaken) return
        actionTaken = true

        logOutcomeAsync(payload.packageName, PauseEventEntity.OUTCOME_STAY_PRESENT, refreshWidget = true)
        navigateHomeAndFinish()
    }

    private fun handleContinue(payload: FastPausePayload) {
        if (actionTaken) return
        actionTaken = true

        if (payload.packageName.isNotBlank()) {
            RuntimeSessionState.grantPauseCooldown(payload.packageName, payload.cooldownSeconds)
        }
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

    var remainingSeconds by remember(payload.launchNonce) { mutableIntStateOf(payload.pauseSeconds) }
    var elapsedMillis by remember(payload.launchNonce) { mutableLongStateOf(0L) }
    val totalDurationMillis = remember(payload.pauseSeconds) { payload.pauseSeconds * 1000L }

    LaunchedEffect(payload.launchNonce, payload.pauseSeconds) {
        val startMillis = System.currentTimeMillis()
        while (true) {
            val elapsed = (System.currentTimeMillis() - startMillis).coerceAtMost(totalDurationMillis)
            elapsedMillis = elapsed
            val left = ((totalDurationMillis - elapsed + 999L) / 1000L).toInt().coerceAtLeast(0)
            remainingSeconds = left
            if (elapsed >= totalDurationMillis) {
                remainingSeconds = 0
                break
            }
            delay(40L)
        }
    }

    val isUnlocked = remainingSeconds == 0
    val progress = (elapsedMillis.toFloat() / totalDurationMillis.toFloat()).coerceIn(0f, 1f)
    val smoothProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 120, easing = LinearEasing),
        label = "pauseRingProgress"
    )

    val breathPhaseLabel = remember(remainingSeconds, payload.pauseSeconds) {
        when {
            remainingSeconds == 0 -> "Mindful choice"
            remainingSeconds > payload.pauseSeconds / 2 -> "Breathe in..."
            else -> "Breathe out..."
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        OledColors.PureBlack,
                        OledColors.MidnightBg,
                        OledColors.PureBlack
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top subtle badge + live usage stats pill
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = OledColors.CardSurface,
                    border = BorderStroke(1.dp, OledColors.BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SelfImprovement,
                            contentDescription = null,
                            tint = OledColors.AuraCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "BePresent Pause",
                            style = MaterialTheme.typography.labelMedium,
                            color = OledColors.TextSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = "Pause before ${payload.appName}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = OledColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Live stats pill: "Opened Xx today • Xm used"
                Surface(
                    shape = CircleShape,
                    color = OledColors.ElevatedSurface,
                    border = BorderStroke(1.dp, OledColors.AuraCyan.copy(alpha = 0.28f))
                ) {
                    Text(
                        text = "Opened ${payload.todayOpens}x today • ${formatPauseMinutes(payload.todayUsedMinutes)} used",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OledColors.AuraCyan,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // Centerpiece animated 5-second breathing circle
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BreathingCountdownOrb(
                    remainingSeconds = remainingSeconds,
                    progress = smoothProgress,
                    isUnlocked = isUnlocked
                )

                Spacer(modifier = Modifier.height(18.dp))

                AnimatedContent(
                    targetState = breathPhaseLabel,
                    transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(250)) },
                    label = "breathLabel"
                ) { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isUnlocked) OledColors.AuraCyan else OledColors.TextSecondary,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (isUnlocked) {
                        "Do you still want to open ${payload.appName}?"
                    } else {
                        "Take one slow breath before deciding."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = OledColors.TextSecondary.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center
                )
            }

            // Bottom action buttons
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = onStayPresent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OledColors.AuraCyan,
                        contentColor = OledColors.PureBlack
                    )
                ) {
                    Text(
                        text = "Stay Present",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onContinue,
                    enabled = isUnlocked,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isUnlocked) {
                            OledColors.BorderSubtle
                        } else {
                            OledColors.BorderSubtle.copy(alpha = 0.4f)
                        }
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = OledColors.TextPrimary,
                        disabledContentColor = OledColors.TextSecondary.copy(alpha = 0.45f)
                    )
                ) {
                    Text(
                        text = if (isUnlocked) {
                            "Continue to ${payload.appName}"
                        } else {
                            "Continue to ${payload.appName} (${remainingSeconds}s)"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun BreathingCountdownOrb(
    remainingSeconds: Int,
    progress: Float,
    isUnlocked: Boolean
) {
    val infiniteTransition = rememberInfiniteTransition(label = "breathingTransition")
    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathScale"
    )

    val outerGlowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "outerGlowAlpha"
    )

    Box(
        modifier = Modifier.size(236.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f

            // Ambient radial OLED aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        OledColors.AuraCyan.copy(alpha = outerGlowAlpha),
                        OledColors.AuraBlue.copy(alpha = outerGlowAlpha * 0.55f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxRadius
                ),
                radius = maxRadius,
                center = center
            )

            // Pulsing inhale/exhale breathing disc
            val breathRadius = maxRadius * 0.70f * breathScale
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        OledColors.AuraCyan.copy(alpha = 0.38f),
                        OledColors.AuraBlue.copy(alpha = 0.22f),
                        OledColors.AuraViolet.copy(alpha = 0.10f)
                    ),
                    center = center,
                    radius = breathRadius.coerceAtLeast(1f)
                ),
                radius = breathRadius,
                center = center
            )

            // Subtle breathing ring outline
            drawCircle(
                color = OledColors.AuraCyan.copy(alpha = 0.35f),
                radius = breathRadius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Static track for countdown ring
            val ringStroke = 5.dp.toPx()
            val ringRadius = maxRadius * 0.80f
            val arcTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
            val arcSize = Size(ringRadius * 2f, ringRadius * 2f)

            drawArc(
                color = OledColors.BorderSubtle.copy(alpha = 0.65f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = ringStroke, cap = StrokeCap.Round)
            )

            // Smooth sweeping countdown progress arc
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        OledColors.AuraCyan,
                        OledColors.AuraBlue,
                        OledColors.AuraViolet,
                        OledColors.AuraCyan
                    ),
                    center = center
                ),
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = ringStroke, cap = StrokeCap.Round)
            )
        }

        AnimatedContent(
            targetState = isUnlocked,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) },
            label = "orbCenter"
        ) { unlocked ->
            if (unlocked) {
                Surface(
                    shape = CircleShape,
                    color = OledColors.AuraCyan.copy(alpha = 0.18f),
                    border = BorderStroke(1.5.dp, OledColors.AuraCyan)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Pause complete",
                        tint = OledColors.AuraCyan,
                        modifier = Modifier
                            .padding(14.dp)
                            .size(36.dp)
                    )
                }
            } else {
                Text(
                    text = remainingSeconds.toString(),
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 56.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = OledColors.TextPrimary,
                    fontWeight = FontWeight.Light
                )
            }
        }
    }
}

private fun formatPauseMinutes(minutes: Int): String {
    if (minutes < 60) return "${minutes}m"
    val h = minutes / 60
    val m = minutes % 60
    return if (m == 0) "${h}h" else "${h}h ${m}m"
}
