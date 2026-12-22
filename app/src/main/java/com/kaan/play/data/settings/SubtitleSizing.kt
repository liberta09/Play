package com.kaan.play.data.settings

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Altyazı yazı boyutu (piksel), Android'siz. Eskiden boyut videonun yüksekliğine orandı ([SubtitleSize.fraction] ×
 * altyazı alanı yüksekliği): 2.39:1 sinemaskop filmde ve dikey telefonda yazı küçülüyordu. Artık **pencerenin kısa
 * kenarına** oranlanır (16:9 yatay tam ekranda ve 1080p TV'de eskisiyle aynı), PiP'te pencere küçük olduğu için yazı da küçülür.
 *
 * Taşma olmasın diye tavan: yazı altyazı alanı ([SubtitleArea]; video kutusu, video pencereden alçaksa altındaki siyah boşlukla
 * birlikte) yüksekliğinin [MAX_HEIGHT_SHARE]'ini ve bir satıra en az [MIN_CHARS_PER_LINE] ortalama karakter sığacak genişliği
 * aşmaz. Tavan **kademelidir** (1.4.2): en büyük boyut tavana kadar, her küçük boyut bir öncekinin en çok 1/[STEP]'i kadar
 * olabilir; böylece tavan bağladığında da beş boyut kesin sırayla ve aralarında en az %12 farkla büyür. Tavan bağlamıyorsa
 * (yatay 16:9, TV) değer eskisiyle aynıdır. Uzun satırlar SubtitleView'da kendiliğinden kaydırılır.
 */
object SubtitleSizing {

    /** Yazı boyutu alan yüksekliğinin en çok %12'si: üç satır alanın yarısından azını kaplar. */
    const val MAX_HEIGHT_SHARE = 0.12f

    /** Bir satıra en az bu kadar ortalama karakter sığmalı. */
    const val MIN_CHARS_PER_LINE = 22f

    /** Ortalama karakter genişliği, yazı boyutunun oranı olarak (Roboto için yaklaşık). */
    const val CHAR_WIDTH_EM = 0.5f

    /** Tavan bağladığında ardışık iki boyutun oranı (en az %12 fark; yuvarlama payıyla 1,125). */
    const val STEP = 1.125f

    /**
     * [windowWidth]/[windowHeight]: oynatıcının penceresi (PiP'te PiP penceresi); [areaWidth]/[areaHeight]: altyazı alanı.
     * Ölçüler henüz yoksa eski davranış: alan yüksekliğine oran.
     */
    fun textSizePx(size: SubtitleSize, windowWidth: Int, windowHeight: Int, areaWidth: Int, areaHeight: Int): Float {
        if (areaWidth <= 0 || areaHeight <= 0) return 0f
        if (windowWidth <= 0 || windowHeight <= 0) return size.fraction * areaHeight
        val base = size.fraction * min(windowWidth, windowHeight)
        val byHeight = areaHeight * MAX_HEIGHT_SHARE
        val byWidth = areaWidth / (MIN_CHARS_PER_LINE * CHAR_WIDTH_EM)
        val stepsBelowLargest = SubtitleSize.entries.size - 1 - size.ordinal
        val cap = min(byHeight, byWidth) / STEP.pow(stepsBelowLargest)
        return min(base, cap)
    }
}

/**
 * Altyazı alanı (1.4.2; Android'siz). Media3 altyazıyı video kutusunun içine çizer; video pencereden alçaksa (dikey ekran,
 * sinemaskop) alan küçük kalır ve yazı tavana takılır. Alan videonun altındaki siyah boşluğa uzayabilir: üst ve yanlar video
 * kutusu, alt kenar pencere altından [reserveBottomPx] (oynatıcı kontrolleri ve zaman çubuğu bandı) yukarıda. Boşluk bu banttan
 * küçükse alan video kutusudur (yatay 16:9 ve TV'de eskisiyle aynı).
 */
object SubtitleArea {

    data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    /** [viewWidth]/[viewHeight]: oynatıcı görünümü; [video]: video kutusu (görünüm koordinatlarında, taşabilir). */
    fun bounds(viewWidth: Int, viewHeight: Int, video: Bounds, reserveBottomPx: Int): Bounds {
        val left = video.left.coerceIn(0, viewWidth)
        val right = video.right.coerceIn(left, viewWidth)
        val top = video.top.coerceIn(0, viewHeight)
        val videoBottom = video.bottom.coerceIn(top, viewHeight)
        val limit = viewHeight - max(0, reserveBottomPx)
        val bottom = if (limit > videoBottom) limit else videoBottom
        return Bounds(left, top, right, bottom)
    }

    /**
     * Kontroller görünürken altyazının yukarı kaydırılacağı piksel (1.4.2): alanın alt kenarı kontrol bandının ([reserveBottomPx])
     * üstüne çıkar. Kontroller kapalıyken ya da alan zaten bandın üstündeyse (dikey ekranda siyah boşluk) 0. Yalnızca kaydırma:
     * alanın boyu, dolayısıyla yazı boyutu değişmez.
     */
    fun liftPx(area: Bounds, viewHeight: Int, reserveBottomPx: Int, controlsVisible: Boolean): Int {
        if (!controlsVisible || viewHeight <= 0) return 0
        val limit = viewHeight - max(0, reserveBottomPx)
        return max(0, area.bottom - limit).coerceAtMost(max(0, area.height))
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
