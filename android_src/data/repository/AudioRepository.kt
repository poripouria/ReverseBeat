// ─────────────────────────────────────────────────────────────────────────────
// data/repository/AudioRepository.kt
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.data.repository

import android.content.Context
import android.net.Uri
import com.reversebeat.data.audio.LocalAudioProcessor
import com.reversebeat.data.remote.AudioApiService
import com.reversebeat.data.remote.ClipDto
import com.reversebeat.domain.model.AnalysisResult
import com.reversebeat.domain.model.ClipInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.FileOutputStream
import java.net.ConnectException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: AudioApiService,
) {

    private val cacheDir: File
        get() = File(context.cacheDir, "reverse_beat").also { it.mkdirs() }

    // ── Analyze song through the backend ──────────────────────────────────────
    suspend fun analyzeSong(uri: Uri): AnalysisResult = withContext(Dispatchers.IO) {
        val inputFile = copyUriToTempFile(uri)
        try {
            val response = try {
                api.analyzeSong(buildFilePart(inputFile, "file"))
            } catch (_: ConnectException) {
                return@withContext LocalAudioProcessor.fallbackAnalysis(inputFile).copy(
                    analysisMessage =
                        "Analysis backend is unreachable. Select a six-second clip manually.",
                )
            }
            if (response.best_clip == null) {
                return@withContext LocalAudioProcessor.fallbackAnalysis(inputFile).copy(
                    analysisMessage = response.message,
                )
            }
            response.toDomain()
        } finally {
            inputFile.delete()
        }
    }

    suspend fun analyzeFallback(uri: Uri): AnalysisResult = withContext(Dispatchers.IO) {
        val inputFile = copyUriToTempFile(uri)
        try {
            LocalAudioProcessor.fallbackAnalysis(inputFile)
        } finally {
            inputFile.delete()
        }
    }

    // ── Clip + Reverse — returns local path of reversed WAV ───────────────────
    suspend fun clipAndReverse(
        uri: Uri,
        startSec: Float,
        durationSec: Float = 6f,
    ): String = withContext(Dispatchers.IO) {
        val tempFile = copyUriToTempFile(uri)
        try {
            val part = buildFilePart(tempFile, "file")
            val responseBody = api.clipAndReverse(part, startSec, durationSec)
            val outFile = File(cacheDir, "reversed_${UUID.randomUUID().toString().take(8)}.wav")
            outFile.outputStream().use { out ->
                responseBody.byteStream().copyTo(out)
            }
            outFile.absolutePath
        } finally {
            tempFile.delete()
        }
    }

    suspend fun previewClip(
        uri: Uri,
        startSec: Float,
        durationSec: Float = 6f,
    ): String = withContext(Dispatchers.IO) {
        val inputFile = copyUriToTempFile(uri)
        val outFile = File(cacheDir, "preview_${UUID.randomUUID().toString().take(8)}.wav")
        try {
            LocalAudioProcessor.clipPreview(inputFile, outFile, startSec, durationSec)
        } finally {
            inputFile.delete()
        }
        outFile.absolutePath
    }

    // ── Reverse player recording — returns local path ──────────────────────────
    suspend fun reverseRecording(recordingPath: String): String = withContext(Dispatchers.IO) {
        val recordingFile = File(recordingPath)
        val part = buildFilePart(recordingFile, "file")
        val responseBody = api.reverseRecording(part)
        val outFile = File(cacheDir, "double_reversed_${UUID.randomUUID().toString().take(8)}.wav")
        outFile.outputStream().use { out ->
            responseBody.byteStream().copyTo(out)
        }
        outFile.absolutePath
    }

    // ── Fallback: local-only reverse (no network needed) ──────────────────────
    // Used when backend is unreachable — clips and reverses entirely on-device
    suspend fun localClipAndReverse(
        uri: Uri,
        startSec: Float,
        durationSec: Float = 6f,
    ): String = withContext(Dispatchers.IO) {
        val inputFile = copyUriToTempFile(uri)
        val outFile = File(cacheDir, "local_reversed_${UUID.randomUUID().toString().take(8)}.wav")
        try {
            LocalAudioProcessor.clipAndReverse(inputFile, outFile, startSec, durationSec)
        } finally {
            inputFile.delete()
        }
        outFile.absolutePath
    }

    suspend fun localClipAndReverseRaw(
        uri: Uri,
        startSec: Float,
        durationSec: Float = 6f,
    ): String = withContext(Dispatchers.IO) {
        val inputFile = copyUriToTempFile(uri)
        val outFile = File(cacheDir, "local_reversed_raw_${UUID.randomUUID().toString().take(8)}.wav")
        try {
            LocalAudioProcessor.clipAndReverseRaw(inputFile, outFile, startSec, durationSec)
        } finally {
            inputFile.delete()
        }
        outFile.absolutePath
    }

    suspend fun localReverseRecording(recordingPath: String): String = withContext(Dispatchers.IO) {
        val inputFile = File(recordingPath)
        val outFile = File(cacheDir, "local_dr_${UUID.randomUUID().toString().take(8)}.wav")
        LocalAudioProcessor.reverseWav(inputFile, outFile)
        outFile.absolutePath
    }

    fun clearCache() {
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private fun copyUriToTempFile(uri: Uri): File {
        val ext = context.contentResolver
            .getType(uri)
            ?.substringAfterLast("/")
            ?.let { if (it == "mpeg") "mp3" else it }
            ?: "mp3"
        val tempFile = File(cacheDir, "upload_${UUID.randomUUID().toString().take(8)}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output -> input.copyTo(output) }
        }
        return tempFile
    }

    private fun buildFilePart(file: File, fieldName: String): MultipartBody.Part {
        val mimeType = when (file.extension.lowercase()) {
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "aac", "m4a" -> "audio/aac"
            else -> "audio/*"
        }
        val requestBody = file.asRequestBody(mimeType.toMediaTypeOrNull())
        return MultipartBody.Part.createFormData(fieldName, file.name, requestBody)
    }
}

// ── Mappers ───────────────────────────────────────────────────────────────────
private fun com.reversebeat.data.remote.AnalysisResponse.toDomain(): AnalysisResult {
    val clip = requireNotNull(best_clip) { message.ifBlank { "No recommended clip is available" } }
    return AnalysisResult(
        jobId = job_id,
        songDuration = song_duration,
        bestClip = clip.toDomain(),
        alternatives = alternatives.map { it.toDomain() },
        analysisSuccessful = analysis_successful,
        backendSuggestionsAvailable = true,
        analysisMessage = message,
    )
}

private fun ClipDto.toDomain() = ClipInfo(
    startSec = start_sec,
    endSec = end_sec,
    durationSec = duration,
    confidence = confidence,
    vocalEnergy = vocal_energy,
    singingScore = singing_score,
    qualityScore = quality_score,
    qualityScoreKind = quality_score_kind,
)
