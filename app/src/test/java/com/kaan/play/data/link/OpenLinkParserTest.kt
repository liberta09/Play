package com.kaan.play.data.link

import com.kaan.play.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenLinkParserTest {

    /** "type=tv&tmdb=1" → ad → değerler (geliş sırasıyla), Uri.getQueryParameters ile aynı biçim. */
    private fun q(query: String): Map<String, List<String>> =
        query.split('&').filter { it.isNotEmpty() }.map { it.substringBefore('=') to it.substringAfter('=', "") }
            .groupBy({ it.first }, { it.second })

    private fun parse(query: String, scheme: String = "play", host: String = "open") = OpenLinkParser.parse(scheme, host, q(query))

    @Test
    fun validMovie() {
        assertEquals(OpenLink(MediaType.Movie, 475557), parse("type=movie&tmdb=475557"))
    }

    @Test
    fun validTv() {
        assertEquals(OpenLink(MediaType.Tv, 4057), parse("type=tv&tmdb=4057"))
    }

    @Test
    fun validTvWithSeasonAndEpisode() {
        assertEquals(OpenLink(MediaType.Tv, 4057, 3, 5), parse("type=tv&tmdb=4057&s=3&e=5"))
    }

    @Test
    fun seasonWithoutEpisodeIsIgnored() {
        assertEquals(OpenLink(MediaType.Tv, 4057), parse("type=tv&tmdb=4057&s=3"))
        assertEquals(OpenLink(MediaType.Tv, 4057), parse("type=tv&tmdb=4057&e=5"))
        assertEquals(OpenLink(MediaType.Tv, 4057), parse("type=tv&tmdb=4057&s=0&e=5"))
        assertEquals(OpenLink(MediaType.Tv, 4057), parse("type=tv&tmdb=4057&s=3&e=-1"))
        assertEquals(OpenLink(MediaType.Tv, 4057), parse("type=tv&tmdb=4057&s=x&e=5"))
    }

    @Test
    fun seasonEpisodeIgnoredForMovie() {
        assertEquals(OpenLink(MediaType.Movie, 603), parse("type=movie&tmdb=603&s=1&e=2"))
    }

    @Test
    fun badIdIsInvalid() {
        assertNull(parse("type=movie&tmdb=-5"))
        assertNull(parse("type=movie&tmdb=0"))
        assertNull(parse("type=movie&tmdb=abc"))
        assertNull(parse("type=movie&tmdb=12a"))
        assertNull(parse("type=movie&tmdb=+5"))
        assertNull(parse("type=movie&tmdb="))
        assertNull(parse("type=movie&tmdb=99999999999"))
    }

    @Test
    fun unknownTypeIsInvalid() {
        assertNull(parse("type=film&tmdb=603"))
        assertNull(parse("type=series&tmdb=603"))
        assertNull(parse("tmdb=603"))
    }

    @Test
    fun missingTmdbIsInvalid() {
        assertNull(parse("type=movie"))
        assertNull(parse(""))
    }

    @Test
    fun typeIsCaseInsensitive() {
        assertEquals(OpenLink(MediaType.Movie, 603), parse("type=MOVIE&tmdb=603"))
        assertEquals(OpenLink(MediaType.Tv, 1396), parse("type=Tv&tmdb=1396"))
    }

    @Test
    fun extraParamsIgnored() {
        assertEquals(OpenLink(MediaType.Movie, 603), parse("type=movie&tmdb=603&autoplay=1&ref=watchlist"))
    }

    @Test
    fun repeatedParamFirstWins() {
        assertEquals(OpenLink(MediaType.Movie, 603), parse("type=movie&tmdb=603&tmdb=604"))
        assertEquals(OpenLink(MediaType.Tv, 4057, 2, 1), parse("type=tv&type=movie&tmdb=4057&s=2&s=9&e=1"))
    }

    @Test
    fun otherSchemeOrHostIsNotOpenLink() {
        assertNull(parse("type=movie&tmdb=603", host = "add"))
        assertNull(parse("type=movie&tmdb=603", scheme = "https"))
        assertEquals(OpenLink(MediaType.Movie, 603), parse("type=movie&tmdb=603", scheme = "PLAY", host = "Open"))
    }

    @Test
    fun logLineHasOnlyTypeAndId() {
        assertEquals("PlayLink open type=movie tmdb=603", OpenLink(MediaType.Movie, 603).logLine())
        assertEquals("PlayLink open type=tv tmdb=4057", OpenLink(MediaType.Tv, 4057, 3, 5).logLine())
    }

    @Test
    fun seasonToSelectFallsBackWhenMissing() {
        assertEquals(3, OpenLinkParser.seasonToSelect(listOf(1, 2, 3), 3))
        assertNull(OpenLinkParser.seasonToSelect(listOf(1, 2, 3), 99))
        assertNull(OpenLinkParser.seasonToSelect(listOf(1, 2, 3), null))
    }
}
