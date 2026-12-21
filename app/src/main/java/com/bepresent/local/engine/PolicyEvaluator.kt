package com.bepresent.local.engine

import com.bepresent.local.data.db.MonitoredAppEntity

enum class LimitReason {
    DAILY_TIME_LIMIT,
    DAILY_OPEN_LIMIT
}

sealed interface PolicyDecision {
    data object Allow : PolicyDecision

    data class LimitReached(
        val reason: LimitReason,
        val title: String,
        val subtitle: String,
        val todayUsedMinutes: Int,
        val timeLimitMinutes: Int,
        val todayOpenCount: Int,
        val openLimit: Int
    ) : PolicyDecision

    data class BreathingPause(
        val packageName: String,
        val appName: String,
        val todayOpenCount: Int,
        val openLimit: Int,
        val todayUsedMinutes: Int,
        val timeLimitMinutes: Int
    ) : PolicyDecision
}

data class PolicyContext(
    val packageName: String,
    val nowMillis: Long = System.currentTimeMillis(),
    val monitoredApps: Map<String, MonitoredAppEntity>,
    val todayUsedMinutes: Int,
    val todayOpenCount: Int,
    val hasActiveTempAccess: Boolean = false,
    val isSessionApproved: Boolean = false,
    val launcherPackages: Set<String> = emptySet(),
    val selfPackageName: String = "com.bepresent.local"
)

object PolicyEvaluator {

    fun evaluate(ctx: PolicyContext): PolicyDecision {
        val rule = ctx.monitoredApps[ctx.packageName]

        // 1. Hard safety check: self, banking/UPI/wallet, and essential system apps are NEVER intercepted
        if (ctx.packageName == ctx.selfPackageName ||
            BankingSafetyFilter.isProtectedApp(
                packageName = ctx.packageName,
                displayName = rule?.displayName.orEmpty(),
                launcherPackages = ctx.launcherPackages
            )
        ) {
            return PolicyDecision.Allow
        }

        // 2. Unmonitored or explicitly exempt app -> Allow
        if (rule == null || rule.alwaysExempt) {
            return PolicyDecision.Allow
        }

        // 3. Active 5-minute temporary access (after 2-minute wait) -> Allow
        if (ctx.hasActiveTempAccess) {
            return PolicyDecision.Allow
        }

        // 4. Daily Time Limit check
        if (rule.dailyTimeLimitMinutes > 0 && ctx.todayUsedMinutes >= rule.dailyTimeLimitMinutes) {
            return PolicyDecision.LimitReached(
                reason = LimitReason.DAILY_TIME_LIMIT,
                title = "Daily time limit reached",
                subtitle = "You've used ${rule.displayName} for ${ctx.todayUsedMinutes}m of your ${rule.dailyTimeLimitMinutes}m daily limit.",
                todayUsedMinutes = ctx.todayUsedMinutes,
                timeLimitMinutes = rule.dailyTimeLimitMinutes,
                todayOpenCount = ctx.todayOpenCount,
                openLimit = rule.dailyOpenLimit
            )
        }

        // 5. Daily Open Limit check
        if (rule.dailyOpenLimit > 0 && ctx.todayOpenCount >= rule.dailyOpenLimit) {
            return PolicyDecision.LimitReached(
                reason = LimitReason.DAILY_OPEN_LIMIT,
                title = "Daily open limit reached",
                subtitle = "You've opened ${rule.displayName} ${ctx.todayOpenCount} of ${rule.dailyOpenLimit} times today.",
                todayUsedMinutes = ctx.todayUsedMinutes,
                timeLimitMinutes = rule.dailyTimeLimitMinutes,
                todayOpenCount = ctx.todayOpenCount,
                openLimit = rule.dailyOpenLimit
            )
        }

        // 6. Current foreground visit already approved after completing breathing wait -> Allow
        if (ctx.isSessionApproved) {
            return PolicyDecision.Allow
        }

        // 7. Mindful breathing pause before entering guarded app
        if (rule.mindfulPauseEnabled) {
            return PolicyDecision.BreathingPause(
                packageName = ctx.packageName,
                appName = rule.displayName,
                todayOpenCount = ctx.todayOpenCount,
                openLimit = rule.dailyOpenLimit,
                todayUsedMinutes = ctx.todayUsedMinutes,
                timeLimitMinutes = rule.dailyTimeLimitMinutes
            )
        }

        return PolicyDecision.Allow
    }
}
