package com.pendantmom.app

import android.app.Application
import com.pendantmom.app.data.local.PendantDatabase
import com.pendantmom.app.data.preferences.SettingsDataStore
import com.pendantmom.app.data.remote.PendantApiService
import com.pendantmom.app.data.repository.PendantRepository
import com.pendantmom.app.service.AudioRecorderAndPlayer
import com.pendantmom.app.service.BlePendantManager
import com.pendantmom.app.service.ReminderScheduler
import com.pendantmom.app.service.WifiTransferManager

class PendantMomApplication : Application() {
    val database by lazy { PendantDatabase.getInstance(this) }
    val settingsDataStore by lazy { SettingsDataStore(this) }
    val apiService by lazy { PendantApiService.create() }
    val repository by lazy {
        PendantRepository(
            meetingDao = database.meetingDao(),
            reminderDao = database.reminderDao(),
            settingsDataStore = settingsDataStore,
            apiService = apiService
        )
    }
    val bleManager by lazy { BlePendantManager(this) }
    val wifiTransferManager by lazy { WifiTransferManager(this) }
    val audioRecorderAndPlayer by lazy { AudioRecorderAndPlayer(this) }
    val reminderScheduler by lazy { ReminderScheduler(this) }
}
