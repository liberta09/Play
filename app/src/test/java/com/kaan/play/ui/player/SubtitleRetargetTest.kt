@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.kaan.play.ui.player

import com.kaan.play.data.model.MediaType
import com.kaan.play.data.stream.StreamRequest
import com.kaan.play.data.stream.StreamSource
import com.kaan.play.data.subtitle.FakeSubtitleDao
import com.kaan.play.data.subtitle.SubtitleCue
import com.kaan.play.data.subtitle.SubtitleItem
import com.kaan.play.data.subtitle.SubtitleLoad
import com.kaan.play.data.subtitle.SubtitleMemory
import com.kaan.play.data.subtitle.SubtitleProvider
import com.kaan.play.data.subtitle.SubtitleResult
import com.kaan.play.data.subtitle.SubtitleTrack
import com.kaan.play.data.subtitle.TrackLoader
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Oynatıcı açıkken içerik değişince ([SubtitleController.retarget]) eski içeriğin altyazısı/kaydı yeni içeriğe karışmaz. */
class SubtitleRetargetTest {

    private class Host : SubtitleHost {
        var position = 0L
        override fun positionMs() = position
        override fun embeddedSubtitles() = emptyList<EmbeddedSubtitle>()
        override fun selectEmbeddedSubtitle(index: Int) = Unit
        override fun disableEmbeddedSubtitles() = Unit
    }

    private class Loader : TrackLoader {
        val results = HashMap<String, SubtitleLoad>()
        override suspend fun load(track: SubtitleTrack): SubtitleLoad =
            results[track.url] ?: SubtitleLoad.Failed(SubtitleLoad.Reason.Http)
    }

    private val joker = StreamRequest(475557, "tt7286456", MediaType.Movie, title = "Joker")
    private val spider = StreamRequest(557, "tt0145487", MediaType.Movie, title = "Spider-Man")
    private val cue = SubtitleCue(1_000, 3_000, "x")
    private fun loaded() = SubtitleLoad.Loaded(listOf(cue), "UTF-8", fromCache = false)

    private inner class Env(scope: TestScope) {
        val dao = FakeSubtitleDao()
        val memory = SubtitleMemory(dao)
        val loader = Loader()
        val channels = HashMap<String, Channel<SubtitleResult>>()
        val asked = mutableListOf<String>()
        fun channel(r: StreamRequest) = channels.getOrPut(r.imdbId!!) { Channel(Channel.UNLIMITED) }
        val controller = SubtitleController(
            scope = scope.backgroundScope,
            playback = Host(),
            request = joker,
            loader = loader,
            memory = memory,
            provider = SubtitleProvider { r -> asked += r.imdbId!!; channel(r).receiveAsFlow() },
            preferredLanguage = { "tr" },
            persist = scope.backgroundScope,
            io = kotlinx.coroutines.test.StandardTestDispatcher(scope.testScheduler),
        ).also { it.attach { } }

        fun send(r: StreamRequest, url: String, lang: String) {
            channel(r).trySend(SubtitleResult.Found(StreamSource(100, "Addon"), listOf(SubtitleTrack(url, lang, "Addon"))))
        }

        fun selectedUrl() = (controller.selected as? SubtitleItem.External)?.track?.url
    }

    @Test
    fun newContentSearchesAgainAndOldResultsNeverShowUp() = runTest {
        val env = Env(this)
        env.loader.results["https://s/joker.tr.srt"] = loaded()
        env.loader.results["https://s/spider.tr.srt"] = loaded()
        env.controller.start()
        env.send(joker, "https://s/joker.tr.srt", "tr")
        runCurrent()
        assertEquals("https://s/joker.tr.srt", env.selectedUrl())

        env.controller.retarget(spider)
        runCurrent()
        assertNull(env.controller.selected)
        assertTrue(env.controller.items.isEmpty())
        assertEquals(listOf("tt7286456", "tt0145487"), env.asked)
        assertTrue(env.controller.searching)

        // Eski içeriğin geç gelen sonucu (iptal edilmiş arama) yeni içeriğe girmez.
        env.send(joker, "https://s/joker-late.tr.srt", "tr")
        runCurrent()
        assertTrue(env.controller.items.isEmpty())

        env.send(spider, "https://s/spider.tr.srt", "tr")
        runCurrent()
        assertEquals("https://s/spider.tr.srt", env.selectedUrl())
        assertEquals(listOf("https://s/spider.tr.srt"), env.controller.items.map { (it as SubtitleItem.External).track.url })
    }

    @Test
    fun pendingSyncIsWrittenToTheOldContentOnly() = runTest {
        val env = Env(this)
        env.loader.results["https://s/joker.tr.srt"] = loaded()
        env.controller.start()
        env.send(joker, "https://s/joker.tr.srt", "tr")
        runCurrent()
        env.controller.adjustOffset(500) // 300 ms'lik kayıt beklemesi sürerken içerik değişir
        env.controller.retarget(spider)
        advanceTimeBy(1_000)
        runCurrent()

        val jokerKey = SubtitleMemory.offsetKey(joker)
        val spiderKey = SubtitleMemory.offsetKey(spider)
        assertEquals(setOf(jokerKey), env.dao.offsets.keys.map { it.first }.toSet())
        assertEquals(500L, env.dao.offsets.values.single().offsetMs)
        assertFalse(env.dao.offsets.keys.any { it.first == spiderKey })
        assertEquals(0L, env.controller.offsetMs)
    }

    @Test
    fun rememberedLanguageAndChoicesStayWithTheirOwnContent() = runTest {
        val env = Env(this)
        env.memory.rememberLanguage(joker, SubtitleSelectionOff)
        env.loader.results["https://s/spider.tr.srt"] = loaded()
        env.controller.start()
        runCurrent()

        env.controller.retarget(spider)
        env.send(spider, "https://s/spider.tr.srt", "tr")
        runCurrent()
        // Joker'de altyazı kapalı hatırlanıyordu; Spider-Man'e taşınmaz: tercih edilen dil (tr) otomatik açılır.
        assertEquals("https://s/spider.tr.srt", env.selectedUrl())

        env.controller.choose(null) // kullanıcı Spider-Man'de kapattı
        runCurrent()
        assertEquals(SubtitleSelectionOff, env.dao.languages[SubtitleMemory.languageKey(spider)]?.language)
        assertEquals(SubtitleSelectionOff, env.dao.languages[SubtitleMemory.languageKey(joker)]?.language)
    }

    @Test
    fun sameContentIsANoOp() = runTest {
        val env = Env(this)
        env.loader.results["https://s/joker.tr.srt"] = loaded()
        env.controller.start()
        env.send(joker, "https://s/joker.tr.srt", "tr")
        runCurrent()
        env.controller.retarget(joker.copy(refresh = true, title = "Joker (2019)"))
        runCurrent()
        assertEquals("https://s/joker.tr.srt", env.selectedUrl())
        assertEquals(listOf("tt7286456"), env.asked)
    }

    private companion object {
        val SubtitleSelectionOff = com.kaan.play.data.subtitle.SubtitleSelection.REMEMBERED_OFF
    }
}
