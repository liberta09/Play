package com.kaan.play.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgeRatingBadgeRulesTest {

    @Test
    fun `ilk karede bir kez gösterilir ve 4,5 sn sonra kapanır`() {
        val rules = AgeRatingBadgeRules()
        rules.onState(firstFrameRendered = false, hasLabel = true, nowMs = 0)
        assertFalse(rules.isVisible(0))
        rules.onState(firstFrameRendered = true, hasLabel = true, nowMs = 1_000)
        assertTrue(rules.isVisible(1_000))
        assertTrue(rules.isVisible(5_499))
        assertFalse(rules.isVisible(5_500))
        assertEquals(0L, rules.remainingMs(5_500))
    }

    @Test
    fun `gösterim penceresinde kaynak değişirse hemen gizlenir ve 4,5 sn sonra da kapalı kalır`() {
        val rules = AgeRatingBadgeRules()
        rules.onState(firstFrameRendered = true, hasLabel = true, nowMs = 0)
        assertTrue(rules.isVisible(1_000))
        // Kaynak değişimi: ilk görüntü bayrağı düşer (süre kontrolü, dublaja geçiş, takılma yedeği …).
        rules.onState(firstFrameRendered = false, hasLabel = true, nowMs = 2_000)
        assertFalse(rules.isVisible(2_000))
        assertEquals(0L, rules.remainingMs(2_000))
        // Yeni kaynağın ilk görüntüsü: etiket bir daha gösterilmez.
        rules.onState(firstFrameRendered = true, hasLabel = true, nowMs = 3_000)
        assertFalse(rules.isVisible(3_000))
        assertFalse(rules.isVisible(4_500))
        assertFalse(rules.isVisible(30_000))
    }

    @Test
    fun `süre dolduktan sonra yeni kaynakta ikinci kez gösterilmez`() {
        val rules = AgeRatingBadgeRules()
        rules.onState(firstFrameRendered = true, hasLabel = true, nowMs = 0)
        assertFalse(rules.isVisible(4_500))
        rules.onState(firstFrameRendered = false, hasLabel = true, nowMs = 10_000)
        rules.onState(firstFrameRendered = true, hasLabel = true, nowMs = 12_000)
        assertFalse(rules.isVisible(12_000))
        assertFalse(rules.isVisible(13_000))
    }

    @Test
    fun `etiket geç gelirse geldiği anda bir kez gösterilir`() {
        val rules = AgeRatingBadgeRules()
        rules.onState(firstFrameRendered = true, hasLabel = false, nowMs = 0)
        assertFalse(rules.isVisible(0))
        // TMDB yanıtı 8 sn sonra geldi.
        rules.onState(firstFrameRendered = true, hasLabel = true, nowMs = 8_000)
        assertTrue(rules.isVisible(8_000))
        assertEquals(4_500L, rules.remainingMs(8_000))
        assertFalse(rules.isVisible(12_500))
        rules.onState(firstFrameRendered = true, hasLabel = true, nowMs = 20_000)
        assertFalse(rules.isVisible(20_000))
    }

    @Test
    fun `etiket yoksa hiç gösterilmez`() {
        val rules = AgeRatingBadgeRules()
        rules.onState(firstFrameRendered = true, hasLabel = false, nowMs = 0)
        rules.onState(firstFrameRendered = false, hasLabel = false, nowMs = 1_000)
        rules.onState(firstFrameRendered = true, hasLabel = false, nowMs = 2_000)
        assertFalse(rules.isVisible(2_000))
        assertEquals(0L, rules.remainingMs(2_000))
    }
}
