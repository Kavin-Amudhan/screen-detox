package com.bepresent.local.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Per-app detox rule. Any installed app can be configured here.
 * Mihon (app.mihon / tachiyomi forks), Instagram, and YouTube are auto-suggested when installed.
 */
@Serializable
@Entity(tableName = "monitored_apps")
data class MonitoredAppEntity(
    @PrimaryKey
    val packageName: String,
    val displayName: String,
    /** One-tap full app hard block (e.g. Mihon quick block) */
    val quickBlocked: Boolean = false,
    /** Included in Focus Sessions & marked as a distracting app for Present Score */
    val isDistracting: Boolean = true,
    /** Show Fast Awareness Pause (5s breathing circle + live stats) during normal hours */
    val mindfulPauseEnabled: Boolean = true,
    /** Daily time quota in minutes; 0 = unlimited */
    val dailyTimeLimitMinutes: Int = 0,
    /** Daily launch/open quota; 0 = unlimited */
    val dailyOpenLimit: Int = 0,
    /** Continuous usage nudge threshold in minutes; 0 = disabled */
    val doomscrollNudgeMinutes: Int = 15,
    /** Never block even during Strict Mode (Phone, Clock, Emergency, etc.) */
    val alwaysExempt: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

/**
 * Recurring daily schedule (e.g. Morning Routine, Study/Work, Bedtime Wind-down).
 * daysOfWeekMask bitmask: Mon=1<<0 .. Sun=1<<6 (127 = every day).
 */
@Serializable
@Entity(tableName = "schedules")
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    /** Bitmask: bit 0 = Monday .. bit 6 = Sunday */
    val daysOfWeekMask: Int = 0b1111111,
    val strictMode: Boolean = false,
    val enabled: Boolean = true,
    /** Comma-separated package names, or empty = all distracting apps */
    val targetPackagesCsv: String = ""
) {
    fun targetPackages(): Set<String> =
        targetPackagesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
}

/**
 * Instant Focus Sessions (active and historical).
 */
@Serializable
@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val label: String = "Focus Session",
    val startTimeMillis: Long,
    val plannedEndTimeMillis: Long,
    val actualEndTimeMillis: Long? = null,
    val strictMode: Boolean = false,
    /** ACTIVE, COMPLETED, CANCELLED_NORMAL, ESCAPED_STRICT */
    val status: String = STATUS_ACTIVE,
    /** Comma-separated package names, or empty = all distracting apps */
    val targetPackagesCsv: String = ""
) {
    fun targetPackages(): Set<String> =
        targetPackagesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_CANCELLED_NORMAL = "CANCELLED_NORMAL"
        const val STATUS_ESCAPED_STRICT = "ESCAPED_STRICT"
    }
}

/**
 * Daily summary snapshot persisted for 7d/30d trends, streaks, and backup.
 * dateKey format: "YYYY-MM-DD" in local timezone.
 */
@Serializable
@Entity(tableName = "daily_snapshots")
data class DailySnapshotEntity(
    @PrimaryKey
    val dateKey: String,
    val totalScreenTimeMinutes: Int,
    val distractingScreenTimeMinutes: Int,
    val goalMinutes: Int,
    val presentScore: Int,
    val goalMet: Boolean,
    val pickupCount: Int,
    val stayPresentCount: Int,
    val focusMinutesCompleted: Int,
    val estimatedMinutesSaved: Int
)

/**
 * Timestamped phone unlock / pickup event for accurate pickup counts & hourly breakdown.
 */
@Serializable
@Entity(tableName = "unlock_events")
data class UnlockEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val dateKey: String,
    val hourOfDay: Int,
    val timestampMillis: Long
)

/**
 * Records outcomes of Fast Awareness Pause & Doomscroll Nudge choices ("STAY_PRESENT" vs "CONTINUE").
 */
@Serializable
@Entity(tableName = "pause_events")
data class PauseEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val dateKey: String,
    val packageName: String,
    /** STAY_PRESENT, CONTINUE, BLOCKED_SHORTS, BLOCKED_HARD */
    val outcome: String,
    val timestampMillis: Long
) {
    companion object {
        const val OUTCOME_STAY_PRESENT = "STAY_PRESENT"
        const val OUTCOME_CONTINUE = "CONTINUE"
        const val OUTCOME_BLOCKED_SHORTS = "BLOCKED_SHORTS"
        const val OUTCOME_BLOCKED_HARD = "BLOCKED_HARD"
    }
}
