package com.kaan.play.data.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SubtitlePickLogTest {

    private val online = SubtitleItem.External(SubtitleTrack("https://sunucu/gizli/tr.srt?token=abc", "tr", "OpenSubtitles", SubtitleKind.Online))
    private val items = listOf(
        SubtitleItem.Embedded(0, "en"),
        SubtitleItem.External(SubtitleTrack("https://s/1.srt", "tr", "Akış")),
        online,
        SubtitleItem.External(SubtitleTrack("content://x/y.srt", "tr", "y.srt", SubtitleKind.Local)),
    )

    @Test
    fun lineHasKindLanguageOrderReason() {
        assertEquals(
            "altyazı seçimi: kaynak=internet dil=tr sıra=3/4 neden=pickDefault",
            SubtitlePickLog.line(online, items, SubtitlePickLog.Reason.Default),
        )
        assertEquals(
            "altyazı seçimi: kaynak=gömülü dil=en sıra=1/4 neden=elle",
            SubtitlePickLog.line(items[0], items, SubtitlePickLog.Reason.Manual),
        )
        assertEquals("altyazı seçimi: kapalı neden=elle", SubtitlePickLog.line(null, items, SubtitlePickLog.Reason.Manual))
    }

    @Test
    fun kindsAreNamed() {
        assertEquals(listOf("gömülü", "eklenti", "internet", "dosya"), items.map(SubtitlePickLog::kind))
        val translated = SubtitleItem.External(SubtitleTrack("file:///c/tr.srt", "tr", "x", SubtitleKind.Translated))
        assertEquals("çeviri", SubtitlePickLog.kind(translated))
    }

    @Test
    fun noAddressPathOrTokenInLine() {
        for (item in items) {
            for (reason in SubtitlePickLog.Reason.entries) {
                val line = SubtitlePickLog.line(item, items, reason)
                assertFalse(line, line.contains("://") || line.contains("token") || line.contains(".srt") || line.contains("sunucu"))
            }
        }
    }

    @Test
    fun reasonLabels() {
        assertEquals("pickSynced", SubtitlePickLog.Reason.Synced.label)
        assertEquals("hatırlanan", SubtitlePickLog.Reason.Remembered.label)
    }
}
