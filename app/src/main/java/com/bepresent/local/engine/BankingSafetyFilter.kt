package com.bepresent.local.engine

import java.util.Locale

/**
 * Hard safety filter protecting ALL banking, UPI, payment, finance, wallet,
 * authenticator, and essential system apps from EVER being monitored,
 * intercepted, or shown in the guarded-app picker.
 */
object BankingSafetyFilter {

    private val EXPLICIT_PROTECTED_PACKAGES = setOf(
        // Self
        "com.bepresent.local",

        // UPI, Wallets, Payments & Indian / Global Banking
        "com.google.android.apps.nbu.paisa.user", // Google Pay (GPay)
        "com.google.android.apps.walletnfcrel",   // Google Wallet
        "com.phonepe.app",                        // PhonePe
        "net.one97.paytm",                        // Paytm
        "in.org.npci.upiapp",                     // BHIM UPI
        "com.dreamplug.androidapp",               // CRED
        "com.samsung.android.spay",               // Samsung Pay / Wallet
        "com.samsung.android.samsungpay.gear",
        "com.csam.icici.bank.imobile",            // ICICI iMobile
        "com.sbi.lotusintouch",                   // YONO SBI
        "com.sbi.SBIFreedomPlus",
        "com.snapwork.hdfc",                      // HDFC Bank
        "com.axis.mobile",                        // Axis Mobile
        "com.msf.kbank.mobile",                   // Kotak Bank
        "com.freecharge.android",
        "com.mobikwik_new",
        "com.paypal.android.p2pmobile",
        "com.zerodha.kite3",
        "com.nextbillion.groww",
        "com.whatsapp",

        // Settings, Installers & Security
        "com.android.settings",
        "com.samsung.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.google.android.apps.authenticator2",
        "com.azure.authenticator",
        "com.authy.authy",

        // Phone, Dialer, Telecom, Emergency, Contacts, SMS/OTP
        "com.android.dialer",
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.google.android.dialer",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.android.contacts",
        "com.samsung.android.app.contacts",
        "com.google.android.contacts",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.mms",

        // Clocks, Cameras, SystemUI, Keyboards & Launchers
        "com.sec.android.app.clockpackage",
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.sec.android.app.camera",
        "com.android.camera",
        "com.android.camera2",
        "com.android.systemui",
        "android",
        "com.samsung.android.honeyboard",
        "com.google.android.inputmethod.latin",
        "com.sec.android.app.launcher",
        "com.google.android.apps.nexuslauncher"
    )

    private val SUBSTRING_KEYWORDS = listOf(
        "paisa",
        "gpay",
        "phonepe",
        "paytm",
        "bhim",
        "bank",
        "wallet",
        "spay",
        "razorpay",
        "stripe",
        "paypal",
        "zerodha",
        "groww",
        "hdfc",
        "icici",
        "kotak",
        "finance",
        "payment",
        "authenticator",
        "google pay",
        "samsung pay",
        "netbanking",
        "passbook"
    )

    // Short / boundary-sensitive keywords checked against package segments & words
    private val TOKEN_KEYWORDS = setOf(
        "upi",
        "sbi",
        "axis",
        "cred",
        "kite",
        "cash"
    )

    private val TOKEN_SPLIT_REGEX = Regex("[^a-z0-9]+")

    fun isProtectedApp(
        packageName: String,
        displayName: String = "",
        launcherPackages: Set<String> = emptySet()
    ): Boolean {
        if (packageName.isBlank()) return true
        val pkgLower = packageName.lowercase(Locale.US)
        if (pkgLower in EXPLICIT_PROTECTED_PACKAGES) return true
        if (packageName in launcherPackages) return true

        val labelLower = displayName.lowercase(Locale.US)

        if (SUBSTRING_KEYWORDS.any { kw -> pkgLower.contains(kw) || labelLower.contains(kw) }) {
            return true
        }

        val tokens = (pkgLower.split(TOKEN_SPLIT_REGEX) + labelLower.split(TOKEN_SPLIT_REGEX))
            .filter { it.isNotEmpty() }

        return tokens.any { token ->
            token in TOKEN_KEYWORDS ||
                token.startsWith("upi") ||
                token.endsWith("upi") ||
                token.startsWith("sbi") ||
                token.startsWith("kite") ||
                token.startsWith("cash") ||
                token.endsWith("cash")
        }
    }
}
