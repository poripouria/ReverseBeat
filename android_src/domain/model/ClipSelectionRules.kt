package com.reversebeat.domain.model

object ClipSelectionRules {
    fun isValid(clip: ClipInfo, songDurationSec: Float): Boolean =
        songDurationSec.isFinite() &&
            songDurationSec > 0f &&
            clip.startSec.isFinite() &&
            clip.startSec >= 0f &&
            clip.endSec.isFinite() &&
            clip.endSec > clip.startSec &&
            clip.durationSec.isFinite() &&
            clip.durationSec == GameRules.CHALLENGE_CLIP_DURATION_SEC &&
            clip.endSec <= songDurationSec &&
            clip.startSec + clip.durationSec <= songDurationSec

    fun reposition(
        clip: ClipInfo,
        startSec: Float,
        songDurationSec: Float,
    ): ClipInfo? {
        if (!clip.durationSec.isFinite() || clip.durationSec <= 0f) return null
        if (!songDurationSec.isFinite() || songDurationSec < clip.durationSec) return null
        if (!startSec.isFinite()) return null
        val maxStart = songDurationSec - clip.durationSec
        val start = startSec.coerceIn(0f, maxStart)
        return clip.copy(
            startSec = start,
            endSec = start + clip.durationSec,
        )
    }
}
