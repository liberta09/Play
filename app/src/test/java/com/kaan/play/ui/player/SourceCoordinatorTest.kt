package com.kaan.play.ui.player

import com.kaan.play.data.download.Probe
import com.kaan.play.data.download.SourceKind
import com.kaan.play.data.model.MediaType
import com.kaan.play.data.stream.FailureReason
import com.kaan.play.data.stream.PlayableStream
import com.kaan.play.data.stream.SlowHostMemory
import com.kaan.play.data.stream.StartPolicy
import com.kaan.play.data.stream.SourcePref
import com.kaan.play.data.stream.StreamRequest
import com.kaan.play.data.stream.StreamResult
import com.kaan.play.data.stream.StreamSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SourceCoordinatorTest {

    @Before
    @After
    fun resetSlowHosts() {
        SlowHostMemory.clear()
    }

    private val source1 = StreamSource(1, "Sahte A")
    private val source2 = StreamSource(2, "Sahte B")
    private val request = StreamRequest(1, "tt1", MediaType.Movie)

    private fun stream(
        source: StreamSource,
        url: String,
        dub: Boolean = false,
        res: Int? = 1080,
        size: Long? = 2_000_000_000L,
        mime: String? = null,
    ) = PlayableStream(source, url, res, size, emptyMap(), emptyList(), mimeType = mime, dubbed = dub)

    private class Rig(
        val scope: TestScope,
        results: Flow<StreamResult>,
        preferDub: Boolean = true,
        autoSource: Boolean = true,
        autoDubSwitch: Boolean = true,
        showDubSuggestion: Boolean = autoDubSwitch,
        preference: SourcePref? = null,
        probe: suspend (PlayableStream) -> Long? = { null },
        request: StreamRequest,
        sourceProbe: (suspend (PlayableStream) -> Probe)? = null,
    ) {
        val loaded = mutableListOf<Pair<PlayableStream, Long>>()
        val remembered = mutableListOf<PlayableStream>()
        var positionMs = 0L
        var pauses = 0
        val coordinator = SourceCoordinator(
            scope = scope,
            request = request,
            streamsFor = { results },
            preferenceFor = { preference },
            remember = { _, s -> remembered += s },
            sizeProbe = probe,
            preferDub = preferDub,
            autoSource = autoSource,
            autoDubSwitch = autoDubSwitch,
            showDubSuggestion = showDubSuggestion,
            load = { s, p -> loaded += s to p },
            pausePlayback = { pauses++ },
            position = { positionMs },
            clock = { scope.testScheduler.currentTime },
            sourceProbe = sourceProbe,
            rankingDispatcher = Dispatchers.Unconfined,
        )
        val lastUrl get() = loaded.lastOrNull()?.first?.url
    }

    private fun found(source: StreamSource, vararg streams: PlayableStream) = StreamResult.Found(source, streams.toList())

    @Test
    fun startsWithTheDubbedSourceAsSoonAsItArrives() = runTest {
        val sub = stream(source1, "https://a/sub")
        val dub = stream(source2, "https://b/dub", dub = true, res = 720)
        val rig = Rig(this, flow {
            emit(found(source1, sub))
            delay(1_000)
            emit(found(source2, dub))
            delay(60_000)
        }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        assertEquals(SourcePhase.Resolving, rig.coordinator.phase)
        assertTrue("dublaj beklenirken altyazılıyla başlanmaz", rig.loaded.isEmpty())

        advanceTimeBy(1_100)
        assertEquals(listOf("https://b/dub"), rig.loaded.map { it.first.url })
        assertEquals(SourcePhase.Starting, rig.coordinator.phase)
        rig.coordinator.onFirstFrame()
        assertEquals(SourcePhase.Playing, rig.coordinator.phase)
        advanceUntilIdle()
    }

    @Test
    fun openingDubWaitPrefersDubbedArrivingAtTwoSeconds() = runTest {
        val sub = stream(source1, "https://a/sub")
        val dub = stream(source2, "https://b/dub", dub = true, res = 720)
        val rig = Rig(this, flow {
            emit(found(source1, sub))
            delay(2_000)
            emit(found(source2, dub))
            delay(60_000)
        }, preferDub = true, request = request)

        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        assertEquals(SourcePhase.Resolving, rig.coordinator.phase)
        assertTrue(rig.loaded.isEmpty())

        // 1.5 sn'de henüz altyazılı başlamamalı, dublaj beklenmeli
        advanceTimeBy(1_500)
        assertTrue("1.5 sn'de altyazılı başlamamalı, dublaj beklenmeli", rig.loaded.isEmpty())

        // 2 sn'de dublajlı kaynak gelince dublajlı başlamalı
        advanceTimeBy(600)
        assertEquals(listOf("https://b/dub"), rig.loaded.map { it.first.url })
        assertEquals(SourcePhase.Starting, rig.coordinator.phase)
    }

    @Test
    fun startsWithSubtitledAfterEightSecondsWhenNoDubArrives() = runTest {
        val sub = stream(source1, "https://a/sub")
        val rig = Rig(this, flow {
            emit(found(source1, sub))
            delay(60_000)
        }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(StartPolicy.DUB_WAIT_MS - 100)
        assertTrue(rig.loaded.isEmpty())
        advanceTimeBy(200)
        assertEquals(listOf("https://a/sub"), rig.loaded.map { it.first.url })
        rig.coordinator.onFirstFrame()
        advanceUntilIdle()
    }

    @Test
    fun doesNotWaitWhenAllSourcesAnsweredWithoutDub() = runTest {
        val sub = stream(source1, "https://a/sub")
        val rig = Rig(this, flow { emit(found(source1, sub)) }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        assertEquals(listOf("https://a/sub"), rig.loaded.map { it.first.url })
        assertEquals(0L, currentTime) // sanal zaman ilerlemedi: beklenmedi
        rig.coordinator.onFirstFrame()
        advanceUntilIdle()
    }

    @Test
    fun startsAtOnceWhenDubPreferenceIsOff() = runTest {
        val sub = stream(source1, "https://a/sub")
        val rig = Rig(this, flow { emit(found(source1, sub)); delay(60_000) }, preferDub = false, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        assertEquals(listOf("https://a/sub"), rig.loaded.map { it.first.url })
        rig.coordinator.onFirstFrame()
        advanceUntilIdle()
    }

    @Test
    fun noSourcesAtAllEndsInFailedState() = runTest {
        val rig = Rig(this, flow { emit(StreamResult.Failed(source1, FailureReason.Timeout)) }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        advanceUntilIdle()
        assertEquals(SourcePhase.Failed, rig.coordinator.phase)
        assertTrue(rig.loaded.isEmpty())
        assertEquals(listOf(source1), rig.coordinator.failedSources)
    }

    @Test
    fun aSourceThatNeverRendersAFrameIsSkippedAfterTenSeconds() = runTest {
        val a = stream(source1, "https://a/1", size = 1_000_000_000L)
        val b = stream(source1, "https://a/2", size = 2_000_000_000L)
        val rig = Rig(this, flow { emit(found(source1, a, b)) }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        assertEquals("https://a/1", rig.lastUrl)
        advanceTimeBy(9_900)
        assertEquals(1, rig.loaded.size)
        advanceTimeBy(200)
        assertEquals("https://a/2", rig.lastUrl)
        assertTrue(rig.coordinator.notice is SourceNotice.Skipped)
        // Hepsi bozuk: siyah ekranda bırakılmaz, "Başka kaynak seç".
        advanceTimeBy(10_100)
        assertEquals(SourcePhase.Failed, rig.coordinator.phase)
        assertEquals(2, rig.loaded.size)
    }

    @Test
    fun aPlayerErrorBeforeTheFirstFrameMovesToTheNextSource() = runTest {
        val a = stream(source1, "https://a/1", size = 1_000_000_000L)
        val b = stream(source1, "https://a/2", size = 2_000_000_000L)
        val rig = Rig(this, flow { emit(found(source1, a, b)) }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        assertTrue(rig.coordinator.onFailure("ERROR_CODE_IO_BAD_HTTP_STATUS (2004) http=404"))
        assertEquals("https://a/2", rig.lastUrl)
        val notice = rig.coordinator.notice as SourceNotice.Skipped
        assertEquals("ERROR_CODE_IO_BAD_HTTP_STATUS (2004) http=404", notice.detail)
        rig.coordinator.onFirstFrame()
        // Oynarken ilk hata aynı kaynağı bir kez yeniden dener.
        assertTrue(rig.coordinator.onFailure("later"))
        assertEquals("https://a/2", rig.lastUrl)
        advanceTimeBy(SourceCoordinator.STALE_FRAME_GUARD_MS + 100)
        rig.coordinator.onFirstFrame()
        // İkinci hata başka aday olmadığı için hata ekranına bırakılır.
        assertFalse(rig.coordinator.onFailure("later-again"))
        advanceUntilIdle()
    }

    @Test
    fun midPlaybackFailureRecoversToNextSourceAtSamePosition() = runTest {
        val a = stream(source1, "https://a/1", size = 1_000_000_000L)
        val b = stream(source1, "https://a/2", size = 2_000_000_000L)
        val rig = Rig(this, flow { emit(found(source1, a, b)) }, request = request)
        rig.positionMs = 20_000L
        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        assertEquals("https://a/1", rig.lastUrl)
        rig.coordinator.onFirstFrame()

        // 1. hata: aynı kaynak kaldığı konumdan denenir ve bildirim gösterilir
        assertTrue(rig.coordinator.onFailure("ERROR_CODE_IO_NETWORK_CONNECTION_CLOSED (-1004)"))
        assertEquals("https://a/1", rig.lastUrl)
        assertEquals(20_000L, rig.loaded.last().second)
        assertEquals(
            SourceNotice.RetryingCurrent("ERROR_CODE_IO_NETWORK_CONNECTION_CLOSED (-1004)"),
            rig.coordinator.notice,
        )
        advanceTimeBy(SourceCoordinator.STALE_FRAME_GUARD_MS + 100)
        rig.coordinator.onFirstFrame()

        // 2. hata: sıradaki kaynağa geçilir
        rig.positionMs = 25_000L
        assertTrue(rig.coordinator.onFailure("ERROR_CODE_IO_NETWORK_CONNECTION_CLOSED (-1004)"))
        assertEquals("https://a/2", rig.lastUrl)
        assertEquals(25_000L, rig.loaded.last().second)
        val notice = rig.coordinator.notice as SourceNotice.StreamDropped
        assertEquals("ERROR_CODE_IO_NETWORK_CONNECTION_CLOSED (-1004)", notice.detail)
        assertEquals(1, rig.coordinator.midPlaybackSwitches)
        advanceUntilIdle()
    }

    @Test
    fun failedSourceIsNotRetriedAndLateSourcesAreUsedWhenAllFailedSoFar() = runTest {
        val a = stream(source1, "https://a/1")
        val late = stream(source2, "https://b/late")
        val rig = Rig(this, flow {
            emit(found(source1, a))
            delay(30_000)
            emit(found(source2, late))
        }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(StartPolicy.DUB_WAIT_MS + 100) // dublaj bekleme süresi sonrası a başlar
        assertEquals("https://a/1", rig.lastUrl)
        assertTrue(rig.coordinator.onFailure("x"))
        // Başka aday yok ama kaynaklar hâlâ geliyor: bekler (siyah ekran değil, yükleniyor).
        assertEquals(SourcePhase.Resolving, rig.coordinator.phase)
        advanceTimeBy(30_000)
        assertEquals("https://b/late", rig.lastUrl)
        rig.coordinator.onFirstFrame()
        advanceUntilIdle()
    }

    @Test
    fun manualPickResumesAtTheSameSecondAndFallsBackWhenItFails() = runTest {
        val a = stream(source1, "https://a/1")
        val b = stream(source2, "https://b/1")
        val rig = Rig(this, flow { emit(found(source1, a)); emit(found(source2, b)) }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        rig.coordinator.onFirstFrame()
        val first = rig.lastUrl
        rig.positionMs = 754_000

        val target = if (first == a.url) b else a
        rig.coordinator.pick(target)
        assertEquals(target.url, rig.lastUrl)
        assertEquals(754_000L, rig.loaded.last().second)
        assertTrue(rig.coordinator.switching)
        runCurrent()
        assertEquals(listOf(target), rig.remembered)

        // Yeni kaynak açılmadı: önceki kaynağa aynı saniyeden dönülür, bildirim ayrıntıyla.
        assertTrue(rig.coordinator.onFailure("ERROR_CODE_TIMEOUT (1003)"))
        assertEquals(first, rig.lastUrl)
        assertEquals(754_000L, rig.loaded.last().second)
        assertFalse(rig.coordinator.switching)
        val notice = rig.coordinator.notice as SourceNotice.SwitchFailed
        assertEquals("ERROR_CODE_TIMEOUT (1003)", notice.detail)
        advanceTimeBy(400) // kaynak değişiminden hemen sonra gelen ilk kare olayı eski kaynağa aittir (yok sayılır)
        rig.coordinator.onFirstFrame()
        assertEquals(SourcePhase.Playing, rig.coordinator.phase)
        advanceUntilIdle()
    }

    @Test
    fun manualPickThatOpensClearsTheSwitchingState() = runTest {
        val a = stream(source1, "https://a/1")
        val b = stream(source2, "https://b/1")
        val rig = Rig(this, flow { emit(found(source1, a, b)) }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        rig.coordinator.onFirstFrame()
        rig.coordinator.pick(rig.coordinator.streams.first { it.url != rig.lastUrl })
        assertTrue(rig.coordinator.switching)
        rig.coordinator.onFirstFrame() // eski kaynaktan kalan olay: yok sayılır
        assertTrue(rig.coordinator.switching)
        advanceTimeBy(400)
        rig.coordinator.onFirstFrame()
        assertFalse(rig.coordinator.switching)
        assertNull(rig.coordinator.notice)
        advanceUntilIdle()
    }

    @Test
    fun lateDubbedSourceAutoSwitchesWhenPreferDubEnabled() = runTest {
        val sub = stream(source1, "https://a/sub")
        val dub = stream(source2, "https://b/dub", dub = true)
        val rig = Rig(this, flow {
            emit(found(source1, sub))
            delay(StartPolicy.DUB_WAIT_MS + 3_000)
            emit(found(source2, dub))
        }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(StartPolicy.DUB_WAIT_MS + 100)
        assertEquals("https://a/sub", rig.lastUrl)
        rig.coordinator.onFirstFrame()
        rig.coordinator.setAudioTracksEvaluated()
        rig.positionMs = 61_000

        // 3.5 sn sonra dublajlı kaynak gelir -> sormadan aynı saniyeden otomatik geçiş yapılır
        advanceTimeBy(3_500)
        assertEquals(dub.url, rig.lastUrl)
        assertEquals(61_000L, rig.loaded.last().second)
        assertEquals(SourceNotice.DubSwitched, rig.coordinator.notice)
        assertNull(rig.coordinator.dubSuggestion)
    }

    @Test
    fun noSwitchWhenTurkishAudioAlreadyPlaying() = runTest {
        val sub = stream(source1, "https://a/sub")
        val dub = stream(source2, "https://b/dub", dub = true)
        val rig = Rig(this, flow {
            emit(found(source1, sub))
            delay(StartPolicy.DUB_WAIT_MS + 3_000)
            emit(found(source2, dub))
        }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(StartPolicy.DUB_WAIT_MS + 100)
        rig.coordinator.onFirstFrame()
        // Gömülü Türkçe ses çalıyor
        rig.coordinator.setCurrentAudioTurkish(true)
        val initialLoads = rig.loaded.size

        advanceTimeBy(4_000)
        assertEquals(initialLoads, rig.loaded.size)
        assertEquals("https://a/sub", rig.lastUrl)
        assertNull(rig.coordinator.dubSuggestion)
    }

    @Test
    fun noSwitchWhenSourceOrAudioManuallyPicked() = runTest {
        val sub1 = stream(source1, "https://a/sub1")
        val sub2 = stream(source1, "https://a/sub2")
        val dub = stream(source2, "https://b/dub", dub = true)
        val rig = Rig(this, flow {
            emit(found(source1, sub1))
            delay(StartPolicy.DUB_WAIT_MS + 2_000)
            emit(found(source2, dub))
        }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(StartPolicy.DUB_WAIT_MS + 100)
        rig.coordinator.onFirstFrame()

        // Kullanıcı elle kaynak seçti
        rig.coordinator.pick(sub2)
        rig.coordinator.onFirstFrame()
        assertEquals(sub2.url, rig.lastUrl)

        // Sonradan dublajlı aday gelse bile otomatik geçiş yapılmaz
        advanceTimeBy(5_000)
        assertEquals(sub2.url, rig.lastUrl)
        assertNull(rig.coordinator.dubSuggestion)
    }

    @Test
    fun noSwitchWhenPreferDubOrAutoDubSwitchDisabled() = runTest {
        val sub = stream(source1, "https://a/sub")
        val dub = stream(source2, "https://b/dub", dub = true)
        val rig = Rig(
            this,
            flow {
                emit(found(source1, sub))
                delay(StartPolicy.DUB_WAIT_MS + 1_000)
                emit(found(source2, dub))
            },
            preferDub = false,
            request = request,
        )
        rig.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(StartPolicy.DUB_WAIT_MS + 100)
        rig.coordinator.onFirstFrame()
        advanceTimeBy(2_000)
        assertEquals("https://a/sub", rig.lastUrl)
        assertNull(rig.coordinator.dubSuggestion)
    }

    @Test
    fun failedVerificationKeepsTheCurrentSourceBecauseTheOnlySwitchIsUsed() = runTest {
        val sub = stream(source1, "https://a/sub")
        val dub = stream(source2, "https://b/dub", dub = true)
        val rig = Rig(this, flow {
            emit(found(source1, sub))
            delay(StartPolicy.DUB_WAIT_MS + 2_000)
            emit(found(source2, dub))
        }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(StartPolicy.DUB_WAIT_MS + 100)
        rig.coordinator.onFirstFrame()
        rig.coordinator.setAudioTracksEvaluated()
        val original = rig.coordinator.current!!
        assertEquals("https://a/sub", original.url)

        // Dublaj geldi, otomatik geçiş yapıldı
        advanceTimeBy(3_000)
        assertEquals(dub.url, rig.lastUrl)

        // Doğrulama başarısız oldu: tek geçiş hakkı kullanıldı, çalan kaynakta kalınır (1.4.5)
        rig.coordinator.onFirstFrame()
        rig.coordinator.markCurrentNotTurkish()
        rig.coordinator.switchAfterUnverifiedDub(original)
        rig.coordinator.setAudioTracksEvaluated()
        advanceTimeBy(15_000)
        assertEquals(dub.url, rig.lastUrl)
        assertNull(rig.coordinator.dubSuggestion)
    }

    /** Altyazılı başlar, geç gelen dublaja bir kez geçer ve sesinin Türkçe olmadığı anlaşılır. */
    private fun TestScope.switchedToFakeDub(late: List<PlayableStream>): Rig {
        val sub = stream(source1, "https://a/sub")
        val rig = Rig(this, flow {
            emit(found(source1, sub))
            delay(StartPolicy.DUB_WAIT_MS + 1_000)
            late.forEach { emit(found(it.source, it)) }
        }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(StartPolicy.DUB_WAIT_MS + 100)
        rig.coordinator.onFirstFrame()
        rig.coordinator.setAudioTracksEvaluated()
        assertEquals("https://a/sub", rig.lastUrl)
        advanceTimeBy(1_600)
        assertEquals(late.first().url, rig.lastUrl)
        advanceTimeBy(400)
        rig.coordinator.onFirstFrame()
        rig.coordinator.markCurrentNotTurkish()
        return rig
    }

    @Test
    fun audioSwitchHappensOnceThenStaysOnTheWorkingSource() = runTest {
        val rig = switchedToFakeDub(
            listOf(
                stream(source2, "https://b/dub1", dub = true),
                stream(StreamSource(3, "C"), "https://c/dub2", dub = true),
                stream(StreamSource(4, "D"), "https://d/dub3", dub = true),
            ),
        )
        assertFalse(rig.coordinator.maySwitchForAudio())
        // Ses yüzünden ikinci geçiş istenirse de (altyazılıya dönüş ya da başka dublajlı) çalan kaynakta kalınır.
        rig.coordinator.switchAfterUnverifiedDub(rig.loaded.first().first)
        rig.coordinator.setAudioTracksEvaluated()
        advanceTimeBy(60_000)
        assertEquals(listOf("https://a/sub", "https://b/dub1"), rig.loaded.map { it.first.url })
        assertEquals(SourcePhase.Playing, rig.coordinator.phase)
    }

    @Test
    fun startingOnAFakeDubAllowsOneSwitchAndSkipsTheSameSourceFromAnotherRepo() = runTest {
        // Criminal Minds S1 B1: DiziMom iki depodan kurulu, aynı sunucudan farklı adres veriyor.
        val mom = stream(StreamSource(2, "DiziMom"), "https://host/a/1", dub = true)
        val copy = stream(StreamSource(3, "DiziMom"), "https://host/b/2", dub = true)
        val other = stream(StreamSource(4, "Başka"), "https://other/3", dub = true)
        val sub = stream(source1, "https://a/sub")
        val rig = Rig(this, flow { emit(found(source1, mom, copy, sub, other)) }, request = request)
        rig.coordinator.start(mom, emptyList(), 0)
        runCurrent()
        rig.coordinator.onFirstFrame()
        assertEquals(listOf(other.url), rig.coordinator.dubbedCandidatesExcluding(emptySet()).map { it.url })
        assertEquals(setOf(other.url, sub.url), rig.coordinator.alternativeCandidatesExcluding(emptySet()).map { it.url }.toSet())

        rig.coordinator.markCurrentNotTurkish()
        rig.coordinator.switchAfterUnverifiedDub(other)
        assertEquals(other.url, rig.lastUrl)
        advanceTimeBy(400)
        rig.coordinator.onFirstFrame()
        rig.coordinator.markCurrentNotTurkish()
        rig.coordinator.switchAfterUnverifiedDub(sub)
        rig.coordinator.setAudioTracksEvaluated()
        advanceTimeBy(60_000)
        assertEquals("ikinci ses geçişi yapılmaz", other.url, rig.lastUrl)
    }

    @Test
    fun stallSwitchNeverReturnsToASourceKnownNotToBeTurkish() = runTest {
        val fake = stream(StreamSource(2, "DiziMom"), "https://host/a/1", dub = true)
        val copy = stream(StreamSource(3, "DiziMom"), "https://host/b/2", dub = true)
        val sub2 = stream(StreamSource(6, "F"), "https://f/sub2")
        val sub3 = stream(StreamSource(7, "G"), "https://g/sub3")
        val rig = switchedToFakeDub(listOf(fake, copy, sub2, sub3))
        rig.coordinator.forceStallForTest()
        val next = rig.lastUrl
        assertTrue("dublaj kopyasına geçilmez", next == sub2.url || next == sub3.url)
        // Yeni kaynak açılmazsa Türkçe olmayan eski kaynağa dönülmez, sıradaki denenir.
        rig.coordinator.onFailure("HTTP 404")
        advanceTimeBy(10_000)
        assertEquals(setOf(sub2.url, sub3.url), rig.loaded.takeLast(2).map { it.first.url }.toSet())
    }

    @Test
    fun manualPickIsFreeAndNeverLeftBecauseOfAudio() = runTest {
        val fake = stream(source2, "https://b/dub1", dub = true)
        val other = stream(StreamSource(3, "C"), "https://c/dub2", dub = true)
        val rig = switchedToFakeDub(listOf(fake, other))
        rig.coordinator.pick(other)
        advanceTimeBy(400)
        rig.coordinator.onFirstFrame()
        assertFalse(rig.coordinator.maySwitchForAudio())
        // Türkçe olmadığı bilinen kaynak da elle seçilebilir.
        rig.coordinator.pick(fake)
        assertEquals(fake.url, rig.lastUrl)
    }

    @Test
    fun autoDubSwitchLog_doesNotContainRawUrlPathOrQuery() {
        val old = stream(source1, "https://old-server.net/path/video.m3u8?token=secret123&signature=abc")
        val candidate = stream(source2, "https://cdn.example.com:8080/hls/master.m3u8?auth_token=supersecret&key=999", dub = true)
        val log = SourceCoordinator.formatAutoDubSwitchLog(old, candidate, switchCount = 1)

        assertTrue(log.contains("otomatik dublaj gecisi"))
        assertTrue(log.contains(source1.addonName))
        assertTrue(log.contains(source2.addonName))
        assertTrue(log.contains("old-server.net"))
        assertTrue(log.contains("cdn.example.com"))

        assertFalse(log.contains("/path/video.m3u8"))
        assertFalse(log.contains("/hls/master.m3u8"))
        assertFalse(log.contains("token="))
        assertFalse(log.contains("secret123"))
        assertFalse(log.contains("auth_token"))
        assertFalse(log.contains("supersecret"))
        assertFalse(log.contains("https://"))
    }

    @Test
    fun dubbedCandidateArrivesBeforeAudioTracksEvaluated_waitsAndCancelsIfTurkishOrSwitchesAfter1500ms() = runTest {
        // Durum 1: Parça listesi Türkçe çıkar -> geçiş HİÇ olmaz
        val sub1 = stream(source1, "https://a/sub1")
        val dub1 = stream(source2, "https://b/dub1", dub = true)
        val rig1 = Rig(this, flow {
            emit(found(source1, sub1))
            delay(StartPolicy.DUB_WAIT_MS + 500)
            emit(found(source2, dub1))
        }, request = request)

        rig1.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(StartPolicy.DUB_WAIT_MS + 100)
        rig1.coordinator.onFirstFrame()
        assertEquals(sub1.url, rig1.lastUrl)

        // t=500 ms: Dublajlı aday geldi ama ses parçaları henüz değerlendirilmedi -> geçiş BEKLER
        advanceTimeBy(500)
        assertEquals(sub1.url, rig1.lastUrl)

        // Ses parçaları değerlendirildi ve Türkçe çıktı
        rig1.coordinator.setCurrentAudioTurkish(true)
        rig1.coordinator.setAudioTracksEvaluated(true)

        // 3000 ms daha geçse bile geçiş HİÇ olmaz
        advanceTimeBy(3_000)
        assertEquals(sub1.url, rig1.lastUrl)
        assertEquals(0, rig1.coordinator.autoDubSwitchCount)

        // Durum 2: Parça listesi Türkçe değil -> ilk kareden 1500 ms sonra geçiş olur
        val sub2 = stream(source1, "https://a/sub2")
        val dub2 = stream(source2, "https://b/dub2", dub = true)
        val rig2 = Rig(this, flow {
            emit(found(source1, sub2))
            delay(StartPolicy.DUB_WAIT_MS + 500)
            emit(found(source2, dub2))
        }, request = request)

        rig2.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(StartPolicy.DUB_WAIT_MS + 100)
        rig2.coordinator.onFirstFrame() // t=0 ilk kare
        assertEquals(sub2.url, rig2.lastUrl)

        // t=450 ms: Dublajlı aday geldi ama ses parçaları henüz değerlendirilmedi -> geçiş YOK
        advanceTimeBy(450)
        assertEquals(sub2.url, rig2.lastUrl)

        // t=800 ms (ilk kareden 800 ms sonra): Parça listesi değerlendirildi ve Türkçe DEĞİL
        advanceTimeBy(350)
        assertEquals(sub2.url, rig2.lastUrl)
        rig2.coordinator.setCurrentAudioTurkish(false)
        rig2.coordinator.setAudioTracksEvaluated(true)

        // Henüz ilk kareden sonra 1500 ms dolmadı (t=1200 ms < 1500 ms) -> geçiş YOK
        advanceTimeBy(400)
        assertEquals(sub2.url, rig2.lastUrl)

        // t=1600 ms (ilk kareden sonra 1500 ms aşıldı) -> OTOMATİK GEÇİŞ GERÇEKLEŞİR
        advanceTimeBy(400)
        assertEquals(dub2.url, rig2.lastUrl)
        assertEquals(1, rig2.coordinator.autoDubSwitchCount)
    }

    @Test
    fun givenInitialStreamPlaysFirstWithFallbacksAfter() = runTest {
        val initial = stream(source1, "https://a/initial")
        val fallback = stream(source1, "https://a/fallback")
        val rig = Rig(this, flow { delay(60_000) }, request = request)
        rig.coordinator.start(initial, listOf(fallback), 42_000)
        runCurrent()
        assertEquals(listOf(initial to 42_000L), rig.loaded)
        assertTrue(rig.coordinator.onFailure("x"))
        assertEquals("https://a/fallback", rig.lastUrl)
        assertEquals(42_000L, rig.loaded.last().second)
        rig.coordinator.onFirstFrame()
        advanceUntilIdle()
    }

    @Test
    fun withAutoSourceOffTheListLoadsOnlyWhenAsked() = runTest {
        var asked = 0
        val a = stream(source1, "https://a/1")
        val results = flow { asked++; emit(found(source1, a)) }
        val rig = Rig(this, results, autoSource = false, request = request)
        rig.coordinator.start(a, emptyList(), 0)
        advanceUntilIdle()
        assertEquals(0, asked)
        rig.coordinator.ensureSources()
        advanceUntilIdle()
        assertEquals(1, asked)
        assertEquals(listOf(a), rig.coordinator.streams)
    }

    @Test
    fun foundSizesAreUsedAndHlsAndTorrentAreNotProbed() = runTest {
        val direct = stream(source1, "https://a/file.mkv", size = null)
        val hls = stream(source1, "https://a/list.m3u8", size = null)
        val torrent = stream(source1, "magnet:?xt=urn:btih:cccccccccccccccccccccccccccccccccccccccc", size = null)
        val known = stream(source2, "https://b/known.mp4", size = 3_000_000_000L)
        val probed = mutableListOf<String>()
        val rig = Rig(
            this,
            flow { emit(found(source1, direct, hls, torrent)); emit(found(source2, known)) },
            probe = { probed += it.url; 7_700_000_000L },
            request = request,
        )
        rig.coordinator.start(null, emptyList(), 0)
        advanceUntilIdle()
        assertEquals(listOf("https://a/file.mkv"), probed)
        assertEquals(7_700_000_000L, rig.coordinator.sizeOf(direct))
        assertNull(rig.coordinator.sizeOf(hls))
        assertNull(rig.coordinator.sizeOf(torrent))
        assertEquals(3_000_000_000L, rig.coordinator.sizeOf(known))

        // Torrent üst bilgisinden gelen boyut da kaydedilir.
        rig.coordinator.reportSize(torrent.url, 22_000_000_000L)
        assertEquals(22_000_000_000L, rig.coordinator.sizeOf(torrent))
        rig.coordinator.onFirstFrame()
    }

    @Test
    fun aFailingSizeProbeIsSilent() = runTest {
        val a = stream(source1, "https://a/file.mkv", size = null)
        val rig = Rig(this, flow { emit(found(source1, a)) }, probe = { null }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        advanceUntilIdle()
        assertNull(rig.coordinator.sizeOf(a))
        assertEquals(listOf(a.url), rig.loaded.map { it.first.url })
        rig.coordinator.onFirstFrame()
    }

    @Test
    fun theUsersPreviousChoiceStartsFirstInItsGroup() = runTest {
        val a = stream(source1, "https://a/1", size = 1_000_000_000L)
        val b = stream(source2, "https://b/1", size = 2_000_000_000L)
        val rig = Rig(this, flow { emit(found(source1, a, b.copy(source = source2))) }, preference = SourcePref(2, "Sahte B"), request = request)
        rig.coordinator.start(null, emptyList(), 0)
        advanceUntilIdle()
        assertEquals("https://b/1", rig.loaded.first().first.url)
        rig.coordinator.onFirstFrame()
    }

    @Test
    fun skippingWorksForTorrentWithALongerTimeout() = runTest {
        val torrent = stream(source1, "magnet:?xt=urn:btih:dddddddddddddddddddddddddddddddddddddddd")
        val direct = stream(source2, "https://b/1", res = 480)
        val rig = Rig(this, flow { emit(found(source1, torrent)); emit(found(source2, direct)) }, request = request)
        // Doğrudan bağlantı torrentten önce gelir.
        rig.coordinator.start(null, emptyList(), 0)
        advanceUntilIdle()
        assertEquals("https://b/1", rig.loaded.first().first.url)
        rig.coordinator.onFirstFrame()
    }
    @Test
    fun probeRejectsNotMediaAndAdvancesToNextCandidate() = runTest {
        // Boyutu bilinmeyen (bu yüzden SourceMediaRules ile elenmemiş) ama yoklamada HTML/NotMedia dönen sahte kaynak
        val badHtml = stream(source1, "https://a/fake_html", res = 1080, size = null)
        val goodStream = stream(source2, "https://b/real_movie", res = 720, size = 1_500_000_000L)
        val rig = Rig(
            scope = this,
            results = flow { emit(found(source1, badHtml)); emit(found(source2, goodStream)) },
            preferDub = false,
            request = request,
            sourceProbe = { s ->
                if (s.url == badHtml.url) Probe.Rejected(Probe.Reason.NotMedia)
                else Probe.Ok(SourceKind.Progressive, s.sizeBytes)
            },
        )
        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        advanceTimeBy(100) // probe badHtml -> NotMedia -> startFailed -> nextCandidate(goodStream) -> probe goodStream -> Ok -> load(goodStream)
        advanceTimeBy(100)

        // Sahte kaynak (badHtml) yoklamada elenmeli ve iyi kaynağa (goodStream) geçmeli
        assertEquals(listOf(goodStream.url), rig.loaded.map { it.first.url })
        assertEquals(SourcePhase.Starting, rig.coordinator.phase)
        rig.coordinator.onFirstFrame()
        assertEquals(SourcePhase.Playing, rig.coordinator.phase)
    }

    @Test
    fun probeTimeoutDoesNotEliminateAndStartsPlayback() = runTest {
        val slowStream = stream(source1, "https://a/slow", size = 2_000_000_000L)
        val rig = Rig(
            scope = this,
            results = flow { emit(found(source1, slowStream)) },
            preferDub = false,
            request = request,
            sourceProbe = { s ->
                delay(10_000) // 5s zaman aşımını aşıyor
                Probe.Ok(SourceKind.Progressive, s.sizeBytes)
            },
        )
        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        advanceTimeBy(5_100) // 5s probe zaman aşımı

        // Zaman aşımı durumunda kaynak elenmez ve oynatılmaya başlanır
        assertEquals(listOf(slowStream.url), rig.loaded.map { it.first.url })
        assertEquals(SourcePhase.Starting, rig.coordinator.phase)
        rig.coordinator.onFirstFrame()
        assertEquals(SourcePhase.Playing, rig.coordinator.phase)
    }

    @Test
    fun probeSmallSizeBelowThresholdEliminatesAndAdvances() = runTest {
        // Boyutu başta bilinmeyen ve yüksek çözünürlüklü olduğu için ilk denenen, ama probe ile 1 MB olduğu anlaşılan sahte film kaynağı
        val fakeProbeStream = stream(source1, "https://a/fake_probe", res = 1080, size = null)
        val realStream = stream(source2, "https://b/real_movie", res = 720, size = 800_000_000L)
        val rig = Rig(
            scope = this,
            results = flow { emit(found(source1, fakeProbeStream)); emit(found(source2, realStream)) },
            preferDub = false,
            request = request, // Movie (eşik 20 MB)
            sourceProbe = { s ->
                if (s.url == fakeProbeStream.url) {
                    Probe.Ok(SourceKind.Progressive, 1_000_000L) // 1 MB
                } else {
                    Probe.Ok(SourceKind.Progressive, s.sizeBytes)
                }
            },
        )
        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        advanceTimeBy(100) // fakeProbeStream probe edilir, 1 MB bulunur, elenir
        advanceTimeBy(100) // realStream probe edilir, oynatılır

        // 1 MB olan sahte kaynak elenmeli, 800 MB olan gerçek kaynak oynatılmalı
        assertEquals(listOf(realStream.url), rig.loaded.map { it.first.url })
        rig.coordinator.onFirstFrame()
        assertEquals(SourcePhase.Playing, rig.coordinator.phase)
    }

    /** Uzantısız HLS listesi (553 bayt) açılırken boyutu öğrenilirse kaynak elenmez; "kaynak bulunamadı" çıkmaz (1.4.5). */
    @Test
    fun smallManifestSizeDoesNotEliminateTheSourceBeingOpened() = runTest {
        val hls = stream(source1, "https://a/play/abc", size = null)
        val rig = Rig(
            scope = this,
            results = flow { emit(found(source1, hls)) },
            preferDub = false,
            request = request,
            sourceProbe = { Probe.Ok(SourceKind.Hls, null) },
        )
        rig.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(100)
        assertEquals(listOf(hls.url), rig.loaded.map { it.first.url })

        rig.coordinator.reportSize(hls.url, 553)
        assertEquals(SourcePhase.Starting, rig.coordinator.phase)
        rig.coordinator.onFirstFrame()
        rig.coordinator.reportSize(hls.url, 553)
        advanceUntilIdle()

        assertEquals(SourcePhase.Playing, rig.coordinator.phase)
        assertEquals(listOf(hls.url), rig.coordinator.streams.map { it.url })
        assertNull("liste boyutu dosya boyutu diye gösterilmez", rig.coordinator.sizes[hls.url])
        assertEquals(0, rig.pauses)
    }

    /** Gerçek küçük sahte dosya yine elenir; başka kaynak yoksa yazının arkasında oynamaya devam etmez (1.4.5). */
    @Test
    fun smallFakeFileIsStillEliminatedAndDoesNotKeepPlayingBehindTheMessage() = runTest {
        val fake = stream(source1, "https://a/fake", size = null)
        val rig = Rig(
            scope = this,
            results = flow { emit(found(source1, fake)) },
            preferDub = false,
            request = request,
            sourceProbe = { Probe.Ok(SourceKind.Progressive, null) },
        )
        rig.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(100)
        rig.coordinator.reportSize(fake.url, 1_000_000L)
        assertEquals(SourcePhase.Failed, rig.coordinator.phase)
        assertTrue(rig.coordinator.streams.isEmpty())
        assertEquals(1, rig.pauses)

        // Elenen kaynağın geç gelen karesi onu geri getirmez.
        rig.coordinator.onFirstFrame()
        advanceUntilIdle()
        assertEquals(SourcePhase.Failed, rig.coordinator.phase)
    }

    /** Son kaynak süresinde açılmadı ama sonradan oynamaya başladı: hata yazısı oynayan filmin üstünde kalmaz (1.4.5). */
    @Test
    fun lateFirstFrameOfTheTimedOutLastSourceClearsTheFailure() = runTest {
        val slow = stream(source1, "https://a/slow")
        val rig = Rig(this, flow { emit(found(source1, slow)) }, preferDub = false, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        advanceUntilIdle()
        assertEquals(SourcePhase.Failed, rig.coordinator.phase)
        assertEquals("yavaş kaynak durdurulmaz", 0, rig.pauses)

        rig.coordinator.onFirstFrame()
        advanceUntilIdle()
        assertEquals(SourcePhase.Playing, rig.coordinator.phase)
    }

    @Test
    fun allSourcesFailingProbeResultsInFailedPhase() = runTest {
        val bad1 = stream(source1, "https://a/bad1", size = null)
        val bad2 = stream(source2, "https://b/bad2", size = null)
        val rig = Rig(
            scope = this,
            results = flow { emit(found(source1, bad1, bad2)) },
            preferDub = false,
            request = request,
            sourceProbe = { s ->
                Probe.Rejected(Probe.Reason.NotMedia)
            },
        )
        rig.coordinator.start(null, emptyList(), 0)
        advanceUntilIdle()

        // Tüm kaynaklar elendiğinde siyah ekranda kalmaz, phase = Failed olur
        assertTrue(rig.loaded.isEmpty())
        assertEquals(SourcePhase.Failed, rig.coordinator.phase)
    }
    @Test
    fun fallbackWaitsForDubbedSourceWhenNextCandidateIsSubtitled() = runTest {
        val dubA = stream(source1, "https://a/dub", dub = true)
        val subB = stream(source1, "https://b/sub", dub = false)
        val dubC = stream(source2, "https://c/dub", dub = true)

        val rig = Rig(this, flow {
            emit(found(source1, dubA, subB))
            delay(1_500)
            emit(found(source2, dubC))
            delay(60_000)
        }, preferDub = true, request = request)

        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()

        assertEquals(listOf("https://a/dub"), rig.loaded.map { it.first.url })

        rig.coordinator.onFailure("playback-error")
        runCurrent()

        advanceTimeBy(1_600)
        assertEquals(listOf("https://a/dub", "https://c/dub"), rig.loaded.map { it.first.url })
        advanceUntilIdle()
    }

    @Test
    fun fallbackSwitchesToSubtitledWhenDubWaitTimesOut() = runTest {
        val dubA = stream(source1, "https://a/dub", dub = true)
        val subB = stream(source1, "https://b/sub", dub = false)

        val rig = Rig(this, flow {
            emit(found(source1, dubA, subB))
            delay(60_000)
        }, preferDub = true, request = request)

        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()

        assertEquals(listOf("https://a/dub"), rig.loaded.map { it.first.url })

        rig.coordinator.onFailure("playback-error")
        runCurrent()

        // 3 sn sonra henüz 6 sn dolmadığı için altyazılıya geçmez
        advanceTimeBy(3_000)
        assertEquals(listOf("https://a/dub"), rig.loaded.map { it.first.url })
        assertEquals(SourcePhase.Resolving, rig.coordinator.phase)

        // 6 sn tamamlanınca altyazılı kaynak başlar
        advanceTimeBy(3_100)
        assertEquals(listOf("https://a/dub", "https://b/sub"), rig.loaded.map { it.first.url })
        advanceUntilIdle()
    }

    @Test
    fun fallbackSwitchesToSubtitledImmediatelyWhenCollectionFinishes() = runTest {
        val dubA = stream(source1, "https://a/dub", dub = true)
        val subB = stream(source1, "https://b/sub", dub = false)

        val rig = Rig(this, flow {
            emit(found(source1, dubA, subB))
            delay(500)
        }, preferDub = true, request = request)

        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()

        assertEquals(listOf("https://a/dub"), rig.loaded.map { it.first.url })

        rig.coordinator.onFailure("playback-error")
        runCurrent()

        assertEquals(SourcePhase.Resolving, rig.coordinator.phase)

        // 500 ms sonra akış biter (finished = true) -> 6 sn beklemeden hemen altyazılı açılır
        advanceTimeBy(600)
        assertEquals(listOf("https://a/dub", "https://b/sub"), rig.loaded.map { it.first.url })
        advanceUntilIdle()
    }

    @Test
    fun fallbackDoesNotWaitWhenPreferDubIsFalse() = runTest {
        val dubA = stream(source1, "https://a/dub", dub = true)
        val subB = stream(source1, "https://b/sub", dub = false)

        val rig = Rig(this, flow {
            emit(found(source1, dubA, subB))
            delay(60_000)
        }, preferDub = false, request = request)

        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()

        assertEquals(listOf("https://a/dub"), rig.loaded.map { it.first.url })

        rig.coordinator.onFailure("playback-error")
        runCurrent()

        // preferDub kapalı olduğu için beklemeden hemen sıradaki aday başlar
        assertEquals(listOf("https://a/dub", "https://b/sub"), rig.loaded.map { it.first.url })
        advanceUntilIdle()
    }

    @Test
    fun fallbackDoesNotReselectTriedDubbedSource() = runTest {
        val dubA = stream(source1, "https://a/dub", dub = true)
        val subB = stream(source1, "https://b/sub", dub = false)
        val dubA_repeat = stream(source2, "https://a/dub", dub = true)

        val rig = Rig(this, flow {
            emit(found(source1, dubA, subB))
            delay(1_000)
            // Başka bir eklenti aynı adresi veya daha önce denenmiş kaynağı tekrar döndü
            emit(found(source2, dubA_repeat))
            delay(60_000)
        }, preferDub = true, request = request)

        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()

        assertEquals(listOf("https://a/dub"), rig.loaded.map { it.first.url })

        rig.coordinator.onFailure("playback-error")
        runCurrent()

        // 1 sn sonra a/dub tekrar geldi ama attempted içinde olduğu için seçilmez
        advanceTimeBy(1_500)
        assertEquals(listOf("https://a/dub"), rig.loaded.map { it.first.url })
        assertEquals(SourcePhase.Resolving, rig.coordinator.phase)

        // 6 sn süre dolunca subB başlar (a/dub tekrar denenmez)
        advanceTimeBy(5_000)
        assertEquals(listOf("https://a/dub", "https://b/sub"), rig.loaded.map { it.first.url })
        advanceUntilIdle()
    }

    @Test
    fun stallSwitchesToCandidateAtSamePositionAndShowsNotice() = runTest {
        val dubA = stream(source1, "https://a/dub", dub = true)
        val dubB = stream(source2, "https://b/dub", dub = true)

        val rig = Rig(this, flow {
            emit(found(source1, dubA))
            emit(found(source2, dubB))
        }, preferDub = true, request = request)

        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()

        assertEquals("https://a/dub", rig.lastUrl)
        rig.coordinator.onFirstFrame()
        assertEquals(SourcePhase.Playing, rig.coordinator.phase)

        // Oynatma 42. saniyeye geldi
        rig.positionMs = 42_000L

        // Takılma tetikle (10 sn kesintisiz)
        val stallStart = currentTime
        advanceTimeBy(10_000L)

        rig.coordinator.checkStall(
            firstFrameRendered = true,
            isSeeking = false,
            currentStallStartMs = stallStart,
            pastStalls = emptyList(),
        )
        runCurrent()

        // Bildirim gösterildi
        assertEquals(SourceNotice.StallSwitched, rig.coordinator.notice)
        // Yeni kaynağa aynı saniyeden (42_000 ms) geçildi
        assertEquals("https://b/dub", rig.lastUrl)
        assertEquals(42_000L, rig.loaded.last().second)
        // Eski kaynak yavaş işaretlendi
        assertTrue(SlowHostMemory.isSlow(dubA.url, currentTime))
    }

    @Test
    fun stallRevertsToPreviousSourceIfNewSourceFails() = runTest {
        val dubA = stream(source1, "https://a/dub", dub = true)
        val dubB = stream(source2, "https://b/dub", dub = true)

        val rig = Rig(this, flow {
            emit(found(source1, dubA))
            emit(found(source2, dubB))
        }, preferDub = true, request = request)

        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        rig.coordinator.onFirstFrame()
        rig.positionMs = 30_000L

        // Takılma ile dubB'ye geç
        val stallStart = currentTime
        advanceTimeBy(10_000L)
        rig.coordinator.checkStall(
            firstFrameRendered = true,
            isSeeking = false,
            currentStallStartMs = stallStart,
            pastStalls = emptyList(),
        )
        runCurrent()
        assertEquals("https://b/dub", rig.lastUrl)

        // dubB açılamadı (hata verdi) -> önceki kaynağa (dubA) kaldığı saniyeden geri dönmeli
        rig.coordinator.onFailure("timeout")
        runCurrent()
        assertEquals("https://a/dub", rig.lastUrl)
        assertEquals(30_000L, rig.loaded.last().second)
    }

    @Test
    fun stallOnManualSourceShowsManualSlowNoticeWithoutSwitching() = runTest {
        val dubA = stream(source1, "https://a/dub", dub = true)
        val dubB = stream(source2, "https://b/dub", dub = true)

        val rig = Rig(this, flow {
            emit(found(source1, dubA))
            emit(found(source2, dubB))
        }, preferDub = true, request = request)

        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        // Kullanıcı elle dubA seçti
        rig.coordinator.pick(dubA)
        advanceTimeBy(350)
        rig.coordinator.onFirstFrame()
        assertEquals(SourcePhase.Playing, rig.coordinator.phase)

        val stallStart = currentTime
        advanceTimeBy(10_000L)
        rig.coordinator.checkStall(
            firstFrameRendered = true,
            isSeeking = false,
            currentStallStartMs = stallStart,
            pastStalls = emptyList(),
        )
        runCurrent()

        // Elle seçim olduğu için otomatik geçiş yapılmaz, ManualSlow bildirimi verilir
        assertEquals(SourceNotice.ManualSlow, rig.coordinator.notice)
        assertEquals("https://a/dub", rig.lastUrl)
    }

    @Test
    fun twoHundredConsecutiveResultsDoNotRecomputeRankingEveryTime() = runTest {
        val streams = (1..200).map { i ->
            stream(source1, "https://example.com/stream_$i.mp4", dub = false, res = 720, size = 1_000_000_000L + i)
        }
        val rig = Rig(
            this,
            flow {
                for (s in streams) {
                    emit(found(source1, s))
                }
                delay(60_000)
            },
            preferDub = true,
            request = request,
        )
        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        // 200 ardışık sonuçta sıralama her sonuçta baştan yapılmamalıdır
        assertTrue(
            "200 sonuçta sıralama sayacı (${rig.coordinator.rankComputationCount}) 10'dan küçük olmalı",
            rig.coordinator.rankComputationCount < 10,
        )
    }

    @Test
    fun loadIsAlwaysCalledOnScopeDispatcherNeverOnRankingDispatcher() = runTest {
        val testMainThread = Thread.currentThread()
        val rankingThreadRef = java.util.concurrent.atomic.AtomicReference<Thread>()
        val rankingExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "ranking-test-worker-thread").also { rankingThreadRef.set(it) }
        }
        val customRankingDispatcher = rankingExecutor.asCoroutineDispatcher()

        val loadThreads = java.util.Collections.synchronizedList(mutableListOf<Thread>())
        val loadedStreams = java.util.Collections.synchronizedList(mutableListOf<PlayableStream>())

        val streams = (1..200).map { i ->
            stream(source1, "https://example.com/stream_$i.mp4", dub = false, res = 720, size = 1_000_000_000L + i)
        }

        try {
            val coordinator = SourceCoordinator(
                scope = this,
                request = request,
                streamsFor = {
                    flow {
                        for (s in streams) {
                            emit(found(source1, s))
                        }
                        delay(60_000)
                    }
                },
                preferenceFor = { null },
                remember = { _, _ -> },
                sizeProbe = { null },
                preferDub = false,
                autoSource = true,
                load = { s, p ->
                    loadThreads.add(Thread.currentThread())
                    loadedStreams.add(s)
                },
                position = { 0L },
                clock = { testScheduler.currentTime },
                sourceProbe = null,
                rankingDispatcher = customRankingDispatcher,
            )

            coordinator.start(null, emptyList(), 0)
            advanceUntilIdle()

            assertTrue("En az bir kaynak yuklenmeli", loadedStreams.isNotEmpty())
            assertTrue("Load en az bir kez cagirilmali", loadThreads.isNotEmpty())

            for (thread in loadThreads) {
                val isRankingThread = (rankingThreadRef.get() != null && thread == rankingThreadRef.get()) ||
                    thread.name.contains("ranking-test-worker-thread")
                assertFalse("load asla rankingDispatcher threadinde cagrilmamali", isRankingThread)
                assertEquals("load her zaman scope threadinde cagrilmali", testMainThread, thread)
            }
        } finally {
            customRankingDispatcher.close()
            rankingExecutor.shutdown()
        }
    }

    @Test
    fun firstRenderedFrameCancelsBackgroundDiscoveryAndPanelCanRestartIt() = runTest {
        val a = stream(source1, "https://a/1")
        var runs = 0
        var cancellations = 0
        val results = flow {
            runs++
            emit(found(source1, a))
            if (runs == 1) {
                try {
                    awaitCancellation()
                } finally {
                    cancellations++
                }
            }
        }
        val rig = Rig(this, results, preferDub = false, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        runCurrent()
        assertEquals(SourcePhase.Starting, rig.coordinator.phase)
        assertTrue(rig.coordinator.loading)
        assertEquals(1, runs)

        rig.coordinator.onFirstFrame()
        runCurrent()
        assertEquals(SourcePhase.Playing, rig.coordinator.phase)
        assertTrue("late dub/source results remain available during the grace window", rig.coordinator.loading)
        advanceTimeBy(PLAYBACK_DISCOVERY_GRACE_MS)
        runCurrent()
        assertFalse(rig.coordinator.loading)
        assertEquals(1, cancellations)

        // Source panel is an explicit user request and may resume discovery while playback continues.
        rig.coordinator.ensureSources()
        runCurrent()
        assertEquals(2, runs)
        assertFalse(rig.coordinator.loading)
    }

    @Test
    fun slowDubbedProviderAfterGraceStillAutoSwitches() = runTest {
        // Power S01E02 benzeri: altyazılı ~1 sn'de, dublajlı ~20 sn'de gelir (ilk kareden ~18 sn sonra; bugünkü 10 sn'yi aşar).
        val sub = stream(source1, "https://a/sub")
        val dub = stream(source2, "https://b/dub", dub = true)
        var cancellations = 0
        val rig = Rig(this, flow {
            emit(found(source1, sub))
            delay(20_000)
            emit(found(source2, dub))
            try {
                awaitCancellation()
            } finally {
                cancellations++
            }
        }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(StartPolicy.DUB_WAIT_MS + 100)
        assertEquals(sub.url, rig.lastUrl)
        advanceTimeBy(1_000)
        rig.coordinator.onFirstFrame()
        rig.coordinator.setAudioTracksEvaluated()
        rig.positionMs = 15_000
        advanceTimeBy(PLAYBACK_DISCOVERY_GRACE_MS + 1_000)
        assertTrue("dublaj beklenirken arama 10 sn'de kapanmaz", rig.coordinator.loading)
        assertEquals(0, cancellations)

        advanceTimeBy(6_000) // 20. sn: dublaj gelir
        runCurrent()
        assertEquals(dub.url, rig.lastUrl)
        assertEquals(15_000L, rig.loaded.last().second)
        assertEquals(SourceNotice.DubSwitched, rig.coordinator.notice)

        // Dublaj ilk kareyi verince arama kapanır (pencere dublaj çalarken 10 sn; süre geçti).
        advanceTimeBy(500)
        rig.coordinator.onFirstFrame()
        advanceTimeBy(1_100)
        runCurrent()
        assertFalse(rig.coordinator.loading)
        assertEquals(1, cancellations)
    }

    @Test
    fun subtitledOnlyDiscoveryStopsAfterThirtySeconds() = runTest {
        val sub = stream(source1, "https://a/sub")
        var cancellations = 0
        val rig = Rig(this, flow {
            emit(found(source1, sub))
            try {
                awaitCancellation()
            } finally {
                cancellations++
            }
        }, request = request)
        rig.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(StartPolicy.DUB_WAIT_MS + 100)
        rig.coordinator.onFirstFrame()
        advanceTimeBy(DiscoveryWindowRules.EXTENDED_MS - 1_000)
        assertTrue(rig.coordinator.loading)
        advanceTimeBy(1_100)
        runCurrent()
        assertFalse(rig.coordinator.loading)
        assertEquals(1, cancellations)

        // Panel aramayı bugünkü gibi yeniden başlatabilir.
        rig.coordinator.ensureSources()
        runCurrent()
        assertTrue(rig.coordinator.loading)
        rig.coordinator.cancel()
    }

    @Test
    fun lateProviderResultsDoNotProbeAlternativeSizesDuringPlayback() = runTest {
        val initial = stream(source1, "https://a/initial.mp4", dub = true, size = null)
        val late = stream(source2, "https://b/late.mp4", dub = true, size = null)
        var sizeProbeCalls = 0
        val rig = Rig(
            this,
            flow {
                delay(100)
                emit(found(source2, late))
                delay(60_000)
            },
            preferDub = true,
            request = request,
            probe = { sizeProbeCalls++; null },
        )

        rig.coordinator.start(initial, emptyList(), 0)
        runCurrent()
        assertEquals(SourcePhase.Starting, rig.coordinator.phase)
        rig.coordinator.onFirstFrame()
        advanceTimeBy(100)
        runCurrent()

        assertEquals(SourcePhase.Playing, rig.coordinator.phase)
        assertEquals("Late source should still be listed", listOf(late), rig.coordinator.streams)
        assertEquals("Background HEAD probes must not compete with video traffic", 0, sizeProbeCalls)
    }

    @Test
    fun blockingWrongContentRemovesAddonAndSwitchesAtCurrentPosition() = runTest {
        val s1a = stream(source1, "https://a/1.mp4", dub = true)
        val s1b = stream(source1, "https://a/2.mp4", dub = false)
        val s2 = stream(source2, "https://b/1.mp4", dub = false)
        val persisted = mutableListOf<StreamSource>()
        val coordinator = SourceCoordinator(
            scope = this,
            request = request,
            streamsFor = { flow { emit(found(source1, s1a, s1b)); emit(found(source2, s2)) } },
            preferDub = false,
            persistSourceBlock = { persisted += it },
            load = { _, _ -> },
            position = { 42_000L },
            clock = { testScheduler.currentTime },
            rankingDispatcher = Dispatchers.Unconfined,
        )
        coordinator.start(null, emptyList(), 0L)
        runCurrent()
        assertEquals("https://a/1.mp4", coordinator.current?.url)
        coordinator.onFirstFrame()

        assertTrue(coordinator.blockCurrentSourceAndAdvance())
        runCurrent()
        assertEquals(listOf(source1), persisted)
        assertEquals(SourceNotice.WrongContentBlockedSwitching, coordinator.notice)
        assertEquals(listOf(s2), coordinator.streams)
        assertEquals("https://b/1.mp4", coordinator.current?.url)

        // Son kaynak da engellenince başka kaynak yoksa Failed + WrongContentBlockedNone.
        coordinator.onFirstFrame()
        assertFalse(coordinator.blockCurrentSourceAndAdvance())
        runCurrent()
        assertEquals(SourcePhase.Failed, coordinator.phase)
        assertEquals(SourceNotice.WrongContentBlockedNone, coordinator.notice)
    }

    @Test
    fun blockingWrongContentPausesOnNoneAndWhileWaitingForLateSource() = runTest {
        val s1 = stream(source1, "https://a/1.mp4")
        val s2 = stream(source2, "https://b/1.mp4")
        var pauses = 0
        val loaded = mutableListOf<Pair<String, Long>>()

        // 1) Yeni kaynak beklenirken duraklatılır; geç kaynak gelince otomatik açılır
        val waitingCoordinator = SourceCoordinator(
            scope = this,
            request = request,
            streamsFor = {
                flow {
                    emit(found(source1, s1))
                    delay(5_000L)
                    emit(found(source2, s2))
                }
            },
            preferDub = false,
            load = { stream, pos -> loaded += stream.url to pos },
            pausePlayback = { pauses++ },
            position = { 42_000L },
            clock = { testScheduler.currentTime },
            rankingDispatcher = Dispatchers.Unconfined,
        )
        waitingCoordinator.start(null, emptyList(), 0L)
        runCurrent()
        waitingCoordinator.onFirstFrame()

        assertFalse(waitingCoordinator.blockCurrentSourceAndAdvance())
        runCurrent()
        assertEquals(1, pauses)
        assertEquals(SourcePhase.Resolving, waitingCoordinator.phase)
        assertEquals(SourceNotice.WrongContentBlockedWaiting, waitingCoordinator.notice)
        assertNull(waitingCoordinator.current)

        advanceTimeBy(5_100L)
        assertEquals("https://b/1.mp4", loaded.last().first)
        assertEquals(42_000L, loaded.last().second)

        // 2) Kalan kaynak da bitmişken engellenirse duraklatılır + Failed + WrongContentBlockedNone
        waitingCoordinator.onFirstFrame()
        assertFalse(waitingCoordinator.blockCurrentSourceAndAdvance())
        runCurrent()
        assertEquals(2, pauses)
        assertEquals(SourcePhase.Failed, waitingCoordinator.phase)
        assertEquals(SourceNotice.WrongContentBlockedNone, waitingCoordinator.notice)
    }

    @Test
    fun blockingWrongContentDoesNotPauseWhenNextCandidateIsReadyImmediately() = runTest {
        val s1 = stream(source1, "https://a/1.mp4")
        val s2 = stream(source2, "https://b/1.mp4")
        var pauses = 0
        val coordinator = SourceCoordinator(
            scope = this,
            request = request,
            streamsFor = { flow { emit(found(source1, s1)); emit(found(source2, s2)) } },
            preferDub = false,
            load = { _, _ -> },
            pausePlayback = { pauses++ },
            position = { 15_000L },
            clock = { testScheduler.currentTime },
            rankingDispatcher = Dispatchers.Unconfined,
        )
        coordinator.start(null, emptyList(), 0L)
        runCurrent()
        coordinator.onFirstFrame()

        assertTrue(coordinator.blockCurrentSourceAndAdvance())
        runCurrent()
        assertEquals(0, pauses)
        assertEquals("https://b/1.mp4", coordinator.current?.url)
    }

    @Test
    fun blockingWrongContentIsDisabledOnLiveStreams() = runTest {
        val liveRequest = StreamRequest(0, null, MediaType.Tv, addonType = "tv", pluginId = "cs:1")
        val liveStream = stream(source1, "https://tv/live.m3u8")
        val coordinator = SourceCoordinator(
            scope = this,
            request = liveRequest,
            streamsFor = { flow { emit(found(source1, liveStream)) } },
            load = { _, _ -> },
            clock = { testScheduler.currentTime },
            rankingDispatcher = Dispatchers.Unconfined,
        )
        coordinator.start(liveStream, emptyList(), 0L)
        runCurrent()
        assertFalse(coordinator.blockCurrentSourceAndAdvance())
        assertEquals(liveStream.url, coordinator.current?.url)
    }

    @Test
    fun audioSyncReportSwitchesWithoutBlockingAddon() = runTest {
        val s1a = stream(source1, "https://a/1.mp4", dub = true)
        val s1b = stream(source1, "https://a/2.mp4", dub = false)
        val reported = mutableListOf<StreamSource>()
        val coordinator = SourceCoordinator(
            scope = this,
            request = request,
            streamsFor = { flow { emit(found(source1, s1a, s1b)) } },
            preferDub = false,
            persistAudioSyncReport = { reported += it },
            load = { _, _ -> },
            position = { 33_000L },
            clock = { testScheduler.currentTime },
            rankingDispatcher = Dispatchers.Unconfined,
        )
        coordinator.start(null, emptyList(), 0L)
        runCurrent()
        assertEquals("https://a/1.mp4", coordinator.current?.url)
        coordinator.onFirstFrame()

        assertTrue(coordinator.reportAudioSyncAndSwitchNext())
        runCurrent()
        assertEquals(listOf(source1), reported)
        assertEquals(SourceNotice.AudioSyncSwitching, coordinator.notice)
        // Aynı eklenti engellenmez, ikinci akışı s1b açılır ve listede ikisi de kalır.
        assertEquals("https://a/2.mp4", coordinator.current?.url)
        assertEquals(2, coordinator.streams.size)

        // Başka aday kalmayınca hata vermez, kısa bildirim gösterir.
        advanceTimeBy(SourceCoordinator.STALE_FRAME_GUARD_MS + 10L)
        coordinator.onFirstFrame()
        assertFalse(coordinator.reportAudioSyncAndSwitchNext())
        assertEquals(SourceNotice.AudioSyncNoOtherSource, coordinator.notice)
        assertEquals(SourcePhase.Playing, coordinator.phase)
    }

    @Test
    fun reportsAskedAnsweredCountsAndElapsedSecondsWhileResolving() = runTest {
        val sources = listOf(StreamSource(1L, "A"), StreamSource(2L, "B"), StreamSource(3L, "C"))
        val coordinator = SourceCoordinator(
            scope = this,
            request = request,
            askedFor = { sources },
            streamsFor = {
                flow {
                    delay(2_000)
                    emit(StreamResult.Failed(sources[0], FailureReason.Timeout))
                    delay(1_000)
                    emit(found(sources[1], stream(sources[1], "https://b/dub.mp4", dub = true)))
                    delay(10_000)
                }
            },
            preferDub = true,
            load = { _, _ -> },
            clock = { testScheduler.currentTime },
            rankingDispatcher = Dispatchers.Unconfined,
        )

        coordinator.start(null, emptyList(), 0L)
        runCurrent()
        assertEquals(SourcePhase.Resolving, coordinator.phase)
        assertEquals(3, coordinator.askedCount)
        assertEquals(0, coordinator.answeredCount)
        assertEquals(0, coordinator.resolveElapsedSeconds())

        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(1, coordinator.answeredCount)
        assertEquals(2, coordinator.resolveElapsedSeconds())

        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(SourcePhase.Starting, coordinator.phase)
        assertEquals(2, coordinator.answeredCount)
    }

    @Test
    fun liveMidPlaybackNetworkFailureSkipsSameSourceRetry() = runTest {
        val liveReq = StreamRequest(0, null, MediaType.Tv, addonType = "tv", pluginId = "cs:1")
        val a = stream(source1, "https://tv/1.m3u8")
        val b = stream(source2, "https://tv/2.m3u8")
        val rig = Rig(this, flow { emit(found(source1, a, b)) }, request = liveReq)
        rig.coordinator.start(null, emptyList(), 0L)
        runCurrent()
        assertEquals("https://tv/1.m3u8", rig.lastUrl)
        rig.coordinator.onFirstFrame()

        assertTrue(rig.coordinator.onFailure("ERROR_CODE_IO_NETWORK_CONNECTION_CLOSED (-1004)"))
        assertEquals("https://tv/2.m3u8", rig.lastUrl)
        assertTrue(rig.coordinator.notice is SourceNotice.StreamDropped)
    }

    @Test
    fun midPlaybackDecoderFailureSkipsSameSourceRetry() = runTest {
        val a = stream(source1, "https://a/1", size = 1_000_000_000L)
        val b = stream(source2, "https://b/2", size = 2_000_000_000L)
        val rig = Rig(this, flow { emit(found(source1, a, b)) }, request = request)
        rig.positionMs = 42_000L
        rig.coordinator.start(null, emptyList(), 0L)
        runCurrent()
        rig.coordinator.onFirstFrame()

        assertTrue(rig.coordinator.onFailure("ERROR_CODE_DECODING_FAILED (4003)"))
        assertEquals("https://b/2", rig.lastUrl)
        assertEquals(42_000L, rig.loaded.last().second)
        assertTrue(rig.coordinator.notice is SourceNotice.StreamDropped)
    }

    @Test
    fun manualPickMovesToNextCandidateWhenRevertSettingDisabled() = runTest {
        val source3 = StreamSource(3L, "Üçüncü")
        val a = stream(source1, "https://a/1", size = 1_000_000_000L)
        val b = stream(source2, "https://b/2", size = 2_000_000_000L)
        val c = stream(source3, "https://c/3", size = 1_500_000_000L)
        var posMs = 30_000L
        val loaded = mutableListOf<Pair<String, Long>>()
        val coordinator = SourceCoordinator(
            scope = this,
            request = request,
            streamsFor = { flow { emit(found(source1, a, b, c)) } },
            preferDub = false,
            revertOnSelectedFailure = false,
            load = { s, pos -> loaded += s.url to pos },
            position = { posMs },
            clock = { testScheduler.currentTime },
            rankingDispatcher = Dispatchers.Unconfined,
        )
        coordinator.start(null, emptyList(), 0L)
        runCurrent()
        val initial = coordinator.current!!
        val remaining = listOf(a, b).first { it.url != initial.url }
        coordinator.onFirstFrame()

        // initial oynarken kullanıcı C'yi elle seçer; C açılmazsa ayar kapalı olduğu için initial'a dönmek yerine diğer adaya geçilir.
        coordinator.pick(c)
        assertEquals("https://c/3", loaded.last().first)
        assertEquals(30_000L, loaded.last().second)

        assertTrue(coordinator.onFailure("ERROR_CODE_IO_BAD_HTTP_STATUS (2004)"))
        assertEquals(remaining.url, loaded.last().first)
        assertEquals(30_000L, loaded.last().second)
        assertTrue(coordinator.notice is SourceNotice.Skipped)
    }

    @Test
    fun autoRetryLimitStopsAfterThreeAttemptsWhileUnlimitedTriesAllFive() = runTest {
        val candidates = (1..5).map { i -> stream(source1, "https://s/$i") }

        val limitedLoaded = mutableListOf<String>()
        val limited = SourceCoordinator(
            scope = this,
            request = request,
            streamsFor = { flow { emit(found(source1, *candidates.toTypedArray())) } },
            preferDub = false,
            autoRetryLimit = 3,
            load = { s, _ -> limitedLoaded += s.url },
            clock = { testScheduler.currentTime },
            rankingDispatcher = Dispatchers.Unconfined,
        )
        limited.start(null, emptyList(), 0L)
        runCurrent()
        assertEquals(1, limitedLoaded.size)
        assertTrue(limited.onFailure("fail-1"))
        assertEquals(2, limitedLoaded.size)
        assertTrue(limited.onFailure("fail-2"))
        assertEquals(3, limitedLoaded.size)
        assertTrue(limited.onFailure("fail-3"))
        assertEquals(3, limitedLoaded.size)
        assertEquals(SourcePhase.Failed, limited.phase)

        val unlimitedLoaded = mutableListOf<String>()
        val unlimited = SourceCoordinator(
            scope = this,
            request = request,
            streamsFor = { flow { emit(found(source1, *candidates.toTypedArray())) } },
            preferDub = false,
            autoRetryLimit = null,
            load = { s, _ -> unlimitedLoaded += s.url },
            clock = { testScheduler.currentTime },
            rankingDispatcher = Dispatchers.Unconfined,
        )
        unlimited.start(null, emptyList(), 0L)
        runCurrent()
        repeat(4) { idx ->
            assertTrue(unlimited.onFailure("fail-${idx + 1}"))
        }
        assertEquals(5, unlimitedLoaded.size)
        assertEquals(SourcePhase.Starting, unlimited.phase)
    }

    private fun TestScope.verifyHttpThreeRefreshesThenRetrySameThenFallback(primaryUrl: String, fallbackUrl: String) {
        val primary = stream(source1, primaryUrl, size = 2_000_000_000L)
        val fallback = stream(source2, fallbackUrl, size = 1_500_000_000L)
        val rig = Rig(
            this,
            flow {
                emit(found(source1, primary))
                emit(found(source2, fallback))
            },
            preferDub = false,
            request = request,
        )
        rig.coordinator.start(null, emptyList(), 0L)
        runCurrent()
        assertEquals(primaryUrl, rig.lastUrl)
        rig.coordinator.onFirstFrame()

        rig.positionMs = 42_000L
        val detail = "ERROR_CODE_IO_BAD_HTTP_STATUS (2004) http=503"
        var recoveryAttempts = 0
        var lastLoadedUrl: String? = primaryUrl

        fun simulatePlayerHttpError() {
            val decision = MidPlaybackRecoveryRules.evaluateTransientRecovery(
                isBehindLive = false,
                isHttpError = true,
                recoveryAttempts = recoveryAttempts,
                released = false,
            )
            if (decision == MidPlaybackRecoveryRules.TransientRefreshDecision.RefreshSameStream) {
                recoveryAttempts++
                rig.coordinator.onTransientRefresh(detail)
            } else {
                val handled = rig.coordinator.onFailure(detail)
                assertTrue(handled)
                val nextLoaded = rig.loaded.last().first.url
                if (nextLoaded != lastLoadedUrl) {
                    recoveryAttempts = 0
                    lastLoadedUrl = nextLoaded
                }
            }
        }

        // 1..3: sessiz tazeleme + kısa RetryingCurrent bildirimi; henüz yeniden yükleme/geçiş yapılmaz
        repeat(3) { idx ->
            simulatePlayerHttpError()
            assertEquals(idx + 1, recoveryAttempts)
            assertEquals(1, rig.loaded.size)
            assertEquals(SourceNotice.RetryingCurrent(detail), rig.coordinator.notice)
        }

        // 4. HTTP hatası: 3 tazeleme tükendiği için MidPlaybackRecoveryRules RetrySame aynı kaynağı kaldığı konumdan bir kez daha dener
        rig.coordinator.clearNotice()
        simulatePlayerHttpError()
        assertEquals(2, rig.loaded.size)
        assertEquals(primaryUrl, rig.loaded.last().first.url)
        assertEquals(42_000L, rig.loaded.last().second)
        assertEquals(SourceNotice.RetryingCurrent(detail), rig.coordinator.notice)
        // Aynı URL ile RetrySame recoveryAttempts sayacını sıfırlamaz: RetrySame hemen HTTP hatası verirse doğrudan yedeğe geçer
        assertEquals(3, recoveryAttempts)

        // 5. HTTP hatası: yedek kaynağa düşer
        simulatePlayerHttpError()
        assertEquals(3, rig.loaded.size)
        assertEquals(fallbackUrl, rig.loaded.last().first.url)
        assertEquals(42_000L, rig.loaded.last().second)
        assertEquals(0, recoveryAttempts)
        advanceUntilIdle()
    }

    @Test
    fun vodHttpFailureDoesThreeTransientRefreshesThenRetrySameThenFallback() = runTest {
        verifyHttpThreeRefreshesThenRetrySameThenFallback(
            primaryUrl = "https://cdn.example.com/movie-1080p.mp4",
            fallbackUrl = "https://mirror.example.com/movie-720p.mp4",
        )
    }

    @Test
    fun localTorrentHttpFailureDoesThreeTransientRefreshesThenRetrySameThenFallback() = runTest {
        verifyHttpThreeRefreshesThenRetrySameThenFallback(
            primaryUrl = "http://127.0.0.1:41234/stream.mkv",
            fallbackUrl = "https://mirror.example.com/movie-720p.mp4",
        )
    }

    @Test
    fun blacklistedHostIsSkippedAutomaticallyButPlaysOnManualPickAndLiftsOnFirstFrame() = runTest {
        val badUrl = "https://bad.example.com/dub-1080.mp4"
        val goodUrl = "https://good.example.com/sub-720.mp4"
        val badStream = stream(source1, badUrl, dub = true, res = 1080)
        val goodStream = stream(source2, goodUrl, dub = false, res = 720)
        var state = com.kaan.play.data.stream.SourceHealthState()
        val now = 5_000_000L
        repeat(3) {
            state = com.kaan.play.data.stream.SourceHealthRules.recordFailure(state, source1, badUrl, "HTTP 503", now)
        }
        val coordinator = SourceCoordinator(
            scope = this,
            request = request,
            streamsFor = { flow { emit(found(source1, badStream)); emit(found(source2, goodStream)) } },
            preferDub = true,
            isBlacklistedHost = { url -> com.kaan.play.data.stream.SourceHealthRules.isUrlBlacklisted(state, url, now) },
            onSourceFirstFrame = { s -> state = com.kaan.play.data.stream.SourceHealthRules.recordSuccess(state, s.source, s.url, now + 1_000L) },
            onSourceFailure = { s, detail -> state = com.kaan.play.data.stream.SourceHealthRules.recordFailure(state, s.source, s.url, detail, now + 1_000L) },
            load = { _, _ -> },
            clock = { testScheduler.currentTime },
            rankingDispatcher = Dispatchers.Unconfined,
        )
        coordinator.start(null, emptyList(), 0L)
        advanceTimeBy(StartPolicy.DUB_WAIT_MS + 100)

        // Otomatik seçim engelli badStream (dublajlı) yerine goodStream'i seçer; ancak panel için streams listesinde badStream sona atılmış hâlde durur
        assertEquals(goodUrl, coordinator.current?.url)
        assertEquals(listOf(goodStream, badStream), coordinator.ranked())

        // Kullanıcı panelden kara listedeki kaynağı elle seçerse yine açılır
        coordinator.onFirstFrame()
        coordinator.pick(badStream)
        assertEquals(badUrl, coordinator.current?.url)

        // İlk kare gelince kara liste ve ardışık hata sayacı kalkar
        advanceTimeBy(SourceCoordinator.STALE_FRAME_GUARD_MS + 100)
        coordinator.onFirstFrame()
        runCurrent()
        assertFalse(com.kaan.play.data.stream.SourceHealthRules.isUrlBlacklisted(state, badUrl, now + 1_000L))
        assertEquals(listOf(badStream, goodStream), coordinator.ranked())
    }
}
