package com.kaan.play.data.plugin

import android.util.Log
import com.kaan.play.data.addon.Addon
import com.kaan.play.data.addon.AddonException
import com.kaan.play.data.addon.AddonRepository
import com.kaan.play.data.cloudstream.CsRepo
import com.kaan.play.data.cloudstream.CsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Depo türü: pencerede adın yanında gösterilir (aynı adlı Nuvio ve CloudStream depoları karışmasın). */
enum class RepoKind { Nuvio, NuvioAddon, CloudStream }

/** Bir depoda (ya da addon'da) bulunan güncelleme; adlar pencerede listelenir. */
class PendingRepoUpdate(
    val repoName: String,
    val kind: RepoKind,
    val changed: List<String>,
    val added: List<String>,
    val removed: List<String>,
    internal val apply: suspend () -> UpdateOutcome,
) {
    /** Denetim anındaki uygulama kuşağı ([PluginUpdateEngine]); arada başka bir güncelleme uygulandıysa plan eskimiştir. */
    internal var generation: Long = -1
}

/** Bir deponun güncelleme sonucu; [codeReplaced] CloudStream kodu değiştiyse true (yeni kod yeniden başlatınca yüklenir). */
data class UpdateOutcome(val updated: Int, val skipped: Int, val codeReplaced: Boolean)

/** Denetlenecek tek öğe (Nuvio deposu, CloudStream deposu ya da adresle kurulan addon). */
class UpdateTarget(val key: String, val name: String, internal val check: suspend () -> PendingRepoUpdate?)

/** [PluginUpdater.checkAll] sonucu: bulunanlar, denetlenebilenlerin sayısı ve denetlenemeyenlerin adları. */
class UpdateCheckResult(val found: List<PendingRepoUpdate>, val checked: Int, val failed: List<String>)

/** [PluginUpdater.applyAll] sonucu. */
data class UpdateApplyResult(val updated: Int, val skipped: Int, val codeReplaced: Boolean)

/**
 * Eklenti güncellemesinin tek motoru (Kullanıcı kararı 2026-12-21 + otomatik güncelleme). Elle güncelleme
 * ([com.kaan.play.ui.addons.PluginUpdateViewModel]) ve açılıştaki otomatik güncelleme ([PluginAutoUpdater]) bunu kullanır.
 * Kurallar [PluginUpdateRules] (Nuvio, CloudStream) ve [com.kaan.play.data.addon.AddonManifestUpdateRules] (addon'lar).
 * Günlükte (`PlayUpdate`) yalnızca depo/eklenti adları ve sayılar; adres ve hata metni yazılmaz.
 */
class PluginUpdater(
    private val plugins: PluginRepository,
    private val csRepos: CsRepository,
    private val addons: AddonRepository,
) {

    /**
     * [removeMissing] false ise (otomatik güncelleme) depodan kalkan eklentiler plana girmez, yerinde kalır; yalnızca
     * değişenler güncellenir ve yeniler eklenir. Elle güncellemede (true) kalkanlar pencerede gösterilip onayla silinir.
     */
    fun nuvio(repo: PluginRepo, removeMissing: Boolean = true) = UpdateTarget(nuvioKey(repo.id), repo.name) {
        val checked = plugins.checkForUpdates(repo.id)
        log("denetim: depo=${repo.name} tür=nuvio değişen=${checked.changed.size} yeni=${checked.added.size} kalkan=${checked.removed.size} " +
            "denetlenemeyen=${checked.uncheckable.size}${keptNote(removeMissing, checked.removed.size)}")
        val p = if (removeMissing) checked else checked.copy(removed = emptyList(), removedIds = emptyList())
        if (p.isEmpty) null else PendingRepoUpdate(repo.name, RepoKind.Nuvio, p.changed, p.added, p.removed) {
            val r = plugins.applyUpdate(p)
            UpdateOutcome(r.updated, r.skipped, codeReplaced = false)
        }
    }

    /** [removeMissing] için bkz. [nuvio]. */
    fun cs(repo: CsRepo, removeMissing: Boolean = true) = UpdateTarget(csKey(repo.id), repo.name) {
        val checked = csRepos.checkForUpdates(repo.id)
        log("denetim: depo=${repo.name} tür=cloudstream değişen=${checked.changed.size} yeni=${checked.added.size} " +
            "kalkan=${checked.removed.size}${keptNote(removeMissing, checked.removed.size)}")
        val p = if (removeMissing) checked else checked.withoutRemovals()
        if (p.isEmpty) null else PendingRepoUpdate(repo.name, RepoKind.CloudStream, p.changed, p.added, p.removed) {
            val r = csRepos.applyUpdate(p)
            UpdateOutcome(r.updated, r.skipped, r.codeReplaced)
        }
    }

    fun addon(addon: Addon) = UpdateTarget(addonKey(addon.id), addon.manifest.name) {
        val p = addons.checkForUpdate(addon.id)
        log("denetim: depo=${addon.manifest.name} tür=addon değişen=${if (p == null) 0 else 1}")
        if (p == null) null else PendingRepoUpdate(p.name, RepoKind.NuvioAddon, listOf(p.name), emptyList(), emptyList()) {
            addons.applyUpdate(p)
            UpdateOutcome(updated = 1, skipped = 0, codeReplaced = false)
        }
    }

    /** "Tümünü denetle" sırası: adresle kurulan addon'lar, Nuvio depoları, CloudStream depoları. */
    fun targets(
        addonList: List<Addon>,
        nuvioRepos: List<PluginRepo>,
        cloudstreamRepos: List<CsRepo>,
        removeMissing: Boolean = true,
    ): List<UpdateTarget> =
        addonList.filter { it.sourceUrl.startsWith("http", ignoreCase = true) }.map(::addon) +
            nuvioRepos.map { nuvio(it, removeMissing) } + cloudstreamRepos.map { cs(it, removeMissing) }

    /** Otomatik güncelleme: kurulu her şey; hiçbir eklenti silinmez (kalkanlar yerinde kalır). */
    suspend fun autoTargets(): List<UpdateTarget> =
        targets(addons.updatableAddons(), plugins.repos.first(), csRepos.repos.first(), removeMissing = false)

    /** Tek öğe denetimi (depo kartındaki düğme); motordan geçer. Hata çağırana atılır (ileti gösterilsin). */
    suspend fun checkOne(target: UpdateTarget): PendingRepoUpdate? = PluginUpdateEngine.checkOne(target)

    suspend fun checkAll(targets: List<UpdateTarget>, beforeEach: suspend (index: Int) -> Unit = {}): UpdateCheckResult =
        PluginUpdateEngine.checkAll(targets, beforeEach)

    suspend fun applyAll(found: List<PendingRepoUpdate>, beforeEach: suspend (index: Int) -> Unit = {}): UpdateApplyResult =
        PluginUpdateEngine.applyAll(found, beforeEach)

    private fun keptNote(removeMissing: Boolean, removed: Int) = if (!removeMissing && removed > 0) " kalkan_korunur=$removed" else ""

    private fun log(message: String) {
        Log.i(TAG, message)
    }

    companion object {
        const val TAG = PluginUpdateEngine.TAG
        fun nuvioKey(id: Long) = "nuvio:$id"
        fun csKey(id: Long) = "cs:$id"
        fun addonKey(id: Long) = "addon:$id"
    }
}

/**
 * Denetleme ve uygulama döngüsü (Android'e yalnızca günlükle bağlı; birim testli). Elle ve otomatik güncelleme aynı
 * kilidi kullanır: iki güncelleme aynı anda dosya değiştirmez. Arada başka bir güncelleme uygulandıysa eski plan atlanır
 * (aynı eklenti iki kez eklenmesin).
 */
object PluginUpdateEngine {
    const val TAG = "PlayUpdate"

    private val lock = Mutex()

    @Volatile
    private var generation = 0L

    /**
     * Öğeleri sırayla denetler; birinin hatası diğerlerini durdurmaz. [beforeEach] her öğeden önce çağrılır
     * (ilerleme ya da otomatik güncellemede oynatma beklemesi için).
     */
    suspend fun checkAll(targets: List<UpdateTarget>, beforeEach: suspend (index: Int) -> Unit = {}): UpdateCheckResult {
        val found = ArrayList<PendingRepoUpdate>()
        val failed = ArrayList<String>()
        var checked = 0
        targets.forEachIndexed { i, t ->
            beforeEach(i)
            lock.withLock {
                try {
                    t.check()?.let { it.generation = generation; found += it }
                    checked++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log("denetlenemedi: depo=${t.name} neden=${reason(e)}")
                    failed += t.name
                }
            }
        }
        log("tümünü denetle: depo=${targets.size} güncelleme_olan=${found.size} denetlenemeyen=${failed.size} " +
            "eklenti_değişikliği=${found.sumOf { it.changed.size + it.added.size + it.removed.size }}")
        return UpdateCheckResult(found, checked, failed)
    }

    /**
     * Tek öğeyi denetler (kilit altında, denetim kuşağı damgalanır; böylece [applyAll] planı eski saymaz).
     * Hata yutulmaz, çağırana atılır.
     */
    suspend fun checkOne(target: UpdateTarget): PendingRepoUpdate? = lock.withLock {
        target.check()?.also { it.generation = generation }
    }

    /** Bulunanları uygular; birinin hatası diğerlerini durdurmaz, hata veren öğenin eski hâli kalır. */
    suspend fun applyAll(found: List<PendingRepoUpdate>, beforeEach: suspend (index: Int) -> Unit = {}): UpdateApplyResult {
        val outcomes = ArrayList<UpdateOutcome>()
        found.forEachIndexed { i, p ->
            beforeEach(i)
            lock.withLock {
                outcomes += if (p.generation != generation) {
                    log("atlandı: depo=${p.repoName} neden=eski-plan")
                    UpdateOutcome(0, 0, codeReplaced = false)
                } else {
                    try {
                        p.apply()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log("güncellenemedi: depo=${p.repoName} neden=${reason(e)}")
                        UpdateOutcome(0, p.changed.size + p.added.size, codeReplaced = false)
                    }
                }
            }
        }
        val result = UpdateApplyResult(outcomes.sumOf { it.updated }, outcomes.sumOf { it.skipped }, outcomes.any { it.codeReplaced })
        if (result.updated > 0) generation++
        log("güncelleme: depo=${found.size} güncellenen=${result.updated} atlanan=${result.skipped} kod_değişti=${result.codeReplaced}")
        return result
    }

    private fun reason(e: Exception) = (e as? AddonException)?.kind?.name ?: e.javaClass.simpleName

    private fun log(message: String) {
        Log.i(TAG, message)
    }
}
