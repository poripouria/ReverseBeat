// ─────────────────────────────────────────────────────────────────────────────
// data/audio/AudioPlayerManager.kt
// Low-latency ExoPlayer wrapper with StateFlow output
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.data.audio

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.reversebeat.domain.model.AudioPlayerState
import com.reversebeat.domain.model.RecordingState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

@Singleton
class AudioPlayerManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var player: ExoPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(AudioPlayerState())
    val state: StateFlow<AudioPlayerState> = _state.asStateFlow()

    // ── Play a local file path ─────────────────────────────────────────────────
    fun play(filePath: String) {
        release()
        _state.value = AudioPlayerState(isLoading = true)
        try {
            player = ExoPlayer.Builder(context).build().also { exo ->
                exo.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _state.value = _state.value.copy(
                            isPlaying = isPlaying,
                            isPaused = !isPlaying &&
                                exo.playbackState == Player.STATE_READY &&
                                !exo.playWhenReady,
                        )
                        if (isPlaying) startProgressPolling(exo)
                        else progressJob?.cancel()
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        when (playbackState) {
                            Player.STATE_READY -> {
                                _state.value = _state.value.copy(
                                    isLoading = false,
                                    durationMs = exo.duration.coerceAtLeast(0L),
                                )
                            }
                            Player.STATE_ENDED -> {
                                _state.value = _state.value.copy(
                                    isPlaying = false,
                                    isLoading = false,
                                    progressFraction = 1f,
                                    isCompleted = true,
                                )
                                progressJob?.cancel()
                            }
                        }
                    }

                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        progressJob?.cancel()
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            isLoading = false,
                            errorMessage = "پخش فایل صوتی انجام نشد. دوباره تلاش کنید.",
                        )
                    }
                })

                exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(filePath))))
                exo.prepare()
                exo.playWhenReady = true
            }
        } catch (_: Exception) {
            player?.release()
            player = null
            _state.value = AudioPlayerState(
                errorMessage = "فایل صوتی برای پخش در دسترس نیست. دوباره تلاش کنید.",
            )
        }
    }

    fun reportPlaybackError(message: String) {
        progressJob?.cancel()
        _state.value = AudioPlayerState(errorMessage = message)
    }

    fun reportPlaybackLoading() {
        release()
        _state.value = AudioPlayerState(isLoading = true)
    }

    fun stop() {
        progressJob?.cancel()
        player?.stop()
        _state.value = AudioPlayerState()
    }

    fun pause() {
        val activePlayer = player ?: return
        if (!activePlayer.isPlaying) return
        activePlayer.pause()
        _state.value = _state.value.copy(isPlaying = false, isPaused = true)
    }

    fun resume() {
        val activePlayer = player ?: return
        if (!_state.value.isPaused) return
        activePlayer.play()
        _state.value = _state.value.copy(isPlaying = true, isPaused = false)
        startProgressPolling(activePlayer)
    }

    fun release() {
        progressJob?.cancel()
        player?.release()
        player = null
        _state.value = AudioPlayerState()
    }

    private fun startProgressPolling(exo: ExoPlayer) {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val pos = exo.currentPosition
                val dur = exo.duration.coerceAtLeast(1L)
                _state.value = _state.value.copy(
                    positionMs = pos,
                    durationMs = dur,
                    progressFraction = (pos.toFloat() / dur).coerceIn(0f, 1f),
                )
                delay(80)
            }
        }
    }
}

@Singleton
class AudioRecorderManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var recordingResult: CompletableDeferred<String>? = null

    private val _state = MutableStateFlow(RecordingState())
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    private val sampleRate = 44100
    private val channelConfig = AudioFormat.CHANNEL_IN_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT
    private val bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        .coerceAtLeast(4096)

    fun startRecording() {
        if (_state.value.isRecording) return
        recordJob?.cancel()
        val result = CompletableDeferred<String>()
        recordingResult = result
        _state.value = RecordingState(isRecording = true)

        recordJob = scope.launch {
            val outputFile = File(
                context.cacheDir,
                "recording_${UUID.randomUUID().toString().take(8)}.wav"
            )
            val allPcm = mutableListOf<Short>()
            val waveformBuffer = mutableListOf<Float>()
            var recorder: AudioRecord? = null
            try {
                val activeRecorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    channelConfig,
                    audioFormat,
                    bufferSize,
                )
                recorder = activeRecorder
                audioRecord = activeRecorder
                if (activeRecorder.state != AudioRecord.STATE_INITIALIZED) {
                    throw IOException("Microphone did not initialize.")
                }
                activeRecorder.startRecording()
                if (activeRecorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    throw IOException("Microphone did not start.")
                }

                val startTime = System.currentTimeMillis()
                val readBuf = ShortArray(bufferSize / 2)
                while (isActive && _state.value.isRecording) {
                    val read = activeRecorder.read(readBuf, 0, readBuf.size)
                    if (read > 0) {
                        allPcm.addAll(readBuf.take(read))

                        // Compute RMS for waveform display (1 value per ~100ms chunk)
                        val rms = sqrt(readBuf.take(read).map { it.toDouble() * it }.average()).toFloat()
                        val normalized = (rms / Short.MAX_VALUE).coerceIn(0f, 1f)
                        waveformBuffer.add(normalized)

                        val elapsed = System.currentTimeMillis() - startTime
                        _state.value = _state.value.copy(
                            durationMs = elapsed,
                            waveformData = waveformBuffer.takeLast(28),
                        )
                    } else if (read < 0) {
                        throw IOException("Microphone input stopped unexpectedly.")
                    } else {
                        delay(10)
                    }
                }

                if (allPcm.isEmpty()) {
                    throw IOException("No usable audio was recorded.")
                }
                activeRecorder.stop()
                activeRecorder.release()
                recorder = null
                audioRecord = null

                writeWav(allPcm.toShortArray(), outputFile)
                if (outputFile.length() <= 44L) {
                    throw IOException("Recording file is empty.")
                }

                _state.value = RecordingState(
                    isRecording = false,
                    isComplete = true,
                    durationMs = System.currentTimeMillis() - startTime,
                    savedPath = outputFile.absolutePath,
                    waveformData = waveformBuffer.takeLast(28),
                    wasInterrupted = _state.value.wasInterrupted,
                )
                result.complete(outputFile.absolutePath)
            } catch (e: CancellationException) {
                outputFile.delete()
                throw e
            } catch (e: Exception) {
                if (!isActive) {
                    outputFile.delete()
                    throw CancellationException("Recording was cancelled.")
                }
                outputFile.delete()
                val wasInterrupted = _state.value.wasInterrupted
                val message = when (e) {
                    is SecurityException -> "برای ضبط، مجوز میکروفون را فعال کنید."
                    else -> "ضبط صدای قابل استفاده انجام نشد. مجوز میکروفون و ورودی صدا را بررسی کنید."
                }
                _state.value = RecordingState(
                    errorMessage = message,
                    wasInterrupted = wasInterrupted,
                )
                result.completeExceptionally(IOException(message, e))
            } finally {
                recorder?.let { activeRecorder ->
                    if (activeRecorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        try {
                            activeRecorder.stop()
                        } catch (_: IllegalStateException) {
                            Unit
                        }
                    }
                    try {
                        activeRecorder.release()
                    } catch (_: IllegalStateException) {
                        Unit
                    }
                }
                audioRecord = null
            }
        }
    }

    suspend fun stopRecording(interrupted: Boolean = false): String? {
        val result = recordingResult ?: return null
        if (interrupted) {
            _state.value = _state.value.copy(wasInterrupted = true)
        }
        _state.value = _state.value.copy(isRecording = false)
        return result.await()
    }

    fun release() {
        recordJob?.cancel()
        audioRecord?.release()
        audioRecord = null
        recordingResult?.cancel()
    }

    fun reset() {
        recordJob?.cancel()
        audioRecord?.release()
        audioRecord = null
        recordingResult?.cancel()
        recordingResult = null
        _state.value = RecordingState()
    }

    private fun writeWav(pcm: ShortArray, output: File) {
        val dataSize = pcm.size * 2
        FileOutputStream(output).use { fos ->
            fun w4(v: Int) = fos.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array())
            fun w2(v: Int) = fos.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array())
            fun ws(s: String) = fos.write(s.toByteArray())

            ws("RIFF"); w4(36 + dataSize); ws("WAVE")
            ws("fmt "); w4(16); w2(1); w2(1)
            w4(sampleRate); w4(sampleRate * 2); w2(2); w2(16)
            ws("data"); w4(dataSize)

            val buf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
            pcm.forEach { buf.putShort(it) }
            fos.write(buf.array())
        }
    }
}
