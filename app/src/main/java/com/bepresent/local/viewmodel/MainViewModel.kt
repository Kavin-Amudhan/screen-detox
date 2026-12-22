package com.bepresent.local.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.drawable.Drawable
import android.os.PowerManager
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bepresent.local.BePresentApp
import com.bepresent.local.data.db.DailySnapshotEntity
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.data.db.PauseEventEntity
import com.bepresent.local.data.prefs.ThemeMode
import com.bepresent.local.data.prefs.UserSettings
import com.bepresent.local.data.usage.DailyUsageSummary
import com.bepresent.local.data.usage.HistoricalDayPoint
import com.bepresent.local.data.usage.InstalledAppInfo
import com.bepresent.local.engine.BankingSafetyFilter
import com.bepresent.local.engine.PresentScoreBreakdown
import com.bepresent.local.engine.PresentScoreCalculator
import com.bepresent.local.engine.RuntimeSessionState
import com.bepresent.local.service.AppGuardService
import com.bepresent.local.widget.BePresentWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Convenience live model joining a guarded app rule with today's live usage,
 * open count, resolved Android app icon, and active temporary-access state.
 */
data class GuardedAppLiveStatus(
    val entity: MonitoredAppEntity,
    val usedMinutes: Int,
    val openCount: Int,
    val icon: Drawable? = null,
    val hasActiveTempAccess: Boolean = false,
    val tempAccessExpiryMillis: Long? = null
) {
    val isTimeLimitReached: Boolean
        get() = entity.dailyTimeLimitMinutes > 0 && usedMinutes >= entity.dailyTimeLimitMinutes

    val isOpenLimitReached: Boolean
        get() = entity.dailyOpenLimit > 0 && openCount >= entity.dailyOpenLimit

    val isLimitReached: Boolean
        get() = isTimeLimitReached || isOpenLimitReached
}

data class MainUiState(
    val isLoading: Boolean = true,
    val settings: UserSettings = UserSettings(),
    val monitoredApps: List<MonitoredAppEntity> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val todayUsage: DailyUsageSummary? = null,
    val perAppLiveLimits: List<GuardedAppLiveStatus> = emptyList(),
    val scoreBreakdown: PresentScoreBreakdown = PresentScoreCalculator.calculate(0, 0, 150, 240, 0, 0),
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val todayPickups: Int = 0,
    val todayStayPresentCount: Int = 0,
    val history7d: List<HistoricalDayPoint> = emptyList(),
    val history30d: List<HistoricalDayPoint> = emptyList(),
    val hasUsageAccess: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val isGuardRunning: Boolean = false,
    val isBatteryOptimizationIgnored: Boolean = false,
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

    @Volatile
    private var cachedPersistedContinuesByPkg: Map<String, Int> = emptyMap()

    private var refreshJob: Job? = null

    init {
        observeReactiveSources()
        refreshAll()
    }

    private fun observeReactiveSources() {
        viewModelScope.launch {
            app.prefs.settingsFlow.collectLatest { settings ->
                _uiState.update { current ->
                    recomputeDerivedMetrics(current.copy(settings = settings))
                }
            }
        }

        viewModelScope.launch {
            app.database.monitoredAppDao().observeAll().collectLatest { apps ->
                val safeApps = apps.filterNot {
                    BankingSafetyFilter.isProtectedApp(it.packageName, it.displayName)
                }
                val previousDistracting = _uiState.value.monitoredApps
                    .filter { it.isDistracting }
                    .map { it.packageName }
                    .toSet()
                val nextDistracting = safeApps
                    .filter { it.isDistracting }
                    .map { it.packageName }
                    .toSet()

                _uiState.update { current ->
                    recomputeDerivedMetrics(current.copy(monitoredApps = safeApps))
                }

                if (previousDistracting != nextDistracting && !_uiState.value.isLoading) {
                    refreshUsageAndHistoryAsync(nextDistracting)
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
            todayDateKeyFlow
                .flatMapLatest { dateKey ->
                    app.database.pauseEventDao()
                        .observeEventsForDateByOutcome(dateKey, PauseEventEntity.OUTCOME_CONTINUE)
                }
                .collectLatest { continueEvents ->
                    cachedPersistedContinuesByPkg = continueEvents
                        .groupingBy { it.packageName }
                        .eachCount()
                    _uiState.update { recomputeDerivedMetrics(it) }
                }
        }

        viewModelScope.launch {
            RuntimeSessionState.isGuardRunning.collectLatest { running ->
                _uiState.update { it.copy(isGuardRunning = running) }
            }
        }
    }

    fun refreshPermissionsAndEnsureGuard() {
        val hasUsage = app.usageStatsRepository.hasUsageStatsPermission()
        val hasOverlay = Settings.canDrawOverlays(app)
        val powerManager = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIgnored = powerManager?.isIgnoringBatteryOptimizations(app.packageName) ?: false

        if (hasUsage && hasOverlay && !RuntimeSessionState.isGuardRunning.value) {
            AppGuardService.start(app)
        }

        _uiState.update {
            it.copy(
                hasUsageAccess = hasUsage,
                hasOverlayPermission = hasOverlay,
                isGuardRunning = RuntimeSessionState.isGuardRunning.value,
                isBatteryOptimizationIgnored = batteryIgnored
            )
        }
    }

    fun refreshAll() {
        todayDateKeyFlow.value = app.usageStatsRepository.todayDateKey()
        refreshPermissionsAndEnsureGuard()

        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            withContext(Dispatchers.IO) {
                app.ensureDefaultGuardedAppsSeeded()
            }

            val installed = withContext(Dispatchers.IO) {
                app.usageStatsRepository.getInstalledLaunchableApps()
            }
            val monitored = withContext(Dispatchers.IO) {
                val launchers = app.usageStatsRepository.getLauncherPackages()
                app.database.monitoredAppDao().getAll().filterNot {
                    BankingSafetyFilter.isProtectedApp(it.packageName, it.displayName, launchers)
                }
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
            val snapshots = withContext(Dispatchers.IO) {
                app.database.dailySnapshotDao().getAllDesc()
            }
            val todayKey = app.usageStatsRepository.todayDateKey()
            val continuesMap = withContext(Dispatchers.IO) {
                app.database.pauseEventDao()
                    .getEventsForDateByOutcome(todayKey, PauseEventEntity.OUTCOME_CONTINUE)
                    .groupingBy { it.packageName }
                    .eachCount()
            }

            cachedRawOsHistory30 = osHistory30
            cachedSnapshots = snapshots
            cachedPersistedContinuesByPkg = continuesMap

            _uiState.update { current ->
                val next = current.copy(
                    isLoading = false,
                    installedApps = installed,
                    monitoredApps = monitored,
                    todayUsage = todayUsage
                )
                recomputeDerivedMetrics(next)
            }

            if (_uiState.value.hasUsageAccess) {
                persistTodaySnapshot(_uiState.value)
            }
            refreshWidgetAsync()
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                app.ensureDefaultGuardedAppsSeeded()
                app.prefs.update { it.copy(onboardingCompleted = true) }
            }
            refreshAll()
        }
    }

    fun upsertMonitoredApp(app: MonitoredAppEntity) {
        viewModelScope.launch {
            val launchers = withContext(Dispatchers.IO) {
                this@MainViewModel.app.usageStatsRepository.getLauncherPackages()
            }
            if (BankingSafetyFilter.isProtectedApp(app.packageName, app.displayName, launchers)) {
                _uiState.update {
                    it.copy(statusMessage = "Banking, payment, and essential apps are always protected.")
                }
                return@launch
            }
            withContext(Dispatchers.IO) {
                this@MainViewModel.app.database.monitoredAppDao().upsert(app)
            }
            RuntimeSessionState.clearApprovedSession(app.packageName)
            refreshWidgetAsync()
        }
    }

    fun removeMonitoredApp(packageName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            app.database.monitoredAppDao().deleteByPackage(packageName)
            RuntimeSessionState.clearApprovedSession(packageName)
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

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch(Dispatchers.IO) {
            app.prefs.update { it.copy(themeMode = mode.name) }
        }
    }

    fun updatePauseBreathing(cycles: Int, cycleSeconds: Int) {
        val safeCycles = cycles.coerceAtLeast(1)
        val safeCycleSeconds = cycleSeconds.coerceAtLeast(2)
        val safeTotalSeconds = (safeCycles.toLong() * safeCycleSeconds.toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        viewModelScope.launch(Dispatchers.IO) {
            app.prefs.update {
                it.copy(
                    pauseBreathCycles = safeCycles,
                    pauseCycleSeconds = safeCycleSeconds,
                    pauseDurationSeconds = safeTotalSeconds
                )
            }
            RuntimeSessionState.clearAllApprovedSessions()
        }
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        app.backupManager.exportToJson()
    }

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                app.backupManager.importFromJson(rawJson).also {
                    if (it.isSuccess) {
                        app.ensureDefaultGuardedAppsSeeded()
                    }
                }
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
            focusMinutesCompleted = 0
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
        val liveLimits = buildGuardedAppLiveStatuses(
            monitored = state.monitoredApps,
            installed = state.installedApps,
            todayUsage = state.todayUsage
        )

        return state.copy(
            perAppLiveLimits = liveLimits,
            scoreBreakdown = breakdown,
            currentStreak = currentStreak,
            bestStreak = bestStreak,
            history7d = merged7,
            history30d = merged30
        )
    }

    private fun buildGuardedAppLiveStatuses(
        monitored: List<MonitoredAppEntity>,
        installed: List<InstalledAppInfo>,
        todayUsage: DailyUsageSummary?
    ): List<GuardedAppLiveStatus> {
        val iconsByPkg = installed.associate { it.packageName to it.icon }
        val todayKey = app.usageStatsRepository.todayDateKey()
        val now = System.currentTimeMillis()

        return monitored.map { entity ->
            val stat = todayUsage?.usageFor(entity.packageName)
            val usedMinutes = stat?.totalMinutes ?: 0
            val localOpens = RuntimeSessionState.getLocalOpenCount(entity.packageName, todayKey)
            val persistedContinues = cachedPersistedContinuesByPkg[entity.packageName] ?: 0
            val confirmedOpens = maxOf(persistedContinues, localOpens)
            val tempExpiry = RuntimeSessionState.tempAccessExpiryMillis(entity.packageName)

            GuardedAppLiveStatus(
                entity = entity,
                usedMinutes = usedMinutes,
                openCount = confirmedOpens,
                icon = iconsByPkg[entity.packageName],
                hasActiveTempAccess = tempExpiry != null && now < tempExpiry,
                tempAccessExpiryMillis = tempExpiry
            )
        }.sortedWith(
            compareByDescending<GuardedAppLiveStatus> { it.isLimitReached }
                .thenByDescending { it.usedMinutes }
                .thenBy { it.entity.displayName.lowercase() }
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
            focusMinutesCompleted = 0,
            estimatedMinutesSaved = state.scoreBreakdown.estimatedMinutesSaved
        )
        runCatching { app.database.dailySnapshotDao().upsert(snap) }
    }

    private fun refreshWidgetAsync() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { BePresentWidget.refreshAll(app) }
        }
    }
}
