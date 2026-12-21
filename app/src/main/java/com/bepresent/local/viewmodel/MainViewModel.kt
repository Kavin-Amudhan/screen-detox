package com.bepresent.local.viewmodel

import android.Manifest
import android.app.Application
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bepresent.local.BePresentApp
import com.bepresent.local.data.db.DailySnapshotEntity
import com.bepresent.local.data.db.FocusSessionEntity
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.data.db.PauseEventEntity
import com.bepresent.local.data.db.ScheduleEntity
import com.bepresent.local.data.prefs.ThemeMode
import com.bepresent.local.data.prefs.UserSettings
import com.bepresent.local.data.usage.DailyUsageSummary
import com.bepresent.local.data.usage.HistoricalDayPoint
import com.bepresent.local.data.usage.InstalledAppInfo
import com.bepresent.local.data.usage.UsageStatsRepository
import com.bepresent.local.engine.PresentScoreBreakdown
import com.bepresent.local.engine.PresentScoreCalculator
import com.bepresent.local.engine.RuntimeSessionState
import com.bepresent.local.service.DetoxAccessibilityService
import com.bepresent.local.service.StrictDeviceAdminReceiver
import com.bepresent.local.widget.BePresentWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class MainUiState(
    val isLoading: Boolean = true,
    val settings: UserSettings = UserSettings(),
    val monitoredApps: List<MonitoredAppEntity> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val schedules: List<ScheduleEntity> = emptyList(),
    val activeFocusSession: FocusSessionEntity? = null,
    val todayUsage: DailyUsageSummary? = null,
    val scoreBreakdown: PresentScoreBreakdown = PresentScoreCalculator.calculate(0, 0, 150, 240, 0, 0),
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val todayPickups: Int = 0,
    val todayStayPresentCount: Int = 0,
    val todayFocusMinutes: Int = 0,
    val history7d: List<HistoricalDayPoint> = emptyList(),
    val history30d: List<HistoricalDayPoint> = emptyList(),
    val mihonApp: MonitoredAppEntity? = null,
    val mihonInstalledInfo: InstalledAppInfo? = null,
    val hasUsageAccess: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val isBatteryOptimizationIgnored: Boolean = false,
    val isDeviceAdminActive: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val statusMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app: BePresentApp
        get() = getApplication<BePresentApp>()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val todayDateKeyFlow = MutableStateFlow(app.usageStatsRepository.todayDateKey())

    @Volatile
    private var cachedSnapshots: List<DailySnapshotEntity> = emptyList()

    @Volatile
    private var cachedRawOsHistory30: List<HistoricalDayPoint> = emptyList()

    private var refreshJob: Job? = null

    init {
        observeReactiveSources()
        refreshAll()
    }

    private fun observeReactiveSources() {
        viewModelScope.launch {
            app.prefs.settingsFlow.collectLatest { settings ->
                _uiState.update { current ->
                    val updated = current.copy(
                        settings = settings,
                        mihonApp = resolveMihonEntity(
                            monitoredApps = current.monitoredApps,
                            mihonInstalled = current.mihonInstalledInfo,
                            detectedPackage = settings.mihonDetectedPackage
                        )
                    )
                    recomputeDerivedMetrics(updated)
                }
            }
        }

        viewModelScope.launch {
            app.database.monitoredAppDao().observeAll().collectLatest { apps ->
                val previousDistracting = _uiState.value.monitoredApps
                    .filter { it.isDistracting }
                    .map { it.packageName }
                    .toSet()
                val nextDistracting = apps
                    .filter { it.isDistracting }
                    .map { it.packageName }
                    .toSet()

                _uiState.update { current ->
                    val updated = current.copy(
                        monitoredApps = apps,
                        mihonApp = resolveMihonEntity(
                            monitoredApps = apps,
                            mihonInstalled = current.mihonInstalledInfo,
                            detectedPackage = current.settings.mihonDetectedPackage
                        )
                    )
                    recomputeDerivedMetrics(updated)
                }

                if (previousDistracting != nextDistracting && !_uiState.value.isLoading) {
                    refreshUsageAndHistoryAsync(nextDistracting)
                }
            }
        }

        viewModelScope.launch {
            app.database.scheduleDao().observeAll().collectLatest { schedules ->
                _uiState.update { it.copy(schedules = schedules) }
            }
        }

        viewModelScope.launch {
            app.database.focusSessionDao().observeActiveSession().collectLatest { session ->
                if (session == null) {
                    _uiState.update { it.copy(activeFocusSession = null) }
                    refreshFocusMinutesToday()
                    return@collectLatest
                }

                val now = System.currentTimeMillis()
                if (session.status == FocusSessionEntity.STATUS_ACTIVE &&
                    now >= session.plannedEndTimeMillis
                ) {
                    completeFocusSession(session)
                } else {
                    _uiState.update { it.copy(activeFocusSession = session) }
                    refreshFocusMinutesToday()
                    if (session.status == FocusSessionEntity.STATUS_ACTIVE) {
                        val remainingMs = (session.plannedEndTimeMillis - now).coerceAtLeast(0L)
                        delay(remainingMs + 250L)
                        val latest = withContext(Dispatchers.IO) {
                            app.database.focusSessionDao().getActiveSession()
                        }
                        if (latest != null &&
                            latest.id == session.id &&
                            latest.status == FocusSessionEntity.STATUS_ACTIVE &&
                            System.currentTimeMillis() >= latest.plannedEndTimeMillis
                        ) {
                            completeFocusSession(latest)
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            app.database.dailySnapshotDao().observeRecent(365).collectLatest { snapshots ->
                cachedSnapshots = snapshots
                _uiState.update { recomputeDerivedMetrics(it) }
            }
        }

        viewModelScope.launch {
            todayDateKeyFlow
                .flatMapLatest { dateKey -> app.database.unlockEventDao().observeCountForDate(dateKey) }
                .collectLatest { pickups ->
                    _uiState.update { it.copy(todayPickups = pickups) }
                }
        }

        viewModelScope.launch {
            todayDateKeyFlow
                .flatMapLatest { dateKey ->
                    app.database.pauseEventDao()
                        .observeCountByOutcome(dateKey, PauseEventEntity.OUTCOME_STAY_PRESENT)
                }
                .collectLatest { stays ->
                    _uiState.update { current ->
                        recomputeDerivedMetrics(current.copy(todayStayPresentCount = stays))
                    }
                }
        }

        viewModelScope.launch {
            RuntimeSessionState.isAccessibilityRunning.collectLatest { running ->
                val enabled = running || isAccessibilityServiceEnabledInSettings()
                _uiState.update { it.copy(isAccessibilityEnabled = enabled) }
            }
        }
    }

    fun refreshPermissions() {
        val hasUsage = app.usageStatsRepository.hasUsageStatsPermission()
        val hasOverlay = Settings.canDrawOverlays(app)
        val isAccessibility = RuntimeSessionState.isAccessibilityRunning.value ||
            isAccessibilityServiceEnabledInSettings()

        val powerManager = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIgnored = powerManager?.isIgnoringBatteryOptimizations(app.packageName) ?: false

        val dpm = app.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val adminActive = dpm?.isAdminActive(StrictDeviceAdminReceiver.componentName(app)) ?: false

        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                app,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        _uiState.update {
            it.copy(
                hasUsageAccess = hasUsage,
                hasOverlayPermission = hasOverlay,
                isAccessibilityEnabled = isAccessibility,
                isBatteryOptimizationIgnored = batteryIgnored,
                isDeviceAdminActive = adminActive,
                hasNotificationPermission = notifGranted
            )
        }
    }

    fun refreshAll() {
        todayDateKeyFlow.value = app.usageStatsRepository.todayDateKey()
        refreshPermissions()

        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val installed = withContext(Dispatchers.IO) {
                app.usageStatsRepository.getInstalledLaunchableApps()
            }
            val detectedMihon = installed.firstOrNull {
                it.isMihon || UsageStatsRepository.isMihonPackage(it.packageName, it.displayName)
            }
            if (detectedMihon != null && _uiState.value.settings.mihonDetectedPackage != detectedMihon.packageName) {
                withContext(Dispatchers.IO) {
                    app.prefs.update { it.copy(mihonDetectedPackage = detectedMihon.packageName) }
                }
            }

            val monitored = withContext(Dispatchers.IO) {
                app.database.monitoredAppDao().getAll()
            }
            val distractingPkgs = monitored
                .filter { it.isDistracting }
                .map { it.packageName }
                .toSet()

            val todayUsage = withContext(Dispatchers.IO) {
                app.usageStatsRepository.getDailyUsageSummary(LocalDate.now(), distractingPkgs)
            }
            val osHistory30 = withContext(Dispatchers.IO) {
                app.usageStatsRepository.getMultiDayHistory(30, distractingPkgs)
            }
            val focusMins = loadTodayCompletedFocusMinutes()
            val snapshots = withContext(Dispatchers.IO) {
                app.database.dailySnapshotDao().getAllDesc()
            }

            cachedRawOsHistory30 = osHistory30
            cachedSnapshots = snapshots

            _uiState.update { current ->
                val next = current.copy(
                    isLoading = false,
                    installedApps = installed,
                    monitoredApps = monitored,
                    todayUsage = todayUsage,
                    todayFocusMinutes = focusMins,
                    mihonInstalledInfo = detectedMihon,
                    mihonApp = resolveMihonEntity(
                        monitoredApps = monitored,
                        mihonInstalled = detectedMihon,
                        detectedPackage = detectedMihon?.packageName ?: current.settings.mihonDetectedPackage
                    )
                )
                recomputeDerivedMetrics(next)
            }

            // Persist a live snapshot for today once usage access is granted
            if (_uiState.value.hasUsageAccess) {
                persistTodaySnapshot(_uiState.value)
            }
            refreshWidgetAsync()
        }
    }

    fun completeOnboarding(dailyGoalMinutes: Int, selectedStarterPackages: Set<String>) {
        viewModelScope.launch {
            val safeGoal = dailyGoalMinutes.coerceIn(30, 600)
            withContext(Dispatchers.IO) {
                app.prefs.update {
                    it.copy(
                        onboardingCompleted = true,
                        dailyGoalMinutes = safeGoal
                    )
                }

                val installedByPkg = _uiState.value.installedApps.associateBy { it.packageName }
                for (pkg in selectedStarterPackages) {
                    if (pkg.isBlank()) continue
                    val existing = app.database.monitoredAppDao().getByPackage(pkg)
                    if (existing == null) {
                        val displayName = installedByPkg[pkg]?.displayName
                            ?: app.usageStatsRepository.getAppLabel(pkg)
                        app.database.monitoredAppDao().upsert(
                            MonitoredAppEntity(
                                packageName = pkg,
                                displayName = displayName,
                                quickBlocked = false,
                                isDistracting = true,
                                mindfulPauseEnabled = true,
                                dailyTimeLimitMinutes = 0,
                                dailyOpenLimit = 0,
                                doomscrollNudgeMinutes = 15,
                                alwaysExempt = false
                            )
                        )
                    }
                }
            }
            refreshAll()
        }
    }

    fun startFocusSession(
        label: String,
        durationMinutes: Int,
        strictMode: Boolean,
        targetPackages: Set<String> = emptySet()
    ) {
        viewModelScope.launch {
            val safeDuration = durationMinutes.coerceIn(1, 720)
            val now = System.currentTimeMillis()
            val blockedByStrict = withContext(Dispatchers.IO) {
                val existing = app.database.focusSessionDao().getActiveSession()
                if (existing != null && existing.status == FocusSessionEntity.STATUS_ACTIVE) {
                    if (existing.strictMode && now < existing.plannedEndTimeMillis) {
                        return@withContext true
                    }
                    val endStatus = if (now >= existing.plannedEndTimeMillis) {
                        FocusSessionEntity.STATUS_COMPLETED
                    } else {
                        FocusSessionEntity.STATUS_CANCELLED_NORMAL
                    }
                    app.database.focusSessionDao().update(
                        existing.copy(
                            status = endStatus,
                            actualEndTimeMillis = now
                        )
                    )
                }

                RuntimeSessionState.clearAllUnlocks()

                val cleanLabel = label.trim().ifBlank {
                    if (strictMode) "Strict Focus" else "Focus Session"
                }
                val newSession = FocusSessionEntity(
                    label = cleanLabel,
                    startTimeMillis = now,
                    plannedEndTimeMillis = now + safeDuration * 60_000L,
                    strictMode = strictMode,
                    status = FocusSessionEntity.STATUS_ACTIVE,
                    targetPackagesCsv = targetPackages
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .joinToString(",")
                )
                app.database.focusSessionDao().insert(newSession)
                false
            }

            if (blockedByStrict) {
                _uiState.update {
                    it.copy(statusMessage = "A Strict Focus session is already locked until it ends.")
                }
            } else {
                val msg = if (strictMode) {
                    "Strict Focus locked for ${formatDurationBrief(safeDuration)}"
                } else {
                    "Focus Session started for ${formatDurationBrief(safeDuration)}"
                }
                _uiState.update { it.copy(statusMessage = msg) }
                refreshWidgetAsync()
            }
        }
    }

    fun cancelNormalFocusSession() {
        viewModelScope.launch {
            val resultMsg = withContext(Dispatchers.IO) {
                val active = app.database.focusSessionDao().getActiveSession() ?: return@withContext null
                val now = System.currentTimeMillis()
                if (active.strictMode && now < active.plannedEndTimeMillis) {
                    return@withContext "Strict Focus cannot be cancelled early."
                }
                app.database.focusSessionDao().update(
                    active.copy(
                        status = FocusSessionEntity.STATUS_CANCELLED_NORMAL,
                        actualEndTimeMillis = now
                    )
                )
                "Focus session ended."
            }
            if (resultMsg != null) {
                _uiState.update { it.copy(statusMessage = resultMsg) }
                refreshWidgetAsync()
            }
        }
    }

    fun toggleMihonQuickBlock(enabled: Boolean) {
        viewModelScope.launch {
            val message = withContext(Dispatchers.IO) {
                val state = _uiState.value
                val existing = state.mihonApp
                val installedInfo = state.mihonInstalledInfo ?: app.usageStatsRepository.detectMihonApp()

                when {
                    existing != null -> {
                        app.database.monitoredAppDao().upsert(
                            existing.copy(quickBlocked = enabled, isDistracting = true)
                        )
                        if (enabled) {
                            "${existing.displayName} Quick Block enabled"
                        } else {
                            "${existing.displayName} Quick Block turned off"
                        }
                    }

                    installedInfo != null -> {
                        app.prefs.update { it.copy(mihonDetectedPackage = installedInfo.packageName) }
                        app.database.monitoredAppDao().upsert(
                            MonitoredAppEntity(
                                packageName = installedInfo.packageName,
                                displayName = installedInfo.displayName,
                                quickBlocked = enabled,
                                isDistracting = true,
                                mindfulPauseEnabled = true,
                                doomscrollNudgeMinutes = 15
                            )
                        )
                        _uiState.update { it.copy(mihonInstalledInfo = installedInfo) }
                        if (enabled) {
                            "${installedInfo.displayName} Quick Block enabled"
                        } else {
                            "${installedInfo.displayName} Quick Block turned off"
                        }
                    }

                    state.settings.mihonDetectedPackage.isNotBlank() -> {
                        val pkg = state.settings.mihonDetectedPackage
                        app.database.monitoredAppDao().upsert(
                            MonitoredAppEntity(
                                packageName = pkg,
                                displayName = app.usageStatsRepository.getAppLabel(pkg),
                                quickBlocked = enabled,
                                isDistracting = true,
                                mindfulPauseEnabled = true,
                                doomscrollNudgeMinutes = 15
                            )
                        )
                        if (enabled) "Mihon Quick Block enabled" else "Mihon Quick Block turned off"
                    }

                    else -> "Mihon not detected yet — use + Add App to pick your reader app."
                }
            }
            _uiState.update { it.copy(statusMessage = message) }
            refreshWidgetAsync()
        }
    }

    fun toggleReelsBlocker(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            app.prefs.update { it.copy(reelsBlockerEnabled = enabled) }
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "Instagram Reels blocker active"
                    } else {
                        "Instagram Reels blocker paused"
                    }
                )
            }
        }
    }

    fun toggleShortsBlocker(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            app.prefs.update { it.copy(shortsBlockerEnabled = enabled) }
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "YouTube Shorts blocker active"
                    } else {
                        "YouTube Shorts blocker paused"
                    }
                )
            }
        }
    }

    fun upsertMonitoredApp(app: MonitoredAppEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            this@MainViewModel.app.database.monitoredAppDao().upsert(app)
            if (UsageStatsRepository.isMihonPackage(app.packageName, app.displayName)) {
                this@MainViewModel.app.prefs.update { it.copy(mihonDetectedPackage = app.packageName) }
            }
            refreshWidgetAsync()
        }
    }

    fun removeMonitoredApp(packageName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            app.database.monitoredAppDao().deleteByPackage(packageName)
            refreshWidgetAsync()
        }
    }

    fun upsertSchedule(schedule: ScheduleEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            app.database.scheduleDao().upsert(schedule)
            refreshWidgetAsync()
        }
    }

    fun toggleSchedule(schedule: ScheduleEntity, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            app.database.scheduleDao().update(schedule.copy(enabled = enabled))
            refreshWidgetAsync()
        }
    }

    fun deleteSchedule(schedule: ScheduleEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            app.database.scheduleDao().delete(schedule)
            refreshWidgetAsync()
        }
    }

    fun updateDailyGoal(minutes: Int) {
        val safe = minutes.coerceIn(30, 600)
        viewModelScope.launch(Dispatchers.IO) {
            app.prefs.update { it.copy(dailyGoalMinutes = safe) }
            refreshWidgetAsync()
        }
    }

    fun updateBaselineMinutes(minutes: Int) {
        val safe = minutes.coerceIn(60, 960)
        viewModelScope.launch(Dispatchers.IO) {
            app.prefs.update { it.copy(baselineDailyMinutes = safe) }
            refreshWidgetAsync()
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch(Dispatchers.IO) {
            app.prefs.update { it.copy(themeMode = mode.name) }
        }
    }

    fun updateEveningRecap(enabled: Boolean, hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        viewModelScope.launch(Dispatchers.IO) {
            app.prefs.update {
                it.copy(
                    eveningRecapEnabled = enabled,
                    eveningRecapHour = safeHour,
                    eveningRecapMinute = safeMinute
                )
            }
            if (enabled) {
                app.scheduleEveningRecap(safeHour, safeMinute)
            } else {
                app.cancelEveningRecap()
            }
        }
    }

    fun updateNormalUnlockDelay(seconds: Int) {
        val safe = seconds.coerceIn(5, 120)
        viewModelScope.launch(Dispatchers.IO) {
            app.prefs.update { it.copy(normalUnlockDelaySeconds = safe) }
        }
    }

    fun updatePauseDuration(seconds: Int) {
        val safe = seconds.coerceIn(3, 300)
        viewModelScope.launch(Dispatchers.IO) {
            app.prefs.update { it.copy(pauseDurationSeconds = safe) }
        }
    }

    fun updatePauseBreathing(cycles: Int, cycleSeconds: Int) {
        val safeCycles = cycles.coerceIn(1, 20)
        val safeCycleSeconds = cycleSeconds.coerceIn(4, 16)
        viewModelScope.launch(Dispatchers.IO) {
            app.prefs.update {
                it.copy(
                    pauseBreathCycles = safeCycles,
                    pauseCycleSeconds = safeCycleSeconds,
                    pauseDurationSeconds = safeCycles * safeCycleSeconds
                )
            }
        }
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        app.backupManager.exportToJson()
    }

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                app.backupManager.importFromJson(rawJson)
            }
            result.onSuccess { restoredCount ->
                _uiState.update {
                    it.copy(statusMessage = "Backup restored ($restoredCount records)")
                }
                refreshAll()
                refreshWidgetAsync()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(statusMessage = "Backup import failed: ${err.message ?: "Invalid JSON"}")
                }
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun refreshUsageAndHistoryAsync(distractingPkgs: Set<String>) {
        viewModelScope.launch {
            val todayUsage = withContext(Dispatchers.IO) {
                app.usageStatsRepository.getDailyUsageSummary(LocalDate.now(), distractingPkgs)
            }
            val osHistory30 = withContext(Dispatchers.IO) {
                app.usageStatsRepository.getMultiDayHistory(30, distractingPkgs)
            }
            cachedRawOsHistory30 = osHistory30
            _uiState.update { current ->
                recomputeDerivedMetrics(current.copy(todayUsage = todayUsage))
            }
            if (_uiState.value.hasUsageAccess) {
                persistTodaySnapshot(_uiState.value)
            }
            refreshWidgetAsync()
        }
    }

    private suspend fun completeFocusSession(session: FocusSessionEntity) {
        withContext(Dispatchers.IO) {
            app.database.focusSessionDao().update(
                session.copy(
                    status = FocusSessionEntity.STATUS_COMPLETED,
                    actualEndTimeMillis = session.plannedEndTimeMillis
                )
            )
        }
        refreshFocusMinutesToday()
        refreshWidgetAsync()
    }

    private fun refreshFocusMinutesToday() {
        viewModelScope.launch {
            val focusMins = loadTodayCompletedFocusMinutes()
            _uiState.update { current ->
                recomputeDerivedMetrics(current.copy(todayFocusMinutes = focusMins))
            }
        }
    }

    private suspend fun loadTodayCompletedFocusMinutes(): Int = withContext(Dispatchers.IO) {
        val startOfDay = LocalDate.now()
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        app.database.focusSessionDao()
            .getSessionsSince(startOfDay)
            .filter { it.status == FocusSessionEntity.STATUS_COMPLETED }
            .sumOf {
                val end = it.actualEndTimeMillis ?: it.plannedEndTimeMillis
                ((end - it.startTimeMillis).coerceAtLeast(0L) / 60_000L).toInt()
            }
    }

    private fun recomputeDerivedMetrics(state: MainUiState): MainUiState {
        val totalMinutes = state.todayUsage?.totalMinutes ?: 0
        val distractingMinutes = state.todayUsage?.distractingMinutes ?: 0
        val goalMinutes = state.settings.dailyGoalMinutes
        val baselineMinutes = state.settings.baselineDailyMinutes

        val breakdown = PresentScoreCalculator.calculate(
            totalScreenMinutes = totalMinutes,
            distractingMinutes = distractingMinutes,
            dailyGoalMinutes = goalMinutes,
            baselineDailyMinutes = baselineMinutes,
            stayPresentCount = state.todayStayPresentCount,
            focusMinutesCompleted = state.todayFocusMinutes
        )

        val today = LocalDate.now()
        val todayGoalMet = totalMinutes <= goalMinutes
        val snapshots = cachedSnapshots

        val currentStreak = PresentScoreCalculator.computeCurrentStreak(
            snapshotsDesc = snapshots,
            todayDate = today,
            todayGoalCurrentlyMet = todayGoalMet
        )
        val bestStreak = PresentScoreCalculator.computeBestStreak(
            snapshotsDesc = snapshots,
            currentStreak = currentStreak
        )

        val merged30 = mergeHistoryPoints(
            days = 30,
            rawOsPoints = cachedRawOsHistory30,
            snapshots = snapshots,
            todayDate = today,
            todayUsage = state.todayUsage,
            todayScore = breakdown.totalScore,
            goalMinutes = goalMinutes
        )
        val merged7 = build7DayHistoryFrom30(merged30, today)

        return state.copy(
            scoreBreakdown = breakdown,
            currentStreak = currentStreak,
            bestStreak = bestStreak,
            history7d = merged7,
            history30d = merged30
        )
    }

    private fun mergeHistoryPoints(
        days: Int,
        rawOsPoints: List<HistoricalDayPoint>,
        snapshots: List<DailySnapshotEntity>,
        todayDate: LocalDate,
        todayUsage: DailyUsageSummary?,
        todayScore: Int,
        goalMinutes: Int
    ): List<HistoricalDayPoint> {
        val isoFormatter = DateTimeFormatter.ISO_LOCAL_DATE
        val short30Formatter = DateTimeFormatter.ofPattern("d/M")
        val todayKey = todayDate.format(isoFormatter)
        val osByDate = rawOsPoints.associateBy { it.dateKey }
        val snapByDate = snapshots.associateBy { it.dateKey }

        val merged = ArrayList<HistoricalDayPoint>(days)
        for (i in (days - 1) downTo 0) {
            val date = todayDate.minusDays(i.toLong())
            val key = date.format(isoFormatter)
            val label = date.format(short30Formatter)

            if (key == todayKey) {
                val total = todayUsage?.totalMinutes ?: (osByDate[key]?.totalMinutes ?: 0)
                val distracting = todayUsage?.distractingMinutes ?: (osByDate[key]?.distractingMinutes ?: 0)
                merged.add(
                    HistoricalDayPoint(
                        dateKey = key,
                        shortLabel = label,
                        totalMinutes = total,
                        distractingMinutes = distracting,
                        presentScore = todayScore,
                        goalMet = total <= goalMinutes
                    )
                )
            } else {
                val osPt = osByDate[key]
                val snap = snapByDate[key]

                val total = when {
                    osPt != null && osPt.totalMinutes > 0 && snap != null ->
                        maxOf(osPt.totalMinutes, snap.totalScreenTimeMinutes)
                    osPt != null && osPt.totalMinutes > 0 -> osPt.totalMinutes
                    snap != null -> snap.totalScreenTimeMinutes
                    else -> 0
                }
                val distracting = when {
                    osPt != null && osPt.totalMinutes > 0 && snap != null ->
                        maxOf(osPt.distractingMinutes, snap.distractingScreenTimeMinutes)
                    osPt != null && osPt.totalMinutes > 0 -> osPt.distractingMinutes
                    snap != null -> snap.distractingScreenTimeMinutes
                    else -> 0
                }
                val goalMet = if (snap != null && (osPt == null || osPt.totalMinutes == 0)) {
                    snap.goalMet
                } else {
                    total <= goalMinutes
                }
                merged.add(
                    HistoricalDayPoint(
                        dateKey = key,
                        shortLabel = label,
                        totalMinutes = total,
                        distractingMinutes = distracting,
                        presentScore = snap?.presentScore,
                        goalMet = goalMet
                    )
                )
            }
        }
        return merged
    }

    private fun build7DayHistoryFrom30(
        merged30: List<HistoricalDayPoint>,
        todayDate: LocalDate
    ): List<HistoricalDayPoint> {
        val isoFormatter = DateTimeFormatter.ISO_LOCAL_DATE
        val dayOfWeekFormatter = DateTimeFormatter.ofPattern("EEE")
        return merged30.takeLast(7).map { pt ->
            val parsedDate = runCatching { LocalDate.parse(pt.dateKey, isoFormatter) }.getOrNull()
            val shortLabel = parsedDate?.format(dayOfWeekFormatter) ?: pt.shortLabel
            pt.copy(shortLabel = shortLabel)
        }.ifEmpty {
            (6 downTo 0).map { offset ->
                val d = todayDate.minusDays(offset.toLong())
                HistoricalDayPoint(
                    dateKey = d.format(isoFormatter),
                    shortLabel = d.format(dayOfWeekFormatter),
                    totalMinutes = 0,
                    distractingMinutes = 0,
                    presentScore = null,
                    goalMet = true
                )
            }
        }
    }

    private suspend fun persistTodaySnapshot(state: MainUiState) = withContext(Dispatchers.IO) {
        val usage = state.todayUsage ?: return@withContext
        val todayKey = app.usageStatsRepository.todayDateKey()
        val snap = DailySnapshotEntity(
            dateKey = todayKey,
            totalScreenTimeMinutes = usage.totalMinutes,
            distractingScreenTimeMinutes = usage.distractingMinutes,
            goalMinutes = state.settings.dailyGoalMinutes,
            presentScore = state.scoreBreakdown.totalScore,
            goalMet = usage.totalMinutes <= state.settings.dailyGoalMinutes,
            pickupCount = state.todayPickups,
            stayPresentCount = state.todayStayPresentCount,
            focusMinutesCompleted = state.todayFocusMinutes,
            estimatedMinutesSaved = state.scoreBreakdown.estimatedMinutesSaved
        )
        runCatching { app.database.dailySnapshotDao().upsert(snap) }
    }

    private fun resolveMihonEntity(
        monitoredApps: List<MonitoredAppEntity>,
        mihonInstalled: InstalledAppInfo?,
        detectedPackage: String
    ): MonitoredAppEntity? {
        if (mihonInstalled != null) {
            monitoredApps.firstOrNull { it.packageName == mihonInstalled.packageName }?.let { return it }
        }
        if (detectedPackage.isNotBlank()) {
            monitoredApps.firstOrNull { it.packageName == detectedPackage }?.let { return it }
        }
        return monitoredApps.firstOrNull {
            UsageStatsRepository.isMihonPackage(it.packageName, it.displayName)
        }
    }

    private fun isAccessibilityServiceEnabledInSettings(): Boolean {
        val expected = ComponentName(app, DetoxAccessibilityService::class.java)
        val enabledServices = runCatching {
            Settings.Secure.getString(
                app.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
        }.getOrNull() ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val raw = splitter.next()
            val parsed = ComponentName.unflattenFromString(raw)
            if (parsed != null && parsed == expected) return true
            if (raw.equals(expected.flattenToString(), ignoreCase = true) ||
                raw.equals(expected.flattenToShortString(), ignoreCase = true)
            ) {
                return true
            }
        }
        return false
    }

    private fun refreshWidgetAsync() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { BePresentWidget.refreshAll(app) }
        }
    }

    private fun formatDurationBrief(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h <= 0 -> "${m}m"
            m == 0 -> "${h}h"
            else -> "${h}h ${m}m"
        }
    }
}
