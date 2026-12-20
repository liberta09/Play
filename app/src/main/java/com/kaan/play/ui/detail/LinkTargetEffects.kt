package com.kaan.play.ui.detail

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import com.kaan.play.data.link.OpenLink
import com.kaan.play.data.link.OpenLinkParser
import com.kaan.play.data.model.MediaType
import com.kaan.play.ui.tv.requestWhenAttached
import com.kaan.play.ui.rememberContainer

/**
 * `play://open?…&s=&e=` ile açılan dizi Detay'ının hedefi. Bu Detay (aynı tür + kimlik) için bırakılmışsa bir kez alınır ve
 * sıfırlanır; başka içerikse dokunulmaz (null döner).
 */
@Composable
internal fun rememberLinkTarget(type: MediaType, id: Int): OpenLink? {
    val container = rememberContainer()
    return remember(type, id) {
        val pending = container.pendingDetailEpisode.value
        if (pending != null && pending.type == type && pending.tmdbId == id && type == MediaType.Tv) {
            container.pendingDetailEpisode.value = null
            pending
        } else {
            null
        }
    }
}

/** Detay hazır olunca bağlantıdaki sezon dizide varsa seçilir; yoksa Detay her zamanki gibi ilk sezonda kalır. */
@Composable
internal fun LinkSeasonEffect(link: OpenLink?, seasons: List<Int>?, onSelectSeason: (Int) -> Unit) {
    LaunchedEffect(link, seasons != null) {
        if (link == null || seasons == null) return@LaunchedEffect
        OpenLinkParser.seasonToSelect(seasons, link.season)?.let(onSelectSeason)
    }
}

/**
 * Bağlantıdaki sezon seçili ve bölümleri yüklenmişken bölüm listede varsa listeyi o satıra kaydırır; kumanda/klavye kipinde
 * odağı da o satıra verir. Bir kez çalışır; oynatma başlatmaz.
 */
@Composable
internal fun LinkEpisodeEffect(
    link: OpenLink?,
    selectedSeason: Int?,
    episodeNumbers: List<Int>,
    listState: LazyListState,
    rowFocus: (Int) -> FocusRequester,
) {
    val inputMode = LocalInputModeManager.current
    var done by remember(link) { mutableStateOf(false) }
    LaunchedEffect(link, selectedSeason, episodeNumbers) {
        if (done || link == null || link.season != selectedSeason) return@LaunchedEffect
        val position = episodeNumbers.indexOf(link.episode ?: return@LaunchedEffect)
        if (position < 0) return@LaunchedEffect
        done = true
        val index = DetailReturnFocusRules.lazyIndex(listState.layoutInfo.totalItemsCount, episodeNumbers.size, position)
        // Üstteki satıra kaydırılır: hedef satır üst çubuğun (geri düğmesi, karartma) altında kalmaz.
        listState.scrollToItem((index - 1).coerceAtLeast(0))
        if (inputMode.inputMode == InputMode.Keyboard) rowFocus(episodeNumbers[position]).requestWhenAttached()
    }
}
