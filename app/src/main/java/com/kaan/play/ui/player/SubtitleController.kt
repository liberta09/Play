package com.kaan.play.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kaan.play.data.stream.PlayableStream
import com.kaan.play.data.stream.StreamRequest
import com.kaan.play.data.stream.StreamSource
import com.kaan.play.data.stream.ContentIdentity
import com.kaan.play.data.subtitle.AutoSyncAlternatives
import com.kaan.play.data.subtitle.AutoSyncAudioRules
import com.kaan.play.data.subtitle.AutoSyncDecision
import com.kaan.play.data.subtitle.AutoSyncDump
import com.kaan.play.data.subtitle.SpeechActivitySource
import com.kaan.play.data.subtitle.SpeechBin
import com.kaan.play.data.subtitle.SpeechCollector
import com.kaan.play.data.subtitle.SubtitleAutoSync
import com.kaan.play.data.subtitle.SubtitleCue
import com.kaan.play.data.subtitle.SubtitleDiag
import com.kaan.play.data.subtitle.SubtitleItem
import com.kaan.play.data.subtitle.SubtitleKind
import com.kaan.play.data.subtitle.SubtitleLanguages
import com.kaan.play.data.subtitle.SubtitleLoad
import com.kaan.play.data.subtitle.TrackLoader
import com.kaan.play.data.subtitle.SubtitleMemory
import com.kaan.play.data.subtitle.SubtitleOffset
import com.kaan.play.data.subtitle.SubtitlePickLog
import com.kaan.play.data.subtitle.SubtitleProvider
import com.kaan.play.data.subtitle.SubtitleResult
import com.kaan.play.data.subtitle.SubtitleSelection
import com.kaan.play.data.subtitle.SubtitleSync
import com.kaan.play.data.subtitle.SubtitleTimeline
import com.kaan.play.data.subtitle.SubtitleTrack
import com.kaan.play.data.subtitle.translate.ModelPrep
import com.kaan.play.data.subtitle.translate.SubtitleTranslation
import com.kaan.play.data.subtitle.translate.TranslatedSubtitleStore
import com.kaan.play.data.subtitle.translate.TranslationEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

/** Altyazı katmanının oynatıcıdan ihtiyaç duyduğu şeyler ([PlaybackController] uygular; testlerde sahtesi kullanılır). */
interface SubtitleHost {
    fun positionMs(): Long

    /** Videonun süresi; bilinmiyorsa (canlı, henüz hazır değil) 0. */
    fun durationMs(): Long = 0L

    fun embeddedSubtitles(): List<EmbeddedSubtitle>

    fun selectEmbeddedSubtitle(index: Int)

    fun disableEmbeddedSubtitles()

    /** Oynatma sürüyor mu? Otomatik eşitleme duraklatılmışken bekler. */
    fun isPlaying(): Boolean = true

    /** Otomatik altyazı eşitlemesinin konuşma kaynağı (ses hattındaki salt-okur dinleyici); null: yok. */
    fun speechActivity(): SpeechActivitySource? = null

    /** Otomatik eşitlemenin teşhis dökümü ([AutoSyncDump]); yalnızca debug derlemede yazılır, varsayılan hiçbir şey yapmaz. */
    fun autoSyncDump(json: String) {}
}

/** Otomatik altyazı eşitlemesinin durumu (Senkron panelinde ve kısa bildirimde görünür). */
sealed interface AutoSyncState {
    data object Idle : AutoSyncState

    /** Oynatma verisi toplanıyor; [percent]: 3 dakikalık üst sınıra göre. */
    data class Listening(val percent: Int) : AutoSyncState

    /**
     * Uygulandı: altyazı şimdiki konumda [shiftMs] kadar kaydı; [rateChanged]: hız da düzeltildi; [switched]: açık altyazı
     * eşlenemediği için aynı dilde daha uyumlu bir altyazıya geçildi. "Geri al" ile (altyazı ve senkron) döner.
     */
    data class Applied(val shiftMs: Long, val rateChanged: Boolean, val switched: Boolean = false) : AutoSyncState

    /** Hiçbir şey değişmedi. */
    data class Failed(val reason: AutoSyncFailure) : AutoSyncState
}

enum class AutoSyncFailure {
    /** Sonuç güvenilir değil. */
    NotConfident,

    /** Ses okunamıyor (sıkıştırılmış ses geçişi / PCM yok). */
    NoAudio,

    /** Dublajlı seste otomatik eşitleme yapılmaz ([com.kaan.play.data.subtitle.AutoSyncAudioRules]); başlatılmadı. */
    DubbedAudio,
}

/** Altyazı yükleme durumu (yalnızca oynatıcıda küçük bir bildirim olarak görünür). */
enum class SubtitleStatus { Idle, Loading, Failed }

/** Otomatik çeviri durumu (oynatıcıda küçük bir gösterge olarak görünür; [Failed] kısa süre sonra kalkar). */
sealed interface TranslationState {
    data object Idle : TranslationState

    /** Dil modeli ilk kullanımda iniyor (bir kez). */
    data object DownloadingModel : TranslationState

    data class Translating(val percent: Int) : TranslationState

    /** [needsWifi]: model "yalnızca Wi-Fi" ayarı yüzünden indirilemedi. İngilizce altyazı olduğu gibi kalır. */
    data class Failed(val needsWifi: Boolean) : TranslationState
}

/**
 * Oynatıcının altyazı katmanı. Altyazı kaynakları tek listede toplanır: videonun içindekiler, akışın kendi altyazıları ve
 * altyazı addon'ları ([SubtitleProvider]); aynı adres tek kez görünür. Seçim:
 *
 * - Varsayılan: bu içerik için hatırlanan dil, sonra uygulama dili, sonra İngilizce ([SubtitleSelection]). Kullanıcı
 *   kendisi seçene kadar, daha iyi bir dil geç gelirse (addon geç yanıt verirse) seçim ona yükselir, asla geri düşmez.
 *   Kullanıcının seçimi (kapatmak dahil) o film/dizi için hatırlanır ve dizide sonraki bölümlerde uygulanır.
 * - Videonun içindeki parça Media3 ile çizilir. Harici altyazı [SubtitleLoader] ile indirilir (kodlama UTF-8'e çevrilir),
 *   ayrıştırılır ve satırlar burada, oynatma konumuna göre seçilip `SubtitleView`'a verilir. Böylece senkron kaydırması
 *   (±0,1 / ±0,5 sn) oynatmayı hiç kesmeden, anında uygulanır; kaydırma (içerik + altyazı) başına kalıcıdır.
 *
 * Her şey ana iş parçacığında çalışır ([scope] = etkinliğin yaşam döngüsü); ağ/disk işi yükleyicide arka planda yapılır.
 */
class SubtitleController(
    private val scope: CoroutineScope,
    private val playback: SubtitleHost,
    /** Oynatılan içerik; oynatıcı açıkken içerik değişirse [retarget] ile değişir. */
    private var request: StreamRequest,
    private val loader: TrackLoader,
    private val memory: SubtitleMemory,
    private val provider: SubtitleProvider,
    /** Tercih edilen altyazı dili, iki harfli (Ayarlar > Oynatıcı; varsayılan `tr`). */
    private val preferredLanguage: suspend () -> String,
    /** Etkinlik kapansa da tamamlanması gereken yazmalar (kalıcı hafıza) için uygulama kapsamı. */
    private val persist: CoroutineScope,
    /** Türkçe yoksa İngilizceyi cihazda Türkçeye çeviren katman; null: çeviri yok (indirilmiş kopya, testler). */
    private val translation: TranslationEngine? = null,
    private val translationStore: TranslatedSubtitleStore? = null,
    /** Önbellek dosyalarının okunup yazıldığı dispatcher (testlerde sanal zamanlı olanı verilir). */
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val computation: CoroutineDispatcher = io,
) {

    /** Menüde gösterilen tüm seçenekler (aynı adresler ayıklanmış). */
    var items by mutableStateOf<List<SubtitleItem>>(emptyList())
        private set

    /** Açık olan altyazı; null: kapalı. */
    var selected by mutableStateOf<SubtitleItem?>(null)
        private set

    var status by mutableStateOf(SubtitleStatus.Idle)
        private set

    /** Açık harici altyazının senkron kaydırması (ms); + geç, − erken. */
    var offsetMs by mutableLongStateOf(0L)
        private set

    /** Açık harici altyazının hız oranı (otomatik eşitlemenin kare hızı düzeltmesi; 1 = yok). */
    var rate by mutableDoubleStateOf(1.0)
        private set

    /** Otomatik eşitleme durumu. */
    var autoSync by mutableStateOf<AutoSyncState>(AutoSyncState.Idle)
        private set

    /** Sonuç/hata kısa bildirimi (Senkron paneli kapalıyken) görünsün mü? Panel ve bildirim kapanınca false. */
    var autoSyncNotice by mutableStateOf(false)
        private set

    /** Altyazı addon'larından cevap bekleniyor mu? */
    var searching by mutableStateOf(true)
        private set

    /** Menü sırası için dil tercihi: tercih edilen dil, sonra İngilizce (otomatik seçimden bağımsız, hatırlanan dil girmez). */
    var menuLanguages by mutableStateOf<List<String>>(emptyList())
        private set

    /** Otomatik çeviri durumu. */
    var translationState by mutableStateOf<TranslationState>(TranslationState.Idle)
        private set

    /** Cevap vermeyen altyazı addon'ları. */
    var failedSources by mutableStateOf<List<StreamSource>>(emptyList())
        private set

    private var embedded: List<SubtitleItem.Embedded> = emptyList()
    private var streamTracks: List<SubtitleTrack> = emptyList()
    private var addonTracks: List<SubtitleTrack> = emptyList()
    private var localTracks: List<SubtitleTrack> = emptyList()
    private var translatedTracks: List<SubtitleTrack> = emptyList()
    private var translateStarted = false
    private var translateJob: Job? = null
    private val badUrls = HashSet<String>()

    private var preferred: List<String> = emptyList()
    private var ready = false
    private var userChose = false
    private var autoRank: Int? = null

    /** Altyazıyı bu içerik için kullanıcı daha önce bir dille seçti mi (kayıtlı dil; "kapalı" değil)? Seçtiyse dublajlı kaynakta da uygulanır. */
    private var rememberedExplicit = false

    /** Dublajlı kaynakta (Türkçe ses) otomatik altyazı seçilmez; kullanıcının elle seçimine dokunulmaz. */
    private var autoSuppressed = false

    private var searchJob: Job? = null
    private var prefsJob: Job? = null
    private var searchGeneration = 0

    /** Bu içerikte kaydırması kayıtlı altyazıların anahtarları (en yenisi önce); otomatik seçim bunları tercih eder. */
    private var syncedKeys: List<String> = emptyList()

    /** Kullanıcı bu oturumda altyazıyı elle seçti/kapattı mı? (Otomatik seçim ve kaynak değişimi bunu bozmaz.) */
    val userSelected: Boolean get() = userChose

    private var timeline: SubtitleTimeline? = null
    private var shown: List<SubtitleCue> = emptyList()
    private var sink: ((List<SubtitleCue>) -> Unit)? = null
    private var loadJob: Job? = null
    private var saveOffsetJob: Job? = null

    /** Açık harici altyazının ham satırları (otomatik eşitleme bunlarla, mevcut ofsetten bağımsız hesaplar). */
    private var loadedCues: List<SubtitleCue> = emptyList()
    private var autoSyncJob: Job? = null

    /** "Geri al" için otomatik eşitlemeden önceki değer. */
    private var beforeAutoSync: SubtitleSync? = null

    /** "Geri al" için: otomatik eşitleme başka altyazıya geçtiyse önceki altyazı ve durumu. */
    private var beforeAutoSwitch: AutoSwitchBackup? = null

    private class AutoSwitchBackup(
        val item: SubtitleItem.External,
        val timeline: SubtitleTimeline?,
        val cues: List<SubtitleCue>,
        val sync: SubtitleSync,
        val userChose: Boolean,
        val autoRank: Int?,
        val switchedTo: SubtitleItem.External,
        /** Geçilen altyazının daha önce kayıtlı senkronu (geri alınca kayıt buna döner). */
        val switchedToSaved: SubtitleSync,
    )

    /** Altyazı katmanını çizen görünüm (oynatıcı ekranı bağlar). */
    fun attach(cueSink: ((List<SubtitleCue>) -> Unit)?) {
        sink = cueSink
        shown = emptyList()
        cueSink?.invoke(emptyList())
        refresh()
    }

    /** Hatırlanan dili okur, altyazı addon'larını sorar, satır zamanlayıcısını başlatır. Bir kez çağrılır. */
    fun start() {
        loadPreferences()
        collectProvider()
        scope.launch {
            while (isActive) {
                refresh()
                skipNearlyEmptyTurkish()
                delay(TICK_MS)
            }
        }
    }

    /** Hatırlanan dil ve tercih edilen dil okunur; sonra otomatik seçim başlar. */
    private fun loadPreferences() {
        prefsJob?.cancel()
        val target = request
        prefsJob = scope.launch {
            val remembered = memory.language(target)
            val synced = memory.syncedSubtitles(target)
            SubtitleDiag.d("altyazı içerik=${SubtitleMemory.offsetKey(target)} hatırlanan dil=${remembered ?: "yok"}")
            val language = preferredLanguage()
            // Hafıza okuması iptali yutabilir: bu arada içerik değiştiyse eski içeriğin dili yeni içeriğe uygulanmaz.
            if (target !== request) return@launch
            rememberedExplicit = remembered != null && remembered != SubtitleSelection.REMEMBERED_OFF
            syncedKeys = synced
            menuLanguages = listOf(language, "en").distinct()
            preferred = SubtitleSelection.preferredLanguages(remembered, language)
            ready = true
            autoSelect()
            maybeTranslate()
        }
    }

    /**
     * Oynatıcı açıkken içerik değişti (ör. canlı kanal geçişi): altyazı katmanı yeni içerikle sıfırdan kurulur. Eski içeriğin
     * bekleyen senkron kaydı eski içeriğe yazılır; eski arama, hafıza okuması, yükleme, çeviri ve otomatik eşitleme iptal olur,
     * hiçbirinin sonucu yeni içeriğe karışmaz. Aynı içerikse (ör. yalnızca kaynak değişti) hiçbir şey yapmaz.
     */
    fun retarget(next: StreamRequest) {
        if (!ContentIdentity.isDifferent(request, next)) return
        SubtitleDiag.d("altyazı içerik değişti: ${SubtitleMemory.offsetKey(request)} -> ${SubtitleMemory.offsetKey(next)}")
        flush()
        cancelAutoSync()
        prefsJob?.cancel()
        searchJob?.cancel()
        translateJob?.cancel()
        apply(null)
        request = next
        embedded = emptyList()
        streamTracks = emptyList()
        addonTracks = emptyList()
        localTracks = emptyList()
        translatedTracks = emptyList()
        translateStarted = false
        translationState = TranslationState.Idle
        failedSources = emptyList()
        badUrls.clear()
        preferred = emptyList()
        syncedKeys = emptyList()
        ready = false
        userChose = false
        autoRank = null
        rememberedExplicit = false
        autoSuppressed = false
        beforeAutoSync = null
        beforeAutoSwitch = null
        items = emptyList()
        loadPreferences()
        collectProvider()
    }

    private fun collectProvider() {
        searchJob?.cancel()
        searching = true
        // İptal edilen (eski içeriğin) aramasının bitişi yenisinin durumunu bozmasın.
        val generation = ++searchGeneration
        val target = request
        searchJob = scope.launch {
            provider.subtitles(target)
                .onCompletion {
                    if (generation != searchGeneration) return@onCompletion
                    searching = false
                    maybeTranslate()
                }
                .collect { result ->
                    when (result) {
                        is SubtitleResult.Found -> {
                            val reqEpisode = target.episode
                            val reqSeason = target.season
                            val updatedTracks = if (reqSeason != null || reqEpisode != null) {
                                result.tracks.map {
                                    if (it.season == null && it.episode == null) it.copy(season = reqSeason, episode = reqEpisode) else it
                                }
                            } else {
                                result.tracks
                            }
                            addonTracks = addonTracks + updatedTracks
                            rebuild()
                        }
                        is SubtitleResult.Failed -> {
                            if (failedSources.none { it.addonId == result.source.addonId }) {
                                failedSources = failedSources + result.source
                            }
                        }
                    }
                }
        }
    }

    /**
     * "İnternetten yükle": sağlayıcılara yeniden sorar (önceki arama bittiyse; sonuçlar film bazında önbellekte olduğundan ağa
     * yalnızca hata/boş sonuçta gidilir). Zaten arıyorsa bir şey yapmaz; sonuçlar [items]'a (tür [SubtitleKind.Online]) girer.
     */
    fun searchOnline() {
        if (searching) return
        addonTracks = emptyList()
        failedSources = emptyList()
        rebuild()
        collectProvider()
    }

    /** Çevrimiçi aramadan gelen parçalar (SubDL önce, sonra OpenSubtitles). */
    fun onlineItems(): List<SubtitleItem.External> =
        items.filterIsInstance<SubtitleItem.External>().filter { it.track.kind == SubtitleKind.Online }

    /**
     * "İlk kullanılabiliri yükle": [language] için çevrimiçi sonuçları sırayla indirip ayrıştırarak denemeyi; ilk çalışanı döner
     * (indirilmiş olduğundan sonradan seçmek ağa gitmez). Hiçbiri çalışmazsa null.
     */
    suspend fun firstUsableOnline(language: String): SubtitleItem.External? = withContext(io) {
        for (item in onlineItems().filter { it.language == language }) {
            if (item.track.url in badUrls) continue
            if (loader.load(item.track) is SubtitleLoad.Loaded) return@withContext item
            badUrls += item.track.url
        }
        return@withContext null
    }

    /**
     * Dublajlı kaynakta (Türkçe ses var) otomatik altyazı seçilmez; açık olan otomatik seçim kapatılır. Kullanıcının elle seçtiğine
     * ve daha önce bu içerik için seçtiği dile dokunulmaz.
     */
    fun suppressAuto() {
        autoSuppressed = true
        if (!rememberedExplicit && !userChose && selected != null) apply(null)
    }

    /** Altyazılı kaynağa dönülünce otomatik seçim yeniden açılır. */
    fun resumeAuto() {
        if (!autoSuppressed) return
        autoSuppressed = false
        autoSelect()
        // Dublajlı kaynak oynarken çeviri başlatılmamıştı; altyazılı kaynakta artık gerekli olabilir.
        maybeTranslate()
    }

    /** Akış (yeniden) yüklendi: akışın kendi altyazıları listeye girer. Süren otomatik eşitleme iptal olur (kaynak değişti). */
    fun setStream(stream: PlayableStream) {
        cancelAutoSync()
        val reqEpisode = request.episode
        val reqSeason = request.season
        streamTracks = stream.subtitles.map {
            SubtitleTrack(it.url, SubtitleLanguages.normalize(it.language), stream.source.addonName, headers = it.headers, season = reqSeason, episode = reqEpisode)
        }
        rebuild()
    }

    /** Videonun içindeki parçalar değişti (Media3 parça listesi güncellendi). */
    fun onTracksChanged() {
        val next = playback.embeddedSubtitles().map {
            SubtitleItem.Embedded(it.index, SubtitleLanguages.normalize(it.language), it.label?.takeIf(String::isNotBlank))
        }
        if (next == embedded) return
        embedded = next
        rebuild()
    }

    /**
     * Kullanıcı bir seçenek seçti ya da altyazıyı kapattı ([item] null). Dil hatırlanır (dizide sonraki bölümlerde uygulanır) ve
     * otomatik seçim bir daha karışmaz. İndirilen altyazının dili, altyazı gerçekten yüklenince hatırlanır: yüklenemeyen bir seçim
     * dil tercihi sayılmaz.
     */
    fun choose(item: SubtitleItem?) {
        userChose = true
        AutoSyncLog.log(SubtitlePickLog.line(item, items, SubtitlePickLog.Reason.Manual))
        val alreadyLoaded = item != null && item == selected && status == SubtitleStatus.Idle && (item is SubtitleItem.Embedded || timeline != null)
        if (!alreadyLoaded) apply(item)
        when (item) {
            null -> remember(SubtitleSelection.REMEMBERED_OFF)
            is SubtitleItem.Embedded -> remember(item.language)
            is SubtitleItem.External -> if (alreadyLoaded) remember(item.language)
        }
    }

    /**
     * Kullanıcı dosyadan altyazı seçti ([uri]: `content://`, [name]: görünen dosya adı). Listeye eklenir ve hemen açılır;
     * dil dosya adından (`film.tr.srt`) tahmin edilir, bulunamazsa "Diğer" grubunda durur.
     */
    fun addLocal(uri: String, name: String) {
        val track = SubtitleTrack(uri, languageFromFileName(name), name, SubtitleKind.Local)
        if (localTracks.none { it.url == uri }) localTracks = localTracks + track
        rebuild()
        choose(SubtitleItem.External(track))
    }

    private fun remember(language: String?) {
        // İçerik o anda sabitlenir: yazma sonradan çalışsa da (içerik değişmiş olsa da) eski içeriğe gider.
        val target = request
        SubtitleDiag.d("altyazı dil kaydı içerik=${SubtitleMemory.languageKey(target)} dil=${language ?: "yok"}")
        persist.launch { memory.rememberLanguage(target, language) }
    }

    /** Elle senkron: [deltaMs] kadar kaydırır (sınırlı), anında uygular, kalıcı saklar. */
    fun adjustOffset(deltaMs: Long) = setOffset(SubtitleOffset.step(offsetMs, deltaMs))

    /** Sıfırla: kaydırma 0, hız 1. */
    fun resetOffset() = setSync(SubtitleSync.NONE)

    // ---- otomatik eşitleme ----

    /** Yalnızca debug teşhisi (`play_autosync_full`): erken bitiş yok, her zaman 3 dk dinlenir. */
    var debugFullListen = false

    /**
     * Otomatik eşitlemenin ses kapısı ([AutoSyncAudioRules.check]): oynatıcı etkinliği çalan kaynağın dublaj işaretini, seçili
     * ses parçasını ve içeriğin özgün dilini verir. Varsayılan: engel yok.
     */
    var autoSyncAudioCheck: suspend () -> AutoSyncAudioRules.Reason = { AutoSyncAudioRules.Reason.Allowed }

    /** "Otomatik eşitle" yalnızca harici (indirilen/eklenti/dosya) altyazı yüklüyken kullanılabilir; gömülü parçada yok. */
    val canAutoSync: Boolean
        get() = selected is SubtitleItem.External && timeline != null && loadedCues.isNotEmpty()

    /**
     * Otomatik eşitlemeyi başlatır: oynatma sürer; konuşma etkinliği en çok 3 dk dinlenir, güçlü sonuçta erken biter.
     * Duraklatılınca bekler; altyazı ya da kaynak değişir, oynatıcı kapanırsa iptal olur. Sonuç güvenilirse uygulanır ve
     * kalıcı kayda yazılır. Açık altyazı eşlenemezse aynı sesle aynı dildeki diğer harici altyazılar denenir
     * ([AutoSyncAlternatives]); biri tutarsa ona geçilir. Hiçbiri tutmazsa hiçbir şey değişmez.
     */
    fun startAutoSync() {
        if (!canAutoSync) return
        val item = selected as? SubtitleItem.External ?: return
        val cues = loadedCues
        cancelAutoSync()
        autoSyncNotice = false
        val source = playback.speechActivity() ?: run {
            autoSync = AutoSyncState.Failed(AutoSyncFailure.NoAudio)
            return
        }
        val embeddedText = embedded.size
        autoSync = AutoSyncState.Listening(0)
        autoSyncJob = scope.launch {
            // Kullanıcı kararı 2026-12-21: dublajlı seste otomatik eşitleme yapılmaz; hiçbir şey değişmez.
            val audio = autoSyncAudioCheck()
            if (AutoSyncAudioRules.blocked(audio)) {
                AutoSyncLog.log("altyazı otomatik eşitleme başlatılmadı: dublajlı ses neden=$audio")
                autoSync = AutoSyncState.Failed(AutoSyncFailure.DubbedAudio)
                return@launch
            }
            val collector = SpeechCollector()
            source.start()
            AutoSyncLog.log(
                "altyazı otomatik eşitleme başladı satır=${cues.size} referans=konuşma" +
                    if (embeddedText > 0) " (videoda $embeddedText gömülü altyazı parçası var; ekranda gösterilmeden okunamadığı için kullanılmadı)" else "",
            )
            try {
                var silentPlayMs = 0L
                var analyzedAt = 0
                while (true) {
                    delay(AUTO_SYNC_TICK_MS)
                    val bins = source.drain()
                    collector.add(bins)
                    if (playback.isPlaying()) silentPlayMs = if (bins.isEmpty()) silentPlayMs + AUTO_SYNC_TICK_MS else 0L
                    if (collector.size == 0 && silentPlayMs >= NO_AUDIO_MS) {
                        AutoSyncLog.log("altyazı otomatik eşitleme: ses okunamadı (PCM yok)")
                        autoSync = AutoSyncState.Failed(AutoSyncFailure.NoAudio)
                        autoSyncNotice = true
                        return@launch
                    }
                    autoSync = AutoSyncState.Listening(collector.size * 100 / collector.maxBins)
                    val final = collector.full
                    if (!final && (debugFullListen || collector.size - analyzedAt < ANALYZE_EVERY_BINS)) continue
                    analyzedAt = collector.size
                    val snapshot = collector.snapshot()
                    val startedAt = System.currentTimeMillis()
                    val decision = withContext(computation) {
                        SubtitleAutoSync.decide(cues, snapshot, final)
                    }
                    val elapsed = System.currentTimeMillis() - startedAt
                    if (selected != item) return@launch
                    if (decision.verdict != AutoSyncDecision.Verdict.Wait) dumpAutoSync(snapshot, cues, item.language, decision)
                    when (decision.verdict) {
                        AutoSyncDecision.Verdict.Wait -> continue
                        AutoSyncDecision.Verdict.Apply -> {
                            AutoSyncLog.log("altyazı otomatik eşitleme sonucu: ${decision.logSummary()} önceki=${offsetMs} süre=${elapsed}ms")
                            applyAutoSync(decision.sync ?: return@launch)
                            return@launch
                        }
                        AutoSyncDecision.Verdict.Reject -> {
                            AutoSyncLog.log("altyazı otomatik eşitleme sonucu: ${decision.logSummary()} (uygulanmadı) süre=${elapsed}ms")
                            val found = searchAlternatives(item, snapshot)
                            if (selected != item) return@launch
                            if (found != null) {
                                switchToAlternative(item, found)
                                return@launch
                            }
                            autoSync = AutoSyncState.Failed(AutoSyncFailure.NotConfident)
                            autoSyncNotice = true
                            return@launch
                        }
                    }
                }
            } finally {
                source.stop()
            }
        }
    }

    /** Teşhis dökümü: senkron, karar anındaki değer (uygulanmadan önce). Debug dışında [SubtitleHost.autoSyncDump] boştur. */
    private fun dumpAutoSync(bins: List<SpeechBin>, cues: List<SubtitleCue>, language: String?, decision: AutoSyncDecision) {
        try {
            playback.autoSyncDump(
                AutoSyncDump.json(bins, cues, playback.positionMs(), SubtitleSync(offsetMs, rate), language, decision, System.currentTimeMillis()),
            )
        } catch (e: RuntimeException) {
            AutoSyncLog.log("altyazı otomatik eşitleme dökümü yazılamadı")
        }
    }

    /** Süren otomatik eşitlemeyi bırakır; hiçbir şey değişmez. */
    fun cancelAutoSync() {
        val job = autoSyncJob
        autoSyncJob = null
        if (job?.isActive == true) {
            job.cancel()
            AutoSyncLog.log("altyazı otomatik eşitleme iptal edildi")
        }
        if (autoSync is AutoSyncState.Listening) autoSync = AutoSyncState.Idle
    }

    /** "Geri al": otomatik eşitlemeden önceki kaydırma ve hız (başka altyazıya geçildiyse önceki altyazı da) geri gelir. */
    fun undoAutoSync() {
        beforeAutoSwitch?.let { return undoAutoSwitch(it) }
        val previous = beforeAutoSync ?: return
        beforeAutoSync = null
        autoSync = AutoSyncState.Idle
        autoSyncNotice = false
        setSync(previous)
        AutoSyncLog.log("altyazı otomatik eşitleme geri alındı ofset=${previous.offsetMs}")
    }

    /** Sonuç/hata durumu silinir (Geri al artık yok). */
    fun clearAutoSyncNotice() {
        autoSyncNotice = false
        if (autoSync is AutoSyncState.Applied || autoSync is AutoSyncState.Failed) {
            autoSync = AutoSyncState.Idle
            beforeAutoSync = null
            beforeAutoSwitch = null
        }
    }

    /** Kısa bildirim kapanır; sonuç ve "Geri al" Senkron panelinde kalır (altyazı değişene dek). */
    fun hideAutoSyncNotice() {
        autoSyncNotice = false
    }

    private fun applyAutoSync(next: SubtitleSync, switched: Boolean = false) {
        val previous = SubtitleSync(offsetMs, rate)
        // Kullanıcıya gösterilen kayma: şimdiki konumdaki satırın yeri ne kadar değişti.
        val cueNow = previous.cueTimeOf(playback.positionMs())
        val shift = (next.videoTimeOf(cueNow) - previous.videoTimeOf(cueNow)).roundToLong()
        beforeAutoSync = previous
        setSync(next)
        autoSync = AutoSyncState.Applied(shift, next.rate != previous.rate, switched)
        autoSyncNotice = true
    }

    /** Aynı dinlenen sesle aynı dildeki diğer harici altyazıları dener (en çok 5, toplam 8 sn); ilk güvenilir olanı döner. */
    private suspend fun searchAlternatives(item: SubtitleItem.External, snapshot: List<SpeechBin>): AutoSyncAlternatives.Found? {
        val list = items
        val candidates = AutoSyncAlternatives.candidates(list, item, badUrls)
        AutoSyncLog.log("altyazı otomatik eşitleme: aynı dilde ${candidates.size} başka altyazı denenecek")
        if (candidates.isEmpty()) return null
        val found = AutoSyncAlternatives.search(
            candidates = candidates,
            load = { candidate ->
                (loader.load(candidate.track) as? SubtitleLoad.Loaded)?.cues.also { if (it == null) badUrls += candidate.track.url }
            },
            analyze = { cues -> withContext(computation) { SubtitleAutoSync.decide(cues, snapshot, final = true) } },
            onAttempt = { attempt ->
                val candidate = candidates[attempt.order - 1]
                val where = "aday ${attempt.order}/${candidates.size} kaynak=${SubtitlePickLog.kind(candidate)} sıra=${list.indexOf(candidate) + 1}"
                AutoSyncLog.log(
                    when (attempt) {
                        is AutoSyncAlternatives.Attempt.Skipped -> "altyazı otomatik eşitleme $where: yüklenemedi, atlandı"
                        is AutoSyncAlternatives.Attempt.Analyzed ->
                            "altyazı otomatik eşitleme $where: ${attempt.decision.logSummary()} " +
                                "aday_eşiği=${if (AutoSyncAlternatives.acceptsCandidate(attempt.decision)) "geçti" else "geçmedi"} süre=${attempt.elapsedMs}ms"
                    },
                )
            },
        )
        AutoSyncLog.log(
            if (found != null) "altyazı otomatik eşitleme: aday ${candidates.indexOf(found.item) + 1} seçildi"
            else "altyazı otomatik eşitleme: başka altyazıların hiçbiri güvenilir değil (ya da süre doldu)",
        )
        return found
    }

    /** Otomatik eşitlemenin bulduğu altyazıya geçer, eşlemeyi uygular ve kaydeder; "Geri al" önceki altyazıya döner. */
    private suspend fun switchToAlternative(previous: SubtitleItem.External, found: AutoSyncAlternatives.Found) {
        val sync = found.decision.sync ?: return
        val target = request
        val saved = withContext(io) { memory.sync(target, found.item.track.url) }
        val newTimeline = withContext(computation) { SubtitleTimeline(found.cues) }
        if (selected != previous || target !== request) return
        loadJob?.cancel()
        beforeAutoSwitch = AutoSwitchBackup(previous, timeline, loadedCues, SubtitleSync(offsetMs, rate), userChose, autoRank, found.item, saved)
        selected = found.item
        timeline = newTimeline
        loadedCues = found.cues
        offsetMs = saved.offsetMs
        rate = saved.rate
        status = SubtitleStatus.Idle
        // Kullanıcının başlattığı işlem: oturumda otomatik seçim bunu geçmez (dil kaydına dokunulmaz, dil zaten aynı).
        userChose = true
        AutoSyncLog.log(SubtitlePickLog.line(found.item, items, SubtitlePickLog.Reason.AutoSync))
        refresh()
        applyAutoSync(sync, switched = true)
    }

    private fun undoAutoSwitch(backup: AutoSwitchBackup) {
        beforeAutoSwitch = null
        beforeAutoSync = null
        autoSync = AutoSyncState.Idle
        autoSyncNotice = false
        if (selected != backup.switchedTo) return
        // Geçilen altyazının kaydı eski haline döner (bekleyen yazma bitince), önceki altyazının kaydı zaten değişmemişti.
        val pending = saveOffsetJob
        saveOffsetJob = null
        pending?.cancel()
        val target = request
        persist.launch {
            pending?.join()
            memory.saveSync(target, backup.switchedTo.track.url, backup.switchedToSaved)
        }
        selected = backup.item
        timeline = backup.timeline
        loadedCues = backup.cues
        offsetMs = backup.sync.offsetMs
        rate = backup.sync.rate
        userChose = backup.userChose
        autoRank = backup.autoRank
        status = SubtitleStatus.Idle
        refresh()
        AutoSyncLog.log("altyazı otomatik eşitleme geri alındı: önceki altyazıya dönüldü ofset=${backup.sync.offsetMs}")
    }

    /** Etkinlik durunca bekleyen kaydırma yazmasını hemen tamamlar. */
    fun flush() {
        val job = saveOffsetJob ?: return
        saveOffsetJob = null
        job.cancel()
        saveOffset()
    }

    fun clearStatus() {
        if (status == SubtitleStatus.Failed) status = SubtitleStatus.Idle
    }

    // ---- iç işler ----

    private fun rebuild() {
        // Sıra: videonun içindekiler, akışın, kullanıcının dosyası, addon'lar, en sonda çevrimiçi arama (aynı dilde öndeki seçilir).
        val (online, fromAddons) = addonTracks.partition { it.kind == SubtitleKind.Online }
        // Çevrimiçi sonuçlarda sağlayıcı sırası sabit: önce SubDL, sonra OpenSubtitles (cevap geliş sırası değil).
        val onlineOrdered = online.sortedBy { onlineRank(it.origin) }
        val all = embedded + (streamTracks + localTracks + fromAddons + onlineOrdered + translatedTracks).map(SubtitleItem::External)
        items = SubtitleSelection.dedupeAndDisambiguate(all)
        // Açık videonun-içi parça artık yoksa (kaynak değişti), seçim düşer ve otomatik seçim yeniden değerlendirilir.
        val current = selected
        if (current is SubtitleItem.Embedded && current !in items) {
            selected = null
            userChose = false
            autoRank = null
        }
        // Eski akışın kendi altyazısı (ör. içeriğe uymadığı için elenen kaynağınki) yeni kaynağın videosunda kalmaz: senkron tutmaz.
        if (current is SubtitleItem.External && current.track.kind == SubtitleKind.Source && current !in items && !userChose) {
            apply(null)
            autoRank = null
        }
        autoSelect()
        maybeTranslate()
    }

    // ---- otomatik çeviri ----

    /**
     * Hiçbir kaynakta (videonun içi dahil) Türkçe yoksa ve İngilizce harici altyazı varsa, İngilizceyi arka planda Türkçeye çevirir.
     * Altyazı aramaları bitmeden başlamaz (geç gelen gerçek Türkçe çeviriyi gereksiz kılar); bu sırada İngilizce zaten gösterilir.
     * Gerçek Türkçe gelirse süren çeviri bırakılır; o Türkçe açılamazsa çeviri yeniden başlar (açılamayan altyazı Türkçe var
     * sayılmaz). Kullanıcının elle seçimine ve dublajlı kaynaktaki bastırmaya dokunmaz. Oturum
     * başına bir deneme: başarısızsa İngilizce kalır, tekrar tekrar denenmez.
     */
    private fun maybeTranslate() {
        val engine = translation ?: return
        val store = translationStore ?: return
        if (!ready) return
        val usable = items.filter { it !is SubtitleItem.External || it.track.url !in badUrls }
        if (SubtitleTranslation.hasRealTarget(usable)) {
            if (translateJob?.isActive == true) {
                translateJob?.cancel()
                translateStarted = false
                translationState = TranslationState.Idle
            }
            return
        }
        if (translateStarted || searching || userChose || (autoSuppressed && !rememberedExplicit)) return
        val sources = SubtitleTranslation.candidates(usable, preferred)
        if (sources.isEmpty()) return
        translateStarted = true
        SubtitleDiag.d("çeviri başlıyor: İngilizce aday=${sources.size} açılamayan altyazı=${badUrls.size}")
        translateJob = scope.launch { runTranslation(engine, store, sources) }
    }

    private suspend fun runTranslation(engine: TranslationEngine, store: TranslatedSubtitleStore, sources: List<SubtitleTrack>) {
        try {
            if (!engine.enabled()) return
            val cached = withContext(io) { sources.firstNotNullOfOrNull { store.cached(request, it) } }
            if (cached != null) return addTranslated(cached)
            if (!engine.isModelReady()) {
                translationState = TranslationState.DownloadingModel
                when (engine.prepareModel()) {
                    ModelPrep.Ready -> Unit
                    ModelPrep.NeedsWifi -> return failTranslation(needsWifi = true)
                    ModelPrep.Failed -> return failTranslation(needsWifi = false)
                }
            }
            translationState = TranslationState.Translating(0)
            for (source in sources) {
                val loaded = loader.load(source) as? SubtitleLoad.Loaded ?: continue
                val startedAt = System.currentTimeMillis()
                val cues = engine.translate(loaded.cues) { percent ->
                    // Çeviri iş parçacıklarından gelir; durum yalnızca burada (ana iş parçacığı) yazılır.
                    scope.launch { if (translationState is TranslationState.Translating) translationState = TranslationState.Translating(percent) }
                }
                SubtitleDiag.d("çeviri bitti satır=${cues.size} süre=${System.currentTimeMillis() - startedAt} ms")
                val track = store.trackFor(request, source)
                if (!withContext(io) { store.write(track, cues) }) return failTranslation(needsWifi = false)
                return addTranslated(track)
            }
            translationState = TranslationState.Idle // İngilizce altyazı zaten yüklenemedi; ayrı bir çeviri mesajı gerekmez.
        } catch (e: CancellationException) {
            translationState = TranslationState.Idle
            throw e
        } catch (e: Exception) {
            failTranslation(needsWifi = false)
        }
    }

    private fun addTranslated(track: SubtitleTrack) {
        translationState = TranslationState.Idle
        translatedTracks = translatedTracks + track
        rebuild()
    }

    private fun failTranslation(needsWifi: Boolean) {
        translationState = TranslationState.Failed(needsWifi)
    }

    fun clearTranslationNotice() {
        if (translationState is TranslationState.Failed) translationState = TranslationState.Idle
    }

    private fun autoSelect() {
        if (!ready || userChose || (autoSuppressed && !rememberedExplicit)) return
        val candidates = items.filter { it !is SubtitleItem.External || it.track.url !in badUrls }
        val default = SubtitleSelection.pickDefault(candidates, preferred) ?: return
        // "Devam et": aynı dilde bu içerikte kaydırması kayıtlı altyazı (kullanıcının seçip ayarladığı) varsa o seçilir; böylece
        // kaydırma da kaldığı yerden gelir. Geç gelse de seçimi ona yükseltir, sonra hiçbir şey onu geçmez.
        val synced = SubtitleSelection.pickSynced(candidates, default.language, syncedKeys, SubtitleMemory::subtitleKey)
        val pick = synced ?: default
        // Sıra: önce dil, sonra (aynı dilde) kaynak türü; çevrimiçide SubDL, OpenSubtitles'tan önce. OpenSubtitles önce cevap verse de
        // sonradan gelen SubDL sonucu (aynı dilde) otomatik seçimi yükseltir.
        val languageRank = SubtitleSelection.rank(pick.language, preferred) ?: return
        val rank = if (synced != null) languageRank * RANK_STEP - 1 else languageRank * RANK_STEP + sourceRank(pick)
        val best = autoRank
        if (selected != null && best != null && rank >= best) return
        autoRank = rank
        val reason = when {
            synced != null -> SubtitlePickLog.Reason.Synced
            rememberedExplicit && pick.language == preferred.firstOrNull() -> SubtitlePickLog.Reason.Remembered
            else -> SubtitlePickLog.Reason.Default
        }
        AutoSyncLog.log(SubtitlePickLog.line(pick, items, reason))
        apply(pick)
    }

    /** Hafızaya yazmadan seçimi uygular. */
    private fun apply(item: SubtitleItem?) {
        cancelAutoSync()
        clearAutoSyncNotice()
        loadJob?.cancel()
        timeline = null
        loadedCues = emptyList()
        offsetMs = 0L
        rate = 1.0
        selected = item
        status = SubtitleStatus.Idle
        when (item) {
            null -> {
                playback.disableEmbeddedSubtitles()
                refresh()
            }
            is SubtitleItem.Embedded -> {
                playback.selectEmbeddedSubtitle(item.index)
                refresh()
            }
            is SubtitleItem.External -> {
                playback.disableEmbeddedSubtitles()
                status = SubtitleStatus.Loading
                refresh()
                loadJob = scope.launch { loadExternal(item) }
            }
        }
    }

    private suspend fun loadExternal(item: SubtitleItem.External) {
        val target = request
        val saved = withContext(io) { memory.sync(target, item.track.url) }
        when (val result = loader.load(item.track)) {
            is SubtitleLoad.Loaded -> {
                if (selected != item || target !== request) return
                val newTimeline = withContext(computation) { SubtitleTimeline(result.cues) }
                if (selected != item) return
                timeline = newTimeline
                loadedCues = result.cues
                offsetMs = saved.offsetMs
                rate = saved.rate
                status = SubtitleStatus.Idle
                if (userChose) remember(item.language)
                refresh()
            }
            is SubtitleLoad.Failed -> {
                if (selected != item) return
                badUrls += item.track.url
                selected = null
                autoRank = null
                status = SubtitleStatus.Failed
                refresh()
                // Kullanıcı seçmediyse sıradaki aday denenir; seçtiyse hata bildirimi yeter.
                autoSelect()
                maybeTranslate()
            }
        }
    }

    /**
     * Otomatik açılan Türkçe altyazı okunuyor ama neredeyse boşsa (ör. yalnızca çevirmen adı) açılamamış sayılır: sıradaki aday
     * denenir, Türkçe kalmadıysa çeviri başlar. Video süresi öğrenilince karar verilir; kullanıcının seçimine dokunulmaz.
     */
    private fun skipNearlyEmptyTurkish() {
        if (userChose || timeline == null) return
        val track = (selected as? SubtitleItem.External)?.track ?: return
        if (track.language != SubtitleTranslation.TARGET || track.kind == SubtitleKind.Translated) return
        if (!SubtitleTranslation.isNearlyEmpty(loadedCues.size, playback.durationMs())) return
        SubtitleDiag.d("Türkçe altyazı neredeyse boş, atlandı: satır=${loadedCues.size}")
        badUrls += track.url
        apply(null)
        autoRank = null
        autoSelect()
        maybeTranslate()
    }

    private fun setOffset(value: Long) = setSync(SubtitleSync(value, rate))

    private fun setSync(value: SubtitleSync) {
        val track = (selected as? SubtitleItem.External)?.track ?: return
        if (timeline == null || (value.offsetMs == offsetMs && value.rate == rate)) return
        offsetMs = value.offsetMs
        rate = value.rate
        refresh()
        saveOffsetJob?.cancel()
        val target = request
        saveOffsetJob = persist.launch {
            delay(SAVE_DEBOUNCE_MS)
            SubtitleDiag.d("altyazı senkron kaydı içerik=${SubtitleMemory.offsetKey(target)} ofset=${value.offsetMs}")
            memory.saveSync(target, track.url, value)
        }
    }

    private fun saveOffset() {
        val track = (selected as? SubtitleItem.External)?.track ?: return
        val value = SubtitleSync(offsetMs, rate)
        val target = request
        persist.launch { memory.saveSync(target, track.url, value) }
    }

    /** Şimdiki konumda görünmesi gereken satırları hesaplar; değiştiyse görünüme verir. */
    private fun refresh() {
        val sink = sink ?: return
        val active = timeline?.activeAt(playback.positionMs(), offsetMs, rate).orEmpty()
        if (active == shown) return
        shown = active
        sink(active)
    }

    companion object {
        private const val TICK_MS = 50L

        private const val RANK_STEP = 10

        /** Aynı dilde kaynak sırası: videonun içindekiler/akış/addon 0, çevrimiçi 1 + sağlayıcı sırası, otomatik çeviri en sonda. */
        private fun sourceRank(item: SubtitleItem): Int = when {
            item !is SubtitleItem.External -> 0
            item.track.kind == SubtitleKind.Online -> 1 + onlineRank(item.track.origin)
            // Gerçek Türkçe (her kaynaktan) her zaman çeviriden önce gelir.
            item.track.kind == SubtitleKind.Translated -> TRANSLATED_RANK
            else -> 0
        }

        private const val TRANSLATED_RANK = 5

        /** Çevrimiçi sağlayıcı önceliği: SubDL, OpenSubtitles, diğerleri. */
        internal fun onlineRank(origin: String): Int = when (origin) {
            "SubDL" -> 0
            "OpenSubtitles" -> 1
            else -> 2
        }

        /** `film.tr.srt` / `Film.Turkish.srt` -> `tr`; uzantıdan önceki parça dil değilse null. */
        fun languageFromFileName(name: String): String? {
            val stem = name.substringBeforeLast('.')
            val last = stem.split('.', '_', '-', ' ').lastOrNull { it.isNotBlank() } ?: return null
            if (last.length < 2 || last.any { !it.isLetter() }) return null
            return SubtitleLanguages.normalize(last)
        }
        private const val SAVE_DEBOUNCE_MS = 300L

        /** Otomatik eşitleme: ses dilimleri bu aralıkla toplanır. */
        internal const val AUTO_SYNC_TICK_MS = 500L

        /** Her 10 sn'lik yeni veride (100 dilim) yeniden hesaplanır (erken bitiş için). */
        private const val ANALYZE_EVERY_BINS = 100

        /** Oynarken bu kadar süre hiç ses dilimi gelmezse (sıkıştırılmış ses geçişi) "ses okunamıyor". */
        internal const val NO_AUDIO_MS = 15_000L
    }
}

/** Otomatik altyazı eşitlemesi günlüğü (etiket `PlayMatch`, yayında da yazar): yalnızca sayılar ve karar; altyazı metni ve adres yok. */
internal object AutoSyncLog {
    fun log(message: String) {
        android.util.Log.i("PlayMatch", message)
    }
}
