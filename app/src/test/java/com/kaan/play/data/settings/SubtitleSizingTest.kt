package com.kaan.play.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.4.2: altyazı boyutu pencerenin kısa kenarına göre; taşmayı önleyen tavanlar. */
class SubtitleSizingTest {

    private fun px(size: SubtitleSize, ww: Int, wh: Int, aw: Int, ah: Int) =
        SubtitleSizing.textSizePx(size.fraction, ww, wh, aw, ah)

    @Test
    fun landscape169IsUnchangedFromOldBehaviour() {
        // Eskiden: oran × video yüksekliği = 0.0533 × 900.
        assertEquals(0.0533f * 900, px(SubtitleSize.Normal, 1600, 900, 1600, 900), 0.01f)
        assertEquals(0.09f * 900, px(SubtitleSize.ExtraLarge, 1600, 900, 1600, 900), 0.01f)
    }

    @Test
    fun cinemascopeIsNoLongerSmallerThan169() {
        // 2.39:1 film 1600×900 ekranda: video kutusu 1600×669. Eskiden 0.0533 × 669 ≈ 35,7 px idi.
        val scope = px(SubtitleSize.Normal, 1600, 900, 1600, 669)
        assertEquals(0.0533f * 900, scope, 0.01f)
        assertTrue(scope > 0.0533f * 669)
        // En büyük boyutta da alanın %12'sini aşmaz.
        assertTrue(px(SubtitleSize.Huge, 1600, 900, 1600, 669) <= 669 * SubtitleSizing.MAX_HEIGHT_SHARE + 0.01f)
    }

    @Test
    fun portraitPhoneUsesShortEdgeAndIsCapped() {
        // Dikey telefon 1080×2400, 16:9 video 1080×608.
        assertEquals(0.0533f * 1080, px(SubtitleSize.Normal, 1080, 2400, 1080, 608), 0.01f)
        val huge = px(SubtitleSize.Huge, 1080, 2400, 1080, 608)
        assertEquals(608 * SubtitleSizing.MAX_HEIGHT_SHARE, huge, 0.01f) // 0.1125 × 1080 = 121,5 → 73 px tavan
        // Bir satıra en az 28 ortalama karakter sığar.
        assertTrue(1080 / (huge * SubtitleSizing.CHAR_WIDTH_EM) >= SubtitleSizing.MIN_CHARS_PER_LINE)
    }

    @Test
    fun tv1080pIsUnchanged() {
        assertEquals(0.0533f * 1080, px(SubtitleSize.Normal, 1920, 1080, 1920, 1080), 0.01f)
        assertEquals(0.1125f * 1080, px(SubtitleSize.Huge, 1920, 1080, 1920, 1080), 0.01f)
    }

    @Test
    fun smallPictureInPictureWindowGivesSmallText() {
        // PiP penceresi 320×180: pencere de alan da küçük.
        assertEquals(0.0533f * 180, px(SubtitleSize.Normal, 320, 180, 320, 180), 0.01f)
        assertTrue(px(SubtitleSize.Huge, 320, 180, 320, 180) <= 180 * SubtitleSizing.MAX_HEIGHT_SHARE + 0.01f)
    }

    @Test
    fun unknownMeasurements() {
        assertEquals(0f, px(SubtitleSize.Normal, 1600, 900, 0, 0), 0f)
        assertEquals(0.0533f * 500, px(SubtitleSize.Normal, 0, 0, 800, 500), 0.01f)
    }

    @Test
    fun hugeIsAboutAQuarterLargerThanExtraLargeAndLast() {
        assertEquals(1.25f, SubtitleSize.Huge.fraction / SubtitleSize.ExtraLarge.fraction, 0.001f)
        assertEquals(SubtitleSize.Huge, SubtitleSize.entries.last())
        // Kayıtlı eski adlar aynen okunur.
        assertEquals(listOf("Small", "Normal", "Large", "ExtraLarge"), SubtitleSize.entries.take(4).map { it.name })
    }

    @Test
    fun boldIsHeavierAndOutlinedOffIsUnchanged() {
        assertEquals(900, SubtitleLook.weight(true))
        assertEquals(400, SubtitleLook.weight(false))
        assertTrue(SubtitleLook.outlined(true, SubtitleBackground.Translucent))
        assertTrue(SubtitleLook.outlined(true, SubtitleBackground.Black))
        // Kalın kapalıyken eskisi gibi: yalnızca arka plan yoksa kontur.
        assertFalse(SubtitleLook.outlined(false, SubtitleBackground.Translucent))
        assertFalse(SubtitleLook.outlined(false, SubtitleBackground.Black))
        assertTrue(SubtitleLook.outlined(false, SubtitleBackground.None))
    }
}
