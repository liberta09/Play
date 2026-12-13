package com.kaan.play.data.library

import com.kaan.play.data.db.WatchHistoryEntity
import com.kaan.play.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchProgressRulesTest {

    private val dur = 100 * 60_000L // 100 dk: %1 = 60 sn (eşiğin üstü)

    private fun row(season: Int, episode: Int, pos: Long, d: Long = dur, at: Long = 1L) = WatchHistoryEntity(
        tmdbId = 1, type = MediaType.Tv, season = season, episode = episode,
        positionMs = pos, durationMs = d, lastWatchedAt = at, title = "x", posterPath = null,
    )

    @Test fun zeroIsNotWatched() = assertEquals(WatchProgress.NotWatched, WatchProgressRules.of(0, dur))

    @Test fun belowRecordThresholdIsNotWatched() =
        assertEquals(WatchProgress.NotWatched, WatchProgressRules.of(WatchRules.MIN_RECORD_MS - 1, dur))

    @Test fun atRecordThresholdIsPartialClampedToOne() {
        // 30 sn / 100 dk = %0,5 → yuvarlanınca 1'e sıkıştırılır (0 asla yazılmaz).
        val p = WatchProgressRules.of(WatchRules.MIN_RECORD_MS, dur) as WatchProgress.Partial
        assertEquals(1, p.percent)
    }

    @Test fun onePercent() = assertEquals(1, (WatchProgressRules.of(dur / 100, dur) as WatchProgress.Partial).percent)

    @Test fun eightyNinePercent() {
        val p = WatchProgressRules.of(dur * 89 / 100, dur) as WatchProgress.Partial
        assertEquals(89, p.percent)
        assertEquals(11 * 60_000L, p.remainingMs)
        assertEquals(0.89f, p.fraction, 0.0001f)
    }

    @Test fun exactlyNinetyIsStillPartial() {
        // WatchRules: tam %90 henüz izlendi sayılmaz.
        assertEquals(90, (WatchProgressRules.of(dur * 90 / 100, dur) as WatchProgress.Partial).percent)
    }

    @Test fun aboveNinetyIsCompleted() = assertEquals(WatchProgress.Completed, WatchProgressRules.of(dur * 90 / 100 + 1, dur))

    @Test fun hundredIsCompletedAndFull() {
        val p = WatchProgressRules.of(dur, dur)
        assertEquals(WatchProgress.Completed, p)
        assertEquals(1f, p.fraction, 0f)
    }

    @Test fun roundsButNeverReaches100() {
        // %89,6 → 90; Partial yüzdesi 99'u geçmez.
        assertEquals(90, (WatchProgressRules.of(dur * 896 / 1000, dur) as WatchProgress.Partial).percent)
    }

    @Test fun unknownOrZeroDurationIsNotWatched() {
        assertEquals(WatchProgress.NotWatched, WatchProgressRules.of(5 * 60_000L, 0))
        assertEquals(WatchProgress.NotWatched, WatchProgressRules.of(5 * 60_000L, -1))
    }

    @Test fun noEntryIsNotWatched() = assertEquals(WatchProgress.NotWatched, WatchProgressRules.of(null))

    @Test fun seasonMapsEpisodesAndMissingIsNotWatched() {
        val rows = listOf(row(1, 1, dur), row(1, 2, dur * 45 / 100), row(2, 1, dur))
        val map = WatchProgressRules.season(rows, 1)
        assertEquals(WatchProgress.Completed, map[1])
        assertEquals(45, (map[2] as WatchProgress.Partial).percent)
        assertEquals(WatchProgress.NotWatched, WatchProgressRules.episode(rows, 1, 3))
        assertEquals(2, map.size)
    }

    @Test fun duplicateRowsUseNewest() {
        val rows = listOf(row(1, 1, dur, at = 1), row(1, 1, dur / 2, at = 5))
        assertEquals(50, (WatchProgressRules.episode(rows, 1, 1) as WatchProgress.Partial).percent)
    }

    @Test fun movieShowsOnlyWithRecord() {
        val movie = row(0, 0, dur / 2)
        assertTrue(WatchProgressRules.showForMovie(WatchProgressRules.movie(listOf(movie))))
        assertFalse(WatchProgressRules.showForMovie(WatchProgressRules.movie(emptyList())))
    }

    @Test fun remainingMinutesRoundsUp() {
        assertEquals(52, WatchProgressRules.remainingMinutes(51 * 60_000L + 1))
        assertEquals(1, WatchProgressRules.remainingMinutes(0))
        assertEquals(1, WatchProgressRules.remainingMinutes(10_000))
    }
}
