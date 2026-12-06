package com.pendantmom.app.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pendantmom.app.data.local.entity.RecordingMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "pendant_settings")
private const val DEFAULT_FLASK_BASE_URL = "https://eva-app-sltl.onrender.com"
private const val LEGACY_FLASK_BASE_URL = "http://192.168.1.15:5000"

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

data class AppSettings(
    val flaskBaseUrl: String = DEFAULT_FLASK_BASE_URL,
    val emailSignature: String = "Sent via Eva Wearable",
    val autoClearAfterSync: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val autoDeadlineReminders: Boolean = true,
    val deadlineLeadMinutes: Long = 180L,
    val universalBleDiscovery: Boolean = true,
    val autoSyncOnWifi: Boolean = true,
    val speakerDiarization: Boolean = true,
    val transcriptLanguage: String = "Auto-Detect",
    val pendantLedHaptics: Boolean = true,
    val audioRetentionDays: Int = 90,
    val customSoftApSsid: String = "Infectednetwork",
    val customSoftApPassword: String = "87654321",
    val pendantWifiUrl: String = "http://192.168.4.1:8080",
    val recordingMode: RecordingMode = RecordingMode.FORMAL_MEETING
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val FLASK_BASE_URL = stringPreferencesKey("flask_base_url")
        val EMAIL_SIGNATURE = stringPreferencesKey("email_signature")
        val AUTO_CLEAR = booleanPreferencesKey("auto_clear_after_sync")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_DEADLINE_REMINDERS = booleanPreferencesKey("auto_deadline_reminders")
        val DEADLINE_LEAD_MINUTES = longPreferencesKey("deadline_lead_minutes")
        val UNIVERSAL_BLE_DISCOVERY = booleanPreferencesKey("universal_ble_discovery")
        val AUTO_SYNC_ON_WIFI = booleanPreferencesKey("auto_sync_on_wifi")
        val SPEAKER_DIARIZATION = booleanPreferencesKey("speaker_diarization")
        val TRANSCRIPT_LANGUAGE = stringPreferencesKey("transcript_language")
        val PENDANT_LED_HAPTICS = booleanPreferencesKey("pendant_led_haptics")
        val AUDIO_RETENTION_DAYS = intPreferencesKey("audio_retention_days")
        val SOFTAP_SSID = stringPreferencesKey("softap_ssid")
        val SOFTAP_PASSWORD = stringPreferencesKey("softap_password")
        val PENDANT_WIFI_URL = stringPreferencesKey("pendant_wifi_url")
        val RECORDING_MODE = stringPreferencesKey("recording_mode")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val savedFlaskBaseUrl = prefs[Keys.FLASK_BASE_URL]?.trim()?.trimEnd('/')
        val modeName = prefs[Keys.RECORDING_MODE] ?: RecordingMode.FORMAL_MEETING.name
        val savedTheme = prefs[Keys.THEME_MODE]
        val resolvedTheme = if (savedTheme != null) {
            runCatching { ThemeMode.valueOf(savedTheme) }.getOrDefault(ThemeMode.SYSTEM)
        } else {
            when (prefs[Keys.DARK_MODE]) {
                true -> ThemeMode.DARK
                false -> ThemeMode.LIGHT
                null -> ThemeMode.SYSTEM
            }
        }
        AppSettings(
            flaskBaseUrl = if (savedFlaskBaseUrl.isNullOrBlank() ||
                savedFlaskBaseUrl == LEGACY_FLASK_BASE_URL
            ) {
                DEFAULT_FLASK_BASE_URL
            } else {
                savedFlaskBaseUrl
            },
            emailSignature = prefs[Keys.EMAIL_SIGNATURE] ?: "Sent via Eva Wearable",
            autoClearAfterSync = prefs[Keys.AUTO_CLEAR] ?: true,
            themeMode = resolvedTheme,
            autoDeadlineReminders = prefs[Keys.AUTO_DEADLINE_REMINDERS] ?: true,
            deadlineLeadMinutes = prefs[Keys.DEADLINE_LEAD_MINUTES] ?: 180L,
            universalBleDiscovery = prefs[Keys.UNIVERSAL_BLE_DISCOVERY] ?: true,
            autoSyncOnWifi = prefs[Keys.AUTO_SYNC_ON_WIFI] ?: true,
            speakerDiarization = prefs[Keys.SPEAKER_DIARIZATION] ?: true,
            transcriptLanguage = prefs[Keys.TRANSCRIPT_LANGUAGE] ?: "Auto-Detect",
            pendantLedHaptics = prefs[Keys.PENDANT_LED_HAPTICS] ?: true,
            audioRetentionDays = prefs[Keys.AUDIO_RETENTION_DAYS] ?: 90,
            customSoftApSsid = prefs[Keys.SOFTAP_SSID] ?: "Infectednetwork",
            customSoftApPassword = prefs[Keys.SOFTAP_PASSWORD] ?: "87654321",
            pendantWifiUrl = prefs[Keys.PENDANT_WIFI_URL] ?: "http://192.168.4.1:8080",
            recordingMode = runCatching { RecordingMode.valueOf(modeName) }
                .getOrDefault(RecordingMode.FORMAL_MEETING)
        )
    }

    suspend fun updateFlaskBaseUrl(url: String) {
        context.dataStore.edit { it[Keys.FLASK_BASE_URL] = url.trimEnd('/') }
    }

    suspend fun updateEmailSignature(signature: String) {
        context.dataStore.edit { it[Keys.EMAIL_SIGNATURE] = signature }
    }

    suspend fun updateAutoClear(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CLEAR] = enabled }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.dataStore.edit {
            it[Keys.THEME_MODE] = mode.name
            it.remove(Keys.DARK_MODE)
        }
    }

    suspend fun updateAutoDeadlineReminders(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_DEADLINE_REMINDERS] = enabled }
    }

    suspend fun updateDeadlineLeadMinutes(minutes: Long) {
        context.dataStore.edit { it[Keys.DEADLINE_LEAD_MINUTES] = minutes.coerceAtLeast(15L) }
    }

    suspend fun updateUniversalBleDiscovery(enabled: Boolean) {
        context.dataStore.edit { it[Keys.UNIVERSAL_BLE_DISCOVERY] = enabled }
    }

    suspend fun updateAutoSyncOnWifi(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SYNC_ON_WIFI] = enabled }
    }

    suspend fun updateSpeakerDiarization(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SPEAKER_DIARIZATION] = enabled }
    }

    suspend fun updateTranscriptLanguage(language: String) {
        context.dataStore.edit { it[Keys.TRANSCRIPT_LANGUAGE] = language }
    }

    suspend fun updatePendantLedHaptics(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PENDANT_LED_HAPTICS] = enabled }
    }

    suspend fun updateAudioRetentionDays(days: Int) {
        context.dataStore.edit { it[Keys.AUDIO_RETENTION_DAYS] = days }
    }

    suspend fun updateSoftApCredentials(ssid: String, password: String) {
        context.dataStore.edit {
            it[Keys.SOFTAP_SSID] = ssid.ifBlank { "Infectednetwork" }
            it[Keys.SOFTAP_PASSWORD] = password
        }
    }

    suspend fun updatePendantWifiUrl(url: String) {
        context.dataStore.edit {
            it[Keys.PENDANT_WIFI_URL] = url.trim().trimEnd('/').ifBlank { "http://192.168.4.1:8080" }
        }
    }

    suspend fun updateRecordingMode(mode: RecordingMode) {
        context.dataStore.edit { it[Keys.RECORDING_MODE] = mode.name }
    }
}
