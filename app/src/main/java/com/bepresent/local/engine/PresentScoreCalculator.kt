package com.bepresent.local.engine

import com.bepresent.local.data.db.DailySnapshotEntity
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class PresentScoreBreakdown(
    val totalScore: Int,
    val goalPoints: Int,         // max 50
    val focusRatioPoints: Int,   // max 25
    val habitBonusPoints: Int,   // max 25 (completed focus sessions + "Stay Present" wins)
    val statusLabel: String,
    val estimatedMinutesSaved: Int
)

object PresentScoreCalculator {

    /**
     * Transparent, deterministic 0-100 Present Score:
     * - Goal adherence (up to 50 pts): 50 pts when within daily goal; scales down smoothly past goal.
     * - Mindful ratio (up to 25 pts): rewards keeping distracting apps a small share of screen time.
     * - Active presence bonus (up to 25 pts): +3 pts per "Stay Present" tap, +1 pt per 5 min completed Focus.
     */
    fun calculate(
        totalScreenMinutes: Int,
        distractingMinutes: Int,
        dailyGoalMinutes: Int,
        baselineDailyMinutes: Int,
        stayPresentCount: Int,
        focusMinutesCompleted: Int
    ): PresentScoreBreakdown {
        val safeGoal = dailyGoalMinutes.coerceAtLeast(30)

        // 1. Goal adherence (0..50)
        val goalPoints = if (totalScreenMinutes <= safeGoal) {
            50
        } else {
            val overRatio = (totalScreenMinutes - safeGoal).toFloat() / safeGoal.toFloat()
            (50f * (1f - overRatio * 0.85f)).toInt().coerceIn(0, 50)
        }

        // 2. Distracting share (0..25)
        val focusRatioPoints = if (totalScreenMinutes <= 5) {
            25
        } else {
            val distractingRatio = (distractingMinutes.toFloat() / totalScreenMinutes.toFloat()).coerceIn(0f, 1f)
            (25f * (1f - distractingRatio * 0.9f)).toInt().coerceIn(0, 25)
        }

        // 3. Active presence & focus bonus (0..25)
        val fromPauses = stayPresentCount * 4
        val fromFocus = focusMinutesCompleted / 5
        val baseCalmCredit = if (totalScreenMinutes <= safeGoal) 10 else 0
        val habitBonusPoints = (baseCalmCredit + fromPauses + fromFocus).coerceIn(0, 25)

        val total = (goalPoints + focusRatioPoints + habitBonusPoints).coerceIn(0, 100)

        val label = when {
            total >= 85 -> "Deeply Present"
            total >= 70 -> "Steady & Mindful"
            total >= 50 -> "Finding Balance"
            total >= 30 -> "Drifting"
            else -> "Reclaim Your Time"
        }

        val savedFromBaseline = (baselineDailyMinutes - totalScreenMinutes).coerceAtLeast(0)
        val savedFromUrges = stayPresentCount * 6
        val estimatedSaved = maxOf(savedFromBaseline, savedFromUrges)

        return PresentScoreBreakdown(
            totalScore = total,
            goalPoints = goalPoints,
            focusRatioPoints = focusRatioPoints,
            habitBonusPoints = habitBonusPoints,
            statusLabel = label,
            estimatedMinutesSaved = estimatedSaved
        )
    }

    /**
     * Computes consecutive daily streak meeting the daily screen-time goal.
     * Includes today if today is currently within goal; counts backwards through prior snapshots.
     */
    fun computeCurrentStreak(
        snapshotsDesc: List<DailySnapshotEntity>,
        todayDate: LocalDate,
        todayGoalCurrentlyMet: Boolean
    ): Int {
        val formatter = DateTimeFormatter.ISO_LOCAL_DATE
        val byDate = snapshotsDesc.associateBy { it.dateKey }
        var streak = 0

        if (todayGoalCurrentlyMet) {
            streak += 1
        }

        var cursor = todayDate.minusDays(1)
        while (true) {
            val key = cursor.format(formatter)
            val snap = byDate[key] ?: break
            if (snap.goalMet) {
                streak += 1
                cursor = cursor.minusDays(1)
            } else {
                break
            }
        }
        return streak
    }

    fun computeBestStreak(snapshotsDesc: List<DailySnapshotEntity>, currentStreak: Int): Int {
        if (snapshotsDesc.isEmpty()) return currentStreak
        val sortedAsc = snapshotsDesc.sortedBy { it.dateKey }
        val formatter = DateTimeFormatter.ISO_LOCAL_DATE
        var best = currentStreak
        var run = 0
        var prevDate: LocalDate? = null

        for (snap in sortedAsc) {
            val date = runCatching { LocalDate.parse(snap.dateKey, formatter) }.getOrNull() ?: continue
            if (snap.goalMet) {
                run = if (prevDate != null && prevDate.plusDays(1) == date) run + 1 else 1
                if (run > best) best = run
            } else {
                run = 0
            }
            prevDate = date
        }
        return best
    }
}
