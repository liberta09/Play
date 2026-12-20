package com.kaan.play.ui.player

import com.kaan.play.ui.player.DiscoveryWindowRules.Decision
import org.junit.Assert.assertEquals
import org.junit.Test

class DiscoveryWindowRulesTest {

    @Test
    fun dubPlayingStopsAfterTodaysGrace() {
        // Dublaj zaten çalıyor: bugünkü 10 sn'lik pencere.
        assertEquals(Decision.KeepOpen(1_000L), DiscoveryWindowRules.decide(true, true, dubPlaying = true, sincePlaybackStartMs = 5_000))
        assertEquals(Decision.Stop, DiscoveryWindowRules.decide(true, true, dubPlaying = true, sincePlaybackStartMs = 10_000))
    }

    @Test
    fun dubStartsPlayingLateStopsImmediately() {
        // Geç gelen dublaja 20. sn'de geçildi: pencere 10 sn'ye iner, süre geçtiği için arama hemen kapanır.
        assertEquals(Decision.Stop, DiscoveryWindowRules.decide(true, true, dubPlaying = true, sincePlaybackStartMs = 20_000))
    }

    @Test
    fun subtitledPlayingWithTimeLeftKeepsOpen() {
        assertEquals(Decision.KeepOpen(1_000L), DiscoveryWindowRules.decide(true, true, dubPlaying = false, sincePlaybackStartMs = 12_000))
        assertEquals(Decision.KeepOpen(1_000L), DiscoveryWindowRules.decide(true, true, dubPlaying = false, sincePlaybackStartMs = 0))
        assertEquals(Decision.KeepOpen(500L), DiscoveryWindowRules.decide(true, true, dubPlaying = false, sincePlaybackStartMs = 29_500))
    }

    @Test
    fun thirtySecondsElapsedStops() {
        assertEquals(Decision.Stop, DiscoveryWindowRules.decide(true, true, dubPlaying = false, sincePlaybackStartMs = 30_000))
        assertEquals(Decision.Stop, DiscoveryWindowRules.decide(true, true, dubPlaying = false, sincePlaybackStartMs = 90_000))
    }

    @Test
    fun preferDubOffKeepsTodaysBehaviour() {
        assertEquals(10_000L, DiscoveryWindowRules.windowMs(preferDub = false, autoDubSwitch = true, dubPlaying = false))
        assertEquals(Decision.KeepOpen(1_000L), DiscoveryWindowRules.decide(false, true, dubPlaying = false, sincePlaybackStartMs = 8_000))
        assertEquals(Decision.Stop, DiscoveryWindowRules.decide(false, true, dubPlaying = false, sincePlaybackStartMs = 10_000))
    }

    @Test
    fun autoSwitchImpossibleKeepsTodaysBehaviour() {
        // Otomatik geçiş kapalı (ya da elle kaynak/ses seçildi): beklemenin anlamı yok, yük artmasın.
        assertEquals(10_000L, DiscoveryWindowRules.windowMs(preferDub = true, autoDubSwitch = false, dubPlaying = false))
        assertEquals(Decision.Stop, DiscoveryWindowRules.decide(true, false, dubPlaying = false, sincePlaybackStartMs = 10_000))
    }

    @Test
    fun windowValues() {
        assertEquals(30_000L, DiscoveryWindowRules.windowMs(preferDub = true, autoDubSwitch = true, dubPlaying = false))
        assertEquals(10_000L, DiscoveryWindowRules.windowMs(preferDub = true, autoDubSwitch = true, dubPlaying = true))
    }
}
