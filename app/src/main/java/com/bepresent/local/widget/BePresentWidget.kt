package com.bepresent.local.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.bepresent.local.BePresentApp
import com.bepresent.local.MainActivity
import com.bepresent.local.data.db.FocusSessionEntity
import com.bepresent.local.data.db.PauseEventEntity
import com.bepresent.local.engine.PresentScoreCalculator
import com.bepresent.local.ui.overlay.OverlayIntentContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private data class BePresentWidgetState(
    val hasUsageAccess: Boolean = false,
    val todayScreenMinutes: Int = 0,
    val dailyGoalMinutes: Int = 150,
    val presentScore: Int = 100,
    val currentStreak: Int = 0,
    val activeFocusLabel: String? = null,
    val activeFocusStrict: Boolean = false,
    val activeFocusRemainingMinutes: Int = 0
)

class BePresentWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadWidgetState(context)

        provideContent {
            GlanceTheme {
                BePresentWidgetContent(context = context, state = state)
            }
        }
    }

    private suspend fun loadWidgetState(context: Context): BePresentWidgetState =
        withContext(Dispatchers.IO) {
            runCatching {
                val app = context.applicationContext as? BePresentApp
                    ?: return@withContext BePresentWidgetState()

                val settings = app.prefs.getCurrent()
                val monitoredApps = app.database.monitoredAppDao().getAll()
                val distractingPkgs = monitoredApps
                    .filter { it.isDistracting }
                    .map { it.packageName }
                    .toSet()

                val today = LocalDate.now()
                val todayKey = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
                val hasUsageAccess = app.usageStatsRepository.hasUsageStatsPermission()
                val todayUsage = app.usageStatsRepository.getDailyUsageSummary(today, distractingPkgs)

                val stayPresentCount = app.database.pauseEventDao()
                    .getCountByOutcome(todayKey, PauseEventEntity.OUTCOME_STAY_PRESENT)

                val startOfDayMillis = today
                    .atStartOfDay(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()

                val completedFocusMinutes = app.database.focusSessionDao()
                    .getSessionsSince(startOfDayMillis)
                    .filter { it.status == FocusSessionEntity.STATUS_COMPLETED }
                    .sumOf {
                        val end = it.actualEndTimeMillis ?: it.plannedEndTimeMillis
                        ((end - it.startTimeMillis) / 60_000L).coerceAtLeast(0L)
                    }
                    .toInt()

                val breakdown = PresentScoreCalculator.calculate(
                    totalScreenMinutes = todayUsage.totalMinutes,
                    distractingMinutes = todayUsage.distractingMinutes,
                    dailyGoalMinutes = settings.dailyGoalMinutes,
                    baselineDailyMinutes = settings.baselineDailyMinutes,
                    stayPresentCount = stayPresentCount,
                    focusMinutesCompleted = completedFocusMinutes
                )

                val snapshotsDesc = app.database.dailySnapshotDao().getAllDesc()
                val todayGoalMet = todayUsage.totalMinutes <= settings.dailyGoalMinutes
                val currentStreak = PresentScoreCalculator.computeCurrentStreak(
                    snapshotsDesc = snapshotsDesc,
                    todayDate = today,
                    todayGoalCurrentlyMet = todayGoalMet
                )

                val nowMillis = System.currentTimeMillis()
                val activeFocus = app.database.focusSessionDao().getActiveSession()?.takeIf {
                    it.status == FocusSessionEntity.STATUS_ACTIVE && it.plannedEndTimeMillis > nowMillis
                }
                val focusRemainingMins = activeFocus?.let {
                    ((it.plannedEndTimeMillis - nowMillis + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                } ?: 0

                BePresentWidgetState(
                    hasUsageAccess = hasUsageAccess,
                    todayScreenMinutes = todayUsage.totalMinutes,
                    dailyGoalMinutes = settings.dailyGoalMinutes,
                    presentScore = breakdown.totalScore,
                    currentStreak = currentStreak,
                    activeFocusLabel = activeFocus?.label,
                    activeFocusStrict = activeFocus?.strictMode == true,
                    activeFocusRemainingMinutes = focusRemainingMins
                )
            }.getOrDefault(BePresentWidgetState())
        }

    companion object {
        private const val ACTION_OPEN_APP = "com.bepresent.local.widget.ACTION_OPEN_APP"
        private const val ACTION_OPEN_FOCUS = "com.bepresent.local.widget.ACTION_OPEN_FOCUS"

        suspend fun refreshAll(context: Context) {
            BePresentWidget().updateAll(context)
        }

        internal fun createOpenAppIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_APP
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            }

        internal fun createOpenFocusSheetIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_FOCUS
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(OverlayIntentContract.EXTRA_OPEN_FOCUS_SHEET, true)
            }
    }
}

class BePresentWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BePresentWidget()
}

@Composable
private fun BePresentWidgetContent(
    context: Context,
    state: BePresentWidgetState
) {
    // Editorial Warm Obsidian palette
    val obsidianCard = Color(0xFF0E1014)
    val subtleSurface = Color(0xFF1A1D24)
    val ivory = Color(0xFFF3F3EF)
    val ivoryInk = Color(0xFF0B0C0F)
    val sage = Color(0xFF6EE7B7)
    val rose = Color(0xFFE07A7A)
    val textPrimary = Color(0xFFF4F5F7)
    val textSecondary = Color(0xFF8A919E)
    val textTertiary = Color(0xFF565C68)

    val openAppIntent = BePresentWidget.createOpenAppIntent(context)
    val openFocusIntent = BePresentWidget.createOpenFocusSheetIntent(context)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(obsidianCard)
            .cornerRadius(24.dp)
            .padding(horizontal = 18.dp, vertical = 16.dp)
            .clickable(actionStartActivity(openAppIntent))
    ) {
        // Quiet editorial eyebrow row
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "BEPRESENT",
                style = TextStyle(
                    color = ColorProvider(textSecondary),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = "Goal ${formatWidgetMinutes(state.dailyGoalMinutes)}",
                style = TextStyle(
                    color = ColorProvider(textTertiary),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal
                )
            )
        }

        Spacer(modifier = GlanceModifier.defaultWeight())

        // Main row: Bold clean screen time + quiet metadata (left) & crisp ivory Focus pill (right)
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = if (state.hasUsageAccess) {
                        formatWidgetMinutes(state.todayScreenMinutes)
                    } else {
                        "Setup"
                    },
                    style = TextStyle(
                        color = ColorProvider(textPrimary),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                Text(
                    text = "Score ${state.presentScore} · ${state.currentStreak}d streak",
                    style = TextStyle(
                        color = ColorProvider(textSecondary),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    maxLines = 1
                )
            }

            Spacer(modifier = GlanceModifier.width(12.dp))

            if (state.activeFocusLabel != null) {
                val badgeBg = if (state.activeFocusStrict) Color(0xFF281719) else subtleSurface
                val badgeFg = if (state.activeFocusStrict) rose else sage
                val prefix = if (state.activeFocusStrict) "Strict" else "Focus"
                val left = formatWidgetMinutes(state.activeFocusRemainingMinutes)

                Box(
                    modifier = GlanceModifier
                        .background(badgeBg)
                        .cornerRadius(18.dp)
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                        .clickable(actionStartActivity(openAppIntent)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$prefix · $left",
                        style = TextStyle(
                            color = ColorProvider(badgeFg),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            } else {
                Box(
                    modifier = GlanceModifier
                        .background(ivory)
                        .cornerRadius(18.dp)
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                        .clickable(actionStartActivity(openFocusIntent)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Focus",
                        style = TextStyle(
                            color = ColorProvider(ivoryInk),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun formatWidgetMinutes(minutes: Int): String {
    val safe = minutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}
