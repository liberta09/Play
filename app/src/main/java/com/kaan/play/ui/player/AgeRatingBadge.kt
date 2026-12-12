package com.kaan.play.ui.player

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kaan.play.R
import kotlinx.coroutines.delay

/**
 * Yaş sınıfı etiketinin Android'den bağımsız kuralı (içerik başına bir örnek).
 *
 * - Etiket ilk görüntü gelip etiket metni de bilindiğinde **bir kez** gösterilir (etiket TMDB'den geç gelirse geldiği anda).
 * - [DURATION_MS] sonra kapanır; kapanış yalnızca gösterim anına bağlıdır, kaynak değişimi bunu kesemez.
 * - Kaynak değişirse (ilk görüntü bayrağı düşer) etiket hemen gizlenir ve yeni kaynakta bir daha gösterilmez.
 */
class AgeRatingBadgeRules(private val durationMs: Long = DURATION_MS) {
    private var shownAtMs: Long? = null
    private var dismissed = false

    /** İlk görüntü / etiket durumu değişti. */
    fun onState(firstFrameRendered: Boolean, hasLabel: Boolean, nowMs: Long) {
        val shownAt = shownAtMs
        if (shownAt == null) {
            if (firstFrameRendered && hasLabel) shownAtMs = nowMs
        } else if (!firstFrameRendered) {
            dismissed = true
        }
    }

    fun isVisible(nowMs: Long): Boolean {
        val shownAt = shownAtMs ?: return false
        return !dismissed && nowMs - shownAt < durationMs
    }

    /** Görünürken kapanışa kalan süre (ms); görünmüyorsa 0. */
    fun remainingMs(nowMs: Long): Long {
        val shownAt = shownAtMs ?: return 0L
        if (dismissed) return 0L
        return (durationMs - (nowMs - shownAt)).coerceAtLeast(0L)
    }

    companion object {
        const val DURATION_MS = 4_500L
    }
}

/**
 * Oynatıcının sol üstündeki yaş sınıfı etiketi ("13+ · TR" gibi). PlayerScreen'in dev composable'ından ayrı tutulur
 * (R8 çıktısı Android 9 doğrulayıcısından geçsin). [contentKey] değişince (başka bölüm/içerik) kural sıfırlanır.
 */
@Composable
internal fun BoxScope.AgeRatingBadge(
    rating: String?,
    region: String?,
    isLive: Boolean,
    firstFrameRendered: Boolean,
    contentKey: Any?,
    hidden: Boolean,
    controlsVisible: Boolean,
) {
    val effectiveRating = rating?.takeIf { it.isNotBlank() }
    val effectiveRegion = region?.takeIf { it.isNotBlank() }
    val label = if (!isLive && effectiveRating != null && effectiveRegion != null) {
        stringResource(R.string.player_age_rating, effectiveRating, effectiveRegion)
    } else null
    val rules = remember(contentKey) { AgeRatingBadgeRules() }
    var visible by remember(contentKey) { mutableStateOf(false) }
    LaunchedEffect(rules, firstFrameRendered, label != null) {
        val now = SystemClock.elapsedRealtime()
        rules.onState(firstFrameRendered, label != null, now)
        visible = rules.isVisible(now)
    }
    // Kapanış zamanlayıcısı yalnızca görünürlüğe bağlı: kaynak değişimi onu iptal edip etiketi ekranda bırakamaz.
    LaunchedEffect(rules, visible) {
        if (visible) {
            delay(rules.remainingMs(SystemClock.elapsedRealtime()))
            visible = false
        }
    }
    AnimatedVisibility(
        visible = visible && label != null && !hidden,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.TopStart)
            .statusBarsPadding()
            .padding(start = 24.dp, top = if (controlsVisible) 84.dp else 20.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color.Black.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        ) {
            Text(
                text = label.orEmpty(),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}
