package com.kaan.play.data.subtitle.realdata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Bağımsız inceleme yöntemiyle kalıcı değerlendirme ([AutoSyncCrossEvaluation]); tabloyu `build/autosync-eval/capraz.md`
 * dosyasına yazar. [AutoSyncRealDataTest] gibi yalnızca istenince çalışır ([AutoSyncRealData.enabled]).
 *
 * Beklenen (Kullanıcı kararı 2026-12-21): (a) ≥ %80 doğru ve 0 yanlış; (c) dublajlı ses hariç "başka altyazıya geç" eşikleriyle
 * yanlış seçim 0. (b) yalnızca raporlanır (dublajlı seste otomatik eşitleme zaten başlatılmaz).
 */
class AutoSyncCrossEvaluationTest {

    @Test
    fun evaluate() {
        val dir = AutoSyncRealData.dataDir()
        assumeTrue("gerçek veri değerlendirmesi kapalı", dir != null && AutoSyncRealData.enabled())
        val recordings = AutoSyncRealData.load(dir!!)
        val correct = AutoSyncCrossEvaluation.correct(recordings)
        val cross = AutoSyncCrossEvaluation.cross(AutoSyncCrossEvaluation.crossCases(recordings))
        val report = "# Otomatik eşitleme — bağımsız yöntemle çapraz değerlendirme\n\n" + AutoSyncCrossEvaluation.report(correct, cross)
        val out = File("build/autosync-eval").apply { mkdirs() }
        File(out, "capraz.md").writeText(report)
        println(report)
        assertEquals("(a) yanlış uygulama", 0, correct.count { it.wrong })
        assertTrue("(a) doğru oranı < %80", correct.count { it.correct } * 100 >= correct.size * 80)
        assertEquals("(c) dublaj hariç yanlış seçim", 0, cross.count { !it.dubbed && it.alternativeAccepted })
    }
}
