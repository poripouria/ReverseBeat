package com.reversebeat.data.audio

import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.reversebeat.data.remote.AnalysisResponse
import com.reversebeat.data.remote.AudioApiService
import com.reversebeat.data.remote.HealthResponse
import com.reversebeat.data.repository.AudioRepository
import com.reversebeat.domain.usecase.ClipAndReverseUseCase
import kotlinx.coroutines.runBlocking
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.RandomAccessFile

@RunWith(AndroidJUnit4::class)
class LocalAudioProcessorMp3Test {
    @Test
    fun gameClipUseCaseExtractsExactStereoFramesAtMultipleMp3Positions() = runBlocking {
        // This generated silent MPEG-1 Layer III stream contains no third-party audio.
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val input = File(context.cacheDir, "synthetic_silence.mp3")
        instrumentation.context.assets.open("synthetic_silence.mp3").use { asset ->
            input.outputStream().use(asset::copyTo)
        }

        try {
            val extractor = MediaExtractor()
            val sourceFormat: MediaFormat
            try {
                extractor.setDataSource(input.absolutePath)
                val audioTrack = (0 until extractor.trackCount).firstOrNull { index ->
                    extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
                        ?.startsWith("audio/") == true
                } ?: error("MP3 fixture has no audio track")
                sourceFormat = extractor.getTrackFormat(audioTrack)
            } finally {
                extractor.release()
            }

            val sourceRate = sourceFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val sourceChannels = sourceFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val sourceDurationUs = sourceFormat.getLong(MediaFormat.KEY_DURATION)
            assertEquals("audio/mpeg", sourceFormat.getString(MediaFormat.KEY_MIME))
            assertEquals(2, sourceChannels)
            assertTrue(sourceRate > 0)
            assertTrue(sourceDurationUs >= 10_000_000L)

            val useCase = ClipAndReverseUseCase(
                AudioRepository(context, UnusedAudioApiService),
            )
            for (startSec in listOf(0f, 1f, 4f)) {
                val decoded = LocalAudioProcessor.decodeToPcm(
                    file = input,
                    startSec = startSec,
                    maxDurationSec = 6f,
                )
                assertEquals(6L * decoded.sampleRate, decoded.mappedFrameCount.toLong())
                assertEquals(0, decoded.firstMappedFrame)
                assertEquals(6L * decoded.sampleRate - 1, decoded.lastMappedFrame?.toLong())

                val outputPath = useCase(
                    songUri = Uri.fromFile(input),
                    startSec = startSec,
                    durationSec = 6f,
                )
                val output = File(outputPath)
                try {
                    RandomAccessFile(output, "r").use { wav ->
                        wav.seek(22)
                        val channels = readLittleEndianShort(wav)
                        val sampleRate = readLittleEndianInt(wav)
                        wav.seek(34)
                        val bitsPerSample = readLittleEndianShort(wav)
                        wav.seek(40)
                        val dataBytes = readLittleEndianInt(wav)

                        assertEquals(2, channels)
                        assertEquals(sourceRate, sampleRate)
                        assertEquals(16, bitsPerSample)
                        assertEquals(6L * sampleRate, dataBytes / (channels * 2).toLong())
                        assertEquals(0, dataBytes % (channels * 2))

                        val pcm = ByteArray(dataBytes)
                        wav.readFully(pcm)
                        assertTrue("Synthetic silence fixture decoded non-silence", pcm.all { it == 0.toByte() })
                    }
                } finally {
                    output.delete()
                }
            }
        } finally {
            input.delete()
        }
    }

    private fun readLittleEndianShort(file: RandomAccessFile): Int {
        val low = file.readUnsignedByte()
        val high = file.readUnsignedByte()
        return low or (high shl 8)
    }

    private fun readLittleEndianInt(file: RandomAccessFile): Int {
        val b0 = file.readUnsignedByte()
        val b1 = file.readUnsignedByte()
        val b2 = file.readUnsignedByte()
        val b3 = file.readUnsignedByte()
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }
}

private object UnusedAudioApiService : AudioApiService {
    override suspend fun analyzeSong(file: MultipartBody.Part): AnalysisResponse =
        error("Not used by clip extraction")

    override suspend fun clipAndReverse(
        file: MultipartBody.Part,
        startSec: Float,
        durationSec: Float,
    ): ResponseBody = error("Not used by local clip extraction")

    override suspend fun reverseRecording(file: MultipartBody.Part): ResponseBody =
        error("Not used by clip extraction")

    override suspend fun health(): HealthResponse = error("Not used by clip extraction")
}
