package com.kaan.play.data.subtitle

import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleTextCaseTest {

    @Test
    fun turkishRules() {
        assertEquals("İSTANBUL'A GİDİYORUM", SubtitleTextCase.upper("istanbul'a gidiyorum"))
        assertEquals("ILIK", SubtitleTextCase.upper("ılık"))
        assertEquals("ŞEKER ÇAĞ ÖĞÜN Ü", SubtitleTextCase.upper("şeker çağ öğün ü"))
    }

    @Test
    fun lengthIsPreservedSoSpansStayInPlace() {
        val s = "straße <i>ok</i>\n- iki\n- üç"
        val u = SubtitleTextCase.upper(s)
        assertEquals(s.length, u.length)
        assertEquals("STRAßE <İ>OK</İ>\n- İKİ\n- ÜÇ", u) // ß tek karaktere çevrilemez, olduğu gibi kalır
    }

    @Test
    fun emptyDigitsAndEmojiAreUntouched() {
        assertEquals("", SubtitleTextCase.upper(""))
        assertEquals("12:30 ♪ 😀", SubtitleTextCase.upper("12:30 ♪ 😀"))
    }
}
