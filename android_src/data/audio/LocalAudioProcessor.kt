// ─────────────────────────────────────────────────────────────────────────────
// data/audio/LocalAudioProcessor.kt
// On-device audio processing — fallback when Python backend is unreachable.
// Handles WAV read/write and raw PCM reversal entirely in Kotlin.
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.data.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.AudioFormat
import android.util.Log
import com.reversebeat.BuildConfig
import com.reversebeat.domain.model.AnalysisResult
import com.reversebeat.domain.model.ClipInfo
import com.reversebeat.domain.model.GameRules
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object LocalAudioProcessor {

    private const val DEFAULT_CLIP_DURATION_SEC = GameRules.CHALLENGE_CLIP_DURATION_SEC
    private const val MAX_ANALYSIS_DURATION_SEC = 4f * 60f
    private const val MAX_INITIAL_PTS_GAP_SEC = 0.25f
    private const val MP3_DECODE_CONTEXT_US = 250_000L
    private const val MP3_MIN_SEEK_PREROLL_US = 75_000L

    private data class VocalCandidate(
        val startSec: Float,
        val score: Float,
        val energy: Float,
    )

    internal data class PcmData(
        val pcm: ShortArray,
        val sampleRate: Int,
        val channels: Int,
        val mappedFrameCount: Int,
        val firstMappedFrame: Int?,
        val lastMappedFrame: Int?,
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
        durationSec: Float = DEFAULT_CLIP_DURATION_SEC,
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
        durationSec: Float = DEFAULT_CLIP_DURATION_SEC,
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
        durationSec: Float = DEFAULT_CLIP_DURATION_SEC,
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
        require(clipDurationSec.isFinite() && clipDurationSec == DEFAULT_CLIP_DURATION_SEC) {
            "Game clips must be exactly eight seconds"
        }
        require(durationFromMeta >= clipDurationSec) {
            "Audio is shorter than the required eight-second clip"
        }
        val durationSec = durationFromMeta
        val maxStartSec = (durationSec - clipDurationSec).coerceAtLeast(0f)

        fun makeClip(startSec: Float): ClipInfo {
            val start = startSec.coerceIn(0f, maxStartSec)
            return ClipInfo(
                startSec = start,
                endSec = start + clipDurationSec,
                durationSec = clipDurationSec,
                confidence = 0f,
                vocalEnergy = 0f,
            )
        }

        val best = makeClip(0f)
        return AnalysisResult(
            jobId = "fallback",
            songDuration = durationSec,
            bestClip = best,
            alternatives = listOf(
                makeClip(maxStartSec * 0.5f),
                makeClip(maxStartSec),
            ),
            analysisSuccessful = false,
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
        require(clipDurationSec.isFinite() && clipDurationSec == DEFAULT_CLIP_DURATION_SEC) {
            "Game clips must be exactly eight seconds"
        }
        val (_, durationFromMeta) = readAudioMeta(inputFile)
        require(durationFromMeta >= clipDurationSec) {
            "Audio is shorter than the required eight-second clip"
        }
        val maxDecodeDuration = durationFromMeta.coerceAtMost(MAX_ANALYSIS_DURATION_SEC)
        val data = decodeToPcm(
            inputFile,
            startSec = 0f,
            maxDurationSec = maxDecodeDuration,
            requireExact = false,
        )
        val pcm = data.pcm
        val sampleRate = data.sampleRate
        val channels = data.channels

        require(pcm.isNotEmpty() && pcm.size % channels == 0) {
            "Decoded audio is empty or not frame-aligned"
        }
        val mono = ShortArray(pcm.size / channels) { frame ->
            var sum = 0
            for (channel in 0 until channels) sum += pcm[frame * channels + channel].toInt()
            (sum / channels).toShort()
        }
        val decodedFrames = mono.size
        val durationSec = durationFromMeta
        val clipFrames = (clipDurationSec * sampleRate).toInt()
        val maxStartFrame = decodedFrames - clipFrames
        require(maxStartFrame >= 0) {
            "Decoded audio is shorter than the required eight-second clip"
        }

        val searchStartFrame = maxOf(
            minOf(maxStartFrame, sampleRate * 5),
            minOf(maxStartFrame, (durationSec * 0.08f * sampleRate).toInt()),
        )
        val searchEndFrame = minOf(maxStartFrame, (durationSec * 0.82f * sampleRate).toInt())
        val strideFrames = sampleRate
        val windowStats = mutableListOf<Triple<Int, Float, Float>>()
        var startFrame = 0
        while (startFrame <= maxStartFrame) {
            windowStats += Triple(
                startFrame,
                rmsNorm(mono, startFrame, startFrame + clipFrames),
                zcrNorm(mono, startFrame, startFrame + clipFrames),
            )
            if (maxStartFrame - startFrame < strideFrames) break
            startFrame += strideFrames
        }
        if (windowStats.lastOrNull()?.first != maxStartFrame) {
            windowStats += Triple(
                maxStartFrame,
                rmsNorm(mono, maxStartFrame, maxStartFrame + clipFrames),
                zcrNorm(mono, maxStartFrame, maxStartFrame + clipFrames),
            )
        }

        val energyThreshold = percentile(windowStats.map { it.second }, 35f)

        val candidates = mutableListOf<VocalCandidate>()
        for ((candidateStartFrame, rms, zcr) in windowStats) {
            if (
                candidateStartFrame in searchStartFrame..searchEndFrame &&
                energyThreshold > 0f &&
                rms >= energyThreshold * 0.75f
            ) {
                    val zcrScore = (1f - (abs(zcr - 0.08f) / 0.08f)).coerceIn(0f, 1f)
                    val energyScore = (rms / (energyThreshold * 1.8f + 1e-6f)).coerceIn(0f, 1f)
                    val startSec = candidateStartFrame.toFloat() / sampleRate
                    val positionRatio = startSec / durationSec
                    val positionScore = when {
                        positionRatio < 0.12f -> 0.55f
                        positionRatio <= 0.75f -> 1f
                        else -> 0.7f
                    }
                    val score = 0.55f * energyScore + 0.30f * zcrScore + 0.15f * positionScore
                    candidates += VocalCandidate(startSec = startSec, score = score, energy = rms)
            }
        }

        val ranked = if (candidates.isEmpty()) {
            listOf(
                VocalCandidate(
                    startSec = 0f,
                    score = 0f,
                    energy = windowStats.maxOfOrNull { it.second } ?: 0f,
                )
            )
        } else {
            dedupeByGap(candidates.sortedByDescending { it.score }, minGapSec = 8f)
        }

        fun toClip(candidate: VocalCandidate): ClipInfo {
            val start = candidate.startSec.coerceIn(0f, maxStartFrame.toFloat() / sampleRate)
            return ClipInfo(
                startSec = start,
                endSec = start + clipDurationSec,
                durationSec = clipDurationSec,
                confidence = 0f,
                vocalEnergy = candidate.energy,
            )
        }

        val best = toClip(ranked.first())
        return AnalysisResult(
            jobId = "local",
            songDuration = durationSec,
            bestClip = best,
            alternatives = ranked.drop(1).take(4).map(::toClip),
            analysisSuccessful = false,
            suggestionsAvailable = true,
            analysisMessage =
                "پیشنهادهای روی گوشی تقریبی هستند و تشخیص قابل‌اعتماد وکال نیستند؛ " +
                    "پیش‌نمایش کنید یا بخش را دستی انتخاب کنید.",
        )
    }

    /**
     * Reverses an existing WAV or any decodable file. Simple single-pass.
     */
    fun reverseWav(inputFile: File, outputFile: File) {
        val (_, durationSec) = readAudioMeta(inputFile)
        require(durationSec > 0f) { "Audio duration is unavailable" }
        val data = decodeToPcm(inputFile, startSec = 0f, maxDurationSec = durationSec, requireExact = false)
        val reversed = reversePcm(data.pcm, data.channels)
        val normalized = normalizePcm(reversed)
        writeWav(normalized, outputFile, sampleRate = data.sampleRate, channels = data.channels)
    }

    // ── Decode via MediaCodec ─────────────────────────────────────────────────

    internal fun decodeToPcm(
        file: File,
        startSec: Float,
        maxDurationSec: Float,
        requireExact: Boolean = true,
    ): PcmData {
        require(file.isFile && file.length() > 0L) { "Audio file is missing or empty" }
        require(startSec.isFinite() && startSec >= 0f) { "Clip start must be finite and non-negative" }
        require(maxDurationSec.isFinite() && maxDurationSec > 0f) {
            "Clip duration must be finite and positive"
        }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var codecStarted = false
        try {
            extractor.setDataSource(file.absolutePath)

            var trackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(i)
                if (candidate.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    trackIndex = i
                    inputFormat = candidate
                    break
                }
            }
            val format = checkNotNull(inputFormat) { "No audio track found in ${file.name}" }
            val inputSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val inputChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            require(inputSampleRate > 0 && inputChannels > 0) { "Invalid audio track format" }
            val mime = checkNotNull(format.getString(MediaFormat.KEY_MIME)) { "Missing audio MIME type" }
            val isMp3 = mime == "audio/mpeg"
            val trackDurationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                null
            }
            val startUs = (startSec.toDouble() * 1_000_000.0).roundToLong()
            val endUs = ((startSec.toDouble() + maxDurationSec) * 1_000_000.0).roundToLong()
            if (requireExact) {
                trackDurationUs?.let { durationUs ->
                    val oneSampleUs = 1_000_000L / inputSampleRate
                    require(startUs < durationUs && endUs <= durationUs + oneSampleUs) {
                        "Requested clip extends beyond the audio duration"
                    }
                }
            }

            val decodeWindow = expandedDecodeWindowUs(
                requestedStartUs = startUs,
                requestedEndUs = endUs,
                trackDurationUs = trackDurationUs,
                prerollUs = if (isMp3) MP3_DECODE_CONTEXT_US else 0L,
            )
            extractor.selectTrack(trackIndex)
            var seekTargetUs = decodeWindow.startUs
            var seekSampleTimeUs: Long
            val seekMode = if (isMp3) {
                MediaExtractor.SEEK_TO_PREVIOUS_SYNC
            } else {
                MediaExtractor.SEEK_TO_CLOSEST_SYNC
            }
            do {
                extractor.seekTo(seekTargetUs, seekMode)
                seekSampleTimeUs = extractor.sampleTime
                require(seekSampleTimeUs >= 0L) {
                    "No audio samples at the requested start time"
                }
                val earliestAcceptableSampleUs =
                    (startUs - MP3_MIN_SEEK_PREROLL_US).coerceAtLeast(0L)
                if (
                    !isMp3 ||
                    seekSampleTimeUs <= earliestAcceptableSampleUs ||
                    seekTargetUs == 0L
                ) {
                    break
                }
                val earlierTargetUs =
                    (seekTargetUs - (seekSampleTimeUs - earliestAcceptableSampleUs))
                        .coerceAtLeast(0L)
                if (earlierTargetUs >= seekTargetUs) break
                seekTargetUs = earlierTargetUs
            } while (true)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()
            codecStarted = true

            val chunks = mutableListOf<DecodedPcmChunk>()
            var outputSampleRate = inputSampleRate
            var outputChannels = inputChannels
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var encoderDelayFrames = 0
            var encoderPaddingFrames = 0
            var sawOutputFormat = false
            var firstInputSampleTimeUs: Long? = null
            var inputDone = false
            var outputDone = false
            val bufferInfo = MediaCodec.BufferInfo()

            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10_000L)
                    if (inputIndex >= 0) {
                        val inputBuffer = checkNotNull(codec.getInputBuffer(inputIndex)) {
                            "Decoder returned a missing input buffer"
                        }
                        inputBuffer.clear()
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        val sampleTimeUs = extractor.sampleTime
                        if (
                            sampleSize < 0 ||
                            sampleTimeUs < 0L ||
                            sampleTimeUs >= decodeWindow.endUs
                        ) {
                            codec.queueInputBuffer(
                                inputIndex, 0, 0, 0L,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputDone = true
                        } else {
                            if (firstInputSampleTimeUs == null) {
                                firstInputSampleTimeUs = sampleTimeUs
                            }
                            codec.queueInputBuffer(inputIndex, 0, sampleSize, sampleTimeUs, 0)
                            extractor.advance()
                        }
                    }
                }

                when (val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outputFormat = codec.outputFormat
                        val changedRate = outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        val changedChannels = outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        require(changedRate > 0 && changedChannels > 0) {
                            "Decoder returned an invalid PCM output format"
                        }
                        if (chunks.isNotEmpty()) {
                            require(changedRate == outputSampleRate && changedChannels == outputChannels) {
                                "Decoder changed PCM rate or channel count during output"
                            }
                        }
                        outputSampleRate = changedRate
                        outputChannels = changedChannels
                        if (outputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                        if (outputFormat.containsKey(MediaFormat.KEY_ENCODER_DELAY)) {
                            encoderDelayFrames =
                                outputFormat.getInteger(MediaFormat.KEY_ENCODER_DELAY)
                        }
                        if (outputFormat.containsKey(MediaFormat.KEY_ENCODER_PADDING)) {
                            encoderPaddingFrames =
                                outputFormat.getInteger(MediaFormat.KEY_ENCODER_PADDING)
                        }
                        sawOutputFormat = true
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (outputIndex >= 0) {
                        try {
                            if (bufferInfo.size > 0 && bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                require(sawOutputFormat) {
                                    "Decoder produced PCM before announcing its output format"
                                }
                                val outputBuffer = checkNotNull(codec.getOutputBuffer(outputIndex)) {
                                    "Decoder returned a missing output buffer"
                                }.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                                outputBuffer.position(bufferInfo.offset)
                                outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                val pcmSamples = decodePcmBuffer(
                                    outputBuffer.slice().order(ByteOrder.LITTLE_ENDIAN),
                                    pcmEncoding,
                                    outputChannels,
                                )
                                if (pcmSamples.isNotEmpty()) {
                                    chunks += DecodedPcmChunk(
                                        timestampUs = bufferInfo.presentationTimeUs,
                                        sampleRate = outputSampleRate,
                                        channels = outputChannels,
                                        samples = pcmSamples,
                                    )
                                }
                            }
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputDone = true
                            }
                        } finally {
                            codec.releaseOutputBuffer(outputIndex, false)
                        }
                    }
                }
            }
            require(chunks.isNotEmpty()) { "No decoded audio samples" }
            require(sawOutputFormat) { "Decoder did not announce a PCM output format" }

            val startFrame = (startSec.toDouble() * outputSampleRate).roundToLong()
            val requestedFrames = (maxDurationSec.toDouble() * outputSampleRate).roundToInt()
            val mapping = mapDecodedPcmChunks(
                chunks = chunks,
                startFrame = startFrame,
                requestedFrames = requestedFrames,
                sampleRate = outputSampleRate,
                channels = outputChannels,
                appendSequentially = isMp3,
            )
            val result = mapping.samples
            val written = mapping.written

            val maximumLeadingGapFrames =
                (outputSampleRate * MAX_INITIAL_PTS_GAP_SEC).roundToInt()
            val decodedRange =
                firstContiguousPcmFrameRange(written, maximumLeadingGapFrames)
            if (BuildConfig.DEBUG) {
                Log.d(
                    "LocalAudioProcessor",
                    "PCM decode: durationUs=$trackDurationUs, inputRate=$inputSampleRate, " +
                        "inputChannels=$inputChannels, outputRate=$outputSampleRate, " +
                        "outputChannels=$outputChannels, requestedUs=[$startUs,$endUs), " +
                        "decodeWindowUs=[${decodeWindow.startUs},${decodeWindow.endUs}), " +
                        "seekTargetUs=$seekTargetUs, seekSampleTimeUs=$seekSampleTimeUs, " +
                        "startFrame=$startFrame, requestedFrames=$requestedFrames, " +
                        "firstInputPtsUs=$firstInputSampleTimeUs, " +
                        "firstOutputPtsUs=${chunks.firstOrNull()?.timestampUs}, " +
                        "lastOutputPtsUs=${chunks.lastOrNull()?.timestampUs}, " +
                        "buffers=${chunks.size}, decodedFrames=${mapping.decodedFrameCount}, " +
                        "firstBufferSamples=${chunks.firstOrNull()?.samples?.size}, " +
                        "lastBufferSamples=${chunks.lastOrNull()?.samples?.size}, " +
                        "firstBufferFrames=${chunks.firstOrNull()?.samples?.size?.div(outputChannels)}, " +
                        "lastBufferFrames=${chunks.lastOrNull()?.samples?.size?.div(outputChannels)}, " +
                        "mappedFrames=${mapping.mappedFrameCount}, " +
                        "mappedRange=${mapping.firstMappedFrame}..${mapping.lastMappedFrame}, " +
                        "timestampGapFrames=${mapping.timestampGapFrames}, " +
                        "timestampOverlapFrames=${mapping.timestampOverlapFrames}, " +
                        "encoderDelayFrames=$encoderDelayFrames, " +
                        "encoderPaddingFrames=$encoderPaddingFrames, " +
                        "contiguousRange=$decodedRange",
                )
            }
            if (decodedRange == null) {
                if (BuildConfig.DEBUG) {
                    Log.e(
                        "LocalAudioProcessor",
                        "PCM extraction rejected: reason=NO_CONTIGUOUS_PCM_IN_RANGE, " +
                            "mime=$mime, pcmEncoding=$pcmEncoding, seekSampleTimeUs=$seekSampleTimeUs",
                    )
                }
            }
            require(decodedRange != null) { "No decoded samples in the requested range" }
            val decodedFrames = decodedRange.endFrameExclusive
            val contiguousFrames = decodedFrames - decodedRange.startFrame
            if (contiguousFrames < requestedFrames) {
                val nextDecodedFrame = (decodedFrames until requestedFrames)
                    .firstOrNull { written[it] }
                val chunkSummary = (chunks.take(4) + chunks.takeLast(4))
                    .joinToString { "${it.timestampUs}:${it.samples.size / outputChannels}" }
                if (BuildConfig.DEBUG) {
                    Log.w(
                        "LocalAudioProcessor",
                        "PCM extraction rejected: reason=SHORT_CONTIGUOUS_RANGE, " +
                            "mime=$mime, sampleRate=$outputSampleRate, " +
                            "startUs=$startUs, endUs=$endUs, " +
                            "firstDecodedFrame=${decodedRange.startFrame}, " +
                            "endFrame=$decodedFrames, contiguousFrames=$contiguousFrames, " +
                            "nextDecodedFrame=$nextDecodedFrame, " +
                            "mappedFrames=${mapping.mappedFrameCount}, " +
                            "requestedFrames=$requestedFrames, buffers=${chunks.size}, " +
                            "chunkPtsFrames=$chunkSummary",
                    )
                }
            }
            if (requireExact) {
                require(contiguousFrames == requestedFrames) {
                    "Requested clip duration is not available at the decoded sample rate: " +
                        "found $contiguousFrames contiguous frames in range " +
                        "${decodedRange.startFrame}..$decodedFrames, " +
                        "$requestedFrames frames requested"
                }
                return PcmData(
                    pcm = result,
                    sampleRate = outputSampleRate,
                    channels = outputChannels,
                    mappedFrameCount = mapping.mappedFrameCount,
                    firstMappedFrame = mapping.firstMappedFrame,
                    lastMappedFrame = mapping.lastMappedFrame,
                )
            }
            require(decodedFrames > 0) { "No decoded samples in the requested range" }
            return PcmData(
                pcm = result.copyOf(decodedFrames * outputChannels),
                sampleRate = outputSampleRate,
                channels = outputChannels,
                mappedFrameCount = mapping.mappedFrameCount,
                firstMappedFrame = mapping.firstMappedFrame,
                lastMappedFrame = mapping.lastMappedFrame,
            )
        } finally {
            try {
                if (codecStarted) codec?.stop()
            } finally {
                try {
                    codec?.release()
                } finally {
                    extractor.release()
                }
            }
        }
    }

    private fun decodePcmBuffer(buffer: ByteBuffer, encoding: Int, channels: Int): ShortArray {
        require(channels > 0) { "Invalid decoder channel count" }
        val bytesPerSample = when (encoding) {
            AudioFormat.ENCODING_PCM_8BIT -> 1
            AudioFormat.ENCODING_PCM_16BIT -> 2
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
            AudioFormat.ENCODING_PCM_32BIT,
            AudioFormat.ENCODING_PCM_FLOAT -> 4
            else -> error("Unsupported decoder PCM encoding: $encoding")
        }
        require(buffer.remaining() % (bytesPerSample * channels) == 0) {
            "Decoder PCM buffer is not frame-aligned"
        }
        val samples = ShortArray(buffer.remaining() / bytesPerSample)
        for (index in samples.indices) {
            val value = when (encoding) {
                AudioFormat.ENCODING_PCM_8BIT -> ((buffer.get().toInt() and 0xff) - 128) shl 8
                AudioFormat.ENCODING_PCM_16BIT -> buffer.short.toInt()
                AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                    val raw = (buffer.get().toInt() and 0xff) or
                        ((buffer.get().toInt() and 0xff) shl 8) or
                        (buffer.get().toInt() shl 16)
                    raw shr 8
                }
                AudioFormat.ENCODING_PCM_32BIT -> buffer.int shr 16
                AudioFormat.ENCODING_PCM_FLOAT -> {
                    val normalized = buffer.float.coerceIn(-1f, 1f)
                    (normalized * Short.MAX_VALUE).roundToInt()
                }
                else -> error("Unsupported decoder PCM encoding: $encoding")
            }
            samples[index] = value.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return samples
    }

    // ── PCM manipulation ──────────────────────────────────────────────────────

    private fun reversePcm(pcm: ShortArray, channels: Int): ShortArray {
        require(channels > 0 && pcm.size % channels == 0) { "PCM data is not frame-aligned" }
        val result = pcm.copyOf()
        val frameSize = channels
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
        require(channels > 0 && pcm.size % channels == 0) { "PCM data is not frame-aligned" }
        val frameSize = channels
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
        val mix = 0.28f
        for (frame in delayFrames until output.size / frameSize) {
            for (channel in 0 until frameSize) {
                val index = frame * frameSize + channel
                val wet = output[index - delayFrames * frameSize].toInt()
                val dry = output[index].toInt()
                val mixed = (dry + (wet * mix)).toInt()
                output[index] =
                    mixed.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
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
            sr to durationSec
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
        require(sampleRate > 0 && channels in 1..0xffff) { "Invalid WAV format" }
        require(bitsPerSample == 16 && pcm.isNotEmpty() && pcm.size % channels == 0) {
            "WAV data must contain complete 16-bit PCM frames"
        }
        val dataSizeLong = pcm.size.toLong() * (bitsPerSample / 8)
        require(dataSizeLong <= Int.MAX_VALUE.toLong() - 36L) {
            "WAV data exceeds the supported RIFF size limit"
        }
        val dataSize = dataSizeLong.toInt()
        val totalSize = 36 + dataSize
        val blockAlign = channels * bitsPerSample / 8
        val byteRate = sampleRate.toLong() * blockAlign
        require(byteRate <= Int.MAX_VALUE) { "WAV byte rate exceeds the supported range" }

        RandomAccessFile(outputFile, "rw").use { raf ->
            raf.setLength(0L)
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
            writeInt(byteRate.toInt())                          // byte rate
            writeShort(blockAlign)                              // block align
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
