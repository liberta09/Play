package com.kaan.play.data.subtitle.realdata

import com.kaan.play.data.subtitle.SubtitleAutoSync
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.sqrt

/**
 * Her kayıt için ölçü × hız başına tüm pencerenin ve üç alt pencerenin en iyi kaymasını `build/autosync-eval/pencereler.txt`
 * dosyasına yazar ([GroundTruth]). Etiketlerdeki "doğru" kaymalar bu tablodan (ve ekran görüntülerinden) okunmuştur.
 */
class GroundTruthTest {

    @Test
    fun windows() {
        val dir = AutoSyncRealData.dataDir()
        assumeTrue("gerçek veri değerlendirmesi kapalı", dir != null && AutoSyncRealData.enabled())
        val sb = StringBuilder()
        val offs = GroundTruth.offsets()
        for (r in AutoSyncRealData.load(dir!!)) {
            val idx = IntArray(r.bins.size) { r.bins[it].index }
            val feats = GroundTruth.features(r.bins)
            sb.appendLine("## ${r.name} ${r.audio} dilim=${r.bins.size} ${idx.first() / 10}-${idx.last() / 10} sn kayıtlı=${r.recordedSync}")
            val composite = SubtitleAutoSync.speechReference(r.bins).values.map { it.toDouble() }.toDoubleArray()
            for ((name, w) in listOf("bileşik" to 0, "band" to 50, "band-total" to 20, "mod3" to 20, "flux" to 20)) {
                val x = if (w == 0) composite else GroundTruth.detrend(idx, feats[name]!!, w, if (name.startsWith("band")) 12.0 else 1e9)
                for (rate in listOf(1.0, 25.0 / 24.0, AutoSyncEvaluation.PAL_RATE)) {
                    val parts = (0..3).map { p ->
                        val mask = if (p == 0) null else BooleanArray(idx.size) { it * 3 / idx.size == p - 1 }
                        val c = GroundTruth.curve(r.cues, idx, x, rate, offs, mask)
                        val k = c.indices.maxByOrNull { c[it] }!!
                        val m = c.average()
                        val sd = sqrt(c.sumOf { (it - m) * (it - m) } / c.size)
                        "%6d(%.2f z%.1f)".format(Locale.ROOT, offs[k], c[k], (c[k] - m) / sd)
                    }
                    sb.appendLine("%-10s w=%-2d hız=%.4f  tam=%s  üçte=%s".format(Locale.ROOT, name, w, rate, parts[0], parts.drop(1).joinToString(" ")))
                }
            }
        }
        File("build/autosync-eval").mkdirs()
        File("build/autosync-eval/pencereler.txt").writeText(sb.toString())
    }
}
