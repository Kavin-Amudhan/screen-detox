# BePresent

A 100% local, privacy-first native Android screen-detox app built with Kotlin and Jetpack Compose for Android 15+ (tuned for the Samsung Galaxy A17 6.7" 90Hz Super AMOLED display).

## Privacy & Banking Safety First

- **Zero network access**: No `INTERNET` permission, no accounts, no cloud sync, and no analytics or telemetry.
- **100% GPay & UPI safe**: Uses zero `AccessibilityService` and zero `DeviceAdmin`. App monitoring runs through a whisper-quiet `UsageStatsManager` foreground service (`AppGuardService`, idle when screen is off), paired with `BankingSafetyFilter` so GPay, PhonePe, Paytm, BHIM, CRED, Samsung Pay, banking apps, WhatsApp, Settings, and dialers are never intercepted or shown in the app picker.
- **On-device storage**: All rules, daily usage snapshots, and pause history stay locally in Room SQLite and Preferences DataStore (`android:allowBackup="false"`).

## Key Features

- **Mindful Breathing Pause (8 × 8s)**: Before opening any guarded app, BePresent guides you through 8 inhale/exhale cycles (8 seconds each, configurable in Settings) with subtle haptics and keep-screen-on support.
- **Daily Time & Open Limits**: Pre-seeded defaults out of the box — Instagram (45m / 10 opens), YouTube (45m / 10 opens), Mihon (60m / 10 opens), and Reddit (45m / 10 opens) — editable in 3 taps with a searchable, banking-filtered app picker.
- **2-Minute Wait → 5-Minute Temporary Pass**: Once a daily time or open limit is reached, waiting uninterrupted for 2 minutes unlocks 5 extra minutes before BePresent automatically intercepts again.
- **Warm Obsidian 3-Tab UI**:
  - **Home**: Present Score presence ring, daily screen-time goal bar, live guarded-app limit progress, and top-right Settings.
  - **Apps**: Plain-English guarded app list with preset time/open chips and breathing toggle.
  - **Stats**: Today / 7-Day / 30-Day interactive usage charts, pickups, stayed-present count, streaks, and top apps.
  - **Settings**: 4 plain-English cards for Protection, Breathing Wait, Daily Screen Goal, and Appearance (Dark / Light / Auto).
- **Glance Home-Screen Widget**: Minimalist obsidian Jetpack Glance widget displaying today's screen time, Present Score, streak, and guarded app count.

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose (Material 3), Navigation Compose, Jetpack Glance
- **Data & Background**: Room (KSP), Preferences DataStore, WorkManager, Kotlinx Serialization
- **Android APIs**: `UsageStatsManager`, `ForegroundService` (`specialUse`), `SYSTEM_ALERT_WINDOW`
- **SDK Targets**: `compileSdk 35`, `targetSdk 35`, `minSdk 26`

## Building Locally

Requires **JDK 21** and Android SDK 35 configured in `local.properties` (`sdk.dir=...`, excluded from Git).

```powershell
# Run unit tests
.\gradlew.bat testDebugUnitTest --no-daemon

# Build debug APK
.\gradlew.bat assembleDebug --no-daemon

# Build release APK (signed automatically if local-release.jks is present locally; never committed)
.\gradlew.bat assembleRelease --no-daemon
```
