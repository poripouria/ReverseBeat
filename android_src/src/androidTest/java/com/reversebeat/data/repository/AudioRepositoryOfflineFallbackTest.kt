package com.reversebeat.data.repository

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.reversebeat.data.remote.AnalysisResponse
import com.reversebeat.data.remote.AudioApiService
import com.reversebeat.data.remote.ClipDto
import com.reversebeat.data.remote.HealthResponse
import kotlinx.coroutines.runBlocking
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(AndroidJUnit4::class)
class AudioRepositoryOfflineFallbackTest {
    @Test
    fun songAnalysisUsesOnDeviceSuggestionsWithoutCallingBackend() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val input = File(context.cacheDir, "offline-fallback-test.wav")
        writeSilentWave(input, sampleRate = 44_100, channels = 1, durationSeconds = 8)

        try {
            val result = AudioRepository(context, UnreachableAudioApiService)
                .analyzeSong(Uri.fromFile(input))

            assertFalse(result.analysisSuccessful)
            assertTrue(result.suggestionsAvailable)
            assertEquals(8f, result.songDuration, 0.05f)
            assertEquals(6f, requireNotNull(result.bestClip).durationSec, 0f)
            assertEquals("local", result.jobId)
            assertTrue(result.analysisMessage.orEmpty().contains("تقریبی"))
        } finally {
            input.delete()
        }
    }

    private fun writeSilentWave(
        file: File,
        sampleRate: Int,
        channels: Int,
        durationSeconds: Int,
    ) {
        val dataSize = sampleRate * channels * 2 * durationSeconds
        val wave = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        wave.put("RIFF".toByteArray(Charsets.US_ASCII))
        wave.putInt(36 + dataSize)
        wave.put("WAVEfmt ".toByteArray(Charsets.US_ASCII))
        wave.putInt(16)
        wave.putShort(1)
        wave.putShort(channels.toShort())
        wave.putInt(sampleRate)
        wave.putInt(sampleRate * channels * 2)
        wave.putShort((channels * 2).toShort())
        wave.putShort(16)
        wave.put("data".toByteArray(Charsets.US_ASCII))
        wave.putInt(dataSize)
        file.writeBytes(wave.array())
    }
}

private object UnreachableAudioApiService : AudioApiService {
    override suspend fun analyzeSong(file: MultipartBody.Part): AnalysisResponse =
        error("Offline song analysis must not call the backend")

    override suspend fun clipAndReverse(
        file: MultipartBody.Part,
        startSec: Float,
        durationSec: Float,
    ): ResponseBody = error("Not used in this test")

    override suspend fun reverseRecording(file: MultipartBody.Part): ResponseBody =
        error("Not used in this test")

    override suspend fun health(): HealthResponse = error("Not used in this test")
}
