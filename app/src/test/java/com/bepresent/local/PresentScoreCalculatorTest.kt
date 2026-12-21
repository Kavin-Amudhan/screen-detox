package com.bepresent.local

import com.bepresent.local.data.db.DailySnapshotEntity
import com.bepresent.local.engine.PresentScoreCalculator
import com.bepresent.local.engine.StrictEscapePhraseGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class PresentScoreCalculatorTest {

    private fun snapshot(dateKey: String, goalMet: Boolean) = DailySnapshotEntity(
        dateKey = dateKey,
        totalScreenTimeMinutes = if (goalMet) 110 else 230,
        distractingScreenTimeMinutes = if (goalMet) 20 else 140,
        goalMinutes = 150,
        presentScore = if (goalMet) 88 else 35,
        goalMet = goalMet,
        pickupCount = 25,
        stayPresentCount = 3,
        focusMinutesCompleted = 45,
        estimatedMinutesSaved = 60
    )

    // -------------------------------------------------------------------------
    // Score bounds & component rules
    // -------------------------------------------------------------------------

    @Test
    fun scoreBounds_alwaysClampedBetween0And100AcrossExtremeInputs() {
        val maxBreakdown = PresentScoreCalculator.calculate(
            totalScreenMinutes = 0,
            distractingMinutes = 0,
            dailyGoalMinutes = 150,
            baselineDailyMinutes = 240,
            stayPresentCount = 50,
            focusMinutesCompleted = 300
        )
        assertEquals(50, maxBreakdown.goalPoints)
        assertEquals(25, maxBreakdown.focusRatioPoints)
        assertEquals(25, maxBreakdown.habitBonusPoints)
        assertEquals(100, maxBreakdown.totalScore)
        assertEquals("Deeply Present", maxBreakdown.statusLabel)

        val heavyOveruse = PresentScoreCalculator.calculate(
            totalScreenMinutes = 900,
            distractingMinutes = 1200, // even if distracting > total
            dailyGoalMinutes = 10,     // below 30m safe floor
            baselineDailyMinutes = 240,
            stayPresentCount = 0,
            focusMinutesCompleted = 0
        )
        assertTrue(heavyOveruse.totalScore in 0..100)
        assertTrue(heavyOveruse.goalPoints in 0..50)
        assertTrue(heavyOveruse.focusRatioPoints in 0..25)
        assertTrue(heavyOveruse.habitBonusPoints in 0..25)
        assertEquals(0, heavyOveruse.goalPoints)
        assertEquals(0, heavyOveruse.habitBonusPoints)
        assertEquals("Reclaim Your Time", heavyOveruse.statusLabel)
        assertEquals(0, heavyOveruse.estimatedMinutesSaved)
    }

    @Test
    fun goalAdherence_fullPointsWithinGoal_andScalesDownWhenOverGoal() {
        val underGoal = PresentScoreCalculator.calculate(
            totalScreenMinutes = 100,
            distractingMinutes = 0,
            dailyGoalMinutes = 150,
            baselineDailyMinutes = 240,
            stayPresentCount = 0,
            focusMinutesCompleted = 0
        )
        val exactGoal = PresentScoreCalculator.calculate(
            totalScreenMinutes = 150,
            distractingMinutes = 0,
            dailyGoalMinutes = 150,
            baselineDailyMinutes = 240,
            stayPresentCount = 0,
            focusMinutesCompleted = 0
        )
        val slightlyOver = PresentScoreCalculator.calculate(
            totalScreenMinutes = 225, // 50% over goal
            distractingMinutes = 0,
            dailyGoalMinutes = 150,
            baselineDailyMinutes = 240,
            stayPresentCount = 0,
            focusMinutesCompleted = 0
        )
        val wayOver = PresentScoreCalculator.calculate(
            totalScreenMinutes = 450, // 200% over goal
            distractingMinutes = 0,
            dailyGoalMinutes = 150,
            baselineDailyMinutes = 240,
            stayPresentCount = 0,
            focusMinutesCompleted = 0
        )

        assertEquals(50, underGoal.goalPoints)
        assertEquals(50, exactGoal.goalPoints)
        // overRatio = 0.5 -> 50 * (1 - 0.425) = 28.75 -> 28
        assertEquals(28, slightlyOver.goalPoints)
        assertEquals(0, wayOver.goalPoints)
        assertTrue(exactGoal.goalPoints > slightlyOver.goalPoints)
        assertTrue(slightlyOver.goalPoints > wayOver.goalPoints)
    }

    @Test
    fun distractingRatio_rewardsLowDistractionAndHandlesShortUsageGracefully() {
        // <= 5 minutes total always earns full 25 focusRatioPoints
        val tinyDay = PresentScoreCalculator.calculate(
            totalScreenMinutes = 5,
            distractingMinutes = 5,
            dailyGoalMinutes = 150,
            baselineDailyMinutes = 240,
            stayPresentCount = 0,
            focusMinutesCompleted = 0
        )
        assertEquals(25, tinyDay.focusRatioPoints)

        val zeroDistracting = PresentScoreCalculator.calculate(
            totalScreenMinutes = 100,
            distractingMinutes = 0,
            dailyGoalMinutes = 150,
            baselineDailyMinutes = 240,
            stayPresentCount = 0,
            focusMinutesCompleted = 0
        )
        val halfDistracting = PresentScoreCalculator.calculate(
            totalScreenMinutes = 100,
            distractingMinutes = 50,
            dailyGoalMinutes = 150,
            baselineDailyMinutes = 240,
            stayPresentCount = 0,
            focusMinutesCompleted = 0
        )
        val allDistracting = PresentScoreCalculator.calculate(
            totalScreenMinutes = 100,
            distractingMinutes = 100,
            dailyGoalMinutes = 150,
            baselineDailyMinutes = 240,
            stayPresentCount = 0,
            focusMinutesCompleted = 0
        )

        assertEquals(25, zeroDistracting.focusRatioPoints)
        assertEquals(13, halfDistracting.focusRatioPoints) // 25 * (1 - 0.45) = 13.75 -> 13
        assertEquals(2, allDistracting.focusRatioPoints)   // 25 * (1 - 0.90) = 2.5 -> 2
    }

    @Test
    fun stayPresentAndFocusBonuses_accumulateCorrectlyAndCapAt25() {
        // Over goal => baseCalmCredit = 0, so only Stay Present (+4 each) + Focus (+1 per 5m)
        val overGoalNoBonus = PresentScoreCalculator.calculate(
            totalScreenMinutes = 200,
            distractingMinutes = 50,
            dailyGoalMinutes = 150,
            baselineDailyMinutes = 240,
            stayPresentCount = 0,
            focusMinutesCompleted = 0
        )
        assertEquals(0, overGoalNoBonus.habitBonusPoints)

        val overGoalWithHabits = PresentScoreCalculator.calculate(
            totalScreenMinutes = 200,
            distractingMinutes = 50,
            dailyGoalMinutes = 150,
            baselineDailyMinutes = 240,
            stayPresentCount = 3,       // 3 * 4 = 12
            focusMinutesCompleted = 45  // 45 / 5 = 9
        )
        assertEquals(21, overGoalWithHabits.habitBonusPoints)
        assertEquals(40, overGoalWithHabits.estimatedMinutesSaved) // maxOf(240-200=40, 3*6=18)

        // Within goal => baseCalmCredit = 10, plus bonuses capped at 25
        val withinGoalCapped = PresentScoreCalculator.calculate(
            totalScreenMinutes = 120,
            distractingMinutes = 20,
            dailyGoalMinutes = 150,
            baselineDailyMinutes = 150,
            stayPresentCount = 10,      // 10 * 4 = 40; urge saved = 60 > baseline saved 30
            focusMinutesCompleted = 60
        )
        assertEquals(25, withinGoalCapped.habitBonusPoints)
        assertEquals(60, withinGoalCapped.estimatedMinutesSaved)
    }

    @Test
    fun statusLabels_coverAllFiveTiers() {
        // Deeply Present (>= 85)
        assertEquals(
            "Deeply Present",
            PresentScoreCalculator.calculate(100, 10, 150, 240, 2, 25).statusLabel
        )
        // Steady & Mindful (70..84): goal=50, ratio(100/100)=2, bonus(10+2*4)=18 -> 70
        val steady = PresentScoreCalculator.calculate(100, 100, 150, 240, 2, 0)
        assertEquals(70, steady.totalScore)
        assertEquals("Steady & Mindful", steady.statusLabel)

        // Finding Balance (50..69): goal(225/150)=28, ratio(0)=25, bonus=0 -> 53
        val balanced = PresentScoreCalculator.calculate(225, 0, 150, 240, 0, 0)
        assertEquals(53, balanced.totalScore)
        assertEquals("Finding Balance", balanced.statusLabel)

        // Drifting (30..49): goal(240/150 -> 24), ratio(180/240 -> 8), bonus=0 -> 32
        val drifting = PresentScoreCalculator.calculate(240, 180, 150, 240, 0, 0)
        assertEquals(32, drifting.totalScore)
        assertEquals("Drifting", drifting.statusLabel)

        // Reclaim Your Time (< 30)
        val reclaim = PresentScoreCalculator.calculate(400, 350, 150, 240, 0, 0)
        assertTrue(reclaim.totalScore < 30)
        assertEquals("Reclaim Your Time", reclaim.statusLabel)
    }

    // -------------------------------------------------------------------------
    // Current streak & Best streak across gaps and consecutive days
    // -------------------------------------------------------------------------

    @Test
    fun currentStreak_countsConsecutiveDaysAndStopsAtGapOrMissedGoal() {
        val today = LocalDate.of(2025, 6, 16)

        // Empty history
        assertEquals(0, PresentScoreCalculator.computeCurrentStreak(emptyList(), today, false))
        assertEquals(1, PresentScoreCalculator.computeCurrentStreak(emptyList(), today, true))

        // Consecutive prior 3 days (Jun 15, 14, 13), then missed Jun 12, then met Jun 11
        val history = listOf(
            snapshot("2025-06-15", goalMet = true),
            snapshot("2025-06-14", goalMet = true),
            snapshot("2025-06-13", goalMet = true),
            snapshot("2025-06-12", goalMet = false),
            snapshot("2025-06-11", goalMet = true)
        )
        assertEquals(4, PresentScoreCalculator.computeCurrentStreak(history, today, todayGoalCurrentlyMet = true))
        assertEquals(3, PresentScoreCalculator.computeCurrentStreak(history, today, todayGoalCurrentlyMet = false))

        // Missing day gap (Jun 15 met, Jun 14 missing, Jun 13 met)
        val gappedHistory = listOf(
            snapshot("2025-06-15", goalMet = true),
            snapshot("2025-06-13", goalMet = true)
        )
        assertEquals(2, PresentScoreCalculator.computeCurrentStreak(gappedHistory, today, todayGoalCurrentlyMet = true))
    }

    @Test
    fun currentStreak_handlesYearBoundaryCrossings() {
        val jan2 = LocalDate.of(2026, 1, 2)
        val boundarySnapshots = listOf(
            snapshot("2026-01-01", goalMet = true),
            snapshot("2025-12-31", goalMet = true),
            snapshot("2025-12-30", goalMet = true)
        )
        assertEquals(4, PresentScoreCalculator.computeCurrentStreak(boundarySnapshots, jan2, true))
    }

    @Test
    fun bestStreak_findsLongestConsecutiveRunAcrossGapsAndRespectsCurrentStreak() {
        assertEquals(2, PresentScoreCalculator.computeBestStreak(emptyList(), currentStreak = 2))

        val snapshots = listOf(
            // Run 1: 4 consecutive days (May 1..4)
            snapshot("2025-05-04", goalMet = true),
            snapshot("2025-05-03", goalMet = true),
            snapshot("2025-05-02", goalMet = true),
            snapshot("2025-05-01", goalMet = true),
            // Gap of missing May 5, then May 6 met (should NOT attach to May 4!)
            snapshot("2025-05-06", goalMet = true),
            // Failed day
            snapshot("2025-05-07", goalMet = false),
            // Run 2: 2 consecutive days (May 8..9)
            snapshot("2025-05-09", goalMet = true),
            snapshot("2025-05-08", goalMet = true),
            // Invalid dateKey should be ignored safely
            snapshot("not-a-date", goalMet = true)
        )

        // Historical run of 4 beats currentStreak of 2
        assertEquals(4, PresentScoreCalculator.computeBestStreak(snapshots, currentStreak = 2))
        // Current streak of 6 beats historical run of 4
        assertEquals(6, PresentScoreCalculator.computeBestStreak(snapshots, currentStreak = 6))
    }

    // -------------------------------------------------------------------------
    // StrictEscapePhraseGenerator format & determinism
    // -------------------------------------------------------------------------

    @Test
    fun strictEscapePhraseGenerator_matchesExpectedFormatAndIsSeedDeterministic() {
        val pattern = Regex("^[a-z]+-[a-z]+-\\d{3}-[a-z]+$")

        val seeded1 = StrictEscapePhraseGenerator.generate(Random(12345))
        val seeded2 = StrictEscapePhraseGenerator.generate(Random(12345))
        assertEquals(seeded1, seeded2)
        assertTrue("Phrase '$seeded1' did not match expected format", pattern.matches(seeded1))

        val generated = mutableSetOf<String>()
        val rng = Random(98765)
        repeat(100) {
            val phrase = StrictEscapePhraseGenerator.generate(rng)
            assertTrue("Phrase '$phrase' failed regex check", pattern.matches(phrase))
            val parts = phrase.split("-")
            assertEquals(4, parts.size)
            val number = parts[2].toInt()
            assertTrue("Number $number out of range 100..998", number in 100..998)
            generated += phrase
        }
        assertTrue("Expected high variety in generated phrases", generated.size > 80)

        val differentSeed = StrictEscapePhraseGenerator.generate(Random(54321))
        assertNotEquals(seeded1, differentSeed)
    }
}
