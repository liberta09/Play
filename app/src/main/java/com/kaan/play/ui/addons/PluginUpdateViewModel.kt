package com.kaan.play.ui.addons

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kaan.play.data.addon.AddonException
import com.kaan.play.data.cloudstream.CsRepo
import com.kaan.play.data.cloudstream.CsRepository
import com.kaan.play.data.plugin.PluginRepo
import com.kaan.play.data.plugin.PluginRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "PlayUpdate"

/** Depo türü: pencerede adın yanında gösterilir (aynı adlı Nuvio ve CloudStream depoları karışmasın). */
enum class RepoKind { Nuvio, CloudStream }

/** Bir depoda bulunan güncelleme (Nuvio ya da CloudStream); adlar pencerede listelenir. */
class PendingRepoUpdate(
    val repoName: String,
    val kind: RepoKind,
    val changed: List<String>,
    val added: List<String>,
    val removed: List<String>,
    internal val apply: suspend () -> UpdateOutcome,
)

/** Bir deponun güncelleme sonucu; [codeReplaced] CloudStream kodu değiştiyse true (yeniden başlatma gerekir). */
data class UpdateOutcome(val updated: Int, val skipped: Int, val codeReplaced: Boolean)

/** Güncelleme denetiminin ya da işleminin sonucu (tek seferlik bildirim). */
sealed interface UpdateEvent {
    data object UpToDate : UpdateEvent
    data class Updated(val updated: Int, val skipped: Int) : UpdateEvent
    data class Failed(val error: AddonException) : UpdateEvent
    /** "Tümünü denetle"de denetlenemeyen depolar (ağ, bozuk manifest, 404); diğerleri yine gösterilir. */
    data class SomeFailed(val repoNames: List<String>) : UpdateEvent
}

/**
 * Eklenti depolarının güncellenmesi (Nuvio + CloudStream): tek depo denetimi, "Tümünü denetle" (depolar sırayla, tek pencere),
 * "Güncelle / Vazgeç" ve CloudStream kodu değiştiyse yeniden başlatma penceresi. Günlükte yalnızca depo/eklenti adları ve sayılar.
 */
class PluginUpdateViewModel(
    private val plugins: PluginRepository,
    private val csRepos: CsRepository,
) : ViewModel() {

    /** Denetlenen/güncellenen öğenin anahtarı ([nuvioKey], [csKey] ya da [ALL]); yoksa null. */
    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy.asStateFlow()

    /** "Tümünü denetle" ilerlemesi: (denetlenen, toplam); yoksa null. */
    private val _progress = MutableStateFlow<Pair<Int, Int>?>(null)
    val progress: StateFlow<Pair<Int, Int>?> = _progress.asStateFlow()

    private val _plan = MutableStateFlow<List<PendingRepoUpdate>?>(null)
    val plan: StateFlow<List<PendingRepoUpdate>?> = _plan.asStateFlow()

    private val _restartPrompt = MutableStateFlow(false)
    val restartPrompt: StateFlow<Boolean> = _restartPrompt.asStateFlow()

    private val _events = MutableSharedFlow<UpdateEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<UpdateEvent> = _events.asSharedFlow()

    private class Target(val key: String, val name: String, val check: suspend () -> PendingRepoUpdate?)

    private fun nuvio(repo: PluginRepo) = Target(nuvioKey(repo.id), repo.name) {
        val p = plugins.checkForUpdates(repo.id)
        log("denetim: depo=${repo.name} tür=nuvio değişen=${p.changed.size} yeni=${p.added.size} kalkan=${p.removed.size} " +
            "denetlenemeyen=${p.uncheckable.size}")
        if (p.isEmpty) null else PendingRepoUpdate(repo.name, RepoKind.Nuvio, p.changed, p.added, p.removed) {
            val r = plugins.applyUpdate(p)
            UpdateOutcome(r.updated, r.skipped, codeReplaced = false)
        }
    }

    private fun cs(repo: CsRepo) = Target(csKey(repo.id), repo.name) {
        val p = csRepos.checkForUpdates(repo.id)
        log("denetim: depo=${repo.name} tür=cloudstream değişen=${p.changed.size} yeni=${p.added.size} kalkan=${p.removed.size}")
        if (p.isEmpty) null else PendingRepoUpdate(repo.name, RepoKind.CloudStream, p.changed, p.added, p.removed) {
            val r = csRepos.applyUpdate(p)
            UpdateOutcome(r.updated, r.skipped, r.codeReplaced)
        }
    }

    fun check(repo: PluginRepo) = checkOne(nuvio(repo))
    fun check(repo: CsRepo) = checkOne(cs(repo))

    private fun checkOne(target: Target) {
        if (_busy.value != null) return
        _busy.value = target.key
        viewModelScope.launch {
            try {
                val found = target.check()
                if (found == null) _events.emit(UpdateEvent.UpToDate) else _plan.value = listOf(found)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AddonException) {
                log("denetlenemedi: depo=${target.name} neden=${e.kind}")
                _events.emit(UpdateEvent.Failed(e))
            } catch (e: Exception) {
                log("denetlenemedi: depo=${target.name} neden=${e.javaClass.simpleName}")
                _events.emit(UpdateEvent.Failed(AddonException(AddonException.Kind.Network, cause = e)))
            } finally {
                _busy.value = null
            }
        }
    }

    /** Tüm depoları (önce Nuvio, sonra CloudStream) sırayla denetler; bulunanlar tek pencerede, denetlenemeyenler kısa iletide. */
    fun checkAll(nuvioRepos: List<PluginRepo>, cloudstreamRepos: List<CsRepo>) {
        if (_busy.value != null) return
        val targets = nuvioRepos.map(::nuvio) + cloudstreamRepos.map(::cs)
        if (targets.isEmpty()) return
        _busy.value = ALL
        viewModelScope.launch {
            val found = ArrayList<PendingRepoUpdate>()
            val failed = ArrayList<String>()
            try {
                targets.forEachIndexed { i, t ->
                    _progress.value = i to targets.size
                    try {
                        t.check()?.let(found::add)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val reason = (e as? AddonException)?.kind?.name ?: e.javaClass.simpleName
                        log("denetlenemedi: depo=${t.name} neden=$reason")
                        failed += t.name
                    }
                }
                log("tümünü denetle: depo=${targets.size} güncelleme_olan=${found.size} denetlenemeyen=${failed.size} " +
                    "eklenti_değişikliği=${found.sumOf { it.changed.size + it.added.size + it.removed.size }}")
                if (failed.isNotEmpty()) _events.emit(UpdateEvent.SomeFailed(failed))
                if (found.isNotEmpty()) _plan.value = found
                else if (failed.isEmpty()) _events.emit(UpdateEvent.UpToDate)
            } finally {
                _progress.value = null
                _busy.value = null
            }
        }
    }

    fun applyPlan() {
        val found = _plan.value ?: return
        _plan.value = null
        _busy.value = ALL
        viewModelScope.launch {
            try {
                // Yarıda kesilmesin (ekrandan çıkılsa da dosya değiştirme biter).
                val outcomes = withContext(NonCancellable) {
                    found.map { p ->
                        try {
                            p.apply()
                        } catch (e: Exception) {
                            log("güncellenemedi: depo=${p.repoName} neden=${(e as? AddonException)?.kind ?: e.javaClass.simpleName}")
                            UpdateOutcome(0, p.changed.size + p.added.size, codeReplaced = false)
                        }
                    }
                }
                val updated = outcomes.sumOf { it.updated }
                val skipped = outcomes.sumOf { it.skipped }
                log("güncelleme: depo=${found.size} güncellenen=$updated atlanan=$skipped yeniden_başlat=${outcomes.any { it.codeReplaced }}")
                _events.emit(UpdateEvent.Updated(updated, skipped))
                if (outcomes.any { it.codeReplaced }) _restartPrompt.value = true
            } finally {
                _busy.value = null
            }
        }
    }

    fun dismissPlan() {
        _plan.value = null
    }

    fun dismissRestart() {
        _restartPrompt.value = false
    }

    private fun log(message: String) {
        Log.i(TAG, message)
    }

    companion object {
        const val ALL = "all"
        fun nuvioKey(id: Long) = "nuvio:$id"
        fun csKey(id: Long) = "cs:$id"
    }
}
