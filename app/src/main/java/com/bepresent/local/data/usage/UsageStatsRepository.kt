package com.bepresent.local.data.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import com.bepresent.local.engine.BankingSafetyFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class UsageStatsRepository(private val context: Context) {

    private val usageStatsManager =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val packageManager = context.packageManager

    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun todayDateKey(): String = LocalDate.now().format(dateFormatter)

    fun dateKeyForOffset(daysAgo: Long): String = LocalDate.now().minusDays(daysAgo).format(dateFormatter)

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun getLauncherPackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val activities = runCatching {
            packageManager.queryIntentActivities(intent, 0)
        }.getOrDefault(emptyList())
        return activities.mapNotNull { it.activityInfo?.packageName }.toSet()
    }

    private fun isExcludedFromScreenTime(pkg: String, launchers: Set<String>): Boolean {
        if (pkg in launchers) return true
        if (pkg == "com.android.systemui") return true
        if (pkg == "android") return true
        if (pkg == "com.sec.android.app.launcher") return true
        if (pkg == "com.samsung.android.honeyboard") return true
        return false
    }

    fun getAppLabel(packageName: String): String {
        return runCatching {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        }.getOrElse { packageName.substringAfterLast('.') }
    }

    /**
     * Loads all launchable non-protected apps, hard-filtering out ALL banking, UPI,
     * payment, wallet, finance, and essential system apps via [BankingSafetyFilter].
     */
    suspend fun getInstalledLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val launchers = getLauncherPackages()
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = packageManager.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
        val seen = HashSet<String>()
        val result = mutableListOf<InstalledAppInfo>()

        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || !seen.add(pkg)) continue
            val label = info.loadLabel(packageManager)?.toString()?.ifBlank { pkg } ?: pkg

            // Never expose banking, UPI, payment, wallet, or essential apps in any picker
            if (BankingSafetyFilter.isProtectedApp(pkg, label, launchers)) continue

            val appInfo = info.activityInfo?.applicationInfo
            val isSystem = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isMihon = isMihonPackage(pkg, label)
            val isReddit = isRedditPackage(pkg, label)
            val isSuggested = isMihon || isReddit || pkg in DEFAULT_DISTRACTING_PACKAGES
            val icon = runCatching { info.loadIcon(packageManager) }.getOrNull()
            result.add(
                InstalledAppInfo(
                    packageName = pkg,
                    displayName = label,
                    isSystemApp = isSystem,
                    isSuggestedDistracting = isSuggested,
                    isMihon = isMihon,
                    icon = icon
                )
            )
        }
        result.sortedWith(
            compareByDescending<InstalledAppInfo> { it.isMihon }
                .thenByDescending { it.isSuggestedDistracting }
                .thenBy { it.displayName.lowercase(Locale.getDefault()) }
        )
    }

    suspend fun detectMihonApp(): InstalledAppInfo? = withContext(Dispatchers.IO) {
        getInstalledLaunchableApps().firstOrNull { it.isMihon }
    }

    suspend fun detectRedditApp(): InstalledAppInfo? = withContext(Dispatchers.IO) {
        getInstalledLaunchableApps().firstOrNull { isRedditPackage(it.packageName, it.displayName) }
    }

    /**
     * Computes accurate event-based usage for a given local date (defaults to today).
     */
    suspend fun getDailyUsageSummary(
        date: LocalDate = LocalDate.now(),
        distractingPackages: Set<String> = emptySet()
    ): DailyUsageSummary = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val startMillis = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val nowMillis = System.currentTimeMillis()
        val endMillis = minOf(
            date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            nowMillis
        )
        val dateKey = date.format(dateFormatter)

        if (!hasUsageStatsPermission() || endMillis <= startMillis) {
            return@withContext DailyUsageSummary(
                dateKey = dateKey,
                totalScreenTimeMillis = 0L,
                distractingTimeMillis = 0L,
                perAppUsage = emptyList(),
                hourlyMinutes = List(24) { 0 }
            )
        }

        val launchers = getLauncherPackages()
        // Look back 2 hours before midnight to catch an app that was already open across midnight
        val queryStart = (startMillis - 2 * 60 * 60 * 1000L).coerceAtLeast(0L)
        val events = usageStatsManager.queryEvents(queryStart, endMillis)
        val event = UsageEvents.Event()

        val activeStarts = HashMap<String, Long>()
        val totalByApp = HashMap<String, Long>()
        val opensByApp = HashMap<String, Int>()
        val lastOpenEventByApp = HashMap<String, Long>()
        val hourlyMillis = LongArray(24)

        var currentForegroundPkg: String? = null
        var currentForegroundStart = 0L
        var lastNonSelfPkg: String? = null

        fun creditInterval(pkg: String, rawStart: Long, rawEnd: Long) {
            val s = maxOf(rawStart, startMillis)
            val e = minOf(rawEnd, endMillis)
            if (e <= s) return
            if (isExcludedFromScreenTime(pkg, launchers)) return
            val delta = e - s
            val clampedDelta = delta.coerceAtMost(6 * 60 * 60 * 1000L)
            val clampedEnd = s + clampedDelta
            totalByApp[pkg] = (totalByApp[pkg] ?: 0L) + clampedDelta

            var cursor = s
            while (cursor < clampedEnd) {
                val zdt = Instant.ofEpochMilli(cursor).atZone(zone)
                val hour = zdt.hour
                val nextHourMillis = zdt.truncatedTo(java.time.temporal.ChronoUnit.HOURS)
                    .plusHours(1)
                    .toInstant()
                    .toEpochMilli()
                val sliceEnd = minOf(clampedEnd, nextHourMillis)
                if (sliceEnd > cursor) {
                    hourlyMillis[hour] += (sliceEnd - cursor)
                }
                cursor = sliceEnd
            }
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val ts = event.timeStamp

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (currentForegroundPkg != null && currentForegroundPkg != pkg && currentForegroundStart > 0L) {
                        creditInterval(currentForegroundPkg!!, currentForegroundStart, ts)
                    }
                    // Do not double-count an open when returning directly from BePresent's pause overlay
                    val returningFromBePresentOverlay =
                        currentForegroundPkg == context.packageName && lastNonSelfPkg == pkg

                    if (ts >= startMillis && !isExcludedFromScreenTime(pkg, launchers) && !returningFromBePresentOverlay) {
                        val lastOpen = lastOpenEventByApp[pkg] ?: 0L
                        val switchedFromOther = currentForegroundPkg != pkg
                        if (switchedFromOther && (ts - lastOpen) > 3_000L) {
                            opensByApp[pkg] = (opensByApp[pkg] ?: 0) + 1
                            lastOpenEventByApp[pkg] = ts
                        }
                    }
                    if (pkg != context.packageName && !isExcludedFromScreenTime(pkg, launchers)) {
                        lastNonSelfPkg = pkg
                    }
                    currentForegroundPkg = pkg
                    currentForegroundStart = ts
                    activeStarts[pkg] = ts
                }

                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    if (currentForegroundPkg == pkg && currentForegroundStart > 0L) {
                        creditInterval(pkg, currentForegroundStart, ts)
                        currentForegroundPkg = null
                        currentForegroundStart = 0L
                    } else {
                        val started = activeStarts.remove(pkg)
                        if (started != null && ts > started) {
                            creditInterval(pkg, started, ts)
                        }
                    }
                }

                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN -> {
                    if (currentForegroundPkg != null && currentForegroundStart > 0L) {
                        creditInterval(currentForegroundPkg!!, currentForegroundStart, ts)
                        currentForegroundPkg = null
                        currentForegroundStart = 0L
                    }
                    activeStarts.clear()
                    lastNonSelfPkg = null
                }
            }
        }

        if (currentForegroundPkg != null && currentForegroundStart > 0L && date == LocalDate.now()) {
            creditInterval(currentForegroundPkg!!, currentForegroundStart, endMillis)
        }

        val perApp = totalByApp.entries
            .filter { it.value >= 1_000L }
            .map { (pkg, ms) ->
                AppUsageStat(
                    packageName = pkg,
                    displayName = getAppLabel(pkg),
                    totalTimeMillis = ms,
                    openCount = (opensByApp[pkg] ?: 1).coerceAtLeast(1)
                )
            }
            .sortedByDescending { it.totalTimeMillis }

        val totalMs = perApp.sumOf { it.totalTimeMillis }
        val distractingMs = perApp
            .filter { it.packageName in distractingPackages }
            .sumOf { it.totalTimeMillis }

        DailyUsageSummary(
            dateKey = dateKey,
            totalScreenTimeMillis = totalMs,
            distractingTimeMillis = distractingMs,
            perAppUsage = perApp,
            hourlyMinutes = hourlyMillis.map { (it / 60_000L).toInt() }
        )
    }

    /**
     * Quick single-app stats for today (used by AppGuardService & overlays).
     */
    suspend fun getTodayUsageForPackage(packageName: String): AppUsageStat {
        val summary = getDailyUsageSummary(LocalDate.now(), setOf(packageName))
        return summary.usageFor(packageName) ?: AppUsageStat(
            packageName = packageName,
            displayName = getAppLabel(packageName),
            totalTimeMillis = 0L,
            openCount = 0
        )
    }

    /**
     * Loads N-day history from OS usage stats (older days filled from Room snapshots in ViewModel).
     */
    suspend fun getMultiDayHistory(
        days: Int,
        distractingPackages: Set<String>
    ): List<HistoricalDayPoint> = withContext(Dispatchers.IO) {
        val today = LocalDate.now()
        val labelFormatter = if (days <= 7) {
            DateTimeFormatter.ofPattern("EEE")
        } else {
            DateTimeFormatter.ofPattern("d/M")
        }
        val list = mutableListOf<HistoricalDayPoint>()
        val osQueryDays = minOf(days, 10)
        for (i in (days - 1) downTo 0) {
            val date = today.minusDays(i.toLong())
            val key = date.format(dateFormatter)
            val label = date.format(labelFormatter)
            if (i < osQueryDays && hasUsageStatsPermission()) {
                val summary = getDailyUsageSummary(date, distractingPackages)
                list.add(
                    HistoricalDayPoint(
                        dateKey = key,
                        shortLabel = label,
                        totalMinutes = summary.totalMinutes,
                        distractingMinutes = summary.distractingMinutes
                    )
                )
            } else {
                list.add(
                    HistoricalDayPoint(
                        dateKey = key,
                        shortLabel = label,
                        totalMinutes = 0,
                        distractingMinutes = 0
                    )
                )
            }
        }
        list
    }

    companion object {
        const val PKG_INSTAGRAM = "com.instagram.android"
        const val PKG_YOUTUBE = "com.google.android.youtube"
        const val PKG_MIHON = "app.mihon"
        const val PKG_REDDIT = "com.reddit.frontpage"

        val DEFAULT_DISTRACTING_PACKAGES = setOf(
            PKG_INSTAGRAM,
            PKG_YOUTUBE,
            PKG_MIHON,
            PKG_REDDIT,
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.twitter.android",
            "com.snapchat.android",
            "com.facebook.katana",
            "com.netflix.mediaclient"
        )

        fun isMihonPackage(packageName: String, displayName: String = ""): Boolean {
            val p = packageName.lowercase(Locale.US)
            val n = displayName.lowercase(Locale.US)
            return p == "app.mihon" ||
                p.startsWith("app.mihon.") ||
                p.startsWith("eu.kanade.tachiyomi") ||
                p.contains("mihon") ||
                n.contains("mihon")
        }

        fun isRedditPackage(packageName: String, displayName: String = ""): Boolean {
            val p = packageName.lowercase(Locale.US)
            val n = displayName.lowercase(Locale.US)
            return p == PKG_REDDIT ||
                p.startsWith("com.reddit.") ||
                p.contains("reddit") ||
                n == "reddit" ||
                n.contains("reddit")
        }
    }
}
