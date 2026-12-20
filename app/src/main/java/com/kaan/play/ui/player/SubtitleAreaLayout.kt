package com.kaan.play.ui.player

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.kaan.play.data.settings.SubtitleArea
import java.util.WeakHashMap

/**
 * Altyazı alanını video kutusundan çıkarır (1.4.2). Media3'te [SubtitleView] video kutusunun ([AspectRatioFrameLayout]) içindedir;
 * dikey ekranda ve sinemaskopta kutu alçak olduğu için büyük boyutlar aynı piksele takılıyordu. Görünüm [PlayerView]'ın üst
 * katmanına (`exo_overlay`) taşınır ve sınırları [SubtitleArea] kuralıyla video kutusunun yerleşimine bağlanır: videonun altındaki
 * siyah boşluğa, kontrol bandını ([RESERVE_BOTTOM_DP]) ayırarak uzar. Boşluk yoksa (yatay 16:9, TV) sınırlar video kutusuyla
 * aynıdır. PlayerView altyazıyı aynı nesneye vermeye devam eder (gömülü satırlar da çizilir). Yalnızca ana iş parçacığından.
 */
@OptIn(UnstableApi::class)
internal object SubtitleAreaLayout {

    /** Oynatıcının alt kontrolleri (zaman çubuğu + düğmeler + kenar boşlukları) için ayrılan bant. */
    const val RESERVE_BOTTOM_DP = 140

    private val moved = WeakHashMap<SubtitleView, Boolean>()

    /** Görünüm hâlâ video kutusundaysa üst katmana taşır; taşınmışsa hiçbir şey yapmaz. Olmazsa eski yerleşim kalır. */
    fun attach(view: SubtitleView) {
        if (moved.containsKey(view)) return
        val frame = view.parent as? AspectRatioFrameLayout ?: return
        val playerView = frame.parent as? PlayerView ?: return
        val overlay = playerView.overlayFrameLayout ?: return
        moved[view] = true
        frame.removeView(view)
        overlay.addView(view, 0, FrameLayout.LayoutParams(frame.width.coerceAtLeast(0), frame.height.coerceAtLeast(0)))
        val relayout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place(view, frame, playerView, overlay) }
        frame.addOnLayoutChangeListener(relayout)
        playerView.addOnLayoutChangeListener(relayout)
        place(view, frame, playerView, overlay)
    }

    private fun place(view: SubtitleView, frame: View, playerView: View, overlay: ViewGroup) {
        if (view.parent !== overlay || playerView.width <= 0 || playerView.height <= 0) return
        val reserve = (RESERVE_BOTTOM_DP * playerView.resources.displayMetrics.density).toInt()
        // Video kutusu ve üst katman PlayerView'ın doğrudan çocukları; koordinatlar ortak.
        val area = SubtitleArea.bounds(
            viewWidth = playerView.width,
            viewHeight = playerView.height,
            video = SubtitleArea.Bounds(frame.left, frame.top, frame.right, frame.bottom),
            reserveBottomPx = reserve,
        )
        val lp = view.layoutParams as? FrameLayout.LayoutParams ?: return
        if (lp.width == area.width && lp.height == area.height && lp.leftMargin == area.left - overlay.left &&
            lp.topMargin == area.top - overlay.top
        ) {
            return
        }
        lp.width = area.width
        lp.height = area.height
        lp.leftMargin = area.left - overlay.left
        lp.topMargin = area.top - overlay.top
        // Yerleşim geçişinin içinden çağrılabilir: istek bir sonraki kareye bırakılır.
        view.post { view.layoutParams = lp }
    }
}
