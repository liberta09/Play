package com.kaan.play.data.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class SubtitleAutoSyncTest {

    private fun dialogue(seed: Int, lengthMs: Long) = AutoSyncFixtures.dialogue(seed, lengthMs)

    private fun speech(
        cues: List<SubtitleCue>,
        truth: SubtitleSync,
        fromMs: Long,
        lengthMs: Long,
        seed: Int = 7,
        noiseBursts: Int = 12,
    ) = AutoSyncFixtures.speech(cues, truth, fromMs, lengthMs, seed, noiseBursts)

    private fun assertMapping(expected: SubtitleSync, actual: SubtitleSync?, atVideoMs: Long, toleranceMs: Double = 300.0) {
        requireNotNull(actual)
        // Dinlenen aralıkta satırın videodaki yeri ±0,3 sn içinde olmalı.
        val cue = expected.cueTimeOf(atVideoMs)
        val diff = abs(actual.videoTimeOf(cue) - atVideoMs)
        assertTrue("eşleme farkı $diff ms (beklenen $expected, bulunan $actual)", diff <= toleranceMs)
    }

    // ---- bilinen kaymalar ----

    @Test
    fun `+3,2 sn kayma bulunur`() {
        val cues = dialogue(1, 7_200_000)
        val truth = SubtitleSync(3_200L)
        val ref = SubtitleAutoSync.speechReference(speech(cues, truth, 3_000_000, 120_000))
        val d = SubtitleAutoSync.analyze(cues, ref, final = true)
        assertEquals(d.logSummary(), AutoSyncDecision.Verdict.Apply, d.verdict)
        assertEquals(1.0, d.sync!!.rate, 0.0)
        assertEquals(3_200.0, d.sync!!.offsetMs.toDouble(), 300.0)
        assertNull(d.unitOffsetMs)
    }

    @Test
    fun `-7,5 sn kayma bulunur`() {
        val cues = dialogue(2, 7_200_000)
        val truth = SubtitleSync(-7_500L)
        val ref = SubtitleAutoSync.speechReference(speech(cues, truth, 1_800_000, 120_000))
        val d = SubtitleAutoSync.analyze(cues, ref, final = true)
        assertEquals(d.logSummary(), AutoSyncDecision.Verdict.Apply, d.verdict)
        assertEquals(1.0, d.sync!!.rate, 0.0)
        assertEquals(-7_500.0, d.sync!!.offsetMs.toDouble(), 300.0)
    }

    @Test
    fun `kayma yokken sonuç sıfır olur, mevcut ofsetten bağımsızdır`() {
        // Hesap ham satır zamanlarıyla yapılır: kullanıcı elle +4 sn verse de sonuç gerçek eşlemedir (≈0).
        val cues = dialogue(3, 7_200_000)
        val ref = SubtitleAutoSync.speechReference(speech(cues, SubtitleSync.NONE, 600_000, 120_000))
        val d = SubtitleAutoSync.analyze(cues, ref, final = true)
        assertEquals(AutoSyncDecision.Verdict.Apply, d.verdict)
        assertEquals(0.0, d.sync!!.offsetMs.toDouble(), 300.0)
    }

    @Test
    fun `25 - 23,976 hız oranı bulunur`() {
        val cues = dialogue(4, 7_200_000)
        val rate = 25.0 / (24000.0 / 1001.0)
        // 50. dakikada: oran yüzünden altyazı yaklaşık 2 dk kaymış; buna ek 1,1 sn sabit fark.
        val truth = SubtitleSync(1_100L, rate)
        val ref = SubtitleAutoSync.speechReference(speech(cues, truth, 3_000_000, 120_000))
        val d = SubtitleAutoSync.analyze(cues, ref, final = true)
        assertEquals(d.logSummary(), AutoSyncDecision.Verdict.Apply, d.verdict)
        assertEquals(rate, d.sync!!.rate, 1e-9)
        assertMapping(truth, d.sync, 3_060_000)
        assertMapping(truth, d.sync, 3_110_000)
    }

    @Test
    fun `hız düzeltmeli doğru eşleme teyitten geçer`() {
        // decide = analyze + 1 dışı hız teyidi (son 10 sn çıkarılınca da aynı eşleme eşikleri geçmeli).
        val cues = dialogue(4, 7_200_000)
        val rate = 25.0 / (24000.0 / 1001.0)
        val truth = SubtitleSync(1_100L, rate)
        val d = SubtitleAutoSync.decide(cues, speech(cues, truth, 3_000_000, 120_000), final = true)
        assertEquals(d.logSummary(), AutoSyncDecision.Verdict.Apply, d.verdict)
        assertEquals(rate, d.sync!!.rate, 1e-9)
        assertMapping(truth, d.sync, 3_060_000)
        assertTrue(!d.rateUnconfirmed)
    }

    @Test
    fun `filmin başlarında 25 - 24 oranı, 1 hızındaki yakın kaymaya tercih edilir`() {
        // Gerçek cihaz örneği (25 kare/sn için hazırlanmış altyazı, 6. dakika): 1 hızında ≈17 sn kayma da aranan aralıkta;
        // dinlenen 2 dk içinde satır aralıkları %4 gerilmiş olduğundan oranlı eşleme ayırt edilir. Log 1 hızının en iyisini de yazar.
        val cues = dialogue(9, 7_200_000)
        val truth = SubtitleSync(2_000L, 25.0 / 24.0)
        val ref = SubtitleAutoSync.speechReference(speech(cues, truth, 330_000, 120_000))
        val d = SubtitleAutoSync.analyze(cues, ref, final = true)
        assertEquals(d.logSummary(), AutoSyncDecision.Verdict.Apply, d.verdict)
        assertEquals(25.0 / 24.0, d.sync!!.rate, 1e-9)
        assertMapping(truth, d.sync, 340_000)
        assertMapping(truth, d.sync, 440_000)
        assertTrue(d.logSummary(), d.unitOffsetMs != null && d.unitScore < d.score)
    }

    @Test
    fun `yakın oranlar aynı eşlemeyi verince kayması sıfıra en yakın olan seçilir`() {
        // Gerçek oran 25/24, kayma 0; pencere 30. dakikada. 25/23,976 de ≈ −1,9 sn kaymayla pencerenin ortasında aynı eşlemeyi
        // verir ve skoru çok yakındır; o seçilmemeli.
        val wrongRate = 25.0 / (24000.0 / 1001.0)
        for (seed in listOf(11, 12, 13)) {
            val cues = dialogue(seed, 7_200_000)
            val truth = SubtitleSync(0L, 25.0 / 24.0)
            val ref = SubtitleAutoSync.speechReference(speech(cues, truth, 1_800_000, 120_000, seed = seed))
            val d = SubtitleAutoSync.analyze(cues, ref, final = true)
            assertEquals(d.logSummary(), AutoSyncDecision.Verdict.Apply, d.verdict)
            assertTrue(d.logSummary(), abs(d.sync!!.rate - wrongRate) > 1e-6)
            assertEquals(d.logSummary(), 25.0 / 24.0, d.sync!!.rate, 1e-9)
            assertEquals(d.logSummary(), 0.0, d.sync!!.offsetMs.toDouble(), 300.0)
            assertMapping(truth, d.sync, 1_860_000)
        }
    }

    @Test
    fun `hız 1 iken yakın oranlar seçilmez`() {
        val cues = dialogue(5, 7_200_000)
        val ref = SubtitleAutoSync.speechReference(speech(cues, SubtitleSync(2_000L), 4_000_000, 120_000))
        val d = SubtitleAutoSync.analyze(cues, ref, final = true)
        assertEquals(1.0, d.sync!!.rate, 0.0)
    }

    // ---- gürültü, sessizlik, güvensiz durum ----

    @Test
    fun `yalnızca gürültü - güven düşük, uygulanmaz`() {
        val cues = dialogue(6, 7_200_000)
        val r = Random(11)
        val bins = (0 until 1200).map {
            val p = 10.0.pow((-30.0 + r.nextDouble(-8.0, 8.0)) / 10).toFloat()
            SpeechBin(30_000 + it, p, p * 2)
        }
        val d = SubtitleAutoSync.analyze(cues, SubtitleAutoSync.speechReference(bins), final = true)
        assertEquals(d.logSummary(), AutoSyncDecision.Verdict.Reject, d.verdict)
    }

    @Test
    fun `sessiz bölüm - karar verilmez`() {
        val cues = dialogue(7, 7_200_000)
        val bins = (0 until 1200).map { SpeechBin(30_000 + it, 0f, 0f) }
        val d = SubtitleAutoSync.analyze(cues, SubtitleAutoSync.speechReference(bins), final = true)
        assertEquals(AutoSyncDecision.Verdict.Reject, d.verdict)
        assertNull(d.sync)
    }

    @Test
    fun `başka filmin altyazısı - uygulanmaz`() {
        val spoken = dialogue(8, 7_200_000)
        val other = dialogue(9, 7_200_000)
        val ref = SubtitleAutoSync.speechReference(speech(spoken, SubtitleSync.NONE, 2_400_000, 120_000))
        val d = SubtitleAutoSync.analyze(other, ref, final = true)
        assertEquals(d.logSummary(), AutoSyncDecision.Verdict.Reject, d.verdict)
    }

    @Test
    fun `dinlenen aralıkta altyazı yoksa uygulanmaz`() {
        val cues = dialogue(10, 7_200_000).filter { it.startMs < 1_000_000 || it.startMs > 1_400_000 }
        val ref = SubtitleAutoSync.speechReference(speech(dialogue(10, 7_200_000), SubtitleSync.NONE, 1_100_000, 120_000))
        val d = SubtitleAutoSync.analyze(cues, ref, final = true)
        assertEquals(AutoSyncDecision.Verdict.Reject, d.verdict)
    }

    @Test
    fun `30 sn'den az veriyle karar yok`() {
        val cues = dialogue(12, 7_200_000)
        val ref = SubtitleAutoSync.speechReference(speech(cues, SubtitleSync(3_000L), 600_000, 25_000))
        assertEquals(AutoSyncDecision.Verdict.Wait, SubtitleAutoSync.analyze(cues, ref, final = false).verdict)
        assertEquals(AutoSyncDecision.Verdict.Reject, SubtitleAutoSync.analyze(cues, ref, final = true).verdict)
    }

    @Test
    fun `güçlü sonuçta 3 dk beklenmeden erken biter`() {
        // 1.4.2: erken bitiş eşiği sıkılaştı (gerçek seste eski algoritma 50 sn'de z 8,6 ile yanlış uyguluyordu). Eski
        // 60 sn'lik pencere (z 4,5–5,9) artık beklenir; 90 sn'de karar çıkar (yine 3 dk dolmadan).
        val cues = dialogue(13, 7_200_000)
        val ref = SubtitleAutoSync.speechReference(speech(cues, SubtitleSync(-2_300L), 1_800_000, 90_000, noiseBursts = 3))
        val d = SubtitleAutoSync.analyze(cues, ref, final = false)
        assertEquals(d.logSummary(), AutoSyncDecision.Verdict.Apply, d.verdict)
        assertEquals(-2_300.0, d.sync!!.offsetMs.toDouble(), 300.0)
    }

    @Test
    fun `uzun filmde süre ve bellek sınırlı`() {
        // 3 saatlik film, 2 sa 50 dk'da dinleme; hesap film boyundan bağımsız kısa sürer.
        val cues = dialogue(14, 3 * 3_600_000L)
        assertTrue("satır ${cues.size}", cues.size > 1000)
        val collector = SpeechCollector()
        val all = speech(cues, SubtitleSync(5_000L), 10_200_000, 200_000)
        collector.add(all)
        assertEquals(SubtitleAutoSync.MAX_BINS, collector.size)
        assertTrue(collector.full)
        val started = System.nanoTime()
        val d = SubtitleAutoSync.analyze(cues, SubtitleAutoSync.speechReference(collector.snapshot()), final = true)
        val ms = (System.nanoTime() - started) / 1_000_000
        assertTrue("hesap $ms ms sürdü", ms < 3_000)
        assertEquals(d.logSummary(), AutoSyncDecision.Verdict.Apply, d.verdict)
        assertEquals(5_000.0, d.sync!!.offsetMs.toDouble(), 300.0)
    }

    @Test
    fun `toplayıcı aynı dilimi iki kez saymaz`() {
        val c = SpeechCollector(maxBins = 3)
        c.add(listOf(SpeechBin(1, 1f, 1f), SpeechBin(2, 1f, 1f)))
        c.add(listOf(SpeechBin(2, 2f, 2f), SpeechBin(3, 1f, 1f), SpeechBin(4, 1f, 1f)))
        assertEquals(listOf(1, 2, 3), c.snapshot().map { it.index })
        assertEquals(2f, c.snapshot()[1].band)
    }

    @Test
    fun `gömülü altyazı referansıyla kayma bulunur`() {
        val cues = dialogue(15, 7_200_000)
        val truth = SubtitleSync(4_000L)
        val observed = IntArray(1200) { 20_000 + it }
        val intervals = cues.map { truth.videoTimeOf(it.startMs.toDouble()).toLong()..truth.videoTimeOf(it.endMs.toDouble()).toLong() }
            .filter { it.last > 1_990_000 && it.first < 2_130_000 }
        val d = SubtitleAutoSync.analyze(cues, SubtitleAutoSync.cueReference(intervals, observed), final = true)
        assertEquals(AutoSyncDecision.Verdict.Apply, d.verdict)
        assertEquals(4_000.0, d.sync!!.offsetMs.toDouble(), 300.0)
    }

    // ---- eşleme ve zaman çizelgesi ----

    @Test
    fun `eşleme ileri ve geri dönüşümü tutarlı`() {
        val s = SubtitleSync(-1_500L, 25.0 / 24.0)
        assertEquals(60_000.0, s.cueTimeOf(s.videoTimeOf(60_000.0).toLong()), 1.0)
        assertTrue(SubtitleSync.NONE.isIdentity)
    }

    @Test
    fun `zaman çizelgesi hız oranını uygular`() {
        val timeline = SubtitleTimeline(listOf(SubtitleCue(100_000, 102_000, "a")))
        val rate = 25.0 / 24.0
        // Satır videoda 100000·rate = 104166 ms'de başlar.
        assertTrue(timeline.activeAt(103_000, 0L, rate).isEmpty())
        assertEquals(1, timeline.activeAt(104_500, 0L, rate).size)
        assertEquals(1, timeline.activeAt(104_500 + 500, 500L, rate).size)
        assertEquals(1, timeline.activeAt(100_500).size)
    }
}

class SpeechBandMeterTest {

    private fun tone(hz: Double, rate: Int, ms: Int, amp: Double = 0.5) =
        FloatArray(rate * ms / 1000) { (amp * sin(2 * PI * hz * it / rate)).toFloat() }

    private fun run(meter: SpeechBandMeter, samples: FloatArray): List<SpeechBin> {
        val out = ArrayList<SpeechBin>()
        meter.process(samples, samples.size, out::add)
        return out
    }

    @Test
    fun `konuşma bandındaki ses geçer, bant dışı bastırılır`() {
        val rate = 48_000
        val speechBins = run(SpeechBandMeter(rate).apply { reset(0) }, tone(1_000.0, rate, 1_000))
        val lowBins = run(SpeechBandMeter(rate).apply { reset(0) }, tone(60.0, rate, 1_000))
        val highBins = run(SpeechBandMeter(rate).apply { reset(0) }, tone(12_000.0, rate, 1_000))
        val inBand = speechBins.drop(2).map { it.band / it.total }.average()
        val low = lowBins.drop(2).map { it.band / it.total }.average()
        val high = highBins.drop(2).map { it.band / it.total }.average()
        assertTrue("bant içi $inBand", inBand > 0.8)
        assertTrue("60 Hz $low", low < 0.05)
        assertTrue("12 kHz $high", high < 0.05)
    }

    @Test
    fun `alçak ve yüksek bant ölçüleri ile 10 ms alt dilimler`() {
        val rate = 48_000
        val lowBins = run(SpeechBandMeter(rate).apply { reset(0) }, tone(60.0, rate, 1_000)).drop(2)
        val highBins = run(SpeechBandMeter(rate).apply { reset(0) }, tone(9_000.0, rate, 1_000)).drop(2)
        val midBins = run(SpeechBandMeter(rate).apply { reset(0) }, tone(1_000.0, rate, 1_000)).drop(2)
        assertTrue(lowBins.all { it.low / it.total > 0.8 && it.high / it.total < 0.05 })
        assertTrue(highBins.all { it.high / it.total > 0.8 && it.low / it.total < 0.05 })
        assertTrue(midBins.all { it.low / it.total < 0.1 && it.high / it.total < 0.1 })
        assertTrue(midBins.all { it.sub.size == 10 })
        // Alt dilimlerin ortalaması dilimin bant gücüdür.
        val b = midBins.first()
        assertEquals(b.band.toDouble(), b.sub.average(), b.band * 0.01)
    }

    @Test
    fun `dilimler medya zamanına göre numaralanır`() {
        val rate = 44_100
        val meter = SpeechBandMeter(rate).apply { reset(5_000_000L) } // 5. saniye
        val bins = run(meter, tone(800.0, rate, 1_000))
        // Son dilim henüz kapanmadı: 50..58 yayımlanır.
        assertEquals((50..58).toList(), bins.map { it.index })
        meter.reset(120_000_000L) // sarma: 120. saniyeden
        val after = run(meter, tone(800.0, rate, 300))
        assertEquals(listOf(1200, 1201), after.map { it.index })
    }
}
