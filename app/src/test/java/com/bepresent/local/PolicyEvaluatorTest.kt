package com.bepresent.local

import com.bepresent.local.data.db.FocusSessionEntity
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.data.db.ScheduleEntity
import com.bepresent.local.engine.BlockReason
import com.bepresent.local.engine.PolicyContext
import com.bepresent.local.engine.PolicyDecision
import com.bepresent.local.engine.PolicyEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime

class PolicyEvaluatorTest {

    private val baseNowMillis = 1_750_000_000_000L
    // 2025-06-16 is a Monday
    private val mondayNoon = LocalDateTime.of(2025, 6, 16, 12, 0)

    private fun monitoredApp(
        packageName: String = "com.instagram.android",
        displayName: String = "Instagram",
        quickBlocked: Boolean = false,
        isDistracting: Boolean = true,
        mindfulPauseEnabled: Boolean = false,
        dailyTimeLimitMinutes: Int = 0,
        dailyOpenLimit: Int = 0,
        doomscrollNudgeMinutes: Int = 15,
        alwaysExempt: Boolean = false
    ) = MonitoredAppEntity(
        packageName = packageName,
        displayName = displayName,
        quickBlocked = quickBlocked,
        isDistracting = isDistracting,
        mindfulPauseEnabled = mindfulPauseEnabled,
        dailyTimeLimitMinutes = dailyTimeLimitMinutes,
        dailyOpenLimit = dailyOpenLimit,
        doomscrollNudgeMinutes = doomscrollNudgeMinutes,
        alwaysExempt = alwaysExempt,
        createdAtMillis = baseNowMillis - 86_400_000L
    )

    private fun baseContext(
        packageName: String = "com.instagram.android",
        nowMillis: Long = baseNowMillis,
        nowDateTime: LocalDateTime = mondayNoon,
        monitoredApps: Map<String, MonitoredAppEntity> = mapOf(
            "com.instagram.android" to monitoredApp()
        ),
        activeFocusSession: FocusSessionEntity? = null,
        schedules: List<ScheduleEntity> = emptyList(),
        todayUsedMinutes: Int = 0,
        todayOpenCount: Int = 0,
        hasActiveNormalUnlock: Boolean = false,
        hasPauseCooldown: Boolean = false,
        visibleWindowTextLower: String = "",
        launcherPackages: Set<String> = setOf("com.sec.android.app.launcher")
    ) = PolicyContext(
        packageName = packageName,
        nowMillis = nowMillis,
        nowDateTime = nowDateTime,
        monitoredApps = monitoredApps,
        activeFocusSession = activeFocusSession,
        schedules = schedules,
        todayUsedMinutes = todayUsedMinutes,
        todayOpenCount = todayOpenCount,
        hasActiveNormalUnlock = hasActiveNormalUnlock,
        hasPauseCooldown = hasPauseCooldown,
        visibleWindowTextLower = visibleWindowTextLower,
        launcherPackages = launcherPackages,
        selfPackageName = "com.bepresent.local"
    )

    // -------------------------------------------------------------------------
    // 1. Always-exempt apps
    // -------------------------------------------------------------------------

    @Test
    fun alwaysExemptApps_areAlwaysAllowedEvenDuringStrictFocusAndQuickBlock() {
        val strictSession = FocusSessionEntity(
            id = 10L,
            label = "Deep Work",
            startTimeMillis = baseNowMillis - 60_000L,
            plannedEndTimeMillis = baseNowMillis + 3_600_000L,
            strictMode = true,
            status = FocusSessionEntity.STATUS_ACTIVE,
            targetPackagesCsv = ""
        )

        val exemptPackages = listOf(
            "com.bepresent.local",              // Self
            "com.sec.android.app.launcher",     // Launcher
            "com.android.dialer",               // Android Dialer
            "com.samsung.android.dialer",       // Samsung Dialer
            "com.samsung.android.incallui",     // In-Call UI
            "com.google.android.dialer",        // Google Dialer
            "com.android.phone",                // Phone
            "com.android.emergency",            // Emergency
            "com.sec.android.app.clockpackage", // Samsung Clock
            "com.google.android.deskclock",     // Google Clock
            "com.android.deskclock",            // AOSP Clock
            "com.android.systemui",             // System UI
            "com.sec.android.app.camera"        // Camera
        )

        for (pkg in exemptPackages) {
            val rules = mapOf(
                pkg to monitoredApp(
                    packageName = pkg,
                    displayName = pkg,
                    quickBlocked = true,
                    isDistracting = true,
                    mindfulPauseEnabled = true
                )
            )
            val ctx = baseContext(
                packageName = pkg,
                monitoredApps = rules,
                activeFocusSession = strictSession
            )
            assertTrue("Expected $pkg to be always exempt", PolicyEvaluator.isAlwaysExempt(pkg, ctx))
            assertEquals("Expected Allow for exempt $pkg", PolicyDecision.Allow, PolicyEvaluator.evaluate(ctx))
        }
    }

    @Test
    fun userMarkedAlwaysExemptApp_isAllowedEvenUnderStrictFocus() {
        val bankPkg = "com.example.authenticator"
        val strictSession = FocusSessionEntity(
            id = 11L,
            label = "Strict Session",
            startTimeMillis = baseNowMillis - 60_000L,
            plannedEndTimeMillis = baseNowMillis + 3_600_000L,
            strictMode = true,
            status = FocusSessionEntity.STATUS_ACTIVE,
            targetPackagesCsv = bankPkg
        )
        val ctx = baseContext(
            packageName = bankPkg,
            monitoredApps = mapOf(
                bankPkg to monitoredApp(
                    packageName = bankPkg,
                    displayName = "Authenticator",
                    quickBlocked = true,
                    alwaysExempt = true
                )
            ),
            activeFocusSession = strictSession
        )

        assertTrue(PolicyEvaluator.isAlwaysExempt(bankPkg, ctx))
        assertEquals(PolicyDecision.Allow, PolicyEvaluator.evaluate(ctx))
    }

    // -------------------------------------------------------------------------
    // 2. Focus Sessions (Normal, Strict, Normal Unlock, Targeted, Expired)
    // -------------------------------------------------------------------------

    @Test
    fun normalFocusSession_blocksDistractingApp_andAllowsWithNormalUnlock() {
        val session = FocusSessionEntity(
            id = 42L,
            label = "Study Sprint",
            startTimeMillis = baseNowMillis - 300_000L,
            plannedEndTimeMillis = baseNowMillis + 1_500_000L,
            strictMode = false,
            status = FocusSessionEntity.STATUS_ACTIVE,
            targetPackagesCsv = ""
        )

        val blocked = PolicyEvaluator.evaluate(
            baseContext(activeFocusSession = session, hasActiveNormalUnlock = false)
        )
        assertTrue(blocked is PolicyDecision.HardBlock)
        val hardBlock = blocked as PolicyDecision.HardBlock
        assertEquals(BlockReason.FOCUS_SESSION, hardBlock.reason)
        assertEquals("Study Sprint", hardBlock.title)
        assertFalse(hardBlock.strictMode)
        assertEquals(session.plannedEndTimeMillis, hardBlock.endsAtMillis)
        assertEquals(42L, hardBlock.focusSessionId)

        val unlocked = PolicyEvaluator.evaluate(
            baseContext(activeFocusSession = session, hasActiveNormalUnlock = true)
        )
        assertEquals(PolicyDecision.Allow, unlocked)
    }

    @Test
    fun strictFocusSession_blocksDistractingApp_andIgnoresNormalUnlock() {
        val strictSession = FocusSessionEntity(
            id = 99L,
            label = "Strict Deep Work",
            startTimeMillis = baseNowMillis - 120_000L,
            plannedEndTimeMillis = baseNowMillis + 2_400_000L,
            strictMode = true,
            status = FocusSessionEntity.STATUS_ACTIVE,
            targetPackagesCsv = ""
        )

        val decision = PolicyEvaluator.evaluate(
            baseContext(activeFocusSession = strictSession, hasActiveNormalUnlock = true)
        )
        assertTrue(decision is PolicyDecision.HardBlock)
        val hardBlock = decision as PolicyDecision.HardBlock
        assertEquals(BlockReason.FOCUS_SESSION, hardBlock.reason)
        assertTrue(hardBlock.strictMode)
        assertEquals(99L, hardBlock.focusSessionId)
        assertEquals(strictSession.plannedEndTimeMillis, hardBlock.endsAtMillis)
    }

    @Test
    fun focusSession_withSpecificTargets_blocksOnlyTargetedApps() {
        val mihon = monitoredApp(packageName = "app.mihon", displayName = "Mihon", isDistracting = false)
        val insta = monitoredApp(packageName = "com.instagram.android", displayName = "Instagram", isDistracting = true)
        val apps = mapOf("app.mihon" to mihon, "com.instagram.android" to insta)

        val targetedSession = FocusSessionEntity(
            id = 7L,
            label = "No Manga",
            startTimeMillis = baseNowMillis - 10_000L,
            plannedEndTimeMillis = baseNowMillis + 600_000L,
            strictMode = false,
            status = FocusSessionEntity.STATUS_ACTIVE,
            targetPackagesCsv = "app.mihon"
        )

        val mihonDecision = PolicyEvaluator.evaluate(
            baseContext(packageName = "app.mihon", monitoredApps = apps, activeFocusSession = targetedSession)
        )
        assertTrue(mihonDecision is PolicyDecision.HardBlock)
        assertEquals(BlockReason.FOCUS_SESSION, (mihonDecision as PolicyDecision.HardBlock).reason)

        val instaDecision = PolicyEvaluator.evaluate(
            baseContext(packageName = "com.instagram.android", monitoredApps = apps, activeFocusSession = targetedSession)
        )
        assertEquals(PolicyDecision.Allow, instaDecision)
    }

    @Test
    fun expiredOrCancelledFocusSession_doesNotBlock() {
        val expiredSession = FocusSessionEntity(
            id = 1L,
            label = "Ended",
            startTimeMillis = baseNowMillis - 3_600_000L,
            plannedEndTimeMillis = baseNowMillis, // nowMillis >= plannedEndTimeMillis
            strictMode = true,
            status = FocusSessionEntity.STATUS_ACTIVE
        )
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(baseContext(activeFocusSession = expiredSession))
        )

        val cancelledSession = FocusSessionEntity(
            id = 2L,
            label = "Cancelled",
            startTimeMillis = baseNowMillis - 60_000L,
            plannedEndTimeMillis = baseNowMillis + 600_000L,
            strictMode = false,
            status = FocusSessionEntity.STATUS_CANCELLED_NORMAL
        )
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(baseContext(activeFocusSession = cancelledSession))
        )
    }

    // -------------------------------------------------------------------------
    // 3. Schedules (same-day, overnight wrap-around, day-of-week bitmask)
    // -------------------------------------------------------------------------

    @Test
    fun sameDaySchedule_respectsBoundariesAndDayOfWeekBitmask() {
        val weekdaysMask = PolicyEvaluator.dayOfWeekBit(DayOfWeek.MONDAY) or
            PolicyEvaluator.dayOfWeekBit(DayOfWeek.WEDNESDAY) or
            PolicyEvaluator.dayOfWeekBit(DayOfWeek.FRIDAY)

        val workSchedule = ScheduleEntity(
            id = 1L,
            name = "Work Block",
            startHour = 9,
            startMinute = 0,
            endHour = 17,
            endMinute = 0,
            daysOfWeekMask = weekdaysMask,
            strictMode = false,
            enabled = true
        )

        // Monday 2025-06-16
        assertFalse(PolicyEvaluator.isScheduleActiveAt(workSchedule, LocalDateTime.of(2025, 6, 16, 8, 59)))
        assertTrue(PolicyEvaluator.isScheduleActiveAt(workSchedule, LocalDateTime.of(2025, 6, 16, 9, 0)))
        assertTrue(PolicyEvaluator.isScheduleActiveAt(workSchedule, LocalDateTime.of(2025, 6, 16, 16, 59)))
        assertFalse(PolicyEvaluator.isScheduleActiveAt(workSchedule, LocalDateTime.of(2025, 6, 16, 17, 0)))

        // Tuesday 2025-06-17 (not in bitmask)
        assertFalse(PolicyEvaluator.isScheduleActiveAt(workSchedule, LocalDateTime.of(2025, 6, 17, 12, 0)))

        // Wednesday 2025-06-18 (in bitmask)
        assertTrue(PolicyEvaluator.isScheduleActiveAt(workSchedule, LocalDateTime.of(2025, 6, 18, 12, 0)))

        // Disabled schedule is never active
        assertFalse(
            PolicyEvaluator.isScheduleActiveAt(
                workSchedule.copy(enabled = false),
                LocalDateTime.of(2025, 6, 16, 12, 0)
            )
        )

        // End millis calculation at 15:30 -> 90 minutes remaining
        val endMillis = PolicyEvaluator.scheduleEndMillis(
            workSchedule,
            LocalDateTime.of(2025, 6, 16, 15, 30),
            baseNowMillis
        )
        assertEquals(baseNowMillis + 90 * 60_000L, endMillis)
    }

    @Test
    fun overnightSchedule_2230To0700_wrapsMidnightAndChecksYesterdayBit() {
        // Active ONLY on Sunday nights (Sunday 22:30 -> Monday 07:00)
        val sundayOnlyMask = PolicyEvaluator.dayOfWeekBit(DayOfWeek.SUNDAY)
        val bedtime = ScheduleEntity(
            id = 2L,
            name = "Sunday Bedtime",
            startHour = 22,
            startMinute = 30,
            endHour = 7,
            endMinute = 0,
            daysOfWeekMask = sundayOnlyMask,
            strictMode = true,
            enabled = true
        )

        // Sunday 2025-06-15
        assertFalse(PolicyEvaluator.isScheduleActiveAt(bedtime, LocalDateTime.of(2025, 6, 15, 22, 29)))
        assertTrue(PolicyEvaluator.isScheduleActiveAt(bedtime, LocalDateTime.of(2025, 6, 15, 22, 30)))
        assertTrue(PolicyEvaluator.isScheduleActiveAt(bedtime, LocalDateTime.of(2025, 6, 15, 23, 59)))

        // Monday 2025-06-16 early morning (yesterday was Sunday -> in mask!)
        assertTrue(PolicyEvaluator.isScheduleActiveAt(bedtime, LocalDateTime.of(2025, 6, 16, 0, 0)))
        assertTrue(PolicyEvaluator.isScheduleActiveAt(bedtime, LocalDateTime.of(2025, 6, 16, 6, 59)))
        assertFalse(PolicyEvaluator.isScheduleActiveAt(bedtime, LocalDateTime.of(2025, 6, 16, 7, 0)))

        // Monday night (Monday NOT in mask) and Tuesday morning (yesterday was Monday -> NOT in mask)
        assertFalse(PolicyEvaluator.isScheduleActiveAt(bedtime, LocalDateTime.of(2025, 6, 16, 23, 0)))
        assertFalse(PolicyEvaluator.isScheduleActiveAt(bedtime, LocalDateTime.of(2025, 6, 17, 2, 0)))

        // End millis during evening part (23:00 -> 07:00 = 8 hours = 480 min)
        assertEquals(
            baseNowMillis + 480 * 60_000L,
            PolicyEvaluator.scheduleEndMillis(bedtime, LocalDateTime.of(2025, 6, 15, 23, 0), baseNowMillis)
        )
        // End millis during morning part (02:30 -> 07:00 = 4.5 hours = 270 min)
        assertEquals(
            baseNowMillis + 270 * 60_000L,
            PolicyEvaluator.scheduleEndMillis(bedtime, LocalDateTime.of(2025, 6, 16, 2, 30), baseNowMillis)
        )
    }

    @Test
    fun scheduleEvaluation_strictBlocksDespiteNormalUnlock_normalAllowsWithUnlock() {
        val strictBedtime = ScheduleEntity(
            id = 3L,
            name = "Bedtime Lock",
            startHour = 22,
            startMinute = 30,
            endHour = 7,
            endMinute = 0,
            daysOfWeekMask = 0b1111111,
            strictMode = true,
            enabled = true
        )
        val lateNight = LocalDateTime.of(2025, 6, 16, 23, 15)

        val strictDecision = PolicyEvaluator.evaluate(
            baseContext(
                nowDateTime = lateNight,
                schedules = listOf(strictBedtime),
                hasActiveNormalUnlock = true
            )
        )
        assertTrue(strictDecision is PolicyDecision.HardBlock)
        val block = strictDecision as PolicyDecision.HardBlock
        assertEquals(BlockReason.SCHEDULE, block.reason)
        assertTrue(block.strictMode)
        assertEquals("Bedtime Lock", block.title)

        val normalSchedule = strictBedtime.copy(strictMode = false)
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(
                baseContext(
                    nowDateTime = lateNight,
                    schedules = listOf(normalSchedule),
                    hasActiveNormalUnlock = true
                )
            )
        )
    }

    // -------------------------------------------------------------------------
    // 4. Mihon Quick Block
    // -------------------------------------------------------------------------

    @Test
    fun mihonQuickBlock_hardBlocksUnlessTemporarilyUnlocked() {
        val mihonPkg = "app.mihon"
        val mihonRule = monitoredApp(
            packageName = mihonPkg,
            displayName = "Mihon",
            quickBlocked = true,
            mindfulPauseEnabled = true
        )

        val blocked = PolicyEvaluator.evaluate(
            baseContext(
                packageName = mihonPkg,
                monitoredApps = mapOf(mihonPkg to mihonRule),
                hasActiveNormalUnlock = false
            )
        )
        assertTrue(blocked is PolicyDecision.HardBlock)
        val hardBlock = blocked as PolicyDecision.HardBlock
        assertEquals(BlockReason.QUICK_BLOCK, hardBlock.reason)
        assertEquals("Mihon is Shielded", hardBlock.title)
        assertFalse(hardBlock.strictMode)

        val unlocked = PolicyEvaluator.evaluate(
            baseContext(
                packageName = mihonPkg,
                monitoredApps = mapOf(mihonPkg to mihonRule),
                hasActiveNormalUnlock = true
            )
        )
        assertEquals(PolicyDecision.Allow, unlocked)
    }

    // -------------------------------------------------------------------------
    // 5. Daily Time Limit
    // -------------------------------------------------------------------------

    @Test
    fun dailyTimeLimit_blocksAtOrAboveQuota_andAllowsBelowOrWithNormalUnlock() {
        val rule = monitoredApp(dailyTimeLimitMinutes = 30, mindfulPauseEnabled = false)
        val apps = mapOf(rule.packageName to rule)

        // Below quota -> Allow
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(baseContext(monitoredApps = apps, todayUsedMinutes = 29))
        )

        // At quota -> HardBlock
        val atLimit = PolicyEvaluator.evaluate(baseContext(monitoredApps = apps, todayUsedMinutes = 30))
        assertTrue(atLimit is PolicyDecision.HardBlock)
        assertEquals(BlockReason.DAILY_TIME_LIMIT, (atLimit as PolicyDecision.HardBlock).reason)
        assertFalse(atLimit.strictMode)

        // Above quota with active normal unlock -> Allow
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(
                baseContext(monitoredApps = apps, todayUsedMinutes = 45, hasActiveNormalUnlock = true)
            )
        )
    }

    // -------------------------------------------------------------------------
    // 6. Daily Open Limit
    // -------------------------------------------------------------------------

    @Test
    fun dailyOpenLimit_blocksStrictlyAboveQuota_andAllowsAtQuotaOrWithNormalUnlock() {
        val rule = monitoredApp(dailyOpenLimit = 5, mindfulPauseEnabled = false)
        val apps = mapOf(rule.packageName to rule)

        // Up to and including 5 opens -> Allow
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(baseContext(monitoredApps = apps, todayOpenCount = 5))
        )

        // 6th open exceeds limit -> HardBlock
        val overLimit = PolicyEvaluator.evaluate(baseContext(monitoredApps = apps, todayOpenCount = 6))
        assertTrue(overLimit is PolicyDecision.HardBlock)
        assertEquals(BlockReason.DAILY_OPEN_LIMIT, (overLimit as PolicyDecision.HardBlock).reason)
        assertFalse(overLimit.strictMode)

        // With active normal unlock -> Allow
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(
                baseContext(monitoredApps = apps, todayOpenCount = 8, hasActiveNormalUnlock = true)
            )
        )
    }

    // -------------------------------------------------------------------------
    // 7. Fast Awareness Pause & Cooldown
    // -------------------------------------------------------------------------

    @Test
    fun fastAwarenessPause_triggersDuringNormalHours_andRespectsCooldown() {
        val rule = monitoredApp(
            packageName = "com.google.android.youtube",
            displayName = "YouTube",
            mindfulPauseEnabled = true
        )
        val apps = mapOf(rule.packageName to rule)

        // First open (todayOpenCount=0 coerces to 1)
        val pause = PolicyEvaluator.evaluate(
            baseContext(
                packageName = rule.packageName,
                monitoredApps = apps,
                todayOpenCount = 0,
                todayUsedMinutes = 12,
                hasPauseCooldown = false
            )
        )
        assertTrue(pause is PolicyDecision.FastAwarenessPause)
        val pauseDecision = pause as PolicyDecision.FastAwarenessPause
        assertEquals(rule.packageName, pauseDecision.packageName)
        assertEquals("YouTube", pauseDecision.appName)
        assertEquals(1, pauseDecision.todayOpenCount)
        assertEquals(12, pauseDecision.todayUsedMinutes)

        // Cooldown active -> Allow without re-triggering pause
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(
                baseContext(
                    packageName = rule.packageName,
                    monitoredApps = apps,
                    todayOpenCount = 3,
                    todayUsedMinutes = 12,
                    hasPauseCooldown = true
                )
            )
        )

        // Mindful pause disabled -> Allow
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(
                baseContext(
                    packageName = rule.packageName,
                    monitoredApps = mapOf(rule.packageName to rule.copy(mindfulPauseEnabled = false)),
                    hasPauseCooldown = false
                )
            )
        )
    }

    // -------------------------------------------------------------------------
    // 8. Strict Mode Settings Tamper Guard
    // -------------------------------------------------------------------------

    @Test
    fun strictTamperGuard_blocksBePresentAppInfoAccessibilityAndUninstall_allowsNormalWifiSettings() {
        val strictSession = FocusSessionEntity(
            id = 77L,
            label = "Strict Exam Prep",
            startTimeMillis = baseNowMillis - 60_000L,
            plannedEndTimeMillis = baseNowMillis + 1_800_000L,
            strictMode = true,
            status = FocusSessionEntity.STATUS_ACTIVE
        )

        // 1. BePresent App Info in Settings -> BLOCKED
        val appInfoDecision = PolicyEvaluator.evaluate(
            baseContext(
                packageName = "com.android.settings",
                activeFocusSession = strictSession,
                visibleWindowTextLower = "app info bepresent local force stop notifications"
            )
        )
        assertTrue(appInfoDecision is PolicyDecision.HardBlock)
        assertEquals(BlockReason.STRICT_TAMPER_GUARD, (appInfoDecision as PolicyDecision.HardBlock).reason)
        assertTrue(appInfoDecision.strictMode)
        assertEquals(77L, appInfoDecision.focusSessionId)

        // 2. Samsung Settings -> Accessibility -> Installed apps -> BLOCKED
        val accessibilityDecision = PolicyEvaluator.evaluate(
            baseContext(
                packageName = "com.samsung.android.settings",
                activeFocusSession = strictSession,
                visibleWindowTextLower = "accessibility installed apps services"
            )
        )
        assertTrue(accessibilityDecision is PolicyDecision.HardBlock)
        assertEquals(BlockReason.STRICT_TAMPER_GUARD, (accessibilityDecision as PolicyDecision.HardBlock).reason)

        // 3. Package Installer uninstalling BePresent -> BLOCKED
        val uninstallDecision = PolicyEvaluator.evaluate(
            baseContext(
                packageName = "com.google.android.packageinstaller",
                activeFocusSession = strictSession,
                visibleWindowTextLower = "do you want to uninstall bepresent local?"
            )
        )
        assertTrue(uninstallDecision is PolicyDecision.HardBlock)
        assertEquals(BlockReason.STRICT_TAMPER_GUARD, (uninstallDecision as PolicyDecision.HardBlock).reason)

        // 4. Normal Wi-Fi Settings -> ALLOWED
        val wifiDecision = PolicyEvaluator.evaluate(
            baseContext(
                packageName = "com.android.settings",
                activeFocusSession = strictSession,
                visibleWindowTextLower = "connections wi-fi home_5g bluetooth airplane mode"
            )
        )
        assertEquals(PolicyDecision.Allow, wifiDecision)

        // 5. Normal Display / Sound Settings -> ALLOWED
        val displayDecision = PolicyEvaluator.evaluate(
            baseContext(
                packageName = "com.samsung.android.settings",
                activeFocusSession = strictSession,
                visibleWindowTextLower = "display brightness adaptive motion smoothness dark mode"
            )
        )
        assertEquals(PolicyDecision.Allow, displayDecision)
    }

    @Test
    fun strictTamperGuard_alsoActivatesFromStrictSchedule_andIsInactiveDuringNormalFocus() {
        val strictSchedule = ScheduleEntity(
            id = 5L,
            name = "Strict Night",
            startHour = 22,
            startMinute = 0,
            endHour = 6,
            endMinute = 0,
            daysOfWeekMask = 0b1111111,
            strictMode = true,
            enabled = true
        )
        val night = LocalDateTime.of(2025, 6, 16, 23, 0)

        assertNotNull(PolicyEvaluator.activeStrictSource(baseNowMillis, night, null, listOf(strictSchedule)))

        val scheduleTamper = PolicyEvaluator.evaluate(
            baseContext(
                packageName = "com.android.settings",
                nowDateTime = night,
                schedules = listOf(strictSchedule),
                visibleWindowTextLower = "bepresent local device admin deactivate"
            )
        )
        assertTrue(scheduleTamper is PolicyDecision.HardBlock)
        assertEquals(BlockReason.STRICT_TAMPER_GUARD, (scheduleTamper as PolicyDecision.HardBlock).reason)

        // Normal (non-strict) focus session should NOT trigger tamper guard
        val normalSession = FocusSessionEntity(
            id = 8L,
            label = "Gentle Focus",
            startTimeMillis = baseNowMillis - 60_000L,
            plannedEndTimeMillis = baseNowMillis + 600_000L,
            strictMode = false,
            status = FocusSessionEntity.STATUS_ACTIVE
        )
        assertNull(PolicyEvaluator.activeStrictSource(baseNowMillis, mondayNoon, normalSession, emptyList()))
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(
                baseContext(
                    packageName = "com.android.settings",
                    activeFocusSession = normalSession,
                    visibleWindowTextLower = "app info bepresent local uninstall"
                )
            )
        )
    }

    @Test
    fun precedence_focusSessionOverridesQuickBlockAndLimits() {
        val rule = monitoredApp(
            quickBlocked = true,
            dailyTimeLimitMinutes = 10,
            dailyOpenLimit = 1,
            mindfulPauseEnabled = true
        )
        val session = FocusSessionEntity(
            id = 50L,
            label = "Priority Check",
            startTimeMillis = baseNowMillis - 10_000L,
            plannedEndTimeMillis = baseNowMillis + 600_000L,
            strictMode = false,
            status = FocusSessionEntity.STATUS_ACTIVE
        )

        val decision = PolicyEvaluator.evaluate(
            baseContext(
                monitoredApps = mapOf(rule.packageName to rule),
                activeFocusSession = session,
                todayUsedMinutes = 90,
                todayOpenCount = 20
            )
        )
        assertTrue(decision is PolicyDecision.HardBlock)
        assertEquals(BlockReason.FOCUS_SESSION, (decision as PolicyDecision.HardBlock).reason)
    }
}
