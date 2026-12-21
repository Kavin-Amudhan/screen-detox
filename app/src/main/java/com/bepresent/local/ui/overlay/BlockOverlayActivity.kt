package com.bepresent.local.ui.overlay

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bepresent.local.BePresentApp
import com.bepresent.local.data.db.FocusSessionEntity
import com.bepresent.local.data.db.PauseEventEntity
import com.bepresent.local.data.prefs.ThemeMode
import com.bepresent.local.engine.BlockReason
import com.bepresent.local.engine.RuntimeSessionState
import com.bepresent.local.engine.StrictEscapePhraseGenerator
import com.bepresent.local.ui.components.AppIconBadge
import com.bepresent.local.ui.components.PrimaryPillButton
import com.bepresent.local.ui.components.formatCountdown
import com.bepresent.local.ui.theme.BePresentTheme
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import com.bepresent.local.widget.BePresentWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val STRICT_ESCAPE_WAIT_SECONDS = 120
private const val TEMP_UNLOCK_MINUTES = 5
private const val DOOMSCROLL_SNOOZE_MINUTES = 5

private data class BlockOverlayPayload(
    val packageName: String,
    val appName: String,
    val appIcon: Drawable?,
    val blockReason: BlockReason,
    val title: String,
    val subtitle: String,
    val strictMode: Boolean,
    val endsAtMillis: Long,
    val normalDelaySeconds: Int,
    val continuousMinutes: Int,
    val focusSessionId: Long,
    val launchNonce: Long
)

class BlockOverlayActivity : ComponentActivity() {

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var payloadState by mutableStateOf<BlockOverlayPayload?>(null)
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

                // System Back press ALWAYS routes to Home so user can NEVER press Back into a blocked app.
                BackHandler(enabled = true) {
                    if (payload.blockReason == BlockReason.DOOMSCROLL_NUDGE) {
                        handleDoomscrollStayPresent(payload)
                    } else {
                        navigateHomeAndFinish()
                    }
                }

                when {
                    payload.blockReason == BlockReason.DOOMSCROLL_NUDGE -> {
                        DoomscrollNudgeScreen(
                            payload = payload,
                            onStayPresent = { handleDoomscrollStayPresent(payload) },
                            onSnoozeFiveMinutes = { handleDoomscrollSnooze(payload) }
                        )
                    }

                    payload.strictMode -> {
                        StrictHardBlockScreen(
                            payload = payload,
                            onReturnHome = { navigateHomeAndFinish() },
                            onSessionNaturallyEnded = { finishAfterSessionEnd(payload) },
                            onStrictEscapeConfirmed = { completeStrictEscape(payload) }
                        )
                    }

                    else -> {
                        NormalHardBlockScreen(
                            payload = payload,
                            onStayPresent = { navigateHomeAndFinish() },
                            onSessionNaturallyEnded = { finishAfterSessionEnd(payload) },
                            onGrantTemporaryUnlock = { handleNormalTemporaryUnlock(payload) }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        actionTaken = false
        payloadState = parseIntent(intent)
    }

    private fun parseIntent(intent: Intent?): BlockOverlayPayload {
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
        val reasonRaw = intent?.getStringExtra(OverlayIntentContract.EXTRA_BLOCK_REASON).orEmpty()
        val reason = runCatching { BlockReason.valueOf(reasonRaw) }.getOrDefault(BlockReason.FOCUS_SESSION)
        val title = intent?.getStringExtra(OverlayIntentContract.EXTRA_BLOCK_TITLE).orEmpty()
            .ifBlank { defaultTitleFor(reason, appName) }
        val subtitle = intent?.getStringExtra(OverlayIntentContract.EXTRA_BLOCK_SUBTITLE).orEmpty()
            .ifBlank { defaultSubtitleFor(reason, appName) }
        val strictMode = (intent?.getBooleanExtra(OverlayIntentContract.EXTRA_STRICT_MODE, false) ?: false) ||
            reason == BlockReason.STRICT_TAMPER_GUARD
        val endsAtMillis = intent?.getLongExtra(OverlayIntentContract.EXTRA_ENDS_AT_MILLIS, -1L) ?: -1L
        val normalDelaySeconds = (intent?.getIntExtra(OverlayIntentContract.EXTRA_NORMAL_DELAY_SECONDS, 20) ?: 20)
            .coerceIn(5, 120)
        val continuousMinutes = (intent?.getIntExtra(OverlayIntentContract.EXTRA_CONTINUOUS_MINUTES, 15) ?: 15)
            .coerceAtLeast(1)
        val focusSessionId = intent?.getLongExtra(OverlayIntentContract.EXTRA_FOCUS_SESSION_ID, -1L) ?: -1L

        return BlockOverlayPayload(
            packageName = pkg,
            appName = appName,
            appIcon = appIcon,
            blockReason = reason,
            title = title,
            subtitle = subtitle,
            strictMode = strictMode,
            endsAtMillis = endsAtMillis,
            normalDelaySeconds = normalDelaySeconds,
            continuousMinutes = continuousMinutes,
            focusSessionId = focusSessionId,
            launchNonce = System.nanoTime()
        )
    }

    private fun handleDoomscrollStayPresent(payload: BlockOverlayPayload) {
        if (actionTaken) return
        actionTaken = true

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

    private fun handleDoomscrollSnooze(payload: BlockOverlayPayload) {
        if (actionTaken) return
        actionTaken = true

        if (payload.packageName.isNotBlank()) {
            RuntimeSessionState.grantDoomscrollSnooze(payload.packageName, DOOMSCROLL_SNOOZE_MINUTES)
        }
        finish()
    }

    private fun handleNormalTemporaryUnlock(payload: BlockOverlayPayload) {
        if (actionTaken) return
        actionTaken = true

        if (payload.packageName.isNotBlank()) {
            RuntimeSessionState.grantNormalUnlock(payload.packageName, TEMP_UNLOCK_MINUTES)
        }
        finish()
    }

    private fun finishAfterSessionEnd(payload: BlockOverlayPayload) {
        if (actionTaken) return
        actionTaken = true

        val appContext = applicationContext
        backgroundScope.launch {
            val app = appContext as? BePresentApp
            if (app != null && payload.focusSessionId > 0L) {
                runCatching {
                    val active = app.database.focusSessionDao().getActiveSession()
                    if (active != null &&
                        active.id == payload.focusSessionId &&
                        System.currentTimeMillis() >= active.plannedEndTimeMillis
                    ) {
                        app.database.focusSessionDao().update(
                            active.copy(
                                status = FocusSessionEntity.STATUS_COMPLETED,
                                actualEndTimeMillis = active.plannedEndTimeMillis
                            )
                        )
                    }
                }
                runCatching { BePresentWidget.refreshAll(appContext) }
            }
            withContext(Dispatchers.Main) {
                finish()
            }
        }
    }

    private fun completeStrictEscape(payload: BlockOverlayPayload) {
        if (actionTaken) return
        actionTaken = true

        val appContext = applicationContext
        backgroundScope.launch {
            val app = appContext as? BePresentApp
            var escapedFocusSession = false

            if (app != null) {
                runCatching {
                    val active = app.database.focusSessionDao().getActiveSession()
                    val shouldEscapeSession = active != null &&
                        active.status == FocusSessionEntity.STATUS_ACTIVE &&
                        (active.id == payload.focusSessionId || active.strictMode)
                    if (shouldEscapeSession && active != null) {
                        app.database.focusSessionDao().update(
                            active.copy(
                                status = FocusSessionEntity.STATUS_ESCAPED_STRICT,
                                actualEndTimeMillis = System.currentTimeMillis()
                            )
                        )
                        escapedFocusSession = true
                    }
                }
            }

            if (payload.packageName.isNotBlank()) {
                if (!escapedFocusSession ||
                    payload.blockReason == BlockReason.SCHEDULE ||
                    payload.blockReason == BlockReason.STRICT_TAMPER_GUARD
                ) {
                    RuntimeSessionState.grantNormalUnlock(payload.packageName, TEMP_UNLOCK_MINUTES)
                }
                RuntimeSessionState.grantPauseCooldown(payload.packageName, TEMP_UNLOCK_MINUTES * 60)
            }
            RuntimeSessionState.lastOverlayLaunchMillis = System.currentTimeMillis()

            runCatching { BePresentWidget.refreshAll(appContext) }

            delay(150L)
            withContext(Dispatchers.Main) {
                finish()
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

/* ============================================================================
 * MODE A: Doomscrolling Nudge (BlockReason.DOOMSCROLL_NUDGE)
 * ============================================================================ */

@Composable
private fun DoomscrollNudgeScreen(
    payload: BlockOverlayPayload,
    onStayPresent: () -> Unit,
    onSnoozeFiveMinutes: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledColors.PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Quiet top header
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 20.dp)
            ) {
                KickerLabel(
                    text = "CHECK-IN",
                    dotColor = OledColors.AuraAmber
                )
                Spacer(modifier = Modifier.height(18.dp))
                AppIconBadge(
                    icon = payload.appIcon,
                    appName = payload.appName,
                    size = 48.dp
                )
            }

            // Editorial metric centerpiece
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${payload.continuousMinutes}m",
                    style = MaterialTheme.typography.displayLarge.tabular().copy(
                        fontSize = 68.sp,
                        lineHeight = 72.sp,
                        fontWeight = FontWeight.ExtraLight
                    ),
                    color = OledColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "continuous in ${payload.appName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OledColors.AuraAmber
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = payload.title.ifBlank { "Take a breath" },
                    style = MaterialTheme.typography.headlineMedium,
                    color = OledColors.TextPrimary,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Step away now to reclaim your focus.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OledColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
            }

            // Tactile bottom actions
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
                    onClick = onSnoozeFiveMinutes,
                    modifier = Modifier.height(44.dp)
                ) {
                    Text(
                        text = "5 more minutes",
                        style = MaterialTheme.typography.labelLarge,
                        color = OledColors.TextSecondary
                    )
                }
            }
        }
    }
}

/* ============================================================================
 * MODE B: Normal Hard Block (strictMode == false)
 * ============================================================================ */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NormalHardBlockScreen(
    payload: BlockOverlayPayload,
    onStayPresent: () -> Unit,
    onSessionNaturallyEnded: () -> Unit,
    onGrantTemporaryUnlock: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember { mutableStateOf(true) }
    var tempAccessExpanded by remember(payload.launchNonce) { mutableStateOf(false) }
    var delayRemaining by remember(payload.launchNonce) { mutableIntStateOf(payload.normalDelaySeconds) }
    var delayResetNotice by remember(payload.launchNonce) { mutableStateOf(false) }
    var selectedChip by remember(payload.launchNonce) { mutableStateOf("") }
    var customReason by remember(payload.launchNonce) { mutableStateOf("") }

    val remainingMillis = rememberLiveRemainingMillis(
        endsAtMillis = payload.endsAtMillis,
        launchNonce = payload.launchNonce,
        onEnded = onSessionNaturallyEnded
    )

    // Keep display awake while normal delay countdown is actively ticking
    KeepScreenOnEffect(
        context = context,
        keepOn = tempAccessExpanded && delayRemaining > 0
    )

    // Reset temporary access countdown if activity goes to background (ON_STOP)
    DisposableEffect(lifecycleOwner, payload.launchNonce) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_STOP -> {
                    isResumed = false
                    if (tempAccessExpanded && delayRemaining > 0) {
                        delayRemaining = payload.normalDelaySeconds
                        delayResetNotice = true
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(tempAccessExpanded, isResumed, payload.launchNonce) {
        if (!tempAccessExpanded) {
            delayRemaining = payload.normalDelaySeconds
            delayResetNotice = false
            return@LaunchedEffect
        }
        if (!isResumed) return@LaunchedEffect

        while (delayRemaining > 0 && isResumed && tempAccessExpanded) {
            delay(1000L)
            if (isResumed && tempAccessExpanded) {
                delayRemaining = (delayRemaining - 1).coerceAtLeast(0)
            }
        }
    }

    val effectiveReason = remember(selectedChip, customReason) {
        customReason.trim().ifBlank { selectedChip.trim() }
    }
    val canUnlock = delayRemaining == 0 && effectiveReason.length >= 2
    val presetReasons = remember {
        listOf("Quick reply", "Important check", "Work", "Lookup")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledColors.PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(22.dp))

            KickerLabel(
                text = kickerLabelFor(payload.blockReason),
                dotColor = OledColors.AuraCyan
            )

            Spacer(modifier = Modifier.height(28.dp))

            AppIconBadge(
                icon = payload.appIcon,
                appName = payload.appName,
                size = 56.dp
            )

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = payload.title,
                style = MaterialTheme.typography.headlineMedium,
                color = OledColors.TextPrimary,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = payload.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = OledColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            if (payload.endsAtMillis > 0L) {
                Spacer(modifier = Modifier.height(34.dp))
                EditorialCountdownBlock(
                    caption = "REMAINING",
                    remainingMillis = remainingMillis,
                    accentColor = OledColors.TextPrimary
                )
            } else {
                Spacer(modifier = Modifier.height(36.dp))
            }

            Spacer(modifier = Modifier.height(34.dp))

            PrimaryPillButton(
                text = "Stay Present",
                onClick = onStayPresent
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Quiet collapsible temporary access panel (flat matte obsidian, 0.5dp hairline)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = if (tempAccessExpanded) OledColors.CardSurface else Color.Transparent,
                border = if (tempAccessExpanded) {
                    BorderStroke(0.5.dp, OledColors.BorderSubtle)
                } else {
                    null
                }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { tempAccessExpanded = !tempAccessExpanded }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Need temporary access?",
                            style = MaterialTheme.typography.labelLarge,
                            color = OledColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (tempAccessExpanded) {
                                Icons.Rounded.KeyboardArrowUp
                            } else {
                                Icons.Rounded.KeyboardArrowDown
                            },
                            contentDescription = null,
                            tint = OledColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = tempAccessExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 18.dp, bottom = 18.dp)
                        ) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = OledColors.BorderSubtle
                            )
                            Spacer(modifier = Modifier.height(16.dp))

                            // Step 1: Uninterrupted mindful wait
                            val totalDelay = payload.normalDelaySeconds.coerceAtLeast(1)
                            val elapsedFraction =
                                ((totalDelay - delayRemaining).toFloat() / totalDelay.toFloat()).coerceIn(0f, 1f)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (delayRemaining > 0) "Uninterrupted pause" else "Pause complete",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (delayRemaining == 0) OledColors.AuraCyan else OledColors.TextSecondary
                                )
                                Text(
                                    text = "${delayRemaining}s",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = if (delayRemaining == 0) OledColors.AuraCyan else OledColors.TextPrimary
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(OledColors.ElevatedSurface)
                            ) {
                                if (elapsedFraction > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(elapsedFraction)
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(OledColors.AuraCyan)
                                    )
                                }
                            }

                            if (delayResetNotice) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Timer reset when you left this screen.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OledColors.AuraAmber
                                )
                            }

                            Spacer(modifier = Modifier.height(18.dp))

                            // Step 2: Select or type a brief reason
                            Text(
                                text = "Reason for opening ${payload.appName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = OledColors.TextSecondary
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                presetReasons.forEach { preset ->
                                    val selected = selectedChip == preset
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) OledColors.IvoryButton else OledColors.ElevatedSurface,
                                        border = BorderStroke(
                                            0.5.dp,
                                            if (selected) Color.Transparent else OledColors.BorderSubtle
                                        ),
                                        modifier = Modifier.clickable {
                                            selectedChip = if (selected) "" else preset
                                        }
                                    ) {
                                        Text(
                                            text = preset,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) OledColors.IvoryOnButton else OledColors.TextSecondary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                                value = customReason,
                                onValueChange = { if (it.length <= 80) customReason = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        text = "Or type a brief note",
                                        color = OledColors.TextTertiary
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = OledColors.TextSecondary,
                                    unfocusedBorderColor = OledColors.BorderSubtle,
                                    focusedTextColor = OledColors.TextPrimary,
                                    unfocusedTextColor = OledColors.TextPrimary,
                                    cursorColor = OledColors.IvoryButton,
                                    focusedContainerColor = OledColors.ElevatedSurface,
                                    unfocusedContainerColor = OledColors.ElevatedSurface
                                )
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            OutlinedButton(
                                onClick = onGrantTemporaryUnlock,
                                enabled = canUnlock,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = CircleShape,
                                border = BorderStroke(
                                    0.5.dp,
                                    if (canUnlock) OledColors.AuraAmber else OledColors.BorderSubtle
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = OledColors.AuraAmber,
                                    disabledContentColor = OledColors.TextTertiary
                                ),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = when {
                                        delayRemaining > 0 -> "Unlock $TEMP_UNLOCK_MINUTES min · ${delayRemaining}s"
                                        effectiveReason.length < 2 -> "Add a reason to unlock"
                                        else -> "Unlock ${payload.appName} for $TEMP_UNLOCK_MINUTES min"
                                    },
                                    style = MaterialTheme.typography.labelLarge.tabular(),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

/* ============================================================================
 * MODE C: Strict Mode Hard Block (strictMode == true & STRICT_TAMPER_GUARD)
 * Includes High-Friction 120s Uninterrupted Wait + Verbatim Anti-Paste Phrase
 * ============================================================================ */

private enum class StrictEscapeStage {
    LOCKED_VIEW,
    WAITING_120S,
    PHRASE_CHALLENGE
}

@Composable
private fun StrictHardBlockScreen(
    payload: BlockOverlayPayload,
    onReturnHome: () -> Unit,
    onSessionNaturallyEnded: () -> Unit,
    onStrictEscapeConfirmed: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var escapeStage by remember(payload.launchNonce) { mutableStateOf(StrictEscapeStage.LOCKED_VIEW) }
    var isResumed by remember { mutableStateOf(true) }
    var waitRemainingSeconds by remember(payload.launchNonce) { mutableIntStateOf(STRICT_ESCAPE_WAIT_SECONDS) }
    var wasResetByBackground by remember(payload.launchNonce) { mutableStateOf(false) }

    var escapePhrase by remember(payload.launchNonce) { mutableStateOf("") }
    var typedPhrase by remember(payload.launchNonce) { mutableStateOf("") }
    var pasteRejectedNotice by remember(payload.launchNonce) { mutableStateOf(false) }
    var isSubmittingEscape by remember(payload.launchNonce) { mutableStateOf(false) }

    val remainingMillis = rememberLiveRemainingMillis(
        endsAtMillis = payload.endsAtMillis,
        launchNonce = payload.launchNonce,
        onEnded = onSessionNaturallyEnded
    )

    // Keep screen awake during the 2-minute uninterrupted wait so screen timeout never resets it unfairly
    KeepScreenOnEffect(
        context = context,
        keepOn = escapeStage == StrictEscapeStage.WAITING_120S
    )

    // Reset 120-second wait timer if activity goes to background (ON_STOP)
    DisposableEffect(lifecycleOwner, payload.launchNonce) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_STOP -> {
                    isResumed = false
                    if (escapeStage == StrictEscapeStage.WAITING_120S && waitRemainingSeconds > 0) {
                        waitRemainingSeconds = STRICT_ESCAPE_WAIT_SECONDS
                        wasResetByBackground = true
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Uninterrupted 120-second countdown loop
    LaunchedEffect(escapeStage, isResumed, payload.launchNonce) {
        if (escapeStage != StrictEscapeStage.WAITING_120S || !isResumed) return@LaunchedEffect

        while (waitRemainingSeconds > 0 && isResumed && escapeStage == StrictEscapeStage.WAITING_120S) {
            delay(1000L)
            if (isResumed && escapeStage == StrictEscapeStage.WAITING_120S) {
                waitRemainingSeconds = (waitRemainingSeconds - 1).coerceAtLeast(0)
            }
        }

        if (waitRemainingSeconds == 0 && escapeStage == StrictEscapeStage.WAITING_120S) {
            escapePhrase = StrictEscapePhraseGenerator.generate()
            typedPhrase = ""
            pasteRejectedNotice = false
            escapeStage = StrictEscapeStage.PHRASE_CHALLENGE
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledColors.PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        when (escapeStage) {
            StrictEscapeStage.LOCKED_VIEW -> {
                StrictLockedMainView(
                    payload = payload,
                    remainingMillis = remainingMillis,
                    onReturnHome = onReturnHome,
                    onOpenEmergencyEscape = {
                        waitRemainingSeconds = STRICT_ESCAPE_WAIT_SECONDS
                        wasResetByBackground = false
                        escapeStage = StrictEscapeStage.WAITING_120S
                    }
                )
            }

            StrictEscapeStage.WAITING_120S -> {
                StrictEscapeWaitingView(
                    waitRemainingSeconds = waitRemainingSeconds,
                    wasResetByBackground = wasResetByBackground,
                    onCancelAndStayPresent = {
                        escapeStage = StrictEscapeStage.LOCKED_VIEW
                        onReturnHome()
                    },
                    onAbortEscape = {
                        waitRemainingSeconds = STRICT_ESCAPE_WAIT_SECONDS
                        escapeStage = StrictEscapeStage.LOCKED_VIEW
                    }
                )
            }

            StrictEscapeStage.PHRASE_CHALLENGE -> {
                StrictEscapePhraseView(
                    targetPhrase = escapePhrase,
                    typedPhrase = typedPhrase,
                    pasteRejectedNotice = pasteRejectedNotice,
                    isSubmitting = isSubmittingEscape,
                    onTypedChange = { newValue ->
                        val lengthJump = newValue.length - typedPhrase.length
                        if (lengthJump > 2) {
                            pasteRejectedNotice = true
                        } else {
                            pasteRejectedNotice = false
                            typedPhrase = newValue
                        }
                    },
                    onConfirmEscape = {
                        if (typedPhrase == escapePhrase && !isSubmittingEscape) {
                            isSubmittingEscape = true
                            onStrictEscapeConfirmed()
                        }
                    },
                    onCancelAndStayPresent = {
                        escapeStage = StrictEscapeStage.LOCKED_VIEW
                        onReturnHome()
                    }
                )
            }
        }
    }
}

@Composable
private fun StrictLockedMainView(
    payload: BlockOverlayPayload,
    remainingMillis: Long,
    onReturnHome: () -> Unit,
    onOpenEmergencyEscape: () -> Unit
) {
    val isTamperGuard = payload.blockReason == BlockReason.STRICT_TAMPER_GUARD

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Minimal strict lock eyebrow
        Row(
            modifier = Modifier.padding(top = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isTamperGuard) Icons.Rounded.Shield else Icons.Rounded.Lock,
                contentDescription = null,
                tint = OledColors.AuraCoral,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isTamperGuard) "STRICT GUARD" else "STRICT LOCK",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                color = OledColors.AuraCoral
            )
        }

        // Center content: real app icon / shield emblem + quiet title + large tabular timer
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isTamperGuard) {
                Surface(
                    shape = CircleShape,
                    color = OledColors.CardSurface,
                    border = BorderStroke(0.5.dp, OledColors.BorderSubtle),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = OledColors.AuraCoral,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            } else {
                AppIconBadge(
                    icon = payload.appIcon,
                    appName = payload.appName,
                    size = 56.dp
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = payload.title,
                style = MaterialTheme.typography.headlineMedium,
                color = OledColors.TextPrimary,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = payload.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = OledColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            if (payload.endsAtMillis > 0L) {
                Spacer(modifier = Modifier.height(34.dp))
                EditorialCountdownBlock(
                    caption = "LOCK ENDS IN",
                    remainingMillis = remainingMillis,
                    accentColor = OledColors.TextPrimary
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Early cancel disabled",
                style = MaterialTheme.typography.bodySmall,
                color = OledColors.TextTertiary
            )
        }

        // Bottom: Tactile ivory Return Home + understated Emergency Escape
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PrimaryPillButton(
                text = "Return Home",
                onClick = onReturnHome
            )

            Spacer(modifier = Modifier.height(10.dp))

            TextButton(
                onClick = onOpenEmergencyEscape,
                modifier = Modifier.height(44.dp)
            ) {
                Text(
                    text = "Emergency escape",
                    style = MaterialTheme.typography.labelLarge,
                    color = OledColors.TextTertiary
                )
            }
        }
    }
}

@Composable
private fun StrictEscapeWaitingView(
    waitRemainingSeconds: Int,
    wasResetByBackground: Boolean,
    onCancelAndStayPresent: () -> Unit,
    onAbortEscape: () -> Unit
) {
    val progress =
        ((STRICT_ESCAPE_WAIT_SECONDS - waitRemainingSeconds).toFloat() / STRICT_ESCAPE_WAIT_SECONDS.toFloat())
            .coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        KickerLabel(
            text = "EMERGENCY ESCAPE · 1 OF 2",
            dotColor = OledColors.AuraCoral,
            modifier = Modifier.padding(top = 20.dp)
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier.size(220.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension / 2f - 8.dp.toPx()
                    val topLeft = Offset(center.x - radius, center.y - radius)
                    val arcSize = Size(radius * 2f, radius * 2f)

                    drawCircle(
                        color = Color(0x14FFFFFF),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawArc(
                        color = OledColors.AuraCoral,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatMinutesSeconds(waitRemainingSeconds),
                        style = MaterialTheme.typography.displayMedium.tabular().copy(
                            fontSize = 46.sp,
                            fontWeight = FontWeight.ExtraLight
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

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = "Wait two minutes",
                style = MaterialTheme.typography.headlineMedium,
                color = OledColors.TextPrimary,
                fontWeight = FontWeight.Normal,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Stay on this screen to unlock the confirmation phrase. Switching apps resets the timer.",
                style = MaterialTheme.typography.bodyMedium,
                color = OledColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            if (wasResetByBackground) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Timer reset when you left this screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OledColors.AuraAmber,
                    textAlign = TextAlign.Center
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PrimaryPillButton(
                text = "Stay Present",
                onClick = onCancelAndStayPresent
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = onAbortEscape,
                modifier = Modifier.height(44.dp)
            ) {
                Text(
                    text = "Back",
                    style = MaterialTheme.typography.labelLarge,
                    color = OledColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun StrictEscapePhraseView(
    targetPhrase: String,
    typedPhrase: String,
    pasteRejectedNotice: Boolean,
    isSubmitting: Boolean,
    onTypedChange: (String) -> Unit,
    onConfirmEscape: () -> Unit,
    onCancelAndStayPresent: () -> Unit
) {
    val isExactMatch = typedPhrase == targetPhrase && targetPhrase.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(20.dp))

        KickerLabel(
            text = "EMERGENCY ESCAPE · 2 OF 2",
            dotColor = OledColors.AuraCoral
        )

        Spacer(modifier = Modifier.height(26.dp))

        Text(
            text = "Confirm release",
            style = MaterialTheme.typography.headlineMedium,
            color = OledColors.TextPrimary,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Type the exact phrase manually. Pasting is disabled.",
            style = MaterialTheme.typography.bodyMedium,
            color = OledColors.TextSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Non-selectable target phrase block
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = OledColors.CardSurface,
            border = BorderStroke(0.5.dp, OledColors.BorderSubtle)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "PHRASE",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                    color = OledColors.TextTertiary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = targetPhrase,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.4.sp
                    ),
                    color = OledColors.TextPrimary,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        OutlinedTextField(
            value = typedPhrase,
            onValueChange = onTypedChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = pasteRejectedNotice,
            placeholder = {
                Text(
                    text = "Type phrase character by character",
                    color = OledColors.TextTertiary
                )
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done
            ),
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = FontFamily.Monospace
            ),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = if (isExactMatch) OledColors.AuraCyan else OledColors.TextSecondary,
                unfocusedBorderColor = OledColors.BorderSubtle,
                errorBorderColor = OledColors.AuraCoral,
                focusedTextColor = OledColors.TextPrimary,
                unfocusedTextColor = OledColors.TextPrimary,
                cursorColor = OledColors.IvoryButton,
                focusedContainerColor = OledColors.ElevatedSurface,
                unfocusedContainerColor = OledColors.ElevatedSurface
            )
        )

        if (pasteRejectedNotice) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Pasting is disabled — type each character manually.",
                style = MaterialTheme.typography.bodySmall,
                color = OledColors.AuraCoral,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        PrimaryPillButton(
            text = if (isSubmitting) "Releasing lock..." else "Confirm Emergency Escape",
            onClick = onConfirmEscape,
            enabled = isExactMatch && !isSubmitting,
            destructive = true
        )

        Spacer(modifier = Modifier.height(10.dp))

        TextButton(
            onClick = onCancelAndStayPresent,
            modifier = Modifier.height(46.dp)
        ) {
            Text(
                text = "Stay Present & Return Home",
                style = MaterialTheme.typography.labelLarge,
                color = OledColors.TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

/* ============================================================================
 * Shared Editorial Overlay Helpers
 * ============================================================================ */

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
private fun EditorialCountdownBlock(
    caption: String,
    remainingMillis: Long,
    accentColor: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = formatCountdown(remainingMillis),
            style = MaterialTheme.typography.displayMedium.tabular().copy(
                fontSize = 48.sp,
                lineHeight = 52.sp,
                fontWeight = FontWeight.ExtraLight
            ),
            color = accentColor
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = caption,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
            color = OledColors.TextTertiary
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

@Composable
private fun rememberLiveRemainingMillis(
    endsAtMillis: Long,
    launchNonce: Long,
    onEnded: () -> Unit
): Long {
    var remaining by remember(endsAtMillis, launchNonce) {
        mutableLongStateOf(
            if (endsAtMillis > 0L) (endsAtMillis - System.currentTimeMillis()).coerceAtLeast(0L) else 0L
        )
    }

    LaunchedEffect(endsAtMillis, launchNonce) {
        if (endsAtMillis <= 0L) return@LaunchedEffect
        while (true) {
            val left = (endsAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
            remaining = left
            if (left == 0L) {
                onEnded()
                break
            }
            delay(1000L)
        }
    }

    return remaining
}

private fun kickerLabelFor(reason: BlockReason): String = when (reason) {
    BlockReason.FOCUS_SESSION -> "FOCUS SESSION"
    BlockReason.SCHEDULE -> "SCHEDULED DETOX"
    BlockReason.QUICK_BLOCK -> "QUICK SHIELD"
    BlockReason.DAILY_TIME_LIMIT -> "DAILY LIMIT"
    BlockReason.DAILY_OPEN_LIMIT -> "OPEN LIMIT"
    BlockReason.DOOMSCROLL_NUDGE -> "CHECK-IN"
    BlockReason.STRICT_TAMPER_GUARD -> "STRICT GUARD"
}

private fun defaultTitleFor(reason: BlockReason, appName: String): String = when (reason) {
    BlockReason.FOCUS_SESSION -> "Focus Session Active"
    BlockReason.SCHEDULE -> "Scheduled Detox"
    BlockReason.QUICK_BLOCK -> "$appName is paused"
    BlockReason.DAILY_TIME_LIMIT -> "Daily limit reached"
    BlockReason.DAILY_OPEN_LIMIT -> "Open limit reached"
    BlockReason.DOOMSCROLL_NUDGE -> "Take a breath"
    BlockReason.STRICT_TAMPER_GUARD -> "Strict Mode Protected"
}

private fun defaultSubtitleFor(reason: BlockReason, appName: String): String = when (reason) {
    BlockReason.FOCUS_SESSION -> "$appName is paused until your session completes."
    BlockReason.SCHEDULE -> "$appName is paused during your scheduled window."
    BlockReason.QUICK_BLOCK -> "Quick shield is enabled for $appName."
    BlockReason.DAILY_TIME_LIMIT -> "You've reached today's time limit for $appName."
    BlockReason.DAILY_OPEN_LIMIT -> "You've reached today's open limit for $appName."
    BlockReason.DOOMSCROLL_NUDGE -> "You've been scrolling $appName continuously."
    BlockReason.STRICT_TAMPER_GUARD -> "Settings for BePresent Local are locked until Strict Mode ends."
}

private fun formatMinutesSeconds(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
