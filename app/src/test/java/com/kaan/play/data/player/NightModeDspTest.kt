package com.kaan.play.data.player

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class NightModeDspTest {
    private val sr = 48_000
    private val ceiling = NightModeDsp.dbToLinear(NightModeDsp.CEILING_DB)

    /** [channels] kanallı, tüm kanallarda aynı [amp] genlikli 1 kHz sinüs ([seconds] sn). */
    private fun sine(amp: Float, channels: Int = 2, seconds: Double = 1.0, freq: Double = 1_000.0): FloatArray {
        val frames = (sr * seconds).toInt()
        return FloatArray(frames * channels) { i -> (amp * sin(2 * PI * freq * (i / channels) / sr)).toFloat() }
    }

    private fun peak(a: FloatArray, from: Int = 0, channels: Int = 1, channel: Int? = null): Float {
        var p = 0f
        for (i in from until a.size) if (channel == null || i % channels == channel) p = maxOf(p, abs(a[i]))
        return p
    }

    private fun rms(a: FloatArray, from: Int = 0, channels: Int = 1, channel: Int? = null): Double {
        var sum = 0.0
        var n = 0
        for (i in from until a.size) if (channel == null || i % channels == channel) { sum += a[i] * a[i]; n++ }
        return sqrt(sum / n)
    }

    private fun run(input: FloatArray, channels: Int, enabled: Boolean, block: Int = 1024): FloatArray {
        val dsp = NightModeDsp(sr, channels).also { it.enabled = enabled }
        val out = input.copyOf()
        var offset = 0
        val buf = FloatArray(block * channels)
        while (offset < out.size) {
            val n = minOf(buf.size, out.size - offset)
            System.arraycopy(out, offset, buf, 0, n)
            dsp.process(buf, n / channels)
            System.arraycopy(buf, 0, out, offset, n)
            offset += n
        }
        return out
    }

    @Test
    fun `kapalıyken çıktı girdinin birebir aynısıdır`() {
        val input = sine(0.9f, channels = 6)
        val out = run(input, channels = 6, enabled = false)
        assertArrayEquals(input, out, 0f)
        val dsp = NightModeDsp(sr, 2)
        dsp.process(FloatArray(4), 2)
        assertTrue(dsp.isPassthrough())
    }

    @Test
    fun `kapalıyken 16 bit örnekler bayt bayt aynı kalır`() {
        val shorts = ShortArray(4_800) { (Random(it).nextInt(-32768, 32767)).toShort() }
        val copy = shorts.copyOf()
        NightModeDsp(sr, 2).process16(shorts, shorts.size / 2, FloatArray(shorts.size))
        assertArrayEquals(copy, shorts)
    }

    @Test
    fun `açıkken çok yüksek tının tepe değeri düşer`() {
        val input = sine(1.0f)
        val out = run(input, channels = 2, enabled = true)
        val settle = sr / 10 * 2 // ilk 100 ms (atak) dışarıda
        assertTrue(peak(out, settle) < peak(input, settle) * 0.6f)
    }

    @Test
    fun `açıkken kısık tının RMS'i yükselir`() {
        val input = sine(0.01f) // −40 dBFS
        val out = run(input, channels = 2, enabled = true)
        val settle = sr / 10 * 2
        assertTrue(rms(out, settle) > rms(input, settle) * 1.5)
    }

    @Test
    fun `açıkken çıktı asla −1 dBFS'i aşmaz`() {
        val rnd = Random(42)
        val frames = sr * 2
        // Sessizlikten tam ölçeğe ani sıçrayan gürültü + kırpılmış kare dalga: en zor geçişler.
        val input = FloatArray(frames * 6) { i ->
            val f = i / 6
            when {
                f < sr / 4 -> 0f
                f < sr -> rnd.nextFloat() * 2f - 1f
                else -> if ((f / 24) % 2 == 0) 1f else -1f
            }
        }
        val out = run(input, channels = 6, enabled = true)
        assertTrue("tepe ${peak(out)} > tavan $ceiling", peak(out) <= ceiling + 1e-6f)
    }

    @Test
    fun `altı kanalda merkez kanal diğerlerine göre yükselir, LFE düşer`() {
        val input = sine(0.02f, channels = 6)
        val out = run(input, channels = 6, enabled = true)
        val settle = (sr / 5) * 6
        val front = rms(out, settle, 6, 0)
        val center = rms(out, settle, 6, NightModeDsp.CENTER_INDEX)
        val lfe = rms(out, settle, 6, NightModeDsp.LFE_INDEX)
        assertTrue(center > front * 1.4) // +4 dB ≈ 1.58×
        assertTrue(lfe < front * 0.4) // −10 dB ≈ 0.32×
        // Kanal sayısı ve sırası değişmez.
        assertEquals(input.size, out.size)
    }

    @Test
    fun `16 bit ve float aynı sonucu verir`() {
        val floats = sine(0.5f, channels = 2, seconds = 0.5)
        val shorts = ShortArray(floats.size) { (floats[it] * 32768f).toInt().coerceIn(-32768, 32767).toShort() }
        val asFloat = FloatArray(shorts.size) { shorts[it] / 32768f }
        val floatOut = run(asFloat, channels = 2, enabled = true)
        val dsp16 = NightModeDsp(sr, 2).also { it.enabled = true }
        dsp16.process16(shorts, shorts.size / 2, FloatArray(shorts.size))
        for (i in shorts.indices) {
            assertEquals("örnek $i", floatOut[i].toDouble(), shorts[i] / 32768.0, 2.0 / 32768.0)
        }
    }

    @Test
    fun `oynarken açılıp kapanınca yumuşak geçiş yapar ve kapanınca yeniden birebir geçirir`() {
        val dsp = NightModeDsp(sr, 2)
        val block = FloatArray(2_048) { (0.9 * sin(2 * PI * 440 * (it / 2) / sr)).toFloat() }
        dsp.process(block.copyOf(), 1_024) // kapalı başlar
        dsp.enabled = true
        repeat(20) { val b = block.copyOf(); dsp.process(b, 1_024); assertTrue(peak(b) <= 0.9f + 1e-6f) }
        val processed = block.copyOf().also { dsp.process(it, 1_024) }
        assertTrue(peak(processed) < 0.9f)
        dsp.enabled = false
        repeat(5) { dsp.process(block.copyOf(), 1_024) } // ~50 ms geçiş
        assertTrue(dsp.isPassthrough())
        val after = block.copyOf().also { dsp.process(it, 1_024) }
        assertArrayEquals(block, after, 0f)
    }
}
