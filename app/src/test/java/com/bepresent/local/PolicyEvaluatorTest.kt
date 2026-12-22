package com.bepresent.local

import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.engine.BankingSafetyFilter
import com.bepresent.local.engine.LimitReason
import com.bepresent.local.engine.PolicyContext
import com.bepresent.local.engine.PolicyDecision
import com.bepresent.local.engine.PolicyEvaluator
import com.bepresent.local.engine.RuntimeSessionState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PolicyEvaluatorTest {

    private val baseNowMillis = 1_750_000_000_000L

    @Before
    fun setUp() {
        RuntimeSessionState.clearAll()
        RuntimeSessionState.setGuardRunning(false)
    }

    @After
    fun tearDown() {
        RuntimeSessionState.clearAll()
        RuntimeSessionState.setGuardRunning(false)
    }

    private fun guardedApp(
        packageName: String = "com.instagram.android",
        displayName: String = "Instagram",
        dailyTimeLimitMinutes: Int = 45,
        dailyOpenLimit: Int = 10,
        mindfulPauseEnabled: Boolean = true,
        alwaysExempt: Boolean = false
    ) = MonitoredAppEntity(
        packageName = packageName,
        displayName = displayName,
        quickBlocked = false,
        isDistracting = true,
        mindfulPauseEnabled = mindfulPauseEnabled,
        dailyTimeLimitMinutes = dailyTimeLimitMinutes,
        dailyOpenLimit = dailyOpenLimit,
        doomscrollNudgeMinutes = 0,
        alwaysExempt = alwaysExempt,
        createdAtMillis = baseNowMillis - 86_400_000L
    )

    private fun baseContext(
        packageName: String = "com.instagram.android",
        nowMillis: Long = baseNowMillis,
        monitoredApps: Map<String, MonitoredAppEntity> = mapOf(
            "com.instagram.android" to guardedApp()
        ),
        todayUsedMinutes: Int = 0,
        todayOpenCount: Int = 0,
        hasActiveTempAccess: Boolean = false,
        isSessionApproved: Boolean = false,
        launcherPackages: Set<String> = setOf("com.sec.android.app.launcher")
    ) = PolicyContext(
        packageName = packageName,
        nowMillis = nowMillis,
        monitoredApps = monitoredApps,
        todayUsedMinutes = todayUsedMinutes,
        todayOpenCount = todayOpenCount,
        hasActiveTempAccess = hasActiveTempAccess,
        isSessionApproved = isSessionApproved,
        launcherPackages = launcherPackages,
        selfPackageName = "com.bepresent.local"
    )

    // -------------------------------------------------------------------------
    // 1. BankingSafetyFilter: GPay, UPI, Banking, System, and Self Hard Safety
    // -------------------------------------------------------------------------

    @Test
    fun bankingSafetyFilter_protectsGPayUpiBanksAndEssentialSystemApps() {
        val mustBeProtected = listOf(
            "com.google.android.apps.nbu.paisa.user" to "Google Pay",
            "com.google.android.apps.walletnfcrel" to "Google Wallet",
            "com.phonepe.app" to "PhonePe",
            "net.one97.paytm" to "Paytm",
            "in.org.npci.upiapp" to "BHIM",
            "com.dreamplug.androidapp" to "CRED",
            "com.samsung.android.spay" to "Samsung Wallet",
            "com.sbi.lotusintouch" to "YONO SBI",
            "com.snapwork.hdfc" to "HDFC Bank",
            "com.csam.icici.bank.imobile" to "iMobile Pay",
            "com.axis.mobile" to "Axis Mobile",
            "com.msf.kbank.mobile" to "Kotak Bank",
            "com.zerodha.kite3" to "Kite",
            "com.nextbillion.groww" to "Groww",
            "com.whatsapp" to "WhatsApp",
            "com.android.settings" to "Settings",
            "com.samsung.android.settings" to "Settings",
            "com.samsung.android.dialer" to "Phone",
            "com.android.emergency" to "Emergency",
            "com.sec.android.app.clockpackage" to "Clock",
            "com.sec.android.app.camera" to "Camera",
            "com.sec.android.app.launcher" to "One UI Home",
            "com.bepresent.local" to "BePresent"
        )

        for ((pkg, label) in mustBeProtected) {
            assertTrue(
                "Expected $pkg ($label) to be protected by BankingSafetyFilter",
                BankingSafetyFilter.isProtectedApp(pkg, label)
            )

            // Even if erroneously present in monitoredApps with strict 1m/1-open limits, evaluator MUST Allow
            val ctx = baseContext(
                packageName = pkg,
                monitoredApps = mapOf(
                    pkg to guardedApp(
                        packageName = pkg,
                        displayName = label,
                        dailyTimeLimitMinutes = 1,
                        dailyOpenLimit = 1,
                        mindfulPauseEnabled = true
                    )
                ),
                todayUsedMinutes = 120,
                todayOpenCount = 50
            )
            assertEquals("Expected Allow for protected app $pkg", PolicyDecision.Allow, PolicyEvaluator.evaluate(ctx))
        }
    }

    @Test
    fun bankingSafetyFilter_detectsUnknownFinanceAndUpiAppsByKeywords_withoutFalsePositives() {
        // Keyword / token matches for unknown banking & payment apps
        assertTrue(BankingSafetyFilter.isProtectedApp("com.bob.mobilebanking", "bob World"))
        assertTrue(BankingSafetyFilter.isProtectedApp("in.custom.superupi", "SuperPay"))
        assertTrue(BankingSafetyFilter.isProtectedApp("com.example.app", "My UPI Wallet"))
        assertTrue(BankingSafetyFilter.isProtectedApp("com.example.totp", "2FA Authenticator"))
        assertTrue(BankingSafetyFilter.isProtectedApp("com.example.fin", "NetBanking"))
        assertTrue(BankingSafetyFilter.isProtectedApp("com.custom.launcher", "Nova", setOf("com.custom.launcher")))
        assertTrue(BankingSafetyFilter.isProtectedApp(""))

        // Guarded distracting apps MUST NOT be false-positived
        val guardedApps = listOf(
            "com.instagram.android" to "Instagram",
            "com.google.android.youtube" to "YouTube",
            "app.mihon" to "Mihon",
            "com.reddit.frontpage" to "Reddit",
            "com.zhiliaoapp.musically" to "TikTok",
            "com.twitter.android" to "X",
            "com.netflix.mediaclient" to "Netflix"
        )
        for ((pkg, label) in guardedApps) {
            assertFalse(
                "Did not expect $pkg ($label) to be blocked by BankingSafetyFilter",
                BankingSafetyFilter.isProtectedApp(pkg, label)
            )
        }
    }

    // -------------------------------------------------------------------------
    // 2. Unmonitored & Exempt Apps
    // -------------------------------------------------------------------------

    @Test
    fun unmonitoredOrAlwaysExemptApp_isAllowed() {
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(baseContext(packageName = "com.example.notes"))
        )

        val exemptRule = guardedApp(
            packageName = "com.example.reader",
            displayName = "Reader",
            dailyTimeLimitMinutes = 10,
            dailyOpenLimit = 2,
            alwaysExempt = true
        )
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(
                baseContext(
                    packageName = exemptRule.packageName,
                    monitoredApps = mapOf(exemptRule.packageName to exemptRule),
                    todayUsedMinutes = 90,
                    todayOpenCount = 20
                )
            )
        )
    }

    // -------------------------------------------------------------------------
    // 3. Daily Time Limit & 5-Minute Temporary Access
    // -------------------------------------------------------------------------

    @Test
    fun dailyTimeLimit_blocksAtOrAboveQuota_andAllowsDuringActiveTempAccess() {
        val mihon = guardedApp(
            packageName = "app.mihon",
            displayName = "Mihon",
            dailyTimeLimitMinutes = 60,
            dailyOpenLimit = 10
        )
        val apps = mapOf(mihon.packageName to mihon)

        // Under 60m -> BreathingPause
        val below = PolicyEvaluator.evaluate(
            baseContext(packageName = mihon.packageName, monitoredApps = apps, todayUsedMinutes = 59, todayOpenCount = 4)
        )
        assertTrue(below is PolicyDecision.BreathingPause)

        // At 60m -> LimitReached(DAILY_TIME_LIMIT)
        val atLimit = PolicyEvaluator.evaluate(
            baseContext(packageName = mihon.packageName, monitoredApps = apps, todayUsedMinutes = 60, todayOpenCount = 4)
        )
        assertTrue(atLimit is PolicyDecision.LimitReached)
        val limitDecision = atLimit as PolicyDecision.LimitReached
        assertEquals(LimitReason.DAILY_TIME_LIMIT, limitDecision.reason)
        assertEquals(60, limitDecision.todayUsedMinutes)
        assertEquals(60, limitDecision.timeLimitMinutes)
        assertEquals(4, limitDecision.todayOpenCount)
        assertEquals(10, limitDecision.openLimit)

        // Active 5-minute temporary access after 2-minute wait -> Allow
        val tempAllowed = PolicyEvaluator.evaluate(
            baseContext(
                packageName = mihon.packageName,
                monitoredApps = apps,
                todayUsedMinutes = 65,
                todayOpenCount = 12,
                hasActiveTempAccess = true
            )
        )
        assertEquals(PolicyDecision.Allow, tempAllowed)
    }

    @Test
    fun dailyTimeLimit_stillBlocksEvenIfForegroundSessionWasApproved() {
        // Simulates live 15s background check while user is inside an approved Instagram session and crosses 45m
        val insta = guardedApp(
            packageName = "com.instagram.android",
            displayName = "Instagram",
            dailyTimeLimitMinutes = 45,
            dailyOpenLimit = 10
        )
        val decision = PolicyEvaluator.evaluate(
            baseContext(
                packageName = insta.packageName,
                monitoredApps = mapOf(insta.packageName to insta),
                todayUsedMinutes = 45,
                todayOpenCount = 3,
                isSessionApproved = true,
                hasActiveTempAccess = false
            )
        )
        assertTrue(decision is PolicyDecision.LimitReached)
        assertEquals(LimitReason.DAILY_TIME_LIMIT, (decision as PolicyDecision.LimitReached).reason)
    }

    // -------------------------------------------------------------------------
    // 4. Daily Open Limit & Precedence
    // -------------------------------------------------------------------------

    @Test
    fun dailyOpenLimit_blocksAtOrAboveQuota_andAllowsBelowOrWithTempAccess() {
        val reddit = guardedApp(
            packageName = "com.reddit.frontpage",
            displayName = "Reddit",
            dailyTimeLimitMinutes = 45,
            dailyOpenLimit = 10
        )
        val apps = mapOf(reddit.packageName to reddit)

        // 9 opens used (< 10) -> BreathingPause
        val ninth = PolicyEvaluator.evaluate(
            baseContext(packageName = reddit.packageName, monitoredApps = apps, todayUsedMinutes = 20, todayOpenCount = 9)
        )
        assertTrue(ninth is PolicyDecision.BreathingPause)

        // 10 opens already used (>= 10) -> LimitReached(DAILY_OPEN_LIMIT)
        val tenth = PolicyEvaluator.evaluate(
            baseContext(packageName = reddit.packageName, monitoredApps = apps, todayUsedMinutes = 20, todayOpenCount = 10)
        )
        assertTrue(tenth is PolicyDecision.LimitReached)
        val limitDecision = tenth as PolicyDecision.LimitReached
        assertEquals(LimitReason.DAILY_OPEN_LIMIT, limitDecision.reason)
        assertEquals(10, limitDecision.todayOpenCount)
        assertEquals(10, limitDecision.openLimit)

        // Temp access allows temporarily
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(
                baseContext(
                    packageName = reddit.packageName,
                    monitoredApps = apps,
                    todayUsedMinutes = 20,
                    todayOpenCount = 11,
                    hasActiveTempAccess = true
                )
            )
        )
    }

    @Test
    fun precedence_timeLimitBeatsOpenLimit_andZeroLimitsDisableChecks() {
        val youtube = guardedApp(
            packageName = "com.google.android.youtube",
            displayName = "YouTube",
            dailyTimeLimitMinutes = 45,
            dailyOpenLimit = 10
        )
        val bothHit = PolicyEvaluator.evaluate(
            baseContext(
                packageName = youtube.packageName,
                monitoredApps = mapOf(youtube.packageName to youtube),
                todayUsedMinutes = 50,
                todayOpenCount = 15
            )
        )
        assertTrue(bothHit is PolicyDecision.LimitReached)
        assertEquals(LimitReason.DAILY_TIME_LIMIT, (bothHit as PolicyDecision.LimitReached).reason)

        // Unlimited (0m, 0 opens) with mindful pause disabled -> Allow
        val unlimited = youtube.copy(
            dailyTimeLimitMinutes = 0,
            dailyOpenLimit = 0,
            mindfulPauseEnabled = false
        )
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(
                baseContext(
                    packageName = unlimited.packageName,
                    monitoredApps = mapOf(unlimited.packageName to unlimited),
                    todayUsedMinutes = 500,
                    todayOpenCount = 100
                )
            )
        )
    }

    // -------------------------------------------------------------------------
    // 5. Mindful Breathing Pause & Session Approval
    // -------------------------------------------------------------------------

    @Test
    fun breathingPause_triggersWhenUnapproved_andAllowsWhenSessionApprovedOrDisabled() {
        val insta = guardedApp(
            packageName = "com.instagram.android",
            displayName = "Instagram",
            dailyTimeLimitMinutes = 45,
            dailyOpenLimit = 10,
            mindfulPauseEnabled = true
        )
        val apps = mapOf(insta.packageName to insta)

        val pause = PolicyEvaluator.evaluate(
            baseContext(
                packageName = insta.packageName,
                monitoredApps = apps,
                todayUsedMinutes = 18,
                todayOpenCount = 4,
                isSessionApproved = false
            )
        )
        assertTrue(pause is PolicyDecision.BreathingPause)
        val bp = pause as PolicyDecision.BreathingPause
        assertEquals("com.instagram.android", bp.packageName)
        assertEquals("Instagram", bp.appName)
        assertEquals(4, bp.todayOpenCount)
        assertEquals(10, bp.openLimit)
        assertEquals(18, bp.todayUsedMinutes)
        assertEquals(45, bp.timeLimitMinutes)

        // Approved foreground visit -> Allow
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(
                baseContext(
                    packageName = insta.packageName,
                    monitoredApps = apps,
                    todayUsedMinutes = 18,
                    todayOpenCount = 4,
                    isSessionApproved = true
                )
            )
        )

        // Breathing pause disabled -> Allow
        assertEquals(
            PolicyDecision.Allow,
            PolicyEvaluator.evaluate(
                baseContext(
                    packageName = insta.packageName,
                    monitoredApps = mapOf(insta.packageName to insta.copy(mindfulPauseEnabled = false)),
                    todayUsedMinutes = 18,
                    todayOpenCount = 4,
                    isSessionApproved = false
                )
            )
        )
    }

    // -------------------------------------------------------------------------
    // 6. RuntimeSessionState: Session Approval, 5-Min Temp Access & Open Tracking
    // -------------------------------------------------------------------------

    @Test
    fun runtimeSessionState_tracksApprovedSessionsTempAccessExpiryAndDailyOpens() {
        val pkg = "com.instagram.android"

        // Guard running state
        assertFalse(RuntimeSessionState.isGuardRunning.value)
        RuntimeSessionState.setGuardRunning(true)
        assertTrue(RuntimeSessionState.isGuardRunning.value)

        // Approved session lifecycle
        assertFalse(RuntimeSessionState.isSessionApproved(pkg))
        RuntimeSessionState.approveActiveSession(pkg)
        assertTrue(RuntimeSessionState.isSessionApproved(pkg))
        RuntimeSessionState.clearApprovedSession(pkg)
        assertFalse(RuntimeSessionState.isSessionApproved(pkg))

        RuntimeSessionState.approveActiveSession(pkg)
        RuntimeSessionState.approveActiveSession("app.mihon")
        RuntimeSessionState.clearAllApprovedSessions()
        assertFalse(RuntimeSessionState.isSessionApproved(pkg))
        assertFalse(RuntimeSessionState.isSessionApproved("app.mihon"))

        // 5-minute temporary access expiry
        RuntimeSessionState.grantTempAccess(pkg, minutes = 5)
        val expiry = RuntimeSessionState.tempAccessExpiryMillis(pkg)
        assertNotNull(expiry)
        assertTrue(RuntimeSessionState.hasActiveTempAccess(pkg, nowMillis = expiry!! - 1_000L))
        assertFalse(RuntimeSessionState.hasActiveTempAccess(pkg, nowMillis = expiry + 1L))
        assertNull(RuntimeSessionState.tempAccessExpiryMillis(pkg))

        // Daily local open counter resets cleanly on new dateKey
        assertEquals(0, RuntimeSessionState.getLocalOpenCount(pkg, "2026-12-22"))
        RuntimeSessionState.recordLocalOpen(pkg, "2026-12-22")
        RuntimeSessionState.recordLocalOpen(pkg, "2026-12-22")
        assertEquals(2, RuntimeSessionState.getLocalOpenCount(pkg, "2026-12-22"))
        assertEquals(0, RuntimeSessionState.getLocalOpenCount(pkg, "2026-12-23"))
    }

    @Test
    fun confirmedEntryOpenCounting_stayPresentDoesNotConsumeOpensUntilEntryConfirmed() {
        val pkg = "com.instagram.android"
        val dateKey = "2026-12-22"
        val insta = guardedApp(
            packageName = pkg,
            displayName = "Instagram",
            dailyTimeLimitMinutes = 45,
            dailyOpenLimit = 10,
            mindfulPauseEnabled = true
        )
        val apps = mapOf(pkg to insta)

        // 15 attempts where user taps "Stay Present" (no confirmed entry -> recordLocalOpen NOT called)
        repeat(15) {
            val confirmedOpens = RuntimeSessionState.getLocalOpenCount(pkg, dateKey)
            assertEquals(0, confirmedOpens)
            val decision = PolicyEvaluator.evaluate(
                baseContext(
                    packageName = pkg,
                    monitoredApps = apps,
                    todayUsedMinutes = 5,
                    todayOpenCount = confirmedOpens,
                    isSessionApproved = false
                )
            )
            assertTrue("Stay Present must never consume daily open quota", decision is PolicyDecision.BreathingPause)
        }

        // Now user completes breathing and confirms entry 10 times
        repeat(10) { attemptIndex ->
            val confirmedBefore = RuntimeSessionState.getLocalOpenCount(pkg, dateKey)
            assertEquals(attemptIndex, confirmedBefore)
            val decision = PolicyEvaluator.evaluate(
                baseContext(
                    packageName = pkg,
                    monitoredApps = apps,
                    todayUsedMinutes = 5,
                    todayOpenCount = confirmedBefore,
                    isSessionApproved = false
                )
            )
            assertTrue(decision is PolicyDecision.BreathingPause)
            RuntimeSessionState.recordLocalOpen(pkg, dateKey)
        }

        // 11th launch sees 10 confirmed opens -> hits DAILY_OPEN_LIMIT
        val confirmedOpens = RuntimeSessionState.getLocalOpenCount(pkg, dateKey)
        assertEquals(10, confirmedOpens)
        val blocked = PolicyEvaluator.evaluate(
            baseContext(
                packageName = pkg,
                monitoredApps = apps,
                todayUsedMinutes = 5,
                todayOpenCount = confirmedOpens,
                isSessionApproved = false
            )
        )
        assertTrue(blocked is PolicyDecision.LimitReached)
        assertEquals(LimitReason.DAILY_OPEN_LIMIT, (blocked as PolicyDecision.LimitReached).reason)
    }
}
