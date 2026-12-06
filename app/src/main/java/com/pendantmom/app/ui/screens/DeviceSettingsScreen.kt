package com.pendantmom.app.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Button
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.Card
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Surface
import androidx.compose.material.Switch
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pendantmom.app.ui.theme.BannerShape
import com.pendantmom.app.ui.theme.EvaTheme
import com.pendantmom.app.ui.theme.evaOutlinedTextFieldColors
import com.pendantmom.app.ui.theme.evaSwitchColors
import com.pendantmom.app.ui.viewmodel.MainViewModel
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceSettingsScreen(viewModel: MainViewModel) {
    val colors = EvaTheme.colors
    val context = LocalContext.current
    val bleState by viewModel.bleState.collectAsState()
    val queue by viewModel.wifiQueue.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val statusBanner by viewModel.syncStatusBanner.collectAsState()
    val isRecording by viewModel.isRecordingPhoneClip.collectAsState()
    val isUploading by viewModel.isUploadingAudio.collectAsState()
    val pendingCount = queue.count { !it.isSynced }

    var customMac by remember { mutableStateOf("") }
    var customName by remember { mutableStateOf("") }
    var pendantWifiUrlInput by remember(settings.pendantWifiUrl) { mutableStateOf(settings.pendantWifiUrl) }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            viewModel.startBleScan()
        } else {
            viewModel.syncStatusBanner.value = "Bluetooth permission is required to scan/fetch from pendant."
        }
    }

    val requestBlePermissionsAndScan = {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        blePermissionLauncher.launch(perms)
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.togglePhoneRecording()
        } else {
            viewModel.syncStatusBanner.value = "Microphone permission is required to record audio."
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val fileName = context.contentResolver.query(it, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (c.moveToFirst() && idx >= 0) c.getString(idx) else "imported_audio.wav"
            } ?: "imported_audio.wav"
            val dest = File(context.filesDir, fileName)
            context.contentResolver.openInputStream(it)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
            viewModel.processAudioFile(dest)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.mainBackground)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Device & Sync", style = MaterialTheme.typography.h5)

        if (statusBanner != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.syncedAudioTint,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = statusBanner.orEmpty(),
                        style = MaterialTheme.typography.body2,
                        color = colors.primaryInk,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { viewModel.dismissStatusBanner() },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss",
                            tint = colors.primaryInk,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (isUploading) {
            LinearProgressIndicator(
                color = colors.primaryInk,
                backgroundColor = colors.selectorControl,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Connection Banner when no pendant is paired (moved from Home)
        if (!bleState.isConnected) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(BannerShape)
                    .background(colors.connectBanner)
                    .clickable(onClick = requestBlePermissionsAndScan)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Tap to connect",
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primaryInk
                        )
                        Text(
                            text = "Pair your Eva or custom DIY wearable via BLE",
                            fontSize = 12.sp,
                            color = colors.secondaryText
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.Bluetooth,
                        contentDescription = "Connect",
                        tint = colors.primaryInk
                    )
                }
            }
        }

        // Device Status Card (moved from Home)
        Card(
            backgroundColor = colors.deviceStatusCard,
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    if (bleState.isConnected) colors.connectedDot
                                    else colors.secondaryText
                                )
                        )
                        Text(
                            text = bleState.connectedDeviceName ?: "Eva · Idle / Ready",
                            style = MaterialTheme.typography.subtitle1
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BatteryChargingFull,
                            contentDescription = "Battery",
                            tint = colors.batteryCoral,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${bleState.batteryPercent}%",
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primaryInk
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = "Onboard Storage: ${bleState.storageUsedMb} MB / ${bleState.storageTotalMb} MB",
                            fontSize = 12.sp,
                            color = colors.primaryInk
                        )
                        Text(
                            text = if (pendingCount > 0) "$pendingCount unsynced WAV clips ready" else "All recordings synced",
                            fontSize = 12.sp,
                            color = colors.secondaryText
                        )
                    }
                    Button(
                        onClick = {
                            viewModel.updatePendantWifiUrl(pendantWifiUrlInput)
                            viewModel.syncViaWifi()
                        },
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = colors.cardSurface,
                            contentColor = colors.primaryInk
                        ),
                        shape = CircleShape,
                        elevation = ButtonDefaults.elevation(1.dp),
                        modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 38.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Wifi,
                            contentDescription = "Sync via Wi-Fi",
                            tint = colors.wifiLinkBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Sync via Wi-Fi",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Capture, Upload & Fetch Actions Card
        Card(
            backgroundColor = colors.cardSurface,
            shape = RoundedCornerShape(24.dp),
            elevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Fetch, Record & Upload", style = MaterialTheme.typography.subtitle1)
                Text(
                    "Fetch meetings from your pendant via Bluetooth or Wi-Fi, record with your phone mic, or import an audio file.",
                    style = MaterialTheme.typography.body2
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (bleState.isConnected) {
                                viewModel.fetchViaBluetooth()
                            } else {
                                requestBlePermissionsAndScan()
                                viewModel.fetchViaBluetooth()
                            }
                        },
                        shape = CircleShape,
                        elevation = null,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = colors.primaryInk,
                            contentColor = colors.onPrimaryInk
                        ),
                        modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 38.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Fetch via Bluetooth", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }

                    Button(
                        onClick = {
                            viewModel.updatePendantWifiUrl(pendantWifiUrlInput)
                            viewModel.syncViaWifi()
                        },
                        shape = CircleShape,
                        elevation = null,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = colors.selectorControl,
                            contentColor = colors.primaryInk
                        ),
                        modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 38.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Fetch via Wi-Fi", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }

                    Button(
                        onClick = {
                            if (isRecording) {
                                viewModel.togglePhoneRecording()
                            } else {
                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        shape = CircleShape,
                        elevation = null,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = if (isRecording) colors.overdueCrimson else colors.quickTileBg,
                            contentColor = if (isRecording) Color.White else colors.primaryInk
                        ),
                        modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 38.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isRecording) "Stop & Process" else "Record Mic",
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = { filePickerLauncher.launch("audio/*") },
                        shape = CircleShape,
                        elevation = null,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = colors.selectorControl,
                            contentColor = colors.primaryInk
                        ),
                        modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 38.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Upload Audio", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // Universal BLE Device Discovery Card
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
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (bleState.isConnected) colors.connectedDot else colors.secondaryText)
                        )
                        Text("BLE Discovery & Compatibility", style = MaterialTheme.typography.subtitle1)
                    }
                    Button(
                        onClick = {
                            if (bleState.isConnected) {
                                viewModel.disconnectPendant()
                            } else if (bleState.isScanning) {
                                viewModel.stopBleScan()
                            } else {
                                requestBlePermissionsAndScan()
                            }
                        },
                        shape = CircleShape,
                        elevation = null,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = colors.primaryInk,
                            contentColor = colors.onPrimaryInk
                        ),
                        modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 38.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            if (bleState.isScanning) Icons.Default.BluetoothSearching else Icons.Default.Bluetooth,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                bleState.isConnected -> "Disconnect"
                                bleState.isScanning -> "Stop Scan"
                                else -> "Scan All BLE"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Text(bleState.statusMessage, style = MaterialTheme.typography.body2)

                bleState.discoveredDevices.forEach { device ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.quickTileBg)
                            .clickable { viewModel.connectPendant(device) }
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(device.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.primaryInk)
                            Text(
                                "${device.hardwareType} · ${device.address} · ${device.rssi} dBm",
                                fontSize = 12.sp,
                                color = colors.secondaryText
                            )
                        }
                        Text("Pair", color = colors.wifiLinkBlue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }

                // Direct MAC address pairing for newly built DIY pendants
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text("Custom pendant label (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = evaOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customMac,
                    onValueChange = { customMac = it },
                    label = { Text("Pair custom BLE MAC (e.g. A4:C1:38:9F:14:22)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = evaOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (customMac.isNotBlank()) {
                            viewModel.connectCustomPendantByMac(customMac.trim(), customName.trim())
                        }
                    },
                    shape = CircleShape,
                    elevation = null,
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = colors.selectorControl,
                        contentColor = colors.primaryInk
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 44.dp)
                ) {
                    Text(
                        text = "Pair Custom Pendant by MAC",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Wi-Fi Transfer Queue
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
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text("Wi-Fi Transfer Queue", style = MaterialTheme.typography.subtitle1)
                        Text("SSID: ${settings.customSoftApSsid}", style = MaterialTheme.typography.caption)
                    }
                    Button(
                        onClick = {
                            viewModel.updatePendantWifiUrl(pendantWifiUrlInput)
                            viewModel.syncViaWifi()
                        },
                        shape = CircleShape,
                        elevation = null,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = colors.primaryInk,
                            contentColor = colors.onPrimaryInk
                        ),
                        modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 38.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Sync Wi-Fi",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                OutlinedTextField(
                    value = pendantWifiUrlInput,
                    onValueChange = { pendantWifiUrlInput = it },
                    label = { Text("Pendant Wi-Fi / Recordings URL") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = evaOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                if (queue.isEmpty()) {
                    Text(
                        text = "No pending Wi-Fi clips queued. Tap Sync Wi-Fi or Fetch via Bluetooth to discover pendant recordings.",
                        style = MaterialTheme.typography.body2
                    )
                } else {
                    queue.forEach { item ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(item.filename, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.primaryInk)
                                Text(
                                    when {
                                        item.isSynced -> "Synced"
                                        item.isDownloading -> "${(item.progress * 100).toInt()}%"
                                        else -> "${item.sizeBytes / 1024} KB"
                                    },
                                    fontSize = 12.sp,
                                    color = colors.secondaryText
                                )
                            }
                            LinearProgressIndicator(
                                progress = item.progress,
                                color = colors.primaryInk,
                                backgroundColor = colors.selectorControl,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-clear pendant after sync", style = MaterialTheme.typography.body1)
                    Switch(
                        checked = settings.autoClearAfterSync,
                        onCheckedChange = viewModel::updateAutoClear,
                        colors = evaSwitchColors()
                    )
                }
            }
        }
    }
}
