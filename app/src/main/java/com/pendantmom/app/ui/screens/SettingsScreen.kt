package com.pendantmom.app.ui.screens

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AppBarDefaults
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Card
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Scaffold
import androidx.compose.material.ScaffoldDefaults
import androidx.compose.material.Surface
import androidx.compose.material.Switch
import androidx.compose.material.Text
import androidx.compose.material.TopAppBar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pendantmom.app.data.preferences.ThemeMode
import com.pendantmom.app.ui.theme.EvaTheme
import com.pendantmom.app.ui.theme.evaOutlinedTextFieldColors
import com.pendantmom.app.ui.theme.evaSwitchColors
import com.pendantmom.app.ui.viewmodel.MainViewModel

private enum class SettingsSectionTab(val label: String) {
    PREFERENCES("Preferences"),
    HELP("Help & Guide")
}

private data class GuideStep(
    val icon: ImageVector,
    val title: String,
    val summary: String,
    val steps: List<String>
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val colors = EvaTheme.colors
    val settings by viewModel.settings.collectAsState()
    val serverHealthStatus by viewModel.serverHealthStatus.collectAsState()
    val systemDark = isSystemInDarkTheme()

    var activeSection by remember { mutableStateOf(SettingsSectionTab.PREFERENCES) }
    var flaskUrlInput by remember(settings.flaskBaseUrl) { mutableStateOf(settings.flaskBaseUrl) }
    var pendantWifiUrlInput by remember(settings.pendantWifiUrl) { mutableStateOf(settings.pendantWifiUrl) }
    var signatureInput by remember(settings.emailSignature) { mutableStateOf(settings.emailSignature) }
    var softApSsidInput by remember(settings.customSoftApSsid) { mutableStateOf(settings.customSoftApSsid) }
    var softApPassInput by remember(settings.customSoftApPassword) { mutableStateOf(settings.customSoftApPassword) }

    Scaffold(
        backgroundColor = colors.mainBackground,
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets,
        topBar = {
            TopAppBar(
                windowInsets = AppBarDefaults.topAppBarWindowInsets,
                backgroundColor = colors.cardSurface,
                contentColor = colors.primaryInk,
                elevation = 2.dp,
                title = { Text("Settings", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Sub-tab switcher: Preferences | Help & Guide
            Surface(
                shape = CircleShape,
                color = colors.selectorControl.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SettingsSectionTab.entries.forEach { tab ->
                        val selected = activeSection == tab
                        Button(
                            onClick = { activeSection = tab },
                            shape = CircleShape,
                            elevation = null,
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = if (selected) colors.primaryInk else Color.Transparent,
                                contentColor = if (selected) colors.onPrimaryInk else colors.secondaryText
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minWidth = 1.dp, minHeight = 40.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = if (tab == SettingsSectionTab.PREFERENCES) Icons.Default.Tune else Icons.Default.HelpOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tab.label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (activeSection == SettingsSectionTab.PREFERENCES) {
                // Appearance (System / Light / Dark)
                Card(
                    backgroundColor = colors.cardSurface,
                    shape = RoundedCornerShape(24.dp),
                    elevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column {
                            Text("Appearance", style = MaterialTheme.typography.subtitle1)
                            Text(
                                when (settings.themeMode) {
                                    ThemeMode.SYSTEM -> "Following device theme (currently ${if (systemDark) "Dark" else "Light"})"
                                    ThemeMode.LIGHT -> "Always using crisp Daylight palette"
                                    ThemeMode.DARK -> "Always using low-glare Dark palette"
                                },
                                style = MaterialTheme.typography.body2
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                val selected = settings.themeMode == mode
                                val icon = when (mode) {
                                    ThemeMode.SYSTEM -> Icons.Default.PhoneAndroid
                                    ThemeMode.LIGHT -> Icons.Default.LightMode
                                    ThemeMode.DARK -> Icons.Default.DarkMode
                                }
                                Button(
                                    onClick = { viewModel.updateThemeMode(mode) },
                                    shape = CircleShape,
                                    elevation = null,
                                    colors = ButtonDefaults.buttonColors(
                                        backgroundColor = if (selected) colors.primaryInk else colors.selectorControl,
                                        contentColor = if (selected) colors.onPrimaryInk else colors.primaryInk
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minWidth = 1.dp, minHeight = 40.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = mode.label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Automatic Deadline Reminders
                Card(
                    backgroundColor = colors.cardSurface,
                    shape = RoundedCornerShape(24.dp),
                    elevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Automatic Deadline Reminders", style = MaterialTheme.typography.subtitle1)
                                Text(
                                    "Detect deadlines in transcribed meetings and send advance phone notifications automatically",
                                    style = MaterialTheme.typography.body2
                                )
                            }
                            Switch(
                                checked = settings.autoDeadlineReminders,
                                onCheckedChange = viewModel::updateAutoDeadlineReminders,
                                colors = evaSwitchColors()
                            )
                        }

                        Text("Notify beforehand", style = MaterialTheme.typography.caption)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(60L to "1h", 180L to "3h", 720L to "12h", 1440L to "1d").forEach { (mins, label) ->
                                val selected = settings.deadlineLeadMinutes == mins
                                Button(
                                    onClick = { viewModel.updateDeadlineLeadMinutes(mins) },
                                    enabled = settings.autoDeadlineReminders,
                                    shape = CircleShape,
                                    elevation = null,
                                    colors = ButtonDefaults.buttonColors(
                                        backgroundColor = if (selected) colors.primaryInk else colors.selectorControl,
                                        contentColor = if (selected) colors.onPrimaryInk else colors.primaryInk,
                                        disabledBackgroundColor = if (selected) colors.primaryInk.copy(alpha = 0.35f) else colors.selectorControl.copy(alpha = 0.45f),
                                        disabledContentColor = if (selected) colors.onPrimaryInk.copy(alpha = 0.7f) else colors.secondaryText.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minWidth = 1.dp, minHeight = 36.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text(label, fontSize = 12.sp, maxLines = 1, softWrap = false)
                                }
                            }
                        }

                    }
                }

                // Wearable & Sync Automation
                Card(
                    backgroundColor = colors.cardSurface,
                    shape = RoundedCornerShape(24.dp),
                    elevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Wearable & Sync Automation", style = MaterialTheme.typography.subtitle1)

                        SettingToggleRow(
                            title = "Pair Any Bluetooth Pendant",
                            subtitle = "Scan custom ESP32/nRF52 pendants alongside Eva units",
                            checked = settings.universalBleDiscovery,
                            onCheckedChange = viewModel::updateUniversalBleDiscovery
                        )
                        SettingToggleRow(
                            title = "Auto-sync via Wi-Fi on Dock",
                            subtitle = "Automatically download .wav clips when SoftAP appears",
                            checked = settings.autoSyncOnWifi,
                            onCheckedChange = viewModel::updateAutoSyncOnWifi
                        )
                        SettingToggleRow(
                            title = "Pendant LED & Haptic Feedback",
                            subtitle = "Blink status LED and buzz softly on capture start/stop",
                            checked = settings.pendantLedHaptics,
                            onCheckedChange = viewModel::updatePendantLedHaptics
                        )
                        SettingToggleRow(
                            title = "Auto-clear pendant after sync",
                            subtitle = "Free onboard pendant flash once Flask confirms processing",
                            checked = settings.autoClearAfterSync,
                            onCheckedChange = viewModel::updateAutoClear
                        )
                    }
                }

                // Audio & Retention
                Card(
                    backgroundColor = colors.cardSurface,
                    shape = RoundedCornerShape(24.dp),
                    elevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Audio & Speaker Settings", style = MaterialTheme.typography.subtitle1)

                        Text("Local Audio Retention", style = MaterialTheme.typography.caption)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(30 to "30d", 90 to "90d", 180 to "180d", -1 to "Forever").forEach { (days, label) ->
                                val selected = settings.audioRetentionDays == days
                                Button(
                                    onClick = { viewModel.updateAudioRetentionDays(days) },
                                    shape = CircleShape,
                                    elevation = null,
                                    colors = ButtonDefaults.buttonColors(
                                        backgroundColor = if (selected) colors.primaryInk else colors.selectorControl,
                                        contentColor = if (selected) colors.onPrimaryInk else colors.primaryInk
                                    ),
                                    modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 36.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Text(label, fontSize = 12.sp, maxLines = 1, softWrap = false)
                                }
                            }
                        }

                        SettingToggleRow(
                            title = "Speaker Diarization",
                            subtitle = "Separate Speaker 1, Speaker 2, etc. in minutes",
                            checked = settings.speakerDiarization,
                            onCheckedChange = viewModel::updateSpeakerDiarization
                        )
                    }
                }

                // Server, SoftAP & Email Config
                Card(
                    backgroundColor = colors.cardSurface,
                    shape = RoundedCornerShape(24.dp),
                    elevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Server, SoftAP & Email Config", style = MaterialTheme.typography.subtitle1)
                        Text(
                            "Run backend/app.py on your computer, then point Flask Server Base URL to http://10.0.2.2:5000 (emulator) or http://<PC-LAN-IP>:5000 (physical phone).",
                            style = MaterialTheme.typography.caption
                        )
                        OutlinedTextField(
                            value = flaskUrlInput,
                            onValueChange = { flaskUrlInput = it },
                            label = { Text("Flask Server Base URL") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = evaOutlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                viewModel.updateFlaskUrl(flaskUrlInput)
                                viewModel.checkServerHealth(flaskUrlInput)
                            },
                            shape = CircleShape,
                            elevation = null,
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = colors.quickTileBg,
                                contentColor = colors.primaryInk
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 42.dp)
                        ) {
                            Text("Test Server Connection", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                        if (serverHealthStatus != null) {
                            val statusText = serverHealthStatus.orEmpty()
                            Text(
                                text = statusText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = when {
                                    statusText.startsWith("Connected") -> colors.connectedDot
                                    statusText.startsWith("Unreachable") -> colors.overdueCrimson
                                    else -> colors.secondaryText
                                }
                            )
                        }
                        OutlinedTextField(
                            value = pendantWifiUrlInput,
                            onValueChange = { pendantWifiUrlInput = it },
                            label = { Text("Pendant Wi-Fi Sync URL") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = evaOutlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = softApSsidInput,
                                onValueChange = { softApSsidInput = it },
                                label = { Text("SoftAP SSID") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = evaOutlinedTextFieldColors(),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            OutlinedTextField(
                                value = softApPassInput,
                                onValueChange = { softApPassInput = it },
                                label = { Text("Passkey") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = evaOutlinedTextFieldColors(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = signatureInput,
                            onValueChange = { signatureInput = it },
                            label = { Text("Default Email Signature") },
                            shape = RoundedCornerShape(14.dp),
                            colors = evaOutlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                viewModel.updateFlaskUrl(flaskUrlInput)
                                viewModel.updatePendantWifiUrl(pendantWifiUrlInput)
                                viewModel.updateEmailSignature(signatureInput)
                                viewModel.updateSoftApCredentials(softApSsidInput, softApPassInput)
                            },
                            shape = CircleShape,
                            elevation = null,
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = colors.primaryInk,
                                contentColor = colors.onPrimaryInk
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 46.dp)
                        ) {
                            Text("Save Configuration", maxLines = 1, softWrap = false)
                        }
                    }
                }
            } else {
                // Help & Guide Tab
                val guideItems = remember {
                    listOf(
                        GuideStep(
                            icon = Icons.Default.Bluetooth,
                            title = "1. Pairing Official or Custom Pendants",
                            summary = "Connect any Eva pendant or custom DIY ESP32/nRF52 BLE wearable.",
                            steps = listOf(
                                "Enable 'Pair Any Bluetooth Pendant' in Preferences.",
                                "Open the Device tab and grant Bluetooth Scan & Connect permissions.",
                                "Tap 'Scan BLE' to discover nearby hardware or pair directly by MAC address."
                            )
                        ),
                        GuideStep(
                            icon = Icons.Default.Wifi,
                            title = "2. SMP/1.0 SoftAP & Wi-Fi Sync",
                            summary = "Transfer 5-minute .wav segments over ephemeral SoftAP TCP (192.168.4.1:49152) or LAN.",
                            steps = listOf(
                                "Ensure your Flask backend URL is set under Server Config (default Wi-Fi: Infectednetwork).",
                                "SMP/1.0 pendants generate a one-time SoftAP SSID/passkey over BLE SyncSession and verify CRC32 + SHA-256 before COMMIT.",
                                "Tap 'Sync via Wi-Fi' on Device & Sync to download pending segments and transcribe."
                            )
                        ),
                        GuideStep(
                            icon = Icons.Default.NotificationsActive,
                            title = "3. Automatic Deadline Alerts",
                            summary = "Eva detects dates in meeting transcripts and schedules advance alerts.",
                            steps = listOf(
                                "Turn on 'Automatic Deadline Reminders' and choose a lead time (1h–1d).",
                                "Deadlines found in processed meeting transcripts create reminder alerts.",
                                "Auto-detected reminders are marked inside the Reminders screen."
                            )
                        ),
                        GuideStep(
                            icon = Icons.Default.Mic,
                            title = "4. Transcription & Meeting Notes",
                            summary = "Audio is transcribed automatically and meeting notes use only the transcript.",
                            steps = listOf(
                                "Record or sync audio, then tap 'Generate MoM' to process it with the server.",
                                "Transcription detects the spoken language automatically.",
                                "Review the transcript, summary, discussion points, decisions, and mentioned action items."
                            )
                        ),
                        GuideStep(
                            icon = Icons.Default.Edit,
                            title = "5. Editing, Audio Playback & Email",
                            summary = "Review, tweak, and distribute formatted meeting minutes in seconds.",
                            steps = listOf(
                                "Open any flashcard to scrub audio at 1x, 1.5x, or 2x speed.",
                                "Tap the inline Edit icon to polish summary points or action items.",
                                "Use 'Share via Email' to launch your mail client pre-filled with MoM."
                            )
                        ),
                        GuideStep(
                            icon = Icons.Default.PhoneAndroid,
                            title = "6. System Theme & Audio Retention",
                            summary = "Match your phone's dark/light schedule and keep storage tidy.",
                            steps = listOf(
                                "Select 'System' under Appearance to switch automatically with Android.",
                                "Pick a retention window (30d–Forever) to control local .wav cleanup.",
                                "Enable 'Auto-clear pendant after sync' to reclaim wearable flash."
                            )
                        )
                    )
                }

                Card(
                    backgroundColor = colors.syncedAudioTint,
                    shape = RoundedCornerShape(24.dp),
                    elevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Eva Quick-Start Guide", style = MaterialTheme.typography.subtitle1, fontWeight = FontWeight.Bold)
                        Text(
                            "Everything you need to pair your wearable, automate deadline reminders, and manage minutes effortlessly.",
                            style = MaterialTheme.typography.body2
                        )
                    }
                }

                guideItems.forEach { item ->
                    Card(
                        backgroundColor = colors.cardSurface,
                        shape = RoundedCornerShape(24.dp),
                        elevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.quickTileBg,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = null,
                                        tint = colors.primaryInk,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                                Text(item.title, style = MaterialTheme.typography.subtitle1, fontWeight = FontWeight.SemiBold)
                            }
                            Text(item.summary, style = MaterialTheme.typography.body2)
                            Spacer(Modifier.height(2.dp))
                            item.steps.forEachIndexed { idx, step ->
                                Text(
                                    text = "${idx + 1}. $step",
                                    fontSize = 12.sp,
                                    color = colors.secondaryText,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.body1, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.body2)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = evaSwitchColors()
        )
    }
}
