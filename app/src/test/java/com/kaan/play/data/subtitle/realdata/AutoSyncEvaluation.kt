package com.kaan.play.data.subtitle.realdata

import com.kaan.play.data.subtitle.AutoSyncDecision
import com.kaan.play.data.subtitle.SpeechBin
import com.kaan.play.data.subtitle.SubtitleAutoSync
import com.kaan.play.data.subtitle.SubtitleCue
import com.kaan.play.data.subtitle.SubtitleSync
import com.kaan.play.data.subtitle.realdata.AutoSyncRealData.Audio
import com.kaan.play.data.subtitle.realdata.AutoSyncRealData.Recording
import com.kaan.play.data.subtitle.realdata.AutoSyncRealData.Split
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Gerçek veride otomatik eşitlemenin çevrimdışı değerlendirmesi (Android'siz). Doğru senkronu kanıtlı her kayıtta altyazı
 * bilinen kaymalarla bozulur (+2, +5, −3, +20, −40 sn ve 25/23,976 kare hızı) ve bulunan eşleme ölçülür; yanlış altyazı
 * (aynı dizinin başka bölümü, başka içerik) ve dublajlı ses kayıtlarında yalnızca karar ölçülür (her uygulama yanlıştır).
 */
object AutoSyncEvaluation {

    fun interface Analyzer {
        fun analyze(cues: List<SubtitleCue>, bins: List<SpeechBin>): AutoSyncDecision
    }

    /**
     * Denetleyicinin akışı (SubtitleController): her [ANALYZE_EVERY_BINS] dilimde o ana kadarki veriyle ara karar (yalnızca
     * erken bitirecek kadar güçlüyse uygular), veri bitince son karar. Böylece erken bitişte yanlış uygulama da ölçülür.
     * Erken bitiş en az 450 dilim istediği için ara kararlar 500 dilimden başlar (daha önce hep "bekle").
     */
    private fun progressive(bins: List<SpeechBin>, step: (List<SpeechBin>, Boolean) -> AutoSyncDecision): AutoSyncDecision {
        var n = FIRST_PROGRESSIVE_BINS
        while (n < bins.size) {
            val d = step(bins.subList(0, n), false)
            if (d.verdict != AutoSyncDecision.Verdict.Wait) return d
            n += ANALYZE_EVERY_BINS
        }
        return step(bins, true)
    }

    const val ANALYZE_EVERY_BINS = 100
    private const val FIRST_PROGRESSIVE_BINS = 500

    /** Temel çizgi: bu turdan önceki algoritma (donmuş kopya), aynı akışla. */
    val baseline = Analyzer { cues, bins ->
        progressive(bins) { b, final -> BaselineAutoSync.analyze(cues, BaselineAutoSync.speechReference(b), final) }
    }

    /** Uygulamadaki algoritma, denetleyicinin akışıyla. */
    val production = Analyzer { cues, bins ->
        progressive(bins) { b, final -> SubtitleAutoSync.analyze(cues, SubtitleAutoSync.speechReference(b), final) }
    }

    enum class Kind { Correct, WrongEpisode, OtherContent, Dubbed }

    class Case(
        val kind: Kind,
        val recording: Recording,
        val label: String,
        val cues: List<SubtitleCue>,
        /** Doğru eşleme (yalnızca [Kind.Correct]). */
        val expected: SubtitleSync?,
    )

    class Outcome(val case: Case, val decision: AutoSyncDecision, val errorMs: Double?) {
        val applied: Boolean get() = decision.verdict == AutoSyncDecision.Verdict.Apply
        val peakCorrect: Boolean get() = errorMs != null && errorMs <= TOLERANCE_MS
        val correctApply: Boolean get() = applied && peakCorrect
        val wrongApply: Boolean get() = applied && !peakCorrect
    }

    const val TOLERANCE_MS = 500.0

    private val NTSC = 24000.0 / 1001.0
    val PAL_RATE = 25.0 / NTSC

    /** Bilinen bozulmalar: ad, kayma (ms), altyazı dosyasının hız oranı (dosya = video / oran). */
    val DISTORTIONS: List<Triple<String, Long, Double>> = listOf(
        Triple("0", 0L, 1.0),
        Triple("+2", 2_000L, 1.0),
        Triple("+5", 5_000L, 1.0),
        Triple("-3", -3_000L, 1.0),
        Triple("+20", 20_000L, 1.0),
        Triple("-40", -40_000L, 1.0),
        Triple("25/23.976", 0L, PAL_RATE),
    )

    /** Yanlış altyazı denemelerinde dosyaya uygulanan kaymalar (her biri ayrı bir yanlış deneme). */
    private val WRONG_SHIFTS = listOf(0L, 5_000L, -3_000L)

    fun cases(recordings: List<Recording>): List<Case> {
        val out = ArrayList<Case>()
        for (r in recordings) {
            val truth = r.truth
            if (r.audio == Audio.Original && truth != null) {
                // Doğru zamanlar (video ekseninde) → bilinen bozulma.
                val video = r.cues.map { c ->
                    SubtitleCue(truth.videoTimeOf(c.startMs.toDouble()).roundToLong(), truth.videoTimeOf(c.endMs.toDouble()).roundToLong(), "")
                }
                for ((name, shift, rate) in DISTORTIONS) {
                    val file = video.map { c ->
                        SubtitleCue(((c.startMs + shift) / rate).roundToLong(), ((c.endMs + shift) / rate).roundToLong(), "")
                    }
                    // dosya = (video + kayma) / oran  ⇒  video = dosya × oran − kayma
                    out += Case(Kind.Correct, r, name, file, SubtitleSync(-shift, rate))
                }
            }
            if (r.audio == Audio.Dubbed) {
                for (shift in listOf(0L, 5_000L, -3_000L, 20_000L)) {
                    out += Case(Kind.Dubbed, r, "dublaj ${shift / 1000}", r.cues.shifted(shift), null)
                }
            }
            if (r.audio == Audio.Original) {
                // Aynı dizinin başka bölümünün altyazısı.
                for (other in recordings) {
                    if (other === r || r.series == null || other.series != r.series || other.episode == r.episode) continue
                    if (out.any { it.kind == Kind.WrongEpisode && it.recording === r && it.label.startsWith(other.name) }) continue
                    for (shift in WRONG_SHIFTS) out += Case(Kind.WrongEpisode, r, "${other.name} ${shift / 1000}", other.cues.shifted(shift), null)
                }
                // Başka içeriğin altyazısı (dizi/film farklı).
                for (other in recordings) {
                    if (other === r || (r.series != null && other.series == r.series)) continue
                    out += Case(Kind.OtherContent, r, other.name, other.cues, null)
                }
            }
        }
        return out
    }

    private fun List<SubtitleCue>.shifted(ms: Long) = map { SubtitleCue(it.startMs + ms, it.endMs + ms, "") }

    fun run(analyzer: Analyzer, cases: List<Case>): List<Outcome> = cases.map { c ->
        val d = analyzer.analyze(c.cues, c.recording.bins)
        Outcome(c, d, c.expected?.let { error(it, d.sync, c.recording) })
    }

    /** Dinlenen aralığın ortasında bulunan eşlemenin doğrusundan farkı (ms). */
    fun error(expected: SubtitleSync, found: SubtitleSync?, r: Recording): Double? {
        found ?: return null
        val center = ((r.firstBin + r.lastBin) / 2.0 + 0.5) * SubtitleAutoSync.BIN_MS
        val cue = expected.cueTimeOf(center.roundToLong())
        return abs(found.videoTimeOf(cue) - center)
    }

    // ---- tablo ----

    fun table(title: String, outcomes: List<Outcome>): String = buildString {
        appendLine("### $title")
        appendLine()
        val correct = outcomes.filter { it.case.kind == Kind.Correct }
        val negatives = outcomes.filter { it.case.kind != Kind.Correct }
        appendLine("| Ölçü | Değer |")
        appendLine("|---|---|")
        appendLine("| Doğru kayıt × bilinen kayma | ${correct.size} (${correct.map { it.case.recording.name }.distinct().size} kayıt) |")
        appendLine("| Doğru uygulama (±0,5 sn) | ${frac(correct.count { it.correctApply }, correct.size)} |")
        appendLine("| En iyi tepe doğru yerde (karardan bağımsız) | ${frac(correct.count { it.peakCorrect }, correct.size)} |")
        appendLine("| Doğru kayıtta yanlış uygulama | ${correct.count { it.wrongApply }} |")
        appendLine("| Doğru kayıtta \"Eşitlenemedi\" | ${frac(correct.count { !it.applied }, correct.size)} |")
        for (k in listOf(Kind.WrongEpisode, Kind.OtherContent, Kind.Dubbed)) {
            val l = negatives.filter { it.case.kind == k }
            if (l.isEmpty()) continue
            appendLine("| ${kindName(k)}: yanlış uygulama | ${l.count { it.applied }} / ${l.size} |")
        }
        appendLine()
        appendLine("Kayma başına doğru uygulama: " + DISTORTIONS.joinToString(", ") { (n, _, _) ->
            val l = correct.filter { it.case.label == n }
            "$n ${l.count { it.correctApply }}/${l.size}"
        })
        appendLine()
        appendLine("| Dağılım (en küçük / ortanca / en büyük) | skor | z | oran | altz | uyum 3/2/1/0 |")
        appendLine("|---|---|---|---|---|---|")
        fun row(name: String, l: List<Outcome>) {
            if (l.isEmpty()) return
            appendLine(
                "| $name (${l.size}) | ${stats(l.map { it.decision.score })} | ${stats(l.map { it.decision.zScore })} | " +
                    "${stats(l.map { it.decision.ratio })} | ${stats(l.map { it.decision.partZ })} | ${(3 downTo 0).joinToString("/") { a -> l.count { it.decision.agree == a }.toString() }} |",
            )
        }
        row("Doğru kayıt, tepe doğru", correct.filter { it.peakCorrect })
        row("Doğru kayıt, tepe yanlış", correct.filter { !it.peakCorrect })
        for (k in listOf(Kind.WrongEpisode, Kind.OtherContent, Kind.Dubbed)) row(kindName(k), negatives.filter { it.case.kind == k })
        appendLine()
    }

    fun details(outcomes: List<Outcome>): String = buildString {
        appendLine("| Kayıt | Tür | Deneme | Karar | Hata (ms) | Eşleme | skor | z | oran | uyum |")
        appendLine("|---|---|---|---|---|---|---|---|---|---|")
        for (o in outcomes) {
            val d = o.decision
            appendLine(
                "| ${o.case.recording.name} | ${kindName(o.case.kind)} | ${o.case.label} | ${d.verdict} | " +
                    "${o.errorMs?.let { "%.0f".format(Locale.ROOT, it) } ?: "-"} | " +
                    "${d.sync?.let { "${it.offsetMs} × ${"%.4f".format(Locale.ROOT, it.rate)}" } ?: "-"} | " +
                    "${"%.3f".format(Locale.ROOT, d.score)} | ${"%.1f".format(Locale.ROOT, d.zScore)} | ${"%.2f".format(Locale.ROOT, d.ratio)} | ${d.agree}/3 ${"%.1f".format(Locale.ROOT, d.partZ)} |",
            )
        }
    }

    fun splitOf(outcomes: List<Outcome>, split: Split) = outcomes.filter { it.case.recording.split == split }

    private fun kindName(k: Kind) = when (k) {
        Kind.Correct -> "doğru"
        Kind.WrongEpisode -> "başka bölüm altyazısı"
        Kind.OtherContent -> "başka içerik altyazısı"
        Kind.Dubbed -> "dublajlı ses"
    }

    private fun frac(a: Int, b: Int) = if (b == 0) "-" else "$a / $b (%${"%.0f".format(Locale.ROOT, 100.0 * a / b)})"

    private fun stats(v: List<Double>): String {
        if (v.isEmpty()) return "-"
        val s = v.sorted()
        val med = if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
        return "%.2f / %.2f / %.2f".format(Locale.ROOT, s.first(), med, s.last())
    }
}
