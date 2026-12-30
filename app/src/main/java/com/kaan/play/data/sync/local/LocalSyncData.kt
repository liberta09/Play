package com.kaan.play.data.sync.local

import com.kaan.play.data.db.AddonDao
import com.kaan.play.data.db.AddonEntity
import com.kaan.play.data.db.AddonType
import com.kaan.play.data.db.FavoriteDao
import com.kaan.play.data.db.PluginDao
import com.kaan.play.data.db.WatchHistoryDao
import com.kaan.play.data.model.MediaType
import com.kaan.play.data.plugin.PluginSettingsRepository
import com.kaan.play.data.plugin.SourceInstaller
import com.kaan.play.data.settings.SettingsRepository
import com.kaan.play.data.sync.FavoriteBackup
import com.kaan.play.data.sync.HistoryBackup
import com.kaan.play.data.sync.LocalProfileBackup
import com.kaan.play.data.sync.LocalProfileRepository
import com.kaan.play.data.sync.LocalProfileTransfer
import com.kaan.play.data.sync.LocalSyncBackup
import com.kaan.play.data.sync.PluginStateTransfer
import com.kaan.play.data.sync.SourceTransferItem
import com.kaan.play.data.sync.SyncDevice
import com.kaan.play.data.web.WebSiteRepository
import kotlinx.coroutines.flow.first

/**
 * Wi-Fi senkronizasyonunun uygulama verisiyle bağlantısı: bu cihazın anlık görüntüsünü çıkarır ([export]) ve
 * [LocalSyncMerge] planını yazar ([apply]). Eklenti **dosyaları** kopyalanmaz: onaylanan kaynak adresleri mevcut
 * [SourceInstaller] ile bu cihazda indirilir, sonra açık/kapalı durumları, ayarlar ve katalog anahtarları gönderenle
 * aynı yapılır ([install]).
 */
class LocalSyncData(
    private val profiles: LocalProfileRepository,
    private val backups: LocalSyncBackup,
    private val history: WatchHistoryDao,
    private val favorites: FavoriteDao,
    private val addonDao: AddonDao,
    private val pluginDao: PluginDao,
    private val pluginSettings: PluginSettingsRepository,
    private val settings: SettingsRepository,
    private val installer: SourceInstaller,
    private val webSites: WebSiteRepository,
    private val deviceName: String,
    private val records: SourceSyncRecords,
    private val remover: SourceRemover,
    /** İlk kurulumda kendiliğinden gelen addon adresleri: kullanıcı elle eklemedikçe eklenme anı bilinmiyor sayılır. */
    seededUrls: Collection<String>,
    /** Oynatıcı açıkken kaynak ve etkin profil kaldırılmaz; silme kaydı saklanır, kaldırma sonraki eşitlemede yapılır. */
    private val canRemove: () -> Boolean,
) : SyncDevice {

    private val seededKeys = seededUrls.mapTo(HashSet(), LocalSyncMerge::urlKey)

    private val migrator = ProfileDataMigrator(profiles, backups, history, favorites)

    private suspend fun userId(): String = profiles.userId.first().ifEmpty { "legacy-user" }

    override suspend fun activeProfileId(): String = profiles.id.first()

    suspend fun consolidateLocalDefaultProfiles() {
        profiles.consolidateDefaultProfiles()
        migrator.migrateAllPending(userId())
    }

    override suspend fun exportForMerge(): LocalProfileTransfer {
        val transfer = export()
        return transfer.copy(profiles = profiles.allProfiles())
    }

    override suspend fun export(): LocalProfileTransfer {
        consolidateLocalDefaultProfiles()
        profiles.ensureId()
        val uId = userId()
        val all = profiles.allProfiles()
        val libs = all.associate { p ->
            val backup = LocalProfileBackup(
                profileId = p.id,
                profileName = p.name,
                favorites = favorites.all(uId, p.id).map {
                    FavoriteBackup(it.tmdbId, it.type.name.lowercase(), it.title, it.posterPath, it.addedAt)
                },
                history = history.all(uId, p.id).map {
                    HistoryBackup(
                        tmdbId = it.tmdbId,
                        type = it.type.name.lowercase(),
                        season = it.season,
                        episode = it.episode,
                        positionMs = it.positionMs,
                        durationMs = it.durationMs,
                        lastWatchedAt = it.lastWatchedAt,
                        title = it.title,
                        posterPath = it.posterPath,
                        pluginId = it.pluginId,
                        dataUrl = it.dataUrl,
                        contentUrl = it.contentUrl,
                    )
                },
            )
            p.id to backup
        }
        val tombstones = profiles.allDeletedHistory()
        val favTombstones = profiles.allDeletedFavorites()
        return LocalSyncMerge.snapshot(all, libs, sources(), deviceName, tombstones, favTombstones, records.deleted.first(), profiles.allDeletedEpisodes(), profiles.allDeletedProfiles())
    }

    /** Tüm kaynaklar: Nuvio addon'ları (altyazı addon'ları dahil), Nuvio eklenti depoları, CloudStream depoları, web siteleri. */
    private suspend fun sources(): List<SourceTransferItem> {
        val disabled = settings.disabledCatalogs.first()
        val added = records.addedAt()
        return SYNCED_TYPES.flatMap { type -> addonDao.observeOfType(type).first() }
            .filter { LocalSyncFilterRules.isSyncableSource(it.sourceUrl, it.addonId) }
            .map { row ->
            val prefix = "${row.id}:"
            SourceTransferItem(
                type = row.type.name,
                sourceUrl = row.sourceUrl,
                enabled = row.enabled,
                name = row.name,
                plugins = pluginDao.ofRepo(row.id).map { p ->
                    PluginStateTransfer(p.pluginId, p.enabled, if (p.hasSettings) pluginSettings.get(p.id) else emptyMap())
                },
                disabledCatalogs = disabled.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }.sorted(),
                addedAt = addedAt(row, added),
            )
        }
    }

    private fun addedAt(row: AddonEntity, recorded: Map<String, Long>): Long {
        val key = LocalSyncMerge.urlKey(row.sourceUrl)
        return maxOf(recorded[key] ?: 0L, if (key in seededKeys) 0L else row.addedAt)
    }

    /**
     * Planı yazar: profiller, geçmiş + favoriler, silinen kaynaklar, (karşı esas ise) ortak kaynakların durumları.
     * [before] planın hesaplandığı yerel durumdur ([exportForMerge]); o andan beri değişen profil korunur.
     */
    override suspend fun apply(plan: LocalSyncPlan, before: LocalProfileTransfer) {
        val canRemove = canRemove()
        // Oynatılan içerik başka profile yazılmasın: etkin profil oynatıcı kapanana dek yerinde kalır (buluta yazılmaz).
        val playing = if (canRemove) null else before.profiles.firstOrNull { p -> p.id == activeProfileId() && plan.deletedProfiles.any { it.profileId == p.id } }
        profiles.replaceProfilesKeepingActive(plan.profiles + listOfNotNull(playing), plan.remappedProfileIds, before.profiles, plan.deletedProfiles)
        val uId = userId()
        val present = profiles.allProfiles().mapTo(HashSet()) { it.id }
        for ((profileId, library) in plan.libraries) {
            if (profileId !in present) continue // birleştirme sürerken silindi
            backups.mergeJsonFor(uId, profileId, LocalSyncMerge.encodeBackup(library)).getOrThrow()
        }
        if (plan.deletedHistory.isNotEmpty()) {
            profiles.saveDeletedHistory(plan.deletedHistory)
            for (item in plan.deletedHistory) {
                val profId = plan.remappedProfileIds[item.profileId] ?: item.profileId
                val existing = history.all(uId, profId)
                for (entity in existing) {
                    if (entity.tmdbId == item.tmdbId &&
                        entity.type.name.equals(item.type, ignoreCase = true) &&
                        entity.lastWatchedAt <= item.deletedAt) {
                        history.delete(uId, profId, entity.id)
                    }
                }
            }
        }
        profiles.saveDeletedEpisodes(plan.deletedEpisodes)
        for (item in profiles.allDeletedEpisodes()) {
            history.find(uId, item.profileId, item.tmdbId, MediaType.Tv, item.season, item.episode)
                ?.takeIf { it.lastWatchedAt <= item.deletedAt }
                ?.let { history.delete(uId, item.profileId, it.id) }
        }
        if (plan.deletedFavorites.isNotEmpty()) {
            profiles.saveDeletedFavorites(plan.deletedFavorites)
            for (item in plan.deletedFavorites) {
                val profId = plan.remappedProfileIds[item.profileId] ?: item.profileId
                val existing = favorites.all(uId, profId)
                val targetType = if (item.type.equals("tv", ignoreCase = true)) MediaType.Tv else MediaType.Movie
                for (entity in existing) {
                    if (entity.tmdbId == item.tmdbId &&
                        entity.type == targetType &&
                        entity.addedAt <= item.deletedAt) {
                        favorites.remove(uId, profId, entity.tmdbId, entity.type)
                    }
                }
            }
        }
        migrator.migrateAllPending(uId, plan.remappedProfileIds)
        clearDeletedProfiles(uId, present)
        records.applyMerged(plan)
        if (canRemove) {
            for (item in plan.removedSources) rowFor(item.sourceUrl)?.let { remover.removeSynced(it) }
        }
        for (item in plan.sourceStates) {
            rowFor(item.sourceUrl)?.let { applyState(it, item) }
        }
    }

    /** Kullanıcı profili sildi: silme kaydı tutulur, geçmişi ve favorileri de silinir. Son kalan profil silinmez. */
    suspend fun deleteProfile(profileId: String) {
        if (profiles.deleteProfile(profileId)) clearDeletedProfiles(userId(), profiles.allProfiles().mapTo(HashSet()) { it.id })
    }

    private suspend fun clearDeletedProfiles(userId: String, present: Set<String>) {
        for (item in profiles.allDeletedProfiles()) {
            if (item.profileId !in present) backups.clearProfile(userId, item.profileId)
        }
    }

    /** Onaylanan eksik kaynağı bu cihazda kurar ve durumlarını gönderenle aynı yapar. Başarısızsa false. */
    suspend fun install(item: SourceTransferItem): Boolean {
        val ok = try {
            if (item.type == AddonType.WEB_SITE.name) {
                webSites.add(item.name, item.sourceUrl)
            } else {
                installer.add(item.sourceUrl)
            }
            true
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        }
        val row = rowFor(item.sourceUrl) ?: return ok
        applyState(row, item)
        return true
    }

    /** Onay listesinde "Şimdi değil": otomatik eşitleme bu cihazda bir daha sormaz. */
    suspend fun snooze(items: List<SourceTransferItem>) = records.snooze(items.map { it.sourceUrl })

    /** Onay listesinde "Sil" (onaylandı): silme kaydı tutulur, kaynak eşitlenen her cihazdan kalkar. */
    suspend fun deleteEverywhere(item: SourceTransferItem) {
        val row = rowFor(item.sourceUrl)
        if (row != null) remover.removeByUser(row.id) else records.recordDeleted(item.sourceUrl, item.addedAt)
    }

    /** Bu cihazdaki sayılar (sonuç satırı için). */
    suspend fun counts(): Counts {
        val uId = userId()
        val all = profiles.allProfiles()
        return Counts(
            profiles = all.size,
            history = all.sumOf { history.all(uId, it.id).size },
            addons = addonDao.observeOfType(AddonType.NUVIO_ADDON).first().size,
            repos = addonDao.observeOfType(AddonType.NUVIO_PLUGIN_REPO).first().size +
                addonDao.observeOfType(AddonType.CLOUDSTREAM_REPO).first().size,
        )
    }

    data class Counts(val profiles: Int, val history: Int, val addons: Int, val repos: Int)

    private suspend fun rowFor(url: String): AddonEntity? {
        val key = LocalSyncMerge.urlKey(url)
        return SYNCED_TYPES.flatMap { addonDao.observeOfType(it).first() }.firstOrNull { LocalSyncMerge.urlKey(it.sourceUrl) == key }
    }

    /** Açık/kapalı, eklenti başına açık/kapalı + ayarlar, katalog anahtarları gönderenle aynı yapılır. */
    private suspend fun applyState(row: AddonEntity, item: SourceTransferItem) {
        if (row.enabled != item.enabled) addonDao.setEnabled(row.id, item.enabled)
        val wanted = item.plugins.associateBy { it.pluginId }
        for (plugin in pluginDao.ofRepo(row.id)) {
            val state = wanted[plugin.pluginId] ?: continue
            if (plugin.enabled != state.enabled) pluginDao.setEnabled(plugin.id, state.enabled)
            if (plugin.hasSettings) {
                val current = pluginSettings.get(plugin.id)
                if (current != state.settings) {
                    pluginSettings.clear(plugin.id)
                    for ((k, v) in state.settings) pluginSettings.set(plugin.id, k, v)
                }
            }
        }
        if (row.type == AddonType.NUVIO_ADDON) {
            val prefix = "${row.id}:"
            val current = settings.disabledCatalogs.first().filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }.toSet()
            val target = item.disabledCatalogs.toSet()
            for (key in current - target) setCatalog(row.id, key, enabled = true)
            for (key in target - current) setCatalog(row.id, key, enabled = false)
        }
    }

    /** [key] = `tür:katalogKimliği` (katalog kimliğinde ":" olabilir; tür olamaz). */
    private suspend fun setCatalog(addonId: Long, key: String, enabled: Boolean) {
        val type = key.substringBefore(':', missingDelimiterValue = "")
        val catalogId = key.substringAfter(':', missingDelimiterValue = "")
        if (type.isEmpty() || catalogId.isEmpty()) return
        settings.setCatalogEnabled(addonId, type, catalogId, enabled)
    }

    private companion object {
        val SYNCED_TYPES = listOf(AddonType.NUVIO_ADDON, AddonType.NUVIO_PLUGIN_REPO, AddonType.CLOUDSTREAM_REPO, AddonType.WEB_SITE)
    }
}
