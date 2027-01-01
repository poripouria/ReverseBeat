package com.reversebeat.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipSelectionRulesTest {

    @Test
    fun candidatesKeepRecommendedClipFirstAndSupportNoCandidateResult() {
        val recommended = clip(start = 4f)
        val alternative = clip(start = 18f)
        val result = analysis(recommended, listOf(alternative))

        assertEquals(listOf(recommended, alternative), result.candidates)
        assertTrue(analysis(null, emptyList()).candidates.isEmpty())
        assertEquals(listOf(alternative), analysis(null, listOf(alternative)).candidates)
    }

    @Test
    fun manualPositionKeepsCandidateDurationAndClampsToSongBounds() {
        val original = clip(start = 10f)
        val atBeginning = ClipSelectionRules.reposition(original, -5f, 30f)!!
        val atEnd = ClipSelectionRules.reposition(original, 100f, 30f)!!

        assertEquals(0f, atBeginning.startSec)
        assertEquals(8f, atBeginning.endSec)
        assertEquals(8f, atBeginning.durationSec)
        assertEquals(22f, atEnd.startSec)
        assertEquals(30f, atEnd.endSec)
        assertEquals(original.durationSec, atEnd.durationSec)
        assertTrue(ClipSelectionRules.isValid(atEnd, 30f))
    }

    @Test
    fun rejectsInvalidClipAndSongBoundary() {
        assertNull(ClipSelectionRules.reposition(clip(0f), 1f, 5f))
        assertNull(ClipSelectionRules.reposition(clip(0f), Float.NaN, 20f))
        assertFalse(ClipSelectionRules.isValid(clip(14f), 19f))
        assertFalse(ClipSelectionRules.isValid(clip(0f).copy(durationSec = 6f), 30f))
        assertFalse(
            ClipSelectionRules.isValid(
                clip(0f).copy(durationSec = Float.NaN),
                20f,
            ),
        )
    }

    private fun analysis(best: ClipInfo?, alternatives: List<ClipInfo>) = AnalysisResult(
        jobId = "test",
        songDuration = 30f,
        bestClip = best,
        alternatives = alternatives,
    )

    private fun clip(start: Float) = ClipInfo(
        startSec = start,
        endSec = start + 8f,
        durationSec = 8f,
        confidence = 0f,
        vocalEnergy = 0f,
    )
}
