package com.kaan.play.data.player

import com.kaan.play.data.stream.PlayableStream
import com.kaan.play.data.stream.StreamSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DubAudioRulesTest {

    private fun track(i: Int, lang: String?, label: String? = null, selected: Boolean = false, supported: Boolean = true) =
        AudioTrackInfo(index = if (supported) i else -1, language = lang, label = label, isSelected = selected, isSupported = supported)

    private fun stream(url: String, dubbed: Boolean) = PlayableStream(
        source = StreamSource(1L, "Test"),
        url = url,
        resolution = 1080,
        sizeBytes = null,
        headers = emptyMap(),
        subtitles = emptyList(),
        dubbed = dubbed,
    )

    @Test
    fun `etiketsiz parca varsa Turkce olmadigina kanit yoktur`() {
        assertFalse(DubAudioRules.hasNonTurkishEvidence(listOf(track(0, null, selected = true), track(1, "eng"))))
        assertFalse(DubAudioRules.hasNonTurkishEvidence(listOf(track(0, "und", selected = true), track(1, "und"))))
        assertFalse(DubAudioRules.hasNonTurkishEvidence(emptyList()))
    }

    @Test
    fun `tum parcalar baska dilde etiketliyse kanit vardir`() {
        assertTrue(DubAudioRules.hasNonTurkishEvidence(listOf(track(0, "eng", selected = true))))
        assertTrue(DubAudioRules.hasNonTurkishEvidence(listOf(track(0, "en"), track(1, "ja"))))
    }

    @Test
    fun `Turkce etiketli parca varsa kanit yoktur`() {
        assertFalse(DubAudioRules.hasNonTurkishEvidence(listOf(track(0, "eng"), track(1, "tur"))))
        assertFalse(DubAudioRules.hasNonTurkishEvidence(listOf(track(0, "eng"), track(1, null, label = "Türkçe Dublaj"))))
    }

    @Test
    fun `desteklenmeyen etiketsiz parca kanit sayilir mi - yalnizca desteklenenlere bakilir`() {
        val list = listOf(track(0, "eng", selected = true), track(1, null, supported = false))
        assertTrue(DubAudioRules.hasNonTurkishEvidence(list))
    }

    @Test
    fun `karisik kuyrukta dublajli once gelir ve grup ici sira korunur`() {
        val items = listOf(
            stream("q-sub", dubbed = false),
            stream("q-dub", dubbed = true),
            stream("r-sub", dubbed = false),
            stream("r-dub", dubbed = true),
        )
        val ordered = DubAudioRules.dubFirst(items, preferDub = true) { it.dubbed }.map { it.url }
        assertEquals(listOf("q-dub", "r-dub", "q-sub", "r-sub"), ordered)
        val off = DubAudioRules.dubFirst(items, preferDub = false) { it.dubbed }.map { it.url }
        assertEquals(listOf("q-sub", "q-dub", "r-sub", "r-dub"), off)
    }

    @Test
    fun `etiket nedeniyle birakilan dublajli kaynak oneride aday kalir`() {
        assertTrue(
            DubAudioRules.isDubSuggestionCandidate(
                url = "dub",
                dubbed = true,
                tooHeavy = false,
                blacklisted = false,
                playingUrl = "sub",
                attempted = setOf("dub", "sub"),
                labelOnly = setOf("dub"),
                hardFailed = emptySet(),
            ),
        )
    }

    @Test
    fun `gercek hata veren ya da denenmis dublajli kaynak aday olmaz`() {
        fun cand(attempted: Set<String>, labelOnly: Set<String>, hard: Set<String>) = DubAudioRules.isDubSuggestionCandidate(
            "dub", dubbed = true, tooHeavy = false, blacklisted = false, playingUrl = "sub",
            attempted = attempted, labelOnly = labelOnly, hardFailed = hard,
        )
        assertFalse(cand(attempted = setOf("dub"), labelOnly = emptySet(), hard = emptySet()))
        assertFalse(cand(attempted = setOf("dub"), labelOnly = setOf("dub"), hard = setOf("dub")))
        assertTrue(cand(attempted = emptySet(), labelOnly = emptySet(), hard = emptySet()))
    }

    @Test
    fun `dublajsiz agir kara listede ya da calan kaynak aday olmaz`() {
        fun cand(dubbed: Boolean = true, heavy: Boolean = false, black: Boolean = false, playing: String = "sub") =
            DubAudioRules.isDubSuggestionCandidate("dub", dubbed, heavy, black, playing, emptySet(), emptySet(), emptySet())
        assertFalse(cand(dubbed = false))
        assertFalse(cand(heavy = true))
        assertFalse(cand(black = true))
        assertFalse(cand(playing = "dub"))
    }

    @Test
    fun `gunluk satiri adres icermez`() {
        assertEquals("und/-", DubAudioRules.describeTrack(track(0, null)))
        assertEquals("eng/English", DubAudioRules.describeTrack(track(1, "eng", label = "English")))
        assertEquals("yok", DubAudioRules.describeTrack(null))
        assertEquals("dublajlı/Test Dublaj", DubAudioRules.describeSource(true, "Test Dublaj"))
        assertEquals(
            "ses kararı: neden=turkce-etiketli, eski=eng/English, yeni=tur/-",
            DubAudioRules.decisionLine("turkce-etiketli", "eng/English", "tur/-"),
        )
    }
}
