package com.kaan.play.ui.summary

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kaan.play.R
import com.kaan.play.data.library.PlaySummary
import com.kaan.play.data.library.PlaySummaryResult
import com.kaan.play.data.library.PlaySummaryRules
import com.kaan.play.data.library.SummaryTitle
import com.kaan.play.data.tmdb.TmdbImages
import com.kaan.play.ui.components.Button
import com.kaan.play.ui.components.ScreenHeader
import com.kaan.play.ui.nav.PlayIcons
import com.kaan.play.ui.rememberContainer
import com.kaan.play.ui.tv.focusRing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle as DateTextStyle

/**
 * Play Özeti: yerel izleme geçmişinden yıllık özet (tek sayfa, kaydırılabilir). Her bölüm kumandayla odaklanır ve
 * görünür olur; Geri ekranı kapatır. Hesap [PlaySummaryRules]'ta.
 */
@Composable
fun PlaySummaryScreen(profileName: String?, onBack: () -> Unit) {
    val container = rememberContainer()
    val zone = remember { ZoneId.systemDefault() }
    val year = remember { PlaySummaryRules.summaryYear(System.currentTimeMillis(), zone) }
    val result by produceState<PlaySummaryResult?>(null, year) {
        value = withContext(Dispatchers.Default) {
            PlaySummaryRules.compute(container.library.summaryRows(), year, zone)
        }
    }
    // Geri (kumanda/sistem) ekranı kapatır; profil ekranından açıldıysa oraya döner.
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        ScreenHeader(title = com.kaan.play.ui.settings.summaryTitle(profileName, year), onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                // Odakta büyüyen Paylaş düğmesi alt kenarda kırpılmasın.
                .padding(bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (val r = result) {
                null -> Unit
                is PlaySummaryResult.Empty -> SummaryEmpty()
                is PlaySummaryResult.Ready -> SummaryContent(r.summary)
            }
        }
    }
}

private val bigStyle: TextStyle
    @Composable get() = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)

private val smallStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyMedium

@Composable
private fun SummaryEmpty() {
    SummarySection {
        Text(stringResource(R.string.summary_empty_title), style = bigStyle, color = MaterialTheme.colorScheme.onBackground)
        Text(stringResource(R.string.summary_empty_body), style = smallStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SummaryContent(summary: PlaySummary) {
    SummaryHours(summary)
    SummaryCounts(summary)
    summary.topSeries?.let { SummaryTopSeries(it) }
    if (summary.topTitles.isNotEmpty()) SummaryTopTitles(summary.topTitles)
    SummaryTopMonth(summary.topMonth)
    Text(
        stringResource(R.string.summary_local_note),
        style = smallStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        SummaryShareButton(summary)
    }
}

/**
 * Odak gelince öğeyi üstünde/altında pay bırakarak görünür yapar: odak halkası öğeyi büyüttüğü için yalnızca sınırını
 * görünür yapmak (varsayılan) alt kenarda kırpılmaya yol açıyordu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.revealOnFocus(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    var size by remember { mutableStateOf(IntSize.Zero) }
    val margin = with(LocalDensity.current) { 32.dp.toPx() }
    return this
        .bringIntoViewRequester(requester)
        .onSizeChanged { size = it }
        .onFocusChanged { state ->
            if (state.hasFocus) {
                scope.launch { requester.bringIntoView(Rect(0f, -margin, size.width.toFloat(), size.height + margin)) }
            }
        }
}

/** Kumandayla odaklanan (tıklanmayan) bölüm kartı; odak halkası görünür, kaydırma odağı izler. */
@Composable
private fun SummarySection(content: @Composable ColumnScope.() -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier
            .fillMaxWidth()
            .revealOnFocus()
            .focusRing(shape)
            .focusable(),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
private fun SummaryHours(summary: PlaySummary) {
    SummarySection {
        Text(
            pluralStringResource(R.plurals.summary_hours, summary.totalHours, summary.totalHours),
            style = bigStyle,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(stringResource(R.string.summary_hours_label), style = smallStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SummaryCounts(summary: PlaySummary) {
    SummarySection {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SummaryCount(summary.moviesFinished, R.plurals.summary_movies_label, Modifier.weight(1f))
            SummaryCount(summary.seriesCount, R.plurals.summary_series_label, Modifier.weight(1f))
            SummaryCount(summary.episodeCount, R.plurals.summary_episodes_label, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SummaryCount(count: Int, label: Int, modifier: Modifier) {
    Column(modifier = modifier) {
        Text(count.toString(), style = bigStyle, color = MaterialTheme.colorScheme.onBackground, maxLines = 1)
        Text(pluralStringResource(label, count), style = smallStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SummaryTopSeries(series: SummaryTitle) {
    SummarySection {
        Text(stringResource(R.string.summary_top_series), style = smallStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            SummaryPoster(series, Modifier.width(84.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(series.title, style = bigStyle, color = MaterialTheme.colorScheme.onBackground, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(
                    pluralStringResource(R.plurals.summary_episodes_count, series.episodes, series.episodes),
                    style = smallStyle,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun SummaryTopTitles(titles: List<SummaryTitle>) {
    // Ekran genişliği sınırsız büyürse afişler devleşmesin.
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    SummarySection {
        Text(stringResource(R.string.summary_top_titles), style = smallStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            titles.forEach { title ->
                Column(modifier = if (wide) Modifier.width(140.dp) else Modifier.weight(1f)) {
                    SummaryPoster(title, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text(title.title, style = smallStyle, color = MaterialTheme.colorScheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (!wide) repeat(PlaySummaryRules.TOP_TITLES - titles.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun SummaryTopMonth(month: Int) {
    val locale = LocalConfiguration.current.locales[0]
    val name = remember(month, locale) {
        Month.of(month).getDisplayName(DateTextStyle.FULL_STANDALONE, locale).replaceFirstChar { it.titlecase(locale) }
    }
    SummarySection {
        Text(stringResource(R.string.summary_top_month), style = smallStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(name, style = bigStyle, color = MaterialTheme.colorScheme.onBackground)
    }
}

@Composable
private fun SummaryPoster(title: SummaryTitle, modifier: Modifier) {
    val shape = MaterialTheme.shapes.medium
    Box(
        modifier = modifier
            .aspectRatio(2f / 3f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        val url = TmdbImages.url(title.posterPath, TmdbImages.Size.Poster)
        if (url != null) {
            AsyncImage(model = url, contentDescription = title.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun SummaryShareButton(summary: PlaySummary) {
    val context = LocalContext.current
    val canShare = remember(context) { SummaryShare.canShare(context) }
    if (!canShare) return
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val error = stringResource(R.string.summary_share_error)
    Button(
        onClick = {
            if (busy) return@Button
            busy = true
            scope.launch {
                val file = SummaryShareCard.create(context, summary)
                busy = false
                if (file == null || !SummaryShare.share(context, file)) {
                    Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
                }
            }
        },
        enabled = !busy,
        modifier = Modifier.padding(top = 4.dp).revealOnFocus(),
    ) {
        Icon(PlayIcons.Share, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.summary_share))
    }
}
