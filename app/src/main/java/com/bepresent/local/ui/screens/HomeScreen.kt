package com.bepresent.local.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bepresent.local.data.db.FocusSessionEntity
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.data.usage.InstalledAppInfo
import com.bepresent.local.ui.components.AppIconBadge
import com.bepresent.local.ui.components.PrimaryPillButton
import com.bepresent.local.ui.components.ProgressOrb
import com.bepresent.local.ui.components.ScoreBreakdownCard
import com.bepresent.local.ui.components.SectionCard
import com.bepresent.local.ui.components.formatCountdown
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.ui.theme.tabular
import com.bepresent.local.viewmodel.MainUiState
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: MainUiState,
    openFocusSheetImmediately: Boolean,
    onOpenFocusSheetHandled: () -> Unit,
    onStartFocusSession: (label: String, durationMinutes: Int, strictMode: Boolean, targetPackages: Set<String>) -> Unit,
    onCancelNormalFocus: () -> Unit,
    onRefreshAll: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenShield: () -> Unit
) {
    var showFocusSheet by rememberSaveable { mutableStateOf(false) }
    var showScoreBreakdownSheet by rememberSaveable { mutableStateOf(false) }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hairline = if (isDark) OledColors.BorderSubtle else OledColors.HairlineLight
    val sageColor = if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)
    val amberColor = if (isDark) OledColors.AuraAmber else Color(0xFFB57F2A)
    val coralColor = if (isDark) OledColors.AuraCoral else Color(0xFFC25252)

    LaunchedEffect(openFocusSheetImmediately) {
        if (openFocusSheetImmediately) {
            showFocusSheet = true
            onOpenFocusSheetHandled()
        }
    }

    val activeSession = uiState.activeFocusSession
    var remainingMillis by remember(activeSession?.id, activeSession?.plannedEndTimeMillis) {
        mutableLongStateOf(
            activeSession?.let { (it.plannedEndTimeMillis - System.currentTimeMillis()).coerceAtLeast(0L) } ?: 0L
        )
    }

    LaunchedEffect(activeSession?.id, activeSession?.plannedEndTimeMillis) {
        if (activeSession != null) {
            while (true) {
                val left = (activeSession.plannedEndTimeMillis - System.currentTimeMillis()).coerceAtLeast(0L)
                remainingMillis = left
                if (left <= 0L) {
                    onRefreshAll()
                    break
                }
                delay(1_000L)
            }
        } else {
            remainingMillis = 0L
        }
    }

    val isFocusActive = activeSession != null && remainingMillis > 0L
    val isStrictFocus = isFocusActive && activeSession?.strictMode == true
    val todayUsedMinutes = uiState.todayUsage?.totalMinutes ?: 0
    val goalMinutes = uiState.settings.dailyGoalMinutes.coerceAtLeast(30)
    val goalFraction = (todayUsedMinutes.toFloat() / goalMinutes.toFloat()).coerceIn(0f, 1.25f)
    val animatedProgress by animateFloatAsState(
        targetValue = goalFraction.coerceAtMost(1f),
        animationSpec = tween(durationMillis = 550),
        label = "home_goal_progress"
    )

    val formattedDate = remember {
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMM d")).uppercase()
    }
    val greeting = remember {
        when (LocalTime.now().hour) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val missingCorePermissions = !uiState.hasUsageAccess || !uiState.isAccessibilityEnabled || !uiState.hasOverlayPermission

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Minimal Editorial Header + Compact Streak Pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    EditorialKicker(formattedDate)
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = if (isDark) OledColors.CardSurface else Color.White,
                    border = BorderStroke(0.5.dp, hairline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = "Streak",
                            tint = amberColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${uiState.currentStreak}d",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (uiState.bestStreak > 0) {
                            Text(
                                text = "· Best ${uiState.bestStreak}d",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Quiet single-line permission setup pill if incomplete
        if (missingCorePermissions) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isDark) OledColors.CardSurface else Color.White,
                    border = BorderStroke(0.5.dp, amberColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenSettings)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(amberColor)
                        )
                        Text(
                            text = "Complete shield permissions",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Hero Organic Presence Ring
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                ProgressOrb(
                    score = uiState.scoreBreakdown.totalScore,
                    isFocusActive = isFocusActive,
                    isStrictFocus = isStrictFocus,
                    statusLabel = uiState.scoreBreakdown.statusLabel,
                    onClick = { showScoreBreakdownSheet = true }
                )
            }
        }

        // Active Focus Card (only visible while a session is running)
        if (isFocusActive && activeSession != null) {
            item {
                ActiveFocusCard(
                    session = activeSession,
                    remainingMillis = remainingMillis,
                    onCancelNormalFocus = onCancelNormalFocus
                )
            }
        }

        // Clean Horizontal Screen-Time Progress Strip
        item {
            val isOverGoal = todayUsedMinutes > goalMinutes
            val barColor = when {
                isOverGoal -> coralColor
                goalFraction >= 0.85f -> amberColor
                else -> sageColor
            }
            val rightCaption = if (isOverGoal) {
                "+${formatMinutes(todayUsedMinutes - goalMinutes)} over"
            } else {
                "of ${formatMinutes(goalMinutes)} goal"
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenShield),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        EditorialKicker("SCREEN TIME TODAY")
                        Text(
                            text = formatMinutes(todayUsedMinutes),
                            style = MaterialTheme.typography.headlineMedium.tabular(),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = rightCaption,
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = if (isOverGoal) coralColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress.coerceAtLeast(if (todayUsedMinutes > 0) 0.02f else 0f))
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(barColor)
                    )
                }
            }
        }

        // Single Prominent Tactile Ivory CTA
        item {
            PrimaryPillButton(
                text = if (isFocusActive) "New Focus Session" else "Start Focus",
                onClick = { showFocusSheet = true }
            )
        }

        // Quiet 3-Stat Editorial Footer Row (Hairline vertical dividers, zero bulky boxes)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                EditorialHairline()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuietStatColumn(
                        value = uiState.todayPickups.toString(),
                        label = "PICKUPS",
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .height(28.dp)
                            .background(hairline)
                    )
                    QuietStatColumn(
                        value = uiState.todayStayPresentCount.toString(),
                        label = "RESISTED",
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .height(28.dp)
                            .background(hairline)
                    )
                    QuietStatColumn(
                        value = formatMinutes(uiState.scoreBreakdown.estimatedMinutesSaved),
                        label = "SAVED",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // Score Breakdown Modal Sheet
    if (showScoreBreakdownSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showScoreBreakdownSheet = false },
            sheetState = sheetState,
            containerColor = editorialSheetBackground(isDark)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                ScoreBreakdownCard(breakdown = uiState.scoreBreakdown)
            }
        }
    }

    // Start Focus Modal Sheet
    if (showFocusSheet) {
        StartFocusBottomSheet(
            monitoredApps = uiState.monitoredApps,
            installedApps = uiState.installedApps,
            onDismiss = { showFocusSheet = false },
            onConfirm = { label, durationMins, strict, targetPackages ->
                onStartFocusSession(label, durationMins, strict, targetPackages)
                showFocusSheet = false
            }
        )
    }
}

@Composable
private fun ActiveFocusCard(
    session: FocusSessionEntity,
    remainingMillis: Long,
    onCancelNormalFocus: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accent = if (session.strictMode) {
        if (isDark) OledColors.AuraCoral else Color(0xFFC25252)
    } else {
        if (isDark) OledColors.AuraCyan else Color(0xFF2A7A5F)
    }
    val targets = session.targetPackages()

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (session.strictMode) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                }
                Text(
                    text = session.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (session.strictMode) {
                Text(
                    text = "STRICT LOCK",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            } else {
                TextButton(
                    onClick = onCancelNormalFocus,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = "End",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = formatCountdown(remainingMillis),
            style = MaterialTheme.typography.displayMedium.tabular(),
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = buildString {
                append(
                    if (targets.isEmpty()) "All distracting apps"
                    else "${targets.size} selected app${if (targets.size == 1) "" else "s"}"
                )
                if (session.strictMode) {
                    append(" · Locked until completion")
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun QuietStatColumn(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.tabular(),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                letterSpacing = 1.2.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StartFocusBottomSheet(
    monitoredApps: List<MonitoredAppEntity>,
    installedApps: List<InstalledAppInfo>,
    onDismiss: () -> Unit,
    onConfirm: (label: String, durationMinutes: Int, strictMode: Boolean, targetPackages: Set<String>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hairline = if (isDark) OledColors.BorderSubtle else OledColors.HairlineLight
    val cardBg = if (isDark) OledColors.CardSurface else Color.White

    val presetDurations = listOf(25, 45, 60, 90)
    var durationMinutes by remember { mutableIntStateOf(45) }
    var isCustomDuration by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf("") }
    var strictMode by remember { mutableStateOf(false) }
    var useCustomApps by remember { mutableStateOf(false) }
    var selectedCustomPackages by remember { mutableStateOf<Set<String>>(emptySet()) }

    val installedByPkg = remember(installedApps) { installedApps.associateBy { it.packageName } }
    val selectableApps = remember(monitoredApps, installedApps) {
        if (monitoredApps.isNotEmpty()) {
            monitoredApps.filter { !it.alwaysExempt }.map { it.packageName to it.displayName }
        } else {
            installedApps.take(16).map { it.packageName to it.displayName }
        }
    }
    val distractingCount = monitoredApps.count { it.isDistracting && !it.alwaysExempt }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = editorialSheetBackground(isDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = "Start Focus",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Duration pills
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKicker("DURATION")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presetDurations.forEach { preset ->
                        EditorialChoicePill(
                            text = "${preset}m",
                            selected = !isCustomDuration && durationMinutes == preset,
                            onClick = {
                                isCustomDuration = false
                                durationMinutes = preset
                            }
                        )
                    }
                    EditorialChoicePill(
                        text = if (isCustomDuration) formatMinutes(durationMinutes) else "Custom",
                        selected = isCustomDuration,
                        onClick = { isCustomDuration = true }
                    )
                }

                AnimatedVisibility(visible = isCustomDuration) {
                    Column(modifier = Modifier.padding(top = 6.dp)) {
                        Slider(
                            value = durationMinutes.toFloat(),
                            onValueChange = { raw ->
                                durationMinutes = ((raw / 5f).roundToInt() * 5).coerceIn(5, 240)
                            },
                            valueRange = 5f..240f,
                            colors = SliderDefaults.colors(
                                thumbColor = if (isDark) OledColors.IvoryButton else Color(0xFF121417),
                                activeTrackColor = if (isDark) OledColors.IvoryButton else Color(0xFF121417),
                                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        )
                    }
                }
            }

            // Optional label
            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                placeholder = {
                    Text(
                        text = "Session name (optional)",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                    unfocusedBorderColor = hairline,
                    focusedContainerColor = cardBg,
                    unfocusedContainerColor = cardBg
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Clean Strict Mode row
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Strict Mode",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "No early cancel · 2m + phrase emergency escape",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    EditorialSwitch(
                        checked = strictMode,
                        onCheckedChange = { strictMode = it },
                        destructive = true
                    )
                }
            }

            // Target Apps Scope
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditorialKicker("BLOCKED APPS")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorialChoicePill(
                        text = if (distractingCount > 0) "All distracting ($distractingCount)" else "All distracting",
                        selected = !useCustomApps,
                        onClick = { useCustomApps = false }
                    )
                    EditorialChoicePill(
                        text = "Select apps",
                        selected = useCustomApps,
                        onClick = { useCustomApps = true }
                    )
                }

                AnimatedVisibility(visible = useCustomApps) {
                    if (selectableApps.isEmpty()) {
                        Text(
                            text = "Add apps in Shield to select individual targets.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            selectableApps.forEach { (pkg, name) ->
                                val picked = pkg in selectedCustomPackages
                                Surface(
                                    shape = CircleShape,
                                    color = when {
                                        picked && isDark -> OledColors.IvoryButton
                                        picked -> Color(0xFF121417)
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            selectedCustomPackages = if (picked) {
                                                selectedCustomPackages - pkg
                                            } else {
                                                selectedCustomPackages + pkg
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        AppIconBadge(
                                            icon = installedByPkg[pkg]?.icon,
                                            appName = name,
                                            size = 22.dp
                                        )
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = when {
                                                picked && isDark -> OledColors.IvoryOnButton
                                                picked -> Color(0xFFF6F5F0)
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val canStart = !useCustomApps || selectedCustomPackages.isNotEmpty()
            PrimaryPillButton(
                text = if (strictMode) {
                    "Lock Strict Focus · ${formatMinutes(durationMinutes)}"
                } else {
                    "Begin Focus · ${formatMinutes(durationMinutes)}"
                },
                enabled = canStart,
                destructive = strictMode,
                onClick = {
                    val cleanLabel = label.trim().ifBlank { if (strictMode) "Strict Focus" else "Deep Focus" }
                    val targets = if (useCustomApps) selectedCustomPackages else emptySet()
                    onConfirm(cleanLabel, durationMinutes, strictMode, targets)
                }
            )
        }
    }
}
