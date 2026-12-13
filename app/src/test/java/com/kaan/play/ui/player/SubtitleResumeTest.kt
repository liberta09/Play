@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.kaan.play.ui.player

import com.kaan.play.data.model.MediaType
import com.kaan.play.data.stream.StreamRequest
import com.kaan.play.data.stream.StreamSource
import com.kaan.play.data.subtitle.FakeSubtitleDao
import com.kaan.play.data.subtitle.SubtitleCue
import com.kaan.play.data.subtitle.SubtitleItem
import com.kaan.play.data.subtitle.SubtitleKind
import com.kaan.play.data.subtitle.SubtitleLoad
import com.kaan.play.data.subtitle.SubtitleMemory
import com.kaan.play.data.subtitle.SubtitleProvider
import com.kaan.play.data.subtitle.SubtitleResult
import com.kaan.play.data.subtitle.SubtitleSync
import com.kaan.play.data.subtitle.SubtitleTrack
import com.kaan.play.data.subtitle.TrackLoader
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** "Devam et" ile yeniden açılış: kullanıcının seçip kaydırdığı altyazı (dil + kaydırma) geri gelir. */
class SubtitleResumeTest {

    private class Host : SubtitleHost {
        override fun positionMs() = 0L
        override fun embeddedSubtitles() = emptyList<EmbeddedSubtitle>()
        override fun selectEmbeddedSubtitle(index: Int) = Unit
        override fun disableEmbeddedSubtitles() = Unit
    }

    private class Loader : TrackLoader {
        override suspend fun load(track: SubtitleTrack): SubtitleLoad =
            SubtitleLoad.Loaded(listOf(SubtitleCue(1_000, 2_000, "x")), "UTF-8", fromCache = false)
    }

    private val joker = StreamRequest(475557, "tt7286456", MediaType.Movie, title = "Joker")
    private val addonTr = SubtitleTrack("https://addon/joker.tr.srt", "tr", "AltyazıDB")
    private val onlineTr1 = SubtitleTrack("https://os/1.tr.srt", "tr", "OpenSubtitles", SubtitleKind.Online)
    private val onlineTr2 = SubtitleTrack("https://os/2.tr.srt", "tr", "OpenSubtitles", SubtitleKind.Online)

    private inner class Env(scope: TestScope, val dao: FakeSubtitleDao = FakeSubtitleDao()) {
        val incoming = Channel<SubtitleResult>(Channel.UNLIMITED)
        val memory = SubtitleMemory(dao)
        val controller = SubtitleController(
            scope = scope.backgroundScope,
            playback = Host(),
            request = joker,
            loader = Loader(),
            memory = memory,
            provider = SubtitleProvider { incoming.receiveAsFlow() },
            preferredLanguage = { "tr" },
            persist = scope.backgroundScope,
            io = kotlinx.coroutines.test.StandardTestDispatcher(scope.testScheduler),
        ).also { it.attach { } }

        fun send(name: String, vararg tracks: SubtitleTrack) {
            incoming.trySend(SubtitleResult.Found(StreamSource(100, name), tracks.toList()))
        }

        fun selectedUrl() = (controller.selected as? SubtitleItem.External)?.track?.url
    }

    @Test
    fun chosenSubtitleAndItsOffsetComeBackEvenWhenItIsNotTheDefault() = runTest {
        val dao = FakeSubtitleDao()
        // 1. oturum: kullanıcı ikinci çevrimiçi Türkçeyi seçti ve +1,5 sn kaydırdı.
        SubtitleMemory(dao).apply {
            rememberLanguage(joker, "tr")
            saveSync(joker, onlineTr2.url, SubtitleSync(1_500L))
        }
        // 2. oturum ("devam et"): sonuçlar farklı sırayla gelir; varsayılan (addon) önce gelir.
        val env = Env(this, dao)
        env.controller.start()
        env.send("OpenSubtitles", onlineTr1, onlineTr2)
        runCurrent()
        env.send("AltyazıDB", addonTr)
        runCurrent()
        assertEquals(onlineTr2.url, env.selectedUrl())
        assertEquals(1_500L, env.controller.offsetMs)
    }

    @Test
    fun syncedSubtitleArrivingLaterStillWins() = runTest {
        val dao = FakeSubtitleDao()
        SubtitleMemory(dao).apply {
            rememberLanguage(joker, "tr")
            saveSync(joker, onlineTr2.url, SubtitleSync(-800L))
        }
        val env = Env(this, dao)
        env.controller.start()
        env.send("AltyazıDB", addonTr)
        runCurrent()
        assertEquals(addonTr.url, env.selectedUrl())
        env.send("OpenSubtitles", onlineTr1, onlineTr2)
        runCurrent()
        assertEquals(onlineTr2.url, env.selectedUrl())
        assertEquals(-800L, env.controller.offsetMs)
    }

    @Test
    fun withoutSavedSyncTheDefaultOrderIsUnchanged() = runTest {
        val env = Env(this)
        env.memory.rememberLanguage(joker, "tr")
        env.controller.start()
        env.send("OpenSubtitles", onlineTr1, onlineTr2)
        runCurrent()
        env.send("AltyazıDB", addonTr)
        runCurrent()
        assertEquals(addonTr.url, env.selectedUrl())
        assertEquals(0L, env.controller.offsetMs)
    }
}
