package com.bepresent.local.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "bepresent_prefs")

enum class ThemeMode {
    OLED_DARK,
    LIGHT,
    SYSTEM
}

@Serializable
data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val defaultsSeededV2: Boolean = false,
    val dailyGoalMinutes: Int = 150,
    val baselineDailyMinutes: Int = 240,
    val themeMode: String = ThemeMode.OLED_DARK.name,
    val pauseBreathCycles: Int = 8,
    val pauseCycleSeconds: Int = 8,
    val tempAccessWaitSeconds: Int = 120,
    val tempAccessGrantMinutes: Int = 5,
    // Legacy optional fields preserved with safe defaults for JSON backup compatibility
    val pauseDurationSeconds: Int = 64,
    val pauseCooldownSeconds: Int = 90,
    val reelsBlockerEnabled: Boolean = false,
    val shortsBlockerEnabled: Boolean = false,
    val eveningRecapEnabled: Boolean = false,
    val eveningRecapHour: Int = 21,
    val eveningRecapMinute: Int = 30,
    val normalUnlockDelaySeconds: Int = 20,
    val strictDeviceAdminGuard: Boolean = false,
    val mihonDetectedPackage: String = ""
) {
    fun resolvedThemeMode(): ThemeMode =
        runCatching { ThemeMode.valueOf(themeMode) }.getOrDefault(ThemeMode.OLED_DARK)
}

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val DEFAULTS_SEEDED_V2 = booleanPreferencesKey("defaults_seeded_v2")
        val DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")
        val BASELINE_DAILY_MINUTES = intPreferencesKey("baseline_daily_minutes")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PAUSE_BREATH_CYCLES = intPreferencesKey("pause_breath_cycles")
        val PAUSE_CYCLE_SECONDS = intPreferencesKey("pause_cycle_seconds")
        val TEMP_ACCESS_WAIT_SECONDS = intPreferencesKey("temp_access_wait_seconds")
        val TEMP_ACCESS_GRANT_MINUTES = intPreferencesKey("temp_access_grant_minutes")
        val PAUSE_DURATION_SECONDS = intPreferencesKey("pause_duration_seconds")
        val PAUSE_COOLDOWN_SECONDS = intPreferencesKey("pause_cooldown_seconds")
        val REELS_BLOCKER_ENABLED = booleanPreferencesKey("reels_blocker_enabled")
        val SHORTS_BLOCKER_ENABLED = booleanPreferencesKey("shorts_blocker_enabled")
        val EVENING_RECAP_ENABLED = booleanPreferencesKey("evening_recap_enabled")
        val EVENING_RECAP_HOUR = intPreferencesKey("evening_recap_hour")
        val EVENING_RECAP_MINUTE = intPreferencesKey("evening_recap_minute")
        val NORMAL_UNLOCK_DELAY_SECONDS = intPreferencesKey("normal_unlock_delay_seconds")
        val STRICT_DEVICE_ADMIN_GUARD = booleanPreferencesKey("strict_device_admin_guard")
        val MIHON_DETECTED_PACKAGE = stringPreferencesKey("mihon_detected_package")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            defaultsSeededV2 = prefs[Keys.DEFAULTS_SEEDED_V2] ?: false,
            dailyGoalMinutes = prefs[Keys.DAILY_GOAL_MINUTES] ?: 150,
            baselineDailyMinutes = prefs[Keys.BASELINE_DAILY_MINUTES] ?: 240,
            themeMode = prefs[Keys.THEME_MODE] ?: ThemeMode.OLED_DARK.name,
            pauseBreathCycles = (prefs[Keys.PAUSE_BREATH_CYCLES] ?: 8).coerceAtLeast(1),
            pauseCycleSeconds = (prefs[Keys.PAUSE_CYCLE_SECONDS] ?: 8).coerceAtLeast(2),
            tempAccessWaitSeconds = prefs[Keys.TEMP_ACCESS_WAIT_SECONDS] ?: 120,
            tempAccessGrantMinutes = prefs[Keys.TEMP_ACCESS_GRANT_MINUTES] ?: 5,
            pauseDurationSeconds = prefs[Keys.PAUSE_DURATION_SECONDS] ?: 64,
            pauseCooldownSeconds = prefs[Keys.PAUSE_COOLDOWN_SECONDS] ?: 90,
            reelsBlockerEnabled = prefs[Keys.REELS_BLOCKER_ENABLED] ?: false,
            shortsBlockerEnabled = prefs[Keys.SHORTS_BLOCKER_ENABLED] ?: false,
            eveningRecapEnabled = prefs[Keys.EVENING_RECAP_ENABLED] ?: false,
            eveningRecapHour = prefs[Keys.EVENING_RECAP_HOUR] ?: 21,
            eveningRecapMinute = prefs[Keys.EVENING_RECAP_MINUTE] ?: 30,
            normalUnlockDelaySeconds = prefs[Keys.NORMAL_UNLOCK_DELAY_SECONDS] ?: 20,
            strictDeviceAdminGuard = prefs[Keys.STRICT_DEVICE_ADMIN_GUARD] ?: false,
            mihonDetectedPackage = prefs[Keys.MIHON_DETECTED_PACKAGE] ?: ""
        )
    }

    suspend fun getCurrent(): UserSettings = settingsFlow.first()

    suspend fun update(transform: (UserSettings) -> UserSettings) {
        val current = getCurrent()
        val updated = transform(current)
        saveAll(updated)
    }

    suspend fun saveAll(settings: UserSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = settings.onboardingCompleted
            prefs[Keys.DEFAULTS_SEEDED_V2] = settings.defaultsSeededV2
            prefs[Keys.DAILY_GOAL_MINUTES] = settings.dailyGoalMinutes
            prefs[Keys.BASELINE_DAILY_MINUTES] = settings.baselineDailyMinutes
            prefs[Keys.THEME_MODE] = settings.themeMode
            prefs[Keys.PAUSE_BREATH_CYCLES] = settings.pauseBreathCycles.coerceAtLeast(1)
            prefs[Keys.PAUSE_CYCLE_SECONDS] = settings.pauseCycleSeconds.coerceAtLeast(2)
            prefs[Keys.TEMP_ACCESS_WAIT_SECONDS] = settings.tempAccessWaitSeconds
            prefs[Keys.TEMP_ACCESS_GRANT_MINUTES] = settings.tempAccessGrantMinutes
            prefs[Keys.PAUSE_DURATION_SECONDS] = settings.pauseDurationSeconds
            prefs[Keys.PAUSE_COOLDOWN_SECONDS] = settings.pauseCooldownSeconds
            prefs[Keys.REELS_BLOCKER_ENABLED] = settings.reelsBlockerEnabled
            prefs[Keys.SHORTS_BLOCKER_ENABLED] = settings.shortsBlockerEnabled
            prefs[Keys.EVENING_RECAP_ENABLED] = settings.eveningRecapEnabled
            prefs[Keys.EVENING_RECAP_HOUR] = settings.eveningRecapHour
            prefs[Keys.EVENING_RECAP_MINUTE] = settings.eveningRecapMinute
            prefs[Keys.NORMAL_UNLOCK_DELAY_SECONDS] = settings.normalUnlockDelaySeconds
            prefs[Keys.STRICT_DEVICE_ADMIN_GUARD] = settings.strictDeviceAdminGuard
            prefs[Keys.MIHON_DETECTED_PACKAGE] = settings.mihonDetectedPackage
        }
    }
}
