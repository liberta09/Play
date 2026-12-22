package com.kaan.play.data.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoSyncDumpTest {

    @Test
    fun containsOnlyNumbersNoTextOrAddress() {
        val cues = listOf(
            SubtitleCue(1000, 2500, "Gizli metin https://example.com/a.srt"),
            SubtitleCue(3000, 4000, "/storage/emulated/0/x.srt"),
        )
        val bins = listOf(SpeechBin(10, 0.5f, 1f, 0.1f, 0.2f, floatArrayOf(0.4f, 0.6f)))
        val decision = AutoSyncDecision(AutoSyncDecision.Verdict.Reject, SubtitleSync(-200, 1.0), 0.12, 3.7, 1.1, 1800, 37)
        val json = AutoSyncDump.json(bins, cues, 123_456, SubtitleSync(5000, 1.0), "tr", decision, 42)

        assertFalse(json.contains("Gizli"))
        assertFalse(json.contains("http"))
        assertFalse(json.contains("storage"))
        assertTrue(json.contains("\"cues\":[[1000,2500],[3000,4000]]"))
        assertTrue(json.contains("\"positionMs\":123456"))
        assertTrue(json.contains("\"syncOffsetMs\":5000"))
        assertTrue(json.contains("\"verdict\":\"Reject\""))
        assertTrue(json.contains("\"language\":\"tr\""))
        assertTrue(json.contains("[10,0.500000,1.00000,0.100000,0.200000,[0.400000,0.600000]]"))
    }

    @Test
    fun languageIsSanitized() {
        val json = AutoSyncDump.json(emptyList(), emptyList(), 0, SubtitleSync.NONE, "tr\"}, x", null, 0)
        assertTrue(json.contains("\"language\":\"trx\""))
        assertTrue(json.contains("\"decision\":null"))
        assertEquals('}', json.last())
    }
}
