package com.kaan.play.ui.player

import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.text.SpannableString
import android.text.Spanned
import android.util.TypedValue
import android.view.View
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.kaan.play.data.settings.SubtitleBackground
import com.kaan.play.data.settings.SubtitleColor
import com.kaan.play.data.settings.SubtitleLook
import com.kaan.play.data.settings.SubtitleSizing
import com.kaan.play.data.settings.SubtitleStyle
import com.kaan.play.data.subtitle.SubtitleTextCase
import java.util.WeakHashMap

/**
 * [SubtitleStyle] -> Media3 [CaptionStyleCompat] / [SubtitleView]. Oynatıcı ve Ayarlar'daki önizleme
 * aynı eşlemeyi kullanır, bu yüzden önizleme gerçek altyazıyla birebir aynı görünür.
 * Sarı yalnızca altyazı metni içindir (arayüzün vurgu rengi turkuaz kalır).
 *
 * 1.4.2: boyut pencerenin kısa kenarına göre ([SubtitleSizing]); kalın daha ağır + konturlu ([SubtitleLook]);
 * "Tümü büyük harf" harici satırlara ([show]) ve videonun içindeki satırlara ([EmbeddedCaps]) uygulanır.
 */
@OptIn(UnstableApi::class)
object SubtitleStyling {

    private const val YELLOW = 0xFFFFEB3B.toInt()
    private const val TRANSLUCENT_BLACK = 0x99000000.toInt()

    /** Görünüm başına geçerli stil ve yerleşim dinleyicisi (zayıf anahtar; yalnızca ana iş parçacığından). */
    private val styles = WeakHashMap<SubtitleView, SubtitleStyle>()
    private val layoutWatched = WeakHashMap<SubtitleView, Boolean>()

    fun foreground(color: SubtitleColor): Int = when (color) {
        SubtitleColor.White -> Color.WHITE
        SubtitleColor.Yellow -> YELLOW
    }

    fun background(background: SubtitleBackground): Int = when (background) {
        SubtitleBackground.None -> Color.TRANSPARENT
        SubtitleBackground.Translucent -> TRANSLUCENT_BLACK
        SubtitleBackground.Black -> Color.BLACK
    }

    /** Arka plan yoksa okunsun, kalınsa belirgin olsun diye siyah kontur çizilir. */
    fun edgeType(background: SubtitleBackground, bold: Boolean = false): Int =
        if (SubtitleLook.outlined(bold, background)) CaptionStyleCompat.EDGE_TYPE_OUTLINE else CaptionStyleCompat.EDGE_TYPE_NONE

    fun typefaceStyle(bold: Boolean, italic: Boolean): Int = when {
        bold && italic -> Typeface.BOLD_ITALIC
        bold -> Typeface.BOLD
        italic -> Typeface.ITALIC
        else -> Typeface.NORMAL
    }

    private fun typeface(style: SubtitleStyle): Typeface =
        if (style.bold && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(Typeface.DEFAULT, SubtitleLook.weight(true), style.italic)
        } else {
            Typeface.create(Typeface.DEFAULT, typefaceStyle(style.bold, style.italic))
        }

    fun captionStyle(style: SubtitleStyle): CaptionStyleCompat = CaptionStyleCompat(
        foreground(style.color),
        background(style.background),
        Color.TRANSPARENT,
        edgeType(style.background, style.bold),
        Color.BLACK,
        typeface(style),
    )

    /**
     * Oynatma kesilmeden anında uygulanır. [sizeScale] ≠ 1: Ayarlar önizlemesi; küçük kutuyu gerçek oynatıcıya oranlar
     * (kutu yüksekliğine oran). Oynatıcıda boyut pencerenin kısa kenarından, görünüm her yerleştiğinde yeniden hesaplanır.
     */
    fun apply(view: SubtitleView, style: SubtitleStyle, sizeScale: Float = 1f) {
        styles[view] = style
        view.setApplyEmbeddedStyles(false)
        view.setApplyEmbeddedFontSizes(false)
        view.setStyle(captionStyle(style))
        if (sizeScale != 1f) {
            view.setFractionalTextSize(style.size.fraction * sizeScale)
            return
        }
        SubtitleAreaLayout.attach(view)
        if (layoutWatched.put(view, true) == null) {
            view.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> updateSize(v as SubtitleView) }
        }
        updateSize(view)
        EmbeddedCaps.ensure(view)
    }

    private fun updateSize(view: SubtitleView) {
        val style = styles[view] ?: return
        val root = view.rootView
        val px = SubtitleSizing.textSizePx(style.size, root.width, root.height, view.width, view.height)
        if (px > 0f) {
            view.setFixedTextSize(TypedValue.COMPLEX_UNIT_PX, px)
            if (lastLogged[view] != px) {
                lastLogged[view] = px
                com.kaan.play.data.subtitle.SubtitleDiag.d(
                    "boyut: ${style.size} px=${"%.1f".format(java.util.Locale.ROOT, px)} pencere=${root.width}x${root.height} alan=${view.width}x${view.height}",
                )
            }
        }
    }

    /** Debug boyut logu tekrarlanmasın diye son yazılan değer. */
    private val lastLogged = WeakHashMap<SubtitleView, Float>()

    private fun allCaps(view: SubtitleView): Boolean = styles[view]?.allCaps == true

    /** Harici altyazı satırlarını gösterir; "Tümü büyük harf" açıksa çevirir. */
    fun show(view: SubtitleView?, cues: List<Cue>) {
        view ?: return
        view.setCues(if (allCaps(view)) upper(cues) else cues)
    }

    /** Satır metinlerini Türkçe büyük harfe çevirir; biçim aralıkları korunur (uzunluk değişmez). */
    fun upper(cues: List<Cue>): List<Cue> = cues.map { cue ->
        val text = cue.text ?: return@map cue
        val upper = SubtitleTextCase.upper(text.toString())
        if (upper == text.toString()) return@map cue
        val out: CharSequence = if (text is Spanned) {
            SpannableString(upper).also { s ->
                for (span in text.getSpans(0, text.length, Any::class.java)) {
                    s.setSpan(span, text.getSpanStart(span), text.getSpanEnd(span), text.getSpanFlags(span))
                }
            }
        } else {
            upper
        }
        cue.buildUpon().setText(out).build()
    }

    /**
     * Videonun içindeki altyazı satırlarını PlayerView doğrudan SubtitleView'a verir; "Tümü büyük harf" açıksa aynı satırlar
     * çevrilip yeniden verilir. Dinleyici oynatıcıya PlayerView'dan sonra eklenir (aynı olayda sonra çalışır); sıra
     * tutmazsa diye bir sonraki karede bir kez daha uygulanır. Kapalıyken hiçbir şey yapmaz.
     */
    private object EmbeddedCaps {

        /** Görünüm başına kanca (zayıf anahtar; yalnızca ana iş parçacığından). */
        private val hooks = WeakHashMap<SubtitleView, Hook>()

        private class Hook(val view: SubtitleView, val player: Player) : Player.Listener {
            private var generation = 0
            override fun onCues(cueGroup: CueGroup) {
                val gen = ++generation
                // Görünüm bu oynatıcıdan ayrıldıysa (oynatıcı ekranı kapandı) dinleyici kendini kaldırır.
                if (playerOf(view) !== player) {
                    player.removeListener(this)
                    if (hooks[view] === this) hooks.remove(view)
                    return
                }
                if (!allCaps(view) || cueGroup.cues.isEmpty()) return
                val upper = upper(cueGroup.cues)
                view.setCues(upper)
                view.post { if (gen == generation) view.setCues(upper) }
            }
        }

        fun ensure(view: SubtitleView) {
            val player = playerOf(view)
            val current = hooks[view]
            if (current?.player === player) return
            current?.let { it.player.removeListener(it) }
            hooks.remove(view)
            if (player == null) return
            val hook = Hook(view, player)
            player.addListener(hook)
            hooks[view] = hook
        }

        private fun playerOf(view: View): Player? {
            var p = view.parent
            while (p != null) {
                if (p is PlayerView) return p.player
                p = p.parent
            }
            return null
        }
    }
}
