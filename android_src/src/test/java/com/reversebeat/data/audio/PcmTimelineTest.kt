package com.reversebeat.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PcmTimelineTest {
    @Test
    fun leadingTimestampGapDoesNotHideDecodedPcm() {
        assertEquals(
            PcmFrameRange(startFrame = 3, endFrameExclusive = 7),
            firstContiguousPcmFrameRange(
                booleanArrayOf(false, false, false, true, true, true, true, false),
                maxLeadingGapFrames = 3,
            ),
        )
    }

    @Test
    fun noMappedPcmReturnsNoRange() {
        assertNull(firstContiguousPcmFrameRange(booleanArrayOf(false, false, false), 3))
    }

    @Test
    fun leadingGapBeyondMp3PrimingLimitIsRejected() {
        assertNull(
            firstContiguousPcmFrameRange(
                booleanArrayOf(false, false, false, true, true),
                maxLeadingGapFrames = 2,
            ),
        )
    }

    @Test
    fun interiorGapEndsTheContiguousDecodedRange() {
        assertEquals(
            PcmFrameRange(startFrame = 1, endFrameExclusive = 3),
            firstContiguousPcmFrameRange(booleanArrayOf(false, true, true, false, true), 1),
        )
    }

    @Test
    fun sequentialMp3ChunksIgnoreTimestampGaps() {
        assertEquals(
            2_446L,
            resolvePcmChunkStartFrame(
                timestampFrame = 2_927L,
                previousEndFrame = 2_446L,
                appendSequentially = true,
            ),
        )
    }

    @Test
    fun timestampMappedChunksKeepTheirPresentationTime() {
        assertEquals(
            2_927L,
            resolvePcmChunkStartFrame(
                timestampFrame = 2_927L,
                previousEndFrame = 2_446L,
                appendSequentially = false,
            ),
        )
    }
}
