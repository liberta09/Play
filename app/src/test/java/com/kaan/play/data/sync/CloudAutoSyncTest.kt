package com.kaan.play.data.sync

import com.kaan.play.data.sync.CloudAutoSync.Reason
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CloudAutoSyncTest {

    private val base = 1_000_000L
    private val runs = mutableListOf<Long>()
    private var last = 0L
    private var online = true
    private var signedIn = true
    private var failing = 0

    private fun TestScope.auto() = CloudAutoSync(
        scope = backgroundScope,
        signedIn = { signedIn },
        online = { online },
        lastStart = { last },
        now = { base + currentTime },
    ) {
        last = base + currentTime
        runs += currentTime
        if (failing > 0) { failing--; Result.failure(IllegalStateException()) } else Result.success(Unit)
    }

    private fun TestScope.advance(ms: Long) { advanceTimeBy(ms); runCurrent() }

    @Test
    fun burstsAreMergedAndLimitedToOncePerMinute() = runTest {
        val auto = auto()
        repeat(5) { auto.request(Reason.Sources); advance(200) }
        advance(5_000)
        assertEquals(1, runs.size)
        repeat(3) { auto.request(Reason.Playback); advance(5_000) }
        assertEquals("dakika dolmadan yeniden çalışmaz", 1, runs.size)
        advance(60_000)
        assertEquals(2, runs.size)
        assertEquals(AutoSyncRules.MIN_INTERVAL_MS, runs[1] - runs[0])
        advance(600_000)
        assertEquals("tetikleme yoksa çalışmaz", 2, runs.size)
    }

    @Test
    fun offlineGivesUpAndResumesWhenTheNetworkReturns() = runTest {
        val auto = auto()
        online = false
        auto.request(Reason.Foreground)
        advance(600_000)
        assertEquals(0, runs.size)
        online = true
        auto.onNetworkAvailable()
        advance(3_000)
        assertEquals(1, runs.size)
        auto.onNetworkAvailable()
        advance(120_000)
        assertEquals("bekleyen iş yoksa bağlantı değişimi eşitlemez", 1, runs.size)
    }

    @Test
    fun failureIsRetriedWithGrowingDelay() = runTest {
        val auto = auto()
        failing = 2
        auto.request(Reason.Foreground)
        advance(70_000)
        assertEquals(2, runs.size)
        advance(130_000)
        assertEquals(3, runs.size)
        advance(2_000_000)
        assertEquals(3, runs.size)
    }

    @Test
    fun signedOutDoesNothing() = runTest {
        val auto = auto()
        signedIn = false
        auto.request(Reason.Foreground)
        advance(600_000)
        assertEquals(0, runs.size)
    }

    @Test
    fun clockGoingBackDoesNotBlock() {
        assertEquals(0L, AutoSyncRules.waitMs(now = 100, lastStart = 5_000))
        assertEquals(0L, AutoSyncRules.waitMs(now = 100, lastStart = 0))
        assertEquals(59_000L, AutoSyncRules.waitMs(now = 6_000, lastStart = 5_000))
    }
}
