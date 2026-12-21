package com.bepresent.local.data.usage

import android.graphics.drawable.Drawable

data class InstalledAppInfo(
    val packageName: String,
    val displayName: String,
    val isSystemApp: Boolean,
    val isSuggestedDistracting: Boolean,
    val isMihon: Boolean,
    val icon: Drawable? = null
)

data class AppUsageStat(
    val packageName: String,
    val displayName: String,
    val totalTimeMillis: Long,
    val openCount: Int
) {
    val totalMinutes: Int get() = (totalTimeMillis / 60_000L).toInt()
}

data class DailyUsageSummary(
    val dateKey: String,
    val totalScreenTimeMillis: Long,
    val distractingTimeMillis: Long,
    val perAppUsage: List<AppUsageStat>,
    /** 24 buckets (0..23) in minutes */
    val hourlyMinutes: List<Int>
) {
    val totalMinutes: Int get() = (totalScreenTimeMillis / 60_000L).toInt()
    val distractingMinutes: Int get() = (distractingTimeMillis / 60_000L).toInt()

    fun usageFor(packageName: String): AppUsageStat? =
        perAppUsage.firstOrNull { it.packageName == packageName }
}

data class HistoricalDayPoint(
    val dateKey: String,
    val shortLabel: String,
    val totalMinutes: Int,
    val distractingMinutes: Int,
    val presentScore: Int? = null,
    val goalMet: Boolean = false
)
