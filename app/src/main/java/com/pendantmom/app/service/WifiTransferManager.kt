package com.pendantmom.app.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class PendantPendingFile(
    val filename: String,
    val sizeBytes: Long,
    val durationSeconds: Int,
    val progress: Float = 0f,
    val isDownloading: Boolean = false,
    val isSynced: Boolean = false,
    val sha256Hex: String = ""
)

class WifiTransferManager(private val context: Context) {
    companion object {
        const val DEFAULT_SOFTAP_SSID = SmpProtocol.DEFAULT_WIFI_SSID
        const val DEFAULT_SOFTAP_PASS = SmpProtocol.DEFAULT_WIFI_PASS
        const val SMP_TCP_HOST = SmpProtocol.SOFTAP_GATEWAY_IP
        const val SMP_TCP_PORT = SmpProtocol.TCP_PORT
        const val SOFTAP_HTTP_BASE = "http://192.168.4.1:8080"
    }

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _queue = MutableStateFlow<List<PendantPendingFile>>(emptyList())
    val queue: StateFlow<List<PendantPendingFile>> = _queue.asStateFlow()

    fun setQueue(files: List<PendantPendingFile>) {
        _queue.value = files
    }

    suspend fun connectToSoftAp(
        ssid: String = DEFAULT_SOFTAP_SSID,
        passphrase: String = DEFAULT_SOFTAP_PASS,
        timeoutMs: Long = 18_000L
    ): Network? = withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            val specifier = WifiNetworkSpecifier.Builder()
                .setSsid(ssid)
                .apply {
                    if (passphrase.isNotBlank()) {
                        setWpa2Passphrase(passphrase)
                    }
                }
                .build()

            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .setNetworkSpecifier(specifier)
                .build()

            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    connectivityManager.bindProcessToNetwork(network)
                    if (cont.isActive) cont.resume(network)
                }

                override fun onUnavailable() {
                    if (cont.isActive) cont.resume(null)
                }
            }

            connectivityManager.requestNetwork(request, callback)
            cont.invokeOnCancellation {
                runCatching { connectivityManager.unregisterNetworkCallback(callback) }
                connectivityManager.bindProcessToNetwork(null)
            }
        }
    }

    /**
     * Binary SMP/1.0 TCP client connecting to 192.168.4.1:49152:
     * HELLO -> AUTH (HMAC-SHA256) -> AUTH_OK -> LIST/LIST_RESP -> GET -> DATA (4096 B + CRC32) -> END (SHA-256) -> COMMIT/ACK -> BYE/BYE_ACK
     */
    suspend fun transferViaSmpTcp(
        network: Network?,
        host: String = SMP_TCP_HOST,
        port: Int = SMP_TCP_PORT,
        deviceSecret: ByteArray?,
        sessionNonce: ByteArray?
    ): Result<List<Pair<PendantPendingFile, File>>> = withContext(Dispatchers.IO) {
        runCatching {
            val socket: Socket = (network?.socketFactory?.createSocket() ?: Socket()).apply {
                soTimeout = 12_000
                connect(InetSocketAddress(host, port), 5_000)
            }

            val results = mutableListOf<Pair<PendantPendingFile, File>>()
            socket.use { sock ->
                val out = DataOutputStream(BufferedOutputStream(sock.getOutputStream()))
                val input = DataInputStream(BufferedInputStream(sock.getInputStream()))

                val clientNonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
                SmpProtocol.writeFrame(out, SmpProtocol.FRAME_HELLO, clientNonce)
                val helloResp = SmpProtocol.readFrame(input)
                val serverNonce = if (helloResp.payload.isNotEmpty()) {
                    helloResp.payload
                } else {
                    sessionNonce ?: ByteArray(16)
                }

                val hmac = SmpProtocol.computeHmacSha256(
                    deviceSecret = deviceSecret ?: ByteArray(0),
                    serverNonce = serverNonce,
                    clientNonce = clientNonce
                )
                SmpProtocol.writeFrame(out, SmpProtocol.FRAME_AUTH, hmac)
                val authResp = SmpProtocol.readFrame(input)
                if (authResp.type != SmpProtocol.FRAME_AUTH_OK) {
                    error("SMP AUTH rejected (frame=${authResp.type})")
                }

                SmpProtocol.writeFrame(out, SmpProtocol.FRAME_LIST)
                val listResp = SmpProtocol.readFrame(input)
                val remoteSegments = parseSegmentListPayload(listResp.payload)
                _queue.value = remoteSegments

                for (seg in remoteSegments) {
                    val outFile = File(context.filesDir, seg.filename)
                    updateFileState(seg.filename, isDownloading = true, progress = 0f)

                    SmpProtocol.writeFrame(out, SmpProtocol.FRAME_GET, seg.filename.toByteArray())
                    var receivedBytes = 0L
                    var serverSha256Hex = seg.sha256Hex

                    FileOutputStream(outFile).use { fileOut ->
                        while (true) {
                            val frame = SmpProtocol.readFrame(input)
                            when (frame.type) {
                                SmpProtocol.FRAME_DATA -> {
                                    if (frame.payload.size < 8) error("Malformed DATA chunk")
                                    val buf = ByteBuffer.wrap(frame.payload).order(ByteOrder.LITTLE_ENDIAN)
                                    buf.int
                                    val expectedCrc = buf.int.toLong() and 0xFFFFFFFFL
                                    val dataOffset = 8
                                    val dataLen = frame.payload.size - dataOffset
                                    val actualCrc = SmpProtocol.computeCrc32(frame.payload, dataOffset, dataLen)
                                    if (actualCrc != expectedCrc) {
                                        error("CRC32 mismatch on chunk for ${seg.filename}")
                                    }
                                    fileOut.write(frame.payload, dataOffset, dataLen)
                                    receivedBytes += dataLen
                                    val denom = seg.sizeBytes.coerceAtLeast(1L).toFloat()
                                    updateFileState(
                                        seg.filename,
                                        isDownloading = true,
                                        progress = (receivedBytes.toFloat() / denom).coerceIn(0f, 0.99f)
                                    )
                                }
                                SmpProtocol.FRAME_END -> {
                                    if (frame.payload.size >= 32) {
                                        serverSha256Hex = SmpProtocol.bytesToHex(frame.payload.copyOfRange(0, 32))
                                    }
                                    break
                                }
                                SmpProtocol.FRAME_ERROR -> error("Pendant error transferring ${seg.filename}")
                                else -> error("Unexpected SMP frame ${frame.type}")
                            }
                        }
                    }

                    val localSha256Hex = SmpProtocol.bytesToHex(SmpProtocol.computeSha256(outFile))
                    if (serverSha256Hex.isNotBlank() && !localSha256Hex.equals(serverSha256Hex, ignoreCase = true)) {
                        outFile.delete()
                        error("SHA-256 verification failed for ${seg.filename}")
                    }

                    SmpProtocol.writeFrame(out, SmpProtocol.FRAME_COMMIT, seg.filename.toByteArray())
                    val commitResp = SmpProtocol.readFrame(input)
                    if (commitResp.type != SmpProtocol.FRAME_ACK) {
                        error("COMMIT not acknowledged for ${seg.filename}")
                    }

                    updateFileState(seg.filename, isDownloading = false, progress = 1f, isSynced = true)
                    results.add(seg.copy(isSynced = true, progress = 1f) to outFile)
                }

                SmpProtocol.writeFrame(out, SmpProtocol.FRAME_BYE)
                runCatching { SmpProtocol.readFrame(input) }
            }
            results
        }
    }

    suspend fun discoverRecordingsViaHttp(
        network: Network?,
        baseUrl: String = SOFTAP_HTTP_BASE
    ): Result<List<PendantPendingFile>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = baseUrl.trim().trimEnd('/')
            val client = OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .apply {
                    if (network != null) socketFactory(network.socketFactory)
                }
                .build()

            val req = Request.Builder().url("$cleanBase/recordings").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code} from $cleanBase/recordings")
                val bodyStr = resp.body?.string().orEmpty().trim()
                val items = parseHttpRecordingsList(bodyStr)
                _queue.value = items
                items
            }
        }
    }

    private fun parseHttpRecordingsList(raw: String): List<PendantPendingFile> {
        if (raw.isBlank()) return emptyList()
        if (raw.startsWith("[")) {
            val arr = JSONArray(raw)
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("filename").takeIf { it.isNotBlank() } ?: continue
                    add(
                        PendantPendingFile(
                            filename = name,
                            sizeBytes = obj.optLong("sizeBytes", 1_024_000L),
                            durationSeconds = obj.optInt("durationSeconds", 60),
                            sha256Hex = obj.optString("sha256Hex", "")
                        )
                    )
                }
            }
        }
        return parseSegmentListPayload(raw.toByteArray())
    }

    private fun parseSegmentListPayload(payload: ByteArray): List<PendantPendingFile> {
        if (payload.isEmpty()) return emptyList()
        val text = payload.decodeToString().trim()
        if (text.isBlank()) return emptyList()
        return text.lines().mapNotNull { line ->
            val parts = line.trim().split("|")
            val name = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val size = parts.getOrNull(1)?.toLongOrNull() ?: 1_024_000L
            val dur = parts.getOrNull(2)?.toIntOrNull() ?: SmpProtocol.SEGMENT_DURATION_SEC
            val sha = parts.getOrNull(3).orEmpty()
            PendantPendingFile(
                filename = name,
                sizeBytes = size,
                durationSeconds = dur,
                sha256Hex = sha
            )
        }
    }

    suspend fun downloadRecording(
        file: PendantPendingFile,
        network: Network?,
        autoClear: Boolean,
        baseUrl: String = SOFTAP_HTTP_BASE
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = baseUrl.trim().trimEnd('/')
            val client = OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .apply {
                    if (network != null) socketFactory(network.socketFactory)
                }
                .build()

            val request = Request.Builder()
                .url("$cleanBase/recordings/${file.filename}")
                .build()

            val outFile = File(context.filesDir, file.filename)
            updateFileState(file.filename, isDownloading = true, progress = 0f)

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body ?: error("Empty response")
                val total = body.contentLength().coerceAtLeast(file.sizeBytes).coerceAtLeast(1L)
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            updateFileState(
                                file.filename,
                                isDownloading = true,
                                progress = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            )
                        }
                    }
                }
            }

            if (autoClear) {
                val deleteReq = Request.Builder()
                    .url("$cleanBase/recordings/${file.filename}")
                    .delete()
                    .build()
                runCatching { client.newCall(deleteReq).execute().close() }
            }

            updateFileState(file.filename, isDownloading = false, progress = 1f, isSynced = true)
            outFile
        }
    }

    fun releaseNetworkBinding() {
        connectivityManager.bindProcessToNetwork(null)
    }

    private fun updateFileState(
        filename: String,
        isDownloading: Boolean,
        progress: Float,
        isSynced: Boolean = false
    ) {
        _queue.value = _queue.value.map {
            if (it.filename == filename) {
                it.copy(isDownloading = isDownloading, progress = progress, isSynced = isSynced)
            } else it
        }
    }
}
