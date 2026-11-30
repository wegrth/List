package com.example.nbook.data

import com.example.nbook.data.ai.WavFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** WAV 44 字节头单测（契约 §22.3 WavChunkRecorder） */
class WavHeaderTest {
    private val pcmBytes = 128000

    @Test
    fun header_is44BytesWithRiffWaveDataTags() {
        val header = WavFormat.header(pcmBytes)
        assertEquals(44, header.size)
        assertEquals("RIFF", ascii(header, 0, 4))
        assertEquals("WAVE", ascii(header, 8, 4))
        assertEquals("fmt ", ascii(header, 12, 4))
        assertEquals("data", ascii(header, 36, 4))
    }

    @Test
    fun riffChunkSizeAndDataSize_matchPcmBytes() {
        val buffer = ByteBuffer.wrap(WavFormat.header(pcmBytes)).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(36 + pcmBytes, buffer.getInt(4))
        assertEquals(pcmBytes, buffer.getInt(40))
    }

    @Test
    fun fmtChunk_describes16kMono16bit() {
        val buffer = ByteBuffer.wrap(WavFormat.header(pcmBytes)).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(16, buffer.getInt(16))
        assertEquals(1, buffer.getShort(20).toInt())
        assertEquals(1, buffer.getShort(22).toInt())
        assertEquals(16000, buffer.getInt(24))
        assertEquals(32000, buffer.getInt(28))
        assertEquals(2, buffer.getShort(32).toInt())
        assertEquals(16, buffer.getShort(34).toInt())
    }

    private fun ascii(bytes: ByteArray, offset: Int, length: Int): String =
        String(bytes, offset, length, Charsets.US_ASCII)
}
