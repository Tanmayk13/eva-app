package com.pendantmom.app.data.local.entity

import androidx.room.Embedded
import androidx.room.Relation

data class MeetingWithReminders(
    @Embedded val meeting: MeetingEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "meetingId"
    )
    val reminders: List<ReminderEntity>
)
