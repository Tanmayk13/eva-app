package com.pendantmom.app.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID

data class DiscoveredPendant(
    val name: String,
    val address: String,
    val rssi: Int,
    val hardwareType: String = "SMP/1.0 Pendant",
    val device: BluetoothDevice? = null
)

data class BleTransferredPayload(
    val filename: String,
    val bytes: ByteArray,
    val isJsonMeeting: Boolean = false
)

enum class BleConnectionStatus {
    DISCONNECTED,
    SCANNING,
    CONNECTING,
    CONNECTED
}

data class BleConnectionState(
    val status: BleConnectionStatus = BleConnectionStatus.DISCONNECTED,
    val isScanning: Boolean = false,
    val isConnected: Boolean = false,
    val connectedDeviceName: String? = null,
    val connectedAddress: String? = null,
    val batteryPercent: Int = 84,
    val storageUsedMb: Int = 0,
    val storageTotalMb: Int = 4096,
    val discoveredDevices: List<DiscoveredPendant> = emptyList(),
    val softApEnabled: Boolean = false,
    val universalDiscovery: Boolean = true,
    val isSmpProtocol: Boolean = false,
    val pendingSegmentCount: Int = 0,
    val activeSession: SmpProtocol.SmpSyncSessionInfo? = null,
    val deviceSecret: ByteArray? = null,
    val statusMessage: String = "Tap to connect pendant"
)

class BlePendantManager(private val context: Context) {
    companion object {
        val PENDANT_SERVICE_UUID: UUID = SmpProtocol.SMP_SERVICE_UUID
        val LEGACY_UART_SERVICE_UUID: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
        val LEGACY_COMMAND_CHAR_UUID: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
        val LEGACY_NOTIFY_CHAR_UUID: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")
        val GENERIC_SERIAL_UUID: UUID = UUID.fromString("0000FFE0-0000-1000-8000-00805F9B34FB")
        val GENERIC_SERIAL_CHAR_UUID: UUID = UUID.fromString("0000FFE1-0000-1000-8000-00805F9B34FB")
        val BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180F-0000-1000-8000-00805F9B34FB")
        val BATTERY_LEVEL_CHAR_UUID: UUID = UUID.fromString("00002A19-0000-1000-8000-00805F9B34FB")
        const val CMD_ENABLE_SOFTAP: Byte = 0x01
        const val CMD_CLEAR_STORAGE: Byte = 0x02
        const val CMD_FETCH_MANIFEST: Byte = 0x03
        private const val PREFS_SECRETS = "smp_device_secrets"
    }

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter
    private val secretPrefs = context.getSharedPreferences(PREFS_SECRETS, Context.MODE_PRIVATE)

    private var activeGatt: BluetoothGatt? = null
    private var resolvedWriteCharacteristic: BluetoothGattCharacteristic? = null

    private val gattQueue = ArrayDeque<() -> Boolean>()
    private var gattBusy = false
    private val bleBuffer = ByteArrayOutputStream()

    private val _state = MutableStateFlow(BleConnectionState())
    val state: StateFlow<BleConnectionState> = _state.asStateFlow()

    private val _connectionStatus = MutableStateFlow(BleConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<BleConnectionStatus> = _connectionStatus.asStateFlow()

    private val _manifestFiles = MutableStateFlow<List<PendantPendingFile>>(emptyList())
    val manifestFiles: StateFlow<List<PendantPendingFile>> = _manifestFiles.asStateFlow()

    private val _transferredPayloads = MutableSharedFlow<BleTransferredPayload>(extraBufferCapacity = 8)
    val transferredPayloads: SharedFlow<BleTransferredPayload> = _transferredPayloads.asSharedFlow()

    fun setUniversalDiscovery(enabled: Boolean) {
        _state.value = _state.value.copy(universalDiscovery = enabled)
    }

    fun isBluetoothReady(): Boolean = bluetoothAdapter != null && bluetoothAdapter.isEnabled

    private fun enqueueGattOp(op: () -> Boolean) {
        synchronized(gattQueue) {
            gattQueue.addLast(op)
            if (!gattBusy) {
                runNextGattOpLocked()
            }
        }
    }

    private fun onGattOpFinished() {
        synchronized(gattQueue) {
            gattBusy = false
            runNextGattOpLocked()
        }
    }

    private fun runNextGattOpLocked() {
        while (gattQueue.isNotEmpty()) {
            val op = gattQueue.removeFirst()
            gattBusy = true
            val started = runCatching { op() }.getOrDefault(false)
            if (started) return
            gattBusy = false
        }
    }

    private fun clearGattQueue() {
        synchronized(gattQueue) {
            gattQueue.clear()
            gattBusy = false
        }
    }

    private fun saveDeviceSecret(address: String, secret: ByteArray) {
        secretPrefs.edit().putString(address, SmpProtocol.bytesToHex(secret)).apply()
    }

    fun getDeviceSecret(address: String?): ByteArray? {
        if (address.isNullOrBlank()) return _state.value.deviceSecret
        val hex = secretPrefs.getString(address, null) ?: return _state.value.deviceSecret
        return SmpProtocol.hexToBytes(hex).takeIf { it.isNotEmpty() }
    }

    @SuppressLint("MissingPermission")
    fun classifyHardware(result: ScanResult): String? {
        val deviceName = result.device.name ?: result.scanRecord?.deviceName.orEmpty()
        val serviceUuids = result.scanRecord?.serviceUuids.orEmpty()
        val hasSmpUuid = serviceUuids.any { it.uuid == SmpProtocol.SMP_SERVICE_UUID }
        val hasLegacyUuid = serviceUuids.any { it.uuid == LEGACY_UART_SERVICE_UUID }
        val hasSerialUuid = serviceUuids.any { it.uuid == GENERIC_SERIAL_UUID }

        return when {
            hasSmpUuid || deviceName.startsWith("SMP", ignoreCase = true) -> "Eva SMP/1.0 (ESP32-S3)"
            hasLegacyUuid || deviceName.contains("Eva", ignoreCase = true) ||
                deviceName.contains("Pendant", ignoreCase = true) ||
                deviceName.contains("MoM", ignoreCase = true) -> "Eva Official"
            !_state.value.universalDiscovery -> null
            hasSerialUuid || deviceName.contains("ESP32", ignoreCase = true) ||
                deviceName.contains("nRF", ignoreCase = true) ||
                deviceName.isNotBlank() -> "Custom DIY BLE"
            serviceUuids.isNotEmpty() -> "BLE Audio Peripheral"
            else -> null
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val hardwareType = classifyHardware(result) ?: return
            val deviceName = result.device.name
                ?: result.scanRecord?.deviceName
                ?: "SMP-Pendant-${result.device.address.takeLast(5)}"
            val found = DiscoveredPendant(
                name = deviceName,
                address = result.device.address,
                rssi = result.rssi,
                hardwareType = hardwareType,
                device = result.device
            )
            val current = _state.value.discoveredDevices.toMutableList()
            val index = current.indexOfFirst { it.address == found.address }
            if (index >= 0) current[index] = found else current.add(found)
            _state.value = _state.value.copy(discoveredDevices = current)
        }

        override fun onScanFailed(errorCode: Int) {
            _connectionStatus.value = BleConnectionStatus.DISCONNECTED
            _state.value = _state.value.copy(
                status = BleConnectionStatus.DISCONNECTED,
                isScanning = false,
                statusMessage = "BLE scan failed (code $errorCode)"
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan(universalMode: Boolean = _state.value.universalDiscovery) {
        setUniversalDiscovery(universalMode)
        val adapter = bluetoothAdapter
        val scanner = adapter?.bluetoothLeScanner
        if (adapter == null || !adapter.isEnabled || scanner == null) {
            _connectionStatus.value = BleConnectionStatus.DISCONNECTED
            _state.value = _state.value.copy(
                status = BleConnectionStatus.DISCONNECTED,
                isScanning = false,
                statusMessage = "Turn on Bluetooth in Android Settings and try again"
            )
            return
        }

        val bonded = adapter.bondedDevices
            ?.filter {
                universalMode ||
                    it.name?.contains("Eva", true) == true ||
                    it.name?.contains("Pendant", true) == true ||
                    it.name?.startsWith("SMP", true) == true
            }
            ?.map {
                DiscoveredPendant(
                    name = it.name ?: "Bonded Pendant",
                    address = it.address,
                    rssi = -45,
                    hardwareType = "Paired SMP/BLE",
                    device = it
                )
            }
            ?: emptyList()

        val filters = if (universalMode) {
            emptyList()
        } else {
            listOf(
                ScanFilter.Builder().setServiceUuid(ParcelUuid(SmpProtocol.SMP_SERVICE_UUID)).build(),
                ScanFilter.Builder().setServiceUuid(ParcelUuid(LEGACY_UART_SERVICE_UUID)).build()
            )
        }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        _connectionStatus.value = BleConnectionStatus.SCANNING
        _state.value = _state.value.copy(
            status = BleConnectionStatus.SCANNING,
            isScanning = true,
            discoveredDevices = bonded,
            statusMessage = if (universalMode) "Scanning all BLE & SMP/1.0 pendants..." else "Scanning Eva / SMP BLE..."
        )
        runCatching {
            scanner.startScan(filters, settings, scanCallback)
        }.onFailure {
            runCatching { scanner.startScan(scanCallback) }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        runCatching { bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        val nextStatus = if (_state.value.isConnected) {
            BleConnectionStatus.CONNECTED
        } else {
            BleConnectionStatus.DISCONNECTED
        }
        _connectionStatus.value = nextStatus
        _state.value = _state.value.copy(status = nextStatus, isScanning = false)
    }

    @SuppressLint("MissingPermission")
    fun connectByMac(address: String, customName: String? = null) {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            _state.value = _state.value.copy(statusMessage = "Enable Bluetooth before pairing")
            return
        }
        val remote = runCatching { adapter.getRemoteDevice(address.uppercase()) }.getOrNull()
        if (remote == null) {
            _state.value = _state.value.copy(statusMessage = "Invalid Bluetooth MAC address: $address")
            return
        }
        connect(
            DiscoveredPendant(
                name = customName?.takeIf { it.isNotBlank() } ?: remote.name ?: "Custom Pendant",
                address = remote.address,
                rssi = -50,
                hardwareType = "Custom DIY BLE",
                device = remote
            )
        )
    }

    @SuppressLint("MissingPermission")
    fun connect(pendant: DiscoveredPendant) {
        stopScan()
        val device = pendant.device ?: return
        clearGattQueue()
        bleBuffer.reset()
        resolvedWriteCharacteristic = null
        val storedSecret = getDeviceSecret(pendant.address)
        _connectionStatus.value = BleConnectionStatus.CONNECTING
        _state.value = _state.value.copy(
            status = BleConnectionStatus.CONNECTING,
            connectedAddress = pendant.address,
            deviceSecret = storedSecret,
            statusMessage = "Connecting to ${pendant.name}..."
        )
        activeGatt = device.connectGatt(context, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    _connectionStatus.value = BleConnectionStatus.CONNECTED
                    _state.value = _state.value.copy(
                        status = BleConnectionStatus.CONNECTED,
                        isConnected = true,
                        connectedDeviceName = pendant.name,
                        connectedAddress = pendant.address,
                        statusMessage = "Connected · Discovering services..."
                    )
                    gatt.requestMtu(512)
                    gatt.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    clearGattQueue()
                    resolvedWriteCharacteristic = null
                    _connectionStatus.value = BleConnectionStatus.DISCONNECTED
                    _state.value = _state.value.copy(
                        status = BleConnectionStatus.DISCONNECTED,
                        isConnected = false,
                        isSmpProtocol = false,
                        connectedDeviceName = null,
                        softApEnabled = false,
                        activeSession = null,
                        statusMessage = "Disconnected"
                    )
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                val smpService = gatt.getService(SmpProtocol.SMP_SERVICE_UUID)
                if (smpService != null) {
                    resolvedWriteCharacteristic = smpService.getCharacteristic(SmpProtocol.CHAR_SYNC_SESSION_UUID)
                    _state.value = _state.value.copy(
                        isSmpProtocol = true,
                        statusMessage = "SMP/1.0 Connected · Syncing clock..."
                    )
                    listOf(
                        SmpProtocol.CHAR_STATUS_UUID,
                        SmpProtocol.CHAR_PAIRING_UUID,
                        SmpProtocol.CHAR_SYNC_SESSION_UUID,
                        SmpProtocol.CHAR_MANIFEST_UUID
                    ).forEach { uuid ->
                        smpService.getCharacteristic(uuid)?.let { ch -> enableNotifications(gatt, ch) }
                    }

                    syncClockUtc()

                    smpService.getCharacteristic(SmpProtocol.CHAR_STATUS_UUID)?.let { ch ->
                        enqueueGattOp { gatt.readCharacteristic(ch) }
                    }
                    smpService.getCharacteristic(SmpProtocol.CHAR_MANIFEST_UUID)?.let { ch ->
                        enqueueGattOp { gatt.readCharacteristic(ch) }
                    }
                    if (storedSecret == null) {
                        smpService.getCharacteristic(SmpProtocol.CHAR_PAIRING_UUID)?.let { ch ->
                            enqueueGattOp { gatt.readCharacteristic(ch) }
                        }
                    }
                } else {
                    val uartService = gatt.getService(LEGACY_UART_SERVICE_UUID)
                    val serialService = gatt.getService(GENERIC_SERIAL_UUID)
                    uartService?.getCharacteristic(LEGACY_NOTIFY_CHAR_UUID)?.let { ch ->
                        enableNotifications(gatt, ch)
                    }
                    serialService?.getCharacteristic(GENERIC_SERIAL_CHAR_UUID)?.let { ch ->
                        enableNotifications(gatt, ch)
                    }

                    resolvedWriteCharacteristic = uartService?.getCharacteristic(LEGACY_COMMAND_CHAR_UUID)
                        ?: serialService?.getCharacteristic(GENERIC_SERIAL_CHAR_UUID)
                        ?: gatt.services.asSequence()
                            .flatMap { it.characteristics.asSequence() }
                            .firstOrNull { char ->
                                val props = char.properties
                                (props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                                    (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                            }
                    _state.value = _state.value.copy(
                        isSmpProtocol = false,
                        statusMessage = "Connected · BLE Ready"
                    )
                }

                val batteryChar = gatt.getService(BATTERY_SERVICE_UUID)
                    ?.getCharacteristic(BATTERY_LEVEL_CHAR_UUID)
                if (batteryChar != null) {
                    enqueueGattOp { gatt.readCharacteristic(batteryChar) }
                }
            }

            override fun onDescriptorWrite(
                gatt: BluetoothGatt,
                descriptor: BluetoothGattDescriptor,
                status: Int
            ) {
                onGattOpFinished()
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                onGattOpFinished()
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                handleIncomingCharacteristic(characteristic.uuid, value)
                onGattOpFinished()
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    @Suppress("DEPRECATION")
                    handleIncomingCharacteristic(characteristic.uuid, characteristic.value)
                    onGattOpFinished()
                }
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                handleIncomingCharacteristic(characteristic.uuid, value)
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    @Suppress("DEPRECATION")
                    handleIncomingCharacteristic(characteristic.uuid, characteristic.value)
                }
            }
        })
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun enableNotifications(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic) {
        gatt.setCharacteristicNotification(ch, true)
        val ccc = ch.getDescriptor(SmpProtocol.CCC_DESCRIPTOR_UUID) ?: return
        enqueueGattOp {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(ccc, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                    android.bluetooth.BluetoothStatusCodes.SUCCESS
            } else {
                ccc.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                gatt.writeDescriptor(ccc)
            }
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun writeCharacteristicBytes(
        gatt: BluetoothGatt,
        char: BluetoothGattCharacteristic,
        bytes: ByteArray
    ) {
        enqueueGattOp {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val writeType = if ((char.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                } else {
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                }
                gatt.writeCharacteristic(char, bytes, writeType) ==
                    android.bluetooth.BluetoothStatusCodes.SUCCESS
            } else {
                char.value = bytes
                gatt.writeCharacteristic(char)
            }
        }
    }

    private fun handleIncomingCharacteristic(uuid: UUID, value: ByteArray?) {
        if (value == null || value.isEmpty()) return
        when (uuid) {
            BATTERY_LEVEL_CHAR_UUID -> {
                val level = value[0].toInt() and 0xFF
                _state.value = _state.value.copy(batteryPercent = level.coerceIn(0, 100))
            }
            SmpProtocol.CHAR_STATUS_UUID -> {
                SmpProtocol.parseStatus(value)?.let { status ->
                    _state.value = _state.value.copy(
                        pendingSegmentCount = status.pendingCount,
                        softApEnabled = status.wifiActive,
                        statusMessage = when {
                            status.isRecording -> "SMP/1.0 · Recording"
                            status.wifiActive -> "SMP/1.0 · SoftAP Active (${status.pendingCount} pending)"
                            else -> "SMP/1.0 · Ready (${status.pendingCount} pending)"
                        }
                    )
                }
            }
            SmpProtocol.CHAR_PAIRING_UUID -> {
                if (value.size >= 16) {
                    val secret = value.copyOfRange(0, 16)
                    _state.value.connectedAddress?.let { saveDeviceSecret(it, secret) }
                    _state.value = _state.value.copy(deviceSecret = secret)
                }
            }
            SmpProtocol.CHAR_SYNC_SESSION_UUID -> {
                SmpProtocol.parseSyncSession(value)?.let { session ->
                    _state.value = _state.value.copy(
                        softApEnabled = true,
                        activeSession = session,
                        statusMessage = "SoftAP ${session.ssid} ready (port ${session.port})"
                    )
                }
            }
            SmpProtocol.CHAR_MANIFEST_UUID,
            LEGACY_NOTIFY_CHAR_UUID,
            GENERIC_SERIAL_CHAR_UUID -> {
                handleManifestOrBlePayload(value)
            }
        }
    }

    private fun handleManifestOrBlePayload(value: ByteArray) {
        val text = runCatching { value.decodeToString() }.getOrNull()?.trim().orEmpty()
        if (text.startsWith("{") && text.endsWith("}")) {
            val obj = runCatching { JSONObject(text) }.getOrNull()
            if (obj != null && obj.has("title") && obj.has("transcript")) {
                _transferredPayloads.tryEmit(
                    BleTransferredPayload(
                        filename = "ble_meeting_${System.currentTimeMillis()}.json",
                        bytes = value,
                        isJsonMeeting = true
                    )
                )
                return
            }
        }
        if (text.startsWith("[")) {
            val arr = runCatching { JSONArray(text) }.getOrNull()
            if (arr != null) {
                val parsed = buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val name = item.optString("filename").takeIf { it.isNotBlank() } ?: continue
                        add(
                            PendantPendingFile(
                                filename = name,
                                sizeBytes = item.optLong("sizeBytes", 1_024_000L),
                                durationSeconds = item.optInt("durationSeconds", 60),
                                sha256Hex = item.optString("sha256Hex", "")
                            )
                        )
                    }
                }
                if (parsed.isNotEmpty()) {
                    _manifestFiles.value = parsed
                    _state.value = _state.value.copy(
                        pendingSegmentCount = parsed.size,
                        storageUsedMb = (parsed.sumOf { it.sizeBytes } / (1024 * 1024)).toInt().coerceAtLeast(1),
                        statusMessage = "BLE Manifest: ${parsed.size} pending recording(s)"
                    )
                }
                return
            }
        }
        if (text.contains("|") && text.contains(".")) {
            val parsed = text.lines().mapNotNull { line ->
                val parts = line.trim().split("|")
                val name = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                PendantPendingFile(
                    filename = name,
                    sizeBytes = parts.getOrNull(1)?.toLongOrNull() ?: 1_024_000L,
                    durationSeconds = parts.getOrNull(2)?.toIntOrNull() ?: 60,
                    sha256Hex = parts.getOrNull(3).orEmpty()
                )
            }
            if (parsed.isNotEmpty()) {
                _manifestFiles.value = parsed
                _state.value = _state.value.copy(
                    pendingSegmentCount = parsed.size,
                    statusMessage = "BLE Manifest: ${parsed.size} pending recording(s)"
                )
            }
            return
        }

        // Raw binary BLE stream framing ("BLE_EOF" terminates buffered audio/JSON transfer)
        if (text == "BLE_EOF") {
            val bytes = bleBuffer.toByteArray()
            bleBuffer.reset()
            if (bytes.isNotEmpty()) {
                val asJson = runCatching { bytes.decodeToString().trim().startsWith("{") }.getOrDefault(false)
                _transferredPayloads.tryEmit(
                    BleTransferredPayload(
                        filename = if (asJson) "ble_meeting_${System.currentTimeMillis()}.json" else "ble_clip_${System.currentTimeMillis()}.wav",
                        bytes = bytes,
                        isJsonMeeting = asJson
                    )
                )
            }
        } else {
            bleBuffer.write(value)
        }
    }

    @SuppressLint("MissingPermission")
    fun syncClockUtc(): Boolean {
        val gatt = activeGatt ?: return false
        val char = gatt.getService(SmpProtocol.SMP_SERVICE_UUID)
            ?.getCharacteristic(SmpProtocol.CHAR_TIME_SYNC_UUID)
            ?: return false
        writeCharacteristicBytes(gatt, char, SmpProtocol.encodeEpochMs(System.currentTimeMillis()))
        return true
    }

    @SuppressLint("MissingPermission")
    fun requestBleManifestAndSync(): Boolean {
        val gatt = activeGatt ?: return false
        val smpService = gatt.getService(SmpProtocol.SMP_SERVICE_UUID)
        if (smpService != null) {
            smpService.getCharacteristic(SmpProtocol.CHAR_MANIFEST_UUID)?.let { ch ->
                enqueueGattOp { gatt.readCharacteristic(ch) }
            }
            smpService.getCharacteristic(SmpProtocol.CHAR_STATUS_UUID)?.let { ch ->
                enqueueGattOp { gatt.readCharacteristic(ch) }
            }
            _state.value = _state.value.copy(statusMessage = "Fetching manifest over BLE...")
            return true
        }
        val cmdChar = resolvedWriteCharacteristic ?: return false
        writeCharacteristicBytes(gatt, cmdChar, byteArrayOf(CMD_FETCH_MANIFEST))
        _state.value = _state.value.copy(statusMessage = "Requested recording transfer over BLE...")
        return true
    }

    @SuppressLint("MissingPermission")
    fun triggerSoftApCommand(): Boolean {
        val gatt = activeGatt ?: return false
        val smpSyncChar = gatt.getService(SmpProtocol.SMP_SERVICE_UUID)
            ?.getCharacteristic(SmpProtocol.CHAR_SYNC_SESSION_UUID)
        if (smpSyncChar != null) {
            syncClockUtc()
            writeCharacteristicBytes(gatt, smpSyncChar, byteArrayOf(CMD_ENABLE_SOFTAP))
            enqueueGattOp { gatt.readCharacteristic(smpSyncChar) }
            _state.value = _state.value.copy(
                softApEnabled = true,
                statusMessage = "Starting ephemeral SMP SoftAP..."
            )
            return true
        }

        val char = resolvedWriteCharacteristic
            ?: gatt.getService(LEGACY_UART_SERVICE_UUID)?.getCharacteristic(LEGACY_COMMAND_CHAR_UUID)
            ?: return false
        writeCharacteristicBytes(gatt, char, byteArrayOf(CMD_ENABLE_SOFTAP))
        _state.value = _state.value.copy(softApEnabled = true, statusMessage = "SoftAP Active")
        return true
    }

    @SuppressLint("MissingPermission")
    fun sendAutoClearCommand() {
        val gatt = activeGatt ?: return
        val char = resolvedWriteCharacteristic
            ?: gatt.getService(LEGACY_UART_SERVICE_UUID)?.getCharacteristic(LEGACY_COMMAND_CHAR_UUID)
            ?: return
        writeCharacteristicBytes(gatt, char, byteArrayOf(CMD_CLEAR_STORAGE))
        _state.value = _state.value.copy(storageUsedMb = 0)
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        clearGattQueue()
        bleBuffer.reset()
        resolvedWriteCharacteristic = null
        runCatching {
            activeGatt?.disconnect()
            activeGatt?.close()
        }
        activeGatt = null
        _connectionStatus.value = BleConnectionStatus.DISCONNECTED
        _state.value = _state.value.copy(
            status = BleConnectionStatus.DISCONNECTED,
            isConnected = false,
            isSmpProtocol = false,
            connectedDeviceName = null,
            connectedAddress = null,
            softApEnabled = false,
            activeSession = null,
            statusMessage = "Tap to connect pendant"
        )
    }
}
