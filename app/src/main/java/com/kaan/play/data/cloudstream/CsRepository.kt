package com.kaan.play.data.cloudstream

import android.util.Log
import com.lagradost.cloudstream3.MainAPI
import com.kaan.play.data.addon.AddonException
import com.kaan.play.data.addon.AddonException.Kind
import com.kaan.play.data.addon.ManifestFetcher
import com.kaan.play.data.db.AddonDao
import com.kaan.play.data.db.AddonEntity
import com.kaan.play.data.db.AddonType
import com.kaan.play.data.db.PluginDao
import com.kaan.play.data.db.PluginEntity
import com.kaan.play.data.plugin.PluginUpdateRules
import com.kaan.play.data.plugin.RepoInstallPolicy
import com.kaan.play.data.net.PlayJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "PlayCs"
/** Eklenti güncelleme günlüğü: yalnızca eklenti/depo adları ve sayılar; adres yazılmaz. */
private const val UPDATE_TAG = "PlayUpdate"

/** Kurulu bir CloudStream deposu özeti. */
data class CsRepo(
    val id: Long,
    val sourceUrl: String,
    val name: String,
    val description: String?,
    val addedAt: Long,
    val pluginCount: Int,
)

/** Kurulu tek bir CS eklentisi. Yeni depolarda [enabled] varsayılan olarak açıktır. */
data class InstalledCsPlugin(
    val id: Long,
    val repoId: Long,
    val pluginId: String,     // internalName
    val name: String,
    val version: String?,
    val description: String?,
    val language: String,
    val tvTypes: List<String>,
    val enabled: Boolean,
)

data class CsRepoAdded(val repo: CsRepo, val installed: Int, val skipped: Int)

/**
 * Bir CloudStream deposunun güncelleme planı ([CsRepository.checkForUpdates]); adlar arayüz içindir.
 * Değişen = sürüm arttı ya da `fileHash` yerel özetten farklı; eklenen = yeni internalName; kaldırılan = artık listede yok.
 */
class CsUpdatePlan(
    val repoId: Long,
    val repoName: String,
    val changed: List<String>,
    val added: List<String>,
    val removed: List<String>,
    internal val changedEntries: List<CsPluginEntry>,
    internal val addedEntries: List<CsPluginEntry>,
    internal val removedIds: List<Long>,
    internal val subRepos: List<PluginRepoItem> = emptyList(),
) {
    val count: Int get() = changed.size + added.size + removed.size
    val isEmpty: Boolean get() = count == 0

    /** Kalkanlar olmadan aynı plan (otomatik güncelleme hiçbir eklentiyi silmez). */
    fun withoutRemovals() = CsUpdatePlan(
        repoId, repoName, changed, added, emptyList(), changedEntries, addedEntries, emptyList(), subRepos,
    )
}

/** [CsRepository.applyUpdate] sonucu. [codeReplaced] true ise yeni kodun yüklenmesi için uygulama yeniden başlatılmalıdır. */
data class CsUpdateResult(val updated: Int, val skipped: Int, val codeReplaced: Boolean)

fun interface Cs3Downloader {
    suspend fun download(url: String, expectedHash: String, pluginId: Long): Cs3Contents
}

/**
 * CloudStream eklenti depolarının tek kapısı (Faz 3). Depo satırı `addons` tablosunda
 * ([AddonType.CLOUDSTREAM_REPO]), eklentiler `plugins` tablosunda durur.
 * DEX dosyaları [CsDexStore] üzerinden `filesDir/cloudstream/` içinde saklanır.
 */
class CsRepository(
    private val addonDao: AddonDao,
    private val pluginDao: PluginDao,
    private val fetcher: ManifestFetcher,
    private val httpClient: OkHttpClient,
    private val store: CsDexStore,
    private val loader: PluginDexLoader,
    private val clock: () -> Long = System::currentTimeMillis,
    private val parallelDownloads: Int = 2,
    private val cs3Downloader: Cs3Downloader = Cs3Downloader { url, hash, id ->
        downloadCs3(url, hash, httpClient, store, id)
    },
    private val ownershipStore: SubRepoOwnershipStore? = null,
    private val onSubReposDiscovered: ((parentUrl: String, subRepos: List<PluginRepoItem>) -> Unit)? = null,
) {

    val repos: Flow<List<CsRepo>> = combine(
        addonDao.observeOfType(AddonType.CLOUDSTREAM_REPO),
        pluginDao.observeAll(),
    ) { rows, plugins ->
        val counts = plugins.groupingBy { it.repoId }.eachCount()
        rows.map { it.toCsRepo(counts[it.id] ?: 0) }
    }

    /** Geçici dosya kimlikleri: paralel indirmelerde çakışmasın diye artan sayaç (satır kimliklerinden çok büyük). */
    private val tempIds = AtomicLong(System.nanoTime())
    private fun nextTempId(): Long = tempIds.incrementAndGet()

    val plugins: Flow<List<InstalledCsPlugin>> =
        pluginDao.observeOfType(AddonType.CLOUDSTREAM_REPO)
            .map { rows -> rows.map { it.toInstalled() } }

    // ---------------------------------------------------------------------------
    // Ekle
    // ---------------------------------------------------------------------------

    /**
     * Zaten indirilmiş [raw] repo.json içeriğinden depoyu kurar.
     * Her CS eklentisi indirilip DEX ayıklanır; başarısızlar atlanır.
     * @throws AddonException
     */
    suspend fun addFetched(url: String, raw: String, recordManual: Boolean = true): CsRepoAdded {
        if (addonDao.countBySourceUrl(url) > 0) throw AddonException(Kind.AlreadyAdded)
        val root = CsRepoManifestParser.parseRoot(raw, baseUrl = url)

        // pluginLists adreslerinden eklenti listelerini (ve varsa gömülü alt depo manifestlerini) paralel indir
        val listsResult = fetchAllPluginLists(root.pluginLists, url)
        val allEntries = listsResult.entries
        val allSubRepos = (root.subRepos + listsResult.subRepos)
            .distinctBy { PluginRepoRequestRules.normalizeUrl(it.url) }
            .filter { PluginRepoRequestRules.normalizeUrl(it.url) != PluginRepoRequestRules.normalizeUrl(url) }
        if (allEntries.isEmpty() && allSubRepos.isEmpty()) throw AddonException(Kind.NoPlugins)

        // Depo satırını ekle
        val repoEntity = AddonEntity(
            type = AddonType.CLOUDSTREAM_REPO,
            sourceUrl = url,
            addonId = url,
            name = root.name,
            version = null,
            description = root.description,
            logoUrl = null,
            enabled = true,
            manifestJson = raw.take(8000), // manifest çok büyük olabilir
            addedAt = clock(),
        )
        val repoId = addonDao.insert(repoEntity)
        if (repoId == -1L) throw AddonException(Kind.AlreadyAdded)

        // .cs3 dosyalarını paralel indir
        val downloads = if (allEntries.isNotEmpty()) downloadAll(allEntries, repoId) else emptyList()
        val good = downloads.filter { it.success }
        val reasonCounts = downloads.filter { !it.success }.groupingBy { it.reason ?: "?" }.eachCount()
        if (reasonCounts.isNotEmpty()) {
            Log.d(TAG, "addFetched: atlanan eklentiler $reasonCounts (toplam ${downloads.size}, başarılı ${good.size})")
        }

        if (good.isEmpty() && allSubRepos.isEmpty()) {
            addonDao.delete(repoId)
            val first = downloads.firstOrNull()
            val detail = first?.let { "${it.entry.name}::${it.reason.orEmpty()}" }
            Log.d(TAG, "addFetched: tüm eklentiler başarısız (${downloads.size} denendi)")
            throw AddonException(Kind.PluginFileFailed, detail)
        }

        if (recordManual) {
            ownershipStore?.recordManual(url)
        }
        if (allSubRepos.isNotEmpty()) {
            onSubReposDiscovered?.invoke(url, allSubRepos)
        }

        return CsRepoAdded(
            repo = repoEntity.copy(id = repoId).toCsRepo(good.size),
            installed = good.size,
            skipped = downloads.size - good.size,
        )
    }

    /**
     * Doğrudan bir `.cs3` eklenti dosyasını tekil depo olarak kurar.
     * @throws AddonException
     */
    suspend fun addDirectCs3(url: String, recordManual: Boolean = true): CsRepoAdded {
        if (addonDao.countBySourceUrl(url) > 0) throw AddonException(Kind.AlreadyAdded)

        val tempId = nextTempId()
        val contents = cs3Downloader.download(url, "", tempId)

        val parsed = runCatching {
            PlayJson.parseToJsonElement(contents.pluginManifest) as? JsonObject
        }.getOrNull()

        val rawName = (parsed?.get("name") as? JsonPrimitive)?.content
        val rawInternalName = (parsed?.get("internalName") as? JsonPrimitive)?.content
        val rawVersion = (parsed?.get("version") as? JsonPrimitive)?.content
        val rawDesc = (parsed?.get("description") as? JsonPrimitive)?.content
        val rawTypes = runCatching {
            (parsed?.get("tvTypes") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }
        }.getOrNull() ?: emptyList()
        val rawLang = (parsed?.get("lang") as? JsonPrimitive)?.content ?: ""

        val filename = url.substringAfterLast('/')
        val pluginName = rawName?.takeIf { it.isNotBlank() } ?: filename.removeSuffix(".cs3")
        val internalName = rawInternalName?.takeIf { it.isNotBlank() } ?: pluginName

        val repoEntity = AddonEntity(
            type = AddonType.CLOUDSTREAM_REPO,
            sourceUrl = url,
            addonId = url,
            name = pluginName,
            version = rawVersion,
            description = rawDesc,
            logoUrl = null,
            enabled = true,
            manifestJson = contents.pluginManifest.take(8000),
            addedAt = clock(),
        )
        val repoId = addonDao.insert(repoEntity)
        if (repoId == -1L) {
            store.delete(tempId)
            throw AddonException(Kind.AlreadyAdded)
        }

        val pluginEntity = PluginEntity(
            repoId = repoId,
            pluginId = internalName,
            name = pluginName,
            version = rawVersion ?: "1",
            description = rawDesc,
            filename = filename,
            scriptUrl = url,
            supportedTypes = rawTypes.joinToString(","),
            contentLanguage = rawLang,
            hasSettings = false,
            sha256 = contents.sha256,
            sizeBytes = contents.sizeBytes,
            enabled = RepoInstallPolicy.initialPluginEnabled(AddonType.CLOUDSTREAM_REPO),
            installedAt = clock(),
        )
        val rowId = pluginDao.insert(pluginEntity)
        if (rowId == -1L) {
            store.delete(tempId)
            addonDao.delete(repoId)
            throw AddonException(Kind.AlreadyAdded)
        }

        val tmpDex = store.dexFile(tempId)
        val tmpMf = store.manifestFile(tempId)
        if (tmpDex.exists()) tmpDex.renameTo(store.dexFile(rowId))
        if (tmpMf.exists()) tmpMf.renameTo(store.manifestFile(rowId))
        store.setReadOnly(rowId)
        if (recordManual) {
            ownershipStore?.recordManual(url)
        }

        return CsRepoAdded(
            repo = repoEntity.copy(id = repoId).toCsRepo(1),
            installed = 1,
            skipped = 0,
        )
    }

    // ---------------------------------------------------------------------------
    // Güncelle
    // ---------------------------------------------------------------------------

    /**
     * Deponun eklenti listelerini yeniden indirip kurulu eklentilerle karşılaştırır ([PluginUpdateRules]).
     * Bir liste indirilemezse kaldırılan hesaplanmaz (yanlışlıkla silinmesin); hiçbiri indirilemezse hata.
     * Doğrudan `.cs3` deposunda dosya geçici olarak indirilip özeti karşılaştırılır, sonra silinir.
     * @throws AddonException depo/listeler indirilemez ya da bozuksa.
     */
    suspend fun checkForUpdates(repoId: Long): CsUpdatePlan {
        val repo = addonDao.byId(repoId) ?: throw AddonException(Kind.UnsupportedKind)
        val existing = pluginDao.ofRepo(repoId)
        if (existing.size == 1 && existing[0].scriptUrl == repo.sourceUrl) return checkDirect(repo, existing[0])

        val root = CsRepoManifestParser.parseRoot(fetcher.fetch(repo.sourceUrl), baseUrl = repo.sourceUrl)
        val lists = fetchAllPluginLists(root.pluginLists, repo.sourceUrl)
        if (root.pluginLists.isNotEmpty() && lists.failedLists == root.pluginLists.size) {
            throw AddonException(Kind.Network, "plugin lists")
        }
        val remoteByKey = lists.entries.associateBy { it.internalName }
        val byKey = existing.associateBy { it.pluginId }
        val diff = PluginUpdateRules.diff(
            locals = existing.map { PluginUpdateRules.Local(it.pluginId, it.version, it.sha256) },
            remotes = lists.entries.map {
                PluginUpdateRules.Remote(it.internalName, it.version.toString(), normalizeSha256(it.fileHash))
            },
            checkFileWhenNoHash = false,
        )
        val removed = if (lists.failedLists == 0) diff.removed.mapNotNull { byKey[it] } else emptyList()
        val changed = diff.changed.mapNotNull { remoteByKey[it] }
        val added = diff.added.mapNotNull { remoteByKey[it] }
        val subRepos = (root.subRepos + lists.subRepos)
            .distinctBy { PluginRepoRequestRules.normalizeUrl(it.url) }
            .filter { PluginRepoRequestRules.normalizeUrl(it.url) != PluginRepoRequestRules.normalizeUrl(repo.sourceUrl) }
        Log.d(UPDATE_TAG, "denetim: depo=${repo.name} değişen=${changed.size} yeni=${added.size} kalkan=${removed.size} " +
            "indirilemeyen_liste=${lists.failedLists}")
        return CsUpdatePlan(
            repoId = repoId,
            repoName = repo.name,
            changed = changed.map { it.name },
            added = added.map { it.name },
            removed = removed.map { it.name },
            changedEntries = changed,
            addedEntries = added,
            removedIds = removed.map { it.id },
            subRepos = subRepos,
        )
    }

    private suspend fun checkDirect(repo: AddonEntity, row: PluginEntity): CsUpdatePlan {
        val tempId = nextTempId()
        val contents = try {
            cs3Downloader.download(row.scriptUrl, "", tempId)
        } finally {
            store.delete(tempId)
        }
        val version = runCatching {
            ((PlayJson.parseToJsonElement(contents.pluginManifest) as? JsonObject)?.get("version") as? JsonPrimitive)?.content
        }.getOrNull() ?: row.version
        val change = PluginUpdateRules.change(
            PluginUpdateRules.Local(row.pluginId, row.version, row.sha256),
            PluginUpdateRules.Remote(row.pluginId, version ?: "0", contents.sha256),
            checkFileWhenNoHash = false,
        )
        val changed = change == PluginUpdateRules.Change.VersionUp || change == PluginUpdateRules.Change.HashChanged
        val entry = CsPluginEntry(
            internalName = row.pluginId, name = row.name, url = row.scriptUrl,
            version = version?.toIntOrNull() ?: 1, apiVersion = 1,
            // Uygulamada aynı dosya beklenir: arada değişirse özet tutmaz, eski kod kalır.
            fileHash = contents.sha256, fileSize = contents.sizeBytes, authors = emptyList(),
            description = row.description, language = row.contentLanguage,
            tvTypes = row.supportedTypes.split(',').filter { it.isNotBlank() },
        )
        Log.d(UPDATE_TAG, "denetim: depo=${repo.name} (tek dosya) değişen=${if (changed) 1 else 0}")
        return CsUpdatePlan(
            repoId = repo.id,
            repoName = repo.name,
            changed = if (changed) listOf(row.name) else emptyList(),
            added = emptyList(),
            removed = emptyList(),
            changedEntries = if (changed) listOf(entry) else emptyList(),
            addedEntries = emptyList(),
            removedIds = emptyList(),
        )
    }

    /**
     * [checkForUpdates] planını uygular. Değişen eklenti önce geçici dosyaya indirilir, özeti doğrulanır, sonra eskisinin
     * yerine konur ([CsDexStore.replace]); indirme ya da doğrulama tutmazsa eski kod ve kayıt aynen kalır. Açık/kapalı durumu
     * korunur; yeniler [RepoInstallPolicy]'ye göre gelir; listeden kalkanlar silinir; yeni alt depolar onaya gönderilir.
     * Çalışan sağlayıcılar ([com.lagradost.cloudstream3.APIHolder]) değiştirilmez: yeni kod yeniden başlatınca yüklenir.
     */
    suspend fun applyUpdate(plan: CsUpdatePlan): CsUpdateResult {
        val repo = addonDao.byId(plan.repoId) ?: throw AddonException(Kind.UnsupportedKind)
        val existing = pluginDao.ofRepo(plan.repoId).associateBy { it.pluginId }
        var updated = 0
        var skipped = 0
        var replaced = false
        val gate = Semaphore(parallelDownloads)
        val results = coroutineScope {
            plan.changedEntries.mapNotNull { entry -> existing[entry.internalName]?.let { entry to it } }.map { (entry, row) ->
                async(Dispatchers.IO) { gate.withPermit { replaceOne(entry, row) } }
            }.awaitAll()
        }
        for (ok in results) if (ok) { updated++; replaced = true } else skipped++
        skipped += plan.changedEntries.count { it.internalName !in existing }

        val adds = if (plan.addedEntries.isNotEmpty()) downloadAll(plan.addedEntries, plan.repoId) else emptyList()
        updated += adds.count { it.success }
        skipped += adds.count { !it.success }

        for (id in plan.removedIds) {
            store.delete(id)
            pluginDao.delete(id)
            updated++
        }
        if (plan.subRepos.isNotEmpty()) onSubReposDiscovered?.invoke(repo.sourceUrl, plan.subRepos)
        Log.d(UPDATE_TAG, "uygulandı: depo=${repo.name} güncellenen=$updated atlanan=$skipped kod_değişti=$replaced")
        return CsUpdateResult(updated, skipped, replaced)
    }

    /** Tek eklentiyi güvenle yeniler; başarısızsa eski dosya ve kayıt aynen kalır. */
    private suspend fun replaceOne(entry: CsPluginEntry, row: PluginEntity): Boolean {
        val tempId = nextTempId()
        val contents = try {
            cs3Downloader.download(entry.url, entry.fileHash, tempId)
        } catch (e: Exception) {
            store.delete(tempId)
            val reason = (e as? AddonException)?.kind?.name ?: e.javaClass.simpleName
            Log.d(UPDATE_TAG, "atlandı: ${entry.name} neden=$reason (eski kod kaldı)")
            return false
        }
        if (!PluginUpdateRules.matchesExpected(normalizeSha256(entry.fileHash), contents.sha256) || !store.replace(tempId, row.id)) {
            store.delete(tempId)
            Log.d(UPDATE_TAG, "atlandı: ${entry.name} neden=yerine-konamadı (eski kod kaldı)")
            return false
        }
        val next = PluginUpdateRules.afterUpdate(
            PluginUpdateRules.Installed(row.enabled, row.version, row.sha256), entry.version.toString(), contents.sha256,
        )
        pluginDao.updateInfo(
            id = row.id, name = entry.name, version = next.version, description = entry.description,
            filename = entry.url.substringAfterLast('/'), scriptUrl = entry.url,
            supportedTypes = entry.tvTypes.joinToString(","), contentLanguage = entry.language, hasSettings = row.hasSettings,
            sha256 = next.sha256, sizeBytes = contents.sizeBytes,
        )
        Log.d(UPDATE_TAG, "güncellendi: ${entry.name} sürüm=${row.version}->${next.version}")
        return true
    }

    // ---------------------------------------------------------------------------
    // Kaldır
    // ---------------------------------------------------------------------------

    /** Bu depo kaldırılırken güvenle kaldırılabilecek alt depolar (ortak/elle eklenen hariç). */
    suspend fun removableSubRepos(parentRepo: CsRepo): List<CsRepo> =
        removableSubRepos(parentRepo.sourceUrl).map { it.toCsRepo(pluginDao.ofRepo(it.id).size) }

    /** [removableSubRepos] satırları (silme kaydı için adres ve eklenme anıyla). */
    suspend fun removableSubRepos(parentUrl: String): List<AddonEntity> {
        val ownership = ownershipStore ?: return emptyList()
        val allEntities = addonDao.observeOfType(AddonType.CLOUDSTREAM_REPO).first()
        val removableNorm = ownership.removableChildren(parentUrl, allEntities.map { it.sourceUrl })
        if (removableNorm.isEmpty()) return emptyList()
        return allEntities.filter { PluginRepoRequestRules.normalizeUrl(it.sourceUrl) in removableNorm }
    }

    suspend fun remove(repoId: Long, cascadeSubRepos: Boolean = false) {
        val targetEntity = addonDao.byId(repoId)
        val childEntities = if (cascadeSubRepos && targetEntity != null && ownershipStore != null) {
            val allEntities = addonDao.observeOfType(AddonType.CLOUDSTREAM_REPO).first()
            val removableNorm = ownershipStore.removableChildren(targetEntity.sourceUrl, allEntities.map { it.sourceUrl })
            allEntities.filter { PluginRepoRequestRules.normalizeUrl(it.sourceUrl) in removableNorm && it.id != repoId }
        } else {
            emptyList()
        }

        for (child in childEntities) {
            pluginDao.ofRepo(child.id).forEach { store.delete(it.id) }
            addonDao.delete(child.id)
        }
        pluginDao.ofRepo(repoId).forEach { store.delete(it.id) }
        addonDao.delete(repoId)

        if (targetEntity != null) {
            ownershipStore?.onRepoRemoved(
                removedRepoUrl = targetEntity.sourceUrl,
                deletedChildUrls = childEntities.mapTo(HashSet()) { it.sourceUrl },
            )
        }
    }

    // ---------------------------------------------------------------------------
    // Açık/kapalı
    // ---------------------------------------------------------------------------

    suspend fun setEnabled(pluginId: Long, enabled: Boolean) = pluginDao.setEnabled(pluginId, enabled)
    suspend fun setRepoEnabled(repoId: Long, enabled: Boolean) = pluginDao.setEnabledForRepo(repoId, enabled)
    suspend fun setAllEnabled(enabled: Boolean) = pluginDao.setAllEnabledOfType(AddonType.CLOUDSTREAM_REPO, enabled)

    // ---------------------------------------------------------------------------
    // Çalışma zamanı
    // ---------------------------------------------------------------------------

    /**
     * Açık eklentiler için [MainAPI] listesini döner.
     * Her çağrıda DEX'i [PathClassLoader] ile yükler (Android sınıf yükleyici önbelleği bunu ucuzlatır).
     */
    suspend fun loadApis(pluginRowId: Long, allowRedownload: Boolean = true): CsApiResult {
        val row = pluginDao.byId(pluginRowId) ?: run {
            val failure = CsApiResult.PluginRowMissing(pluginRowId)
            Log.w(TAG, formatCsLog(failure))
            return failure
        }
        if (row.pluginId.contains("traktsync", ignoreCase = true) ||
            row.name.contains("traktsync", ignoreCase = true) ||
            row.pluginId.contains("pltmustafa", ignoreCase = true)
        ) {
            Log.w(TAG, "Trakt eklentisi yuklenmedi (devre disi): ${row.pluginId}")
            return CsApiResult.LoadFailed("TraktSyncDisabled", row.pluginId)
        }
        val dexFile = store.dexFile(pluginRowId)
        if (!dexFile.exists()) {
            if (allowRedownload) {
                Log.w(TAG, "${row.pluginId}: DexFileMissing (tek seferlik yeniden indirme deneniyor)")
                val downloaded = try {
                    cs3Downloader.download(row.scriptUrl, row.sha256, pluginRowId)
                    dexFile.exists()
                } catch (e: Exception) {
                    false
                }
                if (downloaded) {
                    return loadApis(pluginRowId, allowRedownload = false)
                }
            }
            val failure = CsApiResult.DexFileMissing(row.pluginId)
            Log.w(TAG, formatCsLog(failure))
            return failure
        }
        val className = resolveMainClassName(store.readManifest(pluginRowId), row.pluginId)
        val result = loader.loadPlugin(dexFile, className, row.pluginId)
        if (result is CsApiResult.Failure) {
            Log.w(TAG, formatCsLog(result))
        }
        return result
    }

    suspend fun enabledPlugins(): List<InstalledCsPlugin> =
        pluginDao.enabledOfType(AddonType.CLOUDSTREAM_REPO).map { it.toInstalled() }

    // ---------------------------------------------------------------------------
    // İç yardımcılar
    // ---------------------------------------------------------------------------

    private class PluginListsResult(
        val entries: List<CsPluginEntry>,
        val subRepos: List<PluginRepoItem>,
        /** İndirilemeyen ya da çözümlenemeyen liste sayısı. */
        val failedLists: Int = 0,
    )

    private suspend fun fetchAllPluginLists(listUrls: List<String>, baseUrl: String): PluginListsResult {
        val entries = mutableListOf<CsPluginEntry>()
        val discoveredSubRepos = mutableListOf<PluginRepoItem>()
        var failed = 0
        for (listUrl in listUrls) {
            try {
                val raw = fetcher.fetch(listUrl)
                val parsed = CsRepoManifestParser.parsePluginList(raw, listUrl)
                if (parsed.isNotEmpty()) {
                    entries += parsed
                } else {
                    val nested = runCatching { CsRepoManifestParser.parseRoot(raw, baseUrl = listUrl) }.getOrNull()
                    if (nested != null) {
                        discoveredSubRepos += PluginRepoItem(name = nested.name, url = listUrl)
                        discoveredSubRepos += nested.subRepos
                    } else {
                        failed++
                        Log.d(TAG, "fetchAllPluginLists: boş/çözümlenemedi bytes=${raw.length}")
                    }
                }
            } catch (e: Exception) {
                failed++
                Log.d(TAG, "fetchAllPluginLists: indirilemedi ${e.javaClass.simpleName}")
            }
        }
        return PluginListsResult(
            entries = entries.distinctBy { it.internalName }.take(CsRepoManifestParser.MAX_PLUGINS),
            subRepos = discoveredSubRepos.distinctBy { PluginRepoRequestRules.normalizeUrl(it.url) },
            failedLists = failed,
        )
    }

    private class Dl(val entry: CsPluginEntry, val success: Boolean, val reason: String? = null)

    private suspend fun downloadAll(entries: List<CsPluginEntry>, repoId: Long): List<Dl> {
        val gate = Semaphore(parallelDownloads)
        return coroutineScope {
            entries.map { entry ->
                async(Dispatchers.IO) {
                    gate.withPermit { downloadOne(entry, repoId) }
                }
            }.awaitAll()
        }
    }

    private suspend fun downloadOne(entry: CsPluginEntry, repoId: Long): Dl {
        return try {
            // Geçici bir id ile geçici dosya yolu belirle; eklenti satırı eklendikten sonra gerçek id alınır.
            val tempId = nextTempId()
            val contents = cs3Downloader.download(entry.url, entry.fileHash, tempId)

            // Veritabanı satırını ekle
            val pluginEntity = PluginEntity(
                repoId = repoId,
                pluginId = entry.internalName,    // DEX'te yüklenecek sınıf adı
                name = entry.name,
                version = entry.version.toString(),
                description = entry.description,
                filename = entry.url.substringAfterLast('/'),
                scriptUrl = entry.url,
                supportedTypes = entry.tvTypes.joinToString(","),
                contentLanguage = entry.language,
                hasSettings = false,
                sha256 = contents.sha256,
                sizeBytes = contents.sizeBytes,
                enabled = RepoInstallPolicy.initialPluginEnabled(AddonType.CLOUDSTREAM_REPO),
                installedAt = clock(),
            )
            val rowId = pluginDao.insert(pluginEntity)
            if (rowId == -1L) {
                store.delete(tempId)
                Log.d(TAG, "downloadOne: ${entry.internalName} eklenemedi (zaten var/benzersizlik ihlali)")
                return Dl(entry, false, "db")
            }
            // Geçici dosyaları gerçek id ile yeniden adlandır
            val tmpDex = store.dexFile(tempId)
            val tmpMf = store.manifestFile(tempId)
            if (tmpDex.exists()) tmpDex.renameTo(store.dexFile(rowId))
            if (tmpMf.exists()) tmpMf.renameTo(store.manifestFile(rowId))
            store.setReadOnly(rowId)

            Dl(entry, true)
        } catch (e: AddonException) {
            Log.d(TAG, "downloadOne: ${entry.internalName} başarısız kind=${e.kind} detail=${e.detail}")
            val reason = when (e.kind) {
                Kind.Http -> "http:${e.detail.orEmpty()}"
                Kind.TooLarge -> "toolarge"
                Kind.Network -> "network"
                Kind.InvalidField -> if (e.detail?.startsWith("hash mismatch") == true) "hash" else "invalid"
                Kind.MissingField -> "invalid"
                else -> "invalid"
            }
            Dl(entry, false, reason)
        } catch (e: Exception) {
            Log.d(TAG, "downloadOne: ${entry.internalName} beklenmeyen hata ${e.javaClass.simpleName}: ${e.message}")
            Dl(entry, false, "invalid")
        }
    }

    private fun AddonEntity.toCsRepo(count: Int) = CsRepo(id, sourceUrl, name, description, addedAt, count)

    private fun PluginEntity.toInstalled() = InstalledCsPlugin(
        id = id, repoId = repoId, pluginId = pluginId, name = name,
        version = version, description = description,
        language = contentLanguage, tvTypes = supportedTypes.split(',').filter { it.isNotBlank() },
        enabled = enabled,
    )
}
