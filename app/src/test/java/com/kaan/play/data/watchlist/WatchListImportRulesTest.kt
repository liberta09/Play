package com.kaan.play.data.watchlist

import com.kaan.play.data.model.MediaType
import com.kaan.play.data.watchlist.WatchListImportRules.RawRow
import com.kaan.play.data.watchlist.WatchedShareRules.WATCHLIST_CERT_SHA256
import com.kaan.play.data.watchlist.WatchedShareRules.WATCHLIST_PACKAGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchListImportRulesTest {

    @Test fun validRowsAreKeptNewestFirst() {
        val items = WatchListImportRules.items(
            listOf(
                RawRow("movie", 603, "Matrix", "/m.jpg", 10L),
                RawRow("TV", 1396, " Breaking Bad ", null, 20L),
            ),
        )
        assertEquals(
            listOf(
                WatchListImportRules.Item(MediaType.Tv, 1396, "Breaking Bad", null, 20L),
                WatchListImportRules.Item(MediaType.Movie, 603, "Matrix", "/m.jpg", 10L),
            ),
            items,
        )
    }

    @Test fun invalidRowsAreDropped() {
        val items = WatchListImportRules.items(
            listOf(
                RawRow("anime", 1, "A", null, 1L),
                RawRow(null, 2, "B", null, 1L),
                RawRow("movie", 0, "C", null, 1L),
                RawRow("movie", -3, "D", null, 1L),
                RawRow("movie", Int.MAX_VALUE.toLong() + 1, "E", null, 1L),
                RawRow("movie", 5, "  ", null, 1L),
                RawRow("movie", 6, null, null, 1L),
            ),
        )
        assertTrue(items.isEmpty())
    }

    @Test fun duplicatesKeepNewestAndPosterIsSanitized() {
        val items = WatchListImportRules.items(
            listOf(
                RawRow("movie", 7, "Eski", "/e.jpg", 1L),
                RawRow("movie", 7, "Yeni", "https://evil/x.jpg", 9L),
                RawRow("tv", 7, "Dizi", "/d.jpg", 5L),
            ),
        )
        assertEquals(listOf("Yeni", "Dizi"), items.map { it.title })
        assertNull(items[0].posterPath)
    }

    @Test fun listIsCapped() {
        val rows = (1..80).map { RawRow("movie", it.toLong(), "T$it", null, it.toLong()) }
        assertEquals(WatchListImportRules.MAX_ITEMS, WatchListImportRules.items(rows).size)
    }

    @Test fun visibleOnlyForSharedProfile() {
        assertTrue(WatchListImportRules.visibleFor("p1", "p1"))
        assertFalse(WatchListImportRules.visibleFor("p2", "p1"))
        assertFalse(WatchListImportRules.visibleFor("p1", null)) // Kapalı
        assertFalse(WatchListImportRules.visibleFor(null, null))
        assertFalse(WatchListImportRules.visibleFor("", ""))
    }

    @Test fun providerMustBeWatchListWithRightSignature() {
        val good: (String) -> Collection<String>? = { listOf(WATCHLIST_CERT_SHA256) }
        assertTrue(WatchListImportRules.isTrustedProvider(WATCHLIST_PACKAGE, good))
        assertFalse(WatchListImportRules.isTrustedProvider("com.evil.app", good))
        assertFalse(WatchListImportRules.isTrustedProvider(null, good))
        assertFalse(WatchListImportRules.isTrustedProvider(WATCHLIST_PACKAGE) { listOf("00".repeat(32)) })
        assertFalse(WatchListImportRules.isTrustedProvider(WATCHLIST_PACKAGE) { null })
    }

    @Test fun columnsMatchContract() {
        assertEquals(listOf("type", "tmdb_id", "title", "poster_path", "added_at"), WatchListImportRules.COLUMNS)
        assertEquals("com.kaan.watchlist.list", WatchListImportRules.AUTHORITY)
    }
}
