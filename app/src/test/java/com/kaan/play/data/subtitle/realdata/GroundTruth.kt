package com.kaan.play.data.subtitle.realdata

import com.kaan.play.data.subtitle.SpeechBin
import com.kaan.play.data.subtitle.SubtitleCue
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Gerçek kaymanın belirlenmesi (değerlendirmenin "doğru" etiketleri için; uygulamadan bağımsız). Birbirinden farklı ölçüler
 * (konuşma bandı enerjisi, bandın toplama oranı, 300 ms hece dalgalanması, enerji değişimi) ve uygulamanın bileşik referansı
 * ayrı ayrı, hem tüm pencerede hem üç alt pencerede ilintilenir; çoğu aynı kaymada birleşiyorsa o kayma gerçek kabul edilir
 * ve ekran görüntüsüyle (satırın konuşmayla örtüşmesi) karşılaştırılır. Birleşmiyorsa "gerçek kayma bilinmiyor".
 */
object GroundTruth {
    const val BIN = 100.0

    fun db(p: Float): Double = (10 * log10(p.toDouble() + 1e-10)).coerceAtLeast(-70.0)

    /** Ham ölçüler (dilim başına). */
    fun features(bins: List<SpeechBin>): Map<String, DoubleArray> {
        val n = bins.size
        val band = DoubleArray(n) { if (bins[it].total < 1e-7f) -70.0 else db(bins[it].band) }
        val total = DoubleArray(n) { db(bins[it].total) }
        // 300 ms'lik alt dilim dalgalanması (komşu dilimlerle).
        val mod3 = DoubleArray(n) { i ->
            val d = ArrayList<Double>()
            for (j in max(0, i - 1)..minOf(n - 1, i + 1)) if (abs(bins[j].index - bins[i].index) <= 1) bins[j].sub.forEach { d += db(it) }
            if (d.size < 4) 0.0 else {
                val m = d.average()
                sqrt(d.sumOf { (it - m) * (it - m) } / d.size)
            }
        }
        val flux = DoubleArray(n) { i -> if (i == 0) 0.0 else abs(band[i] - band[i - 1]) }
        return linkedMapOf(
            "band" to band,
            "band-total" to DoubleArray(n) { band[it] - total[it] },
            "mod3" to mod3,
            "flux" to flux,
        )
    }

    /** Yerel ortalama çıkarma (±[w] dilim) ve ±[clip] kırpma; [w] = 0: yalnızca kırpma. */
    fun detrend(idx: IntArray, v: DoubleArray, w: Int, clip: Double): DoubleArray {
        val n = v.size
        val out = DoubleArray(n)
        var lo = 0
        var hi = 0
        var sum = 0.0
        for (i in 0 until n) {
            if (w == 0) { out[i] = v[i].coerceIn(-clip, clip); continue }
            while (hi < n && idx[hi] <= idx[i] + w) { sum += v[hi]; hi++ }
            while (idx[lo] < idx[i] - w) { sum -= v[lo]; lo++ }
            out[i] = (v[i] - sum / (hi - lo)).coerceIn(-clip, clip)
        }
        return out
    }

    /** Satır var dizisi (altyazı zamanında 100 ms ızgara). */
    class Cover(cues: List<SubtitleCue>, val from: Long, val to: Long) {
        val first = Math.floorDiv(from, 100L)
        val on = BooleanArray(((to - from) / 100 + 2).toInt())

        init {
            for (c in cues) {
                if (c.endMs <= c.startMs || c.endMs < from || c.startMs > to) continue
                val a = (Math.floorDiv(c.startMs - 50, 100L) + 1 - first).coerceAtLeast(0)
                val b = (Math.floorDiv(c.endMs - 50, 100L) - first).coerceAtMost(on.size - 1L)
                for (i in a..b) on[i.toInt()] = true
            }
        }

        fun at(ms: Double): Boolean {
            val i = Math.floorDiv(ms.toLong(), 100L) - first
            return i >= 0 && i < on.size && on[i.toInt()]
        }
    }

    /** Pearson skorları: [offsets] (ms) için, [rate] hızında; yalnızca [mask] dilimleri (null: hepsi). */
    fun curve(cues: List<SubtitleCue>, idx: IntArray, x: DoubleArray, rate: Double, offsets: LongArray, mask: BooleanArray? = null): DoubleArray {
        val times = DoubleArray(idx.size) { (idx[it] + 0.5) * BIN }
        val use = (0 until idx.size).filter { mask == null || mask[it] }
        val n = use.size
        val mx = use.sumOf { x[it] } / n
        val xs = DoubleArray(idx.size) { x[it] - mx }
        val nx = sqrt(use.sumOf { xs[it] * xs[it] })
        val cover = Cover(cues, ((times.first() - 70_000) / rate - 70_000).toLong(), ((times.last() + 70_000) / rate + 70_000).toLong())
        return DoubleArray(offsets.size) { k ->
            val o = offsets[k]
            var dot = 0.0
            var on = 0
            for (i in use) if (cover.at((times[i] - o) / rate)) { dot += xs[i]; on++ }
            val vy = on - on.toDouble() * on / n
            if (vy < 1e-9 || nx < 1e-9) 0.0 else dot / (nx * sqrt(vy))
        }
    }

    fun offsets(): LongArray = LongArray(1201) { (it - 600) * 100L }
}
