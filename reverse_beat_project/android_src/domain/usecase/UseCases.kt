// ─────────────────────────────────────────────────────────────────────────────
// domain/usecase/UseCases.kt
// One file, all use cases — thin orchestrators between ViewModel and Repository
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.domain.usecase

import android.net.Uri
import com.reversebeat.data.repository.AudioRepository
import com.reversebeat.domain.model.AnalysisResult
import javax.inject.Inject
import kotlinx.coroutines.withTimeoutOrNull

// ── Analyze Song ──────────────────────────────────────────────────────────────
class AnalyzeSongUseCase @Inject constructor(
    private val repo: AudioRepository,
) {
    /**
     * Fully local vocal analysis on the phone.
     */
    suspend operator fun invoke(uri: Uri): AnalysisResult {
        val result = withTimeoutOrNull(25_000) { repo.analyzeSong(uri) }
        return result ?: repo.analyzeFallback(uri)
    }
}

// ── Clip and Reverse ──────────────────────────────────────────────────────────
class ClipAndReverseUseCase @Inject constructor(
    private val repo: AudioRepository,
) {
    /**
     * Extracts clip from song and reverses it.
     * Returns local file path of the reversed WAV.
     */
    suspend operator fun invoke(
        songUri: Uri,
        startSec: Float,
        durationSec: Float = 6f,
    ): String {
        return repo.localClipAndReverse(songUri, startSec, durationSec)
    }
}

class ClipAndReverseRawUseCase @Inject constructor(
    private val repo: AudioRepository,
) {
    suspend operator fun invoke(
        songUri: Uri,
        startSec: Float,
        durationSec: Float = 6f,
    ): String {
        return repo.localClipAndReverseRaw(songUri, startSec, durationSec)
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
        return repo.localReverseRecording(recordingPath)
    }
}

// ── Custom exceptions ─────────────────────────────────────────────────────────
class AnalysisException(message: String, cause: Throwable? = null) : Exception(message, cause)
