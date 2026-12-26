package com.kaan.play.ui.addons

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kaan.play.data.addon.AddonException
import com.kaan.play.data.addon.Addon
import com.kaan.play.data.cloudstream.CsRepo
import com.kaan.play.data.plugin.PendingRepoUpdate
import com.kaan.play.data.plugin.PluginRepo
import com.kaan.play.data.plugin.PluginUpdater
import com.kaan.play.data.plugin.UpdateTarget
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

/** Güncelleme denetiminin ya da işleminin sonucu (tek seferlik bildirim). */
sealed interface UpdateEvent {
    data object UpToDate : UpdateEvent
    data class Updated(val updated: Int, val skipped: Int) : UpdateEvent
    data class Failed(val error: AddonException) : UpdateEvent
    /** "Tümünü denetle"de denetlenemeyen depolar (ağ, bozuk manifest, 404); diğerleri yine gösterilir. */
    data class SomeFailed(val repoNames: List<String>) : UpdateEvent
}

/**
 * Eklenti depolarının elle güncellenmesi (Nuvio + CloudStream + adresle kurulan addon'lar): tek öğe denetimi,
 * "Tümünü denetle" (sırayla, tek pencere), "Güncelle / Vazgeç" ve CloudStream kodu değiştiyse yeniden başlatma penceresi.
 * Denetim ve uygulama [PluginUpdater]'dadır (otomatik güncelleme de onu kullanır).
 */
class PluginUpdateViewModel(private val updater: PluginUpdater) : ViewModel() {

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

    fun check(repo: PluginRepo) = checkOne(updater.nuvio(repo))
    fun check(repo: CsRepo) = checkOne(updater.cs(repo))

    private fun checkOne(target: UpdateTarget) {
        if (_busy.value != null) return
        _busy.value = target.key
        viewModelScope.launch {
            try {
                val found = updater.checkOne(target)
                if (found == null) _events.emit(UpdateEvent.UpToDate) else _plan.value = listOf(found)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AddonException) {
                Log.i(PluginUpdater.TAG, "denetlenemedi: depo=${target.name} neden=${e.kind}")
                _events.emit(UpdateEvent.Failed(e))
            } catch (e: Exception) {
                Log.i(PluginUpdater.TAG, "denetlenemedi: depo=${target.name} neden=${e.javaClass.simpleName}")
                _events.emit(UpdateEvent.Failed(AddonException(AddonException.Kind.Network, cause = e)))
            } finally {
                _busy.value = null
            }
        }
    }

    /** Tüm öğeleri (addon'lar, Nuvio, CloudStream) sırayla denetler; bulunanlar tek pencerede, denetlenemeyenler kısa iletide. */
    fun checkAll(addons: List<Addon>, nuvioRepos: List<PluginRepo>, cloudstreamRepos: List<CsRepo>) {
        if (_busy.value != null) return
        val targets = updater.targets(addons, nuvioRepos, cloudstreamRepos)
        if (targets.isEmpty()) return
        _busy.value = ALL
        viewModelScope.launch {
            try {
                val result = updater.checkAll(targets) { i -> _progress.value = i to targets.size }
                if (result.failed.isNotEmpty()) _events.emit(UpdateEvent.SomeFailed(result.failed))
                if (result.found.isNotEmpty()) _plan.value = result.found
                else if (result.failed.isEmpty()) _events.emit(UpdateEvent.UpToDate)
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
                val r = withContext(NonCancellable) { updater.applyAll(found) }
                _events.emit(UpdateEvent.Updated(r.updated, r.skipped))
                if (r.codeReplaced) _restartPrompt.value = true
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

    companion object {
        const val ALL = "all"
        fun nuvioKey(id: Long) = PluginUpdater.nuvioKey(id)
        fun csKey(id: Long) = PluginUpdater.csKey(id)
    }
}
