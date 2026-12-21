package com.bepresent.local.data.backup

import com.bepresent.local.data.db.BePresentDatabase
import com.bepresent.local.data.db.DailySnapshotEntity
import com.bepresent.local.data.db.FocusSessionEntity
import com.bepresent.local.data.db.MonitoredAppEntity
import com.bepresent.local.data.db.PauseEventEntity
import com.bepresent.local.data.db.ScheduleEntity
import com.bepresent.local.data.db.UnlockEventEntity
import com.bepresent.local.data.prefs.UserPreferencesRepository
import com.bepresent.local.data.prefs.UserSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class LocalBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val settings: UserSettings,
    val monitoredApps: List<MonitoredAppEntity>,
    val schedules: List<ScheduleEntity>,
    val focusSessions: List<FocusSessionEntity>,
    val dailySnapshots: List<DailySnapshotEntity>,
    val unlockEvents: List<UnlockEventEntity>,
    val pauseEvents: List<PauseEventEntity>
)

class BackupManager(
    private val db: BePresentDatabase,
    private val prefs: UserPreferencesRepository
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportToJson(): String {
        val payload = LocalBackupPayload(
            settings = prefs.getCurrent(),
            monitoredApps = db.monitoredAppDao().getAll(),
            schedules = db.scheduleDao().getAll(),
            focusSessions = db.focusSessionDao().getAll(),
            dailySnapshots = db.dailySnapshotDao().getAllDesc(),
            unlockEvents = db.unlockEventDao().getAll(),
            pauseEvents = db.pauseEventDao().getAll()
        )
        return json.encodeToString(payload)
    }

    suspend fun importFromJson(rawJson: String): Result<Int> = runCatching {
        val payload = json.decodeFromString<LocalBackupPayload>(rawJson)
        prefs.saveAll(payload.settings)

        db.monitoredAppDao().clearAll()
        db.monitoredAppDao().upsertAll(payload.monitoredApps)

        db.scheduleDao().clearAll()
        db.scheduleDao().upsertAll(payload.schedules)

        db.focusSessionDao().clearAll()
        db.focusSessionDao().insertAll(payload.focusSessions)

        db.dailySnapshotDao().clearAll()
        db.dailySnapshotDao().upsertAll(payload.dailySnapshots)

        db.unlockEventDao().clearAll()
        db.unlockEventDao().insertAll(payload.unlockEvents)

        db.pauseEventDao().clearAll()
        db.pauseEventDao().insertAll(payload.pauseEvents)

        payload.dailySnapshots.size + payload.monitoredApps.size + payload.schedules.size
    }

    fun parsePayload(rawJson: String): LocalBackupPayload =
        json.decodeFromString(rawJson)

    fun serializePayload(payload: LocalBackupPayload): String =
        json.encodeToString(payload)
}
