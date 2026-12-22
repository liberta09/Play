package com.kaan.play.data.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoSyncRateConfirmationTest {

    private val pal = 25.0 / 24.0
    private val mid = 650_000L

    private fun decision(
        verdict: AutoSyncDecision.Verdict,
        sync: SubtitleSync?,
        z: Double = 7.0,
        ratio: Double = 2.0,
        partZ: Double = 4.0,
        cues: Int = 30,
    ) = AutoSyncDecision(verdict, sync, 0.2, z, ratio, 1800, cues, agree = 2, partZ = partZ)

    @Test
    fun `1 hızındaki karara dokunulmaz, önceki analiz istenmez`() {
        val d = decision(AutoSyncDecision.Verdict.Apply, SubtitleSync(-5_000, 1.0))
        val out = AutoSyncRateConfirmation.confirm(d, final = true, midVideoMs = mid) { error("çağrılmamalı") }
        assertSame(d, out)
    }

    @Test
    fun `uygulama dışı kararlar aynen döner`() {
        val wait = decision(AutoSyncDecision.Verdict.Wait, SubtitleSync(58_590, pal))
        val reject = decision(AutoSyncDecision.Verdict.Reject, SubtitleSync(58_590, pal))
        assertSame(wait, AutoSyncRateConfirmation.confirm(wait, false, mid) { error("çağrılmamalı") })
        assertSame(reject, AutoSyncRateConfirmation.confirm(reject, true, mid) { error("çağrılmamalı") })
    }

    @Test
    fun `1 dışı hız, önceki analiz aynı eşlemeyi eşiklerle veriyorsa uygulanır`() {
        val d = decision(AutoSyncDecision.Verdict.Apply, SubtitleSync(-34_430, 1.04271))
        val before = decision(AutoSyncDecision.Verdict.Wait, SubtitleSync(-34_440, 1.04271), z = 4.6, ratio = 1.1, partZ = 2.6)
        val out = AutoSyncRateConfirmation.confirm(d, final = true, midVideoMs = mid) { before }
        assertEquals(AutoSyncDecision.Verdict.Apply, out.verdict)
        assertFalse(out.rateUnconfirmed)
    }

    @Test
    fun `1 dışı hız, önceki analizin alt pencere uyumu eşiğin altındaysa son kararda eşitlenemedi`() {
        // Gerçek veri: başka içeriğin altyazısı son 100 dilimde alt pencere uyumu 1,6 → 4,7 sıçradı.
        val d = decision(AutoSyncDecision.Verdict.Apply, SubtitleSync(58_590, pal), z = 7.0, ratio = 2.01, partZ = 4.7)
        val before = decision(AutoSyncDecision.Verdict.Wait, SubtitleSync(58_590, pal), z = 4.8, ratio = 1.47, partZ = 1.6)
        val final = AutoSyncRateConfirmation.confirm(d, final = true, midVideoMs = mid) { before }
        assertEquals(AutoSyncDecision.Verdict.Reject, final.verdict)
        assertTrue(final.rateUnconfirmed)
        assertTrue(final.logSummary().endsWith(" hız_teyidi=yok"))
        val early = AutoSyncRateConfirmation.confirm(d, final = false, midVideoMs = mid) { before }
        assertEquals(AutoSyncDecision.Verdict.Wait, early.verdict)
    }

    @Test
    fun `1 dışı hız, önceki analiz başka eşleme ya da veri yok ise uygulanmaz`() {
        val d = decision(AutoSyncDecision.Verdict.Apply, SubtitleSync(-20, 1.04271))
        val other = decision(AutoSyncDecision.Verdict.Wait, SubtitleSync(2_000, 1.04271))
        assertEquals(AutoSyncDecision.Verdict.Reject, AutoSyncRateConfirmation.confirm(d, true, mid) { other }.verdict)
        assertEquals(AutoSyncDecision.Verdict.Reject, AutoSyncRateConfirmation.confirm(d, true, mid) { null }.verdict)
        val noSync = decision(AutoSyncDecision.Verdict.Wait, null)
        assertEquals(AutoSyncDecision.Verdict.Reject, AutoSyncRateConfirmation.confirm(d, true, mid) { noSync }.verdict)
        val fewCues = decision(AutoSyncDecision.Verdict.Wait, SubtitleSync(-20, 1.04271), cues = SubtitleAutoSync.MIN_CUES - 1)
        assertEquals(AutoSyncDecision.Verdict.Reject, AutoSyncRateConfirmation.confirm(d, true, mid) { fewCues }.verdict)
    }

    @Test
    fun `aynı eşleme pencere ortasında karşılaştırılır`() {
        // Farklı hız/ofset çifti, pencere ortasında aynı yere koyuyorsa aynıdır (Dallas: 25/23,976 ile 25/24 çiftleri).
        val a = SubtitleSync(-34_430, 25.0 / (24_000.0 / 1001.0))
        val b = SubtitleSync(-33_780, pal)
        assertTrue(AutoSyncRateConfirmation.sameMapping(a, b, mid))
        assertFalse(AutoSyncRateConfirmation.sameMapping(a, SubtitleSync(-33_780 + 600, pal), mid))
        assertFalse(AutoSyncRateConfirmation.sameMapping(a, null, mid))
    }
}
