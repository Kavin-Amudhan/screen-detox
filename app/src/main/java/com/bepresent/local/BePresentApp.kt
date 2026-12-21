package com.bepresent.local

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.provider.Settings
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.bepresent.local.data.backup.BackupManager
import com.bepresent.local.data.db.BePresentDatabase
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.data.prefs.UserPreferencesRepository
import com.bepresent.local.data.usage.UsageStatsRepository
import com.bepresent.local.engine.BankingSafetyFilter
import com.bepresent.local.service.AppGuardService
import com.bepresent.local.service.DayRolloverWorker
import com.bepresent.local.service.EveningRecapWorker
import com.bepresent.local.service.WidgetRefreshWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val seedMutex = Mutex()

    override fun onCreate() {
        super.onCreate()
        database = BePresentDatabase.getInstance(this)
        prefs = UserPreferencesRepository(this)
        usageStatsRepository = UsageStatsRepository(this)
        backupManager = BackupManager(database, prefs)

        createNotificationChannels()
        scheduleBackgroundWorkers()

        appScope.launch {
            ensureDefaultGuardedAppsSeeded()
            ensureGuardServiceRunningIfPermitted()
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)

            val guardChannel = NotificationChannel(
                CHANNEL_GUARD,
                "Mindful Guard",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Keeps BePresent's mindful breathing pause and daily app limits active silently."
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            nm.createNotificationChannel(guardChannel)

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

    fun ensureGuardServiceRunningIfPermitted() {
        if (usageStatsRepository.hasUsageStatsPermission() && Settings.canDrawOverlays(this)) {
            AppGuardService.start(this)
        }
    }

    /**
     * Strips any protected banking/payment/system apps from monitored_apps and, once per
     * install/v2 migration, seeds the 4 core default guarded apps with Kavin's exact limits.
     */
    suspend fun ensureDefaultGuardedAppsSeeded() = seedMutex.withLock {
        val launchers = usageStatsRepository.getLauncherPackages()
        val existingApps = database.monitoredAppDao().getAll()
        for (entity in existingApps) {
            if (BankingSafetyFilter.isProtectedApp(entity.packageName, entity.displayName, launchers)) {
                database.monitoredAppDao().deleteByPackage(entity.packageName)
            }
        }

        val settings = prefs.getCurrent()
        if (settings.defaultsSeededV2) return@withLock

        val detectedMihon = usageStatsRepository.detectMihonApp()
        val detectedReddit = usageStatsRepository.detectRedditApp()

        val mihonPkg = detectedMihon?.packageName ?: UsageStatsRepository.PKG_MIHON
        val mihonLabel = detectedMihon?.displayName ?: "Mihon"

        val redditPkg = detectedReddit?.packageName ?: UsageStatsRepository.PKG_REDDIT
        val redditLabel = detectedReddit?.displayName ?: "Reddit"

        val defaults = listOf(
            MonitoredAppEntity(
                packageName = UsageStatsRepository.PKG_INSTAGRAM,
                displayName = "Instagram",
                quickBlocked = false,
                isDistracting = true,
                mindfulPauseEnabled = true,
                dailyTimeLimitMinutes = 45,
                dailyOpenLimit = 10,
                doomscrollNudgeMinutes = 0,
                alwaysExempt = false
            ),
            MonitoredAppEntity(
                packageName = UsageStatsRepository.PKG_YOUTUBE,
                displayName = "YouTube",
                quickBlocked = false,
                isDistracting = true,
                mindfulPauseEnabled = true,
                dailyTimeLimitMinutes = 45,
                dailyOpenLimit = 10,
                doomscrollNudgeMinutes = 0,
                alwaysExempt = false
            ),
            MonitoredAppEntity(
                packageName = mihonPkg,
                displayName = mihonLabel,
                quickBlocked = false,
                isDistracting = true,
                mindfulPauseEnabled = true,
                dailyTimeLimitMinutes = 60,
                dailyOpenLimit = 10,
                doomscrollNudgeMinutes = 0,
                alwaysExempt = false
            ),
            MonitoredAppEntity(
                packageName = redditPkg,
                displayName = redditLabel,
                quickBlocked = false,
                isDistracting = true,
                mindfulPauseEnabled = true,
                dailyTimeLimitMinutes = 45,
                dailyOpenLimit = 10,
                doomscrollNudgeMinutes = 0,
                alwaysExempt = false
            )
        )

        database.monitoredAppDao().upsertAll(defaults)
        prefs.update {
            it.copy(
                defaultsSeededV2 = true,
                pauseBreathCycles = if (it.pauseBreathCycles <= 0) 8 else it.pauseBreathCycles,
                pauseCycleSeconds = if (it.pauseCycleSeconds <= 0) 8 else it.pauseCycleSeconds,
                tempAccessWaitSeconds = 120,
                tempAccessGrantMinutes = 5,
                mihonDetectedPackage = mihonPkg
            )
        }
    }

    fun scheduleBackgroundWorkers() {
        val wm = WorkManager.getInstance(this)

        val rollover = PeriodicWorkRequestBuilder<DayRolloverWorker>(3, TimeUnit.HOURS).build()
        wm.enqueueUniquePeriodicWork(
            "bepresent_day_rollover",
            ExistingPeriodicWorkPolicy.KEEP,
            rollover
        )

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
        const val CHANNEL_GUARD = "bepresent_mindful_guard"
        const val CHANNEL_RECAP = "bepresent_evening_recap"
    }
}
