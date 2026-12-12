package com.kaan.play.ui.player

import com.kaan.play.data.model.MediaType
import com.kaan.play.data.stream.PlayableStream
import com.kaan.play.data.stream.StartPolicy
import com.kaan.play.data.stream.StreamOwnership
import com.kaan.play.data.stream.StreamRequest
import com.kaan.play.data.stream.StreamResult
import com.kaan.play.data.stream.StreamSource
import com.kaan.play.data.stream.StreamVerdicts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sahte bitiş: kaynak oynamadan sona varınca reddedilir, kaldığı yer (yüklemenin başlangıç konumu) korunur. */
@OptIn(ExperimentalCoroutinesApi::class)
class SourceCoordinatorPrematureEndTest {
    private val desi = StreamSource(1, "DesiFlix")
    private val reanime = StreamSource(2, "Reanime")
    private val third = StreamSource(3, "Ucuncu")
    private val movie = StreamRequest(557, "tt0145487", MediaType.Movie)
    private val key = StreamOwnership.keyOf(movie)
    private val min = 60_000L

    private fun stream(source: StreamSource, url: String, dub: Boolean = false) =
        PlayableStream(source, url, 1080, null, emptyMap(), emptyList(), dubbed = dub, forKey = key)

    private class Rig(scope: TestScope, request: StreamRequest, streams: List<PlayableStream>, var pos: Long = 0L) {
        val verdicts = StreamVerdicts()
        val loads = mutableListOf<Pair<String, Long>>()
        val coordinator = SourceCoordinator(
            scope = scope,
            request = request,
            streamsFor = {
                flow {
                    streams.groupBy { it.source }.forEach { (source, list) -> emit(StreamResult.Found(source, list)) }
                    delay(60_000)
                }
            },
            runtimeFor = { 121 },
            verdicts = verdicts,
            load = { s, start -> loads += s.url to start },
            position = { pos },
            clock = { scope.currentTime },
            rankingDispatcher = Dispatchers.Unconfined,
        )
    }

    @Test
    fun manualPickOfShortSource_endsWithoutPlaying_revertsToPreviousAtSameSecond() = runTest {
        val good = stream(desi, "https://desi/1", dub = true)
        val short = stream(reanime, "https://reanime/2")
        val rig = Rig(this, movie, listOf(good, short))
        rig.coordinator.start(null, emptyList(), 50 * min)
        advanceTimeBy(1_000)
        assertEquals("https://desi/1" to 50 * min, rig.loads.last())
        rig.coordinator.onFirstFrame()
        rig.pos = 52 * min

        rig.coordinator.pick(short)
        assertEquals("https://reanime/2" to 52 * min, rig.loads.last())
        // Kısa kaynak son kareyi çizdi (faz Playing, revertTo silindi) ve hemen bitti.
        advanceTimeBy(1_000)
        rig.coordinator.onFirstFrame()
        rig.pos = 23 * min // oynatıcının konumu artık yanlış kaynağın süresi
        rig.coordinator.onPrematureEnd("https://reanime/2", 52 * min, 23 * min)
        advanceTimeBy(100)

        assertEquals("https://desi/1" to 52 * min, rig.loads.last())
        assertEquals(SourceNotice.Mismatch, rig.coordinator.notice)
        assertTrue(rig.verdicts.isRejected(key, "https://reanime/2"))
        assertTrue(rig.coordinator.streams.none { it.url == "https://reanime/2" })
        advanceUntilIdle()
    }

    @Test
    fun automaticSourceEndingWithoutPlaying_switchesToNextAtStartPosition() = runTest {
        val short = stream(reanime, "https://reanime/2", dub = true)
        val next = stream(third, "https://third/3", dub = true)
        val rig = Rig(this, movie, listOf(short, next))
        rig.coordinator.start(null, emptyList(), 50 * min)
        advanceTimeBy(1_000)
        assertEquals("https://reanime/2", rig.loads.last().first)
        rig.pos = 23 * min
        rig.coordinator.onPrematureEnd("https://reanime/2", 50 * min, 23 * min) // faz Starting (ilk kare yok)
        advanceTimeBy(100)
        assertEquals("https://third/3" to 50 * min, rig.loads.last())
        assertTrue(rig.verdicts.isRejected(key, "https://reanime/2"))
        advanceUntilIdle()
    }

    @Test
    fun durationShorterThanStartPosition_isRejectedSynchronously() = runTest {
        val short = stream(reanime, "https://reanime/2", dub = true)
        val next = stream(third, "https://third/3", dub = true)
        val rig = Rig(this, movie, listOf(short, next))
        rig.coordinator.start(null, emptyList(), 50 * min)
        advanceTimeBy(1_000)
        rig.coordinator.onDuration(23 * min) // süre kontrolünü (TMDB) beklemeden
        assertEquals("https://third/3" to 50 * min, rig.loads.last())
        assertTrue(rig.verdicts.isRejected(key, "https://reanime/2"))
        advanceUntilIdle()
    }

    @Test
    fun staleEventForAnotherSource_isIgnored() = runTest {
        val a = stream(desi, "https://desi/1", dub = true)
        val b = stream(third, "https://third/3", dub = true)
        val rig = Rig(this, movie, listOf(a, b))
        rig.coordinator.start(null, emptyList(), 0)
        advanceTimeBy(1_000)
        rig.coordinator.onFirstFrame()
        val before = rig.loads.size
        rig.coordinator.onPrematureEnd("https://other/9", 50 * min, 23 * min)
        advanceTimeBy(100)
        assertEquals(before, rig.loads.size)
        assertEquals(SourcePhase.Playing, rig.coordinator.phase)
        advanceUntilIdle()
    }

    @Test
    fun noOtherSource_endsInNotFoundFlow() = runTest {
        val only = stream(reanime, "https://reanime/2")
        val rig = Rig(this, movie, listOf(only))
        rig.coordinator.start(null, emptyList(), 50 * min)
        advanceTimeBy(StartPolicy.DUB_WAIT_MS + 1_000)
        rig.coordinator.onPrematureEnd("https://reanime/2", 50 * min, 23 * min)
        advanceTimeBy(61_000)
        advanceUntilIdle()
        assertEquals(SourcePhase.Failed, rig.coordinator.phase)
        assertTrue(rig.coordinator.streams.isEmpty())
    }
}
