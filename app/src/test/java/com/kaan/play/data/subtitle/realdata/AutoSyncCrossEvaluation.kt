package com.kaan.play.data.subtitle.realdata

import com.kaan.play.data.subtitle.AutoSyncAlternatives
import com.kaan.play.data.subtitle.AutoSyncDecision
import com.kaan.play.data.subtitle.SpeechBin
import com.kaan.play.data.subtitle.SubtitleAutoSync
import com.kaan.play.data.subtitle.SubtitleCue
import com.kaan.play.data.subtitle.SubtitleSync
import com.kaan.play.data.subtitle.realdata.AutoSyncRealData.Audio
import com.kaan.play.data.subtitle.realdata.AutoSyncRealData.Recording
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Bağımsız inceleme yöntemiyle kalıcı değerlendirme (Kullanıcı kararı 2026-12-21; Android'siz, yalnızca test kaynağında):
 *
 * (a) Doğru altyazı + ek kayma (0, +2, +5, −3, +20, −40 sn; ham dosya kendi hızıyla kaydırılır, Dallas'ta 25/24 kalır):
 *     cihazdaki akış ([deviceFlow]: her 100 dilimde ara karar, son dilimde final=true) ile doğru / yanlış / "Eşitlenemedi".
 * (b) Yanlış altyazı çapraz testi: her kaydın sesi + altyazı dosyası FARKLI her kaydın altyazısı; altyazının 8 bölgesi (dosya
 *     aralığının 1/9…8/9'u, tam sayı ms) dinlenen pencerenin ortasına ((ilk + son dilim) / 2 × 100 ms) kaydırılır. Her
 *     "uygula" yanlıştır. Dublajlı sesler (sesi dublaj olan kayıt) ayrı sayılır. Bu tanımla bağımsız incelemenin 1760 deneme /
 *     17 yanlış sonucu ve verdiği örnek değerler birebir tekrarlanır.
 * (c) Aynı çapraz deneme, "başka altyazıya geç" yolunun koşullarıyla: denetleyici gibi tüm dinlenen sesle tek son karar
 *     (`decide(final = true)`) + [AutoSyncAlternatives.acceptsCandidate].
 */
object AutoSyncCrossEvaluation {

    /** Ek kaymalar (ms). */
    val SHIFTS: List<Pair<String, Long>> = listOf("0" to 0L, "+2" to 2_000L, "+5" to 5_000L, "-3" to -3_000L, "+20" to 20_000L, "-40" to -40_000L)

    const val REGIONS = 8

    /** Denetleyicinin akışı: her [AutoSyncEvaluation.ANALYZE_EVERY_BINS] dilimde ara karar, veri bitince son karar. */
    fun deviceFlow(cues: List<SubtitleCue>, bins: List<SpeechBin>): AutoSyncDecision {
        var n = AutoSyncEvaluation.ANALYZE_EVERY_BINS
        while (n < bins.size) {
            val d = SubtitleAutoSync.decide(cues, bins.subList(0, n), final = false)
            if (d.verdict != AutoSyncDecision.Verdict.Wait) return d
            n += AutoSyncEvaluation.ANALYZE_EVERY_BINS
        }
        return SubtitleAutoSync.decide(cues, bins, final = true)
    }

    // ---- (a) ----

    class CorrectOutcome(val recording: Recording, val shift: String, val decision: AutoSyncDecision, val errorMs: Double?) {
        val applied get() = decision.verdict == AutoSyncDecision.Verdict.Apply
        val correct get() = applied && errorMs != null && errorMs <= AutoSyncEvaluation.TOLERANCE_MS
        val wrong get() = applied && !correct
    }

    fun correct(recordings: List<Recording>): List<CorrectOutcome> {
        val jobs = recordings.filter { it.audio == Audio.Original && it.truth != null }.flatMap { r -> SHIFTS.map { r to it } }
        return jobs.parallelStream().map { (r, s) ->
            val truth = r.truth!!
            // Ham altyazı dosyası (kendi hızıyla) kaydırılır: dosya' = dosya + kayma ⇒ video = (dosya' − kayma) × hız + ofset.
            val file = r.cues.map { SubtitleCue(it.startMs + s.second, it.endMs + s.second, "") }
            val expected = SubtitleSync((truth.offsetMs - s.second * truth.rate).roundToLong(), truth.rate)
            val d = deviceFlow(file, r.bins)
            CorrectOutcome(r, s.first, d, AutoSyncEvaluation.error(expected, d.sync, r))
        }.toList()
    }

    // ---- (b) ve (c) ----

    class CrossCase(val audio: Recording, val subtitle: Recording, val region: Int, val cues: List<SubtitleCue>)

    class CrossOutcome(val case: CrossCase, val flow: AutoSyncDecision, val single: AutoSyncDecision) {
        val dubbed get() = case.audio.audio == Audio.Dubbed

        /** (b) Açık altyazı yolu (cihaz akışı) uyguladı mı? */
        val flowApplied get() = flow.verdict == AutoSyncDecision.Verdict.Apply

        /** (c) "Başka altyazıya geç" yolu bu altyazıyı seçer miydi? */
        val alternativeAccepted get() = AutoSyncAlternatives.acceptsCandidate(single)

        /** (c) karşılaştırma: eski aday koşulu (yalnızca son karar "uygula"). */
        val singleApplied get() = single.verdict == AutoSyncDecision.Verdict.Apply
    }

    fun crossCases(recordings: List<Recording>): List<CrossCase> {
        val out = ArrayList<CrossCase>()
        for (a in recordings) {
            // Dinlenen pencerenin ortası (video zamanı) ve altyazı dosyasının aralığı (ilk satırın başı … son satırın sonu).
            val center = (a.firstBin + a.lastBin) / 2.0 * SubtitleAutoSync.BIN_MS
            for (s in recordings) {
                if (s === a || sameFile(a.cues, s.cues)) continue
                val start = s.cues.first().startMs
                val end = s.cues.last().endMs
                for (k in 1..REGIONS) {
                    val point = start + (end - start) * k / (REGIONS + 1)
                    val shift = (center - point).roundToLong()
                    out += CrossCase(a, s, k, s.cues.map { SubtitleCue(it.startMs + shift, it.endMs + shift, "") })
                }
            }
        }
        return out
    }

    private fun sameFile(x: List<SubtitleCue>, y: List<SubtitleCue>) =
        x.size == y.size && x.indices.all { x[it].startMs == y[it].startMs && x[it].endMs == y[it].endMs }

    fun cross(cases: List<CrossCase>): List<CrossOutcome> = cases.parallelStream().map { c ->
        CrossOutcome(c, deviceFlow(c.cues, c.audio.bins), SubtitleAutoSync.decide(c.cues, c.audio.bins, final = true))
    }.toList()

    // ---- rapor ----

    fun report(correct: List<CorrectOutcome>, cross: List<CrossOutcome>): String = buildString {
        appendLine("## (a) Doğru altyazı, ek kaymalı (cihaz akışı: her 100 dilimde karar, son dilimde final)")
        appendLine()
        appendLine("| Kayma | Deneme | Doğru (±0,5 sn) | Yanlış | Eşitlenemedi |")
        appendLine("|---|---|---|---|---|")
        for ((name, _) in SHIFTS) {
            val l = correct.filter { it.shift == name }
            appendLine("| $name | ${l.size} | ${l.count { it.correct }} | ${l.count { it.wrong }} | ${l.count { !it.applied }} |")
        }
        appendLine("| **Toplam** | ${correct.size} | ${frac(correct.count { it.correct }, correct.size)} | ${correct.count { it.wrong }} | ${correct.count { !it.applied }} |")
        appendLine()
        val failed = correct.filter { !it.applied }.groupBy { it.recording.name }.mapValues { it.value.size }
        appendLine("Eşitlenemedi olan kayıtlar: " + failed.entries.joinToString(", ") { "${it.key} (${it.value})" }.ifEmpty { "yok" })
        appendLine()

        appendLine("## (b) Yanlış altyazı çapraz testi (açık altyazı yolu, mevcut eşikler)")
        appendLine()
        appendLine(crossTable(cross) { it.flowApplied })
        appendLine("Yanlış uygulananlar:")
        appendLine()
        append(crossList(cross.filter { it.flowApplied }) { it.flow })
        appendLine()

        appendLine("## (c) Yanlış altyazı çapraz testi, \"başka altyazıya geç\" eşikleriyle (z ≥ ${AutoSyncAlternatives.MIN_Z}, alt-z ≥ ${AutoSyncAlternatives.MIN_PART_Z}, oran ≥ ${AutoSyncAlternatives.MIN_RATIO} + hız teyidi)")
        appendLine()
        appendLine("Aday denemesi denetleyicideki gibi tüm dinlenen sesle tek son karardır. Karşılaştırma için eski aday koşulu (son karar \"uygula\") da verilmiştir.")
        appendLine()
        appendLine("| Ses | Deneme | Eski koşulla seçilen | Yeni eşiklerle seçilen |")
        appendLine("|---|---|---|---|")
        for ((label, l) in groups(cross)) {
            appendLine("| $label | ${l.size} | ${frac(l.count { it.singleApplied }, l.size)} | ${frac(l.count { it.alternativeAccepted }, l.size)} |")
        }
        appendLine()
        appendLine("Yeni eşiklerle seçilenler:")
        appendLine()
        append(crossList(cross.filter { it.alternativeAccepted }) { it.single })
    }

    private fun groups(cross: List<CrossOutcome>) = listOf(
        "Özgün ses" to cross.filter { !it.dubbed },
        "Dublajlı ses" to cross.filter { it.dubbed },
        "Toplam" to cross,
    )

    private fun crossTable(cross: List<CrossOutcome>, applied: (CrossOutcome) -> Boolean): String = buildString {
        appendLine("| Ses | Deneme | Yanlış uygulama |")
        appendLine("|---|---|---|")
        for ((label, l) in groups(cross)) appendLine("| $label | ${l.size} | ${fracPrecise(l.count(applied), l.size)} |")
    }

    private fun crossList(l: List<CrossOutcome>, pick: (CrossOutcome) -> AutoSyncDecision): String = buildString {
        if (l.isEmpty()) { appendLine("(yok)"); return@buildString }
        appendLine("| Ses | Altyazı | Bölge | Eşleme | skor | z | alt-z | oran |")
        appendLine("|---|---|---|---|---|---|---|---|")
        for (o in l) {
            val d = pick(o)
            appendLine(
                "| ${o.case.audio.name} | ${o.case.subtitle.name} | ${o.case.region}/9 | " +
                    "${d.sync?.let { "${it.offsetMs} × ${"%.4f".format(Locale.ROOT, it.rate)}" } ?: "-"} | " +
                    "${"%.3f".format(Locale.ROOT, d.score)} | ${"%.1f".format(Locale.ROOT, d.zScore)} | ${"%.1f".format(Locale.ROOT, d.partZ)} | ${"%.2f".format(Locale.ROOT, d.ratio)} |",
            )
        }
    }

    private fun frac(a: Int, b: Int) = if (b == 0) "-" else "$a / $b (%${"%.0f".format(Locale.ROOT, 100.0 * a / b)})"

    private fun fracPrecise(a: Int, b: Int) = if (b == 0) "-" else "$a / $b (%${"%.2f".format(Locale.ROOT, 100.0 * a / b)})"
}
