package com.kaan.play.ui.player

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.HttpDataSource
import com.kaan.play.data.subtitle.SpeechActivitySource
import com.kaan.play.data.torrent.TorrentDiag
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import android.media.MediaCodecList
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.kaan.play.data.stream.PlayableStream
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.kaan.play.data.stream.StreamPlaybackCookieJar
import com.kaan.play.data.stream.StreamSessionCookies
import com.kaan.play.data.stream.StreamLog
import com.kaan.play.data.stream.TorrentLinks
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.concurrent.TimeUnit

private class PlaybackHttpSession(
    headers: Map<String, String>,
    val cookieJar: StreamPlaybackCookieJar,
) {
    @Volatile var headers: Map<String, String> = headers
}

private const val TAG = "PlaybackController"

/** Oynatma hatasının kullanıcıya gösterilen üç sınıfı. */
enum class PlaybackError { Network, Unavailable, Format }

/** Arayüzün okuduğu anlık durum (Compose anlık görüntü durumu). */
data class PlayerUiState(
    val isPlaying: Boolean = false,
    val buffering: Boolean = true,
    val ended: Boolean = false,
    val error: PlaybackError? = null,
    /** Altyazı parçaları değişince artar; seçenek listesi buna göre yeniden okunur. */
    val tracksVersion: Int = 0,
    /** Çalan videonun çözünürlüğü (bilinmiyorsa 0). */
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    /** Oynatma hızı (varsayılan 1×; oturumluk). */
    val speed: Float = 1.0f,
    val firstFrameRendered: Boolean = false,
)

/** Videonun içindeki (Media3'ün okuduğu) altyazı parçası; [index] parça listesindeki sıradır. */
data class EmbeddedSubtitle(val index: Int, val language: String?, val selected: Boolean, val label: String? = null)

/**
 * Videonun ses parçası; [index] ses parçaları listesindeki sıradır, [label] parçanın kendi adı (yoksa null), [channels] kanal sayısı
 * (bilinmiyorsa 0), [mime] ses codec türü.
 */
data class AudioTrack(
    val index: Int,
    val language: String?,
    val label: String?,
    val selected: Boolean,
    val channels: Int = 0,
    val mime: String? = null,
)

/** Videonun çözünürlük/bitrate seçeneği (uyarlanabilir akışlarda birden çok); [group] ve [track] oynatıcının parça konumudur. */
data class VideoOption(val group: Int, val track: Int, val width: Int, val height: Int, val bitrate: Int, val selected: Boolean)

/**
 * Media3 ExoPlayer'ı sarar: kaynağı yükler (proxyHeaders), durumu Compose'a açar. Başlıklar yalnızca akış isteklerine eklenir.
 * Harici altyazılar (addon / eklenti / akış adresleri) Media3'e verilmez: [SubtitleController] indirir, ayrıştırır ve satırları
 * kendisi gösterir (kaydırma anında uygulansın diye). Burada yalnızca videonun kendi altyazı parçaları seçilir.
 */
@OptIn(UnstableApi::class)
class PlaybackController(
    context: Context,
    private val client: OkHttpClient,
    private val offlineCache: Cache? = null,
    /** `magnet:` kaynağın yerleşik torrent motorundaki yerel http adresi (magnet, dosya sırası). */
    private val torrentUrl: (String, Int?) -> String = { _, _ -> throw IllegalStateException("no torrent engine") },
    bigBuffer: Boolean = false,
) : SubtitleHost {

    @Volatile private var torrent = false
    @Volatile private var activeHttpSession = PlaybackHttpSession(emptyMap(), StreamPlaybackCookieJar())
    private var headers: Map<String, String>
        get() = activeHttpSession.headers
        set(value) { activeHttpSession.headers = value }

    // Surface/TextureView hazırlık durumu (ilk açılışta yüzey hazır olmadan ExoPlayer yüklenmesini engeller)
    @Volatile var isSurfaceReady: Boolean = false
        private set
    private var pendingLoad: (() -> Unit)? = null

    fun onSurfaceReady() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post { onSurfaceReady() }
            return
        }
        Log.d("PlaybackController", "Video yüzeyi (TextureView) hazır bildirildi.")
        isSurfaceReady = true
        val pending = pendingLoad
        pendingLoad = null
        pending?.invoke()
    }

    fun onSurfaceDestroyed() {
        isSurfaceReady = false
    }

    // Yerel torrent sunucusu üst bilgi ve ilk parçalar gelene dek yanıtı bekletir: okuma zaman aşımı uzun tutulur.
    private val torrentSource = OkHttpDataSource.Factory(client.newBuilder().readTimeout(TORRENT_READ_TIMEOUT_S, TimeUnit.SECONDS).build())
        .setUserAgent(DEFAULT_USER_AGENT)

    @Volatile private var onlineSource = createOnlineSource(activeHttpSession)

    private fun createOnlineSource(session: PlaybackHttpSession): ResolvingDataSource.Factory = ResolvingDataSource.Factory(
        DataSource.Factory {
            val okHttpClient = client.newBuilder()
                .dns(com.kaan.play.data.net.Ipv4FirstDns.wrapping(client.dns))
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .cookieJar(session.cookieJar)
                .build()
            TsSniffingDataSource(OkHttpDataSource.Factory(okHttpClient).setUserAgent(DEFAULT_USER_AGENT).createDataSource())
        }
    ) { spec ->
        val streamHeaders = session.headers
        val merged = buildMap {
            put("User-Agent", streamHeaders["User-Agent"] ?: DEFAULT_USER_AGENT)
            putAll(streamHeaders)
        }
        spec.withAdditionalHeaders(merged)
    }

    private val bandwidthMeter = DefaultBandwidthMeter.getSingletonInstance(context)

    /** "Gece modu" ses işlemcisi: ses hattında hep durur, kapalıyken baytları olduğu gibi geçirir. */
    private val nightModeProcessor = NightModeAudioProcessor()

    /** Gece modu açık mı (Parçalar > Ses); oynarken değiştirilebilir, yeniden hazırlama gerekmez. */
    var nightMode: Boolean by mutableStateOf(false)
        private set

    /** Gece modu kullanıcı tarafından değişince (kalıcı kayıt için etkinlik bağlar). */
    var onNightModeChanged: ((Boolean) -> Unit)? = null

    fun applyNightMode(enabled: Boolean, fromUser: Boolean = false) {
        nightModeProcessor.enabled = enabled
        nightMode = enabled
        if (fromUser) onNightModeChanged?.invoke(enabled)
    }

    /** Oturumluk uyku zamanlayıcısı (Parçalar paneli + üst çubuk rozeti). */
    val sleepTimer = SleepTimer()

    /** Otomatik altyazı eşitlemesinin konuşma dinleyicisi: ses hattında hep durur, sesi değiştirmez; yalnızca istenince ölçer. */
    private val speechTap = SpeechActivityTap()

    override fun speechActivity(): SpeechActivitySource = speechTap

    private val dumpDir = java.io.File(context.applicationContext.filesDir, "autosync")

    /** Yalnızca debug: otomatik eşitleme dökümü `files/autosync/` altına (yalnızca sayılar; bkz. AutoSyncDump). */
    override fun autoSyncDump(json: String) {
        if (!com.kaan.play.BuildConfig.DEBUG) return
        Thread {
            runCatching {
                dumpDir.mkdirs()
                java.io.File(dumpDir, "dump-${System.currentTimeMillis()}.json").writeText(json)
            }
        }.start()
    }

    override fun isPlaying(): Boolean = player.isPlaying

    val player: ExoPlayer = run {
        val renderersFactory = PlayRenderersFactory(context, nightModeProcessor, speechTap)
            .setEnableDecoderFallback(true)

        // [ADIM 4] TV Box RAM sınırı (b7dab38) + Telefon 4K yüksek bit hızı uyumu (PlayerBufferConfig)
        val targetBufferBytes = PlayerBufferConfig.fromContext(context)
        val loadControl = DefaultLoadControl.Builder()
            .setTargetBufferBytes(targetBufferBytes)
            .setPrioritizeTimeOverSizeThresholds(PlayerBufferConfig.prioritizeTimeFromContext(context))
            .setBufferDurationsMs(15000, 30000, 2500, 5000)
            .setBackBuffer(0, false)
            .build()

        val builder = ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(
                    if (offlineCache != null) {
                        // İndirilmiş kopya: yalnızca önbellekten okunur (üst akış yok); internet hiç kullanılmaz.
                        CacheDataSource.Factory().setCache(offlineCache).setCacheWriteDataSinkFactory(null)
                    } else {
                        DataSource.Factory { if (torrent) torrentSource.createDataSource() else onlineSource.createDataSource() }
                    },
                ).setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(5)),
            )
            .setBandwidthMeter(bandwidthMeter)
        builder.build().also { exo ->
            exo.addAnalyticsListener(object : AnalyticsListener {
                override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                    if (droppedFrames >= 3) {
                        Log.d("PlayMatch", "kare düşmesi: dropped=$droppedFrames elapsed=${elapsedMs}ms pos=${eventTime.currentPlaybackPositionMs}ms")
                    }
                }

                override fun onVideoDecoderInitialized(
                    eventTime: AnalyticsListener.EventTime,
                    decoderName: String,
                    initializedTimestampMs: Long,
                    initializationDurationMs: Long,
                ) {
                    val isSw = isSoftwareDecoder(decoderName)
                    Log.i("PlayMatch", "Video çözücü: decoder=$decoderName tür=${if (isSw) "yazılım" else "donanım"} süre=${initializationDurationMs}ms")
                }

                override fun onAudioDecoderInitialized(
                    eventTime: AnalyticsListener.EventTime,
                    decoderName: String,
                    initializedTimestampMs: Long,
                    initializationDurationMs: Long,
                ) {
                    Log.i("PlayMatch", "Ses çözücü: decoder=$decoderName süre=${initializationDurationMs}ms")
                }

                // Tanı (adres yok): çözücüye giren ses/video biçimi değişince dil, etiket, kanal ve bit hızı yazılır.
                // Aynı ses parçası içinde HLS varyantı değişip dil değişirse burada görünür.
                override fun onAudioInputFormatChanged(
                    eventTime: AnalyticsListener.EventTime,
                    format: Format,
                    decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
                ) {
                    Log.i("PlayMatch", "ses biçimi: ${describeFormat(format)} konum=${eventTime.currentPlaybackPositionMs}ms")
                }

                override fun onVideoInputFormatChanged(
                    eventTime: AnalyticsListener.EventTime,
                    format: Format,
                    decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
                ) {
                    Log.i("PlayMatch", "video biçimi: ${format.width}x${format.height} bitrate=${format.bitrate} konum=${eventTime.currentPlaybackPositionMs}ms")
                }

                override fun onTimelineChanged(eventTime: AnalyticsListener.EventTime, reason: Int) {
                    if (com.kaan.play.BuildConfig.DEBUG) logHlsStructure(exo)
                }
            })
            // Altyazı varsayılan olarak kapalıdır; seçilince açılır (videonun içindekiler Media3'le, diğerleri kendi katmanımızla).
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }
    }

    private var loggedHlsManifest: Any? = null

    /** Biçim özeti (adres yok): dil, etiket, kanal, bit hızı, tür. */
    private fun describeFormat(format: Format): String =
        "dil=${format.language ?: "und"} etiket=${format.label ?: "-"} kanal=${format.channelCount} " +
            "bitrate=${format.bitrate} tür=${format.sampleMimeType ?: format.codecs ?: "?"}"

    /** Debug: HLS ana listesinin yapısı (varyantların bit hızı/ses grubu, ses yorumlamalarının dili/adı); adres yazılmaz. */
    @OptIn(UnstableApi::class)
    private fun logHlsStructure(exo: ExoPlayer) {
        val manifest = exo.currentManifest as? androidx.media3.exoplayer.hls.HlsManifest ?: return
        if (loggedHlsManifest === manifest.multivariantPlaylist) return
        loggedHlsManifest = manifest.multivariantPlaylist
        val mv = manifest.multivariantPlaylist
        val variants = mv.variants.joinToString("; ") { v ->
            "${v.format.height}p ${v.format.bitrate}bps kodek=${v.format.codecs ?: "?"} sesGrubu=${v.audioGroupId ?: "-"}"
        }
        val audios = mv.audios.joinToString("; ") { r ->
            "grup=${r.groupId} ad=${r.name} dil=${r.format.language ?: "und"} varsayılan=${r.format.selectionFlags and C.SELECTION_FLAG_DEFAULT != 0} adresli=${r.url != null}"
        }
        Log.i("PlayMatch", "HLS yapısı: varyant=${mv.variants.size} [$variants] ses=${mv.audios.size} [$audios] muxedAudio=${mv.muxedAudioFormat?.let(::describeFormat) ?: "-"}")
    }

    var speed: Float
        get() = player.playbackParameters.speed
        set(value) {
            player.playbackParameters = PlaybackParameters(value, 1f)
            ui = ui.copy(speed = value)
        }

    val stallTracker = PlaybackStallTracker()
    private var released = false

    // [ADIM 5] Seek Watchdog ve Otomatik Kurtarma (Auto-Recovery)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var seekWatchdogRunnable: Runnable? = null
    private var isSeeking = false
    private var recoveryAttempts = 0
    private var watchdogInitialBufferedPos = 0L
    private var watchdogInitialPos = 0L
    private var watchdogStartTimeMs = 0L
    private var watchdogReprepareCount = 0
    private var isWatchdogRepreparing = false

    // Hata sonrası kurtarma (her yükleme için en çok bir kez): geçici çözücü hatasında yeniden hazırlama; ayrıştırma hatasında
    // adresin gerçek türünü ağdan yoklayıp yeniden deneme.
    private var decoderRetried = false
    private var mimeProbed = false
    private var lastStream: PlayableStream? = null
    private var lastMime: String? = null

    private fun startSeekWatchdog() {
        if (isWatchdogRepreparing) return
        if (seekWatchdogRunnable != null) return

        watchdogInitialBufferedPos = player.bufferedPosition
        watchdogInitialPos = player.currentPosition
        watchdogStartTimeMs = SystemClock.uptimeMillis()

        val r = object : Runnable {
            override fun run() {
                if (released || player.playbackState != Player.STATE_BUFFERING) {
                    cancelSeekWatchdog()
                    return
                }
                val curBufferedPos = player.bufferedPosition
                val curPos = player.currentPosition
                val elapsed = SystemClock.uptimeMillis() - watchdogStartTimeMs
                val decision = StallWatchdogRules.decide(
                    initialBufferedPositionMs = watchdogInitialBufferedPos,
                    currentBufferedPositionMs = curBufferedPos,
                    initialPositionMs = watchdogInitialPos,
                    currentPositionMs = curPos,
                    elapsedMs = elapsed,
                    reprepareCount = watchdogReprepareCount,
                )
                when (decision) {
                    StallWatchdogRules.Decision.BEKLE -> {
                        // Veri geliyor (tampon ilerliyor): DOKUNMA, bekle. Yeni ilerlemeyi izlemek için baz konumları güncelle
                        watchdogInitialBufferedPos = curBufferedPos
                        watchdogInitialPos = curPos
                        watchdogStartTimeMs = SystemClock.uptimeMillis()
                        mainHandler.postDelayed(this, StallWatchdogRules.TIMEOUT_MS)
                    }
                    StallWatchdogRules.Decision.YENIDEN_HAZIRLA -> {
                        watchdogReprepareCount++
                        val currentPos = player.currentPosition
                        Log.w("PlayMatch", "Seek sonrası 8 saniye tamponlama aşıldı: veri akmıyor, akış otomatik kurtarılıyor pos=$currentPos buffered=$curBufferedPos")
                        isWatchdogRepreparing = true
                        try {
                            player.seekTo(currentPos)
                            player.prepare()
                            player.play()
                        } finally {
                            isWatchdogRepreparing = false
                        }
                        // Yeniden hazırlama sonrası 8 sn daha izle (ilerleme olmazsa VAZGEC verecek)
                        watchdogInitialBufferedPos = player.bufferedPosition
                        watchdogInitialPos = player.currentPosition
                        watchdogStartTimeMs = SystemClock.uptimeMillis()
                        mainHandler.postDelayed(this, StallWatchdogRules.TIMEOUT_MS)
                    }
                    StallWatchdogRules.Decision.VAZGEC -> {
                        Log.d("PlayMatch", "Seek sonrası watchdog vazgeçti: deneme sınırı aşıldı")
                        cancelSeekWatchdog()
                    }
                }
            }
        }
        seekWatchdogRunnable = r
        mainHandler.postDelayed(r, StallWatchdogRules.TIMEOUT_MS)
    }

    private fun cancelSeekWatchdog() {
        seekWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        seekWatchdogRunnable = null
    }

    var ui by mutableStateOf(PlayerUiState())
        private set

    /**
     * Kaynak açılamayınca hata ekranından önce çağrılır; true dönerse (ör. yedek kaynağa geçildi) hata gösterilmez.
     * Yalnızca otomatik sonraki bölümde kullanılır.
     */
    var onFailure: ((String) -> Boolean)? = null

    /** Geçici HTTP / canlı pencere hatasında aynı akış tazelenirken kısa bildirim göstermek için çağrılır. */
    var onTransientRecovery: ((String) -> Unit)? = null

    /** İlk video karesi çizildi (kaynak gerçekten açıldı); kaynak seçimi 10 sn'lik süreyi buna göre izler. */
    var onFirstFrame: (() -> Unit)? = null

    /** Videonun süresi öğrenildi (ms; canlı yayında çağrılmaz): içerik doğrulaması süreyi TMDB süresiyle karşılaştırır. */
    var onDurationKnown: ((Long) -> Unit)? = null

    /** Elle ya da atlama düğmesiyle yapılan sarmanın hedefi (ms); sahte bitiş kuralı "sona sarıldı mı"yı buradan öğrenir. */
    var onExplicitSeek: ((Long) -> Unit)? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                ui = ui.copy(speed = playbackParameters.speed)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                ui = ui.copy(isPlaying = isPlaying)
                stallTracker.onIsPlayingChanged(isPlaying)
            }

            override fun onPlaybackStateChanged(state: Int) {
                val buffering = state == Player.STATE_BUFFERING
                ui = ui.copy(buffering = buffering, ended = state == Player.STATE_ENDED)
                val stallStarted = stallTracker.onPlaybackStateChanged(buffering = buffering, isReady = state == Player.STATE_READY)
                if (stallStarted) logStallDetail()

                if (state == Player.STATE_READY) {
                    cancelSeekWatchdog()
                    isSeeking = false
                    watchdogReprepareCount = 0
                    recoveryAttempts = 0
                    stallTracker.onSeekEnded()
                    if (!player.isCurrentMediaItemLive) {
                        val duration = player.duration
                        if (duration != C.TIME_UNSET && duration > 0) onDurationKnown?.invoke(duration)
                    }
                } else if (state == Player.STATE_BUFFERING && isSeeking) {
                    startSeekWatchdog()
                }

                // Görüntüsüz içerik (yalnızca ses) için ilk kare gelmez: hazır olunca açıldı sayılır.
                if (state == Player.STATE_READY && player.currentTracks.groups.none { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }) {
                    stallTracker.onFirstFrameRendered()
                    onFirstFrame?.invoke()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                try {
                    // [ADIM 5] Hata anında otomatik kurtarma (BehindLiveWindow veya HttpDataSource; VOD ve yerel torrent HTTP dahil)
                    val isBehindLive = generateSequence<Throwable>(error) { it.cause }
                        .any { it is androidx.media3.exoplayer.source.BehindLiveWindowException }
                    val isHttpError = generateSequence<Throwable>(error) { it.cause }
                        .any { it is HttpDataSource.HttpDataSourceException }
                    val http = generateSequence<Throwable>(error) { it.cause }
                        .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()

                    if (MidPlaybackRecoveryRules.evaluateTransientRecovery(
                            isBehindLive = isBehindLive,
                            isHttpError = isHttpError,
                            recoveryAttempts = recoveryAttempts,
                            released = released,
                        ) == MidPlaybackRecoveryRules.TransientRefreshDecision.RefreshSameStream
                    ) {
                        recoveryAttempts++
                        val currentPos = player.currentPosition
                        Log.w("PlayMatch", "Ağ veya HLS canlı pencere hatası yakalandı (${error.errorCodeName}): akış tazeleniyor pos=$currentPos deneme=$recoveryAttempts")
                        onTransientRecovery?.invoke(failureDetail(error, http?.responseCode))
                        player.seekTo(currentPos)
                        player.prepare()
                        player.play()
                        return
                    }

                    TorrentDiag.e(
                        "ExoPlayer hata: ${error.errorCodeName} (${error.errorCode}) → ${errorOf(error)}" +
                            (http?.let { " http=${it.responseCode} ctype=${it.headerFields["Content-Type"]}" } ?: ""),
                        error,
                    )
                    // Eklentinin verdiği başlıklar (Referer / tarayıcı User-Agent) bazı CDN'lerde tam tersine reddedilir
                    // (ör. 428/429). Başlıklı istek 4xx alırsa aynı konumdan bir kez başlıksız denenir.
                    if (retryWithoutHeaders(http?.responseCode, headersSent = headers.isNotEmpty())) {
                        TorrentDiag.d("başlıklı istek ${http?.responseCode} aldı: başlıksız yeniden deneniyor")
                        headers = emptyMap()
                        player.prepare()
                        return
                    }
                    // Çözücü hataları çoğu cihazda geçicidir (duraklatma/devam sonrası): kaynağı atmadan önce bir kez yeniden hazırla.
                    if (!decoderRetried && !released && !torrent && isTransientDecoderError(error.errorCode)) {
                        decoderRetried = true
                        TorrentDiag.d("çözücü hatası: bir kez yeniden hazırlanıyor (${error.errorCodeName})")
                        val pos = player.currentPosition
                        player.seekTo(pos)
                        player.prepare()
                        player.play()
                        return
                    }
                    val failNow = {
                        if (onFailure?.invoke(failureDetail(error, http?.responseCode)) != true) {
                            ui = ui.copy(error = errorOf(error), buffering = false)
                        }
                    }
                    // Ayrıştırma hatasında adresten tahmin ettiğimiz tür yanlış olabilir: ilk baytlara bakıp bir kez doğru türle dene.
                    val stream = lastStream
                    if (!mimeProbed && !released && !torrent && stream != null && MimeSniff.isParsingErrorCode(error.errorCode)) {
                        mimeProbed = true
                        val usedMime = lastMime
                        val startMs = player.currentPosition
                        probeMime(stream) { sniffed ->
                            if (released || lastStream !== stream) return@probeMime
                            if (sniffed != null && sniffed != (usedMime ?: MimeSniff.PROGRESSIVE)) {
                                TorrentDiag.d("tür yoklaması: ${usedMime ?: "yok"} → ${sniffed.ifEmpty { "düz dosya" }}; yeniden deneniyor")
                                load(stream, startMs, forcedMime = sniffed)
                            } else {
                                failNow()
                            }
                        }
                        return
                    }
                    failNow()
                } catch (t: Throwable) {
                    android.util.Log.e("PlaybackController", "onPlayerError içinde hata yakalandı: ${t.message}", t)
                    ui = ui.copy(error = errorOf(error), buffering = false)
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                ui = ui.copy(tracksVersion = ui.tracksVersion + 1)
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                ui = ui.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
            }

            override fun onRenderedFirstFrame() {
                stallTracker.onFirstFrameRendered()
                ui = ui.copy(firstFrameRendered = true)
                onFirstFrame?.invoke()
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    if (isWatchdogRepreparing) {
                        // Watchdog'un kendi tetiklediği sarmadan yeniden kurulmasın!
                        return
                    }
                    if (player.playbackState == Player.STATE_READY && !player.isLoading) {
                        stallTracker.onSeekEnded()
                        cancelSeekWatchdog()
                    } else {
                        startSeekWatchdog()
                    }
                }
            }
        })
    }

    /** [startMs] konumundan oynatmaya başlar. Önceki hata temizlenir. */
    fun load(stream: PlayableStream, startMs: Long, forcedMime: String? = null) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post { load(stream, startMs, forcedMime) }
            return
        }
        // Türü yoklamayla zorlanan yeniden yükleme aynı kaynağın devamıdır: kurtarma bayrakları yalnızca yeni kaynakta sıfırlanır.
        if (forcedMime == null) {
            decoderRetried = false
            mimeProbed = false
            // RetrySame (aynı adresle yeniden açma) geçici 3 tazeleme sayacını sıfırlamaz; yeni kaynakta veya hata ekranı sonrası sıfırlanır.
            if (lastStream?.url != stream.url || ui.error != null) {
                recoveryAttempts = 0
            }
        }
        cancelSeekWatchdog()
        watchdogReprepareCount = 0
        isSeeking = false
        lastStream = stream
        if (!isSurfaceReady) {
            Log.d("PlaybackController", "Yüzey henüz hazır değil; erken arabelleğe alma (optimistic buffering) ile ExoPlayer hazırlanıyor.")
        }
        stallTracker.reset(stream.source.addonName)
        activeHttpSession.cookieJar.clear()
        activeHttpSession = PlaybackHttpSession(
            stream.headers,
            StreamPlaybackCookieJar().apply {
                val cookies = StreamSessionCookies.forPlayback(stream.source.addonId, stream.url)
                if (cookies.isNotEmpty()) replace(cookies)
            }
        )
        onlineSource = createOnlineSource(activeHttpSession)
        headers = stream.headers
        torrent = TorrentLinks.isMagnet(stream.url)
        // Magnet: yerleşik motorun yerel adresi; tür içerikten çıkarılır (dosya adı üst bilgi gelince belli olur).
        val uri = if (torrent) torrentUrl(stream.url, stream.torrentFileIdx) else stream.url
        if (uri.isNullOrBlank()) {
            android.util.Log.e(TAG, "Oynatılacak URI boş veya null!")
            ui = ui.copy(error = PlaybackError.Unavailable, buffering = false)
            return
        }

        val parsedUri = try {
            android.net.Uri.parse(uri)
        } catch (t: Throwable) {
            android.util.Log.e(TAG, "Uri.parse hatası: ${t.message}")
            null
        }

        if (parsedUri == null) {
            ui = ui.copy(error = PlaybackError.Unavailable, buffering = false)
            return
        }

        val mime = when {
            torrent -> null
            forcedMime != null -> forcedMime.ifEmpty { null }
            else -> stream.mimeType ?: streamMimeType(stream.url)
        }
        lastMime = mime
        StreamLog.opening(stream.url, mime)
        // Yalnızca şema/host/uzantı: tam adres, magnet ve yerel sunucu belirteci loglanmaz.
        TorrentDiag.d(
            "oynatıcıya veriliyor: kaynak=${stream.source.addonName} ${StreamLog.describe(stream.url)} torrent=$torrent " +
                "fileIdx=${stream.torrentFileIdx} başlıklar=${stream.headers.keys} mime=$mime",
        )
        val item = MediaItem.Builder()
            .setUri(parsedUri)
            .apply { mime?.let(::setMimeType) }
            .build()

        ui = ui.copy(error = null, ended = false, buffering = true, firstFrameRendered = false)
        val isHls = mime == MimeTypes.APPLICATION_M3U8 || stream.url.lowercase(Locale.ROOT).contains(".m3u8") || stream.url.lowercase(Locale.ROOT).contains("/hls/")
        if (isHls && offlineCache == null && !torrent) {
            val hlsExtractorFactory = DefaultHlsExtractorFactory(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
                    DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS,
                true,
            )
            val dataSourceFactory = DataSource.Factory { onlineSource.createDataSource() }
            val hlsSource = HlsMediaSource.Factory(dataSourceFactory)
                .setExtractorFactory(hlsExtractorFactory)
                .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(5))
                .createMediaSource(item)
            player.setMediaSource(hlsSource, startMs)
        } else {
            player.setMediaItem(item, startMs)
        }
        player.prepare()
        player.playWhenReady = true
    }

    /** İndirilmiş kopyayı oynatır ([item] indirme isteğinden gelir; HLS/DASH'te indirilen kaliteyle sınırlıdır). */
    fun loadDownloaded(item: MediaItem, startMs: Long) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post { loadDownloaded(item, startMs) }
            return
        }
        if (!isSurfaceReady) {
            Log.d("PlaybackController", "Yüzey henüz hazır değil; indirilen içerik erken hazırlanıyor.")
        }
        player.stop()
        player.clearMediaItems()
        activeHttpSession.cookieJar.clear()
        activeHttpSession = PlaybackHttpSession(emptyMap(), StreamPlaybackCookieJar())
        onlineSource = createOnlineSource(activeHttpSession)
        stallTracker.reset("İndirilen")
        ui = ui.copy(error = null, ended = false, buffering = true, firstFrameRendered = false)
        player.setMediaItem(item, startMs)
        player.prepare()
        player.playWhenReady = true
    }

    /** İndirilen kopya bulunamadı (silinmiş/bozuk): oynatıcı hata ekranını gösterir. */
    fun markUnavailable() {
        ui = ui.copy(error = PlaybackError.Unavailable, buffering = false)
    }

    fun clearError() {
        ui = ui.copy(error = null)
    }

    fun togglePlay() {
        if (player.isPlaying) player.pause() else player.play()
    }

    /** Yanlış içerik engellendiğinde veya beklemeye geçerken sesi/oynatmayı duraklatır. */
    fun pause() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            Handler(Looper.getMainLooper()).post {
                if (!released) {
                    player.playWhenReady = false
                    player.pause()
                }
            }
            return
        }
        if (!released) {
            player.playWhenReady = false
            player.pause()
        }
    }

    fun seekBy(deltaMs: Long) {
        stallTracker.onSeekStarted()
        isSeeking = true
        cancelSeekWatchdog()
        watchdogReprepareCount = 0
        startSeekWatchdog()
        val duration = player.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, duration)
        onExplicitSeek?.invoke(target)
        player.seekTo(target)
    }

    fun seekTo(positionMs: Long) {
        stallTracker.onSeekStarted()
        isSeeking = true
        cancelSeekWatchdog()
        watchdogReprepareCount = 0
        startSeekWatchdog()
        onExplicitSeek?.invoke(positionMs.coerceAtLeast(0L))
        player.seekTo(positionMs.coerceAtLeast(0L))
    }

    override fun positionMs(): Long = player.currentPosition

    /** Süre bilinmiyorsa 0. */
    override fun durationMs(): Long = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L

    // ---- altyazı ----

    private fun textGroups(): List<Tracks.Group> =
        player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.isSupported }

    /** Videonun kendi altyazı parçaları (dil etiketi parçanın söylediğidir, çoğu zaman `en`/`tr` gibi kısa kod). */
    override fun embeddedSubtitles(): List<EmbeddedSubtitle> {
        val textOff = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        return textGroups().mapIndexed { i, group ->
            val format = group.mediaTrackGroup.getFormat(0)
            EmbeddedSubtitle(i, format.language, selected = !textOff && group.isSelected, label = format.label)
        }
    }

    private fun audioGroups(): List<Tracks.Group> =
        player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }

    /** Videonun ses parçaları (dil etiketiyle; altyazı menüsünde birden çoksa seçilir). */
    fun audioTracks(): List<AudioTrack> = audioGroups().mapIndexed { i, group ->
        val format = group.mediaTrackGroup.getFormat(0)
        AudioTrack(i, format.language, format.label, group.isSelected, format.channelCount.coerceAtLeast(0), format.sampleMimeType)
    }

    /** Desteklenmeyenler dahil tüm ses parçalarını döndürür (Türkçe ses doğrulaması desteklenmeyen izleri ayırt eder). */
    fun allAudioTrackInfos(): List<com.kaan.play.data.player.AudioTrackInfo> {
        var supportedIndex = 0
        return player.currentTracks.groups
            .filter { it.type == C.TRACK_TYPE_AUDIO }
            .map { group ->
                val format = group.mediaTrackGroup.getFormat(0)
                val supported = group.isSupported
                val indexForSelect = if (supported) supportedIndex++ else -1
                com.kaan.play.data.player.AudioTrackInfo(
                    index = indexForSelect,
                    language = format.language,
                    label = format.label,
                    isSelected = supported && group.isSelected,
                    isSupported = supported,
                    mime = format.sampleMimeType,
                    channelCount = format.channelCount.coerceAtLeast(0),
                )
            }
    }

    private fun videoGroups(): List<Tracks.Group> =
        player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO && it.isSupported }

    /** Videonun çözünürlük/bitrate seçenekleri (uyarlanabilir akışlarda birden çok; düz dosyada tek). */
    fun videoOptions(): List<VideoOption> = videoGroups().flatMapIndexed { gi, group ->
        (0 until group.length).filter { group.isTrackSupported(it) }.map { ti ->
            val f = group.mediaTrackGroup.getFormat(ti)
            VideoOption(gi, ti, f.width.coerceAtLeast(0), f.height.coerceAtLeast(0), f.bitrate.coerceAtLeast(0), group.isTrackSelected(ti))
        }
    }

    /** Video parçasını seçer; [option] null: "Otomatik" (oynatıcı kendi seçer). */
    fun selectVideo(option: VideoOption?) {
        val builder = player.trackSelectionParameters.buildUpon()
        if (option == null) {
            builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        } else {
            val group = videoGroups().getOrNull(option.group) ?: return
            builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.track))
        }
        player.trackSelectionParameters = builder.build()
    }

    /** Video seçimi elle sabitlenmiş mi (aksi hâlde "Otomatik")? */
    fun videoPinned(): Boolean = player.trackSelectionParameters.overrides.keys.any { it.type == C.TRACK_TYPE_VIDEO }

    /**
     * İlk ses parçası seçiminde tercih edilen diller (öncelik sırasıyla; [com.kaan.play.data.player.AudioLanguagePolicy]):
     * dosyanın varsayılanı (ör. Hintçe) bir an bile çalmasın. Elle seçim (override) bundan etkilenmez; altyazı parametrelerine dokunmaz.
     */
    fun setPreferredAudioLanguages(languages: List<String>) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguages(*languages.toTypedArray())
            .build()
    }

    fun selectAudio(index: Int) {
        val group = audioGroups().getOrNull(index) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
            .build()
    }

    /** Videonun içindeki parçayı açar (Media3 çizer). */
    override fun selectEmbeddedSubtitle(index: Int) {
        val group = textGroups().getOrNull(index) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
            .build()
    }

    /** Media3'ün altyazı çizimini kapatır (altyazı kapalıyken ya da harici altyazıyı biz çizerken). */
    override fun disableEmbeddedSubtitles() {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }

    private fun currentVideoBitrate(): Int? {
        val direct = player.videoFormat?.bitrate?.takeIf { it > 0 && it != Format.NO_VALUE }
        if (direct != null) return direct
        return player.currentTracks.groups
            .firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
            ?.mediaTrackGroup
            ?.let { group ->
                (0 until group.length)
                    .map { group.getFormat(it).bitrate }
                    .firstOrNull { it > 0 && it != Format.NO_VALUE }
            }
    }

    private fun logStallDetail() {
        val detail = PlaybackStallTracker.formatStallDetail(
            sourceName = stallTracker.sourceName,
            videoBitrate = currentVideoBitrate(),
            bandwidthEstimate = bandwidthMeter.bitrateEstimate.takeIf { it > 0L },
            bufferedPositionMs = player.bufferedPosition,
            currentPositionMs = player.currentPosition,
        )
        Log.d("PlayMatch", detail)
    }

    fun release() {
        if (released) return
        released = true
        cancelSeekWatchdog()
        pendingLoad = null
        activeHttpSession.cookieJar.clear()
        val summary = stallTracker.finish()
        Log.d("PlayMatch", summary)
        logStallDetail()
        if (Looper.myLooper() == Looper.getMainLooper()) {
            player.release()
        } else {
            Handler(Looper.getMainLooper()).post {
                player.release()
            }
        }
    }

    /** Adresin ilk baytlarına bakar (ağ, arka plan iş parçacığı) ve sonucu ana iş parçacığında [done]'a verir; hata → null. */
    private fun probeMime(stream: PlayableStream, done: (String?) -> Unit) {
        val session = activeHttpSession
        Thread({
            val sniffed = runCatching {
                val builder = okhttp3.Request.Builder().url(stream.url).header("Range", "bytes=0-2047")
                if (session.headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) builder.header("User-Agent", DEFAULT_USER_AGENT)
                session.headers.forEach { (k, v) -> builder.header(k, v) }
                client.newBuilder()
                    .dns(com.kaan.play.data.net.Ipv4FirstDns.wrapping(client.dns))
                    .cookieJar(session.cookieJar)
                    .callTimeout(8, TimeUnit.SECONDS)
                    .build()
                    .newCall(builder.build())
                    .execute()
                    .use { response ->
                        val buffer = ByteArray(2048)
                        val n = response.body?.byteStream()?.read(buffer) ?: -1
                        if (n <= 0) null else MimeSniff.fromHead(buffer, n)
                    }
            }.getOrNull()
            mainHandler.post { done(sniffed) }
        }, "mime-probe").apply { isDaemon = true }.start()
    }

    companion object {
        internal fun isSoftwareDecoder(decoderName: String): Boolean {
            val lower = decoderName.lowercase(Locale.ROOT)
            if (lower.startsWith("omx.google.") ||
                lower.startsWith("c2.android.") ||
                lower.startsWith("omx.ffmpeg.") ||
                lower.startsWith("c2.google.") ||
                lower.contains(".sw.") ||
                lower.endsWith(".sw") ||
                lower.contains("software")
            ) {
                return true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    val codecInfo = MediaCodecList(MediaCodecList.REGULAR_CODECS)
                        .codecInfos.firstOrNull { it.name.equals(decoderName, ignoreCase = true) }
                    if (codecInfo != null) {
                        return codecInfo.isSoftwareOnly || !codecInfo.isHardwareAccelerated
                    }
                } catch (_: Throwable) {}
            }
            return false
        }

        const val DEFAULT_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        private const val TORRENT_READ_TIMEOUT_S = 120L

        /** Çözücü başlatma/çözme hataları (geçici olabilir): kaynak atılmadan önce bir kez yeniden hazırlanır. */
        internal fun isTransientDecoderError(code: Int): Boolean =
            code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED || code == PlaybackException.ERROR_CODE_DECODING_FAILED

        /** Kaynağın başlıklarıyla gönderilen istek 4xx aldıysa başlıksız bir kez daha denenir (başlıksız istek yeniden denenmez). */
        internal fun retryWithoutHeaders(responseCode: Int?, headersSent: Boolean): Boolean =
            headersSent && responseCode != null && responseCode in 400..499

        /** `https://x/y.m3u8?token` gibi adreslerde ya da uzantısız HLS/DASH'te Media3 türü kendi çıkaramaz. */
        internal fun streamMimeType(url: String): String? {
            val lower = url.lowercase(Locale.ROOT)
            return when {
                ".m3u8" in lower || "/hls/" in lower || "/txt/" in lower || lower.endsWith(".txt") -> MimeTypes.APPLICATION_M3U8
                ".mpd" in lower -> MimeTypes.APPLICATION_MPD
                else -> fileMimeType(lower)
            }
        }

        /** Sorgu/parça atıldıktan sonra yolun uzantısına göre düz dosya türü; uzantı yoksa/bilinmiyorsa null (Media3 içerikten çıkarır). */
        private fun fileMimeType(lowerUrl: String): String? {
            val path = lowerUrl.substringBefore('#').substringBefore('?')
            return when (path.substringAfterLast('/').substringAfterLast('.', "")) {
                "mkv" -> MimeTypes.VIDEO_MATROSKA
                "webm" -> MimeTypes.VIDEO_WEBM
                "mp4", "m4v" -> MimeTypes.VIDEO_MP4
                "avi" -> MimeTypes.VIDEO_AVI
                else -> null
            }
        }

        /** Hata ayrıntısı (ana iletide gösterilmez): "ERROR_CODE_IO_BAD_HTTP_STATUS (2004) http=404". */
        internal fun failureDetail(e: PlaybackException, httpCode: Int?): String =
            "${e.errorCodeName} (${e.errorCode})" + (httpCode?.let { " http=$it" } ?: "")

        internal fun errorOf(e: PlaybackException): PlaybackError = when (e.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> PlaybackError.Network

            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED -> PlaybackError.Unavailable

            else -> PlaybackError.Format
        }
    }
}

/**
 * TS segmentlerinin başında bulunan sahte resim (PNG/JPG) ve çöp başlıkları 0x47 (TS sync byte) baytına kadar kırpar.
 */
@OptIn(UnstableApi::class)
private class TsSniffingDataSource(private val upstream: DataSource) : DataSource {
    private var isTsSegment = false
    private var headerSkipped = false

    override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
        val path = dataSpec.uri.path?.lowercase(Locale.ROOT) ?: ""
        val query = dataSpec.uri.query?.lowercase(Locale.ROOT) ?: ""
        isTsSegment = path.endsWith(".ts") || path.endsWith(".image") || path.contains("/hls") ||
            path.contains("/segment") || query.contains(".ts") || query.contains("format=ts")
        headerSkipped = false
        return upstream.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (!isTsSegment || headerSkipped || length <= 0) {
            return upstream.read(buffer, offset, length)
        }
        val temp = ByteArray(minOf(length, 4096))
        val readBytes = upstream.read(temp, 0, temp.size)
        if (readBytes <= 0) return readBytes

        headerSkipped = true
        // Oynatma listesi/manifest (ör. …/hls/…/master.txt) asla kırpılmaz: bkz. [TsSniff].
        val skip = TsSniff.trimFor(temp, readBytes, contentType())
        val validLen = readBytes - skip
        System.arraycopy(temp, skip, buffer, offset, validLen)
        return validLen
    }

    private fun contentType(): String? = runCatching {
        upstream.responseHeaders.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value?.firstOrNull()
    }.getOrNull()

    override fun getUri(): android.net.Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        upstream.close()
    }
}
