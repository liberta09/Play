package com.kaan.play.data.watchlist

import com.kaan.play.data.db.WatchHistoryEntity
import com.kaan.play.data.model.MediaType
import com.kaan.play.data.watchlist.WatchedShareRules.PROFILE_OFF
import com.kaan.play.data.watchlist.WatchedShareRules.WATCHLIST_CERT_SHA256
import com.kaan.play.data.watchlist.WatchedShareRules.WATCHLIST_PACKAGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchedShareRulesTest {

    private fun row(
        tmdbId: Int = 603,
        type: MediaType = MediaType.Movie,
        season: Int = 0,
        episode: Int = 0,
        position: Long,
        duration: Long = 100_000L,
        at: Long = 1_000L,
    ) = WatchHistoryEntity(
        tmdbId = tmdbId, type = type, season = season, episode = episode,
        positionMs = position, durationMs = duration, lastWatchedAt = at,
        title = "Başlık", posterPath = "/p.jpg", pluginId = "eklenti", dataUrl = "https://x/y", contentUrl = "https://x/z",
    )

    // --- %90 süzgeci ---

    @Test fun exactly90PercentIsNotShared() {
        assertTrue(WatchedShareRules.items(listOf(row(position = 90_000L))).isEmpty())
    }

    @Test fun above90PercentIsShared() {
        val items = WatchedShareRules.items(listOf(row(position = 90_001L, at = 42L)))
        assertEquals(listOf(WatchedShareRules.WatchedItem("movie", 603, 0, 0, 42L)), items)
    }

    @Test fun halfWatchedAndUnknownDurationAreNotShared() {
        val items = WatchedShareRules.items(
            listOf(row(position = 50_000L), row(tmdbId = 2, position = 5_000L, duration = 0L)),
        )
        assertTrue(items.isEmpty())
    }

    @Test fun rowsWithoutTmdbIdAreNotShared() {
        assertTrue(WatchedShareRules.items(listOf(row(tmdbId = 0, position = 99_000L))).isEmpty())
        assertTrue(WatchedShareRules.items(listOf(row(tmdbId = -5, position = 99_000L))).isEmpty())
    }

    @Test fun episodesKeepSeasonAndEpisodeAndMoviesAreZero() {
        val items = WatchedShareRules.items(
            listOf(
                row(tmdbId = 4057, type = MediaType.Tv, season = 3, episode = 5, position = 95_000L, at = 20L),
                row(tmdbId = 475557, season = 2, episode = 9, position = 99_000L, at = 10L),
            ),
        )
        assertEquals(
            listOf(
                WatchedShareRules.WatchedItem("tv", 4057, 3, 5, 20L),
                WatchedShareRules.WatchedItem("movie", 475557, 0, 0, 10L),
            ),
            items,
        )
    }

    @Test fun newestFirst() {
        val items = WatchedShareRules.items(listOf(row(tmdbId = 1, position = 99_000L, at = 1L), row(tmdbId = 2, position = 99_000L, at = 3L)))
        assertEquals(listOf(2, 1), items.map { it.tmdbId })
    }

    @Test fun onlyContractColumns() {
        assertEquals(listOf("type", "tmdb_id", "season", "episode", "watched_at"), WatchedShareRules.COLUMNS)
    }

    // --- Profil seçimi ---

    @Test fun defaultIsTheOnlyProfile() {
        assertEquals("a", WatchedShareRules.effectiveProfile(null, listOf("a")))
    }

    @Test fun defaultIsTheFirstProfileWhenSeveral() {
        assertEquals("a", WatchedShareRules.effectiveProfile(null, listOf("a", "b", "c")))
    }

    @Test fun noProfilesMeansOff() {
        assertNull(WatchedShareRules.effectiveProfile(null, emptyList()))
    }

    @Test fun explicitChoiceWins() {
        assertEquals("b", WatchedShareRules.effectiveProfile("b", listOf("a", "b")))
    }

    @Test fun offIsOff() {
        assertNull(WatchedShareRules.effectiveProfile(PROFILE_OFF, listOf("a", "b")))
    }

    @Test fun missingChosenProfileIsOff() {
        assertNull(WatchedShareRules.effectiveProfile("gone", listOf("a", "b")))
    }

    @Test fun deletingSharedProfileTurnsOff() {
        assertEquals(PROFILE_OFF, WatchedShareRules.storedAfterDelete("b", listOf("a", "b"), "b"))
        // Varsayılan (ilk profil) paylaşılıyorken o silinirse de Kapalı olur, sıradaki profile kaymaz.
        assertEquals(PROFILE_OFF, WatchedShareRules.storedAfterDelete(null, listOf("a", "b"), "a"))
    }

    @Test fun deletingAnotherProfileKeepsChoice() {
        assertEquals("b", WatchedShareRules.storedAfterDelete("b", listOf("a", "b", "c"), "c"))
        assertNull(WatchedShareRules.storedAfterDelete(null, listOf("a", "b"), "b"))
        assertEquals(PROFILE_OFF, WatchedShareRules.storedAfterDelete(PROFILE_OFF, listOf("a"), "a"))
    }

    @Test fun remapFollowsSyncedProfile() {
        assertEquals("new", WatchedShareRules.remapStored("old", mapOf("old" to "new")))
        assertEquals("b", WatchedShareRules.remapStored("b", mapOf("old" to "new")))
        assertEquals(PROFILE_OFF, WatchedShareRules.remapStored(PROFILE_OFF, mapOf("old" to "new")))
        assertNull(WatchedShareRules.remapStored(null, mapOf("old" to "new")))
    }

    // --- Çağıran denetimi ---

    private val good: (String) -> Collection<String>? = { if (it == WATCHLIST_PACKAGE) listOf(WATCHLIST_CERT_SHA256) else null }

    @Test fun watchListWithRightSignatureIsAllowed() {
        assertTrue(WatchedShareRules.isAuthorized(listOf(WATCHLIST_PACKAGE), good))
    }

    @Test fun colonSeparatedUppercaseDigestIsAccepted() {
        val formatted = WATCHLIST_CERT_SHA256.uppercase().chunked(2).joinToString(":")
        assertTrue(WatchedShareRules.isAuthorized(listOf(WATCHLIST_PACKAGE)) { listOf(formatted) })
    }

    @Test fun shellIsRejected() {
        assertFalse(WatchedShareRules.isAuthorized(listOf("com.android.shell"), good))
    }

    @Test fun otherPackageIsRejectedEvenWithSameSignature() {
        assertFalse(WatchedShareRules.isAuthorized(listOf("com.kaan.watchlist.fake")) { listOf(WATCHLIST_CERT_SHA256) })
        assertFalse(WatchedShareRules.isAuthorized(listOf("com.kaan.play"), good))
    }

    @Test fun noCallerPackagesIsRejected() {
        assertFalse(WatchedShareRules.isAuthorized(emptyList(), good))
    }

    @Test fun rightPackageWrongSignatureIsRejected() {
        assertFalse(WatchedShareRules.isAuthorized(listOf(WATCHLIST_PACKAGE)) { listOf("00".repeat(32)) })
    }

    @Test fun extraUnknownSignerIsRejected() {
        assertFalse(WatchedShareRules.isAuthorized(listOf(WATCHLIST_PACKAGE)) { listOf(WATCHLIST_CERT_SHA256, "ab".repeat(32)) })
    }

    @Test fun unreadableSignatureIsRejected() {
        assertFalse(WatchedShareRules.isAuthorized(listOf(WATCHLIST_PACKAGE)) { null })
        assertFalse(WatchedShareRules.isAuthorized(listOf(WATCHLIST_PACKAGE)) { emptyList() })
        assertFalse(WatchedShareRules.isAuthorized(listOf(WATCHLIST_PACKAGE)) { throw IllegalStateException("not found") })
    }

    @Test fun sha256HexMatchesKnownVector() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            WatchedShareRules.sha256Hex("abc".toByteArray()),
        )
    }
}
