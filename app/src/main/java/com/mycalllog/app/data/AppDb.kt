package com.mycalllog.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CallEntity::class, NameHistory::class, ContactCache::class, TagEntity::class, CallTag::class,
        NumberTag::class, SavedFilter::class, ImportRecord::class, TimeSheetDraft::class, SimSeen::class,
        DeviceInfo::class, HealthEvent::class, BackupRecord::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDb : RoomDatabase() {
    abstract fun calls(): CallDao
    abstract fun meta(): MetaDao

    companion object {
        const val NAME = "mylog.db"

        @Volatile private var instance: AppDb? = null

        fun get(ctx: Context): AppDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, NAME)
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                // No destructive migration: future schema changes must ship real migrations.
                .build().also { instance = it }
        }
    }
}
