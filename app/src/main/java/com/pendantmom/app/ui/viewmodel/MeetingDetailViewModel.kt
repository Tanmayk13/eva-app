package com.pendantmom.app.ui.viewmodel

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pendantmom.app.PendantMomApplication
import com.pendantmom.app.data.local.entity.MeetingEntity
import com.pendantmom.app.data.local.entity.ReminderEntity
import com.pendantmom.app.data.preferences.AppSettings
import com.pendantmom.app.data.repository.PendantRepository
import com.pendantmom.app.service.AudioPlayerState
import com.pendantmom.app.service.AudioRecorderAndPlayer
import com.pendantmom.app.service.ReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MeetingDetailViewModel(
    private val meetingId: Long,
    private val repository: PendantRepository,
    private val audioPlayer: AudioRecorderAndPlayer,
    private val reminderScheduler: ReminderScheduler
) : ViewModel() {

    val meeting: StateFlow<MeetingEntity?> = repository.observeMeeting(meetingId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val meetingReminders: StateFlow<List<ReminderEntity>> = repository.reminders
        .map { list -> list.filter { it.meetingId == meetingId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playerState: StateFlow<AudioPlayerState> = audioPlayer.playerState

    val isReprocessing = MutableStateFlow(false)
    val detailStatusMessage = MutableStateFlow<String?>(null)

    fun clearStatusMessage() {
        detailStatusMessage.value = null
    }

    fun initAudio(meeting: MeetingEntity) {
        audioPlayer.loadAudio(meeting.audioFilePath, meeting.durationSeconds)
    }

    fun togglePlayPause() = audioPlayer.togglePlayPause(viewModelScope)
    fun seekTo(ms: Int) = audioPlayer.seekTo(ms)
    fun cycleSpeed() = audioPlayer.cycleSpeed()

    fun saveEditedMeeting(
        updatedTitle: String,
        updatedSummary: String,
        updatedTranscript: String
    ) {
        val current = meeting.value ?: return
        viewModelScope.launch {
            repository.updateMeeting(
                current.copy(
                    title = updatedTitle.trim(),
                    summary = updatedSummary.trim(),
                    transcript = updatedTranscript.trim()
                )
            )
            detailStatusMessage.value = "Meeting updated"
        }
    }

    fun reprocessWithServer() {
        val current = meeting.value ?: return
        viewModelScope.launch {
            isReprocessing.value = true
            detailStatusMessage.value = "Sending audio to Flask backend..."
            repository.reprocessMeeting(current)
                .onSuccess {
                    detailStatusMessage.value = "Processed and updated MoM from backend."
                }
                .onFailure { err ->
                    detailStatusMessage.value = "Server processing failed: ${err.message ?: "unreachable"}"
                }
            isReprocessing.value = false
        }
    }

    fun deleteMeeting(onDeleted: () -> Unit) {
        viewModelScope.launch {
            audioPlayer.releasePlayer()
            repository.deleteMeeting(meetingId, reminderScheduler)
            onDeleted()
        }
    }

    fun toggleReminderCompleted(reminderId: Long, completed: Boolean) {
        viewModelScope.launch {
            repository.toggleReminder(reminderId, completed)
        }
    }

    fun deleteMeetingTask(taskText: String) {
        viewModelScope.launch {
            repository.deleteMeetingTask(meetingId, taskText, reminderScheduler)
            detailStatusMessage.value = "Task deleted"
        }
    }

    fun addMeetingTask(text: String, delayMinutes: Long = 60L) {
        val current = meeting.value ?: return
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            if (current.actionItems.none { it.trim().equals(cleaned, ignoreCase = true) }) {
                repository.updateMeeting(
                    current.copy(actionItems = listOf(cleaned) + current.actionItems)
                )
            }
            val workId = reminderScheduler.scheduleReminder(current.title, cleaned, delayMinutes)
            val dueMillis = System.currentTimeMillis() + delayMinutes * 60_000L
            repository.addReminder(
                meetingId = current.id,
                meetingTitle = current.title,
                text = cleaned,
                dueAtMillis = dueMillis,
                dueLabel = "In ${delayMinutes}m",
                workRequestId = workId
            )
        }
    }

    fun convertPointToReminder(pointText: String, delayMinutes: Long = 60L) {
        val current = meeting.value ?: return
        viewModelScope.launch {
            val workId = reminderScheduler.scheduleReminder(current.title, pointText, delayMinutes)
            val dueMillis = System.currentTimeMillis() + delayMinutes * 60_000L
            repository.addReminder(
                meetingId = current.id,
                meetingTitle = current.title,
                text = pointText,
                dueAtMillis = dueMillis,
                dueLabel = "In ${delayMinutes}m",
                workRequestId = workId
            )
        }
    }

    private suspend fun buildFormattedBody(current: MeetingEntity): String {
        val settings: AppSettings = repository.settings.first()
        return buildString {
            appendLine(current.title)
            appendLine("Date: ${current.dateLabel}")
            appendLine()
            appendLine("SUMMARY")
            appendLine(current.summary)
            appendLine()
            appendLine("KEY DISCUSSION POINTS")
            current.keyDiscussionPoints.forEach { appendLine("- $it") }
            appendLine()
            appendLine("DECISIONS MADE")
            current.decisionsMade.forEach { appendLine("- $it") }
            appendLine()
            appendLine("ACTION ITEMS")
            current.actionItems.forEach { appendLine("[ ] $it") }
            appendLine()
            appendLine("--")
            appendLine(settings.emailSignature)
        }
    }

    suspend fun buildShareMomIntent(current: MeetingEntity): Intent {
        val body = buildFormattedBody(current)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "MoM: ${current.title}")
            putExtra(Intent.EXTRA_TEXT, body)
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayer.releasePlayer()
    }

    class Factory(
        private val meetingId: Long,
        private val app: PendantMomApplication
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MeetingDetailViewModel(
                meetingId = meetingId,
                repository = app.repository,
                audioPlayer = app.audioRecorderAndPlayer,
                reminderScheduler = app.reminderScheduler
            ) as T
        }
    }
}
