package com.kaan.play.ui.components

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplashRulesTest {
    private fun show(
        action: String? = "android.intent.action.MAIN",
        categories: Set<String>? = setOf("android.intent.category.LAUNCHER"),
        hasData: Boolean = false,
        optedOut: Boolean = false,
        fromRecents: Boolean = false,
        restored: Boolean = false,
        firstInProcess: Boolean = true,
        enabled: () -> Boolean = { true },
    ) = SplashRules.shouldShow(action, categories, hasData, optedOut, fromRecents, restored, firstInProcess, enabled)

    @Test
    fun `ayar kapaliyken soguk acilista gorunmez`() {
        assertFalse(show(enabled = { false }))
        // Ayar yalnızca animasyon gerçekten gösterilecekse okunur.
        assertFalse(show(firstInProcess = false, enabled = { error("okunmamalı") }))
    }

    @Test
    fun `simgeden soguk acilista gorunur`() {
        assertTrue(show())
        assertTrue(show(categories = setOf("android.intent.category.LEANBACK_LAUNCHER")))
    }

    @Test
    fun `baglanti ve bildirimde gorunmez`() {
        assertFalse(show(action = "android.intent.action.VIEW", categories = setOf("android.intent.category.BROWSABLE"), hasData = true))
        assertFalse(show(action = "com.kaan.play.OPEN_SERIES", categories = null))
        assertFalse(show(action = null, categories = null))
        assertFalse(show(categories = emptySet()))
        assertFalse(show(hasData = true))
    }

    @Test
    fun `sicak acilis, son uygulamalar, yeniden olusturma ve kendi yeniden baslatmasinda gorunmez`() {
        assertFalse(show(firstInProcess = false))
        assertFalse(show(fromRecents = true))
        assertFalse(show(restored = true))
        assertFalse(show(optedOut = true))
    }

    @Test
    fun `ilk kare dort saniyede gelmezse kapanir`() {
        assertNull(SplashRules.timeoutReason(now = 4_999, startedAt = 1_000, firstFrameAt = null, lastProgressAt = 1_000))
        assertEquals("ilk kare gelmedi", SplashRules.timeoutReason(5_000, 1_000, null, 1_000))
    }

    @Test
    fun `ilk kare gec gelse de video sonuna kadar oynar`() {
        // İlk kare 3,9 sn'de; 7,6 sn'de hâlâ ilerliyor.
        assertNull(SplashRules.timeoutReason(now = 7_600, startedAt = 0, firstFrameAt = 3_900, lastProgressAt = 7_550))
    }

    @Test
    fun `oynarken takilirsa kapanir`() {
        assertNull(SplashRules.timeoutReason(2_999, 0, 500, 2_000))
        assertEquals("takıldı", SplashRules.timeoutReason(3_000, 0, 500, 2_000))
        // İlk kareden önce ilerlemeyen konum takılma sayılmaz.
        assertNull(SplashRules.timeoutReason(3_100, 0, 3_000, 100))
    }

    @Test
    fun `bitis hic bildirilmezse sure siniri kapatir`() {
        assertEquals("süre sınırı", SplashRules.timeoutReason(6_500, 0, 500, 6_490))
    }

    @Test
    fun `tamam ve geri atlar, yon tuslari sizmaz, ses tuslari gecer`() {
        listOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BACK).forEach {
            assertEquals(SplashRules.KeyAction.Skip, SplashRules.keyAction(it))
        }
        assertEquals(SplashRules.KeyAction.Swallow, SplashRules.keyAction(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(SplashRules.KeyAction.Pass, SplashRules.keyAction(KeyEvent.KEYCODE_VOLUME_UP))
    }
}
