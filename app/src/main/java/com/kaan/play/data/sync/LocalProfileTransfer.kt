package com.kaan.play.data.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class PluginStateTransfer(
    val pluginId: String,
    val enabled: Boolean,
    /** Eklentinin `hasSettings` değerleri (Wi-Fi senkronizasyonu). */
    val settings: Map<String, JsonElement> = emptyMap(),
)

@Serializable
data class SourceTransferItem(
    val type: String,
    val sourceUrl: String,
    val enabled: Boolean = true,
    val plugins: List<PluginStateTransfer> = emptyList(),
    /** Görünen ad ("Şunlar eklensin mi?" listesi ve web siteleri için). */
    val name: String = "",
    /** Addon'un kapalı katalogları: `tür:katalogKimliği` (satır kimliği cihaza özel olduğu için yazılmaz). */
    val disabledCatalogs: List<String> = emptyList(),
    /** Kullanıcının kaynağı eklediği an; 0 = bilinmiyor (1.4.3 ve öncesi ya da ilk kurulumda gelen addon). */
    val addedAt: Long = 0L,
)

/** Kullanıcının açıkça sildiği kaynak: eşitlenen her cihazdan kaldırılır (kural `SourceDeletionRules`). */
@Serializable
data class DeletedSourceItem(
    val sourceUrl: String = "",
    val deletedAt: Long = 0L,
)

@Serializable
data class DeletedHistoryItem(
    val userId: String = "",
    val profileId: String = "",
    val tmdbId: Int,
    val type: String, // "movie" veya "tv"
    val deletedAt: Long,
)

/**
 * Geçmişten tek başına silinen dizi bölümü. [DeletedHistoryItem]'dan ayrıdır: 1.4.3 oradaki "tv" kaydını tüm dizinin
 * silinmesi sayar, bu alanı ise tanımaz ve yok sayar.
 */
@Serializable
data class DeletedEpisodeItem(
    val profileId: String = "",
    val tmdbId: Int = 0,
    val season: Int = 0,
    val episode: Int = 0,
    val deletedAt: Long = 0L,
)

/** Kullanıcının açıkça sildiği profil: eşitlenen her cihazdan kalkar (kural `ProfileDeletionRules`). */
@Serializable
data class DeletedProfileItem(
    val profileId: String = "",
    val deletedAt: Long = 0L,
)

@Serializable
data class DeletedFavoriteItem(
    val userId: String = "",
    val profileId: String = "",
    val tmdbId: Int,
    val type: String, // "movie" veya "tv"
    val deletedAt: Long,
)

@Serializable
data class LocalProfileTransfer(
    val profiles: List<LocalProfileSummary> = emptyList(),
    val backups: Map<String, String> = emptyMap(), // profileId -> JSON of LocalProfileBackup
    val sources: List<SourceTransferItem> = emptyList(),
    val warnings: List<String> = emptyList(),
    /** Gönderen cihazın adı (Wi-Fi senkronizasyonu). */
    val deviceName: String = "",
    val deletedHistory: List<DeletedHistoryItem> = emptyList(),
    val deletedFavorites: List<DeletedFavoriteItem> = emptyList(),
    val deletedSources: List<DeletedSourceItem> = emptyList(),
    val deletedEpisodes: List<DeletedEpisodeItem> = emptyList(),
    val deletedProfiles: List<DeletedProfileItem> = emptyList(),
)
