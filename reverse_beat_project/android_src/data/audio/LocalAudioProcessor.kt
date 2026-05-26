// ─────────────────────────────────────────────────────────────────────────────
// data/audio/LocalAudioProcessor.kt
// On-device audio processing — fallback when Python backend is unreachable.
// Handles WAV read/write and raw PCM reversal entirely in Kotlin.
// ─────────────────────────────────────────────────────────────────────────────
package com.reversebeat.data.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

object LocalAudioProcessor {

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
        val pcm = decodeToPcm(inputFile, startSec, durationSec)
        val reversed = reversePcm(pcm)
        val normalized = normalizePcm(reversed)
        writeWav(normalized, outputFile, sampleRate = 44100, channels = 1)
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
        val pcm = decodeToPcm(inputFile, startSec, durationSec)
        val normalized = normalizePcm(pcm)
        writeWav(normalized, outputFile, sampleRate = 44100, channels = 1)
    }

    /**
     * Reverses an existing WAV or any decodable file. Simple single-pass.
     */
    fun reverseWav(inputFile: File, outputFile: File) {
        val pcm = decodeToPcm(inputFile, startSec = 0f, maxDurationSec = 60f)
        val reversed = reversePcm(pcm)
        val normalized = normalizePcm(reversed)
        writeWav(normalized, outputFile, sampleRate = 44100, channels = 1)
    }

    // ── Decode via MediaCodec ─────────────────────────────────────────────────

    private fun decodeToPcm(
        file: File,
        startSec: Float,
        maxDurationSec: Float,
    ): ShortArray {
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
        return result
    }

    // ── PCM manipulation ──────────────────────────────────────────────────────

    private fun reversePcm(pcm: ShortArray): ShortArray {
        val result = pcm.copyOf()
        var left = 0
        var right = result.size - 1
        while (left < right) {
            val tmp = result[left]
            result[left] = result[right]
            result[right] = tmp
            left++
            right--
        }
        return result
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
