package com.bepresent.local.service

import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.bepresent.local.BePresentApp
import com.bepresent.local.MainActivity
import com.bepresent.local.R
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.data.db.PauseEventEntity
import com.bepresent.local.data.prefs.UserSettings
import com.bepresent.local.engine.BankingSafetyFilter
import com.bepresent.local.engine.PolicyContext
import com.bepresent.local.engine.PolicyDecision
import com.bepresent.local.engine.PolicyEvaluator
import com.bepresent.local.engine.RuntimeSessionState
import com.bepresent.local.ui.overlay.BlockOverlayActivity
import com.bepresent.local.ui.overlay.FastAwarenessPauseActivity
import com.bepresent.local.ui.overlay.OverlayIntentContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

/**
 * 100% Accessibility-free, GPay/UPI-safe foreground guard service powered exclusively
 * by UsageStatsManager. Polls every 600ms while screen is interactive (0% CPU when off),
 * enforces mindful breathing pauses and daily time/open limits, and never touches any
 * banking, payment, or essential system app.
 */
class AppGuardService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var cachedApps: Map<String, MonitoredAppEntity> = emptyMap()

    @Volatile
    private var cachedSettings: UserSettings = UserSettings()

    @Volatile
    private var launcherPackages: Set<String> = emptySet()

    @Volatile
    private var isScreenInteractive: Boolean = true

    private lateinit var usageStatsManager: UsageStatsManager
    private lateinit var powerManager: PowerManager

    private var screenReceiver: ScreenEventReceiver? = null
    private var pollingJob: Job? = null

    private var lastProcessedEventTs: Long = 0L
    private var currentForegroundPkg: String? = null
    private var lastEvaluatedLiveCheckMillis: Long = 0L

    /** Tracks approved apps that left foreground so we clear approval after >4s away. */
    private val awayApprovedSinceMillis = ConcurrentHashMap<String, Long>()

    /** Tracks apps currently inside a 5-min temporary access window so expiry re-blocks immediately. */
    private val activeTempAccessPackages = ConcurrentHashMap.newKeySet<String>()

    private val app: BePresentApp
        get() = applicationContext as BePresentApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        isScreenInteractive = powerManager.isInteractive
        launcherPackages = app.usageStatsRepository.getLauncherPackages()
        lastProcessedEventTs = System.currentTimeMillis() - 1_500L

        startForegroundQuietly()
        RuntimeSessionState.setGuardRunning(true)

        observeLocalConfig()
        registerScreenReceiver()
        startPollingLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundQuietly()
        RuntimeSessionState.setGuardRunning(true)
        if (pollingJob?.isActive != true) {
            startPollingLoop()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        RuntimeSessionState.setGuardRunning(false)
        pollingJob?.cancel()
        pollingJob = null
        screenReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenReceiver = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundQuietly() {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            7001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, BePresentApp.CHANNEL_GUARD)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("BePresent")
            .setContentText("Mindful guard active")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(pendingIntent)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        }
    }

    private fun observeLocalConfig() {
        serviceScope.launch {
            app.database.monitoredAppDao().observeAll().collectLatest { list ->
                cachedApps = list
                    .filterNot { BankingSafetyFilter.isProtectedApp(it.packageName, it.displayName, launcherPackages) }
                    .associateBy { it.packageName }
            }
        }
        serviceScope.launch {
            app.prefs.settingsFlow.collectLatest { settings ->
                cachedSettings = settings
            }
        }
    }

    private fun registerScreenReceiver() {
        val receiver = ScreenEventReceiver(
            scope = serviceScope,
            onScreenOff = {
                isScreenInteractive = false
                currentForegroundPkg = null
                RuntimeSessionState.currentForegroundPackage = null
                RuntimeSessionState.clearAllApprovedSessions()
                awayApprovedSinceMillis.clear()
                activeTempAccessPackages.clear()
            },
            onScreenOn = {
                isScreenInteractive = true
                lastProcessedEventTs = System.currentTimeMillis() - 1_500L
                lastEvaluatedLiveCheckMillis = 0L
            }
        )
        screenReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun startPollingLoop() {
        pollingJob?.cancel()
        pollingJob = serviceScope.launch {
            while (isActive) {
                if (!isScreenInteractive || !powerManager.isInteractive) {
                    delay(1_500L)
                    continue
                }
                if (!app.usageStatsRepository.hasUsageStatsPermission() || !Settings.canDrawOverlays(this@AppGuardService)) {
                    delay(2_000L)
                    continue
                }

                runCatching { pollForegroundEvents() }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private suspend fun pollForegroundEvents() {
        val now = System.currentTimeMillis()
        val queryStart = (lastProcessedEventTs - 1_000L).coerceAtLeast(now - 10_000L).coerceAtLeast(0L)
        val events = usageStatsManager.queryEvents(queryStart, now)
        val event = UsageEvents.Event()

        var newestResumedPkg: String? = null
        var newestResumedTs = lastProcessedEventTs
        var sawScreenNonInteractive = false

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val ts = event.timeStamp
            if (ts <= lastProcessedEventTs) continue

            val pkg = event.packageName ?: continue
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (!isTransientSystemOverlay(pkg) && ts >= newestResumedTs) {
                        newestResumedPkg = pkg
                        newestResumedTs = ts
                    }
                }

                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN -> {
                    sawScreenNonInteractive = true
                    if (ts > newestResumedTs) {
                        newestResumedTs = ts
                    }
                }
            }
        }

        if (newestResumedTs > lastProcessedEventTs) {
            lastProcessedEventTs = newestResumedTs
        }

        if (sawScreenNonInteractive && newestResumedPkg == null) {
            currentForegroundPkg = null
            RuntimeSessionState.currentForegroundPackage = null
            RuntimeSessionState.clearAllApprovedSessions()
            awayApprovedSinceMillis.clear()
            return
        }

        val previousPkg = currentForegroundPkg
        val activePkg = newestResumedPkg ?: currentForegroundPkg
        val foregroundChanged = newestResumedPkg != null && newestResumedPkg != previousPkg

        if (newestResumedPkg != null) {
            currentForegroundPkg = newestResumedPkg
            RuntimeSessionState.currentForegroundPackage = newestResumedPkg
        }

        // Update away timers: if user left an approved guarded app for > 4s, revoke approval
        // so the VERY NEXT open always triggers the 8x8s breathing pause reliably.
        if (foregroundChanged && previousPkg != null && RuntimeSessionState.isSessionApproved(previousPkg)) {
            awayApprovedSinceMillis.putIfAbsent(previousPkg, now)
        }
        if (activePkg != null) {
            awayApprovedSinceMillis.remove(activePkg)
        }
        val iterator = awayApprovedSinceMillis.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key != activePkg && (now - entry.value) >= AWAY_CLEAR_APPROVAL_MS) {
                RuntimeSessionState.clearApprovedSession(entry.key)
                activeTempAccessPackages.remove(entry.key)
                iterator.remove()
            }
        }

        val pkg = activePkg ?: return

        // Hard safety gate: NEVER inspect, intercept, or interfere with protected/banking apps or self
        if (pkg == packageName || BankingSafetyFilter.isProtectedApp(pkg, "", launcherPackages)) {
            return
        }

        val rule = cachedApps[pkg] ?: return
        if (rule.alwaysExempt) return

        // Track temp-access window so expiration re-blocks within 1 poll cycle (< 1s)
        val hasTempAccess = RuntimeSessionState.hasActiveTempAccess(pkg, now)
        if (hasTempAccess) {
            activeTempAccessPackages.add(pkg)
            return
        }
        val tempAccessJustExpired = activeTempAccessPackages.remove(pkg)
        if (tempAccessJustExpired) {
            RuntimeSessionState.clearApprovedSession(pkg)
            evaluateAndAct(pkg, rule, now, force = true)
            return
        }

        val isApproved = RuntimeSessionState.isSessionApproved(pkg)
        if (isApproved) {
            // While user is inside an approved session, periodically check (~15s) if daily time limit just crossed
            if (rule.dailyTimeLimitMinutes > 0 && (now - lastEvaluatedLiveCheckMillis) >= LIVE_LIMIT_CHECK_INTERVAL_MS) {
                lastEvaluatedLiveCheckMillis = now
                val usage = app.usageStatsRepository.getTodayUsageForPackage(pkg)
                if (usage.totalMinutes >= rule.dailyTimeLimitMinutes &&
                    !RuntimeSessionState.hasActiveTempAccess(pkg)
                ) {
                    RuntimeSessionState.clearApprovedSession(pkg)
                    evaluateAndAct(pkg, rule, now, force = true)
                }
            }
            return
        }

        // Unapproved entry into a guarded app -> evaluate & show BreathingPause or LimitReached
        evaluateAndAct(pkg, rule, now, force = foregroundChanged)
    }

    private suspend fun evaluateAndAct(
        pkg: String,
        rule: MonitoredAppEntity,
        now: Long,
        force: Boolean
    ) {
        val minCooldownMs = if (force) 700L else 1_500L
        if (now - RuntimeSessionState.lastOverlayLaunchMillis < minCooldownMs) {
            return
        }

        val todayKey = app.usageStatsRepository.todayDateKey()
        val usage = app.usageStatsRepository.getTodayUsageForPackage(pkg)
        val localOpens = RuntimeSessionState.getLocalOpenCount(pkg, todayKey)
        val persistedContinues = runCatching {
            app.database.pauseEventDao().getCountForPackageByOutcome(
                dateKey = todayKey,
                packageName = pkg,
                outcome = PauseEventEntity.OUTCOME_CONTINUE
            )
        }.getOrDefault(0)
        // Count ONLY confirmed entered opens (never raw UsageStats ACTIVITY_RESUMED before breathing finishes)
        val todayOpens = maxOf(persistedContinues, localOpens)

        val ctx = PolicyContext(
            packageName = pkg,
            nowMillis = now,
            monitoredApps = cachedApps,
            todayUsedMinutes = usage.totalMinutes,
            todayOpenCount = todayOpens,
            hasActiveTempAccess = RuntimeSessionState.hasActiveTempAccess(pkg, now),
            isSessionApproved = RuntimeSessionState.isSessionApproved(pkg),
            launcherPackages = launcherPackages,
            selfPackageName = packageName
        )

        when (val decision = PolicyEvaluator.evaluate(ctx)) {
            is PolicyDecision.Allow -> {
                if (!ctx.hasActiveTempAccess && !ctx.isSessionApproved) {
                    // Guarded app without breathing pause: user actually entered the app -> record 1 confirmed open
                    logPauseEvent(pkg, PauseEventEntity.OUTCOME_CONTINUE)
                    RuntimeSessionState.recordLocalOpen(pkg, todayKey)
                    RuntimeSessionState.approveActiveSession(pkg)
                }
                lastEvaluatedLiveCheckMillis = now
            }

            is PolicyDecision.LimitReached -> {
                RuntimeSessionState.lastOverlayLaunchMillis = System.currentTimeMillis()
                logPauseEvent(pkg, PauseEventEntity.OUTCOME_BLOCKED_HARD)
                launchLimitOverlay(pkg, rule.displayName, decision)
            }

            is PolicyDecision.BreathingPause -> {
                // Do NOT count an open here; FastAwarenessPauseActivity logs OUTCOME_CONTINUE only on confirmed entry
                RuntimeSessionState.lastOverlayLaunchMillis = System.currentTimeMillis()
                launchBreathingPause(decision)
            }
        }
    }

    private fun launchBreathingPause(decision: PolicyDecision.BreathingPause) {
        val settings = cachedSettings
        val intent = Intent(this, FastAwarenessPauseActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
            putExtra(OverlayIntentContract.EXTRA_PACKAGE_NAME, decision.packageName)
            putExtra(OverlayIntentContract.EXTRA_APP_NAME, decision.appName)
            putExtra(OverlayIntentContract.EXTRA_TODAY_OPENS, decision.todayOpenCount)
            putExtra(OverlayIntentContract.EXTRA_OPEN_LIMIT, decision.openLimit)
            putExtra(OverlayIntentContract.EXTRA_TODAY_USED_MINUTES, decision.todayUsedMinutes)
            putExtra(OverlayIntentContract.EXTRA_TIME_LIMIT_MINUTES, decision.timeLimitMinutes)
            putExtra(OverlayIntentContract.EXTRA_PAUSE_CYCLES, settings.pauseBreathCycles)
            putExtra(OverlayIntentContract.EXTRA_PAUSE_CYCLE_SECONDS, settings.pauseCycleSeconds)
        }
        runCatching { startActivity(intent) }
    }

    private fun launchLimitOverlay(
        packageName: String,
        appName: String,
        decision: PolicyDecision.LimitReached
    ) {
        val settings = cachedSettings
        val intent = Intent(this, BlockOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
            putExtra(OverlayIntentContract.EXTRA_PACKAGE_NAME, packageName)
            putExtra(OverlayIntentContract.EXTRA_APP_NAME, appName)
            putExtra(OverlayIntentContract.EXTRA_LIMIT_REASON, decision.reason.name)
            putExtra(OverlayIntentContract.EXTRA_LIMIT_TITLE, decision.title)
            putExtra(OverlayIntentContract.EXTRA_LIMIT_SUBTITLE, decision.subtitle)
            putExtra(OverlayIntentContract.EXTRA_TODAY_USED_MINUTES, decision.todayUsedMinutes)
            putExtra(OverlayIntentContract.EXTRA_TIME_LIMIT_MINUTES, decision.timeLimitMinutes)
            putExtra(OverlayIntentContract.EXTRA_TODAY_OPENS, decision.todayOpenCount)
            putExtra(OverlayIntentContract.EXTRA_OPEN_LIMIT, decision.openLimit)
            putExtra(OverlayIntentContract.EXTRA_TEMP_WAIT_SECONDS, settings.tempAccessWaitSeconds)
            putExtra(OverlayIntentContract.EXTRA_TEMP_GRANT_MINUTES, settings.tempAccessGrantMinutes)
        }
        runCatching { startActivity(intent) }
    }

    private suspend fun logPauseEvent(pkg: String, outcome: String) {
        val dateKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        runCatching {
            app.database.pauseEventDao().insert(
                PauseEventEntity(
                    dateKey = dateKey,
                    packageName = pkg,
                    outcome = outcome,
                    timestampMillis = System.currentTimeMillis()
                )
            )
        }
    }

    private fun isTransientSystemOverlay(pkg: String): Boolean =
        pkg == "com.android.systemui" ||
            pkg == "com.samsung.android.honeyboard" ||
            pkg == "com.google.android.inputmethod.latin" ||
            pkg == "com.samsung.android.app.aodservice" ||
            pkg == "com.samsung.android.app.smartcapture"

    companion object {
        private const val NOTIFICATION_ID = 7001
        private const val POLL_INTERVAL_MS = 600L
        private const val AWAY_CLEAR_APPROVAL_MS = 4_000L
        private const val LIVE_LIMIT_CHECK_INTERVAL_MS = 15_000L

        const val ACTION_START = "com.bepresent.local.action.START_GUARD"
        const val ACTION_STOP = "com.bepresent.local.action.STOP_GUARD"

        fun start(context: Context) {
            val intent = Intent(context.applicationContext, AppGuardService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context.applicationContext, AppGuardService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.applicationContext.stopService(intent)
            }
        }
    }
}
