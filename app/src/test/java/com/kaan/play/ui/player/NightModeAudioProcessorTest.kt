package com.kaan.play.ui.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random

class NightModeAudioProcessorTest {

    private fun configured(encoding: Int, channels: Int, rate: Int = 48_000, enabled: Boolean = false) =
        NightModeAudioProcessor().also {
            it.enabled = enabled
            it.configure(AudioProcessor.AudioFormat(rate, channels, encoding))
            it.flush()
        }

    @Test
    fun `desteklenmeyen biçimde istisna yok, işlemci devre dışı`() {
        val unsupported = listOf(
            AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_24BIT),
            AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_32BIT),
            AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_8BIT),
            AudioProcessor.AudioFormat(48_000, 6, C.ENCODING_AC3),
            AudioProcessor.AudioFormat(48_000, 6, C.ENCODING_E_AC3),
            AudioProcessor.AudioFormat(48_000, 6, C.ENCODING_DTS),
            AudioProcessor.AudioFormat(48_000, 8, C.ENCODING_DOLBY_TRUEHD),
            AudioProcessor.AudioFormat(48_000, 10, C.ENCODING_PCM_16BIT),
            AudioProcessor.AudioFormat(48_000, 12, C.ENCODING_PCM_FLOAT),
            AudioProcessor.AudioFormat.NOT_SET,
        )
        for (format in unsupported) {
            for (enabled in listOf(false, true)) {
                val p = NightModeAudioProcessor().also { it.enabled = enabled }
                val out = p.configure(format) // istisna fırlatırsa test düşer
                assertEquals("$format", AudioProcessor.AudioFormat.NOT_SET, out)
                p.flush()
                assertFalse("$format etkin olmamalı", p.isActive)
            }
        }
    }

    @Test
    fun `desteklenen biçimlerde etkin ve kanal düzeni aynı`() {
        for (encoding in listOf(C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT)) {
            for (channels in listOf(1, 2, 6, 8)) {
                val input = AudioProcessor.AudioFormat(48_000, channels, encoding)
                val p = NightModeAudioProcessor()
                assertEquals(input, p.configure(input))
                p.flush()
                assertTrue(p.isActive)
            }
        }
    }

    @Test
    fun `kapalıyken 16 bit ve float bayt bayt aynı geçer`() {
        for (encoding in listOf(C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT)) {
            val p = configured(encoding, 6, enabled = false)
            val bytes = Random(7).nextBytes(6 * 4 * 512)
            val input = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.flip() }
            p.queueInput(input)
            assertFalse(input.hasRemaining())
            val out = p.output
            val got = ByteArray(out.remaining()).also { out.get(it) }
            assertArrayEquals(bytes, got)
        }
    }

    @Test
    fun `açıkken kare boyu kadar çıktı ve tavan aşılmaz`() {
        val p = configured(C.ENCODING_PCM_FLOAT, 8, enabled = true)
        val frames = 2_048
        val input = ByteBuffer.allocateDirect(frames * 8 * 4).order(ByteOrder.nativeOrder())
        repeat(frames * 8) { input.putFloat(if (it % 3 == 0) 1f else -1f) }
        input.flip()
        p.queueInput(input)
        val out = p.output.order(ByteOrder.nativeOrder())
        assertEquals(frames * 8 * 4, out.remaining())
        val ceiling = Math.pow(10.0, -1.0 / 20).toFloat()
        while (out.hasRemaining()) assertTrue(kotlin.math.abs(out.float) <= ceiling + 1e-6f)
    }
}
