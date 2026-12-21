package com.bepresent.local

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.bepresent.local.data.backup.BackupManager
import com.bepresent.local.data.db.BePresentDatabase
import com.bepresent.local.data.prefs.UserPreferencesRepository
import com.bepresent.local.data.usage.UsageStatsRepository
import com.bepresent.local.service.DayRolloverWorker
import com.bepresent.local.service.EveningRecapWorker
import com.bepresent.local.service.WidgetRefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

class BePresentApp : Application() {

    lateinit var database: BePresentDatabase
        private set
    lateinit var prefs: UserPreferencesRepository
        private set
    lateinit var usageStatsRepository: UsageStatsRepository
        private set
    lateinit var backupManager: BackupManager
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        database = BePresentDatabase.getInstance(this)
        prefs = UserPreferencesRepository(this)
        usageStatsRepository = UsageStatsRepository(this)
        backupManager = BackupManager(database, prefs)

        createNotificationChannels()
        scheduleBackgroundWorkers()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val recapChannel = NotificationChannel(
                CHANNEL_RECAP,
                "Daily Evening Recap",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Calm daily summary of your screen time, Present Score, and streak."
            }
            nm.createNotificationChannel(recapChannel)
        }
    }

    fun scheduleBackgroundWorkers() {
        val wm = WorkManager.getInstance(this)

        // Periodic snapshot + rollover every 3 hours
        val rollover = PeriodicWorkRequestBuilder<DayRolloverWorker>(3, TimeUnit.HOURS).build()
        wm.enqueueUniquePeriodicWork(
            "bepresent_day_rollover",
            ExistingPeriodicWorkPolicy.KEEP,
            rollover
        )

        // Periodic widget refresh every 30 minutes
        val widgetRefresh = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(30, TimeUnit.MINUTES).build()
        wm.enqueueUniquePeriodicWork(
            "bepresent_widget_refresh",
            ExistingPeriodicWorkPolicy.KEEP,
            widgetRefresh
        )

        appScope.launch {
            val settings = prefs.getCurrent()
            if (settings.eveningRecapEnabled) {
                scheduleEveningRecap(settings.eveningRecapHour, settings.eveningRecapMinute)
            }
        }
    }

    fun scheduleEveningRecap(hour: Int, minute: Int) {
        val now = LocalDateTime.now()
        var target = now.withHour(hour.coerceIn(0, 23)).withMinute(minute.coerceIn(0, 59)).withSecond(0)
        if (!target.isAfter(now.plusMinutes(1))) {
            target = target.plusDays(1)
        }
        val delayMs = Duration.between(now, target).toMillis().coerceAtLeast(60_000L)
        val req = OneTimeWorkRequestBuilder<EveningRecapWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(this).enqueueUniqueWork(
            "bepresent_evening_recap",
            ExistingWorkPolicy.REPLACE,
            req
        )
    }

    fun cancelEveningRecap() {
        WorkManager.getInstance(this).cancelUniqueWork("bepresent_evening_recap")
    }

    companion object {
        const val CHANNEL_RECAP = "bepresent_evening_recap"
    }
}
