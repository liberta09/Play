package com.kaan.play.data.subtitle

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * Altyazı ile video arasındaki eşleme: altyazı dosyasındaki `c` anındaki satır videoda `c * rate + offsetMs` anında görünür.
 * Elle senkron yalnızca [offsetMs]'i değiştirir; [rate] yalnızca otomatik eşitlemenin kare hızı düzeltmesidir (1 = yok).
 */
data class SubtitleSync(val offsetMs: Long = 0L, val rate: Double = 1.0) {
    val isIdentity: Boolean get() = offsetMs == 0L && rate == 1.0

    /** Altyazı dosyasındaki [cueMs] anının videodaki karşılığı. */
    fun videoTimeOf(cueMs: Double): Double = cueMs * rate + offsetMs

    /** Videodaki [videoMs] anına karşılık gelen altyazı zamanı. */
    fun cueTimeOf(videoMs: Long): Double = (videoMs - offsetMs) / rate

    companion object {
        val NONE = SubtitleSync()
    }
}

/**
 * Otomatik eşitlemenin referans dizisi: 100 ms'lik dilimler ([bins], artan sırada; video zamanı `bin * 100 ms`) ve her dilimin
 * "konuşma var" değeri ([values]; büyük = konuşma). Dinlenmeyen dilimler dizide yoktur, hesaba girmez.
 */
class AutoSyncReference(val bins: IntArray, val values: FloatArray, val kind: Kind) {
    enum class Kind { Speech, EmbeddedCues }

    val size: Int get() = bins.size
}

/** Hesabın sonucu ve gerekçesi (log ve testler için; altyazı metni içermez). */
data class AutoSyncDecision(
    val verdict: Verdict,
    val sync: SubtitleSync?,
    /** Seçilen eşlemenin ilinti skoru (Pearson, −1…1). */
    val score: Double,
    /** En iyi skorun, aynı hızdaki tüm kaymaların skor dağılımına göre standart sapma cinsinden üstünlüğü ("rastgeleye göre"). */
    val zScore: Double,
    /** En iyi skorun, en az 1,5 sn farklı eşlemenin en iyisine oranı (ikinciye göre üstünlük). */
    val ratio: Double,
    /** Kullanılan referans dilimi sayısı (100 ms). */
    val bins: Int,
    /** Seçilen eşlemeyle dinlenen aralığa düşen altyazı satırı sayısı. */
    val cues: Int,
    /** Hız düzeltmesi seçildiyse, karşılaştırma için 1 hızındaki en iyi kayma ve skoru (log). */
    val unitOffsetMs: Long? = null,
    val unitScore: Double = 0.0,
) {
    enum class Verdict {
        /** Güvenilir: uygulanır. */
        Apply,

        /** Henüz karar yok: dinlemeye devam (veri azsa ya da erken bitirecek kadar güçlü değilse). */
        Wait,

        /** Son karar: güvenilir değil, hiçbir şey değişmez. */
        Reject,
    }

    fun logSummary(): String =
        "karar=$verdict ofset=${sync?.offsetMs ?: "-"} hız=${sync?.rate?.let { "%.5f".format(java.util.Locale.ROOT, it) } ?: "-"} " +
            "skor=${"%.3f".format(java.util.Locale.ROOT, score)} z=${"%.1f".format(java.util.Locale.ROOT, zScore)} " +
            "oran=${"%.2f".format(java.util.Locale.ROOT, ratio)} dilim=$bins satır=$cues" +
            (unitOffsetMs?.let { " hız1_ofset=$it hız1_skor=${"%.3f".format(java.util.Locale.ROOT, unitScore)}" } ?: "")
}

/**
 * Otomatik altyazı eşitlemesi (Android'siz, saf hesap). Altyazı satırlarının zaman aralıkları ile referans (konuşma etkinliği
 * ya da videonun gömülü altyazı zamanları) arasında en iyi kaymayı (dinlenen aralıkta −60…+60 sn) ve kare hızı oranını
 * ([RATES]) çapraz ilintiyle bulur. Güven = en iyi skorun ikinciye ve rastgeleye (skor dağılımına) göre üstünlüğü.
 *
 * Bellek ve süre sınırlıdır: referans en çok [MAX_BINS] dilim (3 dk), arama 7 oran × 1201 kayma × dilim sayısı (≈15 milyon basit
 * işlem); film uzunluğundan bağımsızdır (yalnızca dinlenen aralığın çevresindeki satırlar kullanılır).
 */
object SubtitleAutoSync {
    const val BIN_MS = 100L
    const val MAX_BINS = 1800
    const val SEARCH_MS = 60_000L

    /** Kare hızı adayları: 1 ve 23,976 / 24 / 25 arası dönüşümler. */
    val RATES: List<Double> = run {
        val ntsc = 24000.0 / 1001.0
        listOf(1.0, 25.0 / ntsc, ntsc / 25.0, 24.0 / ntsc, ntsc / 24.0, 25.0 / 24.0, 24.0 / 25.0)
    }

    /** En az bu kadar referans (30 sn) olmadan karar verilmez. */
    const val MIN_BINS = 300

    /** Erken bitiş için en az 45 sn. */
    const val EARLY_MIN_BINS = 450

    /** Dinlenen aralıkta en az bu kadar altyazı satırı olmalı (sessiz/müzikli bölümde eşleme yapılmaz). */
    const val MIN_CUES = 6

    /**
     * Son karar eşikleri (sentetik testlerle: doğru eşlemeler skor 0,54–1,0 / z 4,1–8,6 / oran 1,7–3,5; başka filmin altyazısı
     * ve gürültü skor ≤ 0,27 / z ≤ 3,4 / oran ≤ 1,22).
     */
    const val MIN_SCORE = 0.2
    const val MIN_Z = 4.0
    const val MIN_RATIO = 1.4

    /** Erken bitiş eşikleri (daha sıkı). */
    const val EARLY_SCORE = 0.3
    const val EARLY_Z = 4.0
    const val EARLY_RATIO = 1.7

    /** 1'den farklı bir hız, ancak 1'in en iyisini bu kadar aşarsa seçilir (kısa pencerede yakın oranlar ayırt edilemez). */
    const val RATE_MARGIN = 0.04

    /** 1 dışı iki hızın skorları bu kadar yakınsa ve aynı eşlemeyi veriyorlarsa kayması sıfıra en yakın olan seçilir. */
    const val RATE_TIE = 0.02

    /** ... ancak kayma sıfıra en az bu kadar yaklaşıyorsa (daha azı sabit bir senkron farkından ayırt edilemez). */
    const val RATE_TIE_MIN_GAIN_MS = 1_000.0

    /** "İkinci" sayılması için eşlemenin dinlenen aralığın ortasında en az bu kadar farklı olması. */
    const val DISTINCT_MS = 1500.0

    private const val SILENCE_POWER = 1e-7f
    private const val DETREND_BINS = 50
    private const val CLIP_DB = 12f

    /**
     * Konuşma dilimlerinden referans: konuşma bandı gücü (dB), çok sessiz dilimler taban değerde; ±5 sn'lik yerel ortalama
     * çıkarılır (sahne boyu süren müzik/gürültü düzeyi), ±12 dB'ye kırpılır.
     */
    fun speechReference(bins: List<SpeechBin>): AutoSyncReference {
        val sorted = bins.sortedBy { it.index }
        val n = sorted.size
        val idx = IntArray(n) { sorted[it].index }
        val db = FloatArray(n) {
            val b = sorted[it]
            if (b.total < SILENCE_POWER) -70f else (10 * log10(b.band.toDouble() + 1e-10)).toFloat().coerceAtLeast(-70f)
        }
        val out = FloatArray(n)
        // Yerel ortalama: dilim sırasına göre (aradaki boşluklar dinlenmemiş yer) iki işaretçili kayan pencere.
        var lo = 0
        var hi = 0
        var sum = 0.0
        for (i in 0 until n) {
            while (hi < n && idx[hi] <= idx[i] + DETREND_BINS) { sum += db[hi]; hi++ }
            while (idx[lo] < idx[i] - DETREND_BINS) { sum -= db[lo]; lo++ }
            val mean = sum / (hi - lo)
            out[i] = (db[i] - mean.toFloat()).coerceIn(-CLIP_DB, CLIP_DB)
        }
        return AutoSyncReference(idx, out, AutoSyncReference.Kind.Speech)
    }

    /** Gömülü altyazı satırlarından referans (video zamanı aralıkları; [observed]: dinlenen dilimler). */
    fun cueReference(intervals: List<LongRange>, observed: IntArray): AutoSyncReference {
        val values = FloatArray(observed.size) { i ->
            val t = observed[i] * BIN_MS + BIN_MS / 2
            if (intervals.any { t in it }) 1f else 0f
        }
        return AutoSyncReference(observed.copyOf(), values, AutoSyncReference.Kind.EmbeddedCues)
    }

    /**
     * [cues]: altyazının ham satırları (dosyadaki zamanlar; mevcut ofsetten bağımsız). [final]: veri toplama bitti (3 dk ya da
     * kaynak tükendi); false iken yalnızca erken bitirecek kadar güçlü sonuç [AutoSyncDecision.Verdict.Apply] olur.
     */
    fun analyze(cues: List<SubtitleCue>, reference: AutoSyncReference, final: Boolean): AutoSyncDecision {
        val n = reference.size
        if (n < MIN_BINS || cues.isEmpty()) return undecided(final, n)

        // Referans: sıfır ortalamalı, birim normlu.
        val x = DoubleArray(n) { reference.values[it].toDouble() }
        val meanX = x.average()
        var normX = 0.0
        for (i in 0 until n) { x[i] -= meanX; normX += x[i] * x[i] }
        normX = sqrt(normX)
        if (normX < 1e-9) return undecided(final, n)

        val centerMs = ((reference.bins.first() + reference.bins.last()) / 2.0 + 0.5) * BIN_MS
        val times = DoubleArray(n) { (reference.bins[it] + 0.5) * BIN_MS }
        val steps = (SEARCH_MS / BIN_MS).toInt()
        val offsetsPerRate = 2 * steps + 1

        val scores = Array(RATES.size) { DoubleArray(offsetsPerRate) }
        val baseOffsets = DoubleArray(RATES.size)
        for ((ri, rate) in RATES.withIndex()) {
            // Kare hızı farkı filmin başından birikir: kayma her hızda mutlak −60…+60 sn aranır.
            val base = 0.0
            baseOffsets[ri] = base
            val coverage = Coverage(cues, rate, base, centerMs)
            for (k in 0 until offsetsPerRate) {
                val offset = base + (k - steps) * BIN_MS
                scores[ri][k] = coverage.correlate(times, x, normX, offset, rate)
            }
        }

        // En iyi: önce 1 hızı; başka hız ancak belirgin üstünse.
        var bestRate = 0
        var bestK = argMax(scores[0])
        for (ri in 1 until RATES.size) {
            val k = argMax(scores[ri])
            if (scores[ri][k] > scores[bestRate][bestK] + if (bestRate == 0) RATE_MARGIN else 0.0) {
                bestRate = ri
                bestK = k
            }
        }
        // Yakın kare hızı oranları kısa pencerede ayırt edilemez: biri ötekinin oran farkını kaymayla telafi ederek pencerenin
        // ortasında aynı eşlemeyi verir. 1 dışı hızlar arasında skoru yakın ve eşlemesi aynı olanlardan kayması sıfıra en yakını
        // (kare hızı farkı filmin başından birikir; gerçek oranda kayma küçük kalır). Kazanç 1 sn'den azsa (filmin başlarında)
        // sabit bir senkron farkından ayırt edilemez; skor sırası kalır.
        if (bestRate != 0) {
            val chosenOffset = baseOffsets[bestRate] + (bestK - steps) * BIN_MS + refine(scores[bestRate], bestK)
            val cueAtCenter = (centerMs - chosenOffset) / RATES[bestRate]
            val topScore = scores[bestRate][bestK]
            var bestAbs = abs(chosenOffset)
            for (ri in 1 until RATES.size) {
                if (ri == bestRate) continue
                val k = argMax(scores[ri])
                if (scores[ri][k] < topScore - RATE_TIE) continue
                val o = baseOffsets[ri] + (k - steps) * BIN_MS + refine(scores[ri], k)
                if (abs(cueAtCenter * RATES[ri] + o - centerMs) > DISTINCT_MS) continue
                if (abs(o) + RATE_TIE_MIN_GAIN_MS <= bestAbs) {
                    bestAbs = abs(o)
                    bestRate = ri
                    bestK = k
                }
            }
        }
        val rate = RATES[bestRate]
        val row = scores[bestRate]
        val best = row[bestK]
        val offset = baseOffsets[bestRate] + (bestK - steps) * BIN_MS + refine(row, bestK)

        // "Rastgele" düzey: tepenin ±1,5 sn çevresi dışındaki kaymaların skor dağılımı (geniş tepe dağılımı şişirmesin).
        val near = (DISTINCT_MS / BIN_MS).toInt()
        val far = row.filterIndexed { k, _ -> abs(k - bestK) > near }
        val mean = far.average()
        val std = sqrt(far.sumOf { (it - mean) * (it - mean) } / far.size)
        val z = if (std < 1e-9) 0.0 else (best - mean) / std

        // İkinci: dinlenen aralığın ortasında en az 1,5 sn farklı eşlemelerin en iyisi.
        val cueAtCenter = (centerMs - offset) / rate
        var second = 0.0
        for ((ri, r) in RATES.withIndex()) {
            for (k in 0 until offsetsPerRate) {
                val o = baseOffsets[ri] + (k - steps) * BIN_MS
                if (abs(cueAtCenter * r + o - centerMs) > DISTINCT_MS && scores[ri][k] > second) second = scores[ri][k]
            }
        }
        val ratio = if (second <= 1e-9) 99.0 else best / second

        val sync = SubtitleSync(offset.roundToLong() / 10 * 10, rate)
        val cueCount = cuesInWindow(cues, sync, reference)
        val strongEnough = n >= EARLY_MIN_BINS && best >= EARLY_SCORE && z >= EARLY_Z && ratio >= EARLY_RATIO
        val enough = best >= MIN_SCORE && z >= MIN_Z && ratio >= MIN_RATIO
        val verdict = when {
            cueCount < MIN_CUES -> if (final) AutoSyncDecision.Verdict.Reject else AutoSyncDecision.Verdict.Wait
            strongEnough -> AutoSyncDecision.Verdict.Apply
            final && enough -> AutoSyncDecision.Verdict.Apply
            final -> AutoSyncDecision.Verdict.Reject
            else -> AutoSyncDecision.Verdict.Wait
        }
        val unitK = argMax(scores[0])
        return AutoSyncDecision(
            verdict, sync, best, z, ratio, n, cueCount,
            unitOffsetMs = if (bestRate == 0) null else (unitK - steps) * BIN_MS,
            unitScore = if (bestRate == 0) 0.0 else scores[0][unitK],
        )
    }

    private fun undecided(final: Boolean, bins: Int) = AutoSyncDecision(
        if (final) AutoSyncDecision.Verdict.Reject else AutoSyncDecision.Verdict.Wait, null, 0.0, 0.0, 0.0, bins, 0,
    )

    private fun argMax(a: DoubleArray): Int {
        var best = 0
        for (i in 1 until a.size) if (a[i] > a[best]) best = i
        return best
    }

    /** Tepe çevresinde parabolik ara değer (100 ms'lik ızgaranın altına; ±50 ms). */
    private fun refine(row: DoubleArray, k: Int): Double {
        if (k <= 0 || k >= row.size - 1) return 0.0
        val a = row[k - 1]
        val b = row[k]
        val c = row[k + 1]
        val den = a - 2 * b + c
        if (den >= -1e-12) return 0.0
        return (0.5 * (a - c) / den * BIN_MS).coerceIn(-BIN_MS / 2.0, BIN_MS / 2.0)
    }

    private fun cuesInWindow(cues: List<SubtitleCue>, sync: SubtitleSync, reference: AutoSyncReference): Int {
        val from = reference.bins.first() * BIN_MS.toDouble()
        val to = (reference.bins.last() + 1) * BIN_MS.toDouble()
        return cues.count { sync.videoTimeOf(it.endMs.toDouble()) > from && sync.videoTimeOf(it.startMs.toDouble()) < to }
    }

    /**
     * Belirli bir hızda altyazı zamanı ekseninde 100 ms'lik "satır var" dizisi; yalnızca dinlenen aralığın ±(arama + pay)
     * çevresi kurulur, böylece uzun filmde de boyut sabittir.
     */
    private class Coverage(cues: List<SubtitleCue>, rate: Double, base: Double, centerMs: Double) {
        private val firstBin: Long
        private val cover: BooleanArray

        init {
            val span = (MAX_BINS * BIN_MS + 2 * SEARCH_MS + 10_000L) / rate
            val centerCue = (centerMs - base) / rate
            val fromMs = centerCue - span
            val toMs = centerCue + span
            firstBin = Math.floorDiv(fromMs.toLong(), BIN_MS)
            val size = ((toMs - fromMs) / BIN_MS).toInt() + 2
            cover = BooleanArray(size)
            for (cue in cues) {
                if (cue.endMs <= cue.startMs || cue.endMs < fromMs || cue.startMs > toMs) continue
                // Satırın ortası dilimin içindeyse dilim "satır var".
                val a = (Math.floorDiv(cue.startMs - BIN_MS / 2, BIN_MS) + 1 - firstBin).coerceAtLeast(0L)
                val b = (Math.floorDiv(cue.endMs - BIN_MS / 2, BIN_MS) - firstBin).coerceAtMost(size - 1L)
                for (i in a..b) cover[i.toInt()] = true
            }
        }

        private fun at(cueMs: Double): Boolean {
            val i = Math.floorDiv(cueMs.toLong(), BIN_MS) - firstBin
            return i >= 0 && i < cover.size && cover[i.toInt()]
        }

        /** Pearson ilintisi: referans (sıfır ortalamalı, normu [normX]) ile bu eşlemedeki "satır var" dizisi. */
        fun correlate(times: DoubleArray, x: DoubleArray, normX: Double, offset: Double, rate: Double): Double {
            var dot = 0.0
            var on = 0
            for (i in times.indices) {
                if (at((times[i] - offset) / rate)) {
                    dot += x[i]
                    on++
                }
            }
            val n = times.size
            // y ikili: Σy² = Σy = on. var(y)·n = on − on²/n.
            val varY = on - on.toDouble() * on / n
            if (varY < 1e-9) return 0.0
            return dot / (normX * sqrt(varY))
        }
    }
}
