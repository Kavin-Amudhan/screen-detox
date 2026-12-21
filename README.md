# BePresent Local

A 100% local, privacy-first native Android screen-detox app built with Kotlin and Jetpack Compose for Android 15 (tuned for the Samsung Galaxy A17 6.7" 90Hz Super AMOLED display).

## Privacy First

- **Zero network access**: No `INTERNET` permission, no accounts, no cloud sync, and no analytics or telemetry.
- **On-device storage**: All rules, schedules, focus sessions, and usage snapshots live locally in Room SQLite and Preferences DataStore (`android:allowBackup="false"`).
- **Local JSON backups**: Export and import your configuration manually using Android's system document picker.

## Key Features

- **Present Score & Streaks**: Live daily Present Score (0–100) rendered in a Warm Obsidian OLED presence ring, daily goal tracking, and consecutive-day streaks.
- **Focus Sessions & Toggleable Strict Mode**:
  - Normal focus sessions with configurable temporary-unlock delay.
  - Strict Mode sessions with Settings tamper guard, optional Device Admin uninstall protection, and a high-friction emergency escape hatch (uninterrupted 2-minute wait + manual verbatim phrase entry).
- **Quick Shields & Short-Form Blockers**: One-tap Mihon Quick Block, Instagram Reels Blocker, and YouTube Shorts Blocker.
- **Per-App Limits & Mindful Breathing Pause**: Daily time limits, daily open limits, continuous doomscrolling nudges, and a configurable 8-cycle × 8-second guided inhale/exhale breathing pause with subtle haptics before opening distracting apps.
- **Recurring Schedules**: Day-of-week schedules with overnight wrap-around support (e.g., Bedtime 22:30–07:00).
- **Insights & Glance Home-Screen Widget**: Today / 7-day / 30-day usage trends, hourly breakdown, and an OLED Jetpack Glance home-screen widget with 1-tap Focus launch.
- **Samsung One UI Ready**: Built-in permissions and battery-optimization health checks.

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose (Material 3), Navigation Compose, Jetpack Glance
- **Data & Background**: Room (KSP), Preferences DataStore, WorkManager, Kotlinx Serialization
- **Android APIs**: `AccessibilityService`, `UsageStatsManager`, `DevicePolicyManager`, `SYSTEM_ALERT_WINDOW`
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
