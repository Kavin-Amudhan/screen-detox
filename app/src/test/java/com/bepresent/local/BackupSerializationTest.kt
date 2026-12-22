package com.bepresent.local

import com.bepresent.local.data.backup.LocalBackupPayload
import com.bepresent.local.data.db.DailySnapshotEntity
import com.bepresent.local.data.db.FocusSessionEntity
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.data.db.PauseEventEntity
import com.bepresent.local.data.db.ScheduleEntity
import com.bepresent.local.data.db.UnlockEventEntity
import com.bepresent.local.data.prefs.ThemeMode
import com.bepresent.local.data.prefs.UserSettings
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupSerializationTest {

    // Mirrors BackupManager's Json configuration
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun samplePayload(): LocalBackupPayload = LocalBackupPayload(
        schemaVersion = 1,
        exportedAtMillis = 1_750_123_456_789L,
        settings = UserSettings(
            onboardingCompleted = true,
            defaultsSeededV2 = true,
            dailyGoalMinutes = 120,
            baselineDailyMinutes = 300,
            themeMode = ThemeMode.LIGHT.name,
            pauseBreathCycles = 10,
            pauseCycleSeconds = 6,
            tempAccessWaitSeconds = 180,
            tempAccessGrantMinutes = 10,
            pauseDurationSeconds = 60,
            pauseCooldownSeconds = 120,
            reelsBlockerEnabled = false,
            shortsBlockerEnabled = true,
            eveningRecapEnabled = false,
            eveningRecapHour = 22,
            eveningRecapMinute = 15,
            normalUnlockDelaySeconds = 30,
            strictDeviceAdminGuard = false,
            mihonDetectedPackage = "app.mihon"
        ),
        monitoredApps = listOf(
            MonitoredAppEntity(
                packageName = "app.mihon",
                displayName = "Mihon",
                quickBlocked = true,
                isDistracting = true,
                mindfulPauseEnabled = true,
                dailyTimeLimitMinutes = 45,
                dailyOpenLimit = 6,
                doomscrollNudgeMinutes = 20,
                alwaysExempt = false,
                createdAtMillis = 1_750_000_000_000L
            ),
            MonitoredAppEntity(
                packageName = "com.instagram.android",
                displayName = "Instagram",
                quickBlocked = false,
                isDistracting = true,
                mindfulPauseEnabled = true,
                dailyTimeLimitMinutes = 30,
                dailyOpenLimit = 10,
                doomscrollNudgeMinutes = 15,
                alwaysExempt = false,
                createdAtMillis = 1_750_000_100_000L
            ),
            MonitoredAppEntity(
                packageName = "com.example.workauth",
                displayName = "Work Auth",
                quickBlocked = false,
                isDistracting = false,
                mindfulPauseEnabled = false,
                dailyTimeLimitMinutes = 0,
                dailyOpenLimit = 0,
                doomscrollNudgeMinutes = 0,
                alwaysExempt = true,
                createdAtMillis = 1_750_000_200_000L
            )
        ),
        schedules = listOf(
            ScheduleEntity(
                id = 1L,
                name = "Bedtime Wind-down",
                startHour = 22,
                startMinute = 30,
                endHour = 7,
                endMinute = 0,
                daysOfWeekMask = 0b1111111,
                strictMode = true,
                enabled = true,
                targetPackagesCsv = ""
            ),
            ScheduleEntity(
                id = 2L,
                name = "Morning Study",
                startHour = 9,
                startMinute = 0,
                endHour = 12,
                endMinute = 30,
                daysOfWeekMask = 0b0011111,
                strictMode = false,
                enabled = false,
                targetPackagesCsv = "app.mihon,com.instagram.android"
            )
        ),
        focusSessions = listOf(
            FocusSessionEntity(
                id = 10L,
                label = "Deep Study",
                startTimeMillis = 1_750_010_000_000L,
                plannedEndTimeMillis = 1_750_013_600_000L,
                actualEndTimeMillis = 1_750_013_600_000L,
                strictMode = true,
                status = FocusSessionEntity.STATUS_COMPLETED,
                targetPackagesCsv = ""
            ),
            FocusSessionEntity(
                id = 11L,
                label = "Quick Sprint",
                startTimeMillis = 1_750_020_000_000L,
                plannedEndTimeMillis = 1_750_021_500_000L,
                actualEndTimeMillis = null,
                strictMode = false,
                status = FocusSessionEntity.STATUS_ACTIVE,
                targetPackagesCsv = "com.google.android.youtube"
            )
        ),
        dailySnapshots = listOf(
            DailySnapshotEntity(
                dateKey = "2025-06-15",
                totalScreenTimeMinutes = 112,
                distractingScreenTimeMinutes = 24,
                goalMinutes = 120,
                presentScore = 91,
                goalMet = true,
                pickupCount = 31,
                stayPresentCount = 5,
                focusMinutesCompleted = 60,
                estimatedMinutesSaved = 188
            ),
            DailySnapshotEntity(
                dateKey = "2025-06-14",
                totalScreenTimeMinutes = 195,
                distractingScreenTimeMinutes = 95,
                goalMinutes = 120,
                presentScore = 42,
                goalMet = false,
                pickupCount = 58,
                stayPresentCount = 1,
                focusMinutesCompleted = 0,
                estimatedMinutesSaved = 105
            )
        ),
        unlockEvents = listOf(
            UnlockEventEntity(id = 101L, dateKey = "2025-06-15", hourOfDay = 8, timestampMillis = 1_750_005_000_000L),
            UnlockEventEntity(id = 102L, dateKey = "2025-06-15", hourOfDay = 21, timestampMillis = 1_750_051_800_000L)
        ),
        pauseEvents = listOf(
            PauseEventEntity(
                id = 201L,
                dateKey = "2025-06-15",
                packageName = "app.mihon",
                outcome = PauseEventEntity.OUTCOME_STAY_PRESENT,
                timestampMillis = 1_750_011_000_000L
            ),
            PauseEventEntity(
                id = 202L,
                dateKey = "2025-06-15",
                packageName = "com.instagram.android",
                outcome = PauseEventEntity.OUTCOME_BLOCKED_SHORTS,
                timestampMillis = 1_750_012_000_000L
            )
        )
    )

    @Test
    fun roundTrip_preservesAllSettingsAndEntitiesExactly() {
        val original = samplePayload()

        val encoded = json.encodeToString(original)
        assertTrue(encoded.contains("\"schemaVersion\": 1"))
        assertTrue(encoded.contains("\"mihonDetectedPackage\": \"app.mihon\""))
        assertTrue(encoded.contains("\"pauseBreathCycles\": 10"))
        assertTrue(encoded.contains("\"pauseCycleSeconds\": 6"))
        assertTrue(encoded.contains("\"tempAccessWaitSeconds\": 180"))
        assertTrue(encoded.contains("\"tempAccessGrantMinutes\": 10"))
        assertTrue(encoded.contains("\"defaultsSeededV2\": true"))
        assertTrue(encoded.contains("\"Bedtime Wind-down\""))

        val decoded = json.decodeFromString<LocalBackupPayload>(encoded)
        assertEquals(original, decoded)
        assertEquals(10, decoded.settings.pauseBreathCycles)
        assertEquals(6, decoded.settings.pauseCycleSeconds)
        assertEquals(60, decoded.settings.pauseDurationSeconds)
        assertEquals(180, decoded.settings.tempAccessWaitSeconds)
        assertEquals(10, decoded.settings.tempAccessGrantMinutes)
        assertTrue(decoded.settings.defaultsSeededV2)
        assertEquals(ThemeMode.LIGHT, decoded.settings.resolvedThemeMode())
        assertEquals(setOf("app.mihon", "com.instagram.android"), decoded.schedules[1].targetPackages())
        assertEquals(setOf("com.google.android.youtube"), decoded.focusSessions[1].targetPackages())
        assertEquals(null, decoded.focusSessions[1].actualEndTimeMillis)
    }

    @Test
    fun roundTrip_emptyCollectionsAndDefaultSettings() {
        val minimal = LocalBackupPayload(
            exportedAtMillis = 1_750_000_000_000L,
            settings = UserSettings(),
            monitoredApps = emptyList(),
            schedules = emptyList(),
            focusSessions = emptyList(),
            dailySnapshots = emptyList(),
            unlockEvents = emptyList(),
            pauseEvents = emptyList()
        )

        val encoded = json.encodeToString(minimal)
        // encodeDefaults = true ensures default settings fields are serialized
        assertTrue(encoded.contains("\"dailyGoalMinutes\": 150"))
        assertTrue(encoded.contains("\"themeMode\": \"OLED_DARK\""))
        assertTrue(encoded.contains("\"pauseBreathCycles\": 8"))
        assertTrue(encoded.contains("\"pauseCycleSeconds\": 8"))
        assertTrue(encoded.contains("\"tempAccessWaitSeconds\": 120"))
        assertTrue(encoded.contains("\"tempAccessGrantMinutes\": 5"))
        assertTrue(encoded.contains("\"pauseDurationSeconds\": 64"))

        val decoded = json.decodeFromString<LocalBackupPayload>(encoded)
        assertEquals(minimal, decoded)
        assertEquals(8, decoded.settings.pauseBreathCycles)
        assertEquals(8, decoded.settings.pauseCycleSeconds)
        assertEquals(120, decoded.settings.tempAccessWaitSeconds)
        assertEquals(5, decoded.settings.tempAccessGrantMinutes)
        assertEquals(64, decoded.settings.pauseDurationSeconds)
        assertEquals(ThemeMode.OLED_DARK, decoded.settings.resolvedThemeMode())
    }

    @Test
    fun decode_ignoresUnknownKeysForForwardCompatibility_andHandlesUnknownThemeMode() {
        val raw = """
            {
              "schemaVersion": 2,
              "exportedAtMillis": 1750000000000,
              "futureTopLevelField": "ignored-value",
              "settings": {
                "onboardingCompleted": true,
                "dailyGoalMinutes": 90,
                "themeMode": "FUTURE_THEME_MODE",
                "futureSettingFlag": true
              },
              "monitoredApps": [],
              "schedules": [],
              "focusSessions": [],
              "dailySnapshots": [],
              "unlockEvents": [],
              "pauseEvents": []
            }
        """.trimIndent()

        val decoded = json.decodeFromString<LocalBackupPayload>(raw)
        assertEquals(2, decoded.schemaVersion)
        assertTrue(decoded.settings.onboardingCompleted)
        assertEquals(90, decoded.settings.dailyGoalMinutes)
        // Legacy backups omitting v2 fields default safely (8x8s breathing, 120s wait -> 5m access)
        assertEquals(8, decoded.settings.pauseBreathCycles)
        assertEquals(8, decoded.settings.pauseCycleSeconds)
        assertEquals(120, decoded.settings.tempAccessWaitSeconds)
        assertEquals(5, decoded.settings.tempAccessGrantMinutes)
        assertEquals(64, decoded.settings.pauseDurationSeconds)
        // Unknown theme string gracefully falls back to OLED_DARK
        assertEquals(ThemeMode.OLED_DARK, decoded.settings.resolvedThemeMode())
    }

    @Test
    fun roundTrip_preservesUncappedBreathingSettingsAbove12() {
        val payload = LocalBackupPayload(
            exportedAtMillis = 1_750_500_000_000L,
            settings = UserSettings(
                pauseBreathCycles = 25,
                pauseCycleSeconds = 20,
                pauseDurationSeconds = 500
            ),
            monitoredApps = emptyList(),
            schedules = emptyList(),
            focusSessions = emptyList(),
            dailySnapshots = emptyList(),
            unlockEvents = emptyList(),
            pauseEvents = emptyList()
        )

        val encoded = json.encodeToString(payload)
        assertTrue(encoded.contains("\"pauseBreathCycles\": 25"))
        assertTrue(encoded.contains("\"pauseCycleSeconds\": 20"))
        assertTrue(encoded.contains("\"pauseDurationSeconds\": 500"))

        val decoded = json.decodeFromString<LocalBackupPayload>(encoded)
        assertEquals(25, decoded.settings.pauseBreathCycles)
        assertEquals(20, decoded.settings.pauseCycleSeconds)
        assertEquals(500, decoded.settings.pauseDurationSeconds)
    }

    @Test
    fun decode_malformedJsonThrowsSerializationException() {
        val broken = """{ "schemaVersion": 1, "settings": [not-an-object] }"""
        try {
            json.decodeFromString<LocalBackupPayload>(broken)
            fail("Expected SerializationException for malformed backup JSON")
        } catch (_: SerializationException) {
            // Expected
        }
    }
}
