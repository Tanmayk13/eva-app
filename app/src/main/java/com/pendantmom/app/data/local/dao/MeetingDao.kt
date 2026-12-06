package com.pendantmom.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.pendantmom.app.data.local.entity.MeetingEntity
import com.pendantmom.app.data.local.entity.MeetingWithReminders
import kotlinx.coroutines.flow.Flow

@Dao
interface MeetingDao {
    @Query("SELECT * FROM meetings ORDER BY timestampMillis DESC")
    fun observeAllMeetings(): Flow<List<MeetingEntity>>

    @Transaction
    @Query("SELECT * FROM meetings ORDER BY timestampMillis DESC")
    fun observeMeetingsWithReminders(): Flow<List<MeetingWithReminders>>

    @Transaction
    @Query("SELECT * FROM meetings WHERE id = :meetingId")
    fun observeMeetingWithReminders(meetingId: Long): Flow<MeetingWithReminders?>

    @Query("SELECT * FROM meetings WHERE id = :meetingId")
    fun observeMeetingById(meetingId: Long): Flow<MeetingEntity?>

    @Query("SELECT * FROM meetings WHERE id = :meetingId")
    suspend fun getMeetingById(meetingId: Long): MeetingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeeting(meeting: MeetingEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(meetings: List<MeetingEntity>): List<Long>

    @Update
    suspend fun updateMeeting(meeting: MeetingEntity)

    @Query("DELETE FROM meetings WHERE id = :meetingId")
    suspend fun deleteMeeting(meetingId: Long)
}
