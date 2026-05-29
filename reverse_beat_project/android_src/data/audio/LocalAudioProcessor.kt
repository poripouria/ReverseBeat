// ─────────────────────────────────────────────────────────────────────────────
// data/audio/LocalAudioProcessor.kt
// On-device audio processing — fallback when Python backend is unreachable.
// Handles WAV read/write and raw PCM reversal entirely in Kotlin.
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.data.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.reversebeat.domain.model.AnalysisResult
import com.reversebeat.domain.model.ClipInfo
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

object LocalAudioProcessor {

    private const val DEFAULT_CLIP_DURATION_SEC = 6f
    private const val MAX_ANALYSIS_DURATION_SEC = 4f * 60f

    private data class VocalCandidate(
        val startSec: Float,
        val score: Float,
        val energy: Float,
    )

    private data class PcmData(
        val pcm: ShortArray,
        val sampleRate: Int,
        val channels: Int,
    )

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Extracts [durationSec] seconds of audio from [inputFile] starting at
     * [startSec], reverses the PCM data, and writes a WAV to [outputFile].
     * Works on MP3/AAC/WAV — decodes via MediaCodec.
     */
    fun clipAndReverse(
        inputFile: File,
        outputFile: File,
        startSec: Float,
        durationSec: Float = 6f,
    ) {
        val data = decodeToPcm(inputFile, startSec, durationSec)
        val reversed = reversePcm(data.pcm, data.channels)
        val obfuscated = applyReverseMask(reversed, data.sampleRate, data.channels)
        val normalized = normalizePcm(obfuscated)
        writeWav(normalized, outputFile, sampleRate = data.sampleRate, channels = data.channels)
    }

    /**
     * Same as clipAndReverse, but without the masking filter.
     */
    fun clipAndReverseRaw(
        inputFile: File,
        outputFile: File,
        startSec: Float,
        durationSec: Float = 6f,
    ) {
        val data = decodeToPcm(inputFile, startSec, durationSec)
        val reversed = reversePcm(data.pcm, data.channels)
        val normalized = normalizePcm(reversed)
        writeWav(normalized, outputFile, sampleRate = data.sampleRate, channels = data.channels)
    }

    /**
     * Extracts a preview clip without reversing it.
     * Used so the judge can hear each suggestion before selecting it.
     */
    fun clipPreview(
        inputFile: File,
        outputFile: File,
        startSec: Float,
        durationSec: Float = 6f,
    ) {
        val data = decodeToPcm(inputFile, startSec, durationSec)
        val normalized = normalizePcm(data.pcm)
        writeWav(normalized, outputFile, sampleRate = data.sampleRate, channels = data.channels)
    }

    /**
     * Fast fallback when full analysis times out.
     * Uses metadata only and returns heuristic windows.
     */
    fun fallbackAnalysis(
        inputFile: File,
        clipDurationSec: Float = DEFAULT_CLIP_DURATION_SEC,
    ): AnalysisResult {
        val (_, durationFromMeta) = readAudioMeta(inputFile)
        val durationSec = durationFromMeta.coerceAtLeast(clipDurationSec)
        val maxStartSec = (durationSec - clipDurationSec).coerceAtLeast(0f)

        fun makeClip(startSec: Float, confidence: Float): ClipInfo {
            val start = startSec.coerceIn(0f, maxStartSec)
            return ClipInfo(
                startSec = start,
                endSec = (start + clipDurationSec).coerceAtMost(durationSec),
                durationSec = clipDurationSec,
                confidence = confidence,
                vocalEnergy = 0f,
            )
        }

        val best = makeClip(durationSec * 0.3f, 0.40f)
        return AnalysisResult(
            jobId = "fallback",
            songDuration = durationSec,
            bestClip = best,
            alternatives = listOf(
                makeClip(durationSec * 0.45f, 0.35f),
                makeClip(durationSec * 0.60f, 0.30f),
            ),
        )
    }

    /**
     * Fully local vocal-clip analysis.
     * Uses RMS and zero-crossing features over sliding windows and returns
     * best candidate plus alternatives.
     */
    fun analyzeSong(
        inputFile: File,
        clipDurationSec: Float = DEFAULT_CLIP_DURATION_SEC,
    ): AnalysisResult {
        val (_, durationFromMeta) = readAudioMeta(inputFile)
        val maxDecodeDuration = durationFromMeta.coerceAtMost(MAX_ANALYSIS_DURATION_SEC)
        val data = decodeToPcm(inputFile, startSec = 0f, maxDurationSec = maxDecodeDuration)
        val pcm = data.pcm
        val sampleRate = data.sampleRate
        val channels = data.channels

        if (pcm.isEmpty()) {
            val best = ClipInfo(
                startSec = 0f,
                endSec = clipDurationSec,
                durationSec = clipDurationSec,
                confidence = 0.01f,
                vocalEnergy = 0f,
            )
            return AnalysisResult(
                jobId = "local",
                songDuration = 0f,
                bestClip = best,
                alternatives = emptyList(),
            )
        }

        val durationSec = (pcm.size.toFloat() / (sampleRate * channels))
            .coerceAtLeast(clipDurationSec)
        val maxStartSec = (durationSec - clipDurationSec).coerceAtLeast(0f)

        val searchStart = minOf(maxStartSec, maxOf(5f, durationSec * 0.08f))
        val searchEnd = maxOf(searchStart, minOf(maxStartSec, durationSec * 0.82f))

        val windowSize = (clipDurationSec * sampleRate * channels).toInt().coerceAtLeast(channels)
        val stepSize = (sampleRate * channels * 2).coerceAtLeast(channels) // 2 second stride

        val frames = mutableListOf<Pair<Float, Float>>() // rms, zcr
        var i = 0
        while (i + windowSize <= pcm.size) {
            val rms = rmsNorm(pcm, i, i + windowSize)
            val zcr = zcrNorm(pcm, i, i + windowSize)
            frames.add(rms to zcr)
            i += stepSize
        }

        if (frames.isEmpty()) {
            val best = ClipInfo(
                startSec = 0f,
                endSec = clipDurationSec,
                durationSec = clipDurationSec,
                confidence = 0.1f,
                vocalEnergy = 0f,
            )
            return AnalysisResult(
                jobId = "local",
                songDuration = durationSec,
                bestClip = best,
                alternatives = emptyList(),
            )
        }

        val energyThreshold = percentile(frames.map { it.first }, 35f)

        val candidates = mutableListOf<VocalCandidate>()
        var startSec = 0f
        for ((rms, zcr) in frames) {
            if (startSec in searchStart..searchEnd) {
                if (rms >= energyThreshold * 0.75f) {
                    val zcrScore = (1f - (abs(zcr - 0.08f) / 0.08f)).coerceIn(0f, 1f)
                    val energyScore = (rms / (energyThreshold * 1.8f + 1e-6f)).coerceIn(0f, 1f)
                    val positionRatio = if (durationSec <= 0f) 0.5f else startSec / durationSec
                    val positionScore = when {
                        positionRatio < 0.12f -> 0.55f
                        positionRatio <= 0.75f -> 1f
                        else -> 0.7f
                    }
                    val score = 0.55f * energyScore + 0.30f * zcrScore + 0.15f * positionScore
                    candidates += VocalCandidate(startSec = startSec, score = score, energy = rms)
                }
            }
            startSec += 1f
        }

        val ranked = if (candidates.isEmpty()) {
            listOf(
                VocalCandidate(
                    startSec = maxStartSec / 2f,
                    score = 0.25f,
                    energy = frames.maxOf { it.first },
                )
            )
        } else {
            dedupeByGap(candidates.sortedByDescending { it.score }, minGapSec = 8f)
        }

        val scoreMin = ranked.minOf { it.score }
        val scoreMax = ranked.maxOf { it.score }

        fun toClip(candidate: VocalCandidate): ClipInfo {
            val normalized = if (scoreMax - scoreMin < 1e-4f) {
                0.55f
            } else {
                ((candidate.score - scoreMin) / (scoreMax - scoreMin)).coerceIn(0f, 1f)
            }
            val confidence = (0.35f + normalized * 0.6f).coerceIn(0.35f, 0.95f)
            val start = candidate.startSec.coerceIn(0f, maxStartSec)
            return ClipInfo(
                startSec = start,
                endSec = (start + clipDurationSec).coerceAtMost(durationSec),
                durationSec = clipDurationSec,
                confidence = confidence,
                vocalEnergy = candidate.energy,
            )
        }

        val best = toClip(ranked.first())
        return AnalysisResult(
            jobId = "local",
            songDuration = durationSec,
            bestClip = best,
            alternatives = ranked.drop(1).take(4).map(::toClip),
        )
    }

    /**
     * Reverses an existing WAV or any decodable file. Simple single-pass.
     */
    fun reverseWav(inputFile: File, outputFile: File) {
        val data = decodeToPcm(inputFile, startSec = 0f, maxDurationSec = 60f)
        val reversed = reversePcm(data.pcm, data.channels)
        val normalized = normalizePcm(reversed)
        writeWav(normalized, outputFile, sampleRate = data.sampleRate, channels = data.channels)
    }

    // ── Decode via MediaCodec ─────────────────────────────────────────────────

    private fun decodeToPcm(
        file: File,
        startSec: Float,
        maxDurationSec: Float,
    ): PcmData {
        val extractor = MediaExtractor()
        extractor.setDataSource(file.absolutePath)

        // Find the first audio track
        var trackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            if (fmt.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                trackIndex = i
                format = fmt
                break
            }
        }
        checkNotNull(format) { "No audio track found in ${file.name}" }

        extractor.selectTrack(trackIndex)

        val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        } else {
            1
        }
        val mime = format.getString(MediaFormat.KEY_MIME)!!

        // Seek to start position
        val startUs = (startSec * 1_000_000L).toLong()
        val endUs = ((startSec + maxDurationSec) * 1_000_000L).toLong()
        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(format, null, null, 0)
        codec.start()

        val bufferInfo = MediaCodec.BufferInfo()
        val pcmChunks = mutableListOf<ShortArray>()
        var inputDone = false
        var outputDone = false

        while (!outputDone) {
            // Feed input
            if (!inputDone) {
                val inIdx = codec.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val buf = codec.getInputBuffer(inIdx)!!
                    val sampleSize = extractor.readSampleData(buf, 0)
                    val sampleTime = extractor.sampleTime

                    when {
                        sampleSize < 0 || sampleTime > endUs -> {
                            codec.queueInputBuffer(
                                inIdx, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        }
                        else -> {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
            }

            // Drain output
            val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
            if (outIdx >= 0) {
                if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                    outputDone = true
                }
                val outBuf = codec.getOutputBuffer(outIdx)!!
                outBuf.position(bufferInfo.offset)
                outBuf.limit(bufferInfo.offset + bufferInfo.size)

                val shorts = ShortArray(bufferInfo.size / 2)
                outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
                pcmChunks.add(shorts)

                codec.releaseOutputBuffer(outIdx, false)
            }
        }

        codec.stop()
        codec.release()
        extractor.release()

        // Flatten chunks
        val totalSize = pcmChunks.sumOf { it.size }
        val result = ShortArray(totalSize)
        var pos = 0
        for (chunk in pcmChunks) {
            chunk.copyInto(result, pos)
            pos += chunk.size
        }
        return PcmData(result, sampleRate, channels)
    }

    // ── PCM manipulation ──────────────────────────────────────────────────────

    private fun reversePcm(pcm: ShortArray, channels: Int): ShortArray {
        val result = pcm.copyOf()
        val frameSize = channels.coerceAtLeast(1)
        var left = 0
        var right = result.size - frameSize
        while (left < right) {
            for (i in 0 until frameSize) {
                val tmp = result[left + i]
                result[left + i] = result[right + i]
                result[right + i] = tmp
            }
            left += frameSize
            right -= frameSize
        }
        return result
    }

    /**
     * Make reversed audio slightly harder to recognize by applying a light
     * low-pass filter plus a short echo. Keeps pitch intact.
     */
    private fun applyReverseMask(pcm: ShortArray, sampleRate: Int, channels: Int): ShortArray {
        if (pcm.isEmpty()) return pcm
        val frameSize = channels.coerceAtLeast(1)
        val output = pcm.copyOf()

        // One-pole low-pass per channel
        val alpha = 0.18f
        val prev = FloatArray(frameSize)
        var i = 0
        while (i < output.size) {
            for (c in 0 until frameSize) {
                val idx = i + c
                if (idx >= output.size) break
                val x = output[idx].toFloat()
                val y = prev[c] + alpha * (x - prev[c])
                prev[c] = y
                output[idx] = y.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            i += frameSize
        }

        // Short echo to blur transient clarity
        val delayFrames = (sampleRate * 0.03f).toInt().coerceAtLeast(1)
        val delaySamples = delayFrames * frameSize
        val mix = 0.28f
        i = delaySamples
        while (i < output.size) {
            val wet = output[i - delaySamples].toInt()
            val dry = output[i].toInt()
            val mixed = (dry + (wet * mix)).toInt()
            output[i] = mixed.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            i += 1
        }

        return output
    }

    private fun rmsNorm(pcm: ShortArray, start: Int, end: Int): Float {
        if (end <= start) return 0f
        var sum = 0.0
        for (i in start until end) {
            val v = pcm[i].toDouble() / Short.MAX_VALUE
            sum += v * v
        }
        return sqrt(sum / (end - start)).toFloat()
    }

    private fun zcrNorm(pcm: ShortArray, start: Int, end: Int): Float {
        if (end - start <= 1) return 0f
        var crossings = 0
        var prev = pcm[start]
        for (i in start + 1 until end) {
            val cur = pcm[i]
            if ((prev >= 0 && cur < 0) || (prev < 0 && cur >= 0)) crossings++
            prev = cur
        }
        return crossings.toFloat() / (end - start - 1)
    }

    private fun percentile(values: List<Float>, percentile: Float): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.sorted()
        val idx = ((percentile.coerceIn(0f, 100f) / 100f) * (sorted.size - 1)).toInt()
        return sorted[idx]
    }

    private fun dedupeByGap(candidates: List<VocalCandidate>, minGapSec: Float): List<VocalCandidate> {
        val out = mutableListOf<VocalCandidate>()
        for (candidate in candidates) {
            val tooClose = out.any { abs(it.startSec - candidate.startSec) < minGapSec }
            if (!tooClose) out += candidate
        }
        return out
    }

    private fun readAudioMeta(file: File): Pair<Int, Float> {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            var sr = 44100
            var durationSec = 0f
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                        durationSec = fmt.getLong(MediaFormat.KEY_DURATION) / 1_000_000f
                    }
                    break
                }
            }
            sr to durationSec.coerceAtLeast(DEFAULT_CLIP_DURATION_SEC)
        } finally {
            extractor.release()
        }
    }

    private fun normalizePcm(pcm: ShortArray, targetAmplitude: Short = 28000): ShortArray {
        val peak = pcm.maxOfOrNull { kotlin.math.abs(it.toInt()) }?.toFloat() ?: 1f
        if (peak < 1f) return pcm
        val scale = targetAmplitude.toFloat() / peak
        return ShortArray(pcm.size) { i ->
            (pcm[i] * scale).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    // ── WAV writer ────────────────────────────────────────────────────────────

    private fun writeWav(
        pcm: ShortArray,
        outputFile: File,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int = 16,
    ) {
        val dataSize = pcm.size * 2
        val totalSize = 36 + dataSize

        RandomAccessFile(outputFile, "rw").use { raf ->
            fun writeInt(v: Int) = raf.write(
                ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
            )
            fun writeShort(v: Int) = raf.write(
                ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array()
            )
            fun writeString(s: String) = raf.write(s.toByteArray(Charsets.US_ASCII))

            // RIFF header
            writeString("RIFF")
            writeInt(totalSize)
            writeString("WAVE")

            // fmt chunk
            writeString("fmt ")
            writeInt(16)                          // chunk size
            writeShort(1)                          // PCM format
            writeShort(channels)
            writeInt(sampleRate)
            writeInt(sampleRate * channels * bitsPerSample / 8) // byte rate
            writeShort(channels * bitsPerSample / 8)            // block align
            writeShort(bitsPerSample)

            // data chunk
            writeString("data")
            writeInt(dataSize)

            val buf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
            pcm.forEach { buf.putShort(it) }
            raf.write(buf.array())
        }
    }
}
