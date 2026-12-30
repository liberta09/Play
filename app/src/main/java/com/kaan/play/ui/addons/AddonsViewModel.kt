package com.kaan.play.ui.addons

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kaan.play.data.addon.Addon
import com.kaan.play.data.addon.AddonException
import com.kaan.play.data.addon.AddonRepository
import com.kaan.play.data.cloudstream.CsRepo
import com.kaan.play.data.cloudstream.CsRepository
import com.kaan.play.data.cloudstream.InstalledCsPlugin
import com.kaan.play.data.plugin.AddResult
import com.kaan.play.data.plugin.InstalledPlugin
import com.kaan.play.data.plugin.PluginRepo
import com.kaan.play.data.plugin.PluginRepository
import com.kaan.play.data.plugin.SourceInstaller
import com.kaan.play.data.plugin.SourceType
import com.kaan.play.data.sync.local.SourceRemover
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** "Eklenti ekle" penceresinin durumu: tür seçimi veya türe özel giriş kutusu. */
sealed interface AddDialogState {
    data object Choice : AddDialogState
    data class Input(
        val type: SourceType,
        val input: String = "",
        val busy: Boolean = false,
        val error: AddonException? = null,
        val suggestedType: SourceType? = null,
        val customErrorMessage: String? = null,
    ) : AddDialogState
}

class AddonsViewModel(
    private val installer: SourceInstaller,
    repo: AddonRepository,
    private val pendingUrl: MutableStateFlow<String?>,
) : ViewModel() {

    /** Başarılı eklemelerin sade bildirimi (tek seferlik): "Eklenti eklendi" / "Eklenti deposu eklendi". */
    private val _added = MutableSharedFlow<AddResult>(extraBufferCapacity = 4)
    val added: SharedFlow<AddResult> = _added.asSharedFlow()

    /** null = henüz yüklenmedi (boş liste mesajı yanıp sönmesin). */
    val addons: StateFlow<List<Addon>?> =
        repo.addons.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _dialog = MutableStateFlow<AddDialogState?>(null)
    val dialog: StateFlow<AddDialogState?> = _dialog.asStateFlow()

    private var submitJob: Job? = null
    private var pendingPrefill: String? = null

    init {
        // Dışarıdan gelen https eklenti bağlantısı: pencereyi adres dolu açar, kutuyu boşaltır.
        viewModelScope.launch {
            pendingUrl.filterNotNull().collect { url ->
                pendingUrl.value = null
                openAdd(url)
            }
        }
    }

    private var startHandled = false

    /** "Eklenti ekle" düğmesiyle gelinen açılışta pencereyi bir kez açar (yeniden oluşturmada tekrarlamaz). */
    fun startAddingOnce() {
        if (startHandled) return
        startHandled = true
        openAdd()
    }

    fun openAdd(prefill: String = "") {
        submitJob?.cancel()
        pendingPrefill = prefill.takeIf { it.isNotBlank() }
        if (prefill.endsWith(".cs3", ignoreCase = true)) {
            selectType(SourceType.CLOUDSTREAM, prefill)
        } else {
            _dialog.value = AddDialogState.Choice
        }
    }

    fun selectType(type: SourceType, prefill: String? = null) {
        submitJob?.cancel()
        val text = prefill ?: pendingPrefill ?: ""
        pendingPrefill = null
        _dialog.value = AddDialogState.Input(type = type, input = text)
    }

    fun dismissAdd() {
        submitJob?.cancel()
        pendingPrefill = null
        _dialog.value = null
    }

    fun onInputChange(text: String) {
        _dialog.update {
            if (it is AddDialogState.Input) it.copy(input = text, error = null, suggestedType = null, customErrorMessage = null) else it
        }
    }

    fun setCustomError(message: String) {
        _dialog.update {
            if (it is AddDialogState.Input) it.copy(busy = false, error = null, customErrorMessage = message) else it
        }
    }

    fun importFromFile(rawJson: String, byteSize: Long, store: com.kaan.play.data.catalog.ExternalCatalogStore, context: android.content.Context) {
        val current = _dialog.value as? AddDialogState.Input ?: return
        _dialog.value = current.copy(busy = true, error = null, customErrorMessage = null)
        submitJob = viewModelScope.launch {
            try {
                val entity = store.importCatalog(rawJson, byteSize)
                _dialog.value = null
                _added.emit(AddResult.Addon(entity.name))
            } catch (e: com.kaan.play.data.catalog.ExternalCatalogException) {
                val msg = context.getString(e.messageRes())
                _dialog.update {
                    if (it is AddDialogState.Input) it.copy(busy = false, error = null, customErrorMessage = msg) else it
                }
            } catch (t: Throwable) {
                _dialog.update {
                    if (it is AddDialogState.Input) it.copy(busy = false, error = null, customErrorMessage = t.message ?: "Hata") else it
                }
            }
        }
    }

    fun acceptSuggestion() {
        val current = _dialog.value as? AddDialogState.Input ?: return
        val newType = current.suggestedType ?: return
        _dialog.value = current.copy(type = newType, error = null, suggestedType = null)
        submit()
    }

    fun submit() {
        val current = _dialog.value as? AddDialogState.Input ?: return
        if (current.busy || current.input.isBlank()) return
        _dialog.value = current.copy(busy = true, error = null)
        submitJob = viewModelScope.launch {
            try {
                val result = installer.add(current.input, current.type)
                _dialog.value = null
                _added.emit(result)
            } catch (e: AddonException) {
                _dialog.update {
                    if (it is AddDialogState.Input) {
                        it.copy(
                            busy = false,
                            error = e,
                            suggestedType = if (e.kind == AddonException.Kind.KindMismatch) e.detectedType else null,
                        )
                    } else it
                }
            }
        }
    }

}

/** Bir deponun kazıyıcıları (Yüklü eklentiler listesinde depo adı altında). */
data class PluginGroup(val repo: PluginRepo, val plugins: List<InstalledPlugin>)

/** CloudStream deposunun eklentileri (Yüklü eklentiler listesinde CS depo adı altında). */
data class CsPluginGroup(val repo: CsRepo, val plugins: List<InstalledCsPlugin>)

/** "Yüklü eklentiler" listesi: addon'lar, Nuvio deposu kazıyıcıları ve CS eklentileri (aç/kapat; varsayılan kapalı). */
class InstalledAddonsViewModel(
    private val repo: AddonRepository,
    plugins: PluginRepository,
    private val csRepos: CsRepository,
    private val remover: SourceRemover,
) : ViewModel() {

    private val pluginRepo = plugins

    /** null = henüz yüklenmedi (boş liste mesajı yanıp sönmesin). */
    val addons: StateFlow<List<Addon>?> =
        repo.addons.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val groups: StateFlow<List<PluginGroup>?> =
        combine(plugins.repos, plugins.plugins) { repos, all ->
            repos.mapNotNull { r -> all.filter { it.repoId == r.id }.takeIf { it.isNotEmpty() }?.let { PluginGroup(r, it) } }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val csGroups: StateFlow<List<CsPluginGroup>?> =
        combine(csRepos.repos, csRepos.plugins) { repos, all ->
            repos.mapNotNull { r -> all.filter { it.repoId == r.id }.takeIf { it.isNotEmpty() }?.let { CsPluginGroup(r, it) } }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setEnabled(addon: Addon, enabled: Boolean) {
        viewModelScope.launch { repo.setEnabled(addon.id, enabled) }
    }

    fun setPluginEnabled(plugin: InstalledPlugin, enabled: Boolean) {
        viewModelScope.launch { pluginRepo.setPluginEnabled(plugin.id, enabled) }
    }

    fun setCsPluginEnabled(plugin: InstalledCsPlugin, enabled: Boolean) {
        viewModelScope.launch { csRepos.setEnabled(plugin.id, enabled) }
    }

    fun setRepoPluginsEnabled(repoId: Long, enabled: Boolean) {
        viewModelScope.launch { pluginRepo.setRepoEnabled(repoId, enabled) }
    }

    fun setCsRepoPluginsEnabled(repoId: Long, enabled: Boolean) {
        viewModelScope.launch { csRepos.setRepoEnabled(repoId, enabled) }
    }

    fun setAllEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repo.setAllEnabled(enabled)
            pluginRepo.setAllEnabled(enabled)
            csRepos.setAllEnabled(enabled)
        }
    }

    fun remove(addon: Addon) {
        viewModelScope.launch { remover.removeByUser(addon.id) }
    }
}

/** CloudStream depo yönetimi: listele ve kaldır (varsa alt depoları basamaklı silme onayıyla). */
class CsReposViewModel(private val csRepos: CsRepository, private val remover: SourceRemover) : ViewModel() {

    val repos: StateFlow<List<CsRepo>?> =
        csRepos.repos.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun removableSubRepoCount(repo: CsRepo): Int = csRepos.removableSubRepos(repo).size

    fun remove(repo: CsRepo, cascadeSubRepos: Boolean = false) {
        viewModelScope.launch { remover.removeByUser(repo.id, cascadeSubRepos = cascadeSubRepos) }
    }
}

/** "Kurulu tüm depolar": depoları listeler ve kaldırır; güncelleme denetimi [PluginUpdateViewModel]'dedir. */
class RepositoriesViewModel(plugins: PluginRepository, private val remover: SourceRemover) : ViewModel() {

    val repos: StateFlow<List<PluginRepo>?> =
        plugins.repos.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun remove(repo: PluginRepo) {
        viewModelScope.launch { remover.removeByUser(repo.id) }
    }
}
