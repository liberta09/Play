package com.kaan.play.data.sync

import com.kaan.play.data.sync.local.LocalSyncMerge
import com.kaan.play.data.sync.local.ProfileDeletionRules
import com.kaan.play.data.watchlist.WatchedShareRules

import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class LocalProfileRepository(
    val store: DataStore<Preferences>,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val id: Flow<String> = store.data.map { it[ID] ?: "" }.distinctUntilChanged()
    val name: Flow<String> = store.data.map { it[NAME] ?: DEFAULT_NAME }.distinctUntilChanged()
    val userId: Flow<String> = store.data.map { it[USER_ID] ?: "" }.distinctUntilChanged()
    val syncCode: Flow<String> = store.data.map { it[SYNC_CODE] ?: "" }.distinctUntilChanged()
    val profileSetupComplete: Flow<Boolean> = store.data.map { it[PROFILE_SETUP_COMPLETE] ?: false }.distinctUntilChanged()

    val peerHost: Flow<String?> = store.data.map { it[PEER_HOST] }.distinctUntilChanged()
    val peerPort: Flow<Int?> = store.data.map { it[PEER_PORT] }.distinctUntilChanged()
    val peerCode: Flow<String?> = store.data.map { it[PEER_CODE] }.distinctUntilChanged()

    val profiles: Flow<List<LocalProfileSummary>> = store.data.map { prefs ->
        val raw = prefs[PROFILES] ?: ""
        decodeProfiles(raw)
    }.distinctUntilChanged()

    val activeProfile: Flow<LocalProfileSummary?> = store.data.map { prefs ->
        val curId = prefs[ID]
        val list = decodeProfiles(prefs[PROFILES] ?: "")
        if (curId.isNullOrEmpty()) list.firstOrNull() else list.firstOrNull { it.id == curId } ?: list.firstOrNull()
    }.distinctUntilChanged()

    /** Watch List'e izlenenleri verilen profil (null = Kapalı); kural [WatchedShareRules.effectiveProfile]. */
    val watchListProfileId: Flow<String?> = store.data.map { prefs ->
        WatchedShareRules.effectiveProfile(prefs[WATCHLIST_PROFILE], decodeProfiles(prefs[PROFILES] ?: "").map { it.id })
    }.distinctUntilChanged()

    suspend fun setWatchListProfile(profileId: String?) {
        store.edit { it[WATCHLIST_PROFILE] = profileId ?: WatchedShareRules.PROFILE_OFF }
    }

    /** Etkin profil başka cihazda silindi: kullanıcı yeniden profil seçene kadar profil seçme ekranı gösterilir. */
    val selectionRequired: Flow<Boolean> = store.data.map { it[SELECTION_REQUIRED] ?: false }.distinctUntilChanged()

    suspend fun allProfiles(): List<LocalProfileSummary> = profiles.first()

    suspend fun activeProfile(): LocalProfileSummary? = activeProfile.firstOrNull()

    suspend fun ensureUserId(): String {
        val current = userId.first()
        if (current.isNotEmpty()) return current
        val newId = UUID.randomUUID().toString()
        store.edit { it[USER_ID] = newId }
        return newId
    }

    suspend fun ensureId(): String {
        consolidateDefaultProfiles()
        val current = id.first()
        if (current.isNotEmpty()) return current
        val list = allProfiles()
        if (list.isNotEmpty()) {
            val first = list.first()
            setActiveProfile(first)
            return first.id
        }
        val defaultProfile = createProfile(name = DEFAULT_NAME, id = DEFAULT_ID)
        setActiveProfile(defaultProfile)
        return defaultProfile.id
    }

    suspend fun ensureSyncCode(): String {
        val current = syncCode.first()
        if (current.isNotEmpty()) return current
        val allowed = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val code = (1..6).map { allowed.random() }.joinToString("")
        store.edit { it[SYNC_CODE] = code }
        return code
    }

    suspend fun completeProfileSetup() {
        store.edit { it[PROFILE_SETUP_COMPLETE] = true }
    }

    suspend fun createProfile(
        name: String,
        avatar: String = "aurora",
        isChild: Boolean = false,
        pin: String? = null,
        id: String? = null,
    ): LocalProfileSummary {
        val candidateId = id ?: if (name == DEFAULT_NAME && pin.isNullOrEmpty() && !isChild) DEFAULT_ID else UUID.randomUUID().toString()
        val currentList = allProfiles()
        // Silinmiş "default" kimliği yeniden kullanılmaz: başka cihazdaki eski geçmişiyle birleşmesin.
        val used = currentList.map { it.id } + allDeletedProfiles().map { it.profileId }
        val newId = if (candidateId in used) UUID.randomUUID().toString() else candidateId
        val pinHash = pin?.takeIf { it.isNotEmpty() }?.let { hashPin(it) }
        val newProfile = LocalProfileSummary(
            id = newId,
            name = name,
            avatar = avatar,
            isChild = isChild,
            pinHash = pinHash,
            createdAt = if (id == null) clock() else 0L,
        )
        store.edit { prefs ->
            val list = decodeProfiles(prefs[PROFILES] ?: "").toMutableList()
            list.add(newProfile)
            prefs[PROFILES] = encodeProfiles(list)
            if (prefs[ID].isNullOrEmpty()) {
                prefs[ID] = newProfile.id
                prefs[NAME] = newProfile.name
            }
        }
        return newProfile
    }

    suspend fun setActiveProfile(profile: LocalProfileSummary) {
        store.edit { prefs ->
            prefs[ID] = profile.id
            prefs[NAME] = profile.name
        }
    }

    suspend fun selectProfile(profileId: String) {
        allProfiles().firstOrNull { it.id == profileId }?.let {
            setActiveProfile(it)
            store.edit { prefs -> prefs.remove(SELECTION_REQUIRED) }
        }
    }

    suspend fun setHidden(profileId: String, isHidden: Boolean) {
        setProfileHidden(profileId, isHidden)
    }

    suspend fun updateProfile(
        profileId: String,
        name: String,
        avatar: String,
        isChild: Boolean,
        pin: String?,
    ) {
        updateProfile(profileId) { current ->
            current.copy(
                name = name,
                avatar = avatar,
                isChild = isChild,
                pinHash = if (pin != null) (if (pin.isBlank()) null else hashPin(pin)) else current.pinHash,
            )
        }
    }

    suspend fun verifyPin(profileId: String, pin: String): Boolean {
        val prof = allProfiles().firstOrNull { it.id == profileId } ?: return false
        return verifyPin(prof, pin)
    }

    /** Kullanıcı profili sildi: silme kaydı eşitlemeyle her cihaza yayılır. Son kalan profil silinmez (false). */
    suspend fun deleteProfile(profileId: String): Boolean {
        var deleted = false
        store.edit { prefs ->
            val before = decodeProfiles(prefs[PROFILES] ?: "")
            val target = before.firstOrNull { it.id == profileId }
            if (target == null || before.size <= 1) return@edit
            deleted = true
            val list = before.filterNot { it.id == profileId }
            val now = clock()
            prefs[DELETED_PROFILES] = encodeDeletedProfiles(
                ProfileDeletionRules.effective(
                    decodeDeletedProfiles(prefs[DELETED_PROFILES]) + DeletedProfileItem(profileId, maxOf(now, target.createdAt + 1)),
                    emptyMap(),
                    now,
                ),
            )
            prefs[PROFILES] = encodeProfiles(list)
            val watchList = prefs[WATCHLIST_PROFILE]
            WatchedShareRules.storedAfterDelete(watchList, before.map { it.id }, profileId)
                ?.takeIf { it != watchList }
                ?.let { prefs[WATCHLIST_PROFILE] = it }
            val deletedHist = decodeDeletedHistory(prefs[DELETED_HISTORY] ?: "").filterNot { it.profileId == profileId }
            prefs[DELETED_HISTORY] = encodeDeletedHistory(deletedHist)
            prefs[DELETED_EPISODES] = encodeDeletedEpisodes(decodeDeletedEpisodes(prefs[DELETED_EPISODES]).filterNot { it.profileId == profileId })
            if (prefs[ID] == profileId) {
                val next = list.firstOrNull()
                if (next != null) {
                    prefs[ID] = next.id
                    prefs[NAME] = next.name
                } else {
                    prefs.remove(ID)
                    prefs.remove(NAME)
                }
            }
        }
        return deleted
    }

    suspend fun renameProfile(profileId: String, newName: String) {
        updateProfile(profileId) { it.copy(name = newName) }
        if (id.first() == profileId) {
            store.edit { it[NAME] = newName }
        }
    }

    suspend fun setProfileAvatar(profileId: String, avatar: String) {
        updateProfile(profileId) { it.copy(avatar = avatar) }
    }

    suspend fun setProfileChild(profileId: String, isChild: Boolean) {
        updateProfile(profileId) { it.copy(isChild = isChild) }
    }

    suspend fun setProfileHidden(profileId: String, isHidden: Boolean) {
        updateProfile(profileId) { it.copy(isHidden = isHidden) }
    }

    suspend fun setProfilePin(profileId: String, pin: String?) {
        val hash = pin?.takeIf { it.isNotEmpty() }?.let { hashPin(it) }
        updateProfile(profileId) { it.copy(pinHash = hash) }
    }

    suspend fun setName(name: String) {
        val curId = id.first()
        if (curId.isNotEmpty()) renameProfile(curId, name)
    }

    suspend fun setAvatar(avatar: String) {
        val curId = id.first()
        if (curId.isNotEmpty()) setProfileAvatar(curId, avatar)
    }

    suspend fun setChildProfile(isChild: Boolean) {
        val curId = id.first()
        if (curId.isNotEmpty()) setProfileChild(curId, isChild)
    }

    suspend fun setPin(pin: String?) {
        val curId = id.first()
        if (curId.isNotEmpty()) setProfilePin(curId, pin)
    }

    suspend fun updateActiveProfile(transform: (LocalProfileSummary) -> LocalProfileSummary) {
        val curId = id.first()
        if (curId.isNotEmpty()) updateProfile(curId, transform)
    }

    private suspend fun updateProfile(profileId: String, transform: (LocalProfileSummary) -> LocalProfileSummary) {
        store.edit { prefs ->
            val list = decodeProfiles(prefs[PROFILES] ?: "").map {
                if (it.id == profileId) transform(it) else it
            }
            prefs[PROFILES] = encodeProfiles(list)
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val cur = activeProfile() ?: return true
        return verifyPin(cur, pin)
    }

    fun verifyPin(profile: LocalProfileSummary, pin: String): Boolean {
        val hash = profile.pinHash ?: return true
        return verifyPinHash(hash, pin)
    }

    suspend fun isActiveAdmin(): Boolean {
        val cur = activeProfile() ?: return true
        return !cur.isChild && cur.pinHash == null
    }

    suspend fun setPeer(host: String, code: String, port: Int = 8080) {
        store.edit {
            it[PEER_HOST] = host
            it[PEER_CODE] = code
            it[PEER_PORT] = port
        }
    }

    suspend fun clearPeer() {
        store.edit {
            it.remove(PEER_HOST)
            it.remove(PEER_CODE)
            it.remove(PEER_PORT)
        }
    }

    suspend fun backup(profileId: String): String? {
        val raw = store.data.first()[BACKUPS] ?: return null
        val map = decodeBackups(raw)
        return map[profileId]
    }

    suspend fun saveBackup(profileId: String, backupJson: String) {
        store.edit { prefs ->
            val map = decodeBackups(prefs[BACKUPS] ?: "").toMutableMap()
            map[profileId] = backupJson
            prefs[BACKUPS] = encodeBackups(map)
        }
    }

    fun decodeDeletedHistory(raw: String): List<DeletedHistoryItem> =
        if (raw.isBlank()) emptyList()
        else runCatching { json.decodeFromString(DeletedHistoryListSerializer, raw) }.getOrDefault(emptyList())

    fun encodeDeletedHistory(items: List<DeletedHistoryItem>): String =
        json.encodeToString(DeletedHistoryListSerializer, items)

    suspend fun allDeletedHistory(): List<DeletedHistoryItem> {
        val raw = store.data.first()[DELETED_HISTORY] ?: return emptyList()
        return decodeDeletedHistory(raw)
    }

    suspend fun recordDeletedHistory(
        userId: String,
        profileId: String,
        tmdbId: Int,
        type: String,
        deletedAt: Long = System.currentTimeMillis(),
    ) = recordDeletedHistory(userId, profileId, listOf(tmdbId to type), deletedAt)

    /** Tek DataStore işleminde birden fazla içerik için silme kaydı (tombstone) yazar. */
    suspend fun recordDeletedHistory(
        userId: String,
        profileId: String,
        items: Collection<Pair<Int, String>>,
        deletedAt: Long = System.currentTimeMillis(),
    ) {
        if (items.isEmpty()) return
        store.edit { prefs ->
            val current = decodeDeletedHistory(prefs[DELETED_HISTORY] ?: "")
            val added = items
                .map { (tmdbId, type) -> tmdbId to type.lowercase() }
                .distinct()
                .map { (tmdbId, normalizedType) ->
                    DeletedHistoryItem(
                        userId = userId,
                        profileId = profileId,
                        tmdbId = tmdbId,
                        type = normalizedType,
                        deletedAt = deletedAt,
                    )
                }
            val updated = LocalSyncMerge.pruneDeletedHistory(current + added, nowMs = deletedAt)
            prefs[DELETED_HISTORY] = encodeDeletedHistory(updated)
        }
    }

    suspend fun saveDeletedHistory(items: List<DeletedHistoryItem>) {
        if (items.isEmpty()) return
        store.edit { prefs ->
            val current = decodeDeletedHistory(prefs[DELETED_HISTORY] ?: "")
            val updated = LocalSyncMerge.mergeDeletedHistory(current, items)
            prefs[DELETED_HISTORY] = encodeDeletedHistory(updated)
        }
    }

    private fun decodeDeletedEpisodes(raw: String?): List<DeletedEpisodeItem> =
        raw?.let { runCatching { json.decodeFromString(DeletedEpisodeListSerializer, it) }.getOrNull() }.orEmpty()

    private fun encodeDeletedEpisodes(items: List<DeletedEpisodeItem>): String = json.encodeToString(DeletedEpisodeListSerializer, items)

    suspend fun allDeletedEpisodes(): List<DeletedEpisodeItem> = decodeDeletedEpisodes(store.data.first()[DELETED_EPISODES])

    /** Silinen bölümlerin kayıtlarını ekler (kullanıcının silmesi ya da eşitlemeden gelen). */
    suspend fun saveDeletedEpisodes(items: List<DeletedEpisodeItem>) {
        if (items.isEmpty()) return
        store.edit { prefs ->
            prefs[DELETED_EPISODES] = encodeDeletedEpisodes(
                LocalSyncMerge.mergeDeletedEpisodes(decodeDeletedEpisodes(prefs[DELETED_EPISODES]), items, nowMs = clock()),
            )
        }
    }

    private fun decodeDeletedProfiles(raw: String?): List<DeletedProfileItem> =
        raw?.let { runCatching { json.decodeFromString(DeletedProfileListSerializer, it) }.getOrNull() }.orEmpty()

    private fun encodeDeletedProfiles(items: List<DeletedProfileItem>): String = json.encodeToString(DeletedProfileListSerializer, items)

    suspend fun allDeletedProfiles(): List<DeletedProfileItem> = decodeDeletedProfiles(store.data.first()[DELETED_PROFILES])

    fun decodeDeletedFavorites(raw: String): List<DeletedFavoriteItem> =
        if (raw.isBlank()) emptyList()
        else runCatching { json.decodeFromString(DeletedFavoriteListSerializer, raw) }.getOrDefault(emptyList())

    fun encodeDeletedFavorites(items: List<DeletedFavoriteItem>): String =
        json.encodeToString(DeletedFavoriteListSerializer, items)

    suspend fun allDeletedFavorites(): List<DeletedFavoriteItem> {
        val raw = store.data.first()[DELETED_FAVORITES] ?: return emptyList()
        return decodeDeletedFavorites(raw)
    }

    suspend fun recordDeletedFavorite(
        userId: String,
        profileId: String,
        tmdbId: Int,
        type: String,
        deletedAt: Long = System.currentTimeMillis(),
    ) = recordDeletedFavorites(userId, profileId, listOf(tmdbId to type), deletedAt)

    /** Tek DataStore işleminde birden fazla favori içerik için silme kaydı (tombstone) yazar. */
    suspend fun recordDeletedFavorites(
        userId: String,
        profileId: String,
        items: Collection<Pair<Int, String>>,
        deletedAt: Long = System.currentTimeMillis(),
    ) {
        if (items.isEmpty()) return
        store.edit { prefs ->
            val current = decodeDeletedFavorites(prefs[DELETED_FAVORITES] ?: "")
            val added = items
                .map { (tmdbId, type) -> tmdbId to type.lowercase() }
                .distinct()
                .map { (tmdbId, normalizedType) ->
                    DeletedFavoriteItem(
                        userId = userId,
                        profileId = profileId,
                        tmdbId = tmdbId,
                        type = normalizedType,
                        deletedAt = deletedAt,
                    )
                }
            val updated = LocalSyncMerge.pruneDeletedFavorites(current + added, nowMs = deletedAt)
            prefs[DELETED_FAVORITES] = encodeDeletedFavorites(updated)
        }
    }

    /** Favori yeniden eklendiğinde önceki tombstone kaydını kaldırır. */
    suspend fun removeDeletedFavorite(profileId: String, tmdbId: Int, type: String) {
        val normalizedType = type.lowercase()
        store.edit { prefs ->
            val current = decodeDeletedFavorites(prefs[DELETED_FAVORITES] ?: "")
            if (current.isEmpty()) return@edit
            val remaining = current.filterNot {
                it.profileId == profileId &&
                    it.tmdbId == tmdbId &&
                    it.type.equals(normalizedType, ignoreCase = true)
            }
            if (remaining.size != current.size) {
                if (remaining.isEmpty()) {
                    prefs.remove(DELETED_FAVORITES)
                } else {
                    prefs[DELETED_FAVORITES] = encodeDeletedFavorites(remaining)
                }
            }
        }
    }

    suspend fun saveDeletedFavorites(items: List<DeletedFavoriteItem>) {
        if (items.isEmpty()) return
        store.edit { prefs ->
            val current = decodeDeletedFavorites(prefs[DELETED_FAVORITES] ?: "")
            val updated = LocalSyncMerge.mergeDeletedFavorites(current, items)
            prefs[DELETED_FAVORITES] = encodeDeletedFavorites(updated)
        }
    }

    fun mergeProfileBackups(existing: String, incoming: String): String {
        val existingMap = decodeBackups(existing).toMutableMap()
        val incomingMap = decodeBackups(incoming)
        for ((k, v) in incomingMap) {
            existingMap[k] = v
        }
        return encodeBackups(existingMap)
    }

    suspend fun exportTransfer(
        extraSources: List<SourceTransferItem> = emptyList(),
        extraPlugins: List<PluginStateTransfer> = emptyList(),
    ): LocalProfileTransfer {
        val profs = allProfiles()
        val rawBackups = store.data.first()[BACKUPS] ?: ""
        val backupsMap = decodeBackups(rawBackups)
        return LocalProfileTransfer(
            profiles = profs,
            backups = backupsMap,
            sources = extraSources,
            warnings = emptyList(),
        )
    }

    suspend fun importTransfer(jsonStr: String): Boolean = runCatching {
        val transfer = decodeTransfer(jsonStr)
        store.edit { prefs ->
            prefs[PROFILES] = encodeProfiles(transfer.profiles)
            prefs[BACKUPS] = encodeBackups(transfer.backups)
            val first = transfer.profiles.firstOrNull()
            if (first != null) {
                prefs[ID] = first.id
                prefs[NAME] = first.name
            }
            prefs[PROFILE_SETUP_COMPLETE] = true
        }
        true
    }.getOrDefault(false)

    fun decodeTransfer(jsonStr: String): LocalProfileTransfer =
        json.decodeFromString(LocalProfileTransfer.serializer(), jsonStr)

    suspend fun resetForCloudAccountSwitch() {
        store.edit {
            it.remove(ID)
            it.remove(NAME)
            it.remove(PROFILES)
            it.remove(BACKUPS)
            it.remove(USER_ID)
            it.remove(PROFILE_SETUP_COMPLETE)
            it.remove(WATCHLIST_PROFILE)
        }
    }

    suspend fun resetProfilesForCloudImport(newProfiles: List<LocalProfileSummary>) {
        store.edit { prefs ->
            prefs[PROFILES] = encodeProfiles(newProfiles)
            val first = newProfiles.firstOrNull()
            if (first != null) {
                prefs[ID] = first.id
                prefs[NAME] = first.name
            }
            prefs[PROFILE_SETUP_COMPLETE] = true
        }
    }

    /** Wi-Fi senkronizasyonu: profil listesini değiştirir, etkin profil (varsa) değişmez; atılan kimlik korunan kimliğe geçer. */
    suspend fun replaceProfilesKeepingActive(
        mergedProfiles: List<LocalProfileSummary>,
        remappedIds: Map<String, String> = emptyMap(),
        /** Birleştirmenin başladığı andaki yerel liste; o andan beri yapılan değişiklik korunur. */
        expected: List<LocalProfileSummary> = emptyList(),
        /** Birleştirmenin geçerli saydığı profil silme kayıtları (iki taraf). */
        deletedProfiles: List<DeletedProfileItem> = emptyList(),
    ) {
        store.edit { prefs ->
            val current = decodeProfiles(prefs[PROFILES] ?: "")
            val newProfiles = LocalSyncMerge.reconcileProfiles(current, expected, mergedProfiles, remappedIds)
            prefs[PROFILES] = encodeProfiles(newProfiles)
            // Birleştirme sürerken burada silinenin kaydı korunur; yeniden oluşturulan/korunan profilinki düşer.
            val records = ProfileDeletionRules.effective(
                decodeDeletedProfiles(prefs[DELETED_PROFILES]) + deletedProfiles, newProfiles.associate { it.id to it.createdAt }, clock(),
            )
            if (records.isEmpty()) prefs.remove(DELETED_PROFILES) else prefs[DELETED_PROFILES] = encodeDeletedProfiles(records)
            val removed = current.map { it.id }.filter { id -> records.any { it.profileId == id } && newProfiles.none { it.id == id } }
            for (id in removed) {
                val watchList = prefs[WATCHLIST_PROFILE]
                WatchedShareRules.storedAfterDelete(watchList, current.map { it.id }, id)
                    ?.takeIf { it != watchList }
                    ?.let { prefs[WATCHLIST_PROFILE] = it }
            }
            // Etkin profil silindiyse başka bir profile (belki PIN'li ya da çocuk olmayan) sessizce geçilmez.
            if (prefs[ID] in removed) prefs[SELECTION_REQUIRED] = true
            val currentId = prefs[ID]
            val resolvedId = remappedIds[currentId] ?: currentId
            val active = newProfiles.firstOrNull { it.id == resolvedId }
            if (active != null) {
                prefs[ID] = active.id
                prefs[NAME] = active.name
            } else {
                newProfiles.firstOrNull()?.let {
                    prefs[ID] = it.id
                    prefs[NAME] = it.name
                }
            }
            if (remappedIds.isNotEmpty()) {
                remapWatchListProfile(prefs, remappedIds)
                val currentPending = decodeBackups(prefs[PENDING_REMAPS] ?: "").toMutableMap()
                for ((oldD, oldK) in currentPending.toMap()) {
                    remappedIds[oldK]?.let { currentPending[oldD] = it }
                }
                currentPending.putAll(remappedIds)
                prefs[PENDING_REMAPS] = encodeBackups(currentPending)
            }
        }
    }

    suspend fun consolidateDefaultProfiles(): com.kaan.play.data.sync.local.ProfileConsolidationResult? {
        val profs = allProfiles()
        val eligible = profs.filter { it.name == DEFAULT_NAME && !it.hasPin }
        if (eligible.size <= 1) return null

        val rawBackups = store.data.first()[BACKUPS] ?: ""
        val backupsMap = decodeBackups(rawBackups).mapValues {
            runCatching { json.decodeFromString(LocalProfileBackup.serializer(), it.value) }.getOrDefault(LocalProfileBackup())
        }
        val currentActiveId = id.first()

        val result = com.kaan.play.data.sync.local.LocalSyncMerge.consolidateProfiles(
            profiles = profs,
            libraries = backupsMap,
            activeProfileId = currentActiveId,
        )

        store.edit { prefs ->
            prefs[PROFILES] = encodeProfiles(result.profiles)
            val updatedBackups = result.libraries.mapValues { com.kaan.play.data.sync.local.LocalSyncMerge.encodeBackup(it.value) }
            prefs[BACKUPS] = encodeBackups(updatedBackups)
            val newActive = result.activeProfileId ?: result.profiles.firstOrNull()?.id
            if (newActive != null) {
                prefs[ID] = newActive
                result.profiles.firstOrNull { it.id == newActive }?.let {
                    prefs[NAME] = it.name
                }
            }
            if (result.remappedIds.isNotEmpty()) {
                remapWatchListProfile(prefs, result.remappedIds)
                val currentPending = decodeBackups(prefs[PENDING_REMAPS] ?: "").toMutableMap()
                for ((oldD, oldK) in currentPending.toMap()) {
                    result.remappedIds[oldK]?.let { currentPending[oldD] = it }
                }
                currentPending.putAll(result.remappedIds)
                prefs[PENDING_REMAPS] = encodeBackups(currentPending)
            }
        }
        return result
    }

    private fun remapWatchListProfile(prefs: androidx.datastore.preferences.core.MutablePreferences, remappedIds: Map<String, String>) {
        val stored = prefs[WATCHLIST_PROFILE] ?: return
        WatchedShareRules.remapStored(stored, remappedIds)?.let { prefs[WATCHLIST_PROFILE] = it }
    }

    suspend fun getPendingRemappedIds(): Map<String, String> {
        val raw = store.data.first()[PENDING_REMAPS] ?: return emptyMap()
        return decodeBackups(raw)
    }

    suspend fun recordPendingRemaps(remapped: Map<String, String>) {
        if (remapped.isEmpty()) return
        store.edit { prefs ->
            val existing = decodeBackups(prefs[PENDING_REMAPS] ?: "").toMutableMap()
            for ((oldD, oldK) in existing.toMap()) {
                val chained = remapped[oldK]
                if (chained != null) {
                    existing[oldD] = chained
                }
            }
            existing.putAll(remapped)
            prefs[PENDING_REMAPS] = encodeBackups(existing)
        }
    }

    suspend fun removePendingRemappedId(discardedId: String) {
        store.edit { prefs ->
            val existing = decodeBackups(prefs[PENDING_REMAPS] ?: "").toMutableMap()
            if (existing.remove(discardedId) != null) {
                if (existing.isEmpty()) {
                    prefs.remove(PENDING_REMAPS)
                } else {
                    prefs[PENDING_REMAPS] = encodeBackups(existing)
                }
            }
        }
    }

    private fun decodeProfiles(raw: String): List<LocalProfileSummary> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(SummaryListSerializer, raw)
        }.getOrDefault(emptyList())
    }

    private fun encodeProfiles(list: List<LocalProfileSummary>): String =
        json.encodeToString(SummaryListSerializer, list)

    private fun decodeBackups(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString(ProfileMapSerializer, raw)
        }.getOrDefault(emptyMap())
    }

    private fun encodeBackups(map: Map<String, String>): String =
        json.encodeToString(ProfileMapSerializer, map)

    private fun verifyPinHash(encoded: String, pin: String): Boolean {
        if (encoded.isBlank() || pin.isBlank()) return false
        if (encoded.startsWith("pbkdf2-sha256$")) {
            return runCatching {
                val parts = encoded.split("$")
                val iterations = parts[1].toInt()
                val salt = Base64.decode(parts[2], Base64.NO_WRAP)
                val expected = Base64.decode(parts[3], Base64.NO_WRAP)
                val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, expected.size * 8)
                val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                val actual = skf.generateSecret(spec).encoded
                spec.clearPassword()
                actual.contentEquals(expected)
            }.getOrDefault(false)
        } else {
            val md = MessageDigest.getInstance("SHA-256")
            val actual = md.digest(pin.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
            return actual.equals(encoded, ignoreCase = true)
        }
    }

    companion object {
        const val DEFAULT_NAME = "Varsayılan"
        const val DEFAULT_ID = "default"
        private val ID = stringPreferencesKey("sync_local_profile_id")
        private val NAME = stringPreferencesKey("sync_local_profile_name")
        private val PROFILES = stringPreferencesKey("sync_local_profiles")
        private val BACKUPS = stringPreferencesKey("sync_local_profile_backups")
        private val PENDING_REMAPS = stringPreferencesKey("sync_pending_remapped_profile_ids")
        private val USER_ID = stringPreferencesKey("sync_local_user_id")
        private val SYNC_CODE = stringPreferencesKey("sync_local_code")
        private val PROFILE_SETUP_COMPLETE = booleanPreferencesKey("sync_profile_setup_complete")
        private val PEER_HOST = stringPreferencesKey("sync_local_peer_host")
        private val PEER_PORT = intPreferencesKey("sync_local_peer_port")
        private val PEER_CODE = stringPreferencesKey("sync_local_peer_code")
        private val DELETED_HISTORY = stringPreferencesKey("sync_deleted_history")
        private val DELETED_EPISODES = stringPreferencesKey("sync_deleted_episodes")
        internal val DELETED_PROFILES = stringPreferencesKey("sync_deleted_profiles")
        private val SELECTION_REQUIRED = booleanPreferencesKey("sync_profile_selection_required")
        private val DELETED_FAVORITES = stringPreferencesKey("sync_deleted_favorites")
        /** Cihaza özel; senkron yüküne girmez. Yoksa varsayılan (ilk profil), [WatchedShareRules.PROFILE_OFF] = Kapalı. */
        private val WATCHLIST_PROFILE = stringPreferencesKey("watchlist_share_profile")

        private val SummaryListSerializer = ListSerializer(LocalProfileSummary.serializer())
        private val DeletedHistoryListSerializer = ListSerializer(DeletedHistoryItem.serializer())
        private val DeletedFavoriteListSerializer = ListSerializer(DeletedFavoriteItem.serializer())
        private val DeletedEpisodeListSerializer = ListSerializer(DeletedEpisodeItem.serializer())
        private val DeletedProfileListSerializer = ListSerializer(DeletedProfileItem.serializer())
        private val ProfileMapSerializer = MapSerializer(String.serializer(), String.serializer())

        fun hashPin(pin: String): String {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val spec = PBEKeySpec(pin.toCharArray(), salt, 210000, 256)
            val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val derived = skf.generateSecret(spec).encoded
            spec.clearPassword()
            val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
            val hashB64 = Base64.encodeToString(derived, Base64.NO_WRAP)
            return "pbkdf2-sha256$210000$$saltB64$$hashB64"
        }
    }
}
