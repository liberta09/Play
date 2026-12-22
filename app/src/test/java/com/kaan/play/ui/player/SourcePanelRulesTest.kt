package com.kaan.play.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kaynak paneli: panel açıkken çalan kaynak (otomatik dublaj geçişiyle) değişirse, kullanıcı hiçbir satıra dokunmadan Uygula'ya
 * basınca eski kaynağa dönülmez (Power S01E02, DiziYou dublaj → 3 sn sonra Ace altyazılı; 1.4.2 gerçek kaynak kanıtı).
 */
class SourcePanelRulesTest {

    private val altyazili = "https://a.example/ace.m3u8"
    private val dublajli = "https://b.example/tr.m3u8"

    @Test
    fun untouchedPanelFollowsPlayingSource() {
        // Açılışta altyazılı çalıyordu, panel açıkken dublajlıya geçildi: işaretli görünen artık dublajlı.
        assertEquals(altyazili, SourcePanelRules.shown(null, altyazili))
        assertEquals(dublajli, SourcePanelRules.shown(null, dublajli))
    }

    @Test
    fun applyWithoutTouchingSourceKeepsAutoSwitchedDub() {
        // Kanıtlanan hata: Uygula, açılıştaki altyazılıyı geri getiriyordu. Kullanıcı dokunmadıysa kaynak değişmez.
        assertFalse(SourcePanelRules.shouldSwitch(userPickUrl = null, currentUrl = dublajli))
        assertFalse(SourcePanelRules.shouldSwitch(userPickUrl = null, currentUrl = null))
    }

    @Test
    fun userPickedOtherSourceIsApplied() {
        assertEquals(altyazili, SourcePanelRules.shown(altyazili, dublajli))
        assertTrue(SourcePanelRules.shouldSwitch(userPickUrl = altyazili, currentUrl = dublajli))
        // Hiçbir şey çalmıyorken (başarısız) elle seçim uygulanır.
        assertTrue(SourcePanelRules.shouldSwitch(userPickUrl = dublajli, currentUrl = null))
    }

    @Test
    fun userPickedPlayingSourceDoesNothing() {
        assertFalse(SourcePanelRules.shouldSwitch(userPickUrl = dublajli, currentUrl = dublajli))
    }

    @Test
    fun nothingPlayingAndUntouchedShowsNothing() {
        assertNull(SourcePanelRules.shown<String>(null, null))
    }
}
