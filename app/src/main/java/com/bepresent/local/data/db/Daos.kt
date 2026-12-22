package com.bepresent.local.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MonitoredAppDao {
    @Query("SELECT * FROM monitored_apps ORDER BY quickBlocked DESC, isDistracting DESC, displayName ASC")
    fun observeAll(): Flow<List<MonitoredAppEntity>>

    @Query("SELECT * FROM monitored_apps")
    suspend fun getAll(): List<MonitoredAppEntity>

    @Query("SELECT * FROM monitored_apps WHERE packageName = :packageName LIMIT 1")
    suspend fun getByPackage(packageName: String): MonitoredAppEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(app: MonitoredAppEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(apps: List<MonitoredAppEntity>)

    @Delete
    suspend fun delete(app: MonitoredAppEntity)

    @Query("DELETE FROM monitored_apps WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("DELETE FROM monitored_apps")
    suspend fun clearAll()
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedules ORDER BY startHour ASC, startMinute ASC")
    fun observeAll(): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM schedules")
    suspend fun getAll(): List<ScheduleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(schedule: ScheduleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(schedules: List<ScheduleEntity>)

    @Update
    suspend fun update(schedule: ScheduleEntity)

    @Delete
    suspend fun delete(schedule: ScheduleEntity)

    @Query("DELETE FROM schedules")
    suspend fun clearAll()
}

@Dao
interface FocusSessionDao {
    @Query("SELECT * FROM focus_sessions WHERE status = 'ACTIVE' ORDER BY startTimeMillis DESC LIMIT 1")
    fun observeActiveSession(): Flow<FocusSessionEntity?>

    @Query("SELECT * FROM focus_sessions WHERE status = 'ACTIVE' ORDER BY startTimeMillis DESC LIMIT 1")
    suspend fun getActiveSession(): FocusSessionEntity?

    @Query("SELECT * FROM focus_sessions ORDER BY startTimeMillis DESC LIMIT 50")
    fun observeRecentSessions(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions")
    suspend fun getAll(): List<FocusSessionEntity>

    @Query("SELECT * FROM focus_sessions WHERE startTimeMillis >= :sinceMillis")
    suspend fun getSessionsSince(sinceMillis: Long): List<FocusSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: FocusSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<FocusSessionEntity>)

    @Update
    suspend fun update(session: FocusSessionEntity)

    @Query("DELETE FROM focus_sessions")
    suspend fun clearAll()
}

@Dao
interface DailySnapshotDao {
    @Query("SELECT * FROM daily_snapshots ORDER BY dateKey DESC LIMIT :limit")
    fun observeRecent(limit: Int = 30): Flow<List<DailySnapshotEntity>>

    @Query("SELECT * FROM daily_snapshots ORDER BY dateKey DESC")
    suspend fun getAllDesc(): List<DailySnapshotEntity>

    @Query("SELECT * FROM daily_snapshots WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getByDate(dateKey: String): DailySnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: DailySnapshotEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(snapshots: List<DailySnapshotEntity>)

    @Query("DELETE FROM daily_snapshots")
    suspend fun clearAll()
}

@Dao
interface UnlockEventDao {
    @Query("SELECT COUNT(*) FROM unlock_events WHERE dateKey = :dateKey")
    fun observeCountForDate(dateKey: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM unlock_events WHERE dateKey = :dateKey")
    suspend fun getCountForDate(dateKey: String): Int

    @Query("SELECT * FROM unlock_events WHERE dateKey = :dateKey")
    suspend fun getEventsForDate(dateKey: String): List<UnlockEventEntity>

    @Query("SELECT * FROM unlock_events")
    suspend fun getAll(): List<UnlockEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: UnlockEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<UnlockEventEntity>)

    @Query("DELETE FROM unlock_events WHERE timestampMillis < :olderThanMillis")
    suspend fun pruneOlderThan(olderThanMillis: Long)

    @Query("DELETE FROM unlock_events")
    suspend fun clearAll()
}

@Dao
interface PauseEventDao {
    @Query("SELECT COUNT(*) FROM pause_events WHERE dateKey = :dateKey AND outcome = :outcome")
    fun observeCountByOutcome(dateKey: String, outcome: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM pause_events WHERE dateKey = :dateKey AND outcome = :outcome")
    suspend fun getCountByOutcome(dateKey: String, outcome: String): Int

    @Query("SELECT COUNT(*) FROM pause_events WHERE dateKey = :dateKey AND packageName = :packageName AND outcome = :outcome")
    suspend fun getCountForPackageAndOutcome(dateKey: String, packageName: String, outcome: String): Int

    @Query("SELECT COUNT(*) FROM pause_events WHERE dateKey = :dateKey AND packageName = :packageName AND outcome = :outcome")
    suspend fun getCountForPackageByOutcome(dateKey: String, packageName: String, outcome: String): Int

    @Query("SELECT * FROM pause_events WHERE dateKey = :dateKey AND outcome = :outcome")
    suspend fun getEventsForDateByOutcome(dateKey: String, outcome: String): List<PauseEventEntity>

    @Query("SELECT * FROM pause_events WHERE dateKey = :dateKey AND outcome = :outcome")
    fun observeEventsForDateByOutcome(dateKey: String, outcome: String): Flow<List<PauseEventEntity>>

    @Query("SELECT * FROM pause_events")
    suspend fun getAll(): List<PauseEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: PauseEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(events: List<PauseEventEntity>)

    @Query("DELETE FROM pause_events WHERE timestampMillis < :olderThanMillis")
    suspend fun pruneOlderThan(olderThanMillis: Long)

    @Query("DELETE FROM pause_events")
    suspend fun clearAll()
}
