package com.kaan.play.data.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstFrameGuardRulesTest {

    @Test
    fun `pencere disinda gelen ilk kare kabul edilir`() {
        assertEquals(FirstFrameGuardRules.Decision.Accept, FirstFrameGuardRules.onFirstFrame(nowMs = 1_000L, notBeforeMs = 1_000L))
        assertEquals(FirstFrameGuardRules.Decision.Accept, FirstFrameGuardRules.onFirstFrame(nowMs = 2_000L, notBeforeMs = 0L))
    }

    @Test
    fun `pencere icinde gelen olay yok sayilir ve pencere bitince yeniden bakilir`() {
        // Kanıt (LDPlayer, 1.4.2): dublajlı kaynağın gerçek ilk karesi değişimden 203 ms sonra geldi, 300 ms'lik pencereye düştü.
        val d = FirstFrameGuardRules.onFirstFrame(nowMs = 10_203L, notBeforeMs = 10_300L)
        assertEquals(FirstFrameGuardRules.Decision.IgnoreAndRecheck(97L + FirstFrameGuardRules.RECHECK_SLACK_MS), d)
    }

    @Test
    fun `yeniden bakista ayni kaynak oynuyorsa kabul edilir, degistiyse ya da kare yoksa edilmez`() {
        assertTrue(FirstFrameGuardRules.recheck(stillStartingSameStream = true, renderingCurrentLoad = true))
        assertFalse(FirstFrameGuardRules.recheck(stillStartingSameStream = false, renderingCurrentLoad = true))
        assertFalse(FirstFrameGuardRules.recheck(stillStartingSameStream = true, renderingCurrentLoad = false))
    }
}
