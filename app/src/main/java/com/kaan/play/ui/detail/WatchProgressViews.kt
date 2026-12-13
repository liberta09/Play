package com.kaan.play.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kaan.play.R
import com.kaan.play.data.library.WatchProgress
import com.kaan.play.data.library.WatchProgressRules

/** İzleme ilerlemesinin kısa yazısı: "Tamamlandı" / "%45" / "İzlenmedi". */
@Composable
fun watchProgressLabel(progress: WatchProgress): String = when (progress) {
    WatchProgress.Completed -> stringResource(R.string.watch_progress_completed)
    is WatchProgress.Partial -> stringResource(R.string.watch_progress_percent, progress.percent)
    WatchProgress.NotWatched -> stringResource(R.string.watch_progress_not_watched)
}

/**
 * İnce ilerleme çubuğu: iz her zaman görünür (sakin gri), dolgu vurgu rengi. Boşta yalnızca iz çizilir.
 * [track] koyu video üstünde (oynatıcı paneli) farklı verilebilir.
 */
@Composable
fun WatchProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    fill: Color = MaterialTheme.colorScheme.primary,
    track: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f),
) {
    val shape = RoundedCornerShape(2.dp)
    Box(modifier.height(3.dp).clip(shape).background(track)) {
        val f = fraction.coerceIn(0f, 1f)
        if (f > 0f) Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(fill))
    }
}

/** Bölüm satırının altı: çubuk (kalan genişlik) + sağda durum yazısı. */
@Composable
internal fun EpisodeProgressLine(progress: WatchProgress, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        WatchProgressBar(progress.fraction, Modifier.weight(1f))
        Text(
            text = watchProgressLabel(progress),
            style = MaterialTheme.typography.bodySmall,
            color = if (progress == WatchProgress.NotWatched) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Film: Oynat'ın altında çubuk + "%45 · 52 dk kaldı" ya da "Tamamlandı". Kayıt yoksa hiçbir şey çizilmez. */
@Composable
internal fun MovieProgressBlock(progress: WatchProgress, modifier: Modifier = Modifier) {
    if (!WatchProgressRules.showForMovie(progress)) return
    val text = when (progress) {
        is WatchProgress.Partial -> {
            val minutes = WatchProgressRules.remainingMinutes(progress.remainingMs)
            stringResource(
                R.string.dot_join,
                watchProgressLabel(progress),
                pluralStringResource(R.plurals.watch_progress_minutes_left, minutes, minutes),
            )
        }
        else -> watchProgressLabel(progress)
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        WatchProgressBar(progress.fraction, Modifier.fillMaxWidth())
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
}
