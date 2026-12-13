package com.kaan.play.ui.player

import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.kaan.play.BuildConfig
import com.kaan.play.data.player.NightModeDsp
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * "Gece modu" için DefaultAudioSink'e eklenen ses işlemcisi ([NightModeDsp] üstüne ince Media3 kabuğu).
 *
 * Yalnızca 16 bit ve float PCM'de etkindir; başka biçimde (ve sıkıştırılmış geçişte) devre dışı kalır, oynatmayı etkilemez.
 * Kanal düzeni değişmez. Etkin biçimde işlemci hep açıktır; [enabled] oynarken değiştirilebilir (yeniden hazırlama yok),
 * kapalıyken baytlar olduğu gibi kopyalanır.
 */
@OptIn(UnstableApi::class)
class NightModeAudioProcessor : BaseAudioProcessor() {

    @Volatile var enabled: Boolean = false

    private var dsp: NightModeDsp? = null
    private var floats = FloatArray(0)
    private var shorts = ShortArray(0)
    private val stats = DebugStats()

    /**
     * Desteklenmeyen biçimde (16 bit / float PCM dışı, sıkıştırılmış geçiş, 8'den fazla kanal, bilinmeyen kanal/örnekleme)
     * istisna fırlatılmaz: [AudioProcessor.AudioFormat.NOT_SET] döner, işlemci devre dışı kalır ve ses hattı onu atlar.
     */
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (isSupported(inputAudioFormat)) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET

    override fun onFlush() {
        val format = inputAudioFormat
        dsp = if (format.channelCount > 0 && format.sampleRate > 0) NightModeDsp(format.sampleRate, format.channelCount) else null
        stats.reset(format)
    }

    override fun onReset() {
        dsp = null
        floats = FloatArray(0)
        shorts = ShortArray(0)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val core = dsp
        core?.enabled = enabled
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        if (core == null || core.isPassthrough()) {
            if (BuildConfig.DEBUG) stats.measure(input, inputAudioFormat.encoding, isInput = true, sameOutput = true)
            out.put(input)
            out.flip()
            return
        }
        val start = input.position()
        try {
            processInto(core, input, out, size)
        } catch (e: RuntimeException) {
            // Hiçbir koşulda oynatmayı bozma: bu blok olduğu gibi geçer, işlemci bu biçim için kapanır (geçirgen kalır).
            dsp = null
            input.position(start)
            out.clear()
            out.put(input)
            out.flip()
        }
    }

    private fun processInto(core: NightModeDsp, input: ByteBuffer, out: ByteBuffer, size: Int) {
        val channels = core.channelCount
        if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            val count = size / 4
            val frames = count / channels
            if (floats.size < count) floats = FloatArray(count)
            if (BuildConfig.DEBUG) stats.measure(input, C.ENCODING_PCM_FLOAT, isInput = true, sameOutput = false)
            input.asFloatBuffer().get(floats, 0, count)
            input.position(input.position() + count * 4)
            core.process(floats, frames)
            for (i in 0 until count) out.putFloat(floats[i])
            while (input.hasRemaining()) out.put(input.get()) // kare dışı artık bayt (olmamalı)
        } else {
            val count = size / 2
            val frames = count / channels
            if (shorts.size < count) shorts = ShortArray(count)
            if (floats.size < count) floats = FloatArray(count)
            if (BuildConfig.DEBUG) stats.measure(input, C.ENCODING_PCM_16BIT, isInput = true, sameOutput = false)
            input.asShortBuffer().get(shorts, 0, count)
            input.position(input.position() + count * 2)
            core.process16(shorts, frames, floats)
            for (i in 0 until count) out.putShort(shorts[i])
            while (input.hasRemaining()) out.put(input.get())
        }
        out.flip()
        if (BuildConfig.DEBUG) stats.measure(out.duplicate().order(ByteOrder.nativeOrder()), inputAudioFormat.encoding, isInput = false, sameOutput = false)
    }

    companion object {
        /** En çok 7.1 (8 kanal); daha fazlası işlenmez. */
        const val MAX_CHANNELS = 8

        /** Yalnızca 16 bit / float PCM, 1–8 kanal ve geçerli örnekleme hızı işlenir; gerisinde işlemci devre dışıdır. */
        fun isSupported(format: AudioProcessor.AudioFormat): Boolean =
            (format.encoding == C.ENCODING_PCM_16BIT || format.encoding == C.ENCODING_PCM_FLOAT) &&
                format.channelCount in 1..MAX_CHANNELS &&
                format.sampleRate > 0
    }

    /** Yalnızca debug: 5 sn'de bir giriş/çıkış tepe ve RMS değerleri (`PlayAudio`). Adres/kişisel veri yok. */
    private inner class DebugStats {
        private var sampleRate = 0
        private var channels = 0
        private var framesSeen = 0L
        private var inPeak = 0f
        private var inSum = 0.0
        private var inCount = 0L
        private var outPeak = 0f
        private var outSum = 0.0
        private var outCount = 0L

        fun reset(format: AudioProcessor.AudioFormat) {
            sampleRate = format.sampleRate
            channels = format.channelCount
            framesSeen = 0
            inPeak = 0f; inSum = 0.0; inCount = 0
            outPeak = 0f; outSum = 0.0; outCount = 0
        }

        fun measure(buffer: ByteBuffer, encoding: Int, isInput: Boolean, sameOutput: Boolean) {
            if (channels <= 0 || sampleRate <= 0) return
            val view = buffer.duplicate().order(ByteOrder.nativeOrder())
            var peak = 0f
            var sum = 0.0
            var count = 0L
            if (encoding == C.ENCODING_PCM_FLOAT) {
                val fb = view.asFloatBuffer()
                while (fb.hasRemaining()) { val v = abs(fb.get()); peak = max(peak, v); sum += v * v; count++ }
            } else {
                val sb = view.asShortBuffer()
                while (sb.hasRemaining()) { val v = abs(sb.get() / 32768f); peak = max(peak, v); sum += v * v; count++ }
            }
            if (isInput) {
                inPeak = max(inPeak, peak); inSum += sum; inCount += count
                if (sameOutput) { outPeak = max(outPeak, peak); outSum += sum; outCount += count }
                framesSeen += count / channels
            } else {
                outPeak = max(outPeak, peak); outSum += sum; outCount += count
            }
            // Çıkış ölçüldükten sonra (ya da giriş = çıkış iken) yazılır; giriş/çıkış aynı pencereyi kapsasın.
            if (framesSeen >= sampleRate * 5L && (sameOutput || !isInput)) flushLog()
        }

        private fun flushLog() {
            fun db(v: Double) = if (v <= 1e-9) -120.0 else 20 * log10(v)
            val inRms = if (inCount > 0) sqrt(inSum / inCount) else 0.0
            val outRms = if (outCount > 0) sqrt(outSum / outCount) else 0.0
            Log.i(
                "PlayAudio",
                "gece modu=${if (enabled) "açık" else "kapalı"} kanal=$channels hz=$sampleRate " +
                    "giriş tepe=%.1f rms=%.1f dBFS · çıkış tepe=%.1f rms=%.1f dBFS".format(
                        java.util.Locale.ROOT, db(inPeak.toDouble()), db(inRms), db(outPeak.toDouble()), db(outRms),
                    ),
            )
            framesSeen = 0
            inPeak = 0f; inSum = 0.0; inCount = 0
            outPeak = 0f; outSum = 0.0; outCount = 0
        }
    }
}
