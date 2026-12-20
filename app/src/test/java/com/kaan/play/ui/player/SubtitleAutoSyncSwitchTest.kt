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
import com.kaan.play.data.subtitle.SubtitleItem
import com.kaan.play.data.subtitle.SubtitleLoad
import com.kaan.play.data.subtitle.SubtitleMemory
import com.kaan.play.data.subtitle.SubtitleProvider
import com.kaan.play.data.subtitle.SubtitleResult
import com.kaan.play.data.subtitle.SubtitleSync
import com.kaan.play.data.subtitle.SubtitleTrack
import com.kaan.play.data.subtitle.TrackLoader
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Otomatik eşitleme açık altyazıyı eşleyemeyince aynı sesle aynı dildeki diğer harici altyazıları dener, tutana geçer;
 * "Geri al" önceki altyazıya ve senkronuna döner.
 */
class SubtitleAutoSyncSwitchTest {

    private class FakeHost : SubtitleHost {
        var position = 0L
        var speech: SpeechActivitySource? = null
        override fun positionMs() = position
        override fun embeddedSubtitles() = emptyList<EmbeddedSubtitle>()
        override fun selectEmbeddedSubtitle(index: Int) = Unit
        override fun disableEmbeddedSubtitles() = Unit
        override fun speechActivity() = speech
    }

    private class FakeSpeech(private val bins: List<SpeechBin>, private val host: FakeHost) : SpeechActivitySource {
        private var next = 0
        private var listening = false
        override fun start() { listening = true }
        override fun stop() { listening = false }
        override fun drain(): List<SpeechBin> {
            if (!listening || next >= bins.size) return emptyList()
            val out = bins.subList(next, minOf(bins.size, next + 5)).toList()
            next += out.size
            host.position = (out.last().index + 1) * 100L
            return out
        }
    }

    private val request = StreamRequest(475557, "tt7286456", MediaType.Movie)
    private val wrongUrl = "https://s/yanlis.srt"
    private val brokenUrl = "https://a/bozuk.srt"
    private val goodUrl = "https://a/dogru.srt"
    private val englishUrl = "https://a/en.srt"

    /** Videonun konuşması bu satırlara (+5 sn) uyar; açık altyazı başka bir sürümün satırlarıdır. */
    private val spoken = AutoSyncFixtures.dialogue(7, 7_200_000)
    private val wrong = AutoSyncFixtures.dialogue(99, 7_200_000)

    private inner class Env(scope: TestScope, val dao: FakeSubtitleDao = FakeSubtitleDao(), alternatives: Boolean = true) {
        val host = FakeHost()
        val loads = mutableListOf<String>()
        private val loader = TrackLoader { track ->
            loads += track.url
            when (track.url) {
                wrongUrl -> SubtitleLoad.Loaded(wrong, "UTF-8", fromCache = false)
                goodUrl, englishUrl -> SubtitleLoad.Loaded(spoken, "UTF-8", fromCache = false)
                else -> SubtitleLoad.Failed(SubtitleLoad.Reason.Http)
            }
        }
        private val addon = StreamSource(9, "Altyazı")
        private val tracks = listOf(
            SubtitleTrack(englishUrl, "en", "Altyazı"),
            SubtitleTrack(brokenUrl, "tr", "Altyazı"),
            SubtitleTrack(goodUrl, "tr", "Altyazı"),
        )
        val controller = SubtitleController(
            scope = scope.backgroundScope,
            playback = host,
            request = request,
            loader = loader,
            memory = SubtitleMemory(dao),
            provider = SubtitleProvider { flowOf(SubtitleResult.Found(addon, if (alternatives) tracks else emptyList())) },
            preferredLanguage = { "tr" },
            persist = scope.backgroundScope,
            io = StandardTestDispatcher(scope.testScheduler),
        ).also { it.attach { } }

        init {
            host.speech = FakeSpeech(AutoSyncFixtures.speech(spoken, SubtitleSync(5_000L), 1_200_000, 190_000, noiseBursts = 12), host)
            host.position = 1_200_000
            controller.setStream(
                PlayableStream(
                    source = StreamSource(7, "Akış"), url = "https://v/1.mp4", resolution = 1080, sizeBytes = null,
                    headers = emptyMap(), subtitles = listOf(StreamSubtitle(wrongUrl, "tur")), language = null,
                ),
            )
            controller.start()
        }

        fun choose(url: String) {
            controller.choose(controller.items.filterIsInstance<SubtitleItem.External>().first { it.track.url == url })
        }

        fun selectedUrl() = (controller.selected as? SubtitleItem.External)?.track?.url
    }

    @Test
    fun `eşlenemeyen altyazıda aynı dildeki uyumlu altyazıya geçer, geri al önceki altyazıya döner`() = runTest {
        val env = Env(this)
        runCurrent()
        env.choose(wrongUrl)
        runCurrent()
        env.controller.adjustOffset(1_500)
        advanceTimeBy(1_000)
        env.controller.startAutoSync()
        advanceTimeBy(190_000)
        runCurrent()

        val state = env.controller.autoSync
        assertTrue("durum $state", state is AutoSyncState.Applied && state.switched)
        assertEquals(goodUrl, env.selectedUrl())
        assertEquals(5_000.0, env.controller.offsetMs.toDouble(), 300.0)
        // İngilizce aday denenmedi; bozuk olan atlandı.
        assertFalse(englishUrl in env.loads)
        assertTrue(brokenUrl in env.loads)
        advanceTimeBy(1_000)
        // Yeni altyazının senkronu kalıcı; eskisininki değişmedi.
        assertEquals(setOf(1_500L), env.dao.offsets.values.filter { it.offsetMs < 3_000 }.map { it.offsetMs }.toSet())
        assertEquals(2, env.dao.offsets.size)

        env.controller.undoAutoSync()
        assertEquals(wrongUrl, env.selectedUrl())
        assertEquals(1_500L, env.controller.offsetMs)
        assertEquals(AutoSyncState.Idle, env.controller.autoSync)
        advanceTimeBy(1_000)
        assertEquals(listOf(1_500L), env.dao.offsets.values.map { it.offsetMs })
    }

    @Test
    fun `başka aday yoksa eşitlenemedi der, hiçbir şey değişmez`() = runTest {
        val env = Env(this, alternatives = false)
        runCurrent()
        env.choose(wrongUrl)
        runCurrent()
        env.controller.adjustOffset(1_500)
        env.controller.startAutoSync()
        advanceTimeBy(190_000)
        runCurrent()
        assertEquals(AutoSyncState.Failed(AutoSyncFailure.NotConfident), env.controller.autoSync)
        assertEquals(wrongUrl, env.selectedUrl())
        assertEquals(1_500L, env.controller.offsetMs)
    }

    @Test
    fun `adaylar denenirken altyazı elle değişirse geçilmez`() = runTest {
        val env = Env(this)
        runCurrent()
        env.choose(wrongUrl)
        runCurrent()
        env.controller.startAutoSync()
        advanceTimeBy(179_000)
        env.controller.choose(null)
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(null, env.controller.selected)
        assertEquals(AutoSyncState.Idle, env.controller.autoSync)
    }
}
