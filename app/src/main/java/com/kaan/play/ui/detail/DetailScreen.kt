package com.kaan.play.ui.detail

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import com.kaan.play.data.db.WatchHistoryEntity
import com.kaan.play.data.library.WatchProgress
import com.kaan.play.data.library.WatchProgressRules
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import com.kaan.play.ui.tv.requestWhenAttached
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.kaan.play.R
import com.kaan.play.data.db.DownloadEntity
import com.kaan.play.data.download.DownloadBadge
import com.kaan.play.data.download.DownloadRules
import com.kaan.play.data.model.CastMember
import com.kaan.play.data.model.Episode
import com.kaan.play.data.model.MediaDetail
import com.kaan.play.data.model.MediaType
import com.kaan.play.data.model.PersonRef
import com.kaan.play.data.model.SeasonInfo
import com.kaan.play.data.stream.PlayTarget
import com.kaan.play.data.stream.StreamRequest
import com.kaan.play.data.tmdb.PosterUrlTemplate
import com.kaan.play.data.tmdb.TmdbImages
import com.kaan.play.i18n.AppLanguage
import com.kaan.play.ui.components.AgeChip
import com.kaan.play.ui.components.Button
import com.kaan.play.ui.components.CenteredLoading
import com.kaan.play.ui.components.ErrorMessage
import com.kaan.play.ui.components.IconButton
import com.kaan.play.ui.components.Loadable
import com.kaan.play.ui.components.OutlinedButton
import com.kaan.play.ui.components.OutlinedIconButton
import com.kaan.play.ui.components.PosterCard
import com.kaan.play.ui.components.RatingBadge
import com.kaan.play.ui.components.StatusBarScrim
import com.kaan.play.ui.components.TextButton
import com.kaan.play.ui.components.TitleOrLogo
import com.kaan.play.ui.theme.isDarkScheme
import com.kaan.play.ui.containerViewModel
import com.kaan.play.ui.party.toWatchPartyErrorMessage
import com.kaan.play.data.link.OpenLink
import com.kaan.play.ui.rememberContainer
import com.kaan.play.ui.nav.PlayIcons
import com.kaan.play.ui.sources.DownloadStateIcon
import com.kaan.play.ui.sources.SourcesSheet
import com.kaan.play.ui.tv.focusRing
import com.kaan.play.ui.tv.rememberInitialFocus
import com.kaan.play.ui.tv.rememberPlayLayout
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

private val Gutter = 20.dp

/**
 * Detay. Film: tek ana iş "Oynat". Dizi: ana iş bölüm seçmek (sezon seçici + bölüm listesi).
 * [onPlay]: kaynak isteğiyle çağrılır (film: sezon/bölüm yok; dizi: seçilen bölüm).
 */
@Composable
fun DetailScreen(
    type: MediaType,
    id: Int,
    onBack: () -> Unit,
    onOpenSimilar: (MediaType, Int) -> Unit = { _, _ -> },
    onOpenActor: (String) -> Unit = {},
    onOpenPerson: (Int, String) -> Unit = { _, _ -> },
    onPlay: (PlayTarget) -> Unit,
) {
    val vm = containerViewModel(key = "detail-${type.tmdbPath}-$id-${AppLanguage.effective().iso}") {
        DetailViewModel(it.tmdb, it.library, type, id)
    }
    val detail by vm.detail.collectAsStateWithLifecycle()
    val season by vm.season.collectAsStateWithLifecycle()
    val episodes by vm.episodes.collectAsStateWithLifecycle()
    val isFavorite by vm.isFavorite.collectAsStateWithLifecycle()
    val history by vm.latestHistory.collectAsStateWithLifecycle()
    val watchRows by vm.watchRows.collectAsStateWithLifecycle()
    // play://open?…&s=&e=: bağlantıdaki sezon seçilir, bölüm görünür yapılır (oynatılmaz).
    val linkTarget = rememberLinkTarget(type, id)
    LinkSeasonEffect(linkTarget, (detail as? Loadable.Ready)?.value?.seasons?.map { it.number }, vm::selectSeason)
    val layout = rememberPlayLayout()
    val downloads by rememberContainer().downloads.rows.collectAsStateWithLifecycle(initialValue = emptyList())
    // Detay'daki indir düğmesi: kaynak listesi indirme modunda açılır (yalnızca indirilebilir doğrudan kaynaklar).
    var downloadFor by remember { mutableStateOf<PlayTarget?>(null) }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val container = rememberContainer()
    val scope = rememberCoroutineScope()
    val cloudAccount by container.cloudSync.account.collectAsStateWithLifecycle()
    val activeProfile by container.localProfile.activeProfile.collectAsStateWithLifecycle(initialValue = null)
    var partyRoomDialog by remember { mutableStateOf<com.kaan.play.data.party.WatchPartyRoom?>(null) }
    var partyLoginRequiredDialog by remember { mutableStateOf(false) }
    var partyCreating by remember { mutableStateOf(false) }

    val onStartParty: () -> Unit = {
        if (cloudAccount == null) {
            partyLoginRequiredDialog = true
        } else {
            val d = detail
            if (d is Loadable.Ready) {
                val media = d.value.summary
                val isSeries = type == MediaType.Tv
                val s = if (isSeries) season ?: 1 else null
                partyCreating = true
                scope.launch {
                    val result = container.watchPartyManager.createParty(
                        title = media.title,
                        mediaType = if (isSeries) "tv" else "movie",
                        tmdbId = media.id,
                        season = s,
                        episode = if (isSeries) 1 else null,
                        displayName = activeProfile?.name,
                    )
                    partyCreating = false
                    result.onSuccess { room ->
                        partyRoomDialog = room
                    }.onFailure { err ->
                        val msg = err.toWatchPartyErrorMessage(context)
                        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        when (val d = detail) {
            Loadable.Loading -> CenteredLoading()
            is Loadable.Failed -> ErrorMessage(d.error, onRetry = vm::loadDetail, modifier = Modifier.align(Alignment.Center))
            is Loadable.Ready -> DetailContent(
                detail = d.value,
                twoPane = layout.twoPane,
                screenHeight = layout.heightDp.dp,
                isFavorite = isFavorite,
                selectedSeason = season,
                episodes = episodes,
                history = history,
                watchRows = watchRows,
                linkTarget = linkTarget,
                onToggleFavorite = vm::toggleFavorite,
                onSelectSeason = vm::selectSeason,
                onRetryEpisodes = vm::retryEpisodes,
                onOpenSimilar = onOpenSimilar,
                onOpenActor = onOpenActor,
                onOpenPerson = onOpenPerson,
                onStartWatchParty = onStartParty,
                onPlay = { s, e ->
                    val media = d.value.summary
                    onPlay(
                        PlayTarget(
                            request = StreamRequest(
                                tmdbId = media.id,
                                imdbId = d.value.imdbId,
                                type = media.type,
                                season = s,
                                episode = e,
                                title = media.title,
                                year = media.year,
                            ),
                            title = media.title,
                            posterPath = media.posterPath,
                            logoPath = d.value.logoPath,
                            backdropPath = media.backdropPath,
                            ageRating = d.value.ageRating?.rating,
                            ageRatingRegion = d.value.ageRating?.region,
                        ),
                    )
                },
                downloads = downloads,
                onDownload = { s, e ->
                    val media = d.value.summary
                    downloadFor = PlayTarget(
                        request = StreamRequest(
                            tmdbId = media.id,
                            imdbId = d.value.imdbId,
                            type = media.type,
                            season = s,
                            episode = e,
                            title = media.title,
                            year = media.year,
                        ),
                        title = media.title,
                        posterPath = media.posterPath,
                        logoPath = d.value.logoPath,
                        backdropPath = media.backdropPath,
                        ageRating = d.value.ageRating?.rating,
                        ageRatingRegion = d.value.ageRating?.region,
                    )
                },
                listState = listState,
            )
        }
        // Sayfa kayınca geri düğmesinin arkasına zemin rengi şerit gelir: afiş/bölüm kartları düğmenin altında
        // görünmez, düğmeyle üst üste binmez.
        val scrolledPx = with(LocalDensity.current) { BackBarAfter.toPx() }
        val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > scrolledPx } }
        if (scrolled) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.97f))
                    .statusBarsPadding()
                    .height(64.dp),
            )
        }
        StatusBarScrim()
        // Geri oku: kapağın üstünde de okunsun diye yarı saydam daire içinde modern buton.
        Surface(
            onClick = onBack,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            border = null,
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .size(40.dp)
                .focusRing(CircleShape),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = PlayIcons.Back,
                    contentDescription = stringResource(R.string.common_back),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
    downloadFor?.let { target ->
        SourcesSheet(target = target, onDismiss = { downloadFor = null }, onPicked = {}, downloadMode = true)
    }

    if (partyLoginRequiredDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { partyLoginRequiredDialog = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.watch_party_title)) },
            text = { Text(stringResource(R.string.watch_party_login_required)) },
            confirmButton = {
                TextButton(onClick = { partyLoginRequiredDialog = false }) {
                    Text(stringResource(R.string.announcement_ok))
                }
            },
        )
    }

    partyRoomDialog?.let { room ->
        val linkCopiedMsg = stringResource(R.string.watch_party_link_copied)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { partyRoomDialog = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.watch_party_room_created_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.watch_party_room_code_label, room.code),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        stringResource(R.string.watch_party_room_code_desc),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Watch Party Link", "play://party?code=${room.code}"))
                    Toast.makeText(context, linkCopiedMsg, Toast.LENGTH_SHORT).show()
                }) {
                    Text(stringResource(R.string.watch_party_copy_link))
                }
            },
            dismissButton = {
                TextButton(onClick = { partyRoomDialog = null }) {
                    Text(stringResource(R.string.profile_dialog_close))
                }
            },
        )
    }
}

/** Bu kadar kaydırılınca geri düğmesinin arkasına şerit gelir. */
private val BackBarAfter = 120.dp

/** Bu film/bölümün indirme satırı (yoksa null). */
private fun List<DownloadEntity>.of(detail: MediaDetail, season: Int?, episode: Int?): DownloadEntity? =
    firstOrNull {
        it.tmdbId == detail.summary.id && it.type == detail.summary.type && it.season == (season ?: 0) && it.episode == (episode ?: 0)
    }

@Composable
internal fun DetailContent(
    detail: MediaDetail,
    isFavorite: Boolean,
    selectedSeason: Int?,
    episodes: Loadable<List<Episode>>,
    twoPane: Boolean,
    screenHeight: Dp,
    isSeries: Boolean = detail.summary.type == MediaType.Tv,
    onToggleFavorite: () -> Unit,
    onSelectSeason: (Int) -> Unit,
    onRetryEpisodes: () -> Unit,
    onOpenSimilar: (MediaType, Int) -> Unit = { _, _ -> },
    onOpenActor: (String) -> Unit = {},
    onOpenPerson: (Int, String) -> Unit = { _, _ -> },
    onStartWatchParty: (() -> Unit)? = null,
    history: WatchHistoryEntity? = null,
    onPlay: (Int?, Int?) -> Unit,
    downloads: List<DownloadEntity> = emptyList(),
    /** Bu içeriğin yerel izleme kayıtları (film: tek satır; dizi: bölümler). */
    watchRows: List<WatchHistoryEntity> = emptyList(),
    /** Verilmezse (ör. sağlayıcı detayı) indir düğmeleri görünmez. */
    onDownload: ((Int?, Int?) -> Unit)? = null,
    /** `play://open` bağlantısının sezon/bölüm hedefi (yalnızca TMDB Detay'ı verir). */
    linkTarget: OpenLink? = null,
    listState: LazyListState = rememberLazyListState(),
) {
    val media = detail.summary
    val posterTemplate by rememberContainer().settings.posterUrlTemplate.collectAsStateWithLifecycle(initialValue = PosterUrlTemplate.DEFAULT)
    val preferredPoster = PosterUrlTemplate.build(posterTemplate, detail.imdbId)
        ?: media.backdropPath
        ?: media.posterPath
    // Kumanda: başlangıç odağı ana işte (film: Oynat, dizi: sezon seçici).
    val primaryFocus = rememberInitialFocus()
    // Oynatıcıdan dönünce odak: oynatılan bölümün satırına (dizi) ya da Oynat düğmesine (film) (DetailReturnFocusRules).
    var played by remember { mutableStateOf<Pair<Int?, Int?>?>(null) }
    val rowFocus = remember { HashMap<Int, FocusRequester>() }
    val focusFor: (Int) -> FocusRequester = { number -> rowFocus.getOrPut(number) { FocusRequester() } }
    val trackedPlay: (Int?, Int?) -> Unit = { s, e -> played = s to e; onPlay(s, e) }
    val episodeList = (episodes as? Loadable.Ready)?.value.orEmpty()
    ReturnFocusEffect(
        played = played,
        isSeries = isSeries,
        selectedSeason = selectedSeason,
        episodeNumbers = episodeList.map { it.number },
        listState = listState,
        primaryFocus = primaryFocus,
        rowFocus = focusFor,
    )
    LinkEpisodeEffect(linkTarget, selectedSeason, episodeList.map { it.number }, listState, focusFor)
    val movieDownload = if (isSeries) null else onDownload?.let { download ->
        val entry = downloads.of(detail, null, null)
        DownloadAction(DownloadRules.contentBadge(entry), entry) { download(null, null) }
    }
    val episodeProgress = remember(watchRows, selectedSeason) { WatchProgressRules.season(watchRows, selectedSeason ?: 1) }
    val movieProgress = remember(watchRows, isSeries) { if (isSeries) WatchProgress.NotWatched else WatchProgressRules.movie(watchRows) }
    val header: @Composable (Dp) -> Unit = { padding ->
        HeaderBlock(
            detail = detail,
            isFavorite = isFavorite,
            selectedSeason = selectedSeason,
            primaryFocus = primaryFocus,
            horizontalPadding = padding,
            isSeries = isSeries,
            onToggleFavorite = onToggleFavorite,
            onSelectSeason = onSelectSeason,
            onPlay = trackedPlay,
            movieDownload = movieDownload,
            onStartWatchParty = onStartWatchParty,
            history = history,
            episodes = (episodes as? Loadable.Ready)?.value,
            twoPane = twoPane,
            movieProgress = movieProgress,
        )
    }

    if (twoPane) {
        // Geniş/yatay ekran: tam ekran arka plan sağda görünür, bilgiler solda koyu geçişin üstünde akar.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            WideBackdrop(preferredPoster)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxHeight().width(minOf(maxWidth * 0.62f, 680.dp)),
                contentPadding = PaddingValues(start = 24.dp, end = 16.dp, top = 56.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item { Box(Modifier.statusBarsPadding()) { header(0.dp) } }
                item { BodyBlock(detail, horizontalPadding = 0.dp, onOpenPerson = onOpenPerson) }
                trailerSection(detail.trailerKey)
                similarSection(detail.similar, detail.summary.type, 0.dp, onOpenSimilar)
                castSection(detail.cast, horizontalPadding = 0.dp, onOpenPerson = onOpenPerson)
                if (isSeries) episodeSection(episodes, selectedSeason, 8.dp, onRetryEpisodes, trackedPlay, episodeDownload(detail, downloads, selectedSeason, onDownload), episodeProgress, focusFor)
            }
        }
    } else {
        // Dik telefon: kapak görseli sayfayla birlikte kayar; başlık ve ana işler görselin alt kenarına biner.
        val headerHeight = (screenHeight * 0.58f).coerceIn(300.dp, 520.dp)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                val background = MaterialTheme.colorScheme.background
                val smaller = com.kaan.play.ui.theme.LocalPlayPerformancePolicy.current.useSmallerPosters
                Box(Modifier.fillMaxWidth().heightIn(min = headerHeight)) {
                    TmdbImages.url(preferredPoster, TmdbImages.backdropSize(smaller))?.let {
                        AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                    }
                    // Alt kenar sayfa rengine erir: başlık okunur, kapak "kesilmiş" görünmez.
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.25f to Color.Transparent, 0.9f to background.copy(alpha = 0.95f), 1f to background)))
                    Box(Modifier.align(Alignment.BottomStart).padding(top = 72.dp)) { header(Gutter) }
                }
            }
            item { BodyBlock(detail, horizontalPadding = Gutter, onOpenPerson = onOpenPerson) }
            trailerSection(detail.trailerKey)
            similarSection(detail.similar, detail.summary.type, Gutter, onOpenSimilar)
            castSection(detail.cast, horizontalPadding = Gutter, onOpenPerson = onOpenPerson)
            if (isSeries) episodeSection(episodes, selectedSeason, Gutter, onRetryEpisodes, trackedPlay, episodeDownload(detail, downloads, selectedSeason, onDownload), episodeProgress, focusFor)
        }
    }
}

/** Detay'daki yuvarlak indir düğmesinin durumu ve işi. */
private class DownloadAction(val badge: DownloadBadge, val entry: DownloadEntity?, val onClick: () -> Unit) {
    val fraction: Float? get() = entry?.let { DownloadRules.fraction(it.downloadedBytes, it.totalBytes) }
}

/** Dizide bölüm numarasından o bölümün indir düğmesi; [onDownload] yoksa null (düğme gösterilmez). */
private fun episodeDownload(
    detail: MediaDetail,
    downloads: List<DownloadEntity>,
    selectedSeason: Int?,
    onDownload: ((Int?, Int?) -> Unit)?,
): ((Int) -> DownloadAction)? = onDownload?.let { download ->
    { number ->
        val season = selectedSeason ?: 1
        val entry = downloads.of(detail, season, number)
        DownloadAction(DownloadRules.contentBadge(entry), entry) { download(season, number) }
    }
}

/** Başlık (logo ya da metin), tür satırı ve ana işler (film: Oynat + indir + ⋯; dizi: Oynat + sezon seçici + ⋯). */
@Composable
private fun HeaderBlock(
    detail: MediaDetail,
    isFavorite: Boolean,
    selectedSeason: Int?,
    primaryFocus: FocusRequester,
    horizontalPadding: Dp,
    isSeries: Boolean = detail.summary.type == MediaType.Tv,
    onToggleFavorite: () -> Unit,
    onSelectSeason: (Int) -> Unit,
    onPlay: (Int?, Int?) -> Unit,
    movieDownload: DownloadAction? = null,
    onStartWatchParty: (() -> Unit)? = null,
    history: WatchHistoryEntity? = null,
    episodes: List<Episode>? = null,
    twoPane: Boolean = true,
    movieProgress: WatchProgress = WatchProgress.NotWatched,
) {
    val media = detail.summary
    Column(Modifier.padding(horizontal = horizontalPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TitleOrLogo(title = media.title, logoPath = detail.logoPath, logoHeight = 72.dp, logoVisible = isDarkScheme())
        genreLine(detail)?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (isSeries) {
            val scope = rememberCoroutineScope()
            val container = rememberContainer()
            val onPlaySeries: () -> Unit = {
                scope.launch {
                    val (targetSeason, targetEpisode) = SeriesPlayTarget.resolve(
                        history = history,
                        selectedSeason = selectedSeason,
                        episodes = episodes,
                        nextEpisode = { s, ep ->
                            try {
                                container.nextEpisodes.next(detail.summary.id, s, ep)
                            } catch (e: Exception) {
                                if (e is kotlinx.coroutines.CancellationException) throw e
                                null
                            }
                        },
                        today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()),
                    )
                    onPlay(targetSeason, targetEpisode)
                }
            }
            if (!twoPane) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onPlaySeries,
                        modifier = Modifier.fillMaxWidth().height(52.dp).focusRequester(primaryFocus),
                    ) {
                        Icon(PlayIcons.PlayTriangle, contentDescription = null, modifier = Modifier.size(22.dp))
                        Text(stringResource(R.string.detail_play), modifier = Modifier.padding(start = 8.dp))
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SeasonPicker(
                            seasons = detail.seasons,
                            selected = selectedSeason,
                            onSelect = onSelectSeason,
                            modifier = Modifier.weight(1f),
                        )
                        MoreButton(isFavorite, onToggleFavorite, onStartWatchParty)
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onPlaySeries,
                        modifier = Modifier.weight(1f).height(52.dp).focusRequester(primaryFocus),
                    ) {
                        Icon(PlayIcons.PlayTriangle, contentDescription = null, modifier = Modifier.size(22.dp))
                        Text(stringResource(R.string.detail_play), modifier = Modifier.padding(start = 8.dp))
                    }
                    SeasonPicker(
                        seasons = detail.seasons,
                        selected = selectedSeason,
                        onSelect = onSelectSeason,
                        modifier = Modifier.widthIn(min = 120.dp, max = 180.dp),
                    )
                    MoreButton(isFavorite, onToggleFavorite, onStartWatchParty)
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { onPlay(null, null) },
                    modifier = Modifier.weight(1f).height(52.dp).focusRequester(primaryFocus),
                ) {
                    Icon(PlayIcons.PlayTriangle, contentDescription = null, modifier = Modifier.size(22.dp))
                    Text(stringResource(R.string.detail_play), modifier = Modifier.padding(start = 8.dp))
                }
                movieDownload?.let { DetailDownloadButton(it, Modifier.size(52.dp)) }
                MoreButton(isFavorite, onToggleFavorite, onStartWatchParty)
            }
            MovieProgressBlock(movieProgress)
        }
    }
}

/** Yıl · süre, yaş sınırı çipi, TMDB puan rozeti; yönetmen/yazar; kısaltılmış özet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BodyBlock(
    detail: MediaDetail,
    horizontalPadding: Dp,
    onOpenPerson: (Int, String) -> Unit = { _, _ -> },
) {
    val media = detail.summary
    Column(Modifier.padding(horizontal = horizontalPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val yearRuntime = yearRuntimeLine(detail)
        if (yearRuntime != null || detail.certification != null || media.rating != null) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                yearRuntime?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                detail.certification?.let { AgeChip(it) }
                media.rating?.let { RatingBadge(it) }
            }
        }
        // Dizide yaratıcı aynı zamanda yönetmen/yazar görünüyorsa üç satırda aynı ad tekrarlanmasın.
        val creatorNames = detail.creators.toSet()
        val directors = detail.directorRefs.ifEmpty { detail.directors.map { PersonRef(0, it) } }
            .filterNot { it.name in creatorNames }
        val writers = detail.writerRefs.ifEmpty { detail.writers.map { PersonRef(0, it) } }
            .filterNot { it.name in creatorNames }
        val creators = detail.creatorRefs.ifEmpty { detail.creators.map { PersonRef(0, it) } }
        if (directors.isNotEmpty()) CreditLine(stringResource(R.string.detail_director), directors, onOpenPerson)
        if (writers.isNotEmpty()) CreditLine(stringResource(R.string.detail_writer), writers, onOpenPerson)
        if (creators.isNotEmpty()) CreditLine(stringResource(R.string.detail_creator), creators, onOpenPerson)
        if (media.overview.isNotBlank()) Overview(media.overview)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreditLine(label: String, refs: List<PersonRef>, onOpenPerson: (Int, String) -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$label  ",
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
        )
        refs.forEachIndexed { idx, person ->
            val labelText = if (idx < refs.lastIndex) "${person.name}," else person.name
            val shape = RoundedCornerShape(6.dp)
            Text(
                text = labelText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = if (person.id > 0) {
                    Modifier
                        .clip(shape)
                        .focusRing(shape)
                        .clickable { onOpenPerson(person.id, person.name) }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                } else {
                    Modifier
                },
            )
        }
    }
}

/** Özet 3 satıra kısaltılır; sığmıyorsa "Daha fazla göster" düğmesi çıkar. */
@Composable
private fun Overview(text: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var overflows by remember { mutableStateOf(false) }
    Column {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
        )
        if (overflows || expanded) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.offset(x = (-12).dp)) {
                Text(stringResource(if (expanded) R.string.detail_overview_less else R.string.detail_overview_more))
            }
        }
    }
}

private fun LazyListScope.trailerSection(key: String?) {
    if (key.isNullOrBlank() || youtubeTrailerEmbedHtml(key) == null) return
    item(key = "trailer") {
        val context = LocalContext.current
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.detail_trailer_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = Gutter))
            Surface(
                onClick = {
                    YouTubeTrailerActivity.createIntent(context, key)?.let(context::startActivity)
                },
                modifier = Modifier.padding(horizontal = Gutter).fillMaxWidth().aspectRatio(16f / 9f),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Box(Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = "https://img.youtube.com/vi/$key/hqdefault.jpg",
                        contentDescription = stringResource(R.string.detail_trailer_play),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.68f),
                        modifier = Modifier.align(Alignment.Center).size(56.dp),
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(PlayIcons.PlayTriangle, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.similarSection(
    items: List<com.kaan.play.data.model.MediaSummary>,
    mediaType: MediaType,
    horizontalPadding: Dp,
    onOpen: (MediaType, Int) -> Unit,
) {
    if (items.isEmpty()) return
    item(key = "similar") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(if (mediaType == MediaType.Tv) R.string.detail_similar_series else R.string.detail_similar_movies),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = horizontalPadding),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(items, key = { "similar-${it.type}-${it.id}" }) { media ->
                    val smaller = com.kaan.play.ui.theme.LocalPlayPerformancePolicy.current.useSmallerPosters
                    PosterCard(
                        title = media.title,
                        subtitle = media.year?.toString(),
                        imageUrl = TmdbImages.url(media.posterPath, TmdbImages.posterSize(smaller)),
                        tmdbId = media.id,
                        mediaType = media.type,
                        onClick = { onOpen(media.type, media.id) },
                        modifier = Modifier.width(118.dp),
                    )
                }
            }
        }
    }
}

private fun LazyListScope.castSection(cast: List<CastMember>, horizontalPadding: Dp, onOpenPerson: (Int, String) -> Unit = { _, _ -> }) {
    if (cast.isEmpty()) return
    item(key = "cast") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.detail_cast), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = horizontalPadding))
            LazyRow(
                contentPadding = PaddingValues(start = (horizontalPadding - 10.dp).coerceAtLeast(0.dp), end = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(cast, key = { it.id }) { CastItem(it, onOpenPerson) }
            }
        }
    }
}

/** Yuvarlak fotoğraf + ad + rol. Dokunulunca ve kumanda Tamam ile kişi sayfasını açar. */
@Composable
private fun CastItem(member: CastMember, onOpenPerson: (Int, String) -> Unit = { _, _ -> }) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .width(92.dp)
            .clip(shape)
            .focusRing(shape)
            .then(
                if (member.id > 0) Modifier.clickable { onOpenPerson(member.id, member.name) } else Modifier.focusable(),
            )
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val photo = TmdbImages.url(member.profilePath, TmdbImages.Size.Profile)
            if (photo != null) {
                AsyncImage(model = photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(member.name.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(member.name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (member.role.isNotBlank()) {
            Text(
                member.role,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun LazyListScope.episodeSection(
    episodes: Loadable<List<Episode>>,
    selectedSeason: Int?,
    horizontalPadding: Dp,
    onRetryEpisodes: () -> Unit,
    onPlay: (Int?, Int?) -> Unit,
    downloadOf: ((Int) -> DownloadAction)? = null,
    progressOf: Map<Int, WatchProgress> = emptyMap(),
    focusFor: ((Int) -> FocusRequester)? = null,
) {
    when (episodes) {
        Loadable.Loading -> item { CenteredLoadingRow() }
        is Loadable.Failed -> item {
            ErrorMessage(episodes.error, onRetry = onRetryEpisodes, modifier = Modifier.fillMaxWidth())
        }
        is Loadable.Ready -> if (episodes.value.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.detail_no_episodes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontalPadding),
                )
            }
        } else {
            items(episodes.value, key = { it.number }) { episode ->
                EpisodeRow(episode, horizontalPadding, downloadOf?.invoke(episode.number), progressOf[episode.number] ?: WatchProgress.NotWatched, focusFor?.invoke(episode.number)) { onPlay(selectedSeason ?: 1, episode.number) }
            }
        }
    }
}

/** Geniş ekranda tüm ekranı kaplayan arka plan: solda koyu geçiş (yazı okunur), sağda görsel görünür. */
@Composable
private fun WideBackdrop(path: String?) {
    val background = MaterialTheme.colorScheme.background
    val smaller = com.kaan.play.ui.theme.LocalPlayPerformancePolicy.current.useSmallerPosters
    Box(Modifier.fillMaxSize()) {
        TmdbImages.url(path, TmdbImages.backdropSize(smaller))?.let {
            AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, alignment = Alignment.CenterEnd, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to background, 0.45f to background.copy(alpha = 0.94f), 1f to background.copy(alpha = 0.3f))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.65f to Color.Transparent, 1f to background)))
    }
}

/** En çok 3 tür: "Aksiyon · Macera · Bilim Kurgu". */
@Composable
private fun genreLine(detail: MediaDetail): String? {
    if (detail.genres.isEmpty()) return null
    return detail.genres.take(3).reduce { acc, s -> stringResource(R.string.dot_join, acc, s) }
}

/** Yıl · süre (biliniyorsa). */
@Composable
private fun yearRuntimeLine(detail: MediaDetail): String? {
    val parts = buildList {
        detail.summary.year?.let { add(it.toString()) }
        detail.runtimeMinutes?.let { add(formatRuntime(it)) }
    }
    if (parts.isEmpty()) return null
    return parts.reduce { acc, s -> stringResource(R.string.dot_join, acc, s) }
}

@Composable
private fun formatRuntime(minutes: Int): String =
    if (minutes >= 60) stringResource(R.string.runtime_hours_minutes, minutes / 60, minutes % 60)
    else stringResource(R.string.runtime_minutes, minutes)

/** Yuvarlak "daha fazla" düğmesi; menüde favori ekle/çıkar (durum kalp simgesinde görünür). */
@Composable
private fun MoreButton(
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onStartWatchParty: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedIconButton(onClick = { open = true }, modifier = Modifier.size(52.dp)) {
            Icon(PlayIcons.More, contentDescription = stringResource(R.string.detail_more))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(if (isFavorite) R.string.detail_favorite_remove else R.string.detail_favorite_add)) },
                leadingIcon = {
                    Icon(
                        imageVector = if (isFavorite) PlayIcons.HeartFilled else PlayIcons.Heart,
                        contentDescription = null,
                        tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                },
                onClick = { open = false; onToggleFavorite() },
            )
            if (onStartWatchParty != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.watch_party_start_button)) },
                    leadingIcon = {
                        Icon(
                            imageVector = PlayIcons.SubtitleSync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    onClick = { open = false; onStartWatchParty() },
                )
            }
        }
    }
}

@Composable
private fun SeasonPicker(
    seasons: List<SeasonInfo>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    focus: FocusRequester = remember { FocusRequester() },
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().height(52.dp).focusRequester(focus)) {
            Text(
                text = stringResource(R.string.detail_season, selected ?: seasons.firstOrNull()?.number ?: 1),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(PlayIcons.ChevronDown, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            seasons.forEach { s ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.detail_season, s.number)) },
                    onClick = { open = false; onSelect(s.number) },
                )
            }
        }
    }
}

@Composable
private fun EpisodeRow(episode: Episode, horizontalPadding: Dp, download: DownloadAction?, progress: WatchProgress, focus: FocusRequester?, onClick: () -> Unit) {
    // Satır (oynatır) ve sağındaki yuvarlak indir düğmesi kumandada ayrı ayrı odaklanır (Sağ tuşu düğmeye geçer).
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EpisodeCard(episode, Modifier.weight(1f).let { if (focus != null) it.focusRequester(focus) else it }, progress, onClick)
        download?.let { DetailDownloadButton(it, Modifier.size(48.dp)) }
    }
}

@Composable
private fun EpisodeCard(episode: Episode, modifier: Modifier, progress: WatchProgress, onClick: () -> Unit) {
    // TMDB adı yalnızca "1. Bölüm" gibi numaradan ibaretse ya da boşsa "1. Bölüm"; numara asla iki kez yazılmaz.
    val title = EpisodeTitles.displayName(episode.number, episode.name)
        ?.let { stringResource(R.string.detail_episode_title, episode.number, it) }
        ?: stringResource(R.string.detail_episode_fallback, episode.number)
    val shape = MaterialTheme.shapes.medium
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = null,
        modifier = modifier.focusRing(shape),
    ) {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .width(112.dp)
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surface),
            ) {
                TmdbImages.url(episode.stillPath, TmdbImages.Size.Still)?.let {
                    AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                episode.runtimeMinutes?.takeIf { it > 0 }?.let {
                    Text(formatRuntime(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (episode.overview.isNotBlank()) {
                    Text(
                        episode.overview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        EpisodeProgressLine(progress)
        }
    }
}

/**
 * Yuvarlak indir düğmesi (film: Oynat'ın yanında; dizi: bölüm satırının sağında). İndirilmemiş: aşağı ok; sürüyor:
 * ilerleme halkası; indirildi: tik; başarısız: hata renginde ok (dokununca yeniden). Dokununca kaynak listesi indirme
 * modunda açılır; sürerken ya da indirilmişken bir şey yapmaz (yönetim Kütüphane > İndirilenler'de).
 */
@Composable
private fun DetailDownloadButton(action: DownloadAction, modifier: Modifier = Modifier) {
    val label = stringResource(
        when (action.badge) {
            DownloadBadge.None, DownloadBadge.Failed -> R.string.download_action
            DownloadBadge.Active -> R.string.download_in_progress
            DownloadBadge.Done -> R.string.download_done
        },
    )
    OutlinedIconButton(
        onClick = { if (action.badge == DownloadBadge.None || action.badge == DownloadBadge.Failed) action.onClick() },
        modifier = modifier.semantics { contentDescription = label },
    ) {
        DownloadStateIcon(action.badge, action.fraction)
    }
}

@Composable
private fun CenteredLoadingRow() {
    Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
        androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
    }
}

/**
 * Oynatıcıdan (başka etkinlikten) dönünce kumanda odağını oynatılan bölümün satırına ya da Oynat düğmesine verir.
 * Dönüş algısı: oynatma başlatıldıktan sonra etkinlik durup yeniden öne gelirse (ON_STOP → ON_RESUME). Yalnızca
 * kumanda/klavye kipinde; dokunmatikte hiçbir şey yapılmaz. İlk açılıştaki odak ([rememberInitialFocus]) değişmez.
 */
@Composable
private fun ReturnFocusEffect(
    played: Pair<Int?, Int?>?,
    isSeries: Boolean,
    selectedSeason: Int?,
    episodeNumbers: List<Int>,
    listState: LazyListState,
    primaryFocus: FocusRequester,
    rowFocus: (Int) -> FocusRequester,
) {
    val owner = LocalLifecycleOwner.current
    val inputMode = LocalInputModeManager.current
    val latestPlayed by rememberUpdatedState(played)
    var away by remember { mutableStateOf(false) }
    var returns by remember { mutableStateOf(0) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && latestPlayed != null) away = true
            if (event == Lifecycle.Event.ON_RESUME && away) {
                away = false
                returns++
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val latestNumbers by rememberUpdatedState(episodeNumbers)
    val latestSeason by rememberUpdatedState(selectedSeason)
    LaunchedEffect(returns) {
        val last = latestPlayed
        if (returns == 0 || last == null || inputMode.inputMode != InputMode.Keyboard) return@LaunchedEffect
        val numbers = latestNumbers
        when (val target = DetailReturnFocusRules.target(isSeries, last.first, last.second, latestSeason, numbers)) {
            DetailReturnFocusRules.Target.Primary -> primaryFocus.requestWhenAttached()
            is DetailReturnFocusRules.Target.Episode -> {
                val index = DetailReturnFocusRules.lazyIndex(listState.layoutInfo.totalItemsCount, numbers.size, target.position)
                if (listState.layoutInfo.visibleItemsInfo.none { it.index == index }) listState.scrollToItem(index)
                rowFocus(numbers[target.position]).requestWhenAttached()
            }
        }
    }
}
