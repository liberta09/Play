package com.kaan.play.data.library

import com.kaan.play.data.db.WatchHistoryEntity
import com.kaan.play.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class PlaySummaryRulesTest {

    private val zone: ZoneId = ZoneId.of("Europe/Istanbul")
    private val hour = 3_600_000L
    private var nextId = 1L

    private fun at(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0, s: Int = 0): Long =
        LocalDateTime.of(y, m, d, h, min, s).atZone(zone).toInstant().toEpochMilli()

    private fun movie(tmdb: Int, title: String, when_: Long, pos: Long = 2 * hour, dur: Long = 2 * hour, poster: String? = "/m$tmdb.jpg") =
        WatchHistoryEntity(
            id = nextId++, tmdbId = tmdb, type = MediaType.Movie, positionMs = pos, durationMs = dur,
            lastWatchedAt = when_, title = title, posterPath = poster,
        )

    private fun ep(tmdb: Int, title: String, s: Int, e: Int, when_: Long, pos: Long = 45 * 60_000L, dur: Long = 45 * 60_000L) =
        WatchHistoryEntity(
            id = nextId++, tmdbId = tmdb, type = MediaType.Tv, season = s, episode = e, positionMs = pos, durationMs = dur,
            lastWatchedAt = when_, title = title, posterPath = "/t$tmdb.jpg",
        )

    private fun ready(rows: List<WatchHistoryEntity>, year: Int = 2026): PlaySummary {
        val r = PlaySummaryRules.compute(rows, year, zone)
        assertTrue("özet bekleniyordu: $r", r is PlaySummaryResult.Ready)
        return (r as PlaySummaryResult.Ready).summary
    }

    @Test fun emptyData_isEmpty() {
        assertEquals(PlaySummaryResult.Empty(2026), PlaySummaryRules.compute(emptyList(), 2026, zone))
    }

    @Test fun underOneHour_isEmpty() {
        val rows = listOf(movie(1, "A", at(2026, 3, 1), pos = 59 * 60_000L, dur = 2 * hour))
        assertEquals(PlaySummaryResult.Empty(2026), PlaySummaryRules.compute(rows, 2026, zone))
    }

    @Test fun moviesOnly() {
        val s = ready(
            listOf(
                movie(1, "Bitti", at(2026, 3, 1)),
                movie(2, "Yarım", at(2026, 4, 1), pos = 30 * 60_000L),
            ),
        )
        assertEquals(1, s.moviesFinished)
        assertEquals(0, s.seriesCount)
        assertEquals(0, s.episodeCount)
        assertNull(s.topSeries)
        assertEquals(2 * hour + 30 * 60_000L, s.totalWatchMs)
        assertEquals(3, s.totalHours) // 2,5 saat → 3
        assertEquals(listOf("Bitti", "Yarım"), s.topTitles.map { it.title })
        assertEquals(3, s.topMonth)
    }

    @Test fun seriesOnly() {
        val rows = listOf(
            ep(10, "Dizi A", 1, 1, at(2026, 5, 1)),
            ep(10, "Dizi A", 1, 2, at(2026, 5, 2)),
            ep(10, "Dizi A", 1, 3, at(2026, 5, 3)),
            ep(20, "Dizi B", 1, 1, at(2026, 6, 1)),
        )
        val s = ready(rows)
        assertEquals(0, s.moviesFinished)
        assertEquals(2, s.seriesCount)
        assertEquals(4, s.episodeCount)
        assertEquals("Dizi A", s.topSeries?.title)
        assertEquals(3, s.topSeries?.episodes)
        assertEquals("/t10.jpg", s.topSeries?.posterPath)
        assertEquals(5, s.topMonth)
    }

    @Test fun yearBoundary_dec31_and_jan1() {
        val dec31 = movie(1, "Aralık", at(2025, 12, 31, 23, 59, 59))
        val jan1 = movie(2, "Ocak", at(2026, 1, 1, 0, 0, 0))
        val s2026 = ready(listOf(dec31, jan1), 2026)
        assertEquals(listOf("Ocak"), s2026.topTitles.map { it.title })
        assertEquals(1, s2026.topMonth)
        val s2025 = ready(listOf(dec31, jan1), 2025)
        assertEquals(listOf("Aralık"), s2025.topTitles.map { it.title })
        assertEquals(12, s2025.topMonth)
    }

    @Test fun january_showsPreviousYear() {
        assertEquals(2025, PlaySummaryRules.summaryYear(at(2026, 1, 15), zone))
        assertEquals(2025, PlaySummaryRules.summaryYear(at(2026, 1, 1, 0, 0, 0), zone))
        assertEquals(2026, PlaySummaryRules.summaryYear(at(2026, 2, 1, 0, 0, 0), zone))
        assertEquals(2026, PlaySummaryRules.summaryYear(at(2026, 12, 31, 23, 59, 59), zone))
    }

    @Test fun unwatchedRow_usesPosition() {
        val unwatched = movie(1, "Yarım", at(2026, 3, 1), pos = 80 * 60_000L, dur = 2 * hour)
        assertEquals(80 * 60_000L, PlaySummaryRules.watchMs(unwatched))
        val watched = movie(2, "Bitti", at(2026, 3, 1), pos = 115 * 60_000L, dur = 2 * hour)
        assertEquals(2 * hour, PlaySummaryRules.watchMs(watched))
        val s = ready(listOf(unwatched))
        assertEquals(0, s.moviesFinished)
        assertEquals(80 * 60_000L, s.totalWatchMs)
    }

    @Test fun ties_areStable() {
        // Aynı süre: ada göre A–Z; girdi sırası değişse de sonuç aynı.
        val rows = listOf(
            movie(3, "Charlie", at(2026, 7, 1)),
            movie(1, "alfa", at(2026, 8, 1)),
            movie(2, "Bravo", at(2026, 9, 1)),
            movie(4, "Delta", at(2026, 10, 1)),
        )
        val a = ready(rows)
        val b = ready(rows.reversed())
        assertEquals(listOf("alfa", "Bravo", "Charlie"), a.topTitles.map { it.title })
        assertEquals(a, b)
        // Ay eşitliği: önceki ay.
        assertEquals(7, a.topMonth)

        // Dizide bölüm eşitliği: daha çok süre, sonra ad.
        val series = listOf(
            ep(30, "Zeta", 1, 1, at(2026, 5, 1)), ep(30, "Zeta", 1, 2, at(2026, 5, 1)),
            ep(31, "Eta", 1, 1, at(2026, 5, 1)), ep(31, "Eta", 1, 2, at(2026, 5, 1)),
        )
        assertEquals("Eta", ready(series).topSeries?.title)
        assertEquals("Eta", ready(series.reversed()).topSeries?.title)
    }

    @Test fun liveRows_areIgnored() {
        val live = WatchHistoryEntity(
            id = 99, tmdbId = 0, type = MediaType.Tv, positionMs = 5 * hour, durationMs = 0,
            lastWatchedAt = at(2026, 3, 1), title = "Kanal", posterPath = null, pluginId = "cs:x",
        )
        assertEquals(PlaySummaryResult.Empty(2026), PlaySummaryRules.compute(listOf(live), 2026, zone))
    }

    @Test fun topTitles_combineSeriesEpisodes() {
        val rows = listOf(
            movie(1, "Film", at(2026, 3, 1)), // 2 saat
            ep(10, "Dizi", 1, 1, at(2026, 4, 1)), ep(10, "Dizi", 1, 2, at(2026, 4, 2)),
            ep(10, "Dizi", 1, 3, at(2026, 4, 3)), // 3 × 45 dk = 2,25 saat
        )
        val s = ready(rows)
        assertEquals(listOf("Dizi", "Film"), s.topTitles.map { it.title })
        assertEquals(4, s.topMonth)
    }

    @Test
    fun displayName_bosVeKisaAdlar() {
        assertNull(PlaySummaryRules.displayName(null))
        assertNull(PlaySummaryRules.displayName("   "))
        assertEquals("Kaan", PlaySummaryRules.displayName("  Kaan "))
        assertEquals("Çocuk Profili Ağ", PlaySummaryRules.displayName("Çocuk Profili Ağ")) // tam 16
    }

    @Test
    fun displayName_uzunAdKisaltilir_emojiBolunmez() {
        val long = PlaySummaryRules.displayName("Büyükannemin Çok Uzun Profil Adı")!!
        assertEquals("Büyükannemin Ço\u2026", long)
        assertEquals(PlaySummaryRules.NAME_MAX_CHARS, long.codePointCount(0, long.length))
        val emoji = "\uD83C\uDFAC".repeat(20) // 20 kod noktası, 40 char
        val cut = PlaySummaryRules.displayName(emoji)!!
        assertEquals("\uD83C\uDFAC".repeat(15) + "\u2026", cut)
    }
}
