package com.kaan.play.data.settings

import kotlin.math.min

/**
 * Altyazı yazı boyutu (piksel), Android'siz. Eskiden boyut videonun yüksekliğine orandı ([SubtitleSize.fraction] ×
 * altyazı alanı yüksekliği): 2.39:1 sinemaskop filmde ve dikey telefonda yazı küçülüyordu. Artık **pencerenin kısa
 * kenarına** oranlanır (16:9 yatay tam ekranda ve 1080p TV'de eskisiyle aynı), PiP'te pencere küçük olduğu için yazı da küçülür.
 *
 * Taşma olmasın diye iki tavan: yazı altyazı alanı (video kutusu) yüksekliğinin [MAX_HEIGHT_SHARE]'ini ve bir satıra en az
 * [MIN_CHARS_PER_LINE] ortalama karakter sığacak genişliği aşmaz. Uzun satırlar SubtitleView'da kendiliğinden kaydırılır.
 */
object SubtitleSizing {

    /** Yazı boyutu alan yüksekliğinin en çok %12'si: üç satır alanın yarısından azını kaplar. */
    const val MAX_HEIGHT_SHARE = 0.12f

    /** Bir satıra en az bu kadar ortalama karakter sığmalı. */
    const val MIN_CHARS_PER_LINE = 28f

    /** Ortalama karakter genişliği, yazı boyutunun oranı olarak (Roboto için yaklaşık). */
    const val CHAR_WIDTH_EM = 0.5f

    /**
     * [windowWidth]/[windowHeight]: oynatıcının penceresi (PiP'te PiP penceresi); [areaWidth]/[areaHeight]: altyazı alanı
     * (video kutusu). Ölçüler henüz yoksa eski davranış: alan yüksekliğine oran.
     */
    fun textSizePx(fraction: Float, windowWidth: Int, windowHeight: Int, areaWidth: Int, areaHeight: Int): Float {
        if (areaWidth <= 0 || areaHeight <= 0) return 0f
        if (windowWidth <= 0 || windowHeight <= 0) return fraction * areaHeight
        val base = fraction * min(windowWidth, windowHeight)
        val byHeight = areaHeight * MAX_HEIGHT_SHARE
        val byWidth = areaWidth / (MIN_CHARS_PER_LINE * CHAR_WIDTH_EM)
        return minOf(base, byHeight, byWidth)
    }
}

/** Kalın ve kontur kuralları (Android'siz). */
object SubtitleLook {

    /** Kalın açıkken Roboto Black (900): eski BOLD (700) küçük boyutta normalden zor ayırt ediliyordu. */
    const val BOLD_WEIGHT = 900
    const val NORMAL_WEIGHT = 400

    fun weight(bold: Boolean): Int = if (bold) BOLD_WEIGHT else NORMAL_WEIGHT

    /** Arka plan yoksa okunurluk için, kalın açıkken belirginlik için ince siyah kontur. Kalın kapalıyken eskisiyle aynı. */
    fun outlined(bold: Boolean, background: SubtitleBackground): Boolean = bold || background == SubtitleBackground.None
}
