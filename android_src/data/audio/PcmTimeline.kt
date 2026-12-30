package com.reversebeat.data.audio

import kotlin.math.roundToLong

internal data class PcmFrameRange(
    val startFrame: Int,
    val endFrameExclusive: Int,
)

internal data class AudioDecodeWindow(
    val startUs: Long,
    val endUs: Long,
)

internal fun expandedDecodeWindowUs(
    requestedStartUs: Long,
    requestedEndUs: Long,
    trackDurationUs: Long?,
    prerollUs: Long,
): AudioDecodeWindow {
    require(requestedStartUs >= 0L) { "Requested start must be non-negative" }
    require(requestedEndUs > requestedStartUs) { "Requested end must follow start" }
    require(trackDurationUs == null || trackDurationUs >= 0L) {
        "Track duration must be non-negative"
    }
    require(prerollUs >= 0L) { "Decode preroll must be non-negative" }

    val expandedEndUs = Math.addExact(requestedEndUs, prerollUs)
    return AudioDecodeWindow(
        startUs = (requestedStartUs - prerollUs).coerceAtLeast(0L),
        endUs = trackDurationUs?.let { expandedEndUs.coerceAtMost(it) } ?: expandedEndUs,
    )
}

internal data class DecodedPcmChunk(
    val timestampUs: Long,
    val sampleRate: Int,
    val channels: Int,
    val samples: ShortArray,
)

internal data class PcmTimelineMapping(
    val samples: ShortArray,
    val written: BooleanArray,
    val decodedFrameCount: Int,
    val mappedFrameCount: Int,
    val timestampGapFrames: Long,
    val timestampOverlapFrames: Long,
    val firstMappedFrame: Int?,
    val lastMappedFrame: Int?,
)

internal fun mapDecodedPcmChunks(
    chunks: List<DecodedPcmChunk>,
    startFrame: Long,
    requestedFrames: Int,
    sampleRate: Int,
    channels: Int,
    appendSequentially: Boolean,
): PcmTimelineMapping {
    require(startFrame >= 0L) { "Requested start frame must be non-negative" }
    require(requestedFrames > 0) { "Requested frame count must be positive" }
    require(sampleRate > 0) { "Sample rate must be positive" }
    require(channels > 0) { "Channel count must be positive" }

    val samples = ShortArray(Math.multiplyExact(requestedFrames, channels))
    val written = BooleanArray(requestedFrames)
    var decodedFrameCount = 0
    var timestampGapFrames = 0L
    var timestampOverlapFrames = 0L
    var previousTimestampEndFrame: Long? = null
    var previousSequentialEndFrame: Long? = null

    for (chunk in chunks) {
        require(chunk.timestampUs >= 0L) { "Decoder produced a negative output timestamp" }
        require(chunk.sampleRate == sampleRate && chunk.channels == channels) {
            "Decoder output format is inconsistent"
        }
        require(chunk.samples.size % channels == 0) {
            "Decoder PCM buffer is not frame-aligned"
        }

        val frameCount = chunk.samples.size / channels
        decodedFrameCount = Math.addExact(decodedFrameCount, frameCount)
        val timestampFrame = (chunk.timestampUs.toDouble() * sampleRate / 1_000_000.0).roundToLong()
        previousTimestampEndFrame?.let { previousEnd ->
            val delta = timestampFrame - previousEnd
            if (delta > 0L) timestampGapFrames += delta
            if (delta < 0L) timestampOverlapFrames -= delta
        }
        previousTimestampEndFrame = timestampFrame + frameCount

        val chunkStartFrame = resolvePcmChunkStartFrame(
            timestampFrame = timestampFrame,
            previousEndFrame = previousSequentialEndFrame,
            appendSequentially = appendSequentially,
        )
        for (frame in 0 until frameCount) {
            val targetFrame = chunkStartFrame + frame - startFrame
            if (targetFrame !in 0 until requestedFrames.toLong()) continue
            val target = targetFrame.toInt()
            for (channel in 0 until channels) {
                samples[target * channels + channel] = chunk.samples[frame * channels + channel]
            }
            written[target] = true
        }
        if (appendSequentially) {
            previousSequentialEndFrame = chunkStartFrame + frameCount
        }
    }

    val firstMappedFrame = written.indexOfFirst { it }.takeIf { it >= 0 }
    val lastMappedFrame = written.indexOfLast { it }.takeIf { it >= 0 }
    return PcmTimelineMapping(
        samples = samples,
        written = written,
        decodedFrameCount = decodedFrameCount,
        mappedFrameCount = written.count { it },
        timestampGapFrames = timestampGapFrames,
        timestampOverlapFrames = timestampOverlapFrames,
        firstMappedFrame = firstMappedFrame,
        lastMappedFrame = lastMappedFrame,
    )
}

internal fun firstContiguousPcmFrameRange(
    written: BooleanArray,
    maxLeadingGapFrames: Int,
): PcmFrameRange? {
    val firstFrame = written.indexOfFirst { it }
    if (firstFrame < 0 || firstFrame > maxLeadingGapFrames) return null

    var endFrame = firstFrame + 1
    while (endFrame < written.size && written[endFrame]) endFrame++
    return PcmFrameRange(firstFrame, endFrame)
}

internal fun resolvePcmChunkStartFrame(
    timestampFrame: Long,
    previousEndFrame: Long?,
    appendSequentially: Boolean,
): Long = if (appendSequentially && previousEndFrame != null) {
    previousEndFrame
} else {
    timestampFrame
}
