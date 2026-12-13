package com.kaan.play.data.stream

import com.kaan.play.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentIdentityTest {

    @Test
    fun tmdbKeysStayExactlyAsBefore() {
        // Kayıtlı altyazı dili/senkron satırları bu anahtarlarla duruyor; değişirse kullanıcı hafızası kaybolur.
        assertEquals("movie:603", ContentIdentity.title(StreamRequest(603, "tt0133093", MediaType.Movie)))
        assertEquals("movie:603", ContentIdentity.item(StreamRequest(603, "tt0133093", MediaType.Movie)))
        val episode = StreamRequest(1396, "tt0903747", MediaType.Tv, season = 1, episode = 3)
        assertEquals("tv:1396", ContentIdentity.title(episode))
        assertEquals("tv:1396:1:3", ContentIdentity.item(episode))
        assertEquals("tv:1396:0:0", ContentIdentity.item(StreamRequest(1396, null, MediaType.Tv)))
    }

    @Test
    fun differentFilmsAndEpisodesAreDifferentContent() {
        val joker = StreamRequest(475557, "tt7286456", MediaType.Movie, title = "Joker")
        val spider = StreamRequest(557, null, MediaType.Movie, title = "Spider-Man")
        assertTrue(ContentIdentity.isDifferent(joker, spider))
        val e2 = StreamRequest(4057, null, MediaType.Tv, season = 1, episode = 2)
        val e3 = e2.copy(episode = 3)
        assertTrue(ContentIdentity.isDifferent(e2, e3))
        assertEquals(ContentIdentity.title(e2), ContentIdentity.title(e3)) // dil hafızası dizide ortak
    }

    @Test
    fun sameContentWithOtherDetailsIsNotDifferent() {
        val a = StreamRequest(475557, null, MediaType.Movie, title = "Joker")
        val b = a.copy(imdbId = "tt7286456", refresh = true, title = "Joker (2019)", year = 2019)
        assertFalse(ContentIdentity.isDifferent(a, b))
    }

    @Test
    fun contentWithoutTmdbNoLongerSharesOneKey() {
        val a = StreamRequest(0, null, MediaType.Movie, pluginId = "cs:dizibox", contentUrl = "https://site.example/film-a", title = "A")
        val b = a.copy(contentUrl = "https://site.example/film-b", title = "B")
        assertNotEquals(ContentIdentity.title(a), ContentIdentity.title(b))
        assertTrue(ContentIdentity.isDifferent(a, b))
        assertTrue(ContentIdentity.title(a).startsWith("movie:p:"))
        assertEquals(ContentIdentity.title(a), ContentIdentity.title(a.copy(title = "A (yeniden adlandı)")))
    }

    @Test
    fun liveChannelsAreKeyedByTheirOwnId() {
        val trt = StreamRequest(0, null, MediaType.Movie, pluginId = "nuvio_addon:1", addonType = "tv", addonContentId = "iptv:trt1", title = "TRT 1")
        val bbc = trt.copy(addonContentId = "iptv:bbcnews", title = "BBC News")
        assertTrue(ContentIdentity.isDifferent(trt, bbc))
    }

    @Test
    fun pluginSeriesLanguageKeyIsSharedAcrossEpisodes() {
        val e1 = StreamRequest(0, null, MediaType.Tv, season = 1, episode = 1, addonContentId = "kitsu:123:1:1")
        val e2 = e1.copy(episode = 2, addonContentId = "kitsu:123:1:2")
        assertEquals(ContentIdentity.title(e1), ContentIdentity.title(e2))
        assertTrue(ContentIdentity.isDifferent(e1, e2))
    }
}
