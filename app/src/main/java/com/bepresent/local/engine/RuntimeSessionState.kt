package com.bepresent.local.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Process-wide live runtime state shared between DetoxAccessibilityService,
 * overlay activities, and MainViewModel.
 */
object RuntimeSessionState {

    private val normalUnlockExpiry = ConcurrentHashMap<String, Long>()
    private val pauseCooldownExpiry = ConcurrentHashMap<String, Long>()
    private val doomscrollSnoozeExpiry = ConcurrentHashMap<String, Long>()

    private val _isAccessibilityRunning = MutableStateFlow(false)
    val isAccessibilityRunning: StateFlow<Boolean> = _isAccessibilityRunning.asStateFlow()

    @Volatile
    var currentForegroundPackage: String? = null

    @Volatile
    var currentForegroundSinceMillis: Long = 0L

    @Volatile
    var lastOverlayLaunchMillis: Long = 0L

    @Volatile
    var lastShortFormBackMillis: Long = 0L

    fun setAccessibilityRunning(running: Boolean) {
        _isAccessibilityRunning.value = running
    }

    /** Grants a temporary unlock (e.g., 5 min) after completing Normal Mode 15-30s friction. */
    fun grantNormalUnlock(packageName: String, durationMinutes: Int = 5) {
        normalUnlockExpiry[packageName] = System.currentTimeMillis() + durationMinutes * 60_000L
    }

    fun hasActiveNormalUnlock(packageName: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val expiry = normalUnlockExpiry[packageName] ?: return false
        if (nowMillis < expiry) return true
        normalUnlockExpiry.remove(packageName)
        return false
    }

    /** Grants cooldown after user finishes the 5s Fast Awareness Pause and taps "Continue". */
    fun grantPauseCooldown(packageName: String, cooldownSeconds: Int = 90) {
        pauseCooldownExpiry[packageName] = System.currentTimeMillis() + cooldownSeconds * 1000L
    }

    fun hasPauseCooldown(packageName: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val expiry = pauseCooldownExpiry[packageName] ?: return false
        if (nowMillis < expiry) return true
        pauseCooldownExpiry.remove(packageName)
        return false
    }

    /** Snoozes the continuous doomscroll nudge for N minutes when user taps "5 more min". */
    fun grantDoomscrollSnooze(packageName: String, minutes: Int = 5) {
        doomscrollSnoozeExpiry[packageName] = System.currentTimeMillis() + minutes * 60_000L
    }

    fun isDoomscrollSnoozed(packageName: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val expiry = doomscrollSnoozeExpiry[packageName] ?: return false
        if (nowMillis < expiry) return true
        doomscrollSnoozeExpiry.remove(packageName)
        return false
    }

    fun clearAllUnlocks() {
        normalUnlockExpiry.clear()
        pauseCooldownExpiry.clear()
        doomscrollSnoozeExpiry.clear()
    }
}
