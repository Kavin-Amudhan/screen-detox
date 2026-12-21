package com.bepresent.local.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Process-wide live runtime state shared between AppGuardService,
 * overlay activities, and MainViewModel.
 */
object RuntimeSessionState {

    private val _isGuardRunning = MutableStateFlow(false)
    val isGuardRunning: StateFlow<Boolean> = _isGuardRunning.asStateFlow()

    private val approvedSessions = ConcurrentHashMap.newKeySet<String>()
    private val tempAccessExpiry = ConcurrentHashMap<String, Long>()

    private val openLock = Any()
    private var localOpenDateKey: String = ""
    private val localOpenCounts = HashMap<String, Int>()

    @Volatile
    var lastOverlayLaunchMillis: Long = 0L

    @Volatile
    var currentForegroundPackage: String? = null

    fun setGuardRunning(running: Boolean) {
        _isGuardRunning.value = running
    }

    /** Marks the current foreground visit to [packageName] as approved after breathing pause. */
    fun approveActiveSession(packageName: String) {
        approvedSessions.add(packageName)
    }

    fun isSessionApproved(packageName: String): Boolean =
        approvedSessions.contains(packageName)

    fun clearApprovedSession(packageName: String) {
        approvedSessions.remove(packageName)
    }

    fun clearAllApprovedSessions() {
        approvedSessions.clear()
    }

    /** Grants temporary access (default 5 min) after completing the 2-minute limit wait. */
    fun grantTempAccess(packageName: String, minutes: Int = 5) {
        val safeMinutes = minutes.coerceAtLeast(1)
        tempAccessExpiry[packageName] = System.currentTimeMillis() + safeMinutes * 60_000L
    }

    fun hasActiveTempAccess(
        packageName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val expiry = tempAccessExpiry[packageName] ?: return false
        if (nowMillis < expiry) return true
        tempAccessExpiry.remove(packageName)
        return false
    }

    fun tempAccessExpiryMillis(packageName: String): Long? {
        val now = System.currentTimeMillis()
        val expiry = tempAccessExpiry[packageName] ?: return null
        if (now < expiry) return expiry
        tempAccessExpiry.remove(packageName)
        return null
    }

    /** Tracks real-time completed opens per package for [dateKey], auto-resetting on day change. */
    fun recordLocalOpen(packageName: String, dateKey: String) {
        synchronized(openLock) {
            if (localOpenDateKey != dateKey) {
                localOpenDateKey = dateKey
                localOpenCounts.clear()
            }
            localOpenCounts[packageName] = (localOpenCounts[packageName] ?: 0) + 1
        }
    }

    fun getLocalOpenCount(packageName: String, dateKey: String): Int {
        synchronized(openLock) {
            if (localOpenDateKey != dateKey) {
                localOpenDateKey = dateKey
                localOpenCounts.clear()
                return 0
            }
            return localOpenCounts[packageName] ?: 0
        }
    }

    fun clearAll() {
        approvedSessions.clear()
        tempAccessExpiry.clear()
        synchronized(openLock) {
            localOpenDateKey = ""
            localOpenCounts.clear()
        }
        lastOverlayLaunchMillis = 0L
        currentForegroundPackage = null
    }
}
