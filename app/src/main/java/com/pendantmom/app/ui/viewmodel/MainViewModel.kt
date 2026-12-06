package com.pendantmom.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pendantmom.app.PendantMomApplication
import com.pendantmom.app.data.local.entity.MeetingEntity
import com.pendantmom.app.data.local.entity.MeetingStatus
import com.pendantmom.app.data.local.entity.RecordingMode
import com.pendantmom.app.data.local.entity.ReminderEntity
import com.pendantmom.app.data.preferences.AppSettings
import com.pendantmom.app.data.preferences.ThemeMode
import com.pendantmom.app.data.repository.PendantRepository
import com.pendantmom.app.service.AudioRecorderAndPlayer
import com.pendantmom.app.service.BleConnectionState
import com.pendantmom.app.service.BlePendantManager
import com.pendantmom.app.service.DeadlineExtractor
import com.pendantmom.app.service.DiscoveredPendant
import com.pendantmom.app.service.PendantPendingFile
import com.pendantmom.app.service.ReminderScheduler
import com.pendantmom.app.service.SmpProtocol
import com.pendantmom.app.service.WifiTransferManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.URI

enum class MeetingFilter(val label: String) {
    ALL("All"),
    PROCESSED("Processed"),
    SYNCED("Synced")
}

enum class ReminderFilter(val label: String) {
    PENDING("Pending"),
    COMPLETED("Completed"),
    OVERDUE("Overdue")
}

class MainViewModel(
    private val repository: PendantRepository,
    private val bleManager: BlePendantManager,
    private val wifiTransferManager: WifiTransferManager,
    private val audioRecorderAndPlayer: AudioRecorderAndPlayer,
    private val reminderScheduler: ReminderScheduler
) : ViewModel() {

    val searchQuery = MutableStateFlow("")
    val meetingFilter = MutableStateFlow(MeetingFilter.ALL)
    val reminderFilter = MutableStateFlow(ReminderFilter.PENDING)
    val isRecordingPhoneClip = MutableStateFlow(false)
    val isUploadingAudio = MutableStateFlow(false)
    val syncStatusBanner = MutableStateFlow<String?>(null)
    val serverHealthStatus = MutableStateFlow<String?>(null)

    val settings: StateFlow<AppSettings> = repository.settings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AppSettings()
    )

    val bleState: StateFlow<BleConnectionState> = bleManager.state
    val wifiQueue: StateFlow<List<PendantPendingFile>> = wifiTransferManager.queue

    val filteredMeetings: StateFlow<List<MeetingEntity>> = combine(
        repository.meetings,
        searchQuery,
        meetingFilter
    ) { meetings, query, filter ->
        val q = query.trim().lowercase()
        meetings.filter { m ->
            val matchesFilter = when (filter) {
                MeetingFilter.ALL -> true
                MeetingFilter.PROCESSED -> m.status == MeetingStatus.PROCESSED
                MeetingFilter.SYNCED -> m.status == MeetingStatus.SYNCED
            }
            val matchesQuery = q.isEmpty() ||
                m.title.lowercase().contains(q) ||
                m.transcript.lowercase().contains(q) ||
                m.actionItems.any { it.lowercase().contains(q) }
            matchesFilter && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allReminders: StateFlow<List<ReminderEntity>> = repository.reminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allMeetings: StateFlow<List<MeetingEntity>> = repository.meetings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val upcomingReminders: StateFlow<List<ReminderEntity>> = repository.upcomingReminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredReminders: StateFlow<List<ReminderEntity>> = combine(
        repository.reminders,
        reminderFilter
    ) { reminders, filter ->
        val now = System.currentTimeMillis()
        when (filter) {
            ReminderFilter.PENDING -> reminders.filter { !it.isCompleted }
            ReminderFilter.COMPLETED -> reminders.filter { it.isCompleted }
            ReminderFilter.OVERDUE -> reminders.filter { !it.isCompleted && it.dueAtMillis < now }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            repository.removeLegacyDummyActionItems(reminderScheduler)
        }

        viewModelScope.launch {
            val currentSettings = repository.settings.first()
            bleManager.setUniversalDiscovery(currentSettings.universalBleDiscovery)
            if (currentSettings.autoDeadlineReminders) {
                repository.meetings.first { it.isNotEmpty() }.forEach { meeting ->
                    autoScheduleDeadlines(meeting, currentSettings)
                }
            }
        }

        viewModelScope.launch {
            bleManager.manifestFiles.collect { files ->
                if (files.isNotEmpty()) {
                    wifiTransferManager.setQueue(files)
                }
            }
        }

        viewModelScope.launch {
            bleManager.transferredPayloads.collect { payload ->
                if (payload.isJsonMeeting) {
                    val obj = runCatching { JSONObject(payload.bytes.decodeToString()) }.getOrNull()
                    if (obj != null) {
                        val title = obj.optString("title")
                            .ifBlank { payload.filename.substringBeforeLast('.', payload.filename) }
                        val transcript = obj.optString("transcript", "")
                        val summary = obj.optString("summary", "")
                        val file = audioRecorderAndPlayer.saveReceivedBytes(payload.filename, payload.bytes)
                        val saved = repository.saveLocalSyncedMeetingEntity(
                            audioFile = file,
                            title = title,
                            durationSeconds = obj.optInt("durationSeconds", 60),
                            mode = settings.value.recordingMode
                        )
                        val updated = saved.copy(
                            status = if (summary.isNotBlank()) MeetingStatus.PROCESSED else MeetingStatus.SYNCED,
                            transcript = transcript.ifBlank { saved.transcript },
                            summary = summary.ifBlank { saved.summary }
                        )
                        repository.updateMeeting(updated)
                        syncStatusBanner.value = "Received \"$title\" via Bluetooth"
                    }
                } else {
                    val savedFile = audioRecorderAndPlayer.saveReceivedBytes(payload.filename, payload.bytes)
                    syncStatusBanner.value = "Received ${payload.filename} over Bluetooth. Processing..."
                    processAudioFile(savedFile)
                }
            }
        }
    }

    fun dismissStatusBanner() {
        syncStatusBanner.value = null
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setMeetingFilter(filter: MeetingFilter) {
        meetingFilter.value = filter
    }

    fun setReminderFilter(filter: ReminderFilter) {
        reminderFilter.value = filter
    }

    fun startBleScan() = bleManager.startScan(settings.value.universalBleDiscovery)
    fun stopBleScan() = bleManager.stopScan()
    fun connectPendant(pendant: DiscoveredPendant) = bleManager.connect(pendant)
    fun connectCustomPendantByMac(address: String, customName: String? = null) =
        bleManager.connectByMac(address, customName)
    fun disconnectPendant() = bleManager.disconnect()

    fun fetchViaBluetooth() {
        if (!bleManager.isBluetoothReady()) {
            syncStatusBanner.value = "Turn on Bluetooth to fetch from your pendant."
            return
        }
        if (!bleState.value.isConnected) {
            syncStatusBanner.value = "Pair/connect a pendant first, then tap Fetch via Bluetooth."
            startBleScan()
            return
        }
        val started = bleManager.requestBleManifestAndSync()
        syncStatusBanner.value = if (started) {
            "Fetching pending recordings/manifest over Bluetooth..."
        } else {
            "Connected BLE device has no writable manifest/command characteristic."
        }
    }

    fun syncViaWifi() {
        viewModelScope.launch {
            val currentSettings = repository.settings.first()
            val bleConnected = bleState.value.isConnected
            if (bleConnected) {
                bleManager.triggerSoftApCommand()
            }

            val session = bleState.value.activeSession
            val targetSsid = session?.ssid?.takeIf { it.isNotBlank() }
                ?: currentSettings.customSoftApSsid
            val targetPass = session?.passphrase?.takeIf { it.isNotBlank() }
                ?: currentSettings.customSoftApPassword
            val targetPort = session?.port ?: SmpProtocol.TCP_PORT

            val pendantHttpUrl = currentSettings.pendantWifiUrl.ifBlank { WifiTransferManager.SOFTAP_HTTP_BASE }
            val tcpHost = runCatching { URI(pendantHttpUrl).host }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: SmpProtocol.SOFTAP_GATEWAY_IP

            // Try SoftAP binding only when BLE session is active or SoftAP SSID is configured as a pendant AP;
            // also allow falling back to the device's current Wi-Fi network so LAN servers work directly.
            val network = if (bleConnected || targetSsid.startsWith("SMP", ignoreCase = true) || targetSsid.contains("Eva", ignoreCase = true)) {
                syncStatusBanner.value = "Connecting to pendant Wi-Fi ($targetSsid)..."
                wifiTransferManager.connectToSoftAp(
                    ssid = targetSsid,
                    passphrase = targetPass
                )
            } else {
                syncStatusBanner.value = "Checking pendant Wi-Fi at $pendantHttpUrl..."
                null
            }

            // 1. Try binary SMP/1.0 TCP transfer first
            val tcpResult = wifiTransferManager.transferViaSmpTcp(
                network = network,
                host = if (network != null) SmpProtocol.SOFTAP_GATEWAY_IP else tcpHost,
                port = targetPort,
                deviceSecret = bleState.value.deviceSecret,
                sessionNonce = session?.sessionNonce
            )

            var syncedCount = 0
            if (tcpResult.isSuccess) {
                val transferred = tcpResult.getOrNull().orEmpty()
                for ((item, localFile) in transferred) {
                    saveAndProcessTransferredFile(localFile, item.filename, item.durationSeconds, currentSettings)
                    syncedCount++
                }
                syncStatusBanner.value = if (syncedCount > 0) {
                    "Synced $syncedCount clip(s) via SMP/1.0 Wi-Fi"
                } else {
                    "Connected to pendant via SMP/1.0, no pending clips."
                }
            } else {
                // 2. HTTP discovery + download fallback (works with ESP32 HTTP SoftAP or backend/app.py /recordings)
                val discovered = wifiTransferManager.discoverRecordingsViaHttp(
                    network = network,
                    baseUrl = pendantHttpUrl
                )
                val items = discovered.getOrElse { wifiTransferManager.queue.value.filter { !it.isSynced } }

                if (items.isEmpty() && discovered.isFailure) {
                    // Also try SoftAP if we hadn't tried binding yet
                    val fallbackNet = if (network == null) {
                        syncStatusBanner.value = "Trying SoftAP $targetSsid..."
                        wifiTransferManager.connectToSoftAp(targetSsid, targetPass)
                    } else null

                    if (fallbackNet != null) {
                        val retryDiscover = wifiTransferManager.discoverRecordingsViaHttp(fallbackNet, WifiTransferManager.SOFTAP_HTTP_BASE)
                        val retryItems = retryDiscover.getOrElse { emptyList() }
                        for (item in retryItems) {
                            wifiTransferManager.downloadRecording(
                                file = item,
                                network = fallbackNet,
                                autoClear = currentSettings.autoClearAfterSync,
                                baseUrl = WifiTransferManager.SOFTAP_HTTP_BASE
                            ).onSuccess { localFile ->
                                saveAndProcessTransferredFile(localFile, item.filename, item.durationSeconds, currentSettings)
                                syncedCount++
                            }
                        }
                    }
                } else {
                    for (item in items.filter { !it.isSynced }) {
                        wifiTransferManager.downloadRecording(
                            file = item,
                            network = network,
                            autoClear = currentSettings.autoClearAfterSync,
                            baseUrl = pendantHttpUrl
                        ).onSuccess { localFile ->
                            saveAndProcessTransferredFile(localFile, item.filename, item.durationSeconds, currentSettings)
                            syncedCount++
                        }
                    }
                }

                if (syncedCount > 0 && currentSettings.autoClearAfterSync && bleConnected) {
                    bleManager.sendAutoClearCommand()
                }

                syncStatusBanner.value = when {
                    syncedCount > 0 -> "Synced $syncedCount clip(s) over Wi-Fi"
                    discovered.isSuccess -> "Connected to $pendantHttpUrl, no new recordings found."
                    else -> "No pendant reachable at $pendantHttpUrl or SoftAP $targetSsid."
                }
            }
            wifiTransferManager.releaseNetworkBinding()
        }
    }

    private suspend fun saveAndProcessTransferredFile(
        localFile: File,
        filename: String,
        durationSeconds: Int,
        currentSettings: AppSettings
    ) {
        val realDuration = audioRecorderAndPlayer.getAudioDurationSeconds(localFile, durationSeconds)
        repository.uploadAndProcessAudio(
            audioFile = localFile,
            durationSeconds = realDuration,
            mode = currentSettings.recordingMode
        ).onSuccess { savedMeeting ->
            autoScheduleDeadlines(savedMeeting, currentSettings)
        }.onFailure {
            val savedLocal = repository.saveLocalSyncedMeetingEntity(
                audioFile = localFile,
                title = filename.substringBeforeLast("."),
                durationSeconds = realDuration,
                mode = currentSettings.recordingMode
            )
            autoScheduleDeadlines(savedLocal, currentSettings)
        }
    }

    fun togglePhoneRecording() {
        if (!isRecordingPhoneClip.value) {
            runCatching {
                audioRecorderAndPlayer.startRecording()
                isRecordingPhoneClip.value = true
                syncStatusBanner.value = "Recording from phone microphone..."
            }.onFailure { err ->
                isRecordingPhoneClip.value = false
                syncStatusBanner.value = "Could not start recording: ${err.message ?: "mic unavailable"}"
            }
        } else {
            val (file, durationSec) = audioRecorderAndPlayer.stopRecording()
            isRecordingPhoneClip.value = false
            if (file != null) {
                processAudioFile(file, durationSec)
            } else {
                syncStatusBanner.value = "Recording was too short or empty."
            }
        }
    }

    fun processAudioFile(file: File, durationSeconds: Int? = null) {
        viewModelScope.launch {
            isUploadingAudio.value = true
            val realDuration = durationSeconds ?: audioRecorderAndPlayer.getAudioDurationSeconds(file)
            val currentSettings = repository.settings.first()
            syncStatusBanner.value = "Uploading ${file.name} to backend..."
            repository.uploadAndProcessAudio(file, realDuration, currentSettings.recordingMode)
                .onSuccess { savedMeeting ->
                    autoScheduleDeadlines(savedMeeting, currentSettings)
                    syncStatusBanner.value = "Processed \"${savedMeeting.title}\""
                }
                .onFailure {
                    val savedLocal = repository.saveLocalSyncedMeetingEntity(
                        audioFile = file,
                        title = file.nameWithoutExtension,
                        durationSeconds = realDuration,
                        mode = currentSettings.recordingMode
                    )
                    autoScheduleDeadlines(savedLocal, currentSettings)
                    syncStatusBanner.value = "Saved locally (${file.name}). Backend unreachable at ${currentSettings.flaskBaseUrl}."
                }
            isUploadingAudio.value = false
        }
    }

    fun deleteMeeting(meetingId: Long) {
        viewModelScope.launch {
            repository.deleteMeeting(meetingId, reminderScheduler)
            syncStatusBanner.value = "Meeting deleted"
        }
    }

    fun deleteReminder(reminder: ReminderEntity) {
        viewModelScope.launch {
            repository.deleteReminder(reminder, reminderScheduler)
            syncStatusBanner.value = "Reminder deleted"
        }
    }

    fun checkServerHealth(overrideBaseUrl: String? = null) {
        viewModelScope.launch {
            serverHealthStatus.value = "Testing server connection..."
            repository.checkServerHealth(overrideBaseUrl)
                .onSuccess { health ->
                    val stt = health.transcriptionEngine ?: "unknown"
                    val llm = health.llmEngine ?: "extractive"
                    serverHealthStatus.value = "Connected · ${health.service ?: "Eva Backend"} ($stt / $llm)"
                }
                .onFailure { err ->
                    serverHealthStatus.value = "Unreachable: ${err.message ?: "connection failed"}"
                }
        }
    }

    fun scanExistingMeetingsForDeadlines() {
        viewModelScope.launch {
            val currentSettings = repository.settings.first()
            if (!currentSettings.autoDeadlineReminders) return@launch
            val allMeetings = repository.meetings.first()
            for (meeting in allMeetings) {
                autoScheduleDeadlines(meeting, currentSettings)
            }
        }
    }

    private suspend fun autoScheduleDeadlines(
        meeting: MeetingEntity,
        currentSettings: AppSettings
    ) {
        if (!currentSettings.autoDeadlineReminders) return
        val existing = repository.reminders.first()
        val leadMs = currentSettings.deadlineLeadMinutes.coerceAtLeast(15L) * 60_000L
        val leadHours = (currentSettings.deadlineLeadMinutes / 60L).coerceAtLeast(1L)
        val detected = DeadlineExtractor.extract(meeting)

        for (deadline in detected) {
            val duplicate = existing.any {
                it.meetingId == meeting.id &&
                    it.text.equals(deadline.text, ignoreCase = true)
            }
            if (duplicate) continue

            val triggerAt = maxOf(System.currentTimeMillis() + 60_000L, deadline.deadlineAtMillis - leadMs)
            val workId = reminderScheduler.scheduleDeadlineBeforehand(
                meetingTitle = meeting.title,
                deadlineText = "${deadline.text} (Due ${deadline.deadlineLabel})",
                triggerAtMillis = triggerAt
            )
            repository.addReminder(
                meetingId = meeting.id,
                meetingTitle = meeting.title,
                text = deadline.text,
                dueAtMillis = triggerAt,
                dueLabel = "Notify ${leadHours}h before · Due ${deadline.deadlineLabel}",
                workRequestId = workId,
                isAutoDeadline = true
            )
        }
    }

    fun toggleReminderCompleted(reminderId: Long, completed: Boolean) {
        viewModelScope.launch {
            repository.toggleReminder(reminderId, completed)
        }
    }

    fun scheduleReminderNotification(
        meetingId: Long,
        meetingTitle: String,
        text: String,
        delayMinutes: Long,
        dueLabel: String
    ) {
        viewModelScope.launch {
            val workId = reminderScheduler.scheduleReminder(meetingTitle, text, delayMinutes)
            val dueMillis = System.currentTimeMillis() + delayMinutes * 60_000L
            repository.addReminder(meetingId, meetingTitle, text, dueMillis, dueLabel, workId)
        }
    }

    fun updateFlaskUrl(url: String) = viewModelScope.launch { repository.updateFlaskUrl(url) }
    fun updateEmailSignature(sig: String) = viewModelScope.launch { repository.updateEmailSignature(sig) }
    fun updateAutoClear(enabled: Boolean) = viewModelScope.launch { repository.updateAutoClear(enabled) }
    fun updateThemeMode(mode: ThemeMode) = viewModelScope.launch { repository.updateThemeMode(mode) }
    fun updateAutoDeadlineReminders(enabled: Boolean) = viewModelScope.launch {
        repository.updateAutoDeadlineReminders(enabled)
        if (enabled) scanExistingMeetingsForDeadlines()
    }
    fun updateDeadlineLeadMinutes(minutes: Long) = viewModelScope.launch {
        repository.updateDeadlineLeadMinutes(minutes)
    }
    fun updateUniversalBleDiscovery(enabled: Boolean) = viewModelScope.launch {
        bleManager.setUniversalDiscovery(enabled)
        repository.updateUniversalBleDiscovery(enabled)
    }
    fun updateAutoSyncOnWifi(enabled: Boolean) = viewModelScope.launch { repository.updateAutoSyncOnWifi(enabled) }
    fun updateSpeakerDiarization(enabled: Boolean) = viewModelScope.launch { repository.updateSpeakerDiarization(enabled) }
    fun updateTranscriptLanguage(language: String) = viewModelScope.launch { repository.updateTranscriptLanguage(language) }
    fun updatePendantLedHaptics(enabled: Boolean) = viewModelScope.launch { repository.updatePendantLedHaptics(enabled) }
    fun updateAudioRetentionDays(days: Int) = viewModelScope.launch { repository.updateAudioRetentionDays(days) }
    fun updateSoftApCredentials(ssid: String, password: String) = viewModelScope.launch {
        repository.updateSoftApCredentials(ssid, password)
    }
    fun updatePendantWifiUrl(url: String) = viewModelScope.launch {
        repository.updatePendantWifiUrl(url)
    }
    fun updateRecordingMode(mode: RecordingMode) = viewModelScope.launch { repository.updateRecordingMode(mode) }

    class Factory(private val app: PendantMomApplication) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(
                repository = app.repository,
                bleManager = app.bleManager,
                wifiTransferManager = app.wifiTransferManager,
                audioRecorderAndPlayer = app.audioRecorderAndPlayer,
                reminderScheduler = app.reminderScheduler
            ) as T
        }
    }
}
