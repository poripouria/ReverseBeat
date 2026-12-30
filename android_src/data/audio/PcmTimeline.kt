package com.reversebeat.data.audio

internal data class PcmFrameRange(
    val startFrame: Int,
    val endFrameExclusive: Int,
)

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
