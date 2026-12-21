package com.kaan.play.data.subtitle.realdata

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Gerçek veri değerlendirmesini çalıştırır ve tabloyu `build/autosync-eval/rapor.md` dosyasına yazar. Veri klasörü yoksa ya da
 * değerlendirme açılmamışsa ([AutoSyncRealData.enabled]) atlanır. Açıkken uygulamanın algoritması hiçbir yanlış altyazıda,
 * dublajlı seste ya da doğru kayıtta yanlış eşleme uygulamamalıdır.
 */
class AutoSyncRealDataTest {

    @Test
    fun evaluate() {
        val dir = AutoSyncRealData.dataDir()
        assumeTrue("gerçek veri değerlendirmesi kapalı", dir != null && AutoSyncRealData.enabled())
        val recordings = AutoSyncRealData.load(dir!!)
        val cases = AutoSyncEvaluation.cases(recordings)
        val before = AutoSyncEvaluation.run(AutoSyncEvaluation.baseline, cases)
        val after = AutoSyncEvaluation.run(AutoSyncEvaluation.production, cases)
        val report = buildString {
            appendLine("# Otomatik eşitleme — gerçek veri değerlendirmesi")
            appendLine()
            appendLine("Kayıtlar: " + recordings.joinToString(", ") { "${it.name} (${it.audio}, ${it.split}, doğru=${it.truth ?: "bilinmiyor"})" })
            appendLine()
            for ((title, outcomes) in listOf("Önce (temel çizgi)" to before, "Sonra (uygulama)" to after)) {
                appendLine("## $title")
                appendLine()
                appendLine(AutoSyncEvaluation.table("$title — ayarlama kümesi", AutoSyncEvaluation.splitOf(outcomes, AutoSyncRealData.Split.Tune)))
                appendLine(AutoSyncEvaluation.table("$title — doğrulama kümesi", AutoSyncEvaluation.splitOf(outcomes, AutoSyncRealData.Split.Validate)))
            }
            appendLine("## Ayrıntı — önce")
            appendLine()
            append(AutoSyncEvaluation.details(before))
            appendLine()
            appendLine("## Ayrıntı — sonra")
            appendLine()
            append(AutoSyncEvaluation.details(after))
        }
        val out = File("build/autosync-eval").apply { mkdirs() }
        File(out, "rapor.md").writeText(report)
        println(report)
        val wrong = after.filter { it.case.kind == AutoSyncEvaluation.Kind.Correct && it.wrongApply || it.case.kind != AutoSyncEvaluation.Kind.Correct && it.applied }
        assertEquals("yanlış uygulama: " + wrong.joinToString { "${it.case.recording.name}/${it.case.label}" }, 0, wrong.size)
    }
}
