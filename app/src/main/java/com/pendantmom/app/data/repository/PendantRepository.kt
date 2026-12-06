package com.pendantmom.app.data.repository

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.pendantmom.app.data.local.dao.MeetingDao
import com.pendantmom.app.data.local.dao.ReminderDao
import com.pendantmom.app.data.local.entity.MeetingEntity
import com.pendantmom.app.data.local.entity.MeetingStatus
import com.pendantmom.app.data.local.entity.MeetingWithReminders
import com.pendantmom.app.data.local.entity.RecordingMode
import com.pendantmom.app.data.local.entity.ReminderEntity
import com.pendantmom.app.data.preferences.AppSettings
import com.pendantmom.app.data.preferences.SettingsDataStore
import com.pendantmom.app.data.preferences.ThemeMode
import com.pendantmom.app.data.remote.HealthResponse
import com.pendantmom.app.data.remote.PendantApiService
import com.pendantmom.app.service.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PendantRepository(
    private val meetingDao: MeetingDao,
    private val reminderDao: ReminderDao,
    private val settingsDataStore: SettingsDataStore,
    private val apiService: PendantApiService
) {
    val meetings: Flow<List<MeetingEntity>> = meetingDao.observeAllMeetings()
    val meetingsWithReminders: Flow<List<MeetingWithReminders>> = meetingDao.observeMeetingsWithReminders()
    val reminders: Flow<List<ReminderEntity>> = reminderDao.observeAllReminders()
    val upcomingReminders: Flow<List<ReminderEntity>> = reminderDao.observeUpcomingReminders()
    val settings: Flow<AppSettings> = settingsDataStore.settingsFlow

    fun observeMeeting(meetingId: Long): Flow<MeetingEntity?> =
        meetingDao.observeMeetingById(meetingId)

    suspend fun uploadAndProcessAudio(
        audioFile: File,
        durationSeconds: Int,
        mode: RecordingMode
    ): Result<MeetingEntity> = runCatching {
        val currentSettings = settingsDataStore.settingsFlow.first()
        val endpoint = "${currentSettings.flaskBaseUrl.trimEnd('/')}/api/process-audio"
        val mediaType = if (audioFile.extension.equals("mp3", ignoreCase = true)) {
            "audio/mpeg".toMediaTypeOrNull()
        } else {
            "audio/wav".toMediaTypeOrNull()
        }

        val part = MultipartBody.Part.createFormData(
            name = "audio",
            filename = audioFile.name,
            body = audioFile.asRequestBody(mediaType)
        )
        val modePart = mode.name.toRequestBody("text/plain".toMediaTypeOrNull())
        val languagePart = currentSettings.transcriptLanguage.toRequestBody("text/plain".toMediaTypeOrNull())
        val diarizePart = currentSettings.speakerDiarization.toString().toRequestBody("text/plain".toMediaTypeOrNull())
        val response = apiService.processAudio(endpoint, part, modePart, languagePart, diarizePart)

        val now = System.currentTimeMillis()
        val dateLabel = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(now))
        val entity = MeetingEntity(
            title = response.title,
            dateLabel = dateLabel,
            timestampMillis = now,
            durationSeconds = durationSeconds,
            status = MeetingStatus.PROCESSED,
            recordingMode = mode,
            audioFilePath = audioFile.absolutePath,
            transcript = response.transcript,
            summary = response.summary,
            keyDiscussionPoints = response.keyDiscussionPoints,
            decisionsMade = response.decisionsMade,
            actionItems = response.actionItems.flatMap(::plainActionItems)
        )
        val id = meetingDao.insertMeeting(entity)
        entity.copy(id = id)
    }

    suspend fun checkServerHealth(overrideBaseUrl: String? = null): Result<HealthResponse> = runCatching {
        val baseUrl = (overrideBaseUrl ?: settingsDataStore.settingsFlow.first().flaskBaseUrl)
            .trim()
            .trimEnd('/')
        apiService.checkHealth("$baseUrl/api/health")
    }

    suspend fun reprocessMeeting(meeting: MeetingEntity): Result<MeetingEntity> = runCatching {
        val audioFile = File(meeting.audioFilePath)
        if (!audioFile.exists()) {
            error("Local audio file not found (${meeting.audioFilePath})")
        }
        val currentSettings = settingsDataStore.settingsFlow.first()
        val endpoint = "${currentSettings.flaskBaseUrl.trimEnd('/')}/api/process-audio"
        val mediaType = when (audioFile.extension.lowercase()) {
            "mp3" -> "audio/mpeg".toMediaTypeOrNull()
            "m4a" -> "audio/mp4".toMediaTypeOrNull()
            else -> "audio/wav".toMediaTypeOrNull()
        }
        val part = MultipartBody.Part.createFormData(
            name = "audio",
            filename = audioFile.name,
            body = audioFile.asRequestBody(mediaType)
        )
        val modePart = meeting.recordingMode.name.toRequestBody("text/plain".toMediaTypeOrNull())
        val languagePart = currentSettings.transcriptLanguage.toRequestBody("text/plain".toMediaTypeOrNull())
        val diarizePart = currentSettings.speakerDiarization.toString().toRequestBody("text/plain".toMediaTypeOrNull())
        val response = apiService.processAudio(endpoint, part, modePart, languagePart, diarizePart)

        val updated = meeting.copy(
            title = response.title,
            status = MeetingStatus.PROCESSED,
            transcript = response.transcript,
            summary = response.summary,
            keyDiscussionPoints = response.keyDiscussionPoints,
            decisionsMade = response.decisionsMade,
            actionItems = response.actionItems.flatMap(::plainActionItems)
        )
        meetingDao.updateMeeting(updated)
        updated
    }

    suspend fun saveLocalSyncedMeetingEntity(
        audioFile: File,
        title: String,
        durationSeconds: Int,
        mode: RecordingMode
    ): MeetingEntity {
        val now = System.currentTimeMillis()
        val dateLabel = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(now))
        val entity = MeetingEntity(
            title = title,
            dateLabel = dateLabel,
            timestampMillis = now,
            durationSeconds = durationSeconds,
            status = MeetingStatus.SYNCED,
            recordingMode = mode,
            audioFilePath = audioFile.absolutePath,
            transcript = "",
            summary = "",
            keyDiscussionPoints = emptyList(),
            decisionsMade = emptyList(),
            actionItems = emptyList()
        )
        val id = meetingDao.insertMeeting(entity)
        return entity.copy(id = id)
    }

    suspend fun saveLocalSyncedMeeting(
        audioFile: File,
        title: String,
        durationSeconds: Int,
        mode: RecordingMode
    ): Long = saveLocalSyncedMeetingEntity(audioFile, title, durationSeconds, mode).id

    suspend fun updateMeeting(meeting: MeetingEntity) {
        meetingDao.updateMeeting(meeting)
    }

    suspend fun deleteMeetingTask(
        meetingId: Long,
        taskText: String,
        reminderScheduler: ReminderScheduler
    ) {
        val meeting = meetingDao.getMeetingById(meetingId)
        if (meeting != null) {
            meetingDao.updateMeeting(
                meeting.copy(
                    actionItems = meeting.actionItems.filterNot {
                        it.trim().equals(taskText.trim(), ignoreCase = true)
                    }
                )
            )
        }

        reminderDao.getRemindersForMeeting(meetingId)
            .filter { it.text.trim().equals(taskText.trim(), ignoreCase = true) }
            .forEach { reminder ->
                reminder.workRequestId?.let { reminderScheduler.cancelReminder(it) }
                reminderDao.deleteReminder(reminder.id)
            }
    }

    suspend fun removeLegacyDummyActionItems(reminderScheduler: ReminderScheduler) {
        meetingDao.observeAllMeetings().first().forEach { meeting ->
            val cleanedItems = meeting.actionItems.flatMap(::plainActionItems)
            if (cleanedItems != meeting.actionItems) {
                meetingDao.updateMeeting(meeting.copy(actionItems = cleanedItems))
            }
        }

        reminderDao.observeAllReminders().first()
            .filter { it.text.isLegacyDummyAction() }
            .forEach { reminder ->
                reminder.workRequestId?.let { reminderScheduler.cancelReminder(it) }
                reminderDao.deleteReminder(reminder.id)
            }
    }

    suspend fun deleteMeeting(meetingId: Long, reminderScheduler: ReminderScheduler) {
        val meeting = meetingDao.getMeetingById(meetingId)
        reminderDao.getRemindersForMeeting(meetingId).forEach { reminder ->
            reminder.workRequestId?.let { reminderScheduler.cancelReminder(it) }
        }
        if (meeting != null && meeting.audioFilePath.startsWith("/")) {
            runCatching {
                val file = File(meeting.audioFilePath)
                if (file.exists()) file.delete()
            }
        }
        meetingDao.deleteMeeting(meetingId)
    }

    suspend fun addReminder(
        meetingId: Long,
        meetingTitle: String,
        text: String,
        dueAtMillis: Long,
        dueLabel: String,
        workRequestId: String?,
        isAutoDeadline: Boolean = false
    ): Long {
        return reminderDao.insertReminder(
            ReminderEntity(
                meetingId = meetingId,
                meetingTitle = meetingTitle,
                text = text,
                dueAtMillis = dueAtMillis,
                dueLabel = dueLabel,
                isCompleted = false,
                isAutoDeadline = isAutoDeadline,
                workRequestId = workRequestId
            )
        )
    }

    suspend fun toggleReminder(reminderId: Long, completed: Boolean) {
        reminderDao.setCompleted(reminderId, completed)
    }

    suspend fun deleteReminder(reminder: ReminderEntity, reminderScheduler: ReminderScheduler) {
        reminder.workRequestId?.let { reminderScheduler.cancelReminder(it) }
        reminderDao.deleteReminder(reminder.id)
    }

    suspend fun updateFlaskUrl(url: String) = settingsDataStore.updateFlaskBaseUrl(url)
    suspend fun updateEmailSignature(sig: String) = settingsDataStore.updateEmailSignature(sig)
    suspend fun updateAutoClear(enabled: Boolean) = settingsDataStore.updateAutoClear(enabled)
    suspend fun updateThemeMode(mode: ThemeMode) = settingsDataStore.updateThemeMode(mode)
    suspend fun updateAutoDeadlineReminders(enabled: Boolean) = settingsDataStore.updateAutoDeadlineReminders(enabled)
    suspend fun updateDeadlineLeadMinutes(minutes: Long) = settingsDataStore.updateDeadlineLeadMinutes(minutes)
    suspend fun updateUniversalBleDiscovery(enabled: Boolean) = settingsDataStore.updateUniversalBleDiscovery(enabled)
    suspend fun updateAutoSyncOnWifi(enabled: Boolean) = settingsDataStore.updateAutoSyncOnWifi(enabled)
    suspend fun updateSpeakerDiarization(enabled: Boolean) = settingsDataStore.updateSpeakerDiarization(enabled)
    suspend fun updateTranscriptLanguage(language: String) = settingsDataStore.updateTranscriptLanguage(language)
    suspend fun updatePendantLedHaptics(enabled: Boolean) = settingsDataStore.updatePendantLedHaptics(enabled)
    suspend fun updateAudioRetentionDays(days: Int) = settingsDataStore.updateAudioRetentionDays(days)
    suspend fun updateSoftApCredentials(ssid: String, password: String) =
        settingsDataStore.updateSoftApCredentials(ssid, password)
    suspend fun updatePendantWifiUrl(url: String) = settingsDataStore.updatePendantWifiUrl(url)
    suspend fun updateRecordingMode(mode: RecordingMode) = settingsDataStore.updateRecordingMode(mode)

    private fun plainActionItems(value: String): List<String> {
        val trimmed = value.trim()
        val items = if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val parsed = runCatching { JsonParser.parseString(trimmed) }.getOrNull()
                ?: return emptyList()
            extractActionText(parsed)
        } else {
            listOf(trimmed)
        }
        return items.map(String::trim)
            .filter { it.isNotBlank() && !it.isLegacyDummyAction() }
    }

    private fun extractActionText(element: JsonElement): List<String> = when {
        element.isJsonArray -> element.asJsonArray.flatMap(::extractActionText)
        element.isJsonObject -> {
            val obj = element.asJsonObject
            val textKeys = listOf("action_item", "actionItem", "action", "task", "description", "text", "item", "title")
            val textValue = textKeys.firstNotNullOfOrNull { key ->
                obj.entrySet().firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
            }
            textValue?.let(::extractActionText).orEmpty()
        }
        element.isJsonPrimitive && element.asJsonPrimitive.isString -> {
            val text = element.asString.trim()
            if (text.startsWith("{") || text.startsWith("[")) plainActionItems(text) else listOf(text)
        }
        else -> emptyList()
    }

    private fun String.isLegacyDummyAction(): Boolean =
        replace(Regex("^action item\\s*:\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
            .equals(
                "Review this recording and follow up with the team by tomorrow",
                ignoreCase = true
            )
}
