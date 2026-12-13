package com.kaan.play.ui.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.kaan.play.data.subtitle.SpeechActivitySource
import com.kaan.play.data.subtitle.SpeechBandMeter
import com.kaan.play.data.subtitle.SpeechBin
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Otomatik altyazı eşitlemesi için ses hattına (DefaultAudioSink, gece modundan önce) eklenen salt-okur işlemci: baytlar
 * **olduğu gibi** kopyalanır, ses değişmez. Yalnızca [start] ile dinleme açıkken çözülmüş PCM kanallar ortalanıp
 * [SpeechBandMeter]'a verilir; zaman, Media3'ün akış konumundan ([AudioProcessor.StreamMetadata.positionOffsetUs]) örnek sayılarak
 * bulunur. Yalnızca 16 bit ve float PCM; başka biçimde ve sıkıştırılmış geçişte (passthrough) etkin değildir, dilim gelmez.
 */
@OptIn(UnstableApi::class)
class SpeechActivityTap : BaseAudioProcessor(), SpeechActivitySource {

    @Volatile private var listening = false

    /** Ses iş parçacığında yazılır, ana iş parçacığında [drain] ile okunur. */
    private val pending = ArrayList<SpeechBin>()
    private val lock = Any()

    private var meter: SpeechBandMeter? = null
    private var mono = FloatArray(0)
    private var startUs = 0L

    override fun start() {
        synchronized(lock) { pending.clear() }
        listening = true
    }

    override fun stop() {
        listening = false
        synchronized(lock) { pending.clear() }
    }

    override fun drain(): List<SpeechBin> = synchronized(lock) {
        if (pending.isEmpty()) emptyList() else ArrayList(pending).also { pending.clear() }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val pcm = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT || inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        return if (pcm && inputAudioFormat.channelCount in 1..8 && inputAudioFormat.sampleRate > 0) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        startUs = streamMetadata.positionOffsetUs
        val format = inputAudioFormat
        meter = if (format.sampleRate > 0) SpeechBandMeter(format.sampleRate).also { it.reset(startUs) } else null
    }

    override fun onReset() {
        meter = null
        mono = FloatArray(0)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val core = meter
        if (core != null) {
            // Dinlenmiyorken de konum ilerlemeli: ölçer örnek sayarak zamanı tutar.
            try {
                measure(core, input.duplicate().order(ByteOrder.nativeOrder()), size)
            } catch (e: RuntimeException) {
                meter = null // Hiçbir koşulda oynatmayı bozma: ölçüm bu biçim için kapanır.
            }
        }
        val out = replaceOutputBuffer(size)
        out.put(input)
        out.flip()
    }

    private fun measure(core: SpeechBandMeter, data: ByteBuffer, size: Int) {
        val format = inputAudioFormat
        val channels = format.channelCount
        val bytesPerSample = if (format.encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frames = size / (bytesPerSample * channels)
        if (frames == 0) return
        if (!listening) {
            // Ölçmeden yalnızca zamanı ilerlet (kayıp konum olmasın): sıfır örnekler yerine konumu yeniden kur.
            core.skip(frames)
            return
        }
        if (mono.size < frames) mono = FloatArray(frames)
        for (f in 0 until frames) {
            var sum = 0f
            for (c in 0 until channels) {
                sum += if (bytesPerSample == 4) data.float else data.short / 32768f
            }
            mono[f] = sum / channels
        }
        core.process(mono, frames) { bin -> synchronized(lock) { if (pending.size < MAX_PENDING) pending += bin } }
    }

    private companion object {
        /** Boşaltılmazsa sınırsız büyümesin (≈ 3 dk). */
        const val MAX_PENDING = 1800
    }
}
