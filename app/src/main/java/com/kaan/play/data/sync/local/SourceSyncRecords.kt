package com.kaan.play.data.sync.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.kaan.play.data.sync.DeletedSourceItem
import com.kaan.play.data.sync.LocalProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Kaynakların bu cihazdaki eşitleme kayıtları (`profile_sync` DataStore'u; Room şeması değişmez): silme kayıtları,
 * kullanıcının ekleme anları ve "Şimdi değil" denenler. Kurallar [SourceDeletionRules].
 */
class SourceSyncRecords(
    private val store: DataStore<Preferences>,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val deleted: Flow<List<DeletedSourceItem>> = store.data.map { it.deleted() }.distinctUntilChanged()

    suspend fun addedAt(): Map<String, Long> = store.data.first().added()

    /** Kullanıcı kaynağı sildi. [knownAddedAt] kaynağın bilinen eklenme anı (bilinmiyorsa 0). */
    suspend fun recordDeleted(url: String, knownAddedAt: Long) {
        if (url.isBlank() || !LocalSyncFilterRules.isSyncableSource(url)) return
        val key = LocalSyncMerge.urlKey(url)
        store.edit { prefs ->
            val added = prefs.added()
            val now = clock()
            val at = SourceDeletionRules.deletionTime(now, maxOf(knownAddedAt, added[key] ?: 0L))
            prefs[ADDED] = json.encodeToString(ADDED_SERIALIZER, added - key)
            prefs.save(SourceDeletionRules.effective(prefs.deleted() + DeletedSourceItem(url, at), emptyMap(), now))
        }
    }

    /** Kullanıcı kaynağı ekledi: önceki silme kaydı ve "Şimdi değil" kararı düşer. */
    suspend fun recordAdded(url: String) {
        if (!LocalSyncFilterRules.isSyncableSource(url)) return
        val key = LocalSyncMerge.urlKey(url)
        store.edit { prefs ->
            val (mine, others) = prefs.deleted().partition { LocalSyncMerge.urlKey(it.sourceUrl) == key }
            val at = SourceDeletionRules.additionTime(clock(), mine.maxOfOrNull { it.deletedAt } ?: 0L)
            prefs[ADDED] = json.encodeToString(ADDED_SERIALIZER, prefs.added() + (key to at))
            if (mine.isNotEmpty()) prefs.save(others)
            prefs[SNOOZED]?.let { prefs[SNOOZED] = it - key }
        }
    }

    /** Birleştirme sonucunu yazar; birleştirme sürerken kullanıcının yaptığı yeni silme/ekleme korunur. */
    suspend fun applyMerged(plan: LocalSyncPlan) {
        store.edit { prefs ->
            val added = prefs.added().toMutableMap()
            for ((key, at) in plan.sourceAddedAt) added[key] = maxOf(added[key] ?: 0L, at)
            val merged = SourceDeletionRules.effective(prefs.deleted() + plan.deletedSources, added, clock())
            merged.forEach { added.remove(LocalSyncMerge.urlKey(it.sourceUrl)) }
            prefs[ADDED] = json.encodeToString(ADDED_SERIALIZER, added)
            prefs.save(merged)
        }
    }

    suspend fun snoozed(): Set<String> = store.data.first()[SNOOZED].orEmpty()

    /** "Şimdi değil": otomatik eşitleme bu cihazda bu kaynakları bir daha sormaz. */
    suspend fun snooze(urls: Collection<String>) {
        if (urls.isEmpty()) return
        store.edit { it[SNOOZED] = it[SNOOZED].orEmpty() + urls.map(LocalSyncMerge::urlKey) }
    }

    /** Başka bir hesaba geçildiyse önceki hesabın kayıtları yeni hesapta silmeye yol açmasın diye atılır. */
    suspend fun useAccount(userId: String) {
        store.edit { prefs ->
            val previous = prefs[ACCOUNT]
            if (previous == userId) return@edit
            if (previous != null) {
                prefs.remove(DELETED)
                prefs.remove(ADDED)
                prefs.remove(SNOOZED)
                prefs.remove(LocalProfileRepository.DELETED_PROFILES)
            }
            prefs[ACCOUNT] = userId
        }
    }

    private fun Preferences.deleted(): List<DeletedSourceItem> = decode(this[DELETED], DELETED_SERIALIZER) ?: emptyList()

    private fun Preferences.added(): Map<String, Long> = decode(this[ADDED], ADDED_SERIALIZER) ?: emptyMap()

    private fun MutablePreferences.save(items: List<DeletedSourceItem>) {
        if (items.isEmpty()) remove(DELETED) else this[DELETED] = json.encodeToString(DELETED_SERIALIZER, items)
    }

    private fun <T> decode(raw: String?, serializer: KSerializer<T>): T? =
        raw?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }

    private companion object {
        val DELETED = stringPreferencesKey("sync_deleted_sources")
        val ADDED = stringPreferencesKey("sync_source_added_at")
        val SNOOZED = stringSetPreferencesKey("sync_snoozed_sources")
        val ACCOUNT = stringPreferencesKey("sync_sources_account")
        val DELETED_SERIALIZER = ListSerializer(DeletedSourceItem.serializer())
        val ADDED_SERIALIZER = MapSerializer(String.serializer(), Long.serializer())
    }
}
