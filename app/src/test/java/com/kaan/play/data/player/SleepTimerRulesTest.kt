package com.kaan.play.data.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerRulesTest {

    @Test
    fun `süreli seçenek dakikayla başlar, kapalı seçenek etkin değildir`() {
        assertEquals(15 * 60_000L, SleepTimerRules.start(SleepTimerOption.Minutes15).remainingMs)
        assertEquals(30 * 60_000L, SleepTimerRules.start(SleepTimerOption.Minutes30).remainingMs)
        assertEquals(60 * 60_000L, SleepTimerRules.start(SleepTimerOption.Minutes60).remainingMs)
        assertFalse(SleepTimerRules.start(SleepTimerOption.Off).active)
        assertNull(SleepTimerRules.start(SleepTimerOption.EndOfItem).remainingMs)
        assertEquals(30_000L, SleepTimerRules.startSeconds(30).remainingMs)
    }

    @Test
    fun `geri sayım yalnızca oynarken işler`() {
        var s = SleepTimerRules.start(SleepTimerOption.Minutes15)
        s = SleepTimerRules.tick(s, 500, playing = true)
        assertEquals(15 * 60_000L - 500, s.remainingMs)
        s = SleepTimerRules.tick(s, 500, playing = false)
        assertEquals(15 * 60_000L - 500, s.remainingMs)
    }

    @Test
    fun `tek tick en çok iki saniye sayar ve sıfırın altına inmez`() {
        var s = SleepTimerRules.startSeconds(3)
        s = SleepTimerRules.tick(s, 60_000, playing = true)
        assertEquals(1_000L, s.remainingMs)
        s = SleepTimerRules.tick(s, 1_500, playing = true)
        assertEquals(0L, s.remainingMs)
        assertTrue(SleepTimerRules.isExpired(s))
    }

    @Test
    fun `son 10 saniyede ses doğrusal kısılır`() {
        assertEquals(1f, SleepTimerRules.volumeFactor(null), 0f)
        assertEquals(1f, SleepTimerRules.volumeFactor(60_000), 0f)
        assertEquals(1f, SleepTimerRules.volumeFactor(10_000), 0f)
        assertEquals(0.5f, SleepTimerRules.volumeFactor(5_000), 0.001f)
        assertEquals(0f, SleepTimerRules.volumeFactor(0), 0f)
    }

    @Test
    fun `sonunda seçeneğinde kalan süre videonun kalanıdır ve otomatik geçişi engeller`() {
        val s = SleepTimerRules.start(SleepTimerOption.EndOfItem)
        assertEquals(40_000L, SleepTimerRules.remainingMs(s, positionMs = 2_560_000, durationMs = 2_600_000))
        assertNull(SleepTimerRules.remainingMs(s, positionMs = 10_000, durationMs = 0))
        assertTrue(SleepTimerRules.blocksAutoNext(s))
        assertFalse(SleepTimerRules.isExpired(SleepTimerRules.tick(s, 2_000, playing = true)))
        assertFalse(SleepTimerRules.blocksAutoNext(SleepTimerRules.start(SleepTimerOption.Minutes30)))
        assertFalse(SleepTimerRules.blocksAutoNext(SleepTimerRules.State()))
    }

    @Test
    fun `rozet dakikası yukarı yuvarlanır, en az 1`() {
        assertEquals(28, SleepTimerRules.badgeMinutes(28 * 60_000L))
        assertEquals(29, SleepTimerRules.badgeMinutes(28 * 60_000L + 1))
        assertEquals(1, SleepTimerRules.badgeMinutes(0))
        assertNull(SleepTimerRules.badgeMinutes(null))
    }

    @Test
    fun `canlı yayında sonunda seçeneği yok`() {
        assertFalse(SleepTimerOption.EndOfItem in SleepTimerRules.options(isLive = true))
        assertTrue(SleepTimerOption.EndOfItem in SleepTimerRules.options(isLive = false))
        assertEquals(SleepTimerOption.Off, SleepTimerRules.options(isLive = false).first())
    }
}
