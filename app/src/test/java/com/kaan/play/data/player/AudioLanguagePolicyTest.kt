package com.kaan.play.data.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioLanguagePolicyTest {

    /** Desteklenen parçalara sırayla dizin verir (oynatıcıdaki gibi); desteklenmeyenin dizini -1. */
    private fun tracks(vararg spec: Triple<String?, Boolean, Boolean>): List<AudioTrackInfo> {
        var next = 0
        return spec.map { (lang, supported, selected) ->
            AudioTrackInfo(
                index = if (supported) next++ else -1,
                language = lang,
                label = null,
                isSelected = selected,
                isSupported = supported,
            )
        }
    }

    private fun t(lang: String?, selected: Boolean = false, supported: Boolean = true) = Triple(lang, supported, selected)

    @Test
    fun `a - Hintce varsayilan ve Ingilizce varsa Ingilizce secilir`() {
        val list = tracks(t("hi", selected = true), t("ta"), t("en"))
        assertEquals(2, AudioLanguagePolicy.choose(list, preferDub = true))
        assertEquals(2, AudioLanguagePolicy.choose(list, preferDub = false))
    }

    @Test
    fun `b - Turkce varsa ve dublaj onceligi aciksa Turkce secilir`() {
        val list = tracks(t("hi", selected = true), t("en"), t("tr"))
        assertEquals(2, AudioLanguagePolicy.choose(list, preferDub = true))
    }

    @Test
    fun `c - dublaj onceligi kapaliysa Turkce olsa da Ingilizce secilir`() {
        val list = tracks(t("hi", selected = true), t("en"), t("tr"))
        assertEquals(1, AudioLanguagePolicy.choose(list, preferDub = false))
    }

    @Test
    fun `d - yalnizca Hintce ve Tamilce varsa dokunulmaz`() {
        val list = tracks(t("hi", selected = true), t("ta"))
        assertNull(AudioLanguagePolicy.choose(list, preferDub = true))
    }

    @Test
    fun `e - Ingilizce desteksizse Hintce kalir`() {
        val list = tracks(t("hi", selected = true), t("en", supported = false))
        assertNull(AudioLanguagePolicy.choose(list, preferDub = true))
    }

    @Test
    fun `f - hicbir parcada dil bilgisi yoksa dokunulmaz`() {
        val list = tracks(t(null, selected = true), t("und"), t(null))
        assertNull(AudioLanguagePolicy.choose(list, preferDub = true))
    }

    @Test
    fun `g - eng ve English Ingilizce sayilir`() {
        assertEquals(1, AudioLanguagePolicy.choose(tracks(t("hi", selected = true), t("eng")), preferDub = true))
        assertEquals(1, AudioLanguagePolicy.choose(tracks(t("hi", selected = true), t("English")), preferDub = true))
    }

    @Test
    fun `h - dublajli kaynakta etiketsiz secili parca kalir`() {
        val list = tracks(t("und", selected = true), t("en"))
        assertNull(AudioLanguagePolicy.choose(list, preferDub = true, streamDubbed = true))
    }

    @Test
    fun `i - dublajli kaynakta Ingilizce seciliyse etiketsiz parcaya gecilir`() {
        val list = tracks(t("en", selected = true), t("und"))
        assertEquals(1, AudioLanguagePolicy.choose(list, preferDub = true, streamDubbed = true))
    }

    @Test
    fun `j - dublajli kaynakta etiketli Turkce varsa Turkce secilir`() {
        val list = tracks(t("hi", selected = true), t("en"), t("tr"))
        assertEquals(2, AudioLanguagePolicy.choose(list, preferDub = true, streamDubbed = true))
    }

    @Test
    fun `k - dublajli kaynakta etiketsiz parca yoksa dokunulmaz`() {
        val list = tracks(t("hi", selected = true), t("en"))
        assertNull(AudioLanguagePolicy.choose(list, preferDub = true, streamDubbed = true))
    }

    // 1.4.2 dublaj ilkesi: eski beklenti "dublajsız kaynakta etiketsiz parça yerine İngilizce seçilir" idi; bu, çalan Türkçe
    // dublajı yalnızca etiket eksik diye İngilizceye çeviriyordu (Power S01E02 bildirimi). Artık etiketsiz + "eng" → dokunulmaz.
    @Test
    fun `l - dublajsiz kaynakta etiketsiz secili parca ve eng varsa dokunulmaz`() {
        val list = tracks(t("und", selected = true), t("en"))
        assertNull(AudioLanguagePolicy.choose(list, preferDub = true, streamDubbed = false))
        val nullLang = tracks(t(null, selected = true), t("eng"))
        assertNull(AudioLanguagePolicy.choose(nullLang, preferDub = true, streamDubbed = false))
    }

    @Test
    fun `n - etiketsiz parca calarken liste sonradan eng ile buyurse de dokunulmaz ve parca sabitlenir`() {
        val first = tracks(t(null, selected = true))
        assertNull(AudioLanguagePolicy.choose(first, preferDub = true))
        assertEquals(0, AudioLanguagePolicy.pinIndex(first, preferDub = true))
        val later = tracks(t(null, selected = true), t("eng"))
        assertNull(AudioLanguagePolicy.choose(later, preferDub = true))
        assertEquals(0, AudioLanguagePolicy.pinIndex(later, preferDub = true))
    }

    @Test
    fun `o - liste sonradan etiketli Turkce ile gelirse Turkceye gecilir ve sabitleme kalkar`() {
        val later = tracks(t(null, selected = true), t("eng"), t("tur"))
        assertEquals(AudioChoice(2, AudioLanguagePolicy.REASON_TURKISH), AudioLanguagePolicy.chooseWithReason(later, preferDub = true))
        assertNull(AudioLanguagePolicy.pinIndex(later, preferDub = true))
    }

    @Test
    fun `p - eng varsayilan ve etiketli Turkce varsa Turkceye gecilir`() {
        val list = tracks(t("eng", selected = true), t("tr"))
        assertEquals(AudioChoice(1, AudioLanguagePolicy.REASON_TURKISH), AudioLanguagePolicy.chooseWithReason(list, preferDub = true))
    }

    @Test
    fun `q - eng calarken etiketsiz parca varsa dublajsiz kaynakta dokunulmaz`() {
        val list = tracks(t("eng", selected = true), t(null))
        assertNull(AudioLanguagePolicy.choose(list, preferDub = true, streamDubbed = false))
        assertNull(AudioLanguagePolicy.pinIndex(list, preferDub = true))
    }

    @Test
    fun `r - hicbir parca secili degilken etiketsiz parca Ingilizceden once gelir`() {
        val list = tracks(t("eng"), t(null))
        assertEquals(AudioChoice(1, AudioLanguagePolicy.REASON_UNLABELED_FIRST), AudioLanguagePolicy.chooseWithReason(list, preferDub = true))
    }

    @Test
    fun `s - dublaj onceligi kapaliyken sabitleme yapilmaz`() {
        assertNull(AudioLanguagePolicy.pinIndex(tracks(t(null, selected = true), t("eng")), preferDub = false))
    }

    @Test
    fun `u - kullanici sesi elle sectiyse hicbir otomatik kural dokunmaz`() {
        val list = tracks(t("eng", selected = true), t("tr"))
        assertEquals(1, AudioLanguagePolicy.choose(list, preferDub = true))
        assertNull(AudioLanguagePolicy.chooseWithReason(list, preferDub = true, userChose = true))
        assertNull(AudioLanguagePolicy.pinIndex(tracks(t(null, selected = true), t("eng")), preferDub = true, userChose = true))
    }

    @Test
    fun `t - nedenler gunluge yazilir`() {
        val list = tracks(t("hi", selected = true), t("en"))
        assertEquals(AudioChoice(1, AudioLanguagePolicy.REASON_ENGLISH), AudioLanguagePolicy.chooseWithReason(list, preferDub = true))
        val dub = tracks(t("en", selected = true), t("und"))
        assertEquals(
            AudioChoice(1, AudioLanguagePolicy.REASON_DUB_UNLABELED),
            AudioLanguagePolicy.chooseWithReason(dub, preferDub = true, streamDubbed = true),
        )
    }

    @Test
    fun `m - dublaj onceligi kapaliysa dublajli kaynakta da Ingilizce secilir`() {
        val list = tracks(t("und", selected = true), t("en"))
        assertEquals(1, AudioLanguagePolicy.choose(list, preferDub = false, streamDubbed = true))
    }

    @Test
    fun `hedef zaten seciliyse dokunulmaz`() {
        assertNull(AudioLanguagePolicy.choose(tracks(t("hi"), t("en", selected = true)), preferDub = true))
    }

    @Test
    fun `tercih edilen dil sirasi`() {
        // 1.4.2: dublaj önceliği açıkken oynatıcının ilk seçimine "en" verilmez (etiketsiz varsayılan Türkçe parça korunur).
        assertEquals(listOf("tr"), AudioLanguagePolicy.preferredLanguages(preferDub = true))
        assertEquals(listOf("en"), AudioLanguagePolicy.preferredLanguages(preferDub = false))
    }
}
