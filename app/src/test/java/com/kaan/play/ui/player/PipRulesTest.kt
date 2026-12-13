package com.kaan.play.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Resim içinde resim: yalnızca dokunmatik cihazda, anahtar açıkken ve oynarken; oran 1:2.39 – 2.39:1. */
class PipRulesTest {

    @Test
    fun supportedOnlyOnTouchDevicesWithPipFeature() {
        assertTrue(PipRules.isSupported(sdkInt = 34, hasPipFeature = true, hasTouchscreen = true, isTelevision = false))
        // TV / leanback: hiçbir şey değişmez.
        assertFalse(PipRules.isSupported(sdkInt = 34, hasPipFeature = true, hasTouchscreen = true, isTelevision = true))
        assertFalse(PipRules.isSupported(sdkInt = 34, hasPipFeature = true, hasTouchscreen = false, isTelevision = false))
        assertFalse(PipRules.isSupported(sdkInt = 34, hasPipFeature = false, hasTouchscreen = true, isTelevision = false))
        assertFalse(PipRules.isSupported(sdkInt = 25, hasPipFeature = true, hasTouchscreen = true, isTelevision = false))
    }

    private fun canEnter(
        supported: Boolean = true,
        enabled: Boolean = true,
        playing: Boolean = true,
        hasError: Boolean = false,
        sourceBusy: Boolean = false,
        locked: Boolean = false,
        sleepStopped: Boolean = false,
        leaving: Boolean = false,
    ) = PipRules.canEnter(supported, enabled, playing, hasError, sourceBusy, locked, sleepStopped, leaving)

    @Test
    fun entersOnlyWhilePlaying_andNotInBlockedStates() {
        assertTrue(canEnter())
        assertFalse(canEnter(enabled = false)) // anahtar kapalı: eskisi gibi duraklar
        assertFalse(canEnter(supported = false))
        assertFalse(canEnter(playing = false)) // duraklatılmış
        assertFalse(canEnter(hasError = true)) // hata ekranı
        assertFalse(canEnter(sourceBusy = true)) // kaynak aranıyor / bulunamadı
        assertFalse(canEnter(locked = true)) // kilit açık
        assertFalse(canEnter(sleepStopped = true)) // uyku zamanlayıcısı durdurdu
        assertFalse(canEnter(leaving = true)) // kapanıyor / sonraki bölüme geçiyor
    }

    @Test
    fun screenOffPausesOnlyInPip() {
        assertTrue(PipRules.pauseOnScreenOff(inPip = true, screenOn = false))
        assertFalse(PipRules.pauseOnScreenOff(inPip = true, screenOn = true)) // PiP'te onStop ama ekran açık: oynamaya devam
        assertFalse(PipRules.pauseOnScreenOff(inPip = false, screenOn = false)) // tam ekranda onStop zaten duraklatır
    }

    @Test
    fun aspectRatioFollowsVideo_andIsClampedToSystemLimits() {
        assertEquals(16 to 9, PipRules.aspectRatio(1920, 1080))
        assertEquals(4 to 3, PipRules.aspectRatio(640, 480))
        // Anamorfik: piksel oranı uygulanır (720x576, 64:45 → 16:9 civarı).
        val (n, d) = PipRules.aspectRatio(720, 576, 1.4222f)
        assertEquals(16.0 / 9.0, n.toDouble() / d, 0.01)
        // Çok geniş (2.76:1) → 2.39:1; çok dar dikey → 1:2.39.
        assertEquals(239 to 100, PipRules.aspectRatio(3840, 1392))
        assertEquals(100 to 239, PipRules.aspectRatio(400, 1200))
        // Dikey 9:16 sınır içinde.
        assertEquals(9 to 16, PipRules.aspectRatio(1080, 1920))
        // Boyut bilinmiyor → 16:9.
        assertEquals(16 to 9, PipRules.aspectRatio(0, 0))
    }
}
