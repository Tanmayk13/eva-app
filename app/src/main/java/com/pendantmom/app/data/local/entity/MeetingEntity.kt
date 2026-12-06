package com.pendantmom.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class MeetingStatus {
    SYNCED,
    PROCESSED
}

enum class RecordingMode(val label: String, val bitrateKbps: Int) {
    QUICK_NOTE("Quick Note", 64),
    FORMAL_MEETING("Formal Meeting", 128),
    ECO_MODE("Eco Mode", 32)
}

@Entity(tableName = "meetings")
data class MeetingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val dateLabel: String,
    val timestampMillis: Long,
    val durationSeconds: Int,
    val status: MeetingStatus,
    val recordingMode: RecordingMode,
    val audioFilePath: String,
    val transcript: String,
    val summary: String,
    val keyDiscussionPoints: List<String>,
    val decisionsMade: List<String>,
    val actionItems: List<String>
)
