package com.kaan.play.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sahte bitiş kuralı: oynamadan biten yükleme izlendi sayılmaz, oynatıcıyı kapatmaz. */
class PlaybackEndRulesTest {
    private val min = 60_000L

    @Test
    fun resumeAt50Minutes_on23MinuteSource_isPrematureEnd_andNothingIsRecorded() {
        val start = 50 * min
        val duration = 23 * min
        assertFalse(PlaybackEndRules.isRealEnd(start, duration, playedMs = 35, soughtToEnd = false))
        assertFalse(PlaybackEndRules.mayRecord(start, duration, positionMs = duration, playedMs = 35, soughtToEnd = false, ended = true))
        // Bitiş olayından önce (ended henüz yazılmamışken) gelen duraklatma kaydı da yazılmaz.
        assertFalse(PlaybackEndRules.mayRecord(start, duration, positionMs = duration, playedMs = 35, soughtToEnd = false, ended = false))
        // Kaldığı yer başlangıç konumudur, yanlış kaynağın süresi değil.
        assertEquals(start, PlaybackEndRules.resumePosition(start, duration, positionMs = duration, playedMs = 35, soughtToEnd = false, ended = true))
    }

    @Test
    fun nearTheEnd_slightlyShorterCut_isPrematureEnd() {
        val start = 118 * min + 30_000 // 118:30'dan devam
        val duration = 118 * min + 32_000 // bu kesim 2 sn sonra bitiyor
        assertTrue(PlaybackEndRules.startsAtEnd(start, duration))
        assertFalse(PlaybackEndRules.isRealEnd(start, duration, playedMs = 2_000, soughtToEnd = false))
        assertFalse(PlaybackEndRules.mayRecord(start, duration, duration, 2_000, soughtToEnd = false, ended = true))
        assertEquals(start, PlaybackEndRules.resumePosition(start, duration, duration, 2_000, soughtToEnd = false, ended = true))
        // Kesim başlangıç konumundan da kısa: başlangıç süreyi aşıyor.
        assertFalse(PlaybackEndRules.mayRecord(119 * min, 118 * min, 118 * min, 0, soughtToEnd = false, ended = false))
    }

    @Test
    fun normalEndOfMovie_isRealEnd_andRecorded() {
        val duration = 120 * min
        assertTrue(PlaybackEndRules.isRealEnd(startPositionMs = 0, durationMs = duration, playedMs = duration, soughtToEnd = false))
        assertTrue(PlaybackEndRules.mayRecord(0, duration, duration, duration, soughtToEnd = false, ended = true))
        // Kaldığı yerden devam edip sonuna kadar izlemek de gerçek bitiştir.
        assertTrue(PlaybackEndRules.isRealEnd(50 * min, duration, playedMs = 70 * min, soughtToEnd = false))
        assertEquals(duration, PlaybackEndRules.resumePosition(50 * min, duration, duration, 70 * min, soughtToEnd = false, ended = true))
    }

    @Test
    fun userSeeksToTheEnd_isRealEnd() {
        val duration = 120 * min
        assertTrue(PlaybackEndRules.isSeekToEnd(duration - 1_000, duration))
        assertFalse(PlaybackEndRules.isSeekToEnd(duration - 10_000, duration))
        assertTrue(PlaybackEndRules.isRealEnd(startPositionMs = 10 * min, durationMs = duration, playedMs = 1_000, soughtToEnd = true))
        assertTrue(PlaybackEndRules.mayRecord(10 * min, duration, duration, 1_000, soughtToEnd = true, ended = true))
    }

    @Test
    fun autoCreditsSkipToEnd_afterWatching_isRealEnd() {
        val duration = 45 * min
        // Bölüm 40 dk oynadı, açık uçlu jenerik otomatik atlandı (videonun sonuna sarıldı).
        assertTrue(PlaybackEndRules.isRealEnd(startPositionMs = 0, durationMs = duration, playedMs = 40 * min, soughtToEnd = true))
        assertTrue(PlaybackEndRules.isRealEnd(startPositionMs = 0, durationMs = duration, playedMs = 40 * min, soughtToEnd = false))
    }

    @Test
    fun unknownDuration_isNeverRealEnd_andNeverRecorded() {
        assertFalse(PlaybackEndRules.isRealEnd(startPositionMs = 0, durationMs = 0, playedMs = 60 * min, soughtToEnd = false))
        assertFalse(PlaybackEndRules.mayRecord(0, 0, 5 * min, 60 * min, soughtToEnd = false, ended = true))
        assertEquals(5 * min, PlaybackEndRules.resumePosition(0, 0, 5 * min, 0, soughtToEnd = false, ended = false))
    }

    @Test
    fun endWithoutPlaying_evenFromAnEarlyStart_isPremature() {
        val duration = 120 * min
        assertFalse(PlaybackEndRules.isRealEnd(startPositionMs = 10 * min, durationMs = duration, playedMs = 500, soughtToEnd = false))
        assertEquals(10 * min, PlaybackEndRules.resumePosition(10 * min, duration, duration, 500, soughtToEnd = false, ended = true))
    }

    @Test
    fun normalPlayback_isRecordedAndResumesFromPlayerPosition() {
        val duration = 120 * min
        assertTrue(PlaybackEndRules.mayRecord(50 * min, duration, 52 * min, 2 * min, soughtToEnd = false, ended = false))
        assertEquals(52 * min, PlaybackEndRules.resumePosition(50 * min, duration, 52 * min, 2 * min, soughtToEnd = false, ended = false))
        // Konum süreyi aşamaz.
        assertFalse(PlaybackEndRules.mayRecord(0, duration, duration + 1, 2 * min, soughtToEnd = false, ended = false))
    }

    @Test
    fun sourceIgnoringTheStartPosition_isNotRecorded_andKeepsTheResumePoint() {
        val start = 59 * min + 31_000 // kaldığı yer 59:31
        val duration = 145 * min
        // Sarılamayan kaynak 0'dan oynadı, 30 sn sonra konum 0:30: kayıt yazılmaz, kurtarmada kaldığı yer 59:31 kalır.
        assertFalse(PlaybackEndRules.mayRecord(start, duration, 30_000, 30_000, soughtToEnd = false, ended = false))
        assertEquals(start, PlaybackEndRules.resumePosition(start, duration, 30_000, 30_000, soughtToEnd = false, ended = false))
        // Süre bilinmese de kaldığı yer korunur.
        assertEquals(start, PlaybackEndRules.resumePosition(start, 0, 30_000, 30_000, soughtToEnd = false, ended = false))
        // Kullanıcı kendisi geri sardıysa ("Baştan başla" ya da çubuk) konum geçerlidir.
        assertTrue(PlaybackEndRules.mayRecord(start, duration, 30_000, 30_000, soughtToEnd = false, ended = false, userSought = true))
        assertEquals(30_000L, PlaybackEndRules.resumePosition(start, duration, 30_000, 30_000, soughtToEnd = false, ended = false, userSought = true))
        // Birkaç saniyelik anahtar kare farkı başlangıcın yok sayılması değildir.
        assertTrue(PlaybackEndRules.mayRecord(start, duration, start - 2_000, 1_000, soughtToEnd = false, ended = false))
    }

    @Test
    fun tracker_countsOnlyTimeSpentPlaying_andResetsPerLoad() {
        var now = 0L
        val t = PlaybackLoadTracker { now }
        t.reset(50 * min)
        t.onIsPlayingChanged(true)
        now += 35
        assertEquals(35, t.playedMs())
        assertFalse(t.isRealEnd(23 * min))
        t.onIsPlayingChanged(false)
        now += 10_000 // duraklatılmış: sayılmaz
        assertEquals(35, t.playedMs())

        t.reset(0)
        assertEquals(0, t.playedMs())
        t.onIsPlayingChanged(true)
        now += 5_000
        assertTrue(t.isRealEnd(120 * min))
        assertTrue(t.mayRecord(120 * min, 5_000, ended = false))

        t.reset(10 * min)
        t.onSeek(120 * min, 120 * min)
        assertTrue(t.soughtToEnd)
        t.onSeek(30 * min, 120 * min) // son sarma geçerlidir
        assertFalse(t.soughtToEnd)
    }
}
