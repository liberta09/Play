package com.kaan.play.data.sync.local

import com.kaan.play.data.sync.LocalProfileSummary
import com.kaan.play.data.sync.LocalProfileTransfer
import com.kaan.play.data.sync.PluginStateTransfer
import com.kaan.play.data.sync.SourceTransferItem
import kotlinx.serialization.Serializable

/** Bu cihazın bulutta en son gördüğü/yazdığı durum: yerelde henüz yüklenmemiş değişiklik buna bakılarak bulunur. */
@Serializable
data class CloudBaseline(
    val sources: List<SourceTransferItem> = emptyList(),
    val profiles: List<LocalProfileSummary> = emptyList(),
) {
    companion object {
        fun of(transfer: LocalProfileTransfer) =
            CloudBaseline(transfer.sources, transfer.profiles.map(LocalSyncMerge::forTransfer))
    }
}

/**
 * Alan bazında üç yönlü birleştirme (Android'siz, birim testli): alan son eşitlemeden beri bu cihazda değiştiyse yerel
 * değer, değişmediyse bulutun değeri geçerlidir. Bulut kaydının daha yeni olması yüklenmemiş yerel değişikliği ezmez.
 *
 * Son eşitlemede olmayan kaynak/eklenti için başlangıç değeri kurulumdaki varsayılandır (açık, ayarsız).
 */
object SourceStateMerge {

    fun merge(base: SourceTransferItem?, local: SourceTransferItem, remote: SourceTransferItem): SourceTransferItem {
        val basePlugins = base?.plugins.orEmpty().associateBy { it.pluginId }
        val localPlugins = local.plugins.associateBy { it.pluginId }
        val remoteIds = remote.plugins.mapTo(HashSet()) { it.pluginId }
        val plugins = remote.plugins.map { theirs ->
            val mine = localPlugins[theirs.pluginId] ?: return@map theirs
            val before = basePlugins[theirs.pluginId] ?: PluginStateTransfer(theirs.pluginId, enabled = true)
            PluginStateTransfer(
                pluginId = theirs.pluginId,
                enabled = pick(before.enabled, mine.enabled, theirs.enabled),
                settings = mergeMap(before.settings, mine.settings, theirs.settings),
            )
        } + local.plugins.filter { it.pluginId !in remoteIds }
        return remote.copy(
            enabled = pick(base?.enabled ?: true, local.enabled, remote.enabled),
            plugins = plugins,
            disabledCatalogs = mergeSet(
                base?.disabledCatalogs.orEmpty().toSet(), local.disabledCatalogs.toSet(), remote.disabledCatalogs.toSet(),
            ).sorted(),
        )
    }

    /** Profilin ad/simge/çocuk/gizli alanları; [base] yoksa bulut geçerlidir. PIN ve kod çağırana aittir. */
    fun mergeProfile(base: LocalProfileSummary?, local: LocalProfileSummary, remote: LocalProfileSummary): LocalProfileSummary {
        if (base == null) return remote
        return remote.copy(
            name = pick(base.name, local.name, remote.name),
            avatar = pick(base.avatar, local.avatar, remote.avatar),
            isChild = pick(base.isChild, local.isChild, remote.isChild),
            isHidden = pick(base.isHidden, local.isHidden, remote.isHidden),
        )
    }

    private fun <T> pick(base: T, local: T, remote: T): T = if (local != base) local else remote

    private fun <V : Any> mergeMap(base: Map<String, V>, local: Map<String, V>, remote: Map<String, V>): Map<String, V> =
        (remote.keys + local.keys)
            .mapNotNull { key -> pick(base[key], local[key], remote[key])?.let { key to it } }
            .toMap()

    private fun mergeSet(base: Set<String>, local: Set<String>, remote: Set<String>): Set<String> =
        remote + (local - base) - (base - local)
}
