package com.kaan.play.data.subtitle

import com.kaan.play.data.subtitle.AutoSyncAudioRules.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoSyncAudioRulesTest {

    @Test
    fun dubbedSourceIsBlockedWhateverTheTrack() {
        assertEquals(Reason.DubbedSource, AutoSyncAudioRules.check(true, "tr", null, "en"))
        assertEquals(Reason.DubbedSource, AutoSyncAudioRules.check(true, null, null, null))
        assertEquals(Reason.DubbedSource, AutoSyncAudioRules.check(true, "eng", null, "en"))
        assertTrue(AutoSyncAudioRules.blocked(AutoSyncAudioRules.check(true, null, null, null)))
    }

    @Test
    fun turkishAudioForeignOriginalIsBlocked() {
        assertEquals(Reason.TurkishAudioForeignOriginal, AutoSyncAudioRules.check(false, "tr", null, "en"))
        assertEquals(Reason.TurkishAudioForeignOriginal, AutoSyncAudioRules.check(false, "tur", null, "ja"))
        // Etiketten Türkçe (dil kodu yok).
        assertEquals(Reason.TurkishAudioForeignOriginal, AutoSyncAudioRules.check(false, null, "Türkçe Dublaj", "en"))
    }

    @Test
    fun turkishProductionWithTurkishAudioIsAllowed() {
        assertEquals(Reason.Allowed, AutoSyncAudioRules.check(false, "tr", null, "tr"))
        assertEquals(Reason.Allowed, AutoSyncAudioRules.check(false, "tur", "Türkçe", "tr"))
        assertFalse(AutoSyncAudioRules.blocked(AutoSyncAudioRules.check(false, "tr", null, "tr")))
    }

    @Test
    fun unknownOriginalLanguageUsesOnlyTheSourceFlag() {
        assertEquals(Reason.Allowed, AutoSyncAudioRules.check(false, "tr", null, null))
        assertEquals(Reason.Allowed, AutoSyncAudioRules.check(false, "tr", null, ""))
        assertEquals(Reason.Allowed, AutoSyncAudioRules.check(false, "tr", null, "xx"))
        assertEquals(Reason.DubbedSource, AutoSyncAudioRules.check(true, "tr", null, null))
    }

    @Test
    fun englishOrUnlabeledAudioIsAllowed() {
        assertEquals(Reason.Allowed, AutoSyncAudioRules.check(false, "en", null, "en"))
        assertEquals(Reason.Allowed, AutoSyncAudioRules.check(false, "eng", "English", "en"))
        assertEquals(Reason.Allowed, AutoSyncAudioRules.check(false, "und", null, "en"))
        assertEquals(Reason.Allowed, AutoSyncAudioRules.check(false, null, null, "en"))
    }
}
