package com.bepresent.local.engine

import com.bepresent.local.data.db.FocusSessionEntity
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.data.db.ScheduleEntity
import java.time.DayOfWeek
import java.time.LocalDateTime

enum class BlockReason {
    FOCUS_SESSION,
    SCHEDULE,
    QUICK_BLOCK,
    DAILY_TIME_LIMIT,
    DAILY_OPEN_LIMIT,
    DOOMSCROLL_NUDGE,
    STRICT_TAMPER_GUARD
}

sealed interface PolicyDecision {
    data object Allow : PolicyDecision

    data class HardBlock(
        val reason: BlockReason,
        val title: String,
        val subtitle: String,
        val strictMode: Boolean,
        val endsAtMillis: Long? = null,
        val focusSessionId: Long? = null
    ) : PolicyDecision

    data class FastAwarenessPause(
        val packageName: String,
        val appName: String,
        val todayOpenCount: Int,
        val todayUsedMinutes: Int
    ) : PolicyDecision
}

data class PolicyContext(
    val packageName: String,
    val nowMillis: Long,
    val nowDateTime: LocalDateTime,
    val monitoredApps: Map<String, MonitoredAppEntity>,
    val activeFocusSession: FocusSessionEntity?,
    val schedules: List<ScheduleEntity>,
    val todayUsedMinutes: Int,
    val todayOpenCount: Int,
    val hasActiveNormalUnlock: Boolean,
    val hasPauseCooldown: Boolean,
    val visibleWindowTextLower: String = "",
    val launcherPackages: Set<String> = emptySet(),
    val selfPackageName: String = "com.bepresent.local"
)

object PolicyEvaluator {

    private val ALWAYS_EXEMPT_PACKAGES = setOf(
        "com.android.dialer",
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.google.android.dialer",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.sec.android.app.clockpackage",
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.android.systemui",
        "com.samsung.android.honeyboard",
        "com.google.android.inputmethod.latin",
        "com.sec.android.app.camera",
        "com.android.camera",
        "com.android.camera2"
    )

    private val SETTINGS_AND_INSTALLER_PACKAGES = setOf(
        "com.android.settings",
        "com.samsung.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.samsung.android.lool"
    )

    private val TAMPER_KEYWORDS = listOf(
        "bepresent local",
        "com.bepresent.local",
        "bepresent local shield",
        "bepresent strict mode guard",
        "uninstall",
        "force stop",
        "deactivate",
        "device admin",
        "accessibility",
        "installed apps",
        "usage data access"
    )

    fun isAlwaysExempt(packageName: String, ctx: PolicyContext): Boolean {
        if (packageName == ctx.selfPackageName) return true
        if (packageName in ctx.launcherPackages) return true
        if (packageName in ALWAYS_EXEMPT_PACKAGES) return true
        val appRule = ctx.monitoredApps[packageName]
        return appRule?.alwaysExempt == true
    }

    fun activeStrictSource(
        nowMillis: Long,
        nowDateTime: LocalDateTime,
        activeFocusSession: FocusSessionEntity?,
        schedules: List<ScheduleEntity>
    ): Pair<String, Long?>? {
        if (activeFocusSession != null &&
            activeFocusSession.status == FocusSessionEntity.STATUS_ACTIVE &&
            activeFocusSession.strictMode &&
            nowMillis < activeFocusSession.plannedEndTimeMillis
        ) {
            return activeFocusSession.label to activeFocusSession.plannedEndTimeMillis
        }
        val activeStrictSchedule = schedules.firstOrNull {
            it.enabled && it.strictMode && isScheduleActiveAt(it, nowDateTime)
        }
        if (activeStrictSchedule != null) {
            return activeStrictSchedule.name to scheduleEndMillis(activeStrictSchedule, nowDateTime, nowMillis)
        }
        return null
    }

    fun isScheduleActiveAt(schedule: ScheduleEntity, dt: LocalDateTime): Boolean {
        if (!schedule.enabled) return false
        val startTotal = schedule.startHour * 60 + schedule.startMinute
        val endTotal = schedule.endHour * 60 + schedule.endMinute
        val nowTotal = dt.hour * 60 + dt.minute

        val todayBit = dayOfWeekBit(dt.dayOfWeek)
        val yesterdayBit = dayOfWeekBit(dt.dayOfWeek.minus(1))

        return if (startTotal < endTotal) {
            // Same-day window (e.g. 09:00 -> 17:00)
            (schedule.daysOfWeekMask and todayBit) != 0 &&
                nowTotal >= startTotal && nowTotal < endTotal
        } else if (startTotal > endTotal) {
            // Overnight window (e.g. 22:30 -> 07:00)
            val inEveningPart = (schedule.daysOfWeekMask and todayBit) != 0 && nowTotal >= startTotal
            val inMorningPart = (schedule.daysOfWeekMask and yesterdayBit) != 0 && nowTotal < endTotal
            inEveningPart || inMorningPart
        } else {
            // 24-hour window when start == end
            (schedule.daysOfWeekMask and todayBit) != 0
        }
    }

    fun scheduleEndMillis(schedule: ScheduleEntity, dt: LocalDateTime, nowMillis: Long): Long {
        val startTotal = schedule.startHour * 60 + schedule.startMinute
        val endTotal = schedule.endHour * 60 + schedule.endMinute
        val nowTotal = dt.hour * 60 + dt.minute
        val minsRemaining = when {
            startTotal < endTotal -> (endTotal - nowTotal).coerceAtLeast(1)
            startTotal > endTotal -> {
                if (nowTotal >= startTotal) {
                    (24 * 60 - nowTotal) + endTotal
                } else {
                    (endTotal - nowTotal).coerceAtLeast(1)
                }
            }
            else -> 24 * 60 - nowTotal
        }
        return nowMillis + minsRemaining * 60_000L
    }

    fun dayOfWeekBit(day: DayOfWeek): Int = when (day) {
        DayOfWeek.MONDAY -> 1 shl 0
        DayOfWeek.TUESDAY -> 1 shl 1
        DayOfWeek.WEDNESDAY -> 1 shl 2
        DayOfWeek.THURSDAY -> 1 shl 3
        DayOfWeek.FRIDAY -> 1 shl 4
        DayOfWeek.SATURDAY -> 1 shl 5
        DayOfWeek.SUNDAY -> 1 shl 6
    }

    fun evaluate(ctx: PolicyContext): PolicyDecision {
        // 1. Always-exempt apps (Phone, Emergency, Clock, Camera, Launcher, Self)
        if (isAlwaysExempt(ctx.packageName, ctx)) {
            return PolicyDecision.Allow
        }

        // 2. Strict Mode Settings / Uninstall tamper guard
        val strictSource = activeStrictSource(
            ctx.nowMillis,
            ctx.nowDateTime,
            ctx.activeFocusSession,
            ctx.schedules
        )
        if (strictSource != null && ctx.packageName in SETTINGS_AND_INSTALLER_PACKAGES) {
            val text = ctx.visibleWindowTextLower
            val targetsSelfOrProtection =
                text.contains("bepresent") ||
                    text.contains("com.bepresent.local") ||
                    (text.contains("accessibility") && text.contains("installed")) ||
                    (text.contains("device admin") && text.contains("bepresent")) ||
                    (text.contains("uninstall") && text.contains("bepresent")) ||
                    (text.contains("force stop") && text.contains("bepresent")) ||
                    TAMPER_KEYWORDS.count { text.contains(it) } >= 2

            if (targetsSelfOrProtection) {
                return PolicyDecision.HardBlock(
                    reason = BlockReason.STRICT_TAMPER_GUARD,
                    title = "Strict Mode Protected",
                    subtitle = "\"${strictSource.first}\" is locked. Settings for BePresent Local cannot be changed until it ends.",
                    strictMode = true,
                    endsAtMillis = strictSource.second,
                    focusSessionId = ctx.activeFocusSession?.id
                )
            }
            // Normal Settings (Wi-Fi, Bluetooth, Sound, Display) stay completely usable
            return PolicyDecision.Allow
        }

        val rule = ctx.monitoredApps[ctx.packageName] ?: return PolicyDecision.Allow

        // 3. Active Focus Session check
        val session = ctx.activeFocusSession
        if (session != null &&
            session.status == FocusSessionEntity.STATUS_ACTIVE &&
            ctx.nowMillis < session.plannedEndTimeMillis
        ) {
            val targets = session.targetPackages()
            val matchesSession = (targets.isEmpty() && rule.isDistracting) || ctx.packageName in targets
            if (matchesSession) {
                if (!session.strictMode && ctx.hasActiveNormalUnlock) {
                    return PolicyDecision.Allow
                }
                return PolicyDecision.HardBlock(
                    reason = BlockReason.FOCUS_SESSION,
                    title = session.label,
                    subtitle = if (session.strictMode) {
                        "Strict Focus is active. Stay present until your session completes."
                    } else {
                        "Focus Session is active. ${rule.displayName} is paused for now."
                    },
                    strictMode = session.strictMode,
                    endsAtMillis = session.plannedEndTimeMillis,
                    focusSessionId = session.id
                )
            }
        }

        // 4. Active Recurring Schedule check
        val matchingSchedule = ctx.schedules.firstOrNull { sched ->
            if (!isScheduleActiveAt(sched, ctx.nowDateTime)) return@firstOrNull false
            val targets = sched.targetPackages()
            (targets.isEmpty() && rule.isDistracting) || ctx.packageName in targets
        }
        if (matchingSchedule != null) {
            if (!matchingSchedule.strictMode && ctx.hasActiveNormalUnlock) {
                return PolicyDecision.Allow
            }
            return PolicyDecision.HardBlock(
                reason = BlockReason.SCHEDULE,
                title = matchingSchedule.name,
                subtitle = if (matchingSchedule.strictMode) {
                    "Scheduled Strict Block is active for ${rule.displayName}."
                } else {
                    "Scheduled detox window is active for ${rule.displayName}."
                },
                strictMode = matchingSchedule.strictMode,
                endsAtMillis = scheduleEndMillis(matchingSchedule, ctx.nowDateTime, ctx.nowMillis)
            )
        }

        // 5. One-Tap Quick Block (e.g., Mihon or any quick-blocked app)
        if (rule.quickBlocked) {
            if (ctx.hasActiveNormalUnlock) return PolicyDecision.Allow
            return PolicyDecision.HardBlock(
                reason = BlockReason.QUICK_BLOCK,
                title = "${rule.displayName} is Shielded",
                subtitle = "Quick Block is turned on for ${rule.displayName}.",
                strictMode = false
            )
        }

        // 6. Daily Time Limit check
        if (rule.dailyTimeLimitMinutes > 0 && ctx.todayUsedMinutes >= rule.dailyTimeLimitMinutes) {
            if (ctx.hasActiveNormalUnlock) return PolicyDecision.Allow
            return PolicyDecision.HardBlock(
                reason = BlockReason.DAILY_TIME_LIMIT,
                title = "Daily Limit Reached",
                subtitle = "You've used ${ctx.todayUsedMinutes}m / ${rule.dailyTimeLimitMinutes}m of ${rule.displayName} today.",
                strictMode = false
            )
        }

        // 7. Daily Open Limit check
        if (rule.dailyOpenLimit > 0 && ctx.todayOpenCount > rule.dailyOpenLimit) {
            if (ctx.hasActiveNormalUnlock) return PolicyDecision.Allow
            return PolicyDecision.HardBlock(
                reason = BlockReason.DAILY_OPEN_LIMIT,
                title = "Open Limit Reached",
                subtitle = "You've opened ${rule.displayName} ${ctx.todayOpenCount} times today (limit: ${rule.dailyOpenLimit}).",
                strictMode = false
            )
        }

        // 8. Normal Hours -> Fast Awareness Pause (5s breathing circle + live stats)
        if (rule.mindfulPauseEnabled && !ctx.hasPauseCooldown && !ctx.hasActiveNormalUnlock) {
            return PolicyDecision.FastAwarenessPause(
                packageName = ctx.packageName,
                appName = rule.displayName,
                todayOpenCount = ctx.todayOpenCount.coerceAtLeast(1),
                todayUsedMinutes = ctx.todayUsedMinutes
            )
        }

        return PolicyDecision.Allow
    }
}
