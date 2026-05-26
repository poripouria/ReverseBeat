// ─────────────────────────────────────────────────────────────────────────────
// domain/usecase/UseCases.kt
// One file, all use cases — thin orchestrators between ViewModel and Repository
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.domain.usecase

import android.net.Uri
import com.reversebeat.data.repository.AudioRepository
import com.reversebeat.domain.model.AnalysisResult
import javax.inject.Inject

// ── Analyze Song ──────────────────────────────────────────────────────────────
class AnalyzeSongUseCase @Inject constructor(
    private val repo: AudioRepository,
) {
    /**
     * Sends song to Python backend → returns best 6s vocal clip info.
     */
    suspend operator fun invoke(uri: Uri): AnalysisResult {
        return repo.analyzeSong(uri)
    }
}

// ── Clip and Reverse ──────────────────────────────────────────────────────────
class ClipAndReverseUseCase @Inject constructor(
    private val repo: AudioRepository,
) {
    /**
     * Extracts clip from song and reverses it.
     * Tries backend first; falls back to on-device processor.
     * Returns local file path of the reversed WAV.
     */
    suspend operator fun invoke(
        songUri: Uri,
        startSec: Float,
        durationSec: Float = 6f,
    ): String {
        return try {
            repo.clipAndReverse(songUri, startSec, durationSec)
        } catch (e: Exception) {
            // Backend unavailable — process locally (slightly lower quality)
            repo.localClipAndReverse(songUri, startSec, durationSec)
        }
    }
}

class PreviewClipUseCase @Inject constructor(
    private val repo: AudioRepository,
) {
    suspend operator fun invoke(
        songUri: Uri,
        startSec: Float,
        durationSec: Float = 6f,
    ): String = repo.previewClip(songUri, startSec, durationSec)
}

// ── Reverse Recording ─────────────────────────────────────────────────────────
class ReverseRecordingUseCase @Inject constructor(
    private val repo: AudioRepository,
) {
    /**
     * Takes the player's recorded imitation and reverses it again.
     * Returns local file path of the double-reversed WAV.
     */
    suspend operator fun invoke(recordingPath: String): String {
        return try {
            repo.reverseRecording(recordingPath)
        } catch (e: Exception) {
            repo.localReverseRecording(recordingPath)
        }
    }
}

// ── Custom exceptions ─────────────────────────────────────────────────────────
class AnalysisException(message: String, cause: Throwable? = null) : Exception(message, cause)
