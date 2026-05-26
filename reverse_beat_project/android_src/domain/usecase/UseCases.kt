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
     * Falls back to a center-of-song heuristic if backend is unreachable.
     */
    suspend operator fun invoke(uri: Uri): AnalysisResult {
        return try {
            repo.analyzeSong(uri)
        } catch (_: Exception) {
            // Offline fallback: pick a few fixed candidate windows.
            // This lets the game run without the Python backend.
            val best = com.reversebeat.domain.model.ClipInfo(
                startSec = 15f,
                endSec = 21f,
                durationSec = 6f,
                confidence = 0.25f,
                vocalEnergy = 0.25f,
            )
            com.reversebeat.domain.model.AnalysisResult(
                jobId = "offline",
                songDuration = 0f,
                bestClip = best,
                alternatives = listOf(
                    best.copy(startSec = 30f, endSec = 36f, confidence = 0.20f),
                    best.copy(startSec = 45f, endSec = 51f, confidence = 0.18f),
                ),
            )
        }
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
