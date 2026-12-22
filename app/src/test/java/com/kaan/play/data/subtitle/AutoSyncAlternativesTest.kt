@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.kaan.play.data.subtitle

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoSyncAlternativesTest {

    private fun ext(url: String, language: String?, kind: SubtitleKind = SubtitleKind.Source) =
        SubtitleItem.External(SubtitleTrack(url, language, "x", kind))

    private fun decision(verdict: AutoSyncDecision.Verdict, offset: Long = 0) = AutoSyncDecision(
        verdict = verdict,
        sync = if (verdict == AutoSyncDecision.Verdict.Apply) SubtitleSync(offset) else null,
        score = 0.5, zScore = 6.5, ratio = 2.0, bins = 1800, cues = 20, partZ = 4.0,
    )

    private fun applied(z: Double, partZ: Double, ratio: Double, rate: Double = 1.0) = AutoSyncDecision(
        verdict = AutoSyncDecision.Verdict.Apply, sync = SubtitleSync(1_000, rate),
        score = 0.3, zScore = z, ratio = ratio, bins = 1800, cues = 20, partZ = partZ,
    )

    private val cue = listOf(SubtitleCue(0, 1_000, "a"))

    @Test
    fun onlySameLanguageExternalOtherThanSelected() {
        val selected = ext("https://a/1.srt", "tr")
        val items = listOf(
            SubtitleItem.Embedded(0, "tr"),
            selected,
            ext("https://a/2.srt", "en"),
            ext("https://a/3.srt", "tr", SubtitleKind.Online),
            ext("https://a/4.srt", null),
            ext("https://a/5.srt", "tr", SubtitleKind.Local),
        )
        val got = AutoSyncAlternatives.candidates(items, selected)
        assertEquals(listOf("https://a/3.srt", "https://a/5.srt"), got.map { it.track.url })
    }

    @Test
    fun embeddedNeverACandidate() {
        val selected = ext("https://a/1.srt", "tr")
        val got = AutoSyncAlternatives.candidates(listOf(SubtitleItem.Embedded(0, "tr"), SubtitleItem.Embedded(1, "tr"), selected), selected)
        assertTrue(got.isEmpty())
    }

    @Test
    fun selectedAndSameAddressExcluded() {
        val selected = ext("https://a/1.srt", "tr")
        val sameUrlOtherOrigin = SubtitleItem.External(SubtitleTrack("https://a/1.srt", "tr", "başka", SubtitleKind.Online))
        val got = AutoSyncAlternatives.candidates(listOf(selected, sameUrlOtherOrigin, ext("https://a/2.srt", "tr")), selected)
        assertEquals(listOf("https://a/2.srt"), got.map { it.track.url })
    }

    @Test
    fun atMostFiveInMenuOrderAndFailedSkipped() {
        val selected = ext("https://a/0.srt", "tr")
        val items = listOf(selected) + (1..8).map { ext("https://a/$it.srt", "tr") }
        val got = AutoSyncAlternatives.candidates(items, selected, excludedUrls = setOf("https://a/2.srt"))
        assertEquals(AutoSyncAlternatives.MAX_CANDIDATES, got.size)
        assertEquals(listOf(1, 3, 4, 5, 6).map { "https://a/$it.srt" }, got.map { it.track.url })
    }

    @Test
    fun unknownLanguageHasNoCandidates() {
        val selected = ext("https://a/1.srt", null)
        assertTrue(AutoSyncAlternatives.candidates(listOf(selected, ext("https://a/2.srt", null)), selected).isEmpty())
    }

    @Test
    fun firstApplyIsChosenNoneIsNull() {
        val r = listOf(
            "a" to decision(AutoSyncDecision.Verdict.Reject),
            "b" to decision(AutoSyncDecision.Verdict.Apply, 1_000),
            "c" to decision(AutoSyncDecision.Verdict.Apply, 2_000),
        )
        assertEquals("b", AutoSyncAlternatives.firstApplied(r)?.first)
        assertNull(AutoSyncAlternatives.firstApplied(listOf("a" to decision(AutoSyncDecision.Verdict.Reject))))
        assertNull(AutoSyncAlternatives.firstApplied(emptyList<Pair<String, AutoSyncDecision>>()))
    }

    @Test
    fun searchStopsAtFirstApplySkipsUndownloadable() = runTest {
        val c = (1..4).map { ext("https://a/$it.srt", "tr") }
        val loaded = mutableListOf<String>()
        val attempts = mutableListOf<AutoSyncAlternatives.Attempt>()
        val found = AutoSyncAlternatives.search(
            candidates = c,
            load = { loaded += it.track.url; if (it.track.url.endsWith("1.srt")) null else cue },
            analyze = { decision(if (loaded.size == 3) AutoSyncDecision.Verdict.Apply else AutoSyncDecision.Verdict.Reject, 4_000) },
            onAttempt = { attempts += it },
        )
        assertEquals("https://a/3.srt", found?.item?.track?.url)
        assertEquals(SubtitleSync(4_000), found?.decision?.sync)
        assertEquals(3, loaded.size) // 4. aday hiç indirilmedi
        assertTrue(attempts[0] is AutoSyncAlternatives.Attempt.Skipped)
        assertEquals(listOf(1, 2, 3), attempts.map { it.order })
    }

    @Test
    fun searchReturnsNullWhenNoneConfident() = runTest {
        val found = AutoSyncAlternatives.search(
            candidates = (1..3).map { ext("https://a/$it.srt", "tr") },
            load = { cue },
            analyze = { decision(AutoSyncDecision.Verdict.Reject) },
        )
        assertNull(found)
    }

    @Test
    fun budgetOfEightSecondsStopsTheSearch() = runTest {
        val loaded = mutableListOf<String>()
        val found = AutoSyncAlternatives.search(
            candidates = (1..5).map { ext("https://a/$it.srt", "tr") },
            load = { loaded += it.track.url; delay(3_000); cue },
            analyze = { decision(if (loaded.size == 3) AutoSyncDecision.Verdict.Apply else AutoSyncDecision.Verdict.Reject) },
        )
        // 3. aday 9. saniyede biterdi: süre (8 sn) dolduğu için hiçbiri seçilmez.
        assertNull(found)
        assertEquals(3, loaded.size)
        assertEquals(AutoSyncAlternatives.BUDGET_MS, currentTime)
    }

    @Test
    fun candidateNeedsStricterThresholds() {
        // Sınırlar dahil: z 6,0, alt-z 3,5, oran 1,5.
        assertTrue(AutoSyncAlternatives.acceptsCandidate(applied(6.0, 3.5, 1.5)))
        assertTrue(AutoSyncAlternatives.acceptsCandidate(applied(8.0, 4.5, 2.2, rate = 25 / (24000.0 / 1001.0))))
        // Ana eşikleri geçen ama aday eşiklerini geçmeyen (gerçek veride yanlış uygulanan örnekler).
        assertFalse(AutoSyncAlternatives.acceptsCandidate(applied(6.2, 4.3, 1.49))) // ses=dub-2 altyazı=joker-1 benzeri, oran düşük
        assertFalse(AutoSyncAlternatives.acceptsCandidate(applied(4.6, 3.1, 1.10)))
        assertFalse(AutoSyncAlternatives.acceptsCandidate(applied(4.9, 2.9, 1.37)))
        assertFalse(AutoSyncAlternatives.acceptsCandidate(applied(5.0, 3.5, 1.24)))
        assertFalse(AutoSyncAlternatives.acceptsCandidate(applied(5.99, 4.0, 2.0)))
        assertFalse(AutoSyncAlternatives.acceptsCandidate(applied(7.0, 3.49, 2.0)))
    }

    @Test
    fun candidateRejectedWhenDecisionNotApply() {
        // Hız teyidi geçmediyse karar Reject'tir (rateUnconfirmed): eşikler yüksek olsa da seçilmez.
        val unconfirmed = applied(8.0, 5.0, 2.5, rate = 25.0 / 24).copy(verdict = AutoSyncDecision.Verdict.Reject, rateUnconfirmed = true)
        assertFalse(AutoSyncAlternatives.acceptsCandidate(unconfirmed))
        assertFalse(AutoSyncAlternatives.acceptsCandidate(applied(8.0, 5.0, 2.5).copy(sync = null)))
    }

    @Test
    fun searchSkipsAppliedCandidateBelowStricterThresholds() = runTest {
        val c = (1..3).map { ext("https://a/$it.srt", "tr") }
        var n = 0
        val found = AutoSyncAlternatives.search(
            candidates = c,
            load = { cue },
            analyze = { n++; if (n == 1) applied(4.9, 2.9, 1.37) else applied(6.4, 3.8, 1.7) },
        )
        assertEquals("https://a/2.srt", found?.item?.track?.url)
    }
}
