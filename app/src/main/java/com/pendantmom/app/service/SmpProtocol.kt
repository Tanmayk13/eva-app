package com.pendantmom.app.service

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.CRC32
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object SmpProtocol {
    const val PROTOCOL_VERSION = "SMP/1.0"

    // BLE GATT Service & Characteristics (SMP/1.0)
    val SMP_SERVICE_UUID: UUID = UUID.fromString("bbeded44-a158-423a-9e89-29640e8f9fcf")
    val CHAR_DEVICE_INFO_UUID: UUID = UUID.fromString("4ed27850-b1a1-4576-91e1-4c027abb4fd3")
    val CHAR_STATUS_UUID: UUID = UUID.fromString("f2046729-fb8a-467d-9fa4-40c0f0fbb53a")
    val CHAR_TIME_SYNC_UUID: UUID = UUID.fromString("f59cf50d-072b-4965-ab06-df5fa51aebd1")
    val CHAR_PAIRING_UUID: UUID = UUID.fromString("370951d1-2ec8-4345-a95d-1d65233bde2a")
    val CHAR_SYNC_SESSION_UUID: UUID = UUID.fromString("cf564e5a-a365-4c21-ad05-76b57172fa2a")
    val CHAR_MANIFEST_UUID: UUID = UUID.fromString("318ac368-78f3-430f-9311-4932c20006ce")
    val CCC_DESCRIPTOR_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")

    // Wi-Fi SoftAP & Binary TCP Transport
    const val SOFTAP_GATEWAY_IP = "192.168.4.1"
    const val TCP_PORT = 49152
    const val WIFI_CHANNEL = 6
    const val CHUNK_SIZE_BYTES = 4096
    const val SEGMENT_DURATION_SEC = 300

    // Default User Wi-Fi & Debug SoftAP Fallbacks
    const val DEFAULT_WIFI_SSID = "Infectednetwork"
    const val DEFAULT_WIFI_PASS = "87654321"
    const val DEBUG_SOFTAP_SSID = "SMP-DebugAP"
    const val DEBUG_SOFTAP_PASS = "PendantDebug1234"

    // Binary TCP Frame Types
    const val FRAME_HELLO: Byte = 0x01
    const val FRAME_AUTH: Byte = 0x02
    const val FRAME_AUTH_OK: Byte = 0x03
    const val FRAME_LIST: Byte = 0x04
    const val FRAME_LIST_RESP: Byte = 0x05
    const val FRAME_GET: Byte = 0x06
    const val FRAME_DATA: Byte = 0x07
    const val FRAME_END: Byte = 0x08
    const val FRAME_COMMIT: Byte = 0x09
    const val FRAME_ACK: Byte = 0x0A
    const val FRAME_BYE: Byte = 0x0B
    const val FRAME_BYE_ACK: Byte = 0x0C
    const val FRAME_ERROR: Byte = 0x7F

    data class SmpStatus(
        val pendingCount: Int = 0,
        val isRecording: Boolean = false,
        val timeValid: Boolean = false,
        val pairingActive: Boolean = false,
        val wifiActive: Boolean = false,
        val uptimeMs: Long = 0L
    )

    data class SmpSyncSessionInfo(
        val channel: Int = WIFI_CHANNEL,
        val port: Int = TCP_PORT,
        val sessionNonce: ByteArray = ByteArray(0),
        val ssid: String = DEFAULT_WIFI_SSID,
        val passphrase: String = DEFAULT_WIFI_PASS
    )

    data class SmpSegmentMeta(
        val segmentId: String,
        val sizeBytes: Long,
        val durationSeconds: Int,
        val sha256Hex: String
    )

    data class SmpFrame(
        val type: Byte,
        val payload: ByteArray
    )

    fun encodeEpochMs(epochMs: Long = System.currentTimeMillis()): ByteArray {
        return ByteBuffer.allocate(8)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putLong(epochMs)
            .array()
    }

    fun parseStatus(bytes: ByteArray): SmpStatus? {
        if (bytes.size < 13) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val pending = buf.int
        val flags = buf.get().toInt() and 0xFF
        val uptime = buf.long
        return SmpStatus(
            pendingCount = pending.coerceAtLeast(0),
            isRecording = (flags and 0x01) != 0,
            timeValid = (flags and 0x02) != 0,
            pairingActive = (flags and 0x04) != 0,
            wifiActive = (flags and 0x08) != 0,
            uptimeMs = uptime
        )
    }

    fun parseSyncSession(bytes: ByteArray): SmpSyncSessionInfo? {
        if (bytes.isEmpty()) return null
        val asText = runCatching { bytes.decodeToString() }.getOrNull()?.trim().orEmpty()
        if (asText.contains("|")) {
            // Text/CSV fallback encoding: channel|port|nonceHex|ssid|passphrase
            val parts = asText.split("|")
            if (parts.size >= 5) {
                return SmpSyncSessionInfo(
                    channel = parts[0].toIntOrNull() ?: WIFI_CHANNEL,
                    port = parts[1].toIntOrNull() ?: TCP_PORT,
                    sessionNonce = hexToBytes(parts[2]),
                    ssid = parts[3].ifBlank { DEFAULT_WIFI_SSID },
                    passphrase = parts[4].ifBlank { DEFAULT_WIFI_PASS }
                )
            }
        }
        if (bytes.size < 22) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val channel = buf.get().toInt() and 0xFF
        val port = buf.short.toInt() and 0xFFFF
        val nonce = ByteArray(16).also { buf.get(it) }
        val ssidLen = (buf.get().toInt() and 0xFF).coerceAtMost(buf.remaining())
        val ssidBytes = ByteArray(ssidLen).also { buf.get(it) }
        val passLen = if (buf.hasRemaining()) (buf.get().toInt() and 0xFF).coerceAtMost(buf.remaining()) else 0
        val passBytes = ByteArray(passLen).also { buf.get(it) }
        return SmpSyncSessionInfo(
            channel = if (channel > 0) channel else WIFI_CHANNEL,
            port = if (port > 0) port else TCP_PORT,
            sessionNonce = nonce,
            ssid = ssidBytes.decodeToString().ifBlank { DEFAULT_WIFI_SSID },
            passphrase = passBytes.decodeToString().ifBlank { DEFAULT_WIFI_PASS }
        )
    }

    fun writeFrame(out: DataOutputStream, type: Byte, payload: ByteArray = ByteArray(0)) {
        val totalLen = 1 + payload.size
        out.writeInt(totalLen)
        out.writeByte(type.toInt())
        if (payload.isNotEmpty()) {
            out.write(payload)
        }
        out.flush()
    }

    fun readFrame(input: DataInputStream): SmpFrame {
        val totalLen = input.readInt()
        if (totalLen <= 0 || totalLen > 16 * 1024 * 1024) {
            throw EOFException("Invalid SMP frame length: $totalLen")
        }
        val type = input.readByte()
        val payloadLen = totalLen - 1
        val payload = ByteArray(payloadLen)
        if (payloadLen > 0) {
            input.readFully(payload)
        }
        return SmpFrame(type = type, payload = payload)
    }

    fun computeHmacSha256(
        deviceSecret: ByteArray,
        serverNonce: ByteArray,
        clientNonce: ByteArray
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val key = if (deviceSecret.isNotEmpty()) deviceSecret else DEFAULT_WIFI_PASS.toByteArray()
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        mac.update(serverNonce)
        mac.update(clientNonce)
        return mac.doFinal()
    }

    fun computeCrc32(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size): Long {
        val crc = CRC32()
        crc.update(bytes, offset, length)
        return crc.value
    }

    fun computeSha256(file: File): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest()
    }

    fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        if (clean.length % 2 != 0) return ByteArray(0)
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toIntOrNull(16)?.toByte() ?: 0
        }
    }
}
