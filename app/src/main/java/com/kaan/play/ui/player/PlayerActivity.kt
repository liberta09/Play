package com.kaan.play.ui.player

import android.media.AudioManager
import android.content.pm.ActivityInfo
import com.kaan.play.BuildConfig
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import com.kaan.play.PlayApp
import com.kaan.play.StartupGuardRules
import com.kaan.play.StartupWindowGuard
import com.kaan.play.R
import com.kaan.play.data.db.DownloadStatus
import com.kaan.play.data.download.DownloadedSubtitleLoader
import com.kaan.play.data.library.WatchRules
import com.kaan.play.data.model.AgeRating
import com.kaan.play.data.model.MediaDetail
import com.kaan.play.data.model.MediaType
import com.kaan.play.data.player.AudioLanguagePolicy
import com.kaan.play.data.player.DubAudioRules
import com.kaan.play.data.player.AudioPlayabilityRules
import com.kaan.play.data.player.AudioTrackLearning
import com.kaan.play.data.player.AutoRetryPolicy
import com.kaan.play.data.player.AudioTrackRules
import com.kaan.play.data.player.TurkishAudioNotice
import com.kaan.play.i18n.AppLanguage
import com.kaan.play.data.player.TurkishAudioTrackRules
import com.kaan.play.data.player.TurkishAudioVerifier
import com.kaan.play.data.player.TurkishTrackMatch
import com.kaan.play.data.player.TurkishVerifyDecision
import com.kaan.play.data.player.SleepTimerOption
import com.kaan.play.data.player.SleepTimerRules
import com.kaan.play.data.provider.LiveCatalogRules
import com.kaan.play.data.settings.SettingsRepository
import com.kaan.play.data.settings.ThemeMode
import com.kaan.play.data.settings.ThemeRules
import com.kaan.play.data.provider.LiveRoutePlanner
import com.kaan.play.data.provider.LiveSourceRoute
import com.kaan.play.data.provider.LiveZapChannel
import com.kaan.play.data.provider.LiveZapListHolder
import com.kaan.play.data.provider.LiveZapListSource
import com.kaan.play.data.provider.LiveZapRequestSequencer
import com.kaan.play.data.provider.LiveZapRules
import com.kaan.play.data.provider.LiveZapTicket
import com.kaan.play.data.stream.ContentIdentity
import com.kaan.play.data.stream.PlayTarget
import com.kaan.play.data.stream.StreamRequest
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import com.kaan.play.data.stream.DeviceCodecs
import com.kaan.play.data.stream.PlayableStream
import com.kaan.play.data.stream.TorrentLinks
import com.kaan.play.data.stream.ranked
import com.kaan.play.data.subtitle.SubtitleDiag
import com.kaan.play.data.subtitle.SubtitleItem
import com.kaan.play.data.subtitle.SubtitleKind
import com.kaan.play.data.subtitle.SubtitleLanguages
import com.kaan.play.data.subtitle.SubtitleLoader
import com.kaan.play.data.subtitle.SubtitleMemory
import com.kaan.play.data.subtitle.SubtitleProvider
import com.kaan.play.data.subtitle.TrackLoader
import com.kaan.play.ui.theme.PlayTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * Tam ekran yatay oynatıcı. Ekran açık kalır. Konum her 10 sn'de bir, duraklatınca, kaynak değişince,
 * bitince ve etkinlik durunca (Geri dahil) geçmişe yazılır; kurallar [WatchRules]'tadır.
 *
 * Kaynak seçimi [SourceCoordinator]'dadır: "Kaynağı otomatik seç" açıkken kaynak listesi beklenmez, kaynaklar arka planda yüklenirken
 * uygun ilk kaynakla başlanır; kaynak/altyazı/ses/çözünürlük oynatıcının içinden değiştirilir.
 */
class PlayerActivity : AppCompatActivity() {

    private lateinit var session: PlaySession
    private var portraitPlayback by mutableStateOf(false)
    private var orientationManuallyChosen = false
    private var autoPortraitEnabled = false
    private lateinit var controller: PlaybackController
    private lateinit var subtitles: SubtitleController
    private lateinit var autoNext: AutoNextController

    /** Çevrimiçi oynatmada kaynak seçimi; indirilmiş kopyada (çevrimdışı) null. */
    private var coordinator by mutableStateOf<SourceCoordinator?>(null)
    private var activeTarget by mutableStateOf<PlayTarget?>(null)
    private var resolvedAgeRating by mutableStateOf<AgeRating?>(null)
    private var sessionDetailKey: Pair<MediaType, Int>? = null
    private var sessionDetailDeferred: Deferred<MediaDetail?>? = null

    /** Şu an oynayan akış (kaynak değişince güncellenir); sonraki bölümde "aynı eklenti" bundan bulunur. */
    private var currentStream: PlayableStream? = null

    /** Seçili ses parçası Türkçe mi (dosyanın içindeki dublaj): üst çubukta/panelde "Dublajlı (gömülü ses)". */
    private var embeddedDub by mutableStateOf(false)

    /** Kullanıcı sesi elle seçtiyse otomatik Türkçe ses seçimi dokunmaz; kaynak değişince aynı dil aranır. */
    private var userAudioChosen = false
    private var userAudioLanguage: String? = null
    private var preferDub = true
    private var tryUntilTurkishAudio = SettingsRepository.DEFAULT_TRY_SOURCES_UNTIL_TURKISH_AUDIO
    private var autoDubSwitchSetting = SettingsRepository.DEFAULT_AUTO_DUB_SWITCH
    private var revertOnSelectedFailureSetting = SettingsRepository.DEFAULT_REVERT_ON_SELECTED_FAILURE
    private var autoRetryLimitSetting = SettingsRepository.DEFAULT_AUTO_SOURCE_RETRY_LIMIT
    private var audioProbeTimeoutSeconds = SettingsRepository.DEFAULT_AUDIO_PROBE_TIMEOUT_SECONDS
    private lateinit var audioVerifier: TurkishAudioVerifier
    private var audioVerificationScanning by mutableStateOf(false)
    private var audioVerificationNotice by mutableStateOf<TurkishAudioNotice?>(null)
    private var pendingDubRevertStream: PlayableStream? = null
    private var audioTrackBanner by mutableStateOf<String?>(null)
    private var unknownAudioHintStreamUrl: String? = null
    private var learnedAppliedForUrl: String? = null
    private var pendingAudioLearnJob: Job? = null
    private var slowConnectionPromptVisible by mutableStateOf(false)
    private var slowConnectionPromptedSession = false
    private var slowConnectionModeState = SettingsRepository.DEFAULT_SLOW_CONNECTION_MODE
    private var suggestSlowConnectionState = SettingsRepository.DEFAULT_SUGGEST_SLOW_CONNECTION
    private var testSimulatedOffline = false
    private var networkCallback: android.net.ConnectivityManager.NetworkCallback? = null
    private var waitingForInternetJob: Job? = null
    private var alreadyRetriedOnNetworkReturn = false
    private var waitingStartTimeMs = 0L

    /** Sonraki bölüme geçiliyor: bu bölüm "izlendi" yazılır, oynatıcı hataları (kapanan torrent vb.) gösterilmez. */
    private var leaving = false
    private var finishedForAdvance = false

    /** Resim içinde resim (yalnızca dokunmatik cihaz; Ayarlar > Oynatıcı anahtarı). PiP'te oynatıcı ekranı yerine yalnızca video + altyazı. */
    private var pip: PictureInPicture? = null
    private var inPip by mutableStateOf(false)
    private var pipEnabled = SettingsRepository.DEFAULT_PIP_ENABLED
    private var pipVisited by mutableStateOf(false)
    private var sleepStopped = false
    private var launchingOtherActivity = false

    /** PiP'ten büyütülüp Geri ile kapanırken uygulamanın ana görevine (oynatıcıyı açan ekrana) dönülür; pencere kapatılınca dönülmez. */
    private var returnToAppOnFinish = true

    /** Bu yüklemenin sayaçları (başlangıç konumu, gerçekten oynanan süre, sona sarma): sahte bitiş kuralı [PlaybackEndRules]. */
    private val loadTracker = PlaybackLoadTracker(SystemClock::elapsedRealtime)

    /** Bölümler paneli: tek aktif kaynak araması; yeni seçim öncekini iptal eder. */
    private var episodeJob: Job? = null

    /** CloudStream dizilerinde sıradaki bölümün dataUrl adresi. */
    private var nextCsDataUrl: String? = null

    /** Dikey kaydırmayla ses/parlaklık; dokunmatik olmayan cihazlarda (TV/kumanda) null. */
    private var levels: DeviceLevels? = null

    /** İntro/özet/jenerik/önizleme atlama düğmeleri ve isteğe bağlı otomatik atlama (TheIntroDB + chapter işaretleri). */
    private lateinit var skips: SkipController

    private var liveZapKey: String? = null
    private var liveZapChannels: List<LiveZapChannel> = emptyList()
    private var currentZapIndex by mutableIntStateOf(-1)
    private var canZapChannels by mutableStateOf(false)
    private var pendingZapIndex: Int? = null
    private val zapSequencer = LiveZapRequestSequencer()
    private var pendingZapTicket: LiveZapTicket? = null
    private var zapJob: Job? = null
    private var bannerJob: Job? = null
    private var noticeJob: Job? = null
    private var liveChannelBanner by mutableStateOf<String?>(null)
    private var liveZapSwitching by mutableStateOf(false)
    private var liveNotice by mutableStateOf<String?>(null)
    private var playbackLocked = false
    private var lastZapConsumedDownTime = -1L
    private var activeZapRollback: ZapRollback? = null
    private var autoSourceSetting = true
    private val sessionFailedRouteKeys = LinkedHashSet<String>()
    private var currentChannelRoutes: List<LiveSourceRoute> = emptyList()
    private var currentRouteIndex = 0
    private var allLiveRoutesExhausted by mutableStateOf(false)
    private var routeSwitchJob: Job? = null

    private data class ZapRollback(
        val previousSession: PlaySession,
        val previousStream: PlayableStream?,
        val previousIndex: Int,
        val previousRoutes: List<LiveSourceRoute>,
        val previousRouteIndex: Int,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        val intentSafe = intent?.getBooleanExtra(StartupGuardRules.EXTRA_SAFE_WINDOW, false) ?: false
        val storedSafe = StartupGuardRules.isSafeWindow(this)
        if (StartupGuardRules.shouldUseSafeTheme(intentSafe, storedSafe)) {
            setTheme(R.style.Theme_Play_Safe)
        }
        super.onCreate(savedInstanceState)
        val incomingIntent = intent ?: run {
            finish()
            return
        }
        val parsed = parseSessionSafely(incomingIntent) ?: run {
            finish()
            return
        }
        session = parsed
        if (BuildConfig.DEBUG) {
            // Test: oturumun başlangıç konumunu zorla (ör. sahte bitiş için filmin süresinden uzun). Yayın derlemesinde okunmaz.
            val forcedStartMs = incomingIntent.getLongExtra("play_test_start_ms", -1L)
            if (forcedStartMs >= 0L) {
                session = session.copy(startPositionMs = forcedStartMs)
                android.util.Log.i("PlayerActivity", "play_test_start_ms: $forcedStartMs")
            }
        }
        activeTarget = parsed.target
        closePreviousPlayer()
        orientationManuallyChosen = savedInstanceState?.getBoolean("play_orientation_manual",
            VideoOrientationPolicy.wasManuallyChosen(parsed.orientationManuallyChosen, parsed.portraitMode))
            ?: VideoOrientationPolicy.wasManuallyChosen(parsed.orientationManuallyChosen, parsed.portraitMode)
        if (parsed.fromAutoNext) noTransition(open = true)
        val incomingZapKey = PlaySession.liveZapKey(incomingIntent)
        liveZapKey = incomingZapKey
        val holderChannels = LiveZapListHolder.get(incomingZapKey) ?: emptyList()
        val zapCatalogId = PlaySession.liveCatalogId(incomingIntent)
        val zapSource = LiveZapRules.sourceFor(zapCatalogId, holderChannels.isNotEmpty())
        val isLiveSession = parsed.offline == null && LiveCatalogRules.isLiveRequest(parsed.target.request)
        liveZapChannels = if (isLiveSession) holderChannels else emptyList()
        val rawZapIdx = PlaySession.liveZapIndex(incomingIntent)
        currentZapIndex = when {
            !isLiveSession || liveZapChannels.isEmpty() -> -1
            rawZapIdx in liveZapChannels.indices -> rawZapIdx
            !parsed.liveChannelKey.isNullOrBlank() -> liveZapChannels.indexOfFirst { it.channelKey == parsed.liveChannelKey }
            else -> 0
        }
        canZapChannels = isLiveSession && zapSource != LiveZapListSource.Unavailable && liveZapChannels.isNotEmpty()
        currentChannelRoutes = if (isLiveSession) {
            liveZapChannels.getOrNull(currentZapIndex)?.routes?.takeIf { it.isNotEmpty() }
                ?: listOfNotNull(LiveRoutePlanner.routeFromRequest(parsed.target.request))
        } else emptyList()
        currentRouteIndex = 0
        allLiveRoutesExhausted = false
        if (isLiveSession) {
            showLiveChannelBanner(parsed.target.title, switching = false)
        }
        val container = (application as PlayApp).container
        autoPortraitEnabled = runBlocking { container.settings.autoPortraitVideos.first() }
        val restoredPortrait = savedInstanceState?.getBoolean("play_portrait_mode", parsed.portraitMode) ?: parsed.portraitMode
        applyPlaybackOrientation(if (orientationManuallyChosen || autoPortraitEnabled) restoredPortrait else false)
        if (!isLiveSession && parsed.offline == null) {
            val targetRating = parsed.target.ageRating?.takeIf { it.isNotBlank() }
            val targetRegion = parsed.target.ageRatingRegion?.takeIf { it.isNotBlank() }
            if (targetRating != null && targetRegion != null) {
                resolvedAgeRating = AgeRating(targetRating, targetRegion)
            } else if (parsed.target.request.tmdbId > 0) {
                lifecycleScope.launch {
                    resolvedAgeRating = sessionDetailAsync(parsed.target.request.type, parsed.target.request.tmdbId).await()?.ageRating
                }
            }
        }

        runCatching {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            volumeControlStream = AudioManager.STREAM_MUSIC
            if (DeviceLevels.supportsTouch(this)) {
                levels = DeviceLevels(window, getSystemService(AUDIO_SERVICE) as AudioManager, contentResolver)
            }
        }.onFailure { t ->
            android.util.Log.w("PlayerActivity", "Pencere bayrakları başlatma hatası: ${t.message}")
        }

        val offline = session.offline
        // Torrent motoru bu oynatıcı kapanana dek açık kalır (kapanınca geçici dosyalar silinir).
        container.torrentEngine.retain()
        val bigBuffer = if (BuildConfig.DEBUG) {
            PlayerNoticeLogic.testForceStall = intent.getBooleanExtra("test_force_stall", PlayerNoticeLogic.testForceStall)
            intent.getBooleanExtra("test_big_buffer", PlayerNoticeLogic.testBigBuffer)
        } else false
        controller = PlaybackController(
            this, container.httpClient,
            offlineCache = offline?.let { container.downloads.cache },
            torrentUrl = container.torrentServer::urlFor,
            bigBuffer = bigBuffer,
        )
        setUpNightModeAndSleepTimer()
        setUpPictureInPicture()
        skips = SkipController(
            scope = lifecycleScope,
            request = { session.target.request },
            provider = container.skipSegmentProvider,
            settings = container.settings.skipPlayback,
            seekTo = controller::seekTo,
            startPositionMs = session.startPositionMs,
        )
        skips.attach(controller.player)
        controller.onExplicitSeek = { target ->
            loadTracker.onSeek(target, controller.durationMs())
            if (BuildConfig.DEBUG) android.util.Log.d("PlayMatch", "sarma: hedef=%.1f dk".format(java.util.Locale.ROOT, target / 60_000.0))
        }
        controller.player.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                followVideoOrientation(videoSize)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                loadTracker.onIsPlayingChanged(isPlaying)
                if (isPlaying) sleepStopped = false
                updatePip()
                if (!isPlaying) {
                    saveProgress() // duraklatma
                    // Yalnızca gerçek duraklatma/bitiş; tamponlama beklemesi eşitleme başlatmaz.
                    if (!controller.player.playWhenReady || controller.player.playbackState == Player.STATE_ENDED) requestCloudSync()
                }
                broadcastPartyControlIfHost()
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    broadcastPartyControlIfHost()
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    // Oynamadan biten yükleme (kaldığı yer kaynağın süresini aşıyor): kayıt, kapanış, sonraki bölüm, uyku yok.
                    if (isPrematureEnd()) {
                        onPrematureEnd()
                        return
                    }
                    saveProgress() // konum süreye eşitlenir: izlendi
                    // Uyku zamanlayıcısı "Bölüm/Film sonunda": sonraki bölüme geçilmez, oynatıcı bittiği yerde durur.
                    if (SleepTimerRules.blocksAutoNext(controller.sleepTimer.state)) {
                        onSleepTimerExpired()
                        return
                    }
                    // Dizide sonraki bölüm varsa geçişi kart üstlenir (kapanmaz); yoksa eskisi gibi kapan.
                    if (!autoNext.onEnded()) finish()
                }
            }
        })
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.settings.autoPortraitVideos.collect { enabled ->
                    autoPortraitEnabled = enabled
                    followVideoOrientation(controller.player.videoSize)
                }
            }
        }
        autoNext = AutoNextController(
            scope = lifecycleScope,
            target = session.target,
            config = { AutoNextConfig(container.settings.autoNext.first(), container.settings.autoNextSeconds.first()) },
            findNext = ::findNextEpisode,
            prepare = ::prepareNext,
            onAdvance = ::advanceTo,
            onNoNext = {
                Toast.makeText(this@PlayerActivity, R.string.player_no_next_episode, Toast.LENGTH_SHORT).show()
            },
        )
        autoNext.start()
        subtitles = SubtitleController(
            scope = lifecycleScope,
            playback = controller,
            request = session.target.request,
            // İndirilmiş kopya: altyazılar yalnızca indirilenler (yerel dosya), altyazı addon'larına ve çevrimiçi aramaya
            // sorulmaz; kullanıcının dosyadan eklediği altyazı yine okunur.
            loader = SubtitleDiag.loader(
                if (offline != null) {
                    val downloaded = DownloadedSubtitleLoader(offline.subtitleFiles)
                    TrackLoader { track ->
                        if (SubtitleLoader.isLocal(track.url)) container.subtitleLoader.load(track) else downloaded.load(track)
                    }
                } else {
                    container.translatedSubtitles.loader(container.subtitleLoader)
                },
            ),
            memory = container.subtitleMemory,
            provider = if (offline != null) SubtitleProvider { emptyFlow() } else SubtitleDiag.provider(container.subtitleProvider),
            preferredLanguage = { container.settings.subtitleLanguage.first() },
            persist = container.appScope,
            // İndirilmiş kopyada çevrimiçi altyazı da aranmaz; otomatik çeviri yalnızca çevrimiçi izlemede.
            translation = if (offline == null) container.translationEngine else null,
            translationStore = if (offline == null) container.translatedSubtitles else null,
        )
        subtitles.start()
        // Kullanıcı kararı 2026-12-21: dublajlı seste otomatik eşitleme yok (kural AutoSyncAudioRules). Özgün dil TMDB
        // ayrıntısından (oturumda zaten istenir); 2 sn'de gelmezse bilinmiyor sayılır (yalnızca kaynağın dublaj işareti).
        subtitles.autoSyncAudioCheck = {
            val audio = controller.audioTracks().firstOrNull { it.selected }
            val request = session.target.request
            val original = if (request.tmdbId > 0) {
                withTimeoutOrNull(2_000L) { sessionDetailAsync(request.type, request.tmdbId).await() }?.originalLanguage
            } else {
                null
            }
            com.kaan.play.data.subtitle.AutoSyncAudioRules.check(currentStream?.dubbed == true, audio?.language, audio?.label, original)
        }
        if (BuildConfig.DEBUG) {
            // Teşhis: otomatik eşitleme erken bitmeden 3 dk dinlesin (gerçek veri dökümü için; yayında okunmaz).
            subtitles.debugFullListen = intent.getBooleanExtra("play_autosync_full", false)
            scheduleDebugContentSwitch()
        }
        // Teşhis (yalnızca debug): videonun içindeki parçalar ve geçerli seçim.
        lifecycleScope.launch {
            snapshotFlow { subtitles.items.filterIsInstance<SubtitleItem.Embedded>().map { it.language } }
                .collect { SubtitleDiag.d("videonun içindeki altyazılar: $it") }
        }
        lifecycleScope.launch {
            snapshotFlow { subtitles.selected }.collect { item ->
                SubtitleDiag.d(
                    when (item) {
                        null -> "seçim: kapalı"
                        is SubtitleItem.Embedded -> "seçim: videonun içindeki parça ${item.index} dil=${item.language}"
                        is SubtitleItem.External -> {
                            val origin = if (item.track.kind == SubtitleKind.Local) "dosya" else item.track.origin
                            "seçim: ${item.track.kind} $origin dil=${item.language}"
                        }
                    },
                )
            }
        }
        // Ses parçaları değişince (kaynak yüklendi / kaynak değişti): Türkçe ses otomatik seçimi ve elle seçimin korunması.
        lifecycleScope.launch {
            snapshotFlow { controller.ui.tracksVersion }.collect { syncAudio() }
        }

        val settings = container.settings
        slowConnectionModeState = runBlocking { settings.slowConnectionMode.first() }
        suggestSlowConnectionState = runBlocking { settings.suggestSlowConnection.first() }
        lifecycleScope.launch { settings.slowConnectionMode.collect { slowConnectionModeState = it } }
        lifecycleScope.launch { settings.suggestSlowConnection.collect { suggestSlowConnectionState = it } }
        if (offline == null) {
            // Ayarlar: tek seferlik okuma (milisaniyeler); oynatma başlamadan önce bilinmeli.
            autoSourceSetting = runBlocking { settings.autoSource.first() }
            preferDub = runBlocking { settings.preferDub.first() }
            controller.setPreferredAudioLanguages(AudioLanguagePolicy.preferredLanguages(preferDub))
            tryUntilTurkishAudio = runBlocking { settings.trySourcesUntilTurkishAudio.first() }
            autoDubSwitchSetting = runBlocking { settings.autoDubSwitch.first() }
            revertOnSelectedFailureSetting = runBlocking { settings.revertOnSelectedFailure.first() }
            autoRetryLimitSetting = runBlocking { settings.autoSourceRetryLimit.first() }
            audioProbeTimeoutSeconds = runBlocking { settings.audioProbeTimeoutSeconds.first() }
        }
        audioVerifier = TurkishAudioVerifier(scanTimeoutMs = audioProbeTimeoutSeconds * 1000L)

        if (offline == null) {
            val sources = createSourceCoordinator(session.target.request)
            coordinator = sources
            controller.onFirstFrame = {
                allLiveRoutesExhausted = false
                coordinator?.onFirstFrame()
                evaluateTurkishAudio()
                container.torrentEngine.onFirstFrame()
                val ticket = pendingZapTicket
                val targetZapIdx = pendingZapIndex
                if (targetZapIdx != null && (ticket == null || zapSequencer.isLatest(ticket))) {
                    currentZapIndex = targetZapIdx
                    pendingZapIndex = null
                    pendingZapTicket = null
                }
                activeZapRollback = null
                if (liveZapSwitching) {
                    liveZapSwitching = false
                    showLiveChannelBanner(session.target.title, switching = false)
                }
                if (!session.noHistory && LiveCatalogRules.isLiveRequest(session.target.request)) {
                    val channelKey = session.liveChannelKey
                        ?: LiveCatalogRules.channelGroupKey(session.target.title)
                    if (channelKey.isNotBlank()) {
                        lifecycleScope.launch { container.liveChannels.markWatched(channelKey) }
                    }
                }
                if (BuildConfig.DEBUG && intent.getBooleanExtra("play_test_slow_prompt", false) && !slowConnectionPromptedSession) {
                    intent.removeExtra("play_test_slow_prompt")
                    val isTorrent = currentStream?.url?.let(TorrentLinks::isMagnet) == true
                    if (offline == null && !isTorrent) {
                        slowConnectionPromptedSession = true
                        lifecycleScope.launch {
                            delay(1_200L)
                            if (!leaving) slowConnectionPromptVisible = true
                        }
                    }
                }
                if (BuildConfig.DEBUG && PlayerNoticeLogic.testForceStall) {
                    PlayerNoticeLogic.testForceStall = false
                    lifecycleScope.launch {
                        delay(5_000L)
                        if (!leaving && session.offline == null && coordinator?.phase == SourcePhase.Playing) {
                            coordinator?.forceStallForTest(11_000L)
                        }
                    }
                }
                if (BuildConfig.DEBUG) {
                    val failAfterMs = intent.getLongExtra("play_test_fail_after_ms", 0L)
                    val repeatsLeft = intent.getIntExtra("play_test_fail_repeats", 1)
                    if (failAfterMs > 0 && repeatsLeft > 0) {
                        intent.putExtra("play_test_fail_repeats", repeatsLeft - 1)
                        if (repeatsLeft - 1 <= 0) {
                            intent.removeExtra("play_test_fail_after_ms")
                        }
                        lifecycleScope.launch {
                            delay(failAfterMs)
                            if (!leaving && session.offline == null && coordinator?.phase == SourcePhase.Playing) {
                                android.util.Log.d("PlayMatch", "play_test_fail_after_ms tetiklendi ($failAfterMs ms, kalan=$repeatsLeft) -> ERROR_CODE_IO_NETWORK_CONNECTION_CLOSED (-1004)")
                                controller.player.stop()
                                controller.onFailure?.invoke("ERROR_CODE_IO_NETWORK_CONNECTION_CLOSED (-1004)")
                            }
                        }
                    }
                }
                if (BuildConfig.DEBUG) {
                    val testOfflineSec = intent.getIntExtra("play_test_offline_seconds", 0)
                    if (testOfflineSec > 0) {
                        intent.removeExtra("play_test_offline_seconds")
                        lifecycleScope.launch {
                            delay(3500L)
                            if (!leaving && session.offline == null) {
                                android.util.Log.i("PlayerActivity", "play_test_offline_seconds tetiklendi ($testOfflineSec sn)")
                                testSimulatedOffline = true
                                val savedPos = controller.positionMs().takeIf { it > 0 } ?: (controller.player.currentPosition.takeIf { it > 0 } ?: 0L)
                                controller.player.pause()
                                onControllerFailure("java.io.IOException: TEST_SIMULATED_OFFLINE", coordinator)

                                delay(testOfflineSec * 1000L)
                                if (!leaving) {
                                    android.util.Log.i("PlayerActivity", "play_test_offline_seconds bitti -> onNetworkReturned")
                                    testSimulatedOffline = false
                                    onNetworkReturned(savedPos)
                                }
                            }
                        }
                    }
                }
            }
            controller.onDurationKnown = { coordinator?.onDuration(it) }
            controller.onFailure = { detail -> onControllerFailure(detail, coordinator) }
            controller.onTransientRecovery = { detail -> if (!leaving) coordinator?.onTransientRefresh(detail) }
            lifecycleScope.launch {
                snapshotFlow { Pair(coordinator, coordinator?.phase) }.collect { (coord, phase) ->
                    if (coord != null && phase == SourcePhase.Failed && !leaving) {
                        if (LiveCatalogRules.isLiveRequest(session.target.request)) {
                            handleLiveSourceCoordinatorFailed(coord)
                        } else if (activeZapRollback != null) {
                            revertFailedLiveZap()
                        }
                    }
                }
            }
            // Arabelleğe alma sırasında takılma analizi (500 ms aralıkla)
            lifecycleScope.launch {
                snapshotFlow { controller.ui.buffering }
                    .collectLatest { buffering ->
                        if (!buffering || leaving || session.offline != null) return@collectLatest
                        while (isActive) {
                            delay(500)
                            val coord = coordinator ?: break
                            val tracker = controller.stallTracker
                            coord.checkStall(
                                firstFrameRendered = tracker.firstFrameRendered,
                                isSeeking = tracker.isSeeking,
                                currentStallStartMs = tracker.currentStallStartMs,
                                pastStalls = tracker.pastStalls,
                            )
                            val isTorrent = currentStream?.url?.let(TorrentLinks::isMagnet) == true
                            if (com.kaan.play.data.net.SlowConnectionPromptRules.shouldShowPrompt(
                                    suggestEnabled = suggestSlowConnectionState,
                                    slowModeEnabled = slowConnectionModeState,
                                    promptedThisSession = slowConnectionPromptedSession,
                                    isOffline = false,
                                    isTorrent = isTorrent,
                                    firstFrameRendered = tracker.firstFrameRendered,
                                    isSeeking = tracker.isSeeking,
                                    currentBufferingStartMs = tracker.currentStallStartMs,
                                    nowMs = tracker.now(),
                                )
                            ) {
                                slowConnectionPromptedSession = true
                                slowConnectionPromptVisible = true
                            }
                        }
                    }
            }
            // Türkçe ses izi doğrulama zaman aşımı ve iz değişikliklerini düzenli kontrol et.
            lifecycleScope.launch {
                snapshotFlow { Pair(audioVerificationScanning, controller.ui.firstFrameRendered) }
                    .collectLatest { (scanning, _) ->
                        if (!scanning || leaving) return@collectLatest
                        while (isActive && audioVerificationScanning && !leaving) {
                            evaluateTurkishAudio()
                            delay(400L)
                        }
                    }
            }
            // Torrent açılınca dosya boyutu panelde ve üst çubukta görünsün.
            container.torrentServer.onOpened = { magnet, size ->
                runOnUiThread { coordinator?.reportSize(magnet, size) }
            }
            sources.start(
                initial = if (session.autoSource) null else session.stream,
                fallbacks = session.fallbacks,
                startMs = session.startPositionMs,
            )
        } else {
            val stream = session.stream
            if (stream != null) {
                currentStream = stream
                subtitles.setStream(stream)
            }
            lifecycleScope.launch {
                val item = container.downloads.mediaItem(offline.downloadId)
                if (item == null) {
                    controller.markUnavailable()
                } else {
                    loadTracker.reset(session.startPositionMs)
                    controller.loadDownloaded(item, session.startPositionMs)
                }
            }
        }

        val initialTheme = runBlocking { container.settings.themeMode.first() }
        val initialPerf = runBlocking { container.settings.performanceMode.first() }
        try {
            StartupWindowGuard.checkDebugFailSetContent(intent)
            setContent {
            val mode by container.settings.themeMode.collectAsStateWithLifecycle(initialValue = initialTheme)
            val performanceMode by container.settings.performanceMode.collectAsStateWithLifecycle(initialValue = initialPerf)
            val resolvedTheme = ThemeRules.resolve(mode, isSystemInDarkTheme()).let {
                if (it == ThemeMode.Light) ThemeMode.Dark else it
            }
            PlayTheme(themeMode = resolvedTheme, performanceMode = performanceMode) {
                val isSeries = AutoNextRules.canShowNextEpisodeButton(session.target.request.type, session.target.request.season, session.target.request.episode, session.target.request.addonType, 1L)
                val currentPartySession by container.watchPartyManager.session.collectAsStateWithLifecycle()
                val isPartyActive = currentPartySession != null &&
                    currentPartySession!!.room.tmdbId == (activeTarget ?: session.target).request.tmdbId
                val isHost = isPartyActive && currentPartySession!!.isHost
                val isGuest = isPartyActive && !currentPartySession!!.isHost
                val baseTarget = activeTarget ?: session.target
                // PiP'ten dönünce yaş etiketi ve "kaldığın yerden" bildirimi yeniden gösterilmez.
                val shownTarget = androidx.compose.runtime.remember(baseTarget, pipVisited) {
                    if (pipVisited) baseTarget.copy(ageRating = null, ageRatingRegion = null) else baseTarget
                }
                if (inPip) PipPlayerView(controller, subtitles) else PlayerScreen(
                    controller = controller,
                    subtitles = subtitles,
                    target = shownTarget,
                    showResumeNotice = session.autoResumed && session.startPositionMs > 0 && !pipVisited,
                    canSwitchSource = offline == null,
                    levels = levels,
                    autoNext = autoNext,
                    onAutoNextCancel = ::cancelAutoNext,
                    onNextEpisode = if (isSeries) ::onNextEpisodeClicked else null,
                    coordinator = coordinator,
                    initialStream = session.stream,
                    offlineStream = if (offline != null) session.stream else null,
                    embeddedDub = embeddedDub,
                    onAudioChosen = ::onAudioChosen,
                    skips = skips,
                    getTorrentLoadSnapshot = container.torrentEngine::getLoadSnapshot,
                    canZapChannels = canZapChannels,
                    onZapChannel = if (canZapChannels) ::zapChannel else null,
                    onZapKeyConsumed = { downTime -> lastZapConsumedDownTime = downTime },
                    liveChannelBanner = liveChannelBanner,
                    liveZapSwitching = liveZapSwitching,
                    liveNotice = liveNotice,
                    allLiveRoutesExhausted = allLiveRoutesExhausted,
                    onScanLiveProvider = if (offline == null && LiveCatalogRules.isLiveRequest((activeTarget ?: session.target).request)) ::scanAnotherLiveProvider else null,
                    audioVerificationScanning = audioVerificationScanning,
                    audioVerificationNotice = audioVerificationNotice,
                    onClearAudioVerificationNotice = { audioVerificationNotice = null },
                    onStopTurkishAudioScan = ::stopTurkishAudioScan,
                    onNextAudioTrack = ::selectNextAudioTrack,
                    audioTrackBanner = audioTrackBanner,
                    onClearAudioTrackBanner = { audioTrackBanner = null },
                    onAcceptDubSuggestion = ::acceptDubSuggestionWithVerification,
                    slowPromptVisible = slowConnectionPromptVisible,
                    onEnableSlowConnection = {
                        slowConnectionPromptVisible = false
                        slowConnectionModeState = true
                        container.appScope.launch { container.settings.setSlowConnectionMode(true) }
                    },
                    onDismissSlowPrompt = { slowConnectionPromptVisible = false },
                    ageRating = resolvedAgeRating?.rating?.takeUnless { pipVisited },
                    ageRatingRegion = resolvedAgeRating?.region?.takeUnless { pipVisited },
                    onLockedChanged = { playbackLocked = it; updatePip() },
                    watchPartySession = if (isPartyActive) currentPartySession else null,
                    isWatchPartyHost = isHost,
                    isWatchPartyGuest = isGuest,
                    onWatchPartyResync = {
                        val packet = container.watchPartyManager.realtimeClient.latestControl.value
                        if (packet != null) {
                            controller.seekTo(packet.positionMs)
                            if (packet.playing && !controller.player.isPlaying) {
                                controller.player.play()
                            } else if (!packet.playing && controller.player.isPlaying) {
                                controller.pause()
                            }
                            controller.speed = packet.speed
                        }
                    },
                    portraitMode = portraitPlayback,
                    onToggleOrientation = if (DeviceLevels.supportsTouch(this)) ({ orientationManuallyChosen = true; applyPlaybackOrientation(!portraitPlayback) }) else null,
                    onBack = ::finish,
                )
            }
        }
            StartupGuardRules.recordSuccess(this, "PlayerActivity")
        } catch (e: RuntimeException) {
            StartupWindowGuard.handleStartupContentFailure(this, "PlayerActivity", e)
            return
        }
        // TV Box zırhı: Immersive mode setContent sonrasında güvenle uygulanır
        enterImmersive()

        // Oynatma sürerken konumu düzenli kaydet; sadece ekran görünürken çalışır.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(WatchRules.SAVE_INTERVAL_MS)
                    if (controller.ui.isPlaying) saveProgress()
                }
            }
        }
        // Sonraki bölüm kartı: yarım saniyede bir konuma bakar (geri sayım yalnızca oynarken işler).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(AUTO_NEXT_TICK_MS)
                    updatePip()
                    // Sahte bitişte (kaynak değişimi bekleniyor) konum yanlış kaynağın sonudur: kart, geçiş ve uyku sayacı işlemez.
                    if (controller.ui.ended && isPrematureEnd()) continue
                    tickSleepTimer()
                    if (!SleepTimerRules.blocksAutoNext(controller.sleepTimer.state)) autoNext.tick(
                        nowMs = SystemClock.elapsedRealtime(),
                        positionMs = controller.positionMs(),
                        durationMs = controller.durationMs(),
                        playing = controller.ui.isPlaying,
                        ended = controller.ui.ended,
                    )
                    skips.tick(controller.positionMs(), controller.ui.isPlaying)
                }
            }
        }

        // Watch Party senkronizasyonu
        val partyManager = container.watchPartyManager
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(5000L)
                    val activeSession = partyManager.session.value
                    if (activeSession != null && activeSession.isHost && activeSession.room.tmdbId == session.target.request.tmdbId) {
                        if (controller.ui.isPlaying) {
                            partyManager.broadcastControl(
                                positionMs = controller.positionMs(),
                                isPlaying = controller.ui.isPlaying,
                                speed = controller.ui.speed,
                            )
                        }
                    }
                }
            }
        }
        lifecycleScope.launch {
            partyManager.realtimeClient.controlEvents.collect { packet ->
                val activeSession = partyManager.session.value
                if (activeSession != null && !activeSession.isHost && activeSession.room.tmdbId == session.target.request.tmdbId) {
                    val action = partyManager.syncRules.evaluateSync(
                        localCurrentPositionMs = controller.positionMs(),
                        packet = packet,
                        nowMs = SystemClock.elapsedRealtime(),
                    )
                    if (action != null) {
                        if (action.shouldSeek) {
                            controller.seekTo(action.targetPositionMs)
                        }
                        if (action.isPlaying && !controller.player.isPlaying) {
                            controller.player.play()
                        } else if (!action.isPlaying && controller.player.isPlaying) {
                            controller.pause()
                        }
                        if (controller.speed != action.speed) {
                            controller.speed = action.speed
                        }
                    }
                }
            }
        }
        lifecycleScope.launch {
            partyManager.contentTransitionEvents.collect { packet ->
                val activeSession = partyManager.session.value
                if (activeSession != null && !activeSession.isHost) {
                    val isDifferent = packet.tmdbId != session.target.request.tmdbId ||
                        packet.season != session.target.request.season ||
                        packet.episode != session.target.request.episode
                    if (isDifferent) {
                        Toast.makeText(
                            this@PlayerActivity,
                            R.string.watch_party_host_next_episode_notice,
                            Toast.LENGTH_SHORT,
                        ).show()
                        val mediaType = com.kaan.play.data.model.MediaType.fromTmdb(packet.mediaType)
                            ?: com.kaan.play.data.model.MediaType.Tv
                        val baseTarget = session.target
                        val target = baseTarget.copy(
                            title = packet.title.ifBlank { baseTarget.title },
                            request = baseTarget.request.copy(
                                tmdbId = packet.tmdbId,
                                type = mediaType,
                                season = packet.season,
                                episode = packet.episode,
                                title = packet.title.ifBlank { baseTarget.request.title },
                            ),
                        )
                        val nextSession = PlaySession(
                            target = target,
                            stream = null,
                            startPositionMs = 0L,
                            autoSource = true,
                        )
                        startActivity(nextSession.toIntent(this@PlayerActivity))
                        noTransition(open = false)
                        finish()
                    }
                }
            }
        }
        lifecycleScope.launch {
            partyManager.roomClosedNotification.collect {
                Toast.makeText(
                    this@PlayerActivity,
                    R.string.watch_party_room_closed_notice,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        launchingOtherActivity = false
    }

    override fun onStart() {
        super.onStart()
        // Dönüşte (ör. başka uygulamadan) kontroller açık gelir; oynatma kullanıcıya bırakılır.
        enterImmersive()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enterImmersive()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!::controller.isInitialized) return
        // PiP penceresinde oynarken durmaz; pencere kapatılınca [onPictureInPictureModeChanged] duraklatıp kaydeder.
        if (inPip || isInPipModeSafe()) {
            if (PipRules.pauseOnScreenOff(inPip = true, screenOn = isScreenOn())) pauseForScreenOff()
            return
        }
        controller.player.pause()
        saveProgress()
        requestCloudSync()
        if (::subtitles.isInitialized) {
            subtitles.flush()
        }
    }

    /** Çıkışta pencere parlaklığı bırakılır; sistem değeri geçerli olur. */
    override fun finish() {
        levels?.restoreBrightness()
        // PiP oynatıcıyı ayrı bir göreve taşır: kapanınca son uygulamalarda boş "Play" kaydı kalmasın.
        // Başka bir oynatıcı bu görevde açılıyorsa (sonraki bölüm) görev kaldırılmaz.
        if (pipVisited && isTaskRoot && !launchingOtherActivity) {
            if (returnToAppOnFinish) bringAppTaskToFront()
            finishAndRemoveTask()
        } else {
            super.finish()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (::session.isInitialized && ::controller.isInitialized) {
            val isLive = session.offline == null && LiveCatalogRules.isLiveRequest(session.target.request)
            val direction = PlayerKeys.zapDirectionForKeyCode(keyCode, isLive = isLive && canZapChannels)
            if (direction != 0 && !leaving && !playbackLocked) {
                if (event.repeatCount == 0 && event.downTime != lastZapConsumedDownTime) {
                    lastZapConsumedDownTime = event.downTime
                    zapChannel(direction)
                }
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            LiveZapListHolder.remove(liveZapKey)
        }
        levels?.restoreBrightness()
        pip?.unregister()
        if (activePlayer?.get() === this) activePlayer = null
        if (::controller.isInitialized) {
            controller.release()
            val container = (application as PlayApp).container
            container.torrentServer.onOpened = null
            container.torrentEngine.release()
        }
    }

    private fun createSourceCoordinator(request: StreamRequest): SourceCoordinator {
        val container = appContainer
        val testDelayDubbedMs = if (BuildConfig.DEBUG) intent.getLongExtra("play_test_delay_dubbed_ms", 0L) else 0L
        val streamsSource: (StreamRequest) -> kotlinx.coroutines.flow.Flow<com.kaan.play.data.stream.StreamResult> =
            if (testDelayDubbedMs > 0L) {
                { req ->
                    kotlinx.coroutines.flow.flow {
                        container.streams.streams(req).collect { res ->
                            if (res is com.kaan.play.data.stream.StreamResult.Found && res.streams.any { it.dubbed }) {
                                kotlinx.coroutines.delay(testDelayDubbedMs)
                            }
                            emit(res)
                        }
                    }
                }
            } else {
                container.streams::streams
            }
        return SourceCoordinator(
            scope = lifecycleScope,
            request = request,
            streamsFor = streamsSource,
            askedFor = container.streams::sources,
            preferenceFor = container.sourceMemory::get,
            remember = container.sourceMemory::remember,
            sizeProbe = container.sizeProbe::size,
            runtimeFor = ::expectedRuntimeMinutes,
            verdicts = container.streamVerdicts,
            maxHeight = DeviceCodecs.maxDecodableHeight(),
            preferDub = preferDub,
            autoSource = autoSourceSetting,
            autoDubSwitch = autoDubSwitchSetting,
            revertOnSelectedFailure = revertOnSelectedFailureSetting,
            autoRetryLimit = AutoRetryPolicy.limitOrNull(autoRetryLimitSetting),
            loadBlocked = { container.wrongContentBlocks.ensureLoaded(); container.sourceHealth.ensureLoaded() },
            isSourceBlocked = { src -> container.wrongContentBlocks.isBlockedCached(request, src, session.target.title, request.year) },
            persistSourceBlock = { src -> container.wrongContentBlocks.block(request, src, session.target.title, request.year) },
            persistAudioSyncReport = { src -> container.audioSyncReports.increment(src) },
            isBlacklistedHost = { url -> container.sourceHealth.isUrlBlacklistedCached(url) },
            onSourceFirstFrame = { stream -> container.sourceHealth.recordSuccess(stream.source, stream.url) },
            onSourceFailure = { stream, detail -> container.sourceHealth.recordFailure(stream.source, stream.url, detail) },
            load = ::loadStream,
            pausePlayback = controller::pause,
            position = ::resumePositionMs,
            clock = SystemClock::elapsedRealtime,
            sourceProbe = { stream ->
                container.sourceProbe.probe(stream.url, stream.headers, timeoutMs = 1_500L)
            },
            isOffline = session.offline != null,
            isWatchPartyGuest = { val party = container.watchPartyManager.session.value; party != null && !party.isHost },
            onAutoDubSwitch = ::prepareAutoDubSwitch,
            isRenderingCurrentLoad = {
                controller.ui.firstFrameRendered && controller.player.playbackState == androidx.media3.common.Player.STATE_READY
            },
        )
    }

    private fun showLiveChannelBanner(title: String, switching: Boolean) {
        liveChannelBanner = title
        liveZapSwitching = switching
        bannerJob?.cancel()
        if (!switching) {
            bannerJob = lifecycleScope.launch {
                delay(3_000L)
                liveChannelBanner = null
            }
        }
    }

    private fun showLiveNotice(message: String) {
        liveNotice = message
        noticeJob?.cancel()
        noticeJob = lifecycleScope.launch {
            delay(4_500L)
            liveNotice = null
        }
    }

    private fun zapChannel(direction: Int) {
        if (!canZapChannels || leaving || liveZapChannels.size <= 1) return
        val base = (pendingZapIndex ?: currentZapIndex).takeIf { it in liveZapChannels.indices } ?: 0
        val nextIdx = LiveZapRules.nextAvailableIndex(liveZapChannels, base, direction) ?: return
        val targetChannel = liveZapChannels[nextIdx]
        pendingZapIndex = nextIdx
        val ticket = zapSequencer.issue(nextIdx)
        pendingZapTicket = ticket
        liveNotice = null
        showLiveChannelBanner(targetChannel.title, switching = true)
        routeSwitchJob?.cancel()
        zapJob?.cancel()
        zapJob = lifecycleScope.launch {
            val found = discoverFirstLiveRouteStreams(targetChannel.routes, startIndex = 0, title = targetChannel.title, markEmptyFailed = true)
            if (!zapSequencer.isLatest(ticket)) return@launch
            if (found == null) {
                pendingZapIndex = null
                pendingZapTicket = null
                liveZapSwitching = false
                showLiveChannelBanner(session.target.title, switching = false)
                showLiveNotice(getString(R.string.live_zap_reverted))
                return@launch
            }
            val (routeIdx, route, streams) = found
            val rollback = activeZapRollback ?: ZapRollback(
                previousSession = session,
                previousStream = currentStream,
                previousIndex = currentZapIndex.takeIf { it in liveZapChannels.indices } ?: base,
                previousRoutes = currentChannelRoutes,
                previousRouteIndex = currentRouteIndex,
            )
            activeZapRollback = rollback
            currentChannelRoutes = targetChannel.routes
            currentRouteIndex = routeIdx
            allLiveRoutesExhausted = false
            controller.clearError()
            startLiveRouteCoordinator(
                route = route,
                title = targetChannel.title,
                posterUrl = targetChannel.logoUrl,
                channelKey = targetChannel.channelKey,
                streams = streams,
            )
        }
    }

    private fun scanAnotherLiveProvider() {
        if (leaving || !LiveCatalogRules.isLiveRequest(session.target.request)) return
        val nextIdx = LiveRoutePlanner.nextUntriedRouteIndex(
            routes = currentChannelRoutes,
            currentIndex = currentRouteIndex,
            failedKeys = sessionFailedRouteKeys,
        )
        if (nextIdx == null) {
            showLiveNotice(getString(R.string.live_route_not_found))
            return
        }
        switchToLiveRoute(
            startRouteIndex = nextIdx,
            statusNotice = getString(R.string.live_route_retrying),
            markFailedOnEmpty = true,
            revertZapIfExhausted = false,
        )
    }

    private fun handleLiveSourceCoordinatorFailed(failedCoordinator: SourceCoordinator) {
        if (leaving || coordinator !== failedCoordinator) return
        val currentRoute = currentChannelRoutes.getOrNull(currentRouteIndex)
            ?: LiveRoutePlanner.routeFromRequest(session.target.request)
        if (currentRoute != null) {
            sessionFailedRouteKeys += LiveRoutePlanner.routeKey(currentRoute)
        }
        val nextIdx = LiveRoutePlanner.nextUntriedRouteIndex(
            routes = currentChannelRoutes,
            currentIndex = currentRouteIndex,
            failedKeys = sessionFailedRouteKeys,
        )
        if (nextIdx != null) {
            switchToLiveRoute(
                startRouteIndex = nextIdx,
                statusNotice = getString(R.string.live_route_retrying),
                markFailedOnEmpty = true,
                revertZapIfExhausted = activeZapRollback != null,
            )
            return
        }
        if (activeZapRollback != null) {
            revertFailedLiveZap()
        } else {
            allLiveRoutesExhausted = true
            showLiveNotice(getString(R.string.live_route_not_found))
        }
    }

    private fun switchToLiveRoute(
        startRouteIndex: Int,
        statusNotice: String,
        markFailedOnEmpty: Boolean,
        revertZapIfExhausted: Boolean,
    ) {
        val routes = currentChannelRoutes
        if (routes.isEmpty()) {
            if (revertZapIfExhausted && activeZapRollback != null) {
                revertFailedLiveZap()
            } else {
                showLiveNotice(getString(R.string.live_route_not_found))
            }
            return
        }
        val channelTitle = session.target.title
        val channelLogo = session.target.posterPath
        val channelKey = session.liveChannelKey
        showLiveNotice(statusNotice)
        showLiveChannelBanner(channelTitle, switching = true)
        routeSwitchJob?.cancel()
        val avoidIdx = currentRouteIndex
        routeSwitchJob = lifecycleScope.launch {
            val found = discoverFirstLiveRouteStreams(
                routes = routes,
                startIndex = startRouteIndex,
                title = channelTitle,
                markEmptyFailed = markFailedOnEmpty,
                excludeIndex = avoidIdx,
            )
            if (found == null) {
                liveZapSwitching = false
                if (revertZapIfExhausted && activeZapRollback != null) {
                    revertFailedLiveZap()
                } else {
                    allLiveRoutesExhausted = allLiveRoutesExhausted || (coordinator?.phase == SourcePhase.Failed)
                    showLiveChannelBanner(channelTitle, switching = false)
                    showLiveNotice(getString(R.string.live_route_not_found))
                }
                return@launch
            }
            val (foundIdx, route, streams) = found
            currentRouteIndex = foundIdx
            allLiveRoutesExhausted = false
            controller.clearError()
            startLiveRouteCoordinator(
                route = route,
                title = channelTitle,
                posterUrl = channelLogo,
                channelKey = channelKey,
                streams = streams,
            )
        }
    }

    private fun startLiveRouteCoordinator(
        route: LiveSourceRoute,
        title: String,
        posterUrl: String?,
        channelKey: String?,
        streams: List<PlayableStream>,
    ) {
        coordinator?.cancel()
        val newRequest = LiveZapRules.toStreamRequest(route, title)
        val newTarget = PlayTarget(
            request = newRequest,
            title = title,
            posterPath = posterUrl,
        )
        session = session.copy(
            target = newTarget,
            stream = streams.first(),
            fallbacks = streams.drop(1),
            startPositionMs = 0L,
            autoSource = false,
            liveChannelKey = channelKey,
        )
        activeTarget = newTarget
        // Kanal değişti: altyazı katmanı yeni kanal için sıfırdan kurulur (eski kanalın araması/kaydı yeni kanala karışmaz).
        subtitles.retarget(newRequest)
        val nextCoord = createSourceCoordinator(newRequest)
        coordinator = nextCoord
        controller.onDurationKnown = { nextCoord.onDuration(it) }
        controller.onFailure = { detail -> onControllerFailure(detail, nextCoord) }
        nextCoord.start(initial = streams.first(), fallbacks = streams.drop(1), startMs = 0L)
    }

    private suspend fun discoverFirstLiveRouteStreams(
        routes: List<LiveSourceRoute>,
        startIndex: Int,
        title: String,
        markEmptyFailed: Boolean,
        excludeIndex: Int = -1,
    ): Triple<Int, LiveSourceRoute, List<PlayableStream>>? {
        if (routes.isEmpty()) return null
        val start = startIndex.coerceIn(0, routes.lastIndex)
        for (offset in routes.indices) {
            val idx = (start + offset) % routes.size
            if (idx == excludeIndex) continue
            val route = routes[idx]
            val key = LiveRoutePlanner.routeKey(route)
            if (key in sessionFailedRouteKeys) continue
            val request = LiveZapRules.toStreamRequest(route, title)
            val collected = withTimeoutOrNull(8_000L) {
                AutoNextRules.collect(appContainer.streams.streams(request), preferredAddonId = null)
            }.orEmpty().filter { !it.url.isNullOrBlank() }
            if (collected.isNotEmpty()) {
                return Triple(idx, route, collected)
            }
            if (markEmptyFailed) {
                sessionFailedRouteKeys += key
            }
        }
        return null
    }

    private fun revertFailedLiveZap() {
        val rollback = activeZapRollback ?: return
        activeZapRollback = null
        pendingZapIndex = null
        pendingZapTicket = null
        liveZapSwitching = false
        allLiveRoutesExhausted = false
        routeSwitchJob?.cancel()
        coordinator?.cancel()
        controller.clearError()
        session = rollback.previousSession
        activeTarget = rollback.previousSession.target
        subtitles.retarget(rollback.previousSession.target.request)
        currentZapIndex = rollback.previousIndex
        currentChannelRoutes = rollback.previousRoutes
        currentRouteIndex = rollback.previousRouteIndex
        val restored = createSourceCoordinator(rollback.previousSession.target.request)
        coordinator = restored
        controller.onDurationKnown = { restored.onDuration(it) }
        controller.onFailure = { detail -> onControllerFailure(detail, restored) }
        restored.start(
            initial = rollback.previousStream,
            fallbacks = rollback.previousSession.fallbacks,
            startMs = 0L,
        )
        showLiveChannelBanner(rollback.previousSession.target.title, switching = false)
        showLiveNotice(getString(R.string.live_zap_reverted))
    }

    // ---- kaynak ----

    /**
     * [SourceCoordinator] kaynağı oynatıcıya verir (ilk başlangıç, otomatik geçiş, elle seçim, geri dönüş). Torrent kaynaktan başka
     * kaynağa geçilirken eski torrent oturumu kapatılır; altyazı hafızası ve ses seçimi korunur (dublajlı kaynakta otomatik altyazı yok).
     */
    private fun loadStream(stream: PlayableStream, startMs: Long) {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            runOnUiThread { loadStream(stream, startMs) }
            return
        }
        if (BuildConfig.DEBUG && PlayerNoticeLogic.simulateSkipOnce) {
            PlayerNoticeLogic.simulateSkipOnce = false
            coordinator?.onFailure("TEST_SIMULATED_ERROR (500)")
            return
        }
        val previous = currentStream
        if (previous != null && previous.url != stream.url && TorrentLinks.isMagnet(previous.url)) {
            appContainer.torrentEngine.closeActive()
        }
        pendingAudioLearnJob?.cancel()
        currentStream = stream
        val isLive = LiveCatalogRules.isLiveRequest(session.target.request)
        val fromDubSuggestion = pendingDubRevertStream != null
        val shouldVerifyTurkish = session.offline == null && !isLive && !userAudioChosen && ((preferDub && tryUntilTurkishAudio && stream.dubbed) || fromDubSuggestion)
        val revertStream = pendingDubRevertStream
        pendingDubRevertStream = null
        if (::audioVerifier.isInitialized) {
            audioVerifier.begin(stream, shouldVerify = shouldVerifyTurkish, revertIfUnverified = revertStream)
            audioVerificationScanning = audioVerifier.scanning
        }
        skips.onSourceChanged(startMs)
        embeddedDub = false
        coordinator?.setCurrentAudioTurkish(false)
        coordinator?.setAudioTracksEvaluated(false)
        // Dublajlı kaynakta Türkçe altyazı gereksiz: otomatik seçim kapanır (kullanıcının elle seçtiğine dokunulmaz).
        if (stream.dubbed && coordinator?.isNotTurkish(stream) != true) subtitles.suppressAuto() else subtitles.resumeAuto()
        subtitles.setStream(stream)
        if (previous != null) saveProgress()
        loadTracker.reset(startMs, controller.player.isPlaying)
        controller.load(stream, startMs)
    }

    private fun prepareAutoDubSwitch(previous: PlayableStream, next: PlayableStream) {
        pendingDubRevertStream = previous
        if (::audioVerifier.isInitialized) {
            audioVerifier.resetForExplicitDubSwitch()
        }
    }

    private fun acceptDubSuggestionWithVerification() {
        val coord = coordinator ?: return
        pendingDubRevertStream = coord.current ?: currentStream
        if (::audioVerifier.isInitialized) {
            audioVerifier.resetForExplicitDubSwitch()
        }
        coord.acceptDubSuggestion()
    }

    private fun stopTurkishAudioScan() {
        if (::audioVerifier.isInitialized) {
            audioVerifier.stopByUser()
        }
        audioVerificationScanning = false
        audioVerificationNotice = null
    }

    private fun evaluateTurkishAudio(): Boolean {
        if (!::audioVerifier.isInitialized || !audioVerifier.scanning) {
            audioVerificationScanning = false
            return false
        }
        val coord = coordinator ?: return false
        val stream = currentStream ?: return false
        val decision = audioVerifier.evaluate(
            stream = stream,
            tracks = controller.allAudioTrackInfos(),
            playbackStarted = controller.ui.firstFrameRendered,
            nowMs = SystemClock.elapsedRealtime(),
            remainingDubbedCandidates = coord.dubbedCandidatesExcluding(emptySet()).filterNot { audioVerifier.hasFailedVerification(it.url) },
            remainingAlternativeCandidates = coord.alternativeCandidatesExcluding(emptySet()).filterNot { audioVerifier.hasFailedVerification(it.url) },
            lastWorking = coord.lastWorkingStream,
            sizes = coord.sizes,
            maxHeight = DeviceCodecs.maxDecodableHeight(),
            maySwitch = coord.maySwitchForAudio(),
        )
        if (audioVerifier.hasFailedVerification(stream.url)) coord.markCurrentNotTurkish()
        return when (decision) {
            TurkishVerifyDecision.KeepWaiting -> true
            is TurkishVerifyDecision.SelectTrack -> {
                controller.selectAudio(decision.index)
                true
            }
            TurkishVerifyDecision.Verified -> {
                audioVerificationScanning = false
                coord.markCurrentVerifiedWorking()
                coord.setCurrentAudioTurkish(true)
                coord.setAudioTracksEvaluated()
                false
            }
            is TurkishVerifyDecision.TryNextDubbed -> {
                audioVerificationScanning = false
                audioVerificationNotice = decision.notice
                coord.switchAfterUnverifiedDub(decision.stream, "turkce-ses-yok-kanitli-${decision.notice}")
                true
            }
            is TurkishVerifyDecision.FallbackToAlternative -> {
                audioVerificationScanning = false
                audioVerificationNotice = decision.notice
                coord.switchAfterUnverifiedDub(decision.stream, "turkce-ses-yok-kanitli-${decision.notice}")
                true
            }
            is TurkishVerifyDecision.ContinueCurrent -> {
                audioVerificationScanning = false
                audioVerificationNotice = decision.notice
                // Etiketi dublajlı ama sesi Türkçe değil ve bu kaynakta kalınıyor: otomatik altyazı açılır.
                if (coord.isNotTurkish(stream)) subtitles.resumeAuto()
                android.util.Log.d("PlayMatch", "ses yüzünden kaynak değiştirilmedi (${decision.notice}), çalan kaynakta kalınıyor")
                false
            }
            TurkishVerifyDecision.KeepUnlabeled -> {
                // Etiket yok: Türkçe olmadığına kanıt yok, çalan ses ve kaynak korunur (1.4.2).
                audioVerificationScanning = false
                coord.markDubLabelOnly(stream.url)
                coord.setAudioTracksEvaluated()
                android.util.Log.d("PlayMatch", "Türkçe ses etiketle doğrulanamadı; etiketsiz parça var, kaynak ve ses korunuyor")
                false
            }
        }
    }

    /**
     * Ses parçaları var ama hiçbiri çalınamıyorsa (görüntü sessiz oynardı) kaynak koordinatörüne bildirilir: otomatik modda sıradaki
     * kaynağa geçilir, elle seçilmişse kısa ileti çıkar. Tanı satırı adres içermez (yalnızca biçim/kanal/dil/destek).
     */
    private fun checkAudioPlayable() {
        val all = controller.allAudioTrackInfos()
        if (all.isEmpty()) return
        android.util.Log.i(
            "PlayMatch",
            "ses parçaları: ${AudioPlayabilityRules.describe(all)} etiketler=[${all.joinToString("; ") { DubAudioRules.describeTrack(it) }}]",
        )
        if (AudioPlayabilityRules.isUnplayable(all)) coordinator?.onAudioUnplayable()
    }

    /** Ses parçası listesi değişti: elle seçilen dil korunur; yoksa Türkçe ses izi doğrulama veya otomatik seçim çalışır. */
    private fun syncAudio() {
        checkAudioPlayable()
        val handledByVerifier = evaluateTurkishAudio()
        val tracks = controller.audioTracks()
        if (tracks.isEmpty()) {
            embeddedDub = false
            return
        }
        fun lang(t: AudioTrack) = SubtitleLanguages.normalize(t.language)
        if (!handledByVerifier) {
            if (userAudioChosen) {
                val wanted = userAudioLanguage
                val match = if (wanted != null) tracks.firstOrNull { lang(it) == wanted } else null
                if (match != null && !match.selected) controller.selectAudio(match.index)
            } else if (session.offline == null) {
                // Ses dili sırası (Kullanıcı kararı 2026-11-23): Türkçe dublaj (açıksa) → İngilizce → dosyanın varsayılanı.
                // 1.4.2: etiketsiz parça "Türkçe değil" sayılmaz; çalıyorsa sabitlenir, İngilizceye geçilmez.
                applyAutoAudioChoice()
            } else if (preferDub) {
                val turkish = tracks.firstOrNull { TurkishAudioTrackRules.isTurkishTrack(it.language, it.label) }
                if (turkish != null && !turkish.selected) controller.selectAudio(turkish.index)
            }
        }
        val selected = tracks.firstOrNull { it.selected }
        val isTurkishTrack = selected != null && TurkishAudioTrackRules.isTurkishTrack(selected.language, selected.label)
        embeddedDub = isTurkishTrack &&
            (tracks.size > 1 || currentStream?.dubbed == true)
        // Seçim henüz uygulanmamış olsa da kaynakta çalınabilir Türkçe ses varsa otomatik geçiş yapılmaz (1.4.5).
        val turkishAvailable = preferDub && !userAudioChosen &&
            TurkishAudioTrackRules.findTurkishTrack(controller.allAudioTrackInfos()) is TurkishTrackMatch.Supported
        if (embeddedDub || isTurkishTrack || turkishAvailable) {
            coordinator?.setCurrentAudioTurkish(true)
        }
        coordinator?.setAudioTracksEvaluated()
        val infos = controller.allAudioTrackInfos()
        val supported = infos.filter { it.isSupported }
        val stream = currentStream
        val streamUrl = stream?.url
        if (session.offline == null && !userAudioChosen && !audioVerificationScanning && stream != null && streamUrl != null && supported.size > 1 && !AudioTrackRules.hasAnyLanguageInfo(infos)) {
            if (learnedAppliedForUrl != streamUrl) {
                learnedAppliedForUrl = streamUrl
                val reqSnapshot = session.target.request
                lifecycleScope.launch {
                    val matchedIdx = appContainer.audioTrackLearning.findMatch(stream, reqSnapshot, infos)
                    if (currentStream?.url != streamUrl || userAudioChosen || leaving) return@launch
                    if (matchedIdx != null) {
                        val currentSel = controller.allAudioTrackInfos().firstOrNull { it.isSelected }?.index
                        if (currentSel != matchedIdx) {
                            controller.selectAudio(matchedIdx)
                        }
                        audioTrackBanner = getString(R.string.player_audio_selecting_learned)
                    } else if (unknownAudioHintStreamUrl != streamUrl) {
                        unknownAudioHintStreamUrl = streamUrl
                        audioTrackBanner = getString(R.string.player_audio_unknown_hint)
                    }
                }
            }
        }
        // Türkçe ses seçiliyken Türkçe altyazıya gerek yok; yoksa otomatik altyazı yeniden açılır.
        if (embeddedDub) subtitles.suppressAuto() else if (currentStream?.dubbed != true) subtitles.resumeAuto()
    }

    /** Sabitlenen etiketsiz parça (kaynak adresi + dizin): aynı parça için ayar tekrar tekrar gönderilmez. */
    private var pinnedAudio: Pair<String, Int>? = null

    /**
     * Otomatik ses seçimi ([AudioLanguagePolicy.chooseWithReason]): değişiklik varsa tek satır karar günlüğü yazılır. Seçilecek
     * parça yoksa ve dublaj önceliği açıkken etiketsiz parça çalıyorsa o parça sabitlenir ([AudioLanguagePolicy.pinIndex]):
     * parça listesi sonradan değişse de oynatıcı kendi tercihiyle başka dile geçmez.
     */
    private fun applyAutoAudioChoice() {
        val infos = controller.allAudioTrackInfos()
        val choice = AudioLanguagePolicy.chooseWithReason(infos, preferDub, streamDubbed = currentStream?.dubbed == true, userChose = userAudioChosen)
        if (choice != null) {
            val old = infos.firstOrNull { it.isSelected }
            val new = infos.firstOrNull { it.index == choice.index }
            android.util.Log.d("PlayMatch", DubAudioRules.decisionLine(choice.reason, DubAudioRules.describeTrack(old), DubAudioRules.describeTrack(new)))
            pinnedAudio = null
            controller.selectAudio(choice.index)
            return
        }
        val url = currentStream?.url ?: return
        val pin = AudioLanguagePolicy.pinIndex(infos, preferDub, userChose = userAudioChosen) ?: return
        if (pinnedAudio == url to pin) return
        pinnedAudio = url to pin
        android.util.Log.d("PlayMatch", "etiketsiz ses parçası sabitlendi: ${DubAudioRules.describeTrack(infos.firstOrNull { it.index == pin })} (parça=${infos.count { it.isSupported }})")
        controller.selectAudio(pin)
    }

    /** Alt çubuktan "Sonraki ses izi": sıradaki ses parçasına geçer ve elle seçim sayılır. */
    private fun selectNextAudioTrack() {
        val infos = controller.allAudioTrackInfos()
        val next = AudioTrackRules.nextTrack(infos) ?: return
        val hasLang = AudioTrackRules.hasAnyLanguageInfo(infos)
        onAudioChosen(next.index)
        val supportedPos = infos.filter { it.isSupported }.indexOfFirst { it.index == next.index }.coerceAtLeast(0) + 1
        val uiIso = AppLanguage.effective().iso
        val name = AudioTrackRules.displayNameForUi(
            track = next,
            displayIndexOneBased = supportedPos,
            fallbackLabel = { getString(R.string.player_audio_track, it) },
            languageDisplayName = { SubtitleLanguages.displayName(it, uiIso) },
        )
        audioTrackBanner = if (hasLang) name else getString(R.string.player_audio_unknown_named, name)
    }

    /** Kullanıcı sesi Parçalar panelinden seçti: dil hatırlanır (kaynak değişince aynı dil aranır), otomatik seçim ve tarama durur. */
    private fun onAudioChosen(index: Int) {
        val infos = controller.allAudioTrackInfos()
        val track = controller.audioTracks().firstOrNull { it.index == index } ?: return
        stopTurkishAudioScan()
        userAudioChosen = true
        coordinator?.setUserAudioChosen(true)
        userAudioLanguage = SubtitleLanguages.normalize(track.language)
        controller.selectAudio(index)
        scheduleAudioTrackLearning(index, infos)
    }

    private fun scheduleAudioTrackLearning(chosenIndex: Int, initialInfos: List<com.kaan.play.data.player.AudioTrackInfo>) {
        pendingAudioLearnJob?.cancel()
        val stream = currentStream ?: return
        if (session.offline != null) return
        val supported = initialInfos.filter { it.isSupported }
        if (supported.size <= 1 || AudioTrackRules.hasAnyLanguageInfo(supported)) return
        val streamUrl = stream.url
        val requestSnapshot = session.target.request
        pendingAudioLearnJob = lifecycleScope.launch {
            var activeMs = 0L
            while (isActive && !leaving && currentStream?.url == streamUrl) {
                delay(1_000L)
                if (controller.ui.isPlaying) {
                    activeMs += 1_000L
                    if (activeMs >= AudioTrackLearning.MIN_PLAYBACK_MS) {
                        val latestInfos = controller.allAudioTrackInfos()
                        val selectedIdx = latestInfos.firstOrNull { it.isSelected }?.index
                        if (selectedIdx == chosenIndex) {
                            appContainer.audioTrackLearning.record(stream, requestSnapshot, latestInfos, chosenIndex)
                        }
                        break
                    }
                }
            }
        }
    }

    // ---- otomatik sonraki bölüm ----

    private val appContainer get() = (application as PlayApp).container

    private fun onNextEpisodeClicked() {
        if (leaving) return
        autoNext.skipToNext()
    }

    /**
     * CloudStream eklentisiyle oynatılan dizide sıradaki (sezon, bölüm, dataUrl).
     */
    private suspend fun findNextCloudStreamEpisode(): Triple<Int, Int, String>? {
        val r = session.target.request
        val pluginId = r.pluginId ?: return null
        val contentUrl = r.contentUrl ?: return null
        val next = appContainer.csNextEpisodes.next(pluginId, contentUrl, r.dataUrl, r.season, r.episode) ?: return null
        return Triple(next.season, next.episode, next.dataUrl)
    }

    /**
     * İçerik doğrulaması için TMDB süresi (dk): film süresi; dizide önce o bölümün süresi, yoksa dizinin bölüm süresi.
     * Ağ/TMDB hatasında null: süre kontrolü yapılmaz (kaynak elenmez).
     */
    private fun sessionDetailAsync(type: MediaType, tmdbId: Int): Deferred<MediaDetail?> {
        val key = type to tmdbId
        val existing = sessionDetailDeferred
        if (sessionDetailKey == key && existing != null) return existing
        val created = lifecycleScope.async(Dispatchers.IO) {
            runCatching { appContainer.tmdb.detail(type, tmdbId) }.getOrNull()
        }
        sessionDetailKey = key
        sessionDetailDeferred = created
        return created
    }

    private suspend fun expectedRuntimeMinutes(request: com.kaan.play.data.stream.StreamRequest): Int? = runCatching {
        val detail = if (request.tmdbId > 0) sessionDetailAsync(request.type, request.tmdbId).await() else null
        val season = request.season
        val episode = request.episode
        if (request.type == MediaType.Tv && season != null && episode != null) {
            appContainer.tmdb.season(request.tmdbId, season).episodes.firstOrNull { it.number == episode }?.runtimeMinutes
                ?: detail?.runtimeMinutes
        } else {
            detail?.runtimeMinutes
        }
    }.getOrNull()

    /**
     * Bu bölümden sonraki (sezon, bölüm). Çevrimiçi: TMDB bölüm listesinden (aynı sezonun sonraki bölümü, bitince sonraki
     * sezonun ilki; yayımlanmamış/yok = son bölüm, null). İndirilmiş kopya: internet olmadığı için yalnızca indirilmiş bölümlerden.
     */
    private suspend fun findNextEpisode(): Pair<Int, Int>? {
        val r = session.target.request
        val season = r.season ?: return null
        val episode = r.episode ?: return null
        if (r.pluginId != null && !r.contentUrl.isNullOrBlank()) {
            val csNext = findNextCloudStreamEpisode()
            if (csNext != null) {
                nextCsDataUrl = csNext.third
                return csNext.first to csNext.second
            }
        }
        // Eklenti içeriğinin TMDB kimliği yoktur (eksi sayılı yerel kimlik): TMDB'ye sorulmaz.
        if (session.offline == null) return if (r.tmdbId > 0) appContainer.nextEpisodes.next(r.tmdbId, season, episode) else null
        return appContainer.downloads.rows.first()
            .filter {
                it.tmdbId == r.tmdbId && it.type == MediaType.Tv && it.status == DownloadStatus.Completed &&
                    (it.season > season || (it.season == season && it.episode > episode))
            }
            .minWithOrNull(compareBy({ it.season }, { it.episode }))
            ?.let { it.season to it.episode }
    }

    /**
     * Sonraki bölümü oynatmaya hazırlar: indirilmişse o kopya; yoksa izlenen eklentiyle aynısı önce olacak biçimde sıralı kaynaklar
     * ([AutoNextRules.order]). Hiç kaynak yoksa null (kart "Başka kaynak seç" der).
     */
    private suspend fun prepareNext(season: Int, episode: Int): NextPlayback? {
        val dataUrl = if (session.target.request.pluginId != null) {
            nextCsDataUrl ?: findNextCloudStreamEpisode()?.also { nextCsDataUrl = it.third }?.third ?: session.target.request.dataUrl
        } else session.target.request.dataUrl
        val request = session.target.request.copy(
            season = season,
            episode = episode,
            dataUrl = dataUrl,
            refresh = false,
        )
        val target = session.target.copy(
            request = request,
            ageRating = resolvedAgeRating?.rating ?: session.target.ageRating,
            ageRatingRegion = resolvedAgeRating?.region ?: session.target.ageRatingRegion,
        )
        autoNext.rememberPreparedTarget(target)
        appContainer.downloads.completedFor(request)?.let { return NextPlayback.Offline(target, it) }
        if (session.offline != null) return null
        val playing = currentStream
        val preferredAddonId = playing?.source?.addonId
        val found = AutoNextRules.collect(appContainer.streams.streams(request), preferredAddonId)
        val ordered = if (playing != null) AutoNextRules.order(found, playing) else found.ranked().take(AutoNextRules.MAX_CANDIDATES)
        return if (ordered.isEmpty()) null else NextPlayback.Online(target, ordered)
    }

    // ---- Bölümler paneli ----

    /** Bölümler paneli: oynayan bölümün sezonu (panel bu sezonla açılır). */
    fun playingSeason(): Int? = session.target.request.season

    /**
     * Bölümler paneli: [season] sezonunun bölümleri. Çevrimdışı oturumda yalnızca indirilmiş bölümler; eklentinin kendi
     * içeriğiyse (pluginId + contentUrl) eklentinin listesi; değilse TMDB. Alınamazsa null.
     */
    suspend fun loadEpisodes(season: Int): List<EpisodePanelRules.EpisodeRow>? {
        val request = session.target.request
        val tmdbId = request.tmdbId
        val playingSeason = request.season ?: return null
        val playingEpisode = request.episode ?: return null
        val history = runCatching { appContainer.library.watchHistory.first() }.getOrDefault(emptyList())
            .filter { it.tmdbId == tmdbId && it.type == MediaType.Tv }
        if (session.offline != null) {
            val downloaded = runCatching { appContainer.downloads.completedForSeason(tmdbId, season) }.getOrNull() ?: return null
            return EpisodePanelRules.mapDownloadedEpisodes(downloaded.map { it.episode }, season, playingSeason, playingEpisode, history)
        }
        val pluginId = request.pluginId
        val contentUrl = request.contentUrl
        if (!pluginId.isNullOrBlank() && !contentUrl.isNullOrBlank()) {
            val list = appContainer.csNextEpisodes.episodes(pluginId, contentUrl)
            if (!list.isNullOrEmpty()) {
                return EpisodePanelRules.mapPluginEpisodes(list, season, playingSeason, playingEpisode, request.dataUrl, history)
            }
        }
        if (tmdbId > 0) {
            val detail = runCatching { appContainer.tmdb.season(tmdbId, season) }.getOrNull() ?: return null
            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            return EpisodePanelRules.mapTmdbEpisodes(detail, season, playingSeason, playingEpisode, history, today)
        }
        return null
    }

    /**
     * Panelden seçilen bölüm: kaynak aranırken oynayan bölüm sürer (siyah ekran yok); bulunursa o bölüm açılır, bulunamazsa
     * kısa ileti çıkar ve oynayan bölüm aynen sürer. Yeni seçim önceki aramayı iptal eder.
     */
    fun openEpisode(season: Int, episode: Int, dataUrl: String?) {
        if (leaving) return
        episodeJob?.cancel()
        Toast.makeText(this, getString(R.string.episodes_panel_searching, season, episode), Toast.LENGTH_SHORT).show()
        episodeJob = lifecycleScope.launch {
            val next = try {
                prepareEpisode(season, episode, dataUrl)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (!isActive) return@launch
            if (next != null) {
                advanceTo(next, markWatched = false)
            } else {
                Toast.makeText(this@PlayerActivity, R.string.episodes_panel_source_not_found, Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** [prepareNext] ile aynı yol, ama sezon/bölüm/eklenti bölüm verisi panelden gelir ([prepareNext]'e dokunulmaz). */
    private suspend fun prepareEpisode(season: Int, episode: Int, dataUrl: String?): NextPlayback? {
        val request = session.target.request.copy(
            season = season,
            episode = episode,
            dataUrl = dataUrl ?: session.target.request.dataUrl,
            refresh = false,
        )
        val target = session.target.copy(
            request = request,
            ageRating = resolvedAgeRating?.rating ?: session.target.ageRating,
            ageRatingRegion = resolvedAgeRating?.region ?: session.target.ageRatingRegion,
        )
        appContainer.downloads.completedFor(request)?.let { return NextPlayback.Offline(target, it) }
        if (session.offline != null) return null
        val playing = currentStream
        val found = AutoNextRules.collect(appContainer.streams.streams(request), playing?.source?.addonId)
        val ordered = if (playing != null) AutoNextRules.order(found, playing) else found.ranked().take(AutoNextRules.MAX_CANDIDATES)
        return if (ordered.isEmpty()) null else NextPlayback.Online(target, ordered)
    }

    /**
     * Sonraki bölümü yeni bir oynatıcı etkinliğinde açar (altyazı, başlık, geçmiş hepsi o bölüm için sıfırdan kurulur) ve bunu
     * kapatır. Bu bölüm "izlendi" yazılır; önceki torrent oturumu kapatılır; kayıtlı konumu varsa oradan devam edilir.
     */
    private fun advanceTo(next: NextPlayback, markWatched: Boolean = true) {
        if (leaving) return
        leaving = true
        updatePip()
        lifecycleScope.launch {
            val container = appContainer
            val saved = container.library.progress(next.target)
            val resumeAt = saved?.takeIf {
                WatchRules.isResumable(it.positionMs, it.durationMs) && container.settings.alwaysResume.first()
            }?.positionMs ?: 0L
            val nextSession = when (next) {
                is NextPlayback.Online -> PlaySession(
                    target = next.target,
                    stream = next.streams.first(),
                    startPositionMs = resumeAt,
                    autoResumed = resumeAt > 0,
                    fallbacks = next.streams.drop(1),
                    fromAutoNext = true,
                )
                is NextPlayback.Offline -> PlaySession.offline(next.download, resumeAt, autoResumed = resumeAt > 0, fromAutoNext = true)
            }
            val activeParty = container.watchPartyManager.session.value
            if (activeParty != null && activeParty.isHost) {
                container.watchPartyManager.updatePartyContent(
                    tmdbId = next.target.request.tmdbId,
                    mediaType = next.target.request.type.tmdbPath,
                    season = next.target.request.season,
                    episode = next.target.request.episode,
                    title = next.target.title,
                )
            }
            // Panelden elle seçimde (markWatched = false) bu bölüm izlendi sayılmaz; gerçek konumu kaydedilir.
            if (markWatched) finishedForAdvance = true
            saveProgress() // markWatched ise bu bölüm izlendi
            if (currentStream?.url?.let(TorrentLinks::isMagnet) == true) container.torrentEngine.closeActive()
            SleepTimerHandoff.stash(controller.sleepTimer.state, SystemClock.elapsedRealtime())
            startActivity(nextSession.copy(portraitMode = portraitPlayback, orientationManuallyChosen = orientationManuallyChosen).toIntent(this@PlayerActivity))
            noTransition(open = false)
            finish()
        }
    }

    /** Gece modu (kalıcı ayar) ve uyku zamanlayıcısı (oturumluk) bu oynatıcıya bağlanır. */
    private fun setUpNightModeAndSleepTimer() {
        val container = appContainer
        controller.applyNightMode(runBlocking { container.settings.nightMode.first() })
        controller.onNightModeChanged = { enabled -> container.appScope.launch { container.settings.setNightMode(enabled) } }
        val timer = controller.sleepTimer
        val request = session.target.request
        timer.isSeries = AutoNextRules.canShowNextEpisodeButton(request.type, request.season, request.episode, request.addonType, 1L)
        timer.isLive = LiveCatalogRules.isLiveRequest(request)
        SleepTimerHandoff.take(SystemClock.elapsedRealtime())?.let(timer::restore)
        timer.onSelected = { option ->
            controller.player.volume = 1f
            // "Bölüm sonunda": açık bir sonraki bölüm kartı kapanır; sayaç zaten bu seçenekte işlemez (AutoNext değişmedi).
            if (option == SleepTimerOption.EndOfItem && ::autoNext.isInitialized && autoNext.phase != AutoNextPhase.Hidden) autoNext.cancel()
        }
        if (BuildConfig.DEBUG) {
            val testSeconds = intent.getIntExtra("play_sleep_test_seconds", 0)
            if (testSeconds > 0) {
                intent.removeExtra("play_sleep_test_seconds")
                timer.startTestSeconds(testSeconds)
                android.util.Log.i("PlayerActivity", "play_sleep_test_seconds: $testSeconds sn")
            }
        }
    }

    /**
     * Test (yalnızca debug): `play_test_switch_tmdb_id` verilmişse `play_test_switch_after_ms` sonra aynı oynatıcıya başka bir
     * içerik SINGLE_TOP ile gönderilir; sistem bunu [onNewIntent] ile iletir (ör. Watch Party'de içerik değişimi gibi).
     */
    private fun scheduleDebugContentSwitch() {
        val tmdbId = intent.getIntExtra("play_test_switch_tmdb_id", 0)
        if (tmdbId <= 0) return
        intent.removeExtra("play_test_switch_tmdb_id")
        val type = if (intent.getStringExtra("play_test_switch_type") == "tv") MediaType.Tv else MediaType.Movie
        val title = intent.getStringExtra("play_test_switch_title") ?: "Title"
        val afterMs = intent.getLongExtra("play_test_switch_after_ms", 20_000L)
        lifecycleScope.launch {
            delay(afterMs)
            val target = PlayTarget(request = StreamRequest(tmdbId = tmdbId, imdbId = null, type = type, title = title), title = title, posterPath = null)
            android.util.Log.i(
                "PlayerActivity",
                "play_test_switch: ${SubtitleMemory.offsetKey(session.target.request)} -> ${SubtitleMemory.offsetKey(target.request)}",
            )
            startActivity(
                PlaySession(target = target, stream = null, startPositionMs = 0L, autoSource = true)
                    .toIntent(this@PlayerActivity)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        }
    }

    /** Yarım saniyede bir: uyku zamanlayıcısı sayar, son 10 sn'de sesi kısar, süre dolunca duraklatır. */
    private fun tickSleepTimer() {
        val timer = controller.sleepTimer
        val result = timer.tick(SystemClock.elapsedRealtime(), controller.positionMs(), controller.durationMs(), controller.ui.isPlaying)
        if (!timer.state.active) return
        controller.player.volume = result.volume
        if (result.expired) onSleepTimerExpired()
    }

    /** Uyku zamanlayıcısı doldu: oynatma duraklar (oynatıcı kapanmaz), konum kaydedilir, ses eski seviyesine döner. */
    private fun onSleepTimerExpired() {
        // "Sonunda" seçeneği bittiğinde bu bölümün otomatik geçişi kalıcı olarak iptal edilir (zamanlayıcı temizlenince
        // sayaç yeniden işlese bile biten bölümden sonrakine atlanmasın).
        if (SleepTimerRules.blocksAutoNext(controller.sleepTimer.state) && ::autoNext.isInitialized) autoNext.cancel()
        controller.sleepTimer.clear()
        sleepStopped = true
        if (controller.player.playWhenReady) controller.pause()
        saveProgress()
        Toast.makeText(this, R.string.sleep_timer_stopped, Toast.LENGTH_LONG).show()
        lifecycleScope.launch {
            delay(SLEEP_VOLUME_RESTORE_DELAY_MS) // duraklatma ses çıkışına ulaşsın; sonra ses geri gelir
            controller.player.volume = 1f
        }
    }

    /** Kartta "İptal"/Geri: kart kapanır; video zaten bitmişse eskisi gibi oynatıcı da kapanır. */
    private fun cancelAutoNext() {
        autoNext.cancel()
        if (controller.ui.ended) finish()
    }

    /** Etkinlik geçişi animasyonsuz: bölümden bölüme geçiş kesintisiz görünür. */
    private fun followVideoOrientation(size: androidx.media3.common.VideoSize) {
        val portrait = VideoOrientationPolicy.resolve(DeviceLevels.supportsTouch(this), autoPortraitEnabled,
            orientationManuallyChosen, portraitPlayback, size.width, size.height,
            size.pixelWidthHeightRatio, size.unappliedRotationDegrees)
        if (portrait != portraitPlayback) applyPlaybackOrientation(portrait)
    }

    private fun applyPlaybackOrientation(portrait: Boolean) {
        portraitPlayback = portrait && DeviceLevels.supportsTouch(this)
        session = session.copy(portraitMode = portraitPlayback, orientationManuallyChosen = orientationManuallyChosen)
        requestedOrientation = if (portraitPlayback) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("play_portrait_mode", portraitPlayback)
        outState.putBoolean("play_orientation_manual", orientationManuallyChosen)
        super.onSaveInstanceState(outState)
    }

    private fun noTransition(open: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                if (open) OVERRIDE_TRANSITION_OPEN else OVERRIDE_TRANSITION_CLOSE,
                0,
                0,
            )
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    /** Duraklatma/bitiş anlarında da çağrılır: bitişte (ya da sonraki bölüme geçerken) konum süreye eşitlenir ("izlendi"). */
    private fun broadcastPartyControlIfHost() {
        val activeSession = (application as? PlayApp)?.container?.watchPartyManager?.session?.value
        if (activeSession != null && activeSession.isHost && activeSession.room.tmdbId == session.target.request.tmdbId) {
            appContainer.watchPartyManager.broadcastControl(
                positionMs = controller.positionMs(),
                isPlaying = controller.player.isPlaying,
                speed = controller.ui.speed,
            )
        }
    }

    /** Kaldığı yer diğer cihazlara geçsin; kayıt yazıldıktan sonra arka planda çalışır, oynatmayı bekletmez. */
    private fun requestCloudSync() =
        appContainer.cloudAutoSync.request(com.kaan.play.data.sync.CloudAutoSync.Reason.Playback)

    private fun saveProgress() {
        if (!::session.isInitialized || !::controller.isInitialized) return
        if (session.noHistory) return
        if (session.target.request.addonType in listOf("tv", "channel")) return
        val duration = controller.durationMs()
        if (duration <= 0 || controller.ui.error != null) return
        // Tek koruma (tüm kayıt yolları): sahte bitiş, süreyi aşan konum ya da süreyi aşan başlangıç konumu yazılmaz.
        if (!loadTracker.mayRecord(duration, controller.positionMs(), controller.ui.ended)) return
        val position = if (controller.ui.ended || finishedForAdvance) duration else controller.positionMs()
        val container = (application as PlayApp).container
        // Etkinlik kapanırken de tamamlansın diye uygulama kapsamında.
        container.appScope.launch { container.library.saveProgress(session.target, position, duration) }
    }

    // ---- resim içinde resim ----

    private fun setUpPictureInPicture() {
        val helper = PictureInPicture(this, controller)
        if (!helper.supported) return
        pip = helper
        helper.onScreenOff = {
            if (PipRules.pauseOnScreenOff(inPip || isInPipModeSafe(), screenOn = false)) pauseForScreenOff()
        }
        helper.register()
        val settings = appContainer.settings
        pipEnabled = runBlocking { settings.pipEnabled.first() }
        lifecycleScope.launch { settings.pipEnabled.collect { pipEnabled = it; updatePip() } }
    }

    private fun canEnterPip(): Boolean {
        val helper = pip ?: return false
        val phase = coordinator?.phase
        return PipRules.canEnter(
            supported = helper.supported,
            enabled = pipEnabled,
            playing = controller.player.playWhenReady && !controller.ui.ended,
            hasError = controller.ui.error != null,
            sourceBusy = phase == SourcePhase.Resolving || phase == SourcePhase.Failed,
            locked = playbackLocked,
            sleepStopped = sleepStopped,
            leaving = leaving || isFinishing || launchingOtherActivity,
        )
    }

    private fun updatePip() {
        if (!::controller.isInitialized) return
        pip?.update(canEnterPip())
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (::controller.isInitialized && !launchingOtherActivity) pip?.enterOnUserLeave(canEnterPip())
    }

    /** Bu etkinlikten başka bir etkinlik açılırken (dosyadan altyazı seçici, sonraki bölüm) kendiliğinden PiP'e girilmez. */
    @Deprecated("Activity API")
    @Suppress("DEPRECATION")
    override fun startActivityForResult(intent: android.content.Intent, requestCode: Int, options: Bundle?) {
        launchingOtherActivity = true
        updatePip()
        super.startActivityForResult(intent, requestCode, options)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            pipVisited = true
            return
        }
        if (lifecycle.currentState == Lifecycle.State.CREATED) {
            // Pencere kapatıldı: oynatma durur, konum ve altyazı ayarları kaydedilir, oynatıcı kapanır.
            if (::controller.isInitialized) {
                controller.pause()
                saveProgress()
            }
            if (::subtitles.isInitialized) subtitles.flush()
            returnToAppOnFinish = false
            finish()
        } else {
            // Büyütüldü: oynatma kesilmeden tam ekran (oynatıcı ekranı kontroller açık kurulur).
            enterImmersive()
        }
    }

    /** PiP'te ekran kapandı: oynatma durur, konum ve altyazı ayarları kaydedilir; pencere açık kalır, ekran açılınca kendiliğinden oynamaz. */
    private fun pauseForScreenOff() {
        if (!::controller.isInitialized) return
        controller.pause()
        saveProgress()
        if (::subtitles.isInitialized) subtitles.flush()
        android.util.Log.i("PlayPip", "ekran kapandı: PiP'te duraklatıldı")
    }

    private fun isScreenOn(): Boolean =
        (getSystemService(POWER_SERVICE) as? android.os.PowerManager)?.isInteractive ?: true

    private fun isInPipModeSafe(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode

    /** Uygulamanın ana görevini (oynatıcıyı açan detay/ana sayfa) öne getirir; PiP oynatıcıyı ayrı göreve taşıdığı için gerekir. */
    private fun bringAppTaskToFront() {
        runCatching {
            val am = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
            am.appTasks.firstOrNull { task -> task.taskInfo?.id.let { it != null && it != taskId } }?.moveToFront()
        }.onFailure { android.util.Log.w("PlayPip", "uygulama görevi öne getirilemedi: ${it.message}") }
    }

    /** Yeni bir oynatıcı açılırken (ör. PiP açıkken uygulamadan başka içerik) eskisi kaydedilip kapanır: iki oynatıcı olmaz. */
    private fun closePreviousPlayer() {
        val previous = activePlayer?.get()
        activePlayer = java.lang.ref.WeakReference(this)
        if (previous == null || previous === this || previous.isFinishing || previous.leaving) return
        previous.closeForNewPlayer()
    }

    private fun closeForNewPlayer() {
        if (::controller.isInitialized) {
            controller.pause()
            saveProgress()
        }
        if (::subtitles.isInitialized) subtitles.flush()
        leaving = true
        returnToAppOnFinish = false
        finish()
    }

    /** Bu yüklemenin bitişi sahte mi (canlı yayında kural uygulanmaz; eskisi gibi). */
    private fun isPrematureEnd(): Boolean {
        if (LiveCatalogRules.isLiveRequest(session.target.request)) return false
        return !loadTracker.isRealEnd(controller.durationMs())
    }

    /**
     * Sahte bitiş: izleme kaydı yazılmaz, oynatıcı kapanmaz. Çevrimiçide kaynak koordinatörü kaynağı reddeder ve yüklemenin başlangıç
     * konumundan önceki/sıradaki kaynağa geçer. İndirilmiş kopyada başka kaynak olmadığından eskisi gibi kapanır (kayıtsız).
     */
    private fun onPrematureEnd() {
        android.util.Log.d(
            "PlayMatch",
            "STATE_ENDED sahte: başlangıç=%.1f dk süre=%.1f dk oynanan=${loadTracker.playedMs()} ms -> kayıt yok, kapanış yok"
                .format(java.util.Locale.ROOT, loadTracker.startPositionMs / 60_000.0, controller.durationMs() / 60_000.0),
        )
        val coord = coordinator
        val url = currentStream?.url
        if (coord == null || url == null) {
            android.util.Log.d("PlayMatch", "sahte bitiş (çevrimdışı): kayıt yok, oynatıcı kapanıyor")
            finish()
            return
        }
        coord.onPrematureEnd(url, loadTracker.startPositionMs, controller.durationMs())
    }

    /** Kaynak koordinatörüne verilen "kaldığı yer": oynamadan sona varan yüklemede başlangıç konumu ([PlaybackEndRules.resumePosition]). */
    private fun resumePositionMs(): Long {
        val result = loadTracker.resumePosition(controller.durationMs(), controller.positionMs(), controller.ui.ended)
        if (BuildConfig.DEBUG) {
            android.util.Log.d(
                "PlayMatch",
                "kaldığı yer: başlangıç=%.1f konum=%.1f süre=%.1f dk oynanan=%d ms sarıldı=%b -> %.1f dk".format(
                    java.util.Locale.ROOT, loadTracker.startPositionMs / 60_000.0, controller.positionMs() / 60_000.0,
                    controller.durationMs() / 60_000.0, loadTracker.playedMs(), loadTracker.userSought, result / 60_000.0,
                ),
            )
        }
        return result
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val parsed = parseSessionSafely(intent) ?: run {
            finish()
            return
        }
        // Eski oturumun konumu kendi içeriğine yazılır (yeni oturuma geçmeden önce); iki oynatıcı olmaz, aynı oynatıcı yeni içeriği açar.
        saveProgress()
        if (::subtitles.isInitialized) subtitles.flush()
        if (ContentIdentity.isDifferent(session.target.request, parsed.target.request)) {
            // Başka içerik: altyazı (arama, dil hafızası, senkron), sonraki bölüm, kaynak koordinatörü ve atlama o içerik için
            // sıfırdan kurulsun diye oynatıcı yeni etkinlik olarak açılır (sonraki bölüm geçişiyle aynı yol). Eski içeriğin
            // kayıtları yukarıda kendi içeriğine yazıldı.
            if (leaving) return
            leaving = true
            android.util.Log.i(
                "PlayerActivity",
                "içerik değişti: ${ContentIdentity.item(session.target.request)} -> ${ContentIdentity.item(parsed.target.request)}; oynatıcı yeniden kuruluyor",
            )
            startActivity(android.content.Intent(intent).setFlags(0))
            noTransition(open = false)
            finish()
            return
        }
        session = parsed
        orientationManuallyChosen = VideoOrientationPolicy.wasManuallyChosen(parsed.orientationManuallyChosen, parsed.portraitMode)
        applyPlaybackOrientation(if (orientationManuallyChosen || autoPortraitEnabled) parsed.portraitMode else false)
        if (::controller.isInitialized) {
            val stream = parsed.stream
            if (stream != null && !stream.url.isNullOrBlank()) {
                loadStream(stream, parsed.startPositionMs)
            } else if (parsed.autoSource) {
                coordinator?.start(
                    initial = null,
                    fallbacks = parsed.fallbacks,
                    startMs = parsed.startPositionMs,
                )
            }
        }
    }

    private fun parseSessionSafely(intent: android.content.Intent?): PlaySession? {
        if (intent == null) return null
        return try {
            PlaySession.from(intent)
        } catch (t: Throwable) {
            android.util.Log.e("PlayerActivity", "Intent veya Uri çözümlenemedi: ${t.message}", t)
            null
        }
    }

    private fun enterImmersive() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching {
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
            }
            val decor = runCatching { window.peekDecorView() ?: window.decorView }.getOrNull()
            if (decor != null) {
                decor.post {
                    runCatching {
                        WindowCompat.setDecorFitsSystemWindows(window, false)
                        WindowInsetsControllerCompat(window, decor).apply {
                            hide(WindowInsetsCompat.Type.systemBars())
                            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        }
                    }.onFailure { t ->
                        android.util.Log.w("PlayerActivity", "enterImmersive post hatası: ${t.message}")
                    }
                }
            }
        }.onFailure { t ->
            android.util.Log.w("PlayerActivity", "enterImmersive hatası: ${t.message}")
        }
    }


    private fun isDeviceOffline(): Boolean {
        if (BuildConfig.DEBUG && testSimulatedOffline) return true
        val cm = getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return false
        val activeNet = cm.activeNetwork ?: return true
        val caps = cm.getNetworkCapabilities(activeNet) ?: return true
        val hasInternet = caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return !hasInternet || !isValidated
    }

    private fun onControllerFailure(detail: String, targetCoord: SourceCoordinator?): Boolean {
        if (leaving) return true
        val isNetwork = NetworkResumeRules.isNetworkError(detail)
        val isOffline = isDeviceOffline()
        val isDownloaded = session.offline != null
        if (NetworkResumeRules.shouldWaitForNetwork(isNetwork, isOffline, isDownloaded, alreadyRetriedOnNetworkReturn)) {
            startWaitingForInternet()
            return true
        }
        return targetCoord?.onFailure(detail) == true
    }

    private fun startWaitingForInternet() {
        if (waitingForInternetJob != null) return
        waitingStartTimeMs = android.os.SystemClock.elapsedRealtime()
        val currentPos = controller.positionMs().takeIf { it > 0 } ?: (controller.positionMs() ?: 0L)
        coordinator?.cancelDubSwitch()
        coordinator?.notice = SourceNotice.WaitingForInternet
        controller.player.pause()

        registerNetworkCallback(currentPos)

        waitingForInternetJob = lifecycleScope.launch {
            kotlinx.coroutines.delay(NetworkResumeRules.WAIT_TIMEOUT_MS)
            if (!leaving && coordinator?.notice is SourceNotice.WaitingForInternet) {
                stopWaitingForInternet()
                coordinator?.onFailure("TIMEOUT_WAITING_FOR_INTERNET")
            }
        }
    }

    private fun registerNetworkCallback(resumePositionMs: Long) {
        unregisterNetworkCallback()
        val cm = getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return
        val request = android.net.NetworkRequest.Builder()
            .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .build()

        networkCallback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
                if (BuildConfig.DEBUG && testSimulatedOffline) return
                if (caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                    runOnUiThread { onNetworkReturned(resumePositionMs) }
                }
            }

            override fun onAvailable(network: android.net.Network) {
                if (BuildConfig.DEBUG && testSimulatedOffline) return
                val caps = cm.getNetworkCapabilities(network)
                if (caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) {
                    runOnUiThread { onNetworkReturned(resumePositionMs) }
                }
            }
        }
        try {
            cm.registerNetworkCallback(request, networkCallback!!)
        } catch (t: Throwable) {
            android.util.Log.w("PlayerActivity", "NetworkCallback register error: ${t.message}")
        }
    }

    private fun onNetworkReturned(resumePositionMs: Long) {
        if (leaving) return
        val elapsed = android.os.SystemClock.elapsedRealtime() - waitingStartTimeMs
        if (!NetworkResumeRules.shouldRetryOnNetworkReturn(alreadyRetriedOnNetworkReturn, elapsed)) {
            stopWaitingForInternet()
            coordinator?.onFailure("NETWORK_RESUME_RETRY_EXHAUSTED")
            return
        }

        alreadyRetriedOnNetworkReturn = true
        stopWaitingForInternet()

        val currentStream = coordinator?.current
        if (currentStream != null) {
            coordinator?.retryCurrentStream(resumePositionMs)
        } else {
            coordinator?.onFailure("NO_CURRENT_STREAM")
        }
    }

    private fun stopWaitingForInternet() {
        waitingForInternetJob?.cancel()
        waitingForInternetJob = null
        unregisterNetworkCallback()
        if (coordinator?.notice is SourceNotice.WaitingForInternet) {
            coordinator?.notice = null
        }
    }

    private fun unregisterNetworkCallback() {
        networkCallback?.let {
            try {
                val cm = getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                cm?.unregisterNetworkCallback(it)
            } catch (_: Throwable) {}
        }
        networkCallback = null
    }

    companion object {
        /** Ekrandaki (ya da PiP'teki) son oynatıcı; yenisi açılınca eskisi kapanır. */
        private var activePlayer: java.lang.ref.WeakReference<PlayerActivity>? = null
        private const val AUTO_NEXT_TICK_MS = 500L
        private const val SLEEP_VOLUME_RESTORE_DELAY_MS = 400L

        /** Bir oynatıcı açık mı (PiP dahil)? Otomatik eklenti güncellemesi bu sürede çalışmaz. */
        fun isOpen(): Boolean = activePlayer?.get()?.let { !it.isFinishing && !it.isDestroyed } == true
    }
}
