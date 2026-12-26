package com.kaan.play.data.watchlist

import com.kaan.play.data.db.FavoriteEntity
import com.kaan.play.data.db.WatchHistoryEntity
import com.kaan.play.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchedShareProgressFavoritesTest {

    private var nextId = 1L

    private fun row(
        tmdbId: Int = 603,
        type: MediaType = MediaType.Movie,
        season: Int = 0,
        episode: Int = 0,
        position: Long,
        duration: Long = 100_000L,
        at: Long = 1_000L,
        title: String = "Matrix",
        poster: String? = "/p.jpg",
    ) = WatchHistoryEntity(
        id = nextId++, tmdbId = tmdbId, type = type, season = season, episode = episode,
        positionMs = position, durationMs = duration, lastWatchedAt = at,
        title = title, posterPath = poster, pluginId = "eklenti", dataUrl = "https://x/y", contentUrl = "https://x/z",
    )

    private fun fav(tmdbId: Int, type: MediaType = MediaType.Movie, at: Long, title: String = "F", poster: String? = "/f.jpg") =
        FavoriteEntity(tmdbId = tmdbId, type = type, title = title, posterPath = poster, addedAt = at)

    // --- /progress ---

    @Test fun halfWatchedMovieIsShared() {
        val items = WatchedShareRules.progress(listOf(row(position = 45_000L, at = 7L)))
        assertEquals(
            listOf(WatchedShareRules.ProgressItem("movie", 603, 0, 0, 45_000L, 100_000L, 7L, "Matrix", "/p.jpg")),
            items,
        )
    }

    @Test fun watchedTooShortAndUnknownDurationAreNotShared() {
        val items = WatchedShareRules.progress(
            listOf(
                row(tmdbId = 1, position = 95_000L),
                row(tmdbId = 2, position = 29_999L),
                row(tmdbId = 3, position = 50_000L, duration = 0L),
                row(tmdbId = 4, position = 90_000L), // tam %90 izlenmedi sayılır → yarım
            ),
        )
        assertEquals(listOf(4), items.map { it.tmdbId })
    }

    @Test fun seriesGivesOnlyLatestEpisode() {
        val items = WatchedShareRules.progress(
            listOf(
                row(tmdbId = 1396, type = MediaType.Tv, season = 1, episode = 2, position = 40_000L, at = 10L, title = "BB"),
                row(tmdbId = 1396, type = MediaType.Tv, season = 1, episode = 3, position = 60_000L, at = 30L, title = "BB"),
                row(tmdbId = 1396, type = MediaType.Tv, season = 1, episode = 1, position = 50_000L, at = 20L, title = "BB"),
            ),
        )
        assertEquals(1, items.size)
        assertEquals(1 to 3, items[0].season to items[0].episode)
        assertEquals("tv", items[0].type)
    }

    @Test fun seriesWhoseLatestEpisodeIsFinishedIsNotShared() {
        val items = WatchedShareRules.progress(
            listOf(
                row(tmdbId = 1396, type = MediaType.Tv, season = 1, episode = 2, position = 40_000L, at = 10L),
                row(tmdbId = 1396, type = MediaType.Tv, season = 1, episode = 3, position = 99_000L, at = 30L),
            ),
        )
        assertTrue(items.isEmpty())
    }

    @Test fun sameIdMovieAndSeriesAreSeparateAndNewestFirst() {
        val items = WatchedShareRules.progress(
            listOf(
                row(tmdbId = 42, position = 40_000L, at = 5L),
                row(tmdbId = 42, type = MediaType.Tv, season = 2, episode = 1, position = 40_000L, at = 9L),
            ),
        )
        assertEquals(listOf("tv", "movie"), items.map { it.type })
    }

    @Test fun progressWithoutTmdbIdOrWithPluginPosterHidesThem() {
        val items = WatchedShareRules.progress(
            listOf(
                row(tmdbId = 0, position = 40_000L),
                row(tmdbId = 7, position = 40_000L, poster = "https://site/poster.jpg"),
            ),
        )
        assertEquals(listOf(7), items.map { it.tmdbId })
        assertNull(items[0].posterPath)
    }

    // --- /favorites ---

    @Test fun favoritesNewestFirstWithoutTmdblessAndDuplicates() {
        val items = WatchedShareRules.favorites(
            listOf(
                fav(1, at = 10L),
                fav(0, at = 50L),
                fav(2, MediaType.Tv, at = 30L, poster = null),
                fav(1, at = 20L, title = "Yeni"),
            ),
        )
        assertEquals(
            listOf(
                WatchedShareRules.FavoriteItem("tv", 2, 30L, "F", null),
                WatchedShareRules.FavoriteItem("movie", 1, 20L, "Yeni", "/f.jpg"),
            ),
            items,
        )
    }

    @Test fun posterPathOnlyTmdbPaths() {
        assertEquals("/a.jpg", WatchedShareRules.tmdbPosterPath(" /a.jpg "))
        assertNull(WatchedShareRules.tmdbPosterPath("//evil/a.jpg"))
        assertNull(WatchedShareRules.tmdbPosterPath("https://x/a.jpg"))
        assertNull(WatchedShareRules.tmdbPosterPath("/"))
        assertNull(WatchedShareRules.tmdbPosterPath(null))
    }

    @Test fun columnsMatchContract() {
        assertEquals(
            listOf("type", "tmdb_id", "season", "episode", "position_ms", "duration_ms", "updated_at", "title", "poster_path"),
            WatchedShareRules.PROGRESS_COLUMNS,
        )
        assertEquals(listOf("type", "tmdb_id", "added_at", "title", "poster_path"), WatchedShareRules.FAVORITE_COLUMNS)
        assertEquals(listOf("type", "tmdb_id", "season", "episode", "watched_at"), WatchedShareRules.COLUMNS)
    }
}
