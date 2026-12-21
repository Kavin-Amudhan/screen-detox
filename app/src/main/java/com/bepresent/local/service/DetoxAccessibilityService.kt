package com.bepresent.local.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import com.bepresent.local.BePresentApp
import com.bepresent.local.data.db.FocusSessionEntity
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.data.db.PauseEventEntity
import com.bepresent.local.data.db.ScheduleEntity
import com.bepresent.local.data.prefs.UserSettings
import com.bepresent.local.data.usage.UsageStatsRepository
import com.bepresent.local.engine.BlockReason
import com.bepresent.local.engine.DetectedShortForm
import com.bepresent.local.engine.PolicyContext
import com.bepresent.local.engine.PolicyDecision
import com.bepresent.local.engine.PolicyEvaluator
import com.bepresent.local.engine.RuntimeSessionState
import com.bepresent.local.engine.ShortsDetector
import com.bepresent.local.ui.overlay.BlockOverlayActivity
import com.bepresent.local.ui.overlay.FastAwarenessPauseActivity
import com.bepresent.local.ui.overlay.OverlayIntentContract
import com.bepresent.local.widget.BePresentWidget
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
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class DetoxAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var cachedApps: Map<String, MonitoredAppEntity> = emptyMap()

    @Volatile
    private var cachedSchedules: List<ScheduleEntity> = emptyList()

    @Volatile
    private var cachedActiveFocus: FocusSessionEntity? = null

    @Volatile
    private var cachedSettings: UserSettings = UserSettings()

    @Volatile
    private var launcherPackages: Set<String> = emptySet()

    private var screenReceiver: ScreenEventReceiver? = null
    private var doomscrollTickerJob: Job? = null
    private var continuousPkg: String? = null
    private var continuousStartMillis: Long = 0L
    private var lastWindowCheckMillis: Long = 0L

    private val app: BePresentApp
        get() = applicationContext as BePresentApp

    override fun onServiceConnected() {
        super.onServiceConnected()
        RuntimeSessionState.setAccessibilityRunning(true)
        launcherPackages = resolveLaunchers()

        // Observe Room & DataStore reactively so event handling never blocks on disk I/O
        serviceScope.launch {
            app.database.monitoredAppDao().observeAll().collectLatest { list ->
                cachedApps = list.associateBy { it.packageName }
            }
        }
        serviceScope.launch {
            app.database.scheduleDao().observeAll().collectLatest { list ->
                cachedSchedules = list
            }
        }
        serviceScope.launch {
            app.database.focusSessionDao().observeActiveSession().collectLatest { session ->
                cachedActiveFocus = session
            }
        }
        serviceScope.launch {
            app.prefs.settingsFlow.collectLatest { settings ->
                cachedSettings = settings
            }
        }

        // Periodic focus session expiration checker
        serviceScope.launch {
            while (isActive) {
                delay(15_000L)
                checkFocusSessionCompletion()
            }
        }

        // Register dynamic screen receiver for phone pickup counts & doomscroll pause
        val receiver = ScreenEventReceiver(
            scope = serviceScope,
            onScreenOff = {
                stopDoomscrollTicker()
                continuousPkg = null
                continuousStartMillis = 0L
            },
            onScreenOn = {
                // Next foreground event will resume tracking cleanly
            }
        )
        screenReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(receiver, filter)
    }

    override fun onDestroy() {
        RuntimeSessionState.setAccessibilityRunning(false)
        stopDoomscrollTicker()
        screenReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenReceiver = null
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onInterrupt() {
        // Required override
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return
        val now = System.currentTimeMillis()

        // Ignore our own UI and keyboard IME overlays
        if (pkg == packageName || pkg == "com.samsung.android.honeyboard" || pkg == "com.google.android.inputmethod.latin") {
            return
        }

        // Check active focus session completion on-the-fly
        val activeSession = cachedActiveFocus
        if (activeSession != null && activeSession.status == FocusSessionEntity.STATUS_ACTIVE && now >= activeSession.plannedEndTimeMillis) {
            serviceScope.launch { checkFocusSessionCompletion() }
        }

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                handleWindowStateChanged(pkg, now)
            }

            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                // Throttle content-changed scans heavily for low battery impact on Galaxy A17
                if (now - lastWindowCheckMillis < 450L) return
                lastWindowCheckMillis = now

                // 1. Instagram Reels & YouTube Shorts in-app detection
                if (pkg == UsageStatsRepository.PKG_INSTAGRAM || pkg == UsageStatsRepository.PKG_YOUTUBE) {
                    checkShortFormFeed(pkg, now)
                }

                // 2. Strict Mode tamper guard inside Settings / PackageInstaller
                val strictActive = PolicyEvaluator.activeStrictSource(
                    now,
                    LocalDateTime.now(),
                    cachedActiveFocus,
                    cachedSchedules
                ) != null
                if (strictActive && isSettingsOrInstaller(pkg)) {
                    handleWindowStateChanged(pkg, now)
                }
            }
        }
    }

    private fun handleWindowStateChanged(pkg: String, now: Long) {
        val previousPkg = RuntimeSessionState.currentForegroundPackage
        if (pkg != previousPkg) {
            RuntimeSessionState.currentForegroundPackage = pkg
            RuntimeSessionState.currentForegroundSinceMillis = now
            // Extend pause cooldown while actively staying inside the app, clear when leaving to home/other app
            if (pkg in launcherPackages) {
                stopDoomscrollTicker()
                continuousPkg = null
                continuousStartMillis = 0L
                return
            }
        }

        // Avoid launching overlapping overlays within 1.2s
        if (now - RuntimeSessionState.lastOverlayLaunchMillis < 1_200L) {
            return
        }

        val strictActive = PolicyEvaluator.activeStrictSource(
            now,
            LocalDateTime.now(),
            cachedActiveFocus,
            cachedSchedules
        ) != null

        val visibleText = if (strictActive && isSettingsOrInstaller(pkg)) {
            ShortsDetector.extractWindowTextSummary(rootInActiveWindow)
        } else {
            ""
        }

        val rule = cachedApps[pkg]
        if (rule == null && !(strictActive && isSettingsOrInstaller(pkg))) {
            stopDoomscrollTicker()
            continuousPkg = null
            // Still check Shorts/Reels even if user didn't add IG/YT to per-app rules yet
            if (pkg == UsageStatsRepository.PKG_INSTAGRAM || pkg == UsageStatsRepository.PKG_YOUTUBE) {
                checkShortFormFeed(pkg, now)
            }
            return
        }

        serviceScope.launch {
            val todayUsage = if (rule != null) {
                app.usageStatsRepository.getTodayUsageForPackage(pkg)
            } else {
                null
            }

            val ctx = PolicyContext(
                packageName = pkg,
                nowMillis = System.currentTimeMillis(),
                nowDateTime = LocalDateTime.now(),
                monitoredApps = cachedApps,
                activeFocusSession = cachedActiveFocus,
                schedules = cachedSchedules,
                todayUsedMinutes = todayUsage?.totalMinutes ?: 0,
                todayOpenCount = todayUsage?.openCount ?: 0,
                hasActiveNormalUnlock = RuntimeSessionState.hasActiveNormalUnlock(pkg),
                hasPauseCooldown = RuntimeSessionState.hasPauseCooldown(pkg),
                visibleWindowTextLower = visibleText,
                launcherPackages = launcherPackages,
                selfPackageName = packageName
            )

            when (val decision = PolicyEvaluator.evaluate(ctx)) {
                is PolicyDecision.Allow -> {
                    // App allowed -> start/continue Doomscrolling continuous timer if configured
                    if (rule != null && rule.doomscrollNudgeMinutes > 0) {
                        ensureDoomscrollTicker(rule)
                    } else {
                        stopDoomscrollTicker()
                    }
                    // Also check Reels/Shorts immediately on window change
                    if (pkg == UsageStatsRepository.PKG_INSTAGRAM || pkg == UsageStatsRepository.PKG_YOUTUBE) {
                        mainHandler.post { checkShortFormFeed(pkg, System.currentTimeMillis()) }
                    }
                }

                is PolicyDecision.HardBlock -> {
                    stopDoomscrollTicker()
                    RuntimeSessionState.lastOverlayLaunchMillis = System.currentTimeMillis()
                    logPauseEvent(pkg, PauseEventEntity.OUTCOME_BLOCKED_HARD)
                    launchBlockOverlay(
                        packageName = pkg,
                        appName = rule?.displayName ?: app.usageStatsRepository.getAppLabel(pkg),
                        decision = decision
                    )
                }

                is PolicyDecision.FastAwarenessPause -> {
                    stopDoomscrollTicker()
                    RuntimeSessionState.lastOverlayLaunchMillis = System.currentTimeMillis()
                    launchFastAwarenessPause(decision)
                }
            }
        }
    }

    private fun checkShortFormFeed(pkg: String, now: Long) {
        if (now - RuntimeSessionState.lastShortFormBackMillis < 1_600L) return
        val settings = cachedSettings
        val root = rootInActiveWindow ?: return
        val detected = ShortsDetector.detect(
            packageName = pkg,
            root = root,
            reelsEnabled = settings.reelsBlockerEnabled,
            shortsEnabled = settings.shortsBlockerEnabled
        )
        if (detected != DetectedShortForm.NONE) {
            RuntimeSessionState.lastShortFormBackMillis = now
            performGlobalAction(GLOBAL_ACTION_BACK)
            val label = if (detected == DetectedShortForm.INSTAGRAM_REELS) "Reels" else "Shorts"
            mainHandler.post {
                Toast.makeText(
                    applicationContext,
                    "$label blocked — stay present",
                    Toast.LENGTH_SHORT
                ).show()
            }
            serviceScope.launch {
                logPauseEvent(pkg, PauseEventEntity.OUTCOME_BLOCKED_SHORTS)
            }
        }
    }

    private fun ensureDoomscrollTicker(rule: MonitoredAppEntity) {
        if (continuousPkg == rule.packageName && doomscrollTickerJob?.isActive == true) {
            return
        }
        stopDoomscrollTicker()
        continuousPkg = rule.packageName
        continuousStartMillis = System.currentTimeMillis()

        doomscrollTickerJob = serviceScope.launch {
            while (isActive) {
                delay(20_000L)
                val fg = RuntimeSessionState.currentForegroundPackage
                if (fg != rule.packageName) {
                    continuousPkg = null
                    continuousStartMillis = 0L
                    break
                }
                val latestRule = cachedApps[rule.packageName] ?: break
                if (latestRule.doomscrollNudgeMinutes <= 0) break

                val elapsedMins = ((System.currentTimeMillis() - continuousStartMillis) / 60_000L).toInt()
                if (elapsedMins >= latestRule.doomscrollNudgeMinutes &&
                    !RuntimeSessionState.isDoomscrollSnoozed(rule.packageName)
                ) {
                    RuntimeSessionState.lastOverlayLaunchMillis = System.currentTimeMillis()
                    launchDoomscrollNudge(latestRule, elapsedMins)
                    // Wait until user acts
                    break
                }
            }
        }
    }

    private fun stopDoomscrollTicker() {
        doomscrollTickerJob?.cancel()
        doomscrollTickerJob = null
    }

    private fun launchFastAwarenessPause(decision: PolicyDecision.FastAwarenessPause) {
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
            putExtra(OverlayIntentContract.EXTRA_TODAY_USED_MINUTES, decision.todayUsedMinutes)
            putExtra(OverlayIntentContract.EXTRA_PAUSE_SECONDS, settings.pauseDurationSeconds)
            putExtra(OverlayIntentContract.EXTRA_PAUSE_CYCLES, settings.pauseBreathCycles)
            putExtra(OverlayIntentContract.EXTRA_PAUSE_CYCLE_SECONDS, settings.pauseCycleSeconds)
            putExtra(OverlayIntentContract.EXTRA_PAUSE_COOLDOWN_SECONDS, settings.pauseCooldownSeconds)
        }
        startActivity(intent)
    }

    private fun launchBlockOverlay(
        packageName: String,
        appName: String,
        decision: PolicyDecision.HardBlock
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
            putExtra(OverlayIntentContract.EXTRA_BLOCK_REASON, decision.reason.name)
            putExtra(OverlayIntentContract.EXTRA_BLOCK_TITLE, decision.title)
            putExtra(OverlayIntentContract.EXTRA_BLOCK_SUBTITLE, decision.subtitle)
            putExtra(OverlayIntentContract.EXTRA_STRICT_MODE, decision.strictMode)
            putExtra(OverlayIntentContract.EXTRA_ENDS_AT_MILLIS, decision.endsAtMillis ?: -1L)
            putExtra(OverlayIntentContract.EXTRA_NORMAL_DELAY_SECONDS, settings.normalUnlockDelaySeconds)
            putExtra(OverlayIntentContract.EXTRA_FOCUS_SESSION_ID, decision.focusSessionId ?: -1L)
        }
        startActivity(intent)
    }

    private fun launchDoomscrollNudge(rule: MonitoredAppEntity, continuousMinutes: Int) {
        val intent = Intent(this, BlockOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
            putExtra(OverlayIntentContract.EXTRA_PACKAGE_NAME, rule.packageName)
            putExtra(OverlayIntentContract.EXTRA_APP_NAME, rule.displayName)
            putExtra(OverlayIntentContract.EXTRA_BLOCK_REASON, BlockReason.DOOMSCROLL_NUDGE.name)
            putExtra(OverlayIntentContract.EXTRA_BLOCK_TITLE, "Take a Breath")
            putExtra(
                OverlayIntentContract.EXTRA_BLOCK_SUBTITLE,
                "You've been scrolling ${rule.displayName} for $continuousMinutes minutes continuously."
            )
            putExtra(OverlayIntentContract.EXTRA_STRICT_MODE, false)
            putExtra(OverlayIntentContract.EXTRA_CONTINUOUS_MINUTES, continuousMinutes)
        }
        startActivity(intent)
    }

    private suspend fun checkFocusSessionCompletion() {
        val active = app.database.focusSessionDao().getActiveSession() ?: return
        val now = System.currentTimeMillis()
        if (now >= active.plannedEndTimeMillis) {
            app.database.focusSessionDao().update(
                active.copy(
                    status = FocusSessionEntity.STATUS_COMPLETED,
                    actualEndTimeMillis = active.plannedEndTimeMillis
                )
            )
            runCatching { BePresentWidget.refreshAll(applicationContext) }
        }
    }

    private suspend fun logPauseEvent(pkg: String, outcome: String) {
        val dateKey = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        app.database.pauseEventDao().insert(
            PauseEventEntity(
                dateKey = dateKey,
                packageName = pkg,
                outcome = outcome,
                timestampMillis = System.currentTimeMillis()
            )
        )
    }

    private fun resolveLaunchers(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.queryIntentActivities(intent, 0)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()
    }

    private fun isSettingsOrInstaller(pkg: String): Boolean =
        pkg == "com.android.settings" ||
            pkg == "com.samsung.android.settings" ||
            pkg == "com.google.android.packageinstaller" ||
            pkg == "com.android.packageinstaller" ||
            pkg == "com.samsung.android.packageinstaller" ||
            pkg == "com.samsung.android.lool"
}
