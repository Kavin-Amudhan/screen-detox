package com.bepresent.local.service

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.bepresent.local.BePresentApp
import com.bepresent.local.MainActivity
import com.bepresent.local.R
import com.bepresent.local.data.db.DailySnapshotEntity
import com.bepresent.local.data.db.FocusSessionEntity
import com.bepresent.local.data.db.PauseEventEntity
import com.bepresent.local.engine.PresentScoreCalculator
import com.bepresent.local.widget.BePresentWidget
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Persists daily snapshot for yesterday/today, computes Present Score & streak,
 * and refreshes the Home-Screen Glance Widget.
 */
class DayRolloverWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BePresentApp ?: return Result.failure()
        val settings = app.prefs.getCurrent()
        val apps = app.database.monitoredAppDao().getAll()
        val distractingPkgs = apps.filter { it.isDistracting }.map { it.packageName }.toSet()

        // Snapshot both yesterday (finalized) and today (live)
        val dates = listOf(LocalDate.now().minusDays(1), LocalDate.now())
        for (date in dates) {
            saveSnapshotForDate(app, date, settings.dailyGoalMinutes, settings.baselineDailyMinutes, distractingPkgs)
        }

        // Prune raw unlock/pause events older than 45 days to keep DB tiny
        val cutoff = System.currentTimeMillis() - 45L * 24L * 60L * 60L * 1000L
        app.database.unlockEventDao().pruneOlderThan(cutoff)
        app.database.pauseEventDao().pruneOlderThan(cutoff)

        runCatching { BePresentWidget.refreshAll(applicationContext) }
        return Result.success()
    }

    companion object {
        suspend fun saveSnapshotForDate(
            app: BePresentApp,
            date: LocalDate,
            goalMinutes: Int,
            baselineMinutes: Int,
            distractingPkgs: Set<String>
        ): DailySnapshotEntity {
            val dateKey = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val usage = app.usageStatsRepository.getDailyUsageSummary(date, distractingPkgs)
            val pickups = app.database.unlockEventDao().getCountForDate(dateKey)
            val stayPresent = app.database.pauseEventDao()
                .getCountByOutcome(dateKey, PauseEventEntity.OUTCOME_STAY_PRESENT)

            val zone = ZoneId.systemDefault()
            val startOfDay = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val endOfDay = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val focusMins = app.database.focusSessionDao()
                .getSessionsSince(startOfDay)
                .filter { it.startTimeMillis < endOfDay && it.status == FocusSessionEntity.STATUS_COMPLETED }
                .sumOf { ((it.actualEndTimeMillis ?: it.plannedEndTimeMillis) - it.startTimeMillis) / 60_000L }
                .toInt()

            val score = PresentScoreCalculator.calculate(
                totalScreenMinutes = usage.totalMinutes,
                distractingMinutes = usage.distractingMinutes,
                dailyGoalMinutes = goalMinutes,
                baselineDailyMinutes = baselineMinutes,
                stayPresentCount = stayPresent,
                focusMinutesCompleted = focusMins
            )

            val snapshot = DailySnapshotEntity(
                dateKey = dateKey,
                totalScreenTimeMinutes = usage.totalMinutes,
                distractingScreenTimeMinutes = usage.distractingMinutes,
                goalMinutes = goalMinutes,
                presentScore = score.totalScore,
                goalMet = usage.totalMinutes <= goalMinutes,
                pickupCount = pickups,
                stayPresentCount = stayPresent,
                focusMinutesCompleted = focusMins,
                estimatedMinutesSaved = score.estimatedMinutesSaved
            )
            app.database.dailySnapshotDao().upsert(snapshot)
            return snapshot
        }
    }
}

/**
 * Quiet daily evening recap notification summarizing today's screen time, Present Score,
 * streak status, and top distracting app.
 */
class EveningRecapWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BePresentApp ?: return Result.failure()
        val settings = app.prefs.getCurrent()
        if (!settings.eveningRecapEnabled) return Result.success()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return Result.success()
        }

        val apps = app.database.monitoredAppDao().getAll()
        val distractingPkgs = apps.filter { it.isDistracting }.map { it.packageName }.toSet()
        val today = LocalDate.now()
        val usage = app.usageStatsRepository.getDailyUsageSummary(today, distractingPkgs)
        val snap = DayRolloverWorker.saveSnapshotForDate(
            app,
            today,
            settings.dailyGoalMinutes,
            settings.baselineDailyMinutes,
            distractingPkgs
        )
        val snapshots = app.database.dailySnapshotDao().getAllDesc()
        val streak = PresentScoreCalculator.computeCurrentStreak(snapshots, today, snap.goalMet)
        val topDistracting = usage.perAppUsage.firstOrNull { it.packageName in distractingPkgs }
            ?: usage.perAppUsage.firstOrNull()

        val hours = snap.totalScreenTimeMinutes / 60
        val mins = snap.totalScreenTimeMinutes % 60
        val timeText = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
        val topText = topDistracting?.let { " • Top: ${it.displayName} (${it.totalMinutes}m)" } ?: ""

        val title = if (snap.goalMet) {
            "Present Score ${snap.presentScore} • ${streak}-day streak"
        } else {
            "Evening Recap • Present Score ${snap.presentScore}"
        }
        val body = "Today's screen time: $timeText (goal ${settings.dailyGoalMinutes / 60}h ${settings.dailyGoalMinutes % 60}m)$topText"

        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            202,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, BePresentApp.CHANNEL_RECAP)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(9001, notification)
        }

        // Reschedule tomorrow's evening recap cleanly
        app.scheduleEveningRecap(settings.eveningRecapHour, settings.eveningRecapMinute)
        return Result.success()
    }
}

class WidgetRefreshWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { BePresentWidget.refreshAll(applicationContext) }
        return Result.success()
    }
}
