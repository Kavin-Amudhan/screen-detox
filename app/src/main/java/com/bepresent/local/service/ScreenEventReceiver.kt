package com.bepresent.local.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.bepresent.local.BePresentApp
import com.bepresent.local.data.db.UnlockEventEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Dynamically registered inside DetoxAccessibilityService to record accurate phone pickups
 * (ACTION_USER_PRESENT) and pause/resume continuous doomscroll tracking on screen off/on.
 */
class ScreenEventReceiver(
    private val scope: CoroutineScope,
    private val onScreenOff: () -> Unit,
    private val onScreenOn: () -> Unit
) : BroadcastReceiver() {

    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_USER_PRESENT -> {
                val app = context.applicationContext as? BePresentApp ?: return
                val now = LocalDateTime.now()
                val event = UnlockEventEntity(
                    dateKey = now.toLocalDate().format(dateFormatter),
                    hourOfDay = now.hour,
                    timestampMillis = System.currentTimeMillis()
                )
                scope.launch(Dispatchers.IO) {
                    app.database.unlockEventDao().insert(event)
                }
            }

            Intent.ACTION_SCREEN_OFF -> onScreenOff()
            Intent.ACTION_SCREEN_ON -> onScreenOn()
        }
    }
}
