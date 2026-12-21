package com.bepresent.local.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MonitoredAppEntity::class,
        ScheduleEntity::class,
        FocusSessionEntity::class,
        DailySnapshotEntity::class,
        UnlockEventEntity::class,
        PauseEventEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class BePresentDatabase : RoomDatabase() {
    abstract fun monitoredAppDao(): MonitoredAppDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun dailySnapshotDao(): DailySnapshotDao
    abstract fun unlockEventDao(): UnlockEventDao
    abstract fun pauseEventDao(): PauseEventDao

    companion object {
        @Volatile
        private var INSTANCE: BePresentDatabase? = null

        fun getInstance(context: Context): BePresentDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BePresentDatabase::class.java,
                    "bepresent_local.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
