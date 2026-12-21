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
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.bepresent.local.BePresentApp
import com.bepresent.local.MainActivity
import com.bepresent.local.data.db.PauseEventEntity
import com.bepresent.local.engine.PresentScoreCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private data class BePresentWidgetState(
    val hasUsageAccess: Boolean = false,
    val todayScreenMinutes: Int = 0,
    val dailyGoalMinutes: Int = 150,
    val presentScore: Int = 100,
    val currentStreak: Int = 0,
    val guardedAppsCount: Int = 0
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
                    .filterNot { it.alwaysExempt }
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

                val breakdown = PresentScoreCalculator.calculate(
                    totalScreenMinutes = todayUsage.totalMinutes,
                    distractingMinutes = todayUsage.distractingMinutes,
                    dailyGoalMinutes = settings.dailyGoalMinutes,
                    baselineDailyMinutes = settings.baselineDailyMinutes,
                    stayPresentCount = stayPresentCount,
                    focusMinutesCompleted = 0
                )

                val snapshotsDesc = app.database.dailySnapshotDao().getAllDesc()
                val todayGoalMet = todayUsage.totalMinutes <= settings.dailyGoalMinutes
                val currentStreak = PresentScoreCalculator.computeCurrentStreak(
                    snapshotsDesc = snapshotsDesc,
                    todayDate = today,
                    todayGoalCurrentlyMet = todayGoalMet
                )

                BePresentWidgetState(
                    hasUsageAccess = hasUsageAccess,
                    todayScreenMinutes = todayUsage.totalMinutes,
                    dailyGoalMinutes = settings.dailyGoalMinutes,
                    presentScore = breakdown.totalScore,
                    currentStreak = currentStreak,
                    guardedAppsCount = monitoredApps.size
                )
            }.getOrDefault(BePresentWidgetState())
        }

    companion object {
        private const val ACTION_OPEN_APP = "com.bepresent.local.widget.ACTION_OPEN_APP"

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
    // Minimalist matte obsidian palette
    val obsidianCard = Color(0xFF0D0F13)
    val badgeBg = Color(0xFF171A21)
    val sage = Color(0xFF6EE7B7)
    val amber = Color(0xFFE5B567)
    val rose = Color(0xFFE07A7A)
    val textPrimary = Color(0xFFF4F5F7)
    val textSecondary = Color(0xFF8A919E)
    val textTertiary = Color(0xFF565C68)

    val scoreColor = when {
        state.presentScore >= 70 -> sage
        state.presentScore >= 45 -> amber
        else -> rose
    }

    val openAppIntent = BePresentWidget.createOpenAppIntent(context)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(obsidianCard)
            .cornerRadius(24.dp)
            .padding(horizontal = 18.dp, vertical = 16.dp)
            .clickable(actionStartActivity(openAppIntent))
    ) {
        // Top row: BePresent subtle caption + streak badge
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "BePresent",
                style = TextStyle(
                    color = ColorProvider(textSecondary),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Box(
                modifier = GlanceModifier
                    .background(badgeBg)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${state.currentStreak}d streak",
                    style = TextStyle(
                        color = ColorProvider(if (state.currentStreak > 0) amber else textSecondary),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = GlanceModifier.defaultWeight())

        // Center: Big crisp screen time + subtle / goal
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = if (state.hasUsageAccess) {
                    formatWidgetMinutes(state.todayScreenMinutes)
                } else {
                    "Set up"
                },
                style = TextStyle(
                    color = ColorProvider(textPrimary),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            Text(
                text = "/ ${formatWidgetMinutes(state.dailyGoalMinutes)} goal",
                style = TextStyle(
                    color = ColorProvider(textTertiary),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal
                ),
                maxLines = 1,
                modifier = GlanceModifier.padding(bottom = 4.dp)
            )
        }

        Spacer(modifier = GlanceModifier.defaultWeight())

        // Bottom row: Present Score + guarded apps status
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Present Score ",
                style = TextStyle(
                    color = ColorProvider(textSecondary),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal
                ),
                maxLines = 1
            )
            Text(
                text = state.presentScore.toString(),
                style = TextStyle(
                    color = ColorProvider(scoreColor),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            val guardedLabel = when (state.guardedAppsCount) {
                0 -> "No apps guarded"
                1 -> "1 app guarded"
                else -> "${state.guardedAppsCount} apps guarded"
            }
            Text(
                text = guardedLabel,
                style = TextStyle(
                    color = ColorProvider(textTertiary),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal
                ),
                maxLines = 1
            )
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
