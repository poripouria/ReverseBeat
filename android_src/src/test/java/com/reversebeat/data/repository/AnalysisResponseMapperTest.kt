package com.reversebeat.data.repository

import com.reversebeat.data.remote.AnalysisResponse
import com.reversebeat.data.remote.ClipDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisResponseMapperTest {

    @Test
    fun mapsAnEmptyCandidateResponseWithoutInventingAClip() {
        val result = AnalysisResponse(
            job_id = "empty",
            song_duration = 42f,
            best_clip = null,
            alternatives = emptyList(),
            analysis_successful = false,
            message = "No suitable segment",
        ).toDomain()

        assertNull(result.bestClip)
        assertTrue(result.candidates.isEmpty())
        assertFalse(result.suggestionsAvailable)
        assertEquals(42f, result.songDuration, 0f)
    }

    @Test
    fun preservesRecommendedAndAlternativeCandidateOrdering() {
        val recommended = clip(3f)
        val alternative = clip(21f)
        val result = AnalysisResponse(
            job_id = "ready",
            song_duration = 40f,
            best_clip = recommended,
            alternatives = listOf(alternative),
            analysis_successful = true,
        ).toDomain()

        assertEquals(3f, result.candidates[0].startSec, 0f)
        assertEquals(21f, result.candidates[1].startSec, 0f)
        assertTrue(result.suggestionsAvailable)
    }

    private fun clip(start: Float) = ClipDto(
        start_sec = start,
        end_sec = start + 8f,
        duration = 8f,
        confidence = 0.8f,
        vocal_energy = 0.3f,
    )
}
