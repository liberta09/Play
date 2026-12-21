package com.kaan.play.data.subtitle

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 100 ms'lik bir ses dilimi (otomatik altyazı eşitlemesinin konuşma referansı). [index]: medya zamanının 100 ms'lik dilim sırası
 * (`index * 100 ms` başlangıç); [band]: konuşma bandının (≈300–3400 Hz) ortalama gücü, [total]: tüm bandın ortalama gücü
 * (tam ölçekli sinüs ≈ 0,5); [low]: 300 Hz altı, [high]: 4 kHz üstü ortalama güç; [sub]: dilimin 10 ms'lik alt dilimlerinde konuşma
 * bandı gücü (en çok 10; hece ritmi/ani başlangıç ölçüsü için). Ek ölçüler yoksa 0 / boş.
 */
class SpeechBin(
    val index: Int,
    val band: Float,
    val total: Float,
    val low: Float = 0f,
    val high: Float = 0f,
    val sub: FloatArray = EMPTY,
) {
    private companion object {
        val EMPTY = FloatArray(0)
    }
}

/** Oynatıcının ses hattından konuşma dilimlerini veren kaynak (Media3 kabuğu `SpeechActivityTap`; testlerde sahtesi). */
interface SpeechActivitySource {
    /** Dinlemeye başlar; önceki birikmiş dilimler atılır. */
    fun start()

    /** Dinlemeyi bırakır (ses hattı yine olduğu gibi akar). */
    fun stop()

    /** O ana kadar tamamlanan dilimleri alır ve kuyruğu boşaltır. */
    fun drain(): List<SpeechBin>
}

/**
 * Çözülmüş tek kanallı (kanallar ortalanmış) örneklerden 100 ms'lik konuşma bandı gücü çıkarır. Android'den bağımsızdır.
 * Konum [reset] ile verilen medya zamanından örnek sayılarak ilerler; bir dilim, en az yarısı dolmuşsa yayımlanır.
 * Bant: iki kademe RBJ biquad (300 Hz yüksek geçiren + 3400 Hz alçak geçiren, Q = 0,707); ayrıca 300 Hz alçak geçiren ([SpeechBin.low])
 * ve 4 kHz yüksek geçiren ([SpeechBin.high]) birer biquad ve 10 ms'lik alt dilim bant gücü ([SpeechBin.sub]).
 */
class SpeechBandMeter(private val sampleRate: Int) {

    private val hp = Biquad.highPass(sampleRate, LOW_HZ)
    private val lp = Biquad.lowPass(sampleRate, min(HIGH_HZ, sampleRate * 0.45))
    private val lowLp = Biquad.lowPass(sampleRate, LOW_HZ)
    private val highHp = Biquad.highPass(sampleRate, min(TOP_HZ, sampleRate * 0.45))

    /** Medya zamanında (örnek cinsinden) bir sonraki örneğin konumu. */
    private var frame = 0L
    private var bin = Int.MIN_VALUE
    private var count = 0
    private var bandSum = 0.0
    private var totalSum = 0.0
    private var lowSum = 0.0
    private var highSum = 0.0
    private val subSum = DoubleArray(SUBS)
    private val subCount = IntArray(SUBS)

    /** [startUs]: bundan sonraki ilk örneğin medya zamanı (mikrosaniye). Süzgeç durumu ve yarım dilim sıfırlanır. */
    fun reset(startUs: Long) {
        frame = startUs.coerceAtLeast(0L) * sampleRate / 1_000_000L
        clearBin()
        hp.clear()
        lp.clear()
        lowLp.clear()
        highHp.clear()
    }

    private fun clearBin() {
        bin = Int.MIN_VALUE
        count = 0
        bandSum = 0.0
        totalSum = 0.0
        lowSum = 0.0
        highSum = 0.0
        subSum.fill(0.0)
        subCount.fill(0)
    }

    /** Dinlenmeyen [frames] örnek: ölçülmeden yalnızca konum ilerler; yarım dilim atılır. */
    fun skip(frames: Int) {
        frame += frames
        clearBin()
    }

    /** [samples]'ın ilk [size] örneğini işler; tamamlanan her dilim için [out] çağrılır. */
    fun process(samples: FloatArray, size: Int, out: (SpeechBin) -> Unit) {
        for (i in 0 until size) {
            val s = samples[i].toDouble()
            val b = lp.next(hp.next(s))
            val lo = lowLp.next(s)
            val hi = highHp.next(s)
            val index = (frame * 10 / sampleRate).toInt()
            if (index != bin) {
                flush(out)
                bin = index
            }
            bandSum += b * b
            totalSum += s * s
            lowSum += lo * lo
            highSum += hi * hi
            val sub = ((frame * 100 / sampleRate) % SUBS).toInt()
            subSum[sub] += b * b
            subCount[sub]++
            count++
            frame++
        }
    }

    private fun flush(out: (SpeechBin) -> Unit) {
        if (bin != Int.MIN_VALUE && count >= sampleRate / 20) {
            val sub = FloatArray(SUBS) { if (subCount[it] > 0) (subSum[it] / subCount[it]).toFloat() else -1f }
            out(
                SpeechBin(
                    bin, (bandSum / count).toFloat(), (totalSum / count).toFloat(),
                    (lowSum / count).toFloat(), (highSum / count).toFloat(), sub.filter { it >= 0f }.toFloatArray(),
                ),
            )
        }
        clearBin()
    }

    private class Biquad(
        private val b0: Double,
        private val b1: Double,
        private val b2: Double,
        private val a1: Double,
        private val a2: Double,
    ) {
        private var x1 = 0.0
        private var x2 = 0.0
        private var y1 = 0.0
        private var y2 = 0.0

        fun next(x: Double): Double {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            return y
        }

        fun clear() {
            x1 = 0.0; x2 = 0.0; y1 = 0.0; y2 = 0.0
        }

        companion object {
            private const val Q = 0.7071

            fun highPass(rate: Int, hz: Double): Biquad {
                val w = 2 * PI * hz / rate
                val c = cos(w)
                val alpha = sin(w) / (2 * Q)
                val a0 = 1 + alpha
                return Biquad((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0)
            }

            fun lowPass(rate: Int, hz: Double): Biquad {
                val w = 2 * PI * hz / rate
                val c = cos(w)
                val alpha = sin(w) / (2 * Q)
                val a0 = 1 + alpha
                return Biquad((1 - c) / 2 / a0, (1 - c) / a0, (1 - c) / 2 / a0, -2 * c / a0, (1 - alpha) / a0)
            }
        }
    }

    companion object {
        const val LOW_HZ = 300.0
        const val HIGH_HZ = 3400.0
        const val TOP_HZ = 4000.0

        /** 100 ms içinde 10 ms'lik alt dilim sayısı. */
        const val SUBS = 10
    }
}

/**
 * Dinleme süresince gelen dilimleri toplar; bellek sınırlıdır: en çok [maxBins] farklı dilim (varsayılan [SubtitleAutoSync.MAX_BINS] = 1800 = 3 dk oynatma).
 * Geri sarılıp aynı yer yeniden çalınırsa dilim üstüne yazılır, sayılmaz.
 */
class SpeechCollector(val maxBins: Int = SubtitleAutoSync.MAX_BINS) {
    private val bins = HashMap<Int, SpeechBin>()

    val size: Int get() = bins.size
    val full: Boolean get() = bins.size >= maxBins

    fun add(items: List<SpeechBin>) {
        for (item in items) {
            if (item.index in bins || bins.size < maxBins) bins[item.index] = item
        }
    }

    fun snapshot(): List<SpeechBin> = bins.values.sortedBy { it.index }
}
