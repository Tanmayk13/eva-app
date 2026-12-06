package com.pendantmom.app.service

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class AudioPlayerState(
    val isPlaying: Boolean = false,
    val currentPositionMs: Int = 0,
    val durationMs: Int = 0,
    val speed: Float = 1.0f
)

class AudioRecorderAndPlayer(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordStartMs: Long = 0L

    private var player: MediaPlayer? = null
    private var tickerJob: Job? = null

    private val _playerState = MutableStateFlow(AudioPlayerState())
    val playerState: StateFlow<AudioPlayerState> = _playerState.asStateFlow()

    fun startRecording(): File {
        runCatching {
            recorder?.release()
        }
        val outFile = File(context.filesDir, "phone_clip_${System.currentTimeMillis()}.m4a")
        recordingFile = outFile
        recordStartMs = System.currentTimeMillis()
        recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(128_000)
            setAudioSamplingRate(44_100)
            setOutputFile(outFile.absolutePath)
            prepare()
            start()
        }
        return outFile
    }

    fun stopRecording(): Pair<File?, Int> {
        val stoppedOk = runCatching {
            recorder?.stop()
        }.isSuccess
        runCatching {
            recorder?.release()
        }
        recorder = null
        val durationSec = ((System.currentTimeMillis() - recordStartMs) / 1000L).toInt().coerceAtLeast(1)
        val file = recordingFile?.takeIf { stoppedOk && it.exists() && it.length() > 0L }
        recordingFile = null
        return file to durationSec
    }

    fun getAudioDurationSeconds(file: File, fallbackSeconds: Int = 60): Int {
        if (!file.exists()) return fallbackSeconds
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (ms > 0L) (ms / 1000L).toInt().coerceAtLeast(1) else fallbackSeconds
        } catch (_: Exception) {
            fallbackSeconds
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun saveReceivedBytes(filename: String, bytes: ByteArray): File {
        val safeName = filename.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val outFile = File(context.filesDir, safeName)
        outFile.writeBytes(bytes)
        return outFile
    }

    fun loadAudio(path: String, fallbackDurationSec: Int) {
        releasePlayer()
        val file = File(path)
        if (!file.exists()) {
            _playerState.value = AudioPlayerState(durationMs = fallbackDurationSec * 1000)
            return
        }
        player = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            prepare()
            setOnCompletionListener {
                _playerState.value = _playerState.value.copy(isPlaying = false, currentPositionMs = 0)
            }
        }
        _playerState.value = AudioPlayerState(
            isPlaying = false,
            currentPositionMs = 0,
            durationMs = player?.duration ?: (fallbackDurationSec * 1000),
            speed = 1.0f
        )
    }

    fun togglePlayPause(scope: CoroutineScope) {
        val mp = player ?: return
        if (mp.isPlaying) {
            mp.pause()
            tickerJob?.cancel()
            _playerState.value = _playerState.value.copy(isPlaying = false)
        } else {
            mp.start()
            _playerState.value = _playerState.value.copy(isPlaying = true)
            tickerJob = scope.launch(Dispatchers.Main) {
                while (mp.isPlaying) {
                    _playerState.value = _playerState.value.copy(currentPositionMs = mp.currentPosition)
                    delay(200L)
                }
            }
        }
    }

    fun seekTo(positionMs: Int) {
        player?.seekTo(positionMs)
        _playerState.value = _playerState.value.copy(currentPositionMs = positionMs)
    }

    fun cycleSpeed() {
        val next = when (_playerState.value.speed) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        player?.let { mp ->
            mp.playbackParams = PlaybackParams().setSpeed(next)
        }
        _playerState.value = _playerState.value.copy(speed = next)
    }

    fun releasePlayer() {
        tickerJob?.cancel()
        runCatching { player?.release() }
        player = null
    }
}
