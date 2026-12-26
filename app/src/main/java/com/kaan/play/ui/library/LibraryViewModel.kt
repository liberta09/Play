package com.kaan.play.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kaan.play.data.db.DownloadEntity
import com.kaan.play.data.db.FavoriteEntity
import com.kaan.play.data.db.WatchHistoryEntity
import com.kaan.play.data.download.DownloadCenter
import com.kaan.play.data.library.LibraryRepository
import com.kaan.play.data.settings.SettingsRepository
import com.kaan.play.data.sync.LocalProfileRepository
import com.kaan.play.data.watchlist.WatchListImportRules
import com.kaan.play.data.watchlist.WatchListReader
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(
    private val library: LibraryRepository,
    private val downloadCenter: DownloadCenter,
    settings: SettingsRepository,
    profiles: LocalProfileRepository,
    private val watchListReader: WatchListReader,
) : ViewModel() {

    private val watchListRefresh = MutableStateFlow(0)

    /**
     * Watch List: İzlenecekler. Yalnızca açık profil Watch List için seçilen profilse ([WatchListImportRules.visibleFor])
     * okunur; Watch List yoksa/eskiyse/hata verirse boş (sıra görünmez). Canlı okunur, veritabanına yazılmaz.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val watchList: StateFlow<List<WatchListImportRules.Item>> = combine(
        profiles.activeProfile.map { it?.id },
        profiles.watchListProfileId,
        watchListRefresh,
    ) { active, shared, _ -> WatchListImportRules.visibleFor(active, shared) }
        .mapLatest { visible -> if (visible) watchListReader.read().orEmpty() else emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Ekran öne gelince yeniden okunur (Watch List'te liste değişmiş olabilir). */
    fun refreshWatchList() {
        watchListRefresh.value++
    }

    /** null = henüz yüklenmedi (boş durum mesajı yanıp sönmesin). */
    val favorites: StateFlow<List<FavoriteEntity>?> =
        library.allFavorites.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val history: StateFlow<List<WatchHistoryEntity>?> =
        library.watchHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val downloads: StateFlow<List<DownloadEntity>?> =
        downloadCenter.rows.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Sıradaki indirmeler ağ koşulunu bekliyor mu? */
    val waitingForNetwork: StateFlow<Boolean> = downloadCenter.waitingForNetwork

    /** "Sadece Wi-Fi'de indir" açık mı? (Bekleyen indirmenin "Wi-Fi bekleniyor" mu "Bağlantı bekleniyor" mu dediğini belirler.) */
    val wifiOnly: StateFlow<Boolean> =
        settings.downloadWifiOnly.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.DEFAULT_DOWNLOAD_WIFI_ONLY)

    fun removeFavorite(favorite: FavoriteEntity) {
        viewModelScope.launch { library.removeFavorite(favorite.type, favorite.tmdbId) }
    }

    fun removeHistory(entry: WatchHistoryEntity) {
        viewModelScope.launch { library.removeHistory(entry.id) }
    }

    fun clearHistory() {
        viewModelScope.launch { library.clearHistory() }
    }

    fun pauseDownload(entry: DownloadEntity) = downloadCenter.pause(entry.id)

    fun resumeDownload(entry: DownloadEntity) = downloadCenter.resume(entry.id)

    fun removeDownload(entry: DownloadEntity) = downloadCenter.remove(entry.id)

    fun removeAllDownloads() = downloadCenter.removeAll()
}
