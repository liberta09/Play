package com.kaan.play.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.4.2: altyazı boyutu pencerenin kısa kenarına göre; taşmayı önleyen kademeli tavanlar; alan siyah boşluğa uzayabilir. */
class SubtitleSizingTest {

    private fun px(size: SubtitleSize, ww: Int, wh: Int, aw: Int, ah: Int) =
        SubtitleSizing.textSizePx(size, ww, wh, aw, ah)

    /** Bir yerleşim: pencere, ortalanmış video kutusu (FIT), ekran yoğunluğu (kontrol bandı 140 dp). */
    private data class Layout(val name: String, val w: Int, val h: Int, val videoAspect: Float, val density: Float) {
        val video: SubtitleArea.Bounds
            get() {
                val fitsWidth = w / videoAspect <= h
                val vw = if (fitsWidth) w.toFloat() else h * videoAspect
                val vh = if (fitsWidth) w / videoAspect else h.toFloat()
                val left = ((w - vw) / 2f).toInt()
                val top = ((h - vh) / 2f).toInt()
                return SubtitleArea.Bounds(left, top, left + vw.toInt(), top + vh.toInt())
            }
        val area: SubtitleArea.Bounds get() = SubtitleArea.bounds(w, h, video, (140 * density).toInt())
        fun sizes(): List<Float> = SubtitleSize.entries.map { SubtitleSizing.textSizePx(it, w, h, area.width, area.height) }
    }

    private val landscape169 = Layout("yatay 16:9 telefon", 1920, 1080, 16f / 9f, 2.625f)
    private val landscape169Ld = Layout("yatay 16:9 LDPlayer", 1600, 900, 16f / 9f, 1.5f)
    private val landscapeScope = Layout("yatay 2.39:1", 1600, 900, 2.39f, 1.5f)
    private val landscapeScopePhone = Layout("yatay 2.39:1 telefon", 2400, 1080, 2.39f, 2.625f)
    private val portrait169 = Layout("dik 16:9", 1080, 2400, 16f / 9f, 2.625f)
    private val portraitScope = Layout("dik 2.39:1", 1080, 2400, 2.39f, 2.625f)
    private val portrait169Ld = Layout("dik 16:9 LDPlayer", 900, 1600, 16f / 9f, 2.1875f)
    private val tv1080 = Layout("TV 1080p", 1920, 1080, 16f / 9f, 2f)
    private val all = listOf(landscape169, landscape169Ld, landscapeScope, landscapeScopePhone, portrait169, portraitScope, portrait169Ld, tv1080)

    @Test
    fun fiveSizesGrowStrictlyByAtLeastTwelvePercentEverywhere() {
        for (layout in all) {
            val s = layout.sizes()
            for (i in 1 until s.size) {
                assertTrue("${layout.name}: ${SubtitleSize.entries[i]} ${s[i]} / ${s[i - 1]} = ${s[i] / s[i - 1]}", s[i] / s[i - 1] >= 1.12f)
            }
        }
    }

    @Test
    fun landscape169AndTvAreUnchangedFromBefore() {
        // 1.4.2'nin ilk hâli (ve 16:9'da 1.4.1'in eski hâli): oran × kısa kenar; tavan bağlamaz, alan video kutusu.
        for (layout in listOf(landscape169, landscape169Ld, tv1080)) {
            assertEquals(layout.video, layout.area)
            val short = minOf(layout.w, layout.h)
            SubtitleSize.entries.forEachIndexed { i, size ->
                assertEquals("${layout.name} $size", size.fraction * short, layout.sizes()[i], 0.01f)
            }
        }
    }

    @Test
    fun portraitLargestSizesNoLongerCollapse() {
        // Eskiden dik 16:9'da Büyük, Daha büyük ve Çok büyük üçü de 608 × 0,12 = 73 px idi.
        val s = portrait169.sizes()
        assertTrue(s[4] > 95f)
        assertEquals(SubtitleSize.Large.fraction * 1080, s[2], 0.01f)
        // Alan siyah boşluğa uzadı ama kontrol bandı (140 dp) ayrıldı.
        val area = portrait169.area
        assertTrue(area.bottom > portrait169.video.bottom)
        assertEquals(2400 - (140 * 2.625f).toInt(), area.bottom)
    }

    @Test
    fun widthCapKeepsAtLeast22CharactersPerLine() {
        for (layout in all) {
            val huge = layout.sizes().last()
            assertTrue(layout.name, layout.area.width / (huge * SubtitleSizing.CHAR_WIDTH_EM) >= SubtitleSizing.MIN_CHARS_PER_LINE - 0.01f)
            assertTrue(layout.name, huge <= layout.area.height * SubtitleSizing.MAX_HEIGHT_SHARE + 0.01f)
        }
    }

    @Test
    fun areaStaysVideoWhenBlackBarIsSmallerThanControlBand() {
        // 2.39:1 yatay 1600×900: alttaki boşluk 115 px < 210 px bant → alan video kutusu.
        assertEquals(landscapeScope.video, landscapeScope.area)
    }

    @Test
    fun areaIsClampedToTheView() {
        // Doldur/yakınlaştır kipinde video kutusu görünümden taşar: alan görünümle sınırlanır.
        val a = SubtitleArea.bounds(1080, 2400, SubtitleArea.Bounds(-1000, 0, 2080, 2400), 300)
        assertEquals(SubtitleArea.Bounds(0, 0, 1080, 2400), a)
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

    @Test
    fun controlsVisibleLiftLandscape169AboveControlBand() {
        // Yatay 16:9 (1600×900): alan tüm ekran; kontrol bandı 210 px. Kontroller açıkken alt kenar 690'a çıkar.
        val area = SubtitleArea.bounds(1600, 900, SubtitleArea.Bounds(0, 0, 1600, 900), 210)
        assertEquals(210, SubtitleArea.liftPx(area, 900, 210, controlsVisible = true))
        assertEquals(690, area.bottom - SubtitleArea.liftPx(area, 900, 210, controlsVisible = true))
        // Kapalıyken eski yerinde.
        assertEquals(0, SubtitleArea.liftPx(area, 900, 210, controlsVisible = false))
    }

    @Test
    fun liftDoesNotChangeTextSize() {
        // Boyut alanın ölçüsünden hesaplanır; kaydırma alanı değiştirmez, beş boyutun hepsi aynı kalır.
        val area = SubtitleArea.bounds(1600, 900, SubtitleArea.Bounds(0, 0, 1600, 900), 210)
        val before = SubtitleSize.entries.map { SubtitleSizing.textSizePx(it, 1600, 900, area.width, area.height) }
        SubtitleArea.liftPx(area, 900, 210, controlsVisible = true)
        val after = SubtitleSize.entries.map { SubtitleSizing.textSizePx(it, 1600, 900, area.width, area.height) }
        assertEquals(before, after)
    }

    @Test
    fun portraitAreaAlreadyAboveBandIsNotLifted() {
        // Dikey (1080×2400), 16:9 video ortada: alan siyah boşluğa bandın üstüne kadar uzar, kaydırma gerekmez.
        val video = SubtitleArea.Bounds(0, 896, 1080, 1504)
        val area = SubtitleArea.bounds(1080, 2400, video, 420)
        assertEquals(1980, area.bottom)
        assertEquals(0, SubtitleArea.liftPx(area, 2400, 420, controlsVisible = true))
    }

    @Test
    fun liftIsBoundedAndHandlesUnknownSizes() {
        // Alan banttan küçükse en çok kendi boyu kadar kaydırılır; ölçü yoksa kaydırma yok.
        val tiny = SubtitleArea.Bounds(0, 850, 400, 900)
        assertEquals(50, SubtitleArea.liftPx(tiny, 900, 210, controlsVisible = true))
        assertEquals(0, SubtitleArea.liftPx(tiny, 0, 210, controlsVisible = true))
        assertEquals(0, SubtitleArea.liftPx(SubtitleArea.Bounds(0, 0, 1600, 900), 900, -5, controlsVisible = true))
    }

    @Test
    fun printTable() {
        // Rapor için boyut tablosu (px).
        for (layout in all) println("${layout.name}: alan ${layout.area.width}×${layout.area.height} → ${layout.sizes().map { "%.1f".format(it) }}")
    }
}
