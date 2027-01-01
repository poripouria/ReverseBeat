// ─────────────────────────────────────────────────────────────────────────────
// data/remote/AudioApiService.kt
// Retrofit interface for Python backend
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.data.remote

import com.reversebeat.domain.model.GameRules
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.http.*

interface AudioApiService {

    @Multipart
    @POST("analyze")
    suspend fun analyzeSong(
        @Part file: MultipartBody.Part,
    ): AnalysisResponse

    @Multipart
    @POST("clip-and-reverse")
    suspend fun clipAndReverse(
        @Part file: MultipartBody.Part,
        @Query("start_sec") startSec: Float,
        @Query("duration_sec") durationSec: Float = GameRules.CHALLENGE_CLIP_DURATION_SEC,
    ): ResponseBody

    @Multipart
    @POST("reverse-recording")
    suspend fun reverseRecording(
        @Part file: MultipartBody.Part,
    ): ResponseBody

    @GET("health")
    suspend fun health(): HealthResponse
}

// ── DTO models ────────────────────────────────────────────────────────────────
data class AnalysisResponse(
    val job_id: String,
    val song_duration: Float,
    val best_clip: ClipDto?,
    val alternatives: List<ClipDto> = emptyList(),
    val analysis_successful: Boolean = false,
    val message: String = "",
)

data class ClipDto(
    val start_sec: Float,
    val end_sec: Float,
    val duration: Float = GameRules.CHALLENGE_CLIP_DURATION_SEC,
    val confidence: Float,
    val vocal_energy: Float,
    val singing_score: Float? = null,
    val quality_score: Float? = null,
    val quality_score_kind: String? = null,
)

data class HealthResponse(
    val status: String,
    val version: String,
    val engine_ready: Boolean,
)
