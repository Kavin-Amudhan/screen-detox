package com.bepresent.local

import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.engine.BankingSafetyFilter
import com.bepresent.local.engine.PolicyContext
import com.bepresent.local.engine.PolicyDecision
import com.bepresent.local.engine.PolicyEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BankingSafetyFilterTest {

    @Test
    fun protectedPaymentBankingAndSystemApps_areAlwaysProtectedAndAllowedByEvaluator() {
        val protectedApps = listOf(
            // UPI & Payment wallets
            "com.google.android.apps.nbu.paisa.user" to "Google Pay",
            "com.google.android.apps.walletnfcrel" to "Google Wallet",
            "com.phonepe.app" to "PhonePe",
            "net.one97.paytm" to "Paytm",
            "in.org.npci.upiapp" to "BHIM",
            "com.dreamplug.androidapp" to "CRED",
            "com.samsung.android.spay" to "Samsung Pay",
            "com.samsung.android.samsungpay.gear" to "Samsung Pay Watch",
            // Indian banks & finance
            "com.snapwork.hdfc" to "HDFC Bank",
            "com.sbi.lotusintouch" to "YONO SBI",
            "com.sbi.SBIFreedomPlus" to "YONO Lite SBI",
            "com.csam.icici.bank.imobile" to "iMobile Pay",
            "com.axis.mobile" to "Axis Mobile",
            "com.msf.kbank.mobile" to "Kotak Bank",
            "com.zerodha.kite3" to "Kite",
            "com.nextbillion.groww" to "Groww",
            // Messaging, Settings, Phone, System, Launchers, Self
            "com.whatsapp" to "WhatsApp",
            "com.android.settings" to "Settings",
            "com.samsung.android.settings" to "Settings",
            "com.android.dialer" to "Phone",
            "com.samsung.android.dialer" to "Phone",
            "com.google.android.dialer" to "Phone",
            "com.android.emergency" to "Emergency",
            "com.sec.android.app.clockpackage" to "Clock",
            "com.sec.android.app.camera" to "Camera",
            "com.sec.android.app.launcher" to "One UI Home",
            "com.google.android.apps.nexuslauncher" to "Pixel Launcher",
            "com.bepresent.local" to "BePresent"
        )

        for ((pkg, label) in protectedApps) {
            assertTrue(
                "Expected $pkg ($label) to be protected",
                BankingSafetyFilter.isProtectedApp(pkg, label)
            )

            val aggressiveRule = MonitoredAppEntity(
                packageName = pkg,
                displayName = label,
                isDistracting = true,
                mindfulPauseEnabled = true,
                dailyTimeLimitMinutes = 1,
                dailyOpenLimit = 1,
                alwaysExempt = false
            )
            val decision = PolicyEvaluator.evaluate(
                PolicyContext(
                    packageName = pkg,
                    monitoredApps = mapOf(pkg to aggressiveRule),
                    todayUsedMinutes = 90,
                    todayOpenCount = 50
                )
            )
            assertEquals("Expected Allow for protected app $pkg", PolicyDecision.Allow, decision)
        }
    }

    @Test
    fun dynamicLaunchersAndUnknownBankingKeywords_areProtected() {
        val customLaunchers = setOf("com.teslacoilsw.launcher", "bitpit.launcher")
        assertTrue(BankingSafetyFilter.isProtectedApp("com.teslacoilsw.launcher", "Nova Launcher", customLaunchers))
        assertTrue(BankingSafetyFilter.isProtectedApp("bitpit.launcher", "Niagara", customLaunchers))

        // Unknown regional banking, UPI, wallet & authenticator apps caught by keyword/token rules
        assertTrue(BankingSafetyFilter.isProtectedApp("com.canarabank.mobility", "Canara ai1"))
        assertTrue(BankingSafetyFilter.isProtectedApp("in.org.custom.fastupi", "FastUPI"))
        assertTrue(BankingSafetyFilter.isProtectedApp("com.example.digitalwallet", "My Wallet"))
        assertTrue(BankingSafetyFilter.isProtectedApp("com.example.auth", "Bank Authenticator"))
        assertTrue(BankingSafetyFilter.isProtectedApp("com.example.app", "UPI Payments"))
        assertTrue(BankingSafetyFilter.isProtectedApp("com.example.sbiapp", "SBI Cards"))
        assertTrue(BankingSafetyFilter.isProtectedApp("com.example.razorpay", "Checkout"))
        assertTrue(BankingSafetyFilter.isProtectedApp("   "))
    }

    @Test
    fun defaultGuardedDistractingApps_areNeverBlockedBySafetyFilter() {
        val guardedApps = listOf(
            "com.instagram.android" to "Instagram",
            "com.google.android.youtube" to "YouTube",
            "app.mihon" to "Mihon",
            "com.reddit.frontpage" to "Reddit",
            "eu.kanade.tachiyomi" to "Tachiyomi",
            "com.zhiliaoapp.musically" to "TikTok",
            "com.twitter.android" to "X",
            "com.snapchat.android" to "Snapchat",
            "com.netflix.mediaclient" to "Netflix"
        )

        for ((pkg, label) in guardedApps) {
            assertFalse(
                "Expected guarded app $pkg ($label) to NOT be protected by BankingSafetyFilter",
                BankingSafetyFilter.isProtectedApp(pkg, label)
            )
        }
    }
}
