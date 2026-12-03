package com.PulseSync.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [RecordingSession::class, TelemetrySample::class, TrackMarker::class],
    version = 1,
    exportSchema = false
)
abstract class PulseSyncDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao

    companion object {
        @Volatile
        private var INSTANCE: PulseSyncDatabase? = null

        fun getInstance(context: Context): PulseSyncDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PulseSyncDatabase::class.java,
                    "pulsesync_research.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
