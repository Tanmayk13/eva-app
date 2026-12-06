package com.pendantmom.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.pendantmom.app.data.local.dao.MeetingDao
import com.pendantmom.app.data.local.dao.ReminderDao
import com.pendantmom.app.data.local.entity.MeetingEntity
import com.pendantmom.app.data.local.entity.ReminderEntity

@Database(
    entities = [MeetingEntity::class, ReminderEntity::class],
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class PendantDatabase : RoomDatabase() {
    abstract fun meetingDao(): MeetingDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        @Volatile
        private var INSTANCE: PendantDatabase? = null

        fun getInstance(context: Context): PendantDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    PendantDatabase::class.java,
                    "pendant_mom.db"
                )
                    .fallbackToDestructiveMigration()
                    .addCallback(RemoveLegacySampleDataCallback())
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }

    private class RemoveLegacySampleDataCallback : Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
            super.onOpen(db)
            db.execSQL(
                "DELETE FROM reminders WHERE meetingId IN " +
                    "(SELECT id FROM meetings WHERE audioFilePath GLOB 'sample_*.wav')"
            )
            db.execSQL("DELETE FROM meetings WHERE audioFilePath GLOB 'sample_*.wav'")
        }
    }
}
