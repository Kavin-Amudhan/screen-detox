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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bepresent.local.data.db.FocusSessionEntity
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.data.usage.InstalledAppInfo
import com.bepresent.local.ui.components.ProgressOrb
import com.bepresent.local.ui.components.ScoreBreakdownCard
import com.bepresent.local.ui.components.SectionCard
import com.bepresent.local.ui.components.formatCountdown
import com.bepresent.local.ui.components.formatMinutes
import com.bepresent.local.ui.theme.OledColors
import com.bepresent.local.viewmodel.MainUiState
import kotlinx.coroutines.delay
import java.time.LocalDate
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
        animationSpec = tween(durationMillis = 600),
        label = "goal_progress"
    )

    val formattedDate = remember {
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMM d"))
    }
    val missingCorePermissions = !uiState.hasUsageAccess || !uiState.isAccessibilityEnabled || !uiState.hasOverlayPermission

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header + Streak Pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "BePresent",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Streak Pill (Current + Best)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = OledColors.AuraAmber.copy(alpha = 0.13f),
                    border = BorderStroke(1.dp, OledColors.AuraAmber.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = "Streak",
                            tint = OledColors.AuraAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "${uiState.currentStreak}d streak",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = OledColors.AuraAmber
                            )
                            Text(
                                text = "Best ${uiState.bestStreak}d",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Gentle Permissions Setup Nudge (only if critical permissions missing)
        if (missingCorePermissions) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = OledColors.AuraAmber.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, OledColors.AuraAmber.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenSettings)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = OledColors.AuraAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Finish Shield Permissions",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Tap to enable Usage Access, Overlay & Accessibility Shield.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Animated ProgressOrb Centerpiece
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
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

        // Active Focus Session Banner (Live Countdown)
        if (isFocusActive && activeSession != null) {
            item {
                ActiveFocusBanner(
                    session = activeSession,
                    remainingMillis = remainingMillis,
                    onCancelNormalFocus = onCancelNormalFocus
                )
            }
        }

        // Prominent Start Focus CTA
        item {
            Button(
                onClick = { showFocusSheet = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isStrictFocus) OledColors.AuraViolet else OledColors.AuraCyan,
                    contentColor = if (isStrictFocus) Color.White else Color(0xFF031016)
                )
            ) {
                Icon(
                    imageVector = if (isFocusActive) Icons.Rounded.Bolt else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isFocusActive) "Start New Focus Session" else "Start Focus Session",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Today's Screen Time vs Daily Goal Card
        item {
            val isOverGoal = todayUsedMinutes > goalMinutes
            val barColor = when {
                isOverGoal -> OledColors.AuraCoral
                goalFraction >= 0.85f -> OledColors.AuraAmber
                else -> OledColors.AuraCyan
            }
            val remainingToGoal = (goalMinutes - todayUsedMinutes).coerceAtLeast(0)

            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Today's Screen Time",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = formatMinutes(todayUsedMinutes),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = " / ${formatMinutes(goalMinutes)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = barColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = if (isOverGoal) {
                                "+${formatMinutes(todayUsedMinutes - goalMinutes)} over"
                            } else {
                                "${formatMinutes(remainingToGoal)} left"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = barColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress.coerceAtLeast(0.02f))
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(OledColors.AuraBlue, barColor)
                                )
                            )
                    )
                }

                val distractingMins = uiState.todayUsage?.distractingMinutes ?: 0
                if (distractingMins > 0 || uiState.todayFocusMinutes > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Distracting apps: ${formatMinutes(distractingMins)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.todayFocusMinutes > 0) {
                            Text(
                                text = "Focused: ${formatMinutes(uiState.todayFocusMinutes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = OledColors.AuraCyan
                            )
                        }
                    }
                }
            }
        }

        // Compact "Today at a Glance" Row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Today at a Glance",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlanceMetricTile(
                        icon = Icons.Rounded.PhoneAndroid,
                        accent = OledColors.AuraBlue,
                        value = uiState.todayPickups.toString(),
                        label = "Pickups",
                        modifier = Modifier.weight(1f)
                    )
                    GlanceMetricTile(
                        icon = Icons.Rounded.AutoAwesome,
                        accent = OledColors.AuraCyan,
                        value = uiState.todayStayPresentCount.toString(),
                        label = "Stay Present",
                        modifier = Modifier.weight(1f)
                    )
                    GlanceMetricTile(
                        icon = Icons.Rounded.HourglassBottom,
                        accent = OledColors.AuraViolet,
                        value = formatMinutes(uiState.scoreBreakdown.estimatedMinutesSaved),
                        label = "Time Saved",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Quick Shield Status Shortcut Footer
        item {
            val shieldedCount = uiState.monitoredApps.count { it.quickBlocked || it.isDistracting }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenShield)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = OledColors.AuraCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Active Shield Rules",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "$shieldedCount apps monitored • ${uiState.schedules.count { it.enabled }} schedules active",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "Manage",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = OledColors.AuraCyan
                    )
                }
            }
        }
    }

    // Score Breakdown Modal Bottom Sheet
    if (showScoreBreakdownSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showScoreBreakdownSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ScoreBreakdownCard(breakdown = uiState.scoreBreakdown)
                Text(
                    text = "Stay within your daily goal (50 pts), keep distracting apps low (25 pts), and complete Focus Sessions or choose 'Stay Present' during pauses (+25 pts).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Start Focus Session Modal Bottom Sheet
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
private fun ActiveFocusBanner(
    session: FocusSessionEntity,
    remainingMillis: Long,
    onCancelNormalFocus: () -> Unit
) {
    val accent = if (session.strictMode) OledColors.AuraCoral else OledColors.AuraCyan
    val targets = session.targetPackages()

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = accent.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.50f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                    Icon(
                        imageVector = if (session.strictMode) Icons.Rounded.Lock else Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = session.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (targets.isEmpty()) {
                                "Blocking all distracting apps"
                            } else {
                                "Blocking ${targets.size} selected app${if (targets.size == 1) "" else "s"}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (session.strictMode) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = OledColors.AuraCoral.copy(alpha = 0.2f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = OledColors.AuraCoral,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Strict Lock",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = OledColors.AuraCoral
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatCountdown(remainingMillis),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )

                if (!session.strictMode) {
                    OutlinedButton(
                        onClick = onCancelNormalFocus,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Stop",
                            color = accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (session.strictMode) {
                Text(
                    text = "Strict Lock is active and cannot be cancelled early. If an emergency arises, open a blocked app to access the 2-minute + phrase escape hatch.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun GlanceMetricTile(
    icon: ImageVector,
    accent: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(17.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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
    val presetDurations = listOf(25, 45, 60, 120)
    val labelPresets = listOf("Deep Focus", "Study", "Work Sprint", "Reading", "Wind Down")

    var durationMinutes by remember { mutableIntStateOf(45) }
    var isCustomDuration by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf("Deep Focus") }
    var strictMode by remember { mutableStateOf(false) }
    var useCustomApps by remember { mutableStateOf(false) }
    var selectedCustomPackages by remember { mutableStateOf<Set<String>>(emptySet()) }

    val selectableApps = remember(monitoredApps, installedApps) {
        if (monitoredApps.isNotEmpty()) {
            monitoredApps.filter { !it.alwaysExempt }.map { it.packageName to it.displayName }
        } else {
            installedApps.take(20).map { it.packageName to it.displayName }
        }
    }
    val distractingCount = monitoredApps.count { it.isDistracting && !it.alwaysExempt }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = "Start Focus Session",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Duration Selector
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Duration",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presetDurations.forEach { preset ->
                        val selected = !isCustomDuration && durationMinutes == preset
                        FilterChip(
                            selected = selected,
                            onClick = {
                                isCustomDuration = false
                                durationMinutes = preset
                            },
                            label = { Text("${preset}m") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OledColors.AuraCyan.copy(alpha = 0.20f),
                                selectedLabelColor = OledColors.AuraCyan
                            )
                        )
                    }
                    FilterChip(
                        selected = isCustomDuration,
                        onClick = { isCustomDuration = true },
                        label = {
                            Text(if (isCustomDuration) "Custom (${formatMinutes(durationMinutes)})" else "Custom")
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OledColors.AuraCyan.copy(alpha = 0.20f),
                            selectedLabelColor = OledColors.AuraCyan
                        )
                    )
                }

                AnimatedVisibility(visible = isCustomDuration) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Custom length",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatMinutes(durationMinutes),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = OledColors.AuraCyan
                            )
                        }
                        Slider(
                            value = durationMinutes.toFloat(),
                            onValueChange = { raw ->
                                durationMinutes = ((raw / 5f).roundToInt() * 5).coerceIn(5, 360)
                            },
                            valueRange = 5f..360f,
                            colors = SliderDefaults.colors(
                                thumbColor = OledColors.AuraCyan,
                                activeTrackColor = OledColors.AuraCyan
                            )
                        )
                    }
                }
            }

            // Session Label
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Session Label",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    placeholder = { Text("Focus Session") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OledColors.AuraCyan,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    labelPresets.forEach { preset ->
                        FilterChip(
                            selected = label == preset,
                            onClick = { label = preset },
                            label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            // Toggleable Strict Mode Switch
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (strictMode) {
                    OledColors.AuraCoral.copy(alpha = 0.12f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (strictMode) {
                        OledColors.AuraCoral.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = if (strictMode) OledColors.AuraCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Strict Mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Cannot cancel early & protects Settings from tampering. Emergency escape requires an uninterrupted 2-minute countdown + typing a verification phrase.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = strictMode,
                        onCheckedChange = { strictMode = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = OledColors.AuraCoral
                        )
                    )
                }
            }

            // Target Apps Scope
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Apps to Block",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !useCustomApps,
                        onClick = { useCustomApps = false },
                        label = {
                            Text(
                                if (distractingCount > 0) "All Distracting ($distractingCount)" else "All Distracting Apps"
                            )
                        },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OledColors.AuraCyan.copy(alpha = 0.18f),
                            selectedLabelColor = OledColors.AuraCyan
                        )
                    )
                    FilterChip(
                        selected = useCustomApps,
                        onClick = { useCustomApps = true },
                        label = { Text("Custom Pick") },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OledColors.AuraCyan.copy(alpha = 0.18f),
                            selectedLabelColor = OledColors.AuraCyan
                        )
                    )
                }

                AnimatedVisibility(visible = useCustomApps) {
                    if (selectableApps.isEmpty()) {
                        Text(
                            text = "Add apps in the Shield tab to pick specific focus targets.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            selectableApps.forEach { (pkg, name) ->
                                val selected = pkg in selectedCustomPackages
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        selectedCustomPackages = if (selected) {
                                            selectedCustomPackages - pkg
                                        } else {
                                            selectedCustomPackages + pkg
                                        }
                                    },
                                    leadingIcon = if (selected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else null,
                                    label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = OledColors.AuraViolet.copy(alpha = 0.22f),
                                        selectedLabelColor = OledColors.AuraViolet,
                                        selectedLeadingIconColor = OledColors.AuraViolet
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Confirm Button
            val canStart = !useCustomApps || selectedCustomPackages.isNotEmpty()
            Button(
                onClick = {
                    val cleanLabel = label.trim().ifBlank { "Focus Session" }
                    val targets = if (useCustomApps) selectedCustomPackages else emptySet()
                    onConfirm(cleanLabel, durationMinutes, strictMode, targets)
                },
                enabled = canStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (strictMode) OledColors.AuraCoral else OledColors.AuraCyan,
                    contentColor = if (strictMode) Color.White else Color(0xFF031016)
                )
            ) {
                Icon(
                    imageVector = if (strictMode) Icons.Rounded.Lock else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (strictMode) {
                        "Lock Strict Focus (${formatMinutes(durationMinutes)})"
                    } else {
                        "Start Focus (${formatMinutes(durationMinutes)})"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
