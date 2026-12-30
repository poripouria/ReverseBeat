package com.reversebeat.data.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import kotlin.math.roundToLong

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
    fun mp3DecodeWindowAddsObservedPrerollAndPostrollWithoutChangingClipBounds() {
        val window = expandedDecodeWindowUs(
            requestedStartUs = 63_026_669L,
            requestedEndUs = 69_026_669L,
            trackDurationUs = 225_384_489L,
            prerollUs = 250_000L,
        )

        assertEquals(AudioDecodeWindow(62_776_669L, 69_276_669L), window)
    }

    @Test
    fun expandedDecodeWindowClampsAtTrackBeginningAndEnd() {
        val window = expandedDecodeWindowUs(
            requestedStartUs = 0L,
            requestedEndUs = 6_000_000L,
            trackDurationUs = 6_050_000L,
            prerollUs = 250_000L,
        )

        assertEquals(AudioDecodeWindow(0L, 6_050_000L), window)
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

    @Test
    fun zeroPtsMapsFirstBufferToRequestedRangeStart() {
        val mapping = map(
            chunks = listOf(chunk(0, 8_000, 1, shortArrayOf(11, 12, 13))),
            startFrame = 0,
            requestedFrames = 3,
            sampleRate = 8_000,
            channels = 1,
        )

        assertArrayEquals(shortArrayOf(11, 12, 13), mapping.samples)
        assertTrue(mapping.written.all { it })
        assertEquals(0, mapping.firstMappedFrame)
        assertEquals(2, mapping.lastMappedFrame)
        assertEquals(3, mapping.mappedFrameCount)
    }

    @Test
    fun nonzeroPtsAndBeginningMiddleAndEndRequestsKeepExactBoundaries() {
        val chunks = listOf(chunk(0, 1_000, 1, ShortArray(10) { it.toShort() }))
        for ((start, expected) in listOf(
            0L to shortArrayOf(0, 1),
            4L to shortArrayOf(4, 5),
            8L to shortArrayOf(8, 9),
        )) {
            val mapping = map(chunks, start, 2, 1_000, 1)
            assertArrayEquals(expected, mapping.samples)
            assertTrue(mapping.written.all { it })
        }

        val nonzeroPts = map(
            chunks = listOf(chunk(4, 1_000, 1, shortArrayOf(41, 42))),
            startFrame = 4,
            requestedFrames = 2,
            sampleRate = 1_000,
            channels = 1,
        )
        assertArrayEquals(shortArrayOf(41, 42), nonzeroPts.samples)
    }

    @Test
    fun monoAndStereoFramesMapAtDifferentSampleRatesWithoutChannelMixing() {
        for (sampleRate in listOf(8_000, 44_100, 48_000)) {
            val stereo = map(
                chunks = listOf(
                    chunk(
                        5,
                        sampleRate,
                        2,
                        shortArrayOf(10, 110, 20, 120, 30, 130),
                    ),
                ),
                startFrame = 6,
                requestedFrames = 2,
                sampleRate = sampleRate,
                channels = 2,
            )
            assertArrayEquals(shortArrayOf(20, 120, 30, 130), stereo.samples)
            assertTrue(stereo.written.all { it })
        }

        val mono = map(
            chunks = listOf(chunk(2, 32_000, 1, shortArrayOf(7, 8, 9))),
            startFrame = 3,
            requestedFrames = 2,
            sampleRate = 32_000,
            channels = 1,
        )
        assertArrayEquals(shortArrayOf(8, 9), mono.samples)
    }

    @Test
    fun negativeOutputTimestampIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            map(
                chunks = listOf(DecodedPcmChunk(-1, 8_000, 1, shortArrayOf(1))),
                startFrame = 0,
                requestedFrames = 1,
                sampleRate = 8_000,
                channels = 1,
            )
        }
    }

    @Test
    fun leadingGapWithinMp3PrimingLimitIsReportedAndLargerGapIsRejected() {
        val tolerated = map(
            chunks = listOf(chunk(3, 8_000, 1, shortArrayOf(1, 2, 3, 4))),
            startFrame = 0,
            requestedFrames = 8,
            sampleRate = 8_000,
            channels = 1,
        )
        assertArrayEquals(shortArrayOf(0, 0, 0, 1, 2, 3, 4, 0), tolerated.samples)
        assertEquals(
            PcmFrameRange(startFrame = 3, endFrameExclusive = 7),
            firstContiguousPcmFrameRange(tolerated.written, maxLeadingGapFrames = 3),
        )

        val rejected = map(
            chunks = listOf(chunk(4, 8_000, 1, shortArrayOf(1, 2))),
            startFrame = 0,
            requestedFrames = 8,
            sampleRate = 8_000,
            channels = 1,
        )
        assertNull(firstContiguousPcmFrameRange(rejected.written, maxLeadingGapFrames = 3))
    }

    @Test
    fun internalTimestampGapEndsContiguousRangeAndKeepsExactWrittenMask() {
        val mapping = map(
            chunks = listOf(
                chunk(0, 1_000, 1, shortArrayOf(1, 2)),
                chunk(4, 1_000, 1, shortArrayOf(5, 6)),
            ),
            startFrame = 0,
            requestedFrames = 6,
            sampleRate = 1_000,
            channels = 1,
        )

        assertArrayEquals(shortArrayOf(1, 2, 0, 0, 5, 6), mapping.samples)
        assertEquals(
            listOf(true, true, false, false, true, true),
            mapping.written.toList(),
        )
        assertEquals(2L, mapping.timestampGapFrames)
        assertEquals(
            PcmFrameRange(startFrame = 0, endFrameExclusive = 2),
            firstContiguousPcmFrameRange(mapping.written, maxLeadingGapFrames = 0),
        )
    }

    @Test
    fun overlappingAndRepeatedPtsAreCountedAndLaterSamplesKeepExistingOverwritePolicy() {
        val mapping = map(
            chunks = listOf(
                chunk(0, 1_000, 1, shortArrayOf(1, 2, 3)),
                chunk(1, 1_000, 1, shortArrayOf(8, 9)),
                chunk(1, 1_000, 1, shortArrayOf(7)),
            ),
            startFrame = 0,
            requestedFrames = 4,
            sampleRate = 1_000,
            channels = 1,
        )

        assertArrayEquals(shortArrayOf(1, 7, 9, 0), mapping.samples)
        assertEquals(4L, mapping.timestampOverlapFrames)
        assertEquals(3, mapping.mappedFrameCount)
        assertFalse(mapping.written[3])
    }

    @Test
    fun mp3SequentialMappingIgnoresPtsGapsButReportsThem() {
        val mapping = map(
            chunks = listOf(
                chunk(0, 1_000, 1, shortArrayOf(1, 2)),
                chunk(5, 1_000, 1, shortArrayOf(3, 4)),
            ),
            startFrame = 0,
            requestedFrames = 4,
            sampleRate = 1_000,
            channels = 1,
            appendSequentially = true,
        )

        assertArrayEquals(shortArrayOf(1, 2, 3, 4), mapping.samples)
        assertEquals(3L, mapping.timestampGapFrames)
        assertEquals(0L, mapping.timestampOverlapFrames)
    }

    @Test
    fun prerollAndPostrollPcmMapsOnlyTheExactRequestedFrames() {
        val mapping = map(
            chunks = listOf(
                chunk(900, 1_000, 1, ShortArray(200) { it.toShort() }),
            ),
            startFrame = 1_000,
            requestedFrames = 4,
            sampleRate = 1_000,
            channels = 1,
            appendSequentially = true,
        )

        assertArrayEquals(shortArrayOf(100, 101, 102, 103), mapping.samples)
        assertEquals(4, mapping.mappedFrameCount)
        assertEquals(0, mapping.firstMappedFrame)
        assertEquals(3, mapping.lastMappedFrame)
    }

    @Test
    fun partialAndEntirelyOutOfRangeRequestsAreDistinguished() {
        val partial = map(
            chunks = listOf(chunk(0, 1_000, 1, shortArrayOf(1, 2, 3, 4, 5))),
            startFrame = 3,
            requestedFrames = 4,
            sampleRate = 1_000,
            channels = 1,
        )
        assertArrayEquals(shortArrayOf(4, 5, 0, 0), partial.samples)
        assertEquals(2, partial.mappedFrameCount)
        assertEquals(
            PcmFrameRange(startFrame = 0, endFrameExclusive = 2),
            firstContiguousPcmFrameRange(partial.written, maxLeadingGapFrames = 0),
        )

        val outside = map(
            chunks = listOf(chunk(0, 1_000, 1, shortArrayOf(1, 2, 3))),
            startFrame = 10,
            requestedFrames = 2,
            sampleRate = 1_000,
            channels = 1,
        )
        assertArrayEquals(shortArrayOf(0, 0), outside.samples)
        assertEquals(0, outside.mappedFrameCount)
        assertNull(firstContiguousPcmFrameRange(outside.written, maxLeadingGapFrames = 0))
    }

    private fun map(
        chunks: List<DecodedPcmChunk>,
        startFrame: Long,
        requestedFrames: Int,
        sampleRate: Int,
        channels: Int,
        appendSequentially: Boolean = false,
    ) = mapDecodedPcmChunks(
        chunks = chunks,
        startFrame = startFrame,
        requestedFrames = requestedFrames,
        sampleRate = sampleRate,
        channels = channels,
        appendSequentially = appendSequentially,
    )

    private fun chunk(
        startFrame: Long,
        sampleRate: Int,
        channels: Int,
        samples: ShortArray,
    ) = DecodedPcmChunk(
        timestampUs = (startFrame * 1_000_000.0 / sampleRate).roundToLong(),
        sampleRate = sampleRate,
        channels = channels,
        samples = samples,
    )
}
