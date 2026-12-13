@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.kaan.play.ui.player

import com.kaan.play.data.model.MediaType
import com.kaan.play.data.stream.PlayableStream
import com.kaan.play.data.stream.StreamRequest
import com.kaan.play.data.stream.StreamSource
import com.kaan.play.data.stream.StreamSubtitle
import com.kaan.play.data.subtitle.AutoSyncFixtures
import com.kaan.play.data.subtitle.FakeSubtitleDao
import com.kaan.play.data.subtitle.SpeechActivitySource
import com.kaan.play.data.subtitle.SpeechBin
import com.kaan.play.data.subtitle.SubtitleCue
import com.kaan.play.data.subtitle.SubtitleItem
import com.kaan.play.data.subtitle.SubtitleLoad
import com.kaan.play.data.subtitle.SubtitleMemory
import com.kaan.play.data.subtitle.SubtitleProvider
import com.kaan.play.data.subtitle.SubtitleSync
import com.kaan.play.data.subtitle.SubtitleTrack
import com.kaan.play.data.subtitle.TrackLoader
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Otomatik eşitlemenin oynatıcıdaki akışı: dinleme, erken bitiş, iptal, geri al, kalıcılık. Ses ve zaman sahtedir. */
class SubtitleAutoSyncControllerTest {

    /** Her 500 ms'lik adımda oynuyorsa 5 dilim (gerçek zamanlı oynatma) verir. */
    private class FakeSpeech(private val bins: List<SpeechBin>, private val host: FakeHost) : SpeechActivitySource {
        var started = 0
        var stopped = 0
        private var next = 0
        var listening = false

        override fun start() { started++; listening = true }
        override fun stop() { stopped++; listening = false }
        override fun drain(): List<SpeechBin> {
            if (!listening || !host.playing || next >= bins.size) return emptyList()
            val out = bins.subList(next, minOf(bins.size, next + 5)).toList()
            next += out.size
            host.position = (out.last().index + 1) * 100L
            return out
        }
    }

    private class FakeHost : SubtitleHost {
        var position = 0L
        var playing = true
        var speech: SpeechActivitySource? = null
        var embedded: List<EmbeddedSubtitle> = emptyList()

        override fun positionMs() = position
        override fun embeddedSubtitles() = embedded
        override fun selectEmbeddedSubtitle(index: Int) = Unit
        override fun disableEmbeddedSubtitles() = Unit
        override fun isPlaying() = playing
        override fun speechActivity() = speech
    }

    private val request = StreamRequest(475557, "tt7286456", MediaType.Movie)
    private val url = "https://s/tr.srt"
    private val cues = AutoSyncFixtures.dialogue(21, 7_200_000)

    private fun stream() = PlayableStream(
        source = StreamSource(7, "Akış"), url = "https://v/1.mp4", resolution = 1080, sizeBytes = null, headers = emptyMap(),
        subtitles = listOf(StreamSubtitle(url, "tur")), language = null,
    )

    private inner class Env(scope: TestScope, val dao: FakeSubtitleDao = FakeSubtitleDao(), spokenCues: List<SubtitleCue> = cues, truth: SubtitleSync = SubtitleSync.NONE, noise: Int = 12, from: Long = 1_200_000) {
        val host = FakeHost()
        val speech = FakeSpeech(AutoSyncFixtures.speech(spokenCues, truth, from, 130_000, noiseBursts = noise), host).also { host.speech = it }
        private val loader = TrackLoader { track ->
            if (track.url == url) SubtitleLoad.Loaded(cues, "UTF-8", fromCache = false) else SubtitleLoad.Failed(SubtitleLoad.Reason.Http)
        }
        val controller = SubtitleController(
            scope = scope.backgroundScope,
            playback = host,
            request = request,
            loader = loader,
            memory = SubtitleMemory(dao),
            provider = SubtitleProvider { emptyFlow() },
            preferredLanguage = { "tr" },
            persist = scope.backgroundScope,
            io = StandardTestDispatcher(scope.testScheduler),
        ).also { it.attach { } }

        init {
            host.position = 1_200_000
            controller.setStream(stream())
            controller.start()
        }
    }

    @Test
    fun `elle +4 sn verilmiş altyazı otomatik eşitlemeyle sıfıra döner, kalıcı yazılır, geri alınabilir`() = runTest {
        val env = Env(this)
        runCurrent()
        assertTrue(env.controller.canAutoSync)
        env.controller.adjustOffset(4_000)
        advanceTimeBy(1_000)
        assertEquals(4_000L, env.dao.offsets.values.single().offsetMs)

        env.controller.startAutoSync()
        runCurrent()
        assertTrue(env.controller.autoSync is AutoSyncState.Listening)
        advanceTimeBy(130_000)
        runCurrent()

        val state = env.controller.autoSync
        assertTrue("durum $state", state is AutoSyncState.Applied)
        assertEquals(0.0, env.controller.offsetMs.toDouble(), 300.0)
        assertEquals(1.0, env.controller.rate, 0.0)
        assertEquals(-4_000.0, (state as AutoSyncState.Applied).shiftMs.toDouble(), 300.0)
        assertFalse(state.rateChanged)
        assertTrue(env.controller.autoSyncNotice)
        assertEquals(1, env.speech.stopped)
        advanceTimeBy(1_000)
        // Sonuç ≈0: tam 0 ise satır silinir, değilse küçük değer yazılır.
        assertTrue(env.dao.offsets.values.all { kotlin.math.abs(it.offsetMs) <= 300 })

        // Elle ayar düğmeleri uygulanan değerin üstüne çalışır.
        val applied = env.controller.offsetMs
        env.controller.adjustOffset(100)
        assertEquals(applied + 100, env.controller.offsetMs)
        env.controller.adjustOffset(-100)

        env.controller.undoAutoSync()
        assertEquals(4_000L, env.controller.offsetMs)
        assertEquals(AutoSyncState.Idle, env.controller.autoSync)
        advanceTimeBy(1_000)
        assertEquals(4_000L, env.dao.offsets.values.single().offsetMs)
    }

    @Test
    fun `güçlü sonuçta 2 dk dolmadan erken biter`() = runTest {
        // Yoğun diyaloglu bölüm (30. dk): 50 sn'lik veride karar çıkar.
        val env = Env(this, truth = SubtitleSync(-6_000L), noise = 2, from = 1_800_000)
        runCurrent()
        env.controller.startAutoSync()
        advanceTimeBy(80_000)
        runCurrent()
        assertTrue(env.controller.autoSync is AutoSyncState.Applied)
        assertEquals(-6_000.0, env.controller.offsetMs.toDouble(), 300.0)
    }

    @Test
    fun `duraklatılınca bekler, ses yok sayılmaz`() = runTest {
        val env = Env(this)
        runCurrent()
        env.host.playing = false
        env.controller.startAutoSync()
        advanceTimeBy(60_000)
        assertTrue(env.controller.autoSync is AutoSyncState.Listening)
        env.host.playing = true
        advanceTimeBy(130_000)
        runCurrent()
        assertTrue(env.controller.autoSync is AutoSyncState.Applied)
    }

    @Test
    fun `oynarken hiç ses dilimi gelmezse ses okunamadı der, hiçbir şey değişmez`() = runTest {
        val env = Env(this)
        runCurrent()
        env.controller.adjustOffset(1_500)
        env.host.speech = object : SpeechActivitySource {
            override fun start() = Unit
            override fun stop() = Unit
            override fun drain() = emptyList<SpeechBin>()
        }
        env.controller.startAutoSync()
        advanceTimeBy(16_000)
        assertEquals(AutoSyncState.Failed(AutoSyncFailure.NoAudio), env.controller.autoSync)
        assertEquals(1_500L, env.controller.offsetMs)
    }

    @Test
    fun `başka içeriğin konuşmasıyla güvensiz - hiçbir şey değişmez`() = runTest {
        val env = Env(this, spokenCues = AutoSyncFixtures.dialogue(99, 7_200_000))
        runCurrent()
        env.controller.adjustOffset(-50_000)
        env.controller.startAutoSync()
        advanceTimeBy(130_000)
        runCurrent()
        assertEquals(AutoSyncState.Failed(AutoSyncFailure.NotConfident), env.controller.autoSync)
        assertEquals(-50_000L, env.controller.offsetMs)
    }

    @Test
    fun `iptal, altyazı ya da kaynak değişince hiçbir şey değişmez`() = runTest {
        val env = Env(this, truth = SubtitleSync(3_000L))
        runCurrent()
        env.controller.adjustOffset(-50_000)

        env.controller.startAutoSync()
        advanceTimeBy(15_000)
        env.controller.cancelAutoSync()
        runCurrent()
        assertEquals(AutoSyncState.Idle, env.controller.autoSync)
        assertEquals(-50_000L, env.controller.offsetMs)
        assertEquals(1, env.speech.stopped)
        advanceTimeBy(130_000)
        assertEquals(-50_000L, env.controller.offsetMs)

        env.controller.startAutoSync()
        advanceTimeBy(10_000)
        env.controller.setStream(stream()) // kaynak değişti
        runCurrent()
        assertEquals(AutoSyncState.Idle, env.controller.autoSync)
        assertEquals(2, env.speech.stopped)

        env.controller.startAutoSync()
        advanceTimeBy(10_000)
        env.controller.choose(null) // altyazı kapatıldı
        runCurrent()
        assertEquals(AutoSyncState.Idle, env.controller.autoSync)
        assertEquals(3, env.speech.stopped)
        assertFalse(env.controller.canAutoSync)
    }

    @Test
    fun `hız düzeltmesi kalıcıdır ve yeniden açınca uygulanır`() = runTest {
        val rate = 25.0 / (24000.0 / 1001.0)
        val dao = FakeSubtitleDao()
        val env = Env(this, dao, truth = SubtitleSync(800L, rate))
        runCurrent()
        env.controller.startAutoSync()
        advanceTimeBy(130_000)
        runCurrent()
        val state = env.controller.autoSync
        assertTrue("durum $state", state is AutoSyncState.Applied && state.rateChanged)
        assertEquals(rate, env.controller.rate, 1e-9)
        advanceTimeBy(1_000)
        assertEquals(rate, dao.offsets.values.single().rate, 1e-9)

        val reopened = Env(this, dao)
        runCurrent()
        assertEquals(rate, reopened.controller.rate, 1e-9)
        assertEquals(env.controller.offsetMs, reopened.controller.offsetMs)

        // Sıfırla: kaydırma da hız da sıfırlanır, kayıt silinir.
        reopened.controller.resetOffset()
        assertEquals(1.0, reopened.controller.rate, 0.0)
        advanceTimeBy(1_000)
        assertTrue(dao.offsets.isEmpty())
    }

    @Test
    fun `gömülü parça seçiliyken otomatik eşitleme yok`() = runTest {
        val env = Env(this)
        env.host.embedded = listOf(EmbeddedSubtitle(0, "tr", selected = false, label = null))
        env.controller.onTracksChanged()
        runCurrent()
        val embedded = env.controller.items.filterIsInstance<SubtitleItem.Embedded>().single()
        env.controller.choose(embedded)
        runCurrent()
        assertFalse(env.controller.canAutoSync)
        env.controller.startAutoSync()
        assertEquals(AutoSyncState.Idle, env.controller.autoSync)
        assertEquals(0, env.speech.started)
    }
}
