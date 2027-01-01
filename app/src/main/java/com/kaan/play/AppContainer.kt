package com.kaan.play

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.kaan.play.data.addon.AddonRepository
import com.kaan.play.data.addon.DefaultCatalogAddons
import com.kaan.play.data.addon.DefaultSubtitleAddons
import com.kaan.play.data.addon.OkHttpManifestFetcher
import com.kaan.play.data.sync.LocalProfileRepository
import com.kaan.play.data.sync.LocalSyncBackup
import com.kaan.play.data.sync.SupabaseCloudSync
import com.kaan.play.data.speedtest.InternetSpeedTest
import com.kaan.play.data.db.PlayDatabase
import com.kaan.play.data.download.DownloadCenter
import com.kaan.play.data.download.DownloadFiles
import com.kaan.play.data.download.DownloadSubtitleFetcher
import com.kaan.play.data.download.PlayDownloadService
import com.kaan.play.data.library.ContinueWatching
import com.kaan.play.data.library.LibraryRepository
import com.kaan.play.data.library.NextEpisodeResolver
import com.kaan.play.data.net.PlayJson
import com.kaan.play.data.cloudstream.CsDexLoader
import com.kaan.play.data.cloudstream.CsDexStore
import com.kaan.play.data.cloudstream.CsRepository
import com.kaan.play.data.cloudstream.CsRuntime
import com.kaan.play.data.cloudstream.CsStreamProvider
import com.kaan.play.data.cloudstream.PluginRepoRequestHandler
import com.kaan.play.data.match.toContentIdentity
import com.kaan.play.data.plugin.FilePluginCodeStore
import com.kaan.play.data.plugin.OkHttpPluginCodeFetcher
import com.kaan.play.data.plugin.PluginRepository
import com.kaan.play.data.plugin.PluginSettingsRepository
import com.kaan.play.data.plugin.PluginStreamProvider
import com.kaan.play.data.plugin.DeepLinkHandler
import com.kaan.play.data.plugin.SourceInstaller
import com.kaan.play.data.plugin.runtime.PluginRuntime
import com.kaan.play.data.settings.SettingsRepository
import com.kaan.play.data.settings.WhatsNewCoordinator
import com.kaan.play.data.settings.WhatsNewRules
import com.kaan.play.data.stream.AddonStreamProvider
import com.kaan.play.data.stream.CompositeStreamProvider
import com.kaan.play.data.download.SourceProbe
import com.kaan.play.data.stream.SizeProbe
import com.kaan.play.data.stream.SourceHealthStore
import com.kaan.play.data.stream.SourceMemory
import com.kaan.play.data.stream.TorrentStreamProvider
import com.kaan.play.data.stream.StreamProvider
import com.kaan.play.data.stream.StreamRequest
import com.kaan.play.data.stream.StreamResult
import com.kaan.play.data.stream.StreamSource
import com.kaan.play.data.stream.StreamVerdicts
import com.kaan.play.data.subtitle.AddonSubtitleProvider
import com.kaan.play.data.subtitle.CompositeSubtitleProvider
import com.kaan.play.data.subtitle.OnlineSubtitleProvider
import com.kaan.play.data.subtitle.SubdlSubtitleProvider
import com.kaan.play.data.subtitle.SubtitleLoader
import com.kaan.play.data.subtitle.SubtitleSearchCache
import com.kaan.play.data.subtitle.SubtitleMemory
import com.kaan.play.data.subtitle.SubtitleProvider
import com.kaan.play.data.subtitle.translate.MlKitTranslationEngine
import com.kaan.play.data.subtitle.translate.TranslatedSubtitleStore
import com.kaan.play.data.subtitle.translate.TranslationEngine
import com.kaan.play.data.tmdb.TmdbRepository
import com.kaan.play.data.torrent.TorrentEngine
import com.kaan.play.data.torrent.TorrentHttpServer
import com.kaan.play.data.web.WebSiteRepository
import com.kaan.play.ui.web.AndroidWebDataCleaner
import com.kaan.play.i18n.AppLanguage
import com.kaan.play.data.update.AndroidInstallPlatform
import com.kaan.play.data.update.DownloadLauncher
import com.kaan.play.data.update.UpdateDownloadService
import com.kaan.play.data.update.UpdateChecker
import com.kaan.play.data.announcement.AnnouncementChecker
import com.kaan.play.data.update.UpdateDownloader
import com.kaan.play.data.update.UpdateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

/**
 * Elle kurulan bağımlılık kabı. DI framework'ü yok; katmanlar eklendikçe
 * (DataStore, StreamProvider) buraya tembel alanlar olarak eklenir.
 */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    val json: Json = PlayJson

    @Volatile
    private var slowConnectionModeEnabled: Boolean = SettingsRepository.DEFAULT_SLOW_CONNECTION_MODE

    val playDns: com.kaan.play.data.net.PlayDns = com.kaan.play.data.net.PlayDns(
        initialLoader = {
            kotlinx.coroutines.runBlocking {
                settings.dnsMode.first() to settings.customDohUrl.first()
            }
        },
    )

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dns(playDns)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        // Güvenlik denetimi (ilk sırada ve ağ katmanında): engellenen istek IOException ile reddedilir, DNS/DoH rebind dahil engellenir.
        .addInterceptor(com.lagradost.cloudstream3.SafePluginInterceptor())
        .addInterceptor(com.kaan.play.data.cloudstream.PlayNetworkGuard.interceptor)
        .addNetworkInterceptor(com.kaan.play.data.cloudstream.PlayNetworkGuard.interceptor)
        .addInterceptor(com.kaan.play.data.net.SlowConnectionInterceptor { slowConnectionModeEnabled })
        .addInterceptor { chain ->
            val req = chain.request()
            // 1. sn.hotlinger.com -> four.pichive.online rewrite
            val finalReq = if (req.url.host.contains("sn.hotlinger.com")) {
                val newUrl = req.url.newBuilder().host("four.pichive.online").build()
                req.newBuilder()
                    .url(newUrl)
                    .header("Referer", "https://selcukflix.app/")
                    .build()
            } else {
                req
            }

            val resp = chain.proceed(finalReq)

            // 2. SezonlukDizi HTML köprüsü: Güncel dataAlternatif22 ve dataEmbed22 uç noktalarını enjekte eder
            if (finalReq.url.host.contains("sezonlukdizi", ignoreCase = true)) {
                val contentType = resp.body?.contentType()?.toString()?.lowercase().orEmpty()
                if (contentType.contains("html") || contentType.isEmpty()) {
                    val bodyString = resp.body?.string().orEmpty()
                    if (bodyString.contains("dilsec") && !bodyString.contains("dataAlternatif")) {
                        val injected = bodyString + "\n<!-- <script src=\"/ajax/dataAlternatif22.asp\"></script><script src=\"/ajax/dataEmbed22.asp\"></script> -->"
                        val newBody = injected.toResponseBody(resp.body?.contentType())
                        return@addInterceptor resp.newBuilder().body(newBody).build()
                    } else {
                        val newBody = bodyString.toResponseBody(resp.body?.contentType())
                        return@addInterceptor resp.newBuilder().body(newBody).build()
                    }
                }
            }

            // 3. SinemaTV shortener2.link M3U8 göreli yol düzeltmesi
            if (finalReq.url.host.contains("shortener2.link", ignoreCase = true)) {
                val bodyString = resp.body?.string().orEmpty()
                if (bodyString.startsWith("#EXTM3U") && bodyString.contains("#EXT-X-STREAM-INF")) {
                    val query = finalReq.url.query
                    val rewritten = bodyString.lineSequence().joinToString("\n") { line ->
                        if (line.startsWith("/") && !line.startsWith("/content-router/r/")) {
                            "/content-router/r$line" + if (!query.isNullOrEmpty()) "?$query" else ""
                        } else {
                            line
                        }
                    }
                    val newBody = rewritten.toResponseBody(resp.body?.contentType())
                    return@addInterceptor resp.newBuilder().body(newBody).build()
                } else {
                    val newBody = bodyString.toResponseBody(resp.body?.contentType())
                    return@addInterceptor resp.newBuilder().body(newBody).build()
                }
            }

            resp
        }
        .build()

    init {
        // CloudStream eklentileri app.get()/post() ve depolama için ilklendirilir
        try {
            com.lagradost.cloudstream3.initApp(httpClient)
            com.lagradost.cloudstream3.utils.DataStore.init(appContext)
            com.lagradost.cloudstream3.DataStore.init(appContext)
            com.lagradost.cloudstream3.AcraApplication.context = appContext
            com.lagradost.cloudstream3.CloudStreamApp.context = appContext
            com.lagradost.cloudstream3.CommonActivity.context = appContext
        } catch (t: Throwable) {
            android.util.Log.e("AppContainer", "CloudStream init hatasi: ${t.message}", t)
        }

        // Pichive / Hotlinger / DPlayer çıkarıcılarını ekle (önceden tanımlı eski versiyonları temizleyip en başa ekle)
        val extApis = com.lagradost.cloudstream3.utils.extractorApis
        extApis.removeAll {
            it.mainUrl.contains("hotlinger", ignoreCase = true) ||
            it.mainUrl.contains("pichive", ignoreCase = true) ||
            it.mainUrl.contains("dplayer", ignoreCase = true) ||
            it.mainUrl.contains("molystream", ignoreCase = true)
        }
        val customExts = listOf(
            com.kaan.play.data.cloudstream.extractors.PichiveExtractor("Pichive", "https://four.pichive.online"),
            com.kaan.play.data.cloudstream.extractors.PichiveExtractor("Pichive", "https://pichive.online"),
            com.kaan.play.data.cloudstream.extractors.PichiveExtractor("Hotlinger", "https://sn.hotlinger.com"),
            com.kaan.play.data.cloudstream.extractors.PichiveExtractor("Hotlinger", "https://hotlinger.com"),
            com.kaan.play.data.cloudstream.extractors.PichiveExtractor("DPlayer", "https://four.dplayer82.site"),
            com.kaan.play.data.cloudstream.extractors.PichiveExtractor("DPlayer", "https://sn.dplayer82.site"),
            com.kaan.play.data.cloudstream.extractors.PichiveExtractor("DPlayer", "https://dplayer82.site"),
            com.kaan.play.data.cloudstream.extractors.Molystream(),
            com.kaan.play.data.cloudstream.extractors.DbxMolystream(),
            com.kaan.play.data.cloudstream.extractors.MolyTo(),
        )
        for (ext in customExts) {
            extApis.add(0, ext)
        }
    }


    /** Dil her istekte [AppLanguage.effective] ile okunur: Ayarlar'da dil değişince yeni istekler yeni dilde gider. */
    val tmdb: TmdbRepository by lazy {
        TmdbRepository(httpClient, json, BuildConfig.TMDB_API_KEY, language = AppLanguage::effective)
    }

    val database: PlayDatabase by lazy {
        Room.databaseBuilder(appContext, PlayDatabase::class.java, "play.db")
            .addMigrations(
                PlayDatabase.MIGRATION_1_2,
                PlayDatabase.MIGRATION_2_3,
                PlayDatabase.MIGRATION_3_4,
                PlayDatabase.MIGRATION_4_5,
                PlayDatabase.MIGRATION_5_6,
                PlayDatabase.MIGRATION_6_7,
                PlayDatabase.MIGRATION_7_8,
                PlayDatabase.MIGRATION_8_9,
            )
            .addCallback(object : RoomDatabase.Callback() {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    try {
                        db.execSQL("DELETE FROM subtitle_offset WHERE rowid NOT IN (SELECT rowid FROM subtitle_offset ORDER BY updatedAt DESC LIMIT 500)")
                        db.execSQL("DELETE FROM subtitle_language WHERE rowid NOT IN (SELECT rowid FROM subtitle_language ORDER BY updatedAt DESC LIMIT 500)")
                    } catch (t: Throwable) {
                        Log.e("PlayDatabase", "Subtitle onOpen budama hatasi: ${t.message}", t)
                        if (t.javaClass.name.contains("CursorWindow") || t is android.database.sqlite.SQLiteException) {
                            runCatching {
                                db.execSQL("DELETE FROM subtitle_offset")
                                db.execSQL("DELETE FROM subtitle_language")
                            }
                        }
                    }
                }
            })
            .build()
    }

    val settings: SettingsRepository by lazy {
        SettingsRepository(PreferenceDataStoreFactory.create { appContext.preferencesDataStoreFile("settings") }).apply {
            appScope.launch {
                slowConnectionMode.collect { slowConnectionModeEnabled = it }
            }
            appScope.launch {
                combine(dnsMode, customDohUrl, ::Pair).collect { (mode, customUrl) ->
                    playDns.updateConfig(mode, customUrl)
                }
            }
            onCatalogVisibilityChanged = { addonId ->
                catalogRepository.cache.removeForAddon(addonId)
                catalogRepository.cache.clear()
            }
        }
    }

    /** İçe aktarılan JSON koleksiyon rafları. */
    val collections: com.kaan.play.data.collection.CollectionRepository by lazy {
        com.kaan.play.data.collection.CollectionRepository(settings.store)
    }

    /** Elle seçilen kaynak (film/dizi başına): sonraki açılışta ve dizinin sonraki bölümünde önce denenir. Ayarlarla aynı DataStore. */
    val sourceMemory: SourceMemory by lazy { SourceMemory(settings.store) }

    /** Dil bilgisi olmayan ses parçalarında kullanıcının elle seçtiği parçayı öğrenme deposu. */
    val audioTrackLearning: com.kaan.play.data.player.AudioTrackLearningStore by lazy {
        com.kaan.play.data.player.AudioTrackLearningStore(settings.store)
    }

    /** Doğrudan HTTP kaynakların dosya boyutu (HEAD ile; hata sessizce geçilir). */
    val sizeProbe: SizeProbe by lazy { SizeProbe(httpClient) }

    /**
     * TheIntroDB intro/özet/jenerik/önizleme zamanları (yalnızca TMDB/IMDb kimliği, sezon/bölüm, süre gider; bellekte önbellek).
     * Ortak [httpClient] yerine sade istemci: çerez, site yönlendirmeleri ve eklenti başlıkları bu isteğe karışmaz;
     * PlayNetworkGuard yönlendirmeler dahil her adımda yerel/özel adresleri engeller.
     */
    val skipSegmentProvider: com.kaan.play.data.skip.SkipSegmentProvider by lazy {
        val client = OkHttpClient.Builder()
            .dns(playDns)
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
            .addInterceptor(com.kaan.play.data.cloudstream.PlayNetworkGuard.interceptor)
            .addNetworkInterceptor(com.kaan.play.data.cloudstream.PlayNetworkGuard.interceptor)
            .build()
        val introDb = com.kaan.play.data.skip.IntroDbRepository(client, json) {
            com.kaan.play.data.subtitle.DebugEndpoints.introDbBase ?: com.kaan.play.data.skip.IntroDbRepository.DEFAULT_ENDPOINT
        }
        com.kaan.play.data.skip.CombinedSkipSegmentProvider(listOf(introDb))
    }

    /** Medya içeriği yoklaması: indirme öncesi ve oynatma öncesi (HTML/sahte kaynak engeli). */
    val sourceProbe: SourceProbe by lazy { SourceProbe(httpClient) }

    /** Watch List'in izlenecekler listesi; canlı okunur, veritabanına yazılmaz. */
    val watchListReader: com.kaan.play.data.watchlist.WatchListReader by lazy {
        com.kaan.play.data.watchlist.WatchListReader(appContext)
    }

    val localProfile: LocalProfileRepository by lazy {
        LocalProfileRepository(
            PreferenceDataStoreFactory.create { appContext.preferencesDataStoreFile("profile_sync") }
        )
    }

    val localSyncBackup: LocalSyncBackup by lazy {
        LocalSyncBackup(
            history = database.watchHistoryDao(),
            favorites = database.favoriteDao(),
            profile = localProfile,
        )
    }

    val cloudSync: SupabaseCloudSync by lazy {
        SupabaseCloudSync(
            appContext = appContext,
            profiles = localProfile,
            data = localSyncData,
            records = sourceSyncRecords,
            projectUrl = BuildConfig.SUPABASE_URL,
            publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
            dns = playDns,
        )
    }

    /**
     * Bulut ve Wi-Fi senkronizasyonunun ortak veri bağlantısı: anlık görüntü (profiller PIN'siz, geçmiş, favoriler,
     * kaynaklar + durumları) ve onaylanan kaynağın [SourceInstaller] ile kurulması. Eklenti dosyaları taşınmaz.
     */
    val localSyncData: com.kaan.play.data.sync.local.LocalSyncData by lazy {
        com.kaan.play.data.sync.local.LocalSyncData(
            profiles = localProfile,
            backups = localSyncBackup,
            history = database.watchHistoryDao(),
            favorites = database.favoriteDao(),
            addonDao = database.addonDao(),
            pluginDao = database.pluginDao(),
            pluginSettings = pluginSettings,
            settings = settings,
            installer = sourceInstaller,
            webSites = webSites,
            deviceName = Build.MODEL,
            records = sourceSyncRecords,
            remover = sourceRemover,
            seededUrls = (DefaultSubtitleAddons.DEFAULTS + DefaultCatalogAddons.DEFAULTS).map { it.url },
            canRemove = { !com.kaan.play.ui.player.PlayerActivity.isOpen() },
        )
    }

    /** Kaynakların silme/ekleme kayıtları ve "Şimdi değil" kararları (bulut ve Wi-Fi ortak). */
    val sourceSyncRecords: com.kaan.play.data.sync.local.SourceSyncRecords by lazy {
        com.kaan.play.data.sync.local.SourceSyncRecords(localProfile.store)
    }

    /** Kullanıcının kaynak silmesi (silme kaydıyla) ve başka cihazdan gelen silmenin uygulanması. */
    val sourceRemover: com.kaan.play.data.sync.local.SourceRemover by lazy {
        com.kaan.play.data.sync.local.SourceRemover(database.addonDao(), addons, plugins, csRepos, webSites, sourceSyncRecords)
    }

    /** Hesap girişliyken otomatik eşitleme; tetikleyen yer yalnızca [com.kaan.play.data.sync.CloudAutoSync.request] çağırır. */
    val cloudAutoSync: com.kaan.play.data.sync.CloudAutoSync by lazy {
        com.kaan.play.data.sync.CloudAutoSync(
            scope = appScope,
            signedIn = { cloudSync.isConfigured() && cloudSync.account.value != null },
            online = ::isOnline,
            lastStart = { cloudSync.lastStart },
            log = { Log.i("PlayCloud", it) },
            onSynced = { com.kaan.play.data.sync.CloudSyncJobService.cancel(appContext) },
            sync = { cloudSync.synchronize(auto = true) },
        )
    }

    private val connectivity: android.net.ConnectivityManager?
        get() = appContext.getSystemService(android.net.ConnectivityManager::class.java)

    private fun isOnline(): Boolean = runCatching {
        val cm = connectivity ?: return true
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }.getOrDefault(true)

    /** Otomatik eşitleme tetiklemeleri: öne gelme (soğuk açılış dahil), arka plana geçme, giriş, kaynak ekleme/silme, bağlantı. */
    fun startCloudAutoSync(app: android.app.Application) {
        app.registerActivityLifecycleCallbacks(
            com.kaan.play.data.sync.AppVisibilityWatcher(
                onForeground = { cloudAutoSync.request(com.kaan.play.data.sync.CloudAutoSync.Reason.Foreground) },
                onBackground = {
                    if (cloudSync.account.value != null) {
                        com.kaan.play.data.sync.CloudSyncJobService.schedule(appContext)
                        cloudAutoSync.request(com.kaan.play.data.sync.CloudAutoSync.Reason.Background)
                    }
                },
            ),
        )
        appScope.launch {
            cloudSync.account.map { it?.userId }.distinctUntilChanged().drop(1)
                .collect { cloudAutoSync.request(com.kaan.play.data.sync.CloudAutoSync.Reason.Account) }
        }
        appScope.launch {
            val urls = com.kaan.play.data.db.AddonType.entries.map { type ->
                database.addonDao().observeOfType(type).map { rows -> rows.mapTo(HashSet()) { it.sourceUrl } }
            }
            combine(combine(urls) { it.toList() }, sourceSyncRecords.deleted, ::Pair).distinctUntilChanged().drop(1)
                .collect { cloudAutoSync.request(com.kaan.play.data.sync.CloudAutoSync.Reason.Sources) }
        }
        runCatching {
            connectivity?.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) = cloudAutoSync.onNetworkAvailable()
            })
        }
    }

    val internetSpeedTest: InternetSpeedTest by lazy {
        // Ana httpClient kullanilir: secili uygulama ici DNS saglayicisi hiz testinde de gecerlidir.
        InternetSpeedTest(httpClient)
    }

    val repoManagerCatalog: com.kaan.play.data.plugin.RepoManagerCatalog by lazy {
        com.kaan.play.data.plugin.RepoManagerCatalog(com.kaan.play.data.addon.OkHttpManifestFetcher(httpClient))
    }

    val watchPartyManager: com.kaan.play.data.party.WatchPartySessionManager by lazy {
        val rules = com.kaan.play.data.party.WatchPartySyncRules()
        val api = com.kaan.play.data.party.WatchPartyApi(cloudSync, httpClient)
        val rtClient = com.kaan.play.data.party.WatchPartyRealtimeClient(
            client = httpClient,
            scope = appScope,
            defaultMemberName = { appContext.getString(R.string.watch_party_default_member_name) },
        )
        com.kaan.play.data.party.WatchPartySessionManager(
            api = api,
            realtimeClient = rtClient,
            syncRules = rules,
            cloudSync = cloudSync,
            localProfile = localProfile,
            defaultGuestName = { appContext.getString(R.string.watch_party_default_guest_name) },
            scope = appScope,
        )
    }

    val catalogInstallCoordinator: com.kaan.play.data.plugin.CatalogInstallCoordinator by lazy {
        com.kaan.play.data.plugin.CatalogInstallCoordinator(appScope, sourceInstaller)
    }

    val library: LibraryRepository by lazy {
        LibraryRepository(database.watchHistoryDao(), database.favoriteDao(), localProfile)
    }

    /** Canlı TV kanalları son izlenme, favori ve manuel sıra deposu. */
    val liveChannels: com.kaan.play.data.provider.LiveChannelRepository by lazy {
        com.kaan.play.data.provider.LiveChannelRepository(database.liveChannelDao())
    }

    val liveCatalogs: com.kaan.play.data.provider.LiveTvCatalogRepository by lazy {
        com.kaan.play.data.provider.LiveTvCatalogRepository(database.liveCatalogDao())
    }

    /** Etkinliklerden bağımsız işler için (ör. oynatıcı kapanırken konum kaydı tamamlansın). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Bir bölümden sonraki izlenebilir bölüm (ana sayfa "devam et" ve oynatıcının otomatik sonraki bölümü ortak kullanır). */
    val nextEpisodes: NextEpisodeResolver by lazy {
        NextEpisodeResolver(
            loadSeason = { tvId, season -> tmdb.season(tvId, season) },
            today = { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) },
        )
    }

    /** CloudStream dizilerinde sıradaki bölüm (eklentinin kendi bölüm listesinden). */
    val csNextEpisodes: com.kaan.play.data.cloudstream.CsNextEpisodeFinder by lazy {
        com.kaan.play.data.cloudstream.CsNextEpisodeFinder(csRepos)
    }

    val continueWatching: ContinueWatching by lazy {
        ContinueWatching(library) { row ->
            val pluginId = row.pluginId
            val contentUrl = row.contentUrl
            when {
                // Eklenti içeriği: eklenti listesinden sıradaki bölüm; bulunamazsa veya TMDB eşleşmesi varsa TMDB yedek.
                pluginId != null && !contentUrl.isNullOrBlank() -> {
                    val cs = csNextEpisodes.next(pluginId, contentUrl, row.dataUrl, row.season, row.episode)
                    if (cs != null) {
                        cs.season to cs.episode
                    } else if (row.tmdbId > 0) {
                        try { nextEpisodes.next(row.tmdbId, row.season, row.episode) } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; null }
                    } else {
                        null
                    }
                }
                row.tmdbId > 0 -> try { nextEpisodes.next(row.tmdbId, row.season, row.episode) } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; null }
                else -> null
            }
        }
    }

    val externalCatalogStore: com.kaan.play.data.catalog.ExternalCatalogStore by lazy {
        com.kaan.play.data.catalog.ExternalCatalogStore(
            filesDir = context.filesDir,
            addonDao = database.addonDao(),
        )
    }

    val addons: AddonRepository by lazy {
        AddonRepository(
            dao = database.addonDao(),
            fetcher = OkHttpManifestFetcher(httpClient),
            onAddonRemoved = { settings.clearCatalogVisibilityForAddon(it) },
            onSourceUrlRemoved = { url -> externalCatalogStore.deleteBySourceUrl(url) },
        )
    }

    private val preSeedHasPriorState = kotlinx.coroutines.CompletableDeferred<Boolean>()
    @Volatile
    private var preSeedCaptureStarted: Boolean = false

    /**
     * İlk açılışta varsayılan addon'ları ekler: altyazı (AltyazıDB, AltyazıTR; kullanıcı kararı 2026-10-20) ve
     * Play Özel Kataloglar (kullanıcı kararı 2026-10-21). Her grubun kendi bayrağı var; ağa çıkılmaz.
     */
    fun seedDefaultAddons(): Job {
        preSeedCaptureStarted = true
        return appScope.launch {
            val hadPrior = runCatching { settings.hasPriorAppState() }.getOrDefault(false)
            preSeedHasPriorState.complete(hadPrior)
            DefaultSubtitleAddons.seedIfNeeded(database.addonDao(), settings.store)
            DefaultCatalogAddons.seedIfNeeded(database.addonDao(), settings.store)
            wrongContentBlocks.ensureLoaded()
            cleanupTraktPlugins()
        }
    }

    private suspend fun cleanupTraktPlugins() {
        try {
            val allPlugins = database.pluginDao().observeAll().first()
            for (p in allPlugins) {
                if (p.pluginId.contains("traktsync", ignoreCase = true) ||
                    p.name.contains("traktsync", ignoreCase = true) ||
                    p.pluginId.contains("pltmustafa", ignoreCase = true)
                ) {
                    database.pluginDao().delete(p.id)
                    csDexStore.delete(p.id)
                    Log.i("PlayApp", "TraktSync veritabanından ve diskten silindi: ${p.pluginId}")
                }
            }
        } catch (t: Throwable) {
            Log.w("PlayApp", "TraktSync kalıntı temizleme hatası: ${t.message}")
        }
    }

    /** Eklenti ayarları (`onSettings` ile bildirilen değerler), eklenti başına; ayrı bir DataStore dosyasında. */
    val pluginSettings: PluginSettingsRepository by lazy {
        PluginSettingsRepository(PreferenceDataStoreFactory.create { appContext.preferencesDataStoreFile("plugin_settings") })
    }

    /** Nuvio eklenti depoları (JS kazıyıcılar; Faz 2). Kodlar uygulamaya özel `filesDir/plugins` içinde durur. */
    /** Eklenti güncelleme motoru: elle ("Tümünü denetle") ve açılıştaki otomatik güncelleme ortak kullanır. */
    val pluginUpdater: com.kaan.play.data.plugin.PluginUpdater by lazy {
        com.kaan.play.data.plugin.PluginUpdater(plugins, csRepos, addons)
    }

    val pluginAutoUpdater: com.kaan.play.data.plugin.PluginAutoUpdater by lazy {
        com.kaan.play.data.plugin.PluginAutoUpdater(
            enabled = { settings.autoUpdatePlugins.first() },
            lastSuccess = { settings.pluginAutoUpdateLastSuccess.first() },
            saveSuccess = { settings.setPluginAutoUpdateLastSuccess(it) },
            lastAttempt = { settings.pluginAutoUpdateLastAttempt() },
            saveAttempt = { settings.setPluginAutoUpdateLastAttempt(it) },
            targets = { pluginUpdater.autoTargets() },
            isPlaying = { com.kaan.play.ui.player.PlayerActivity.isOpen() },
        )
    }

    private val pluginAutoUpdateStarted = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Süreç başına bir kez: açılış ve arayüz yavaşlamasın diye biraz bekleyip arka planda otomatik eklenti güncellemesini
     * çalıştırır; kurulduysa kısa bildirim ("N eklenti güncellendi"). Hata sessizdir; CloudStream için yeniden başlatma
     * penceresi gösterilmez (yeni kod sonraki açılışta yüklenir).
     */
    fun startPluginAutoUpdate() {
        if (!pluginAutoUpdateStarted.compareAndSet(false, true)) return
        appScope.launch {
            kotlinx.coroutines.delay(PLUGIN_AUTO_UPDATE_START_DELAY_MS)
            val updated = when (val r = pluginAutoUpdater.runIfDue()) {
                is com.kaan.play.data.plugin.PluginAutoUpdater.Result.Done -> r.updated
                is com.kaan.play.data.plugin.PluginAutoUpdater.Result.Failed -> r.updated
                else -> 0
            }
            if (updated > 0) {
                pluginAutoUpdater.awaitIdle()
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(
                        appContext,
                        appContext.resources.getQuantityString(com.kaan.play.R.plurals.plugins_auto_updated, updated, updated),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    val plugins: PluginRepository by lazy {
        PluginRepository(
            addonDao = database.addonDao(),
            pluginDao = database.pluginDao(),
            fetcher = OkHttpManifestFetcher(httpClient),
            codeFetcher = OkHttpPluginCodeFetcher(httpClient),
            store = FilePluginCodeStore(File(appContext.filesDir, "plugins")),
            onPluginRemoved = { pluginSettings.clear(it) },
        )
    }

    /** CloudStream .cs3 eklenti DEX dosyaları: `filesDir/cloudstream/`. */
    val csDexStore: CsDexStore by lazy { CsDexStore(File(appContext.filesDir, "cloudstream")) }

    /** CloudStream DEX yükleyicisi (PathClassLoader; tek seferde bir yükleme). */
    val csDexLoader: CsDexLoader by lazy { CsDexLoader(appContext) }

    /** CloudStream eklenti çalıştırıcısı (search → load → loadLinks akışı). */
    val csRuntime: CsRuntime by lazy { CsRuntime() }

    /** CloudStream alt depo sahiplik kayıtları (manual vs üst depodan onaylanan). */
    val subRepoOwnership: com.kaan.play.data.cloudstream.SubRepoOwnershipStore by lazy {
        com.kaan.play.data.cloudstream.SubRepoOwnershipStore(settings.store).apply {
            appScope.launch {
                runCatching {
                    val existing = database.addonDao().observeOfType(com.kaan.play.data.db.AddonType.CLOUDSTREAM_REPO).first()
                    seedInitialManualReposIfFirstTime(existing.map { it.sourceUrl })
                }
            }
        }
    }

    /** CloudStream depo yöneticisi (Faz 3). Depo satırı `addons`, eklentiler `plugins` tablosunda. */
    val csRepos: CsRepository by lazy {
        CsRepository(
            addonDao = database.addonDao(),
            pluginDao = database.pluginDao(),
            fetcher = OkHttpManifestFetcher(httpClient),
            httpClient = httpClient,
            store = csDexStore,
            loader = csDexLoader,
            ownershipStore = subRepoOwnership,
            onSubReposDiscovered = { parentUrl, subs ->
                pluginRepoRequests.enqueueFromParent(parentUrl, subs)
            },
        )
    }

    /** "Eklenti ekle": adresin içeriğine bakıp addon mu eklenti deposu mu CloudStream deposu mu olduğunu kendisi anlar. */
    val manifestFetcher: com.kaan.play.data.addon.ManifestFetcher by lazy { OkHttpManifestFetcher(httpClient) }

    /** "Eklenti ekle": adresin içeriğine bakıp addon mu eklenti deposu mu CloudStream deposu mu olduğunu kendisi anlar. */
    val sourceInstaller: SourceInstaller by lazy { SourceInstaller(addons, plugins, csRepos, manifestFetcher, onAdded = { sourceSyncRecords.recordAdded(it) }) }

    /** Sağlayıcı merkezli ana sayfa için sağlayıcı listesi ve seçim durumu (Aşama A). */
    val providers: com.kaan.play.data.provider.ProviderRepository by lazy {
        com.kaan.play.data.provider.ProviderRepository(database.addonDao(), database.pluginDao(), settings.store, csRepos, appScope)
    }

    /** Sağlayıcı merkezli ana sayfa için katalog çekme ve önbellek yöneticisi (Aşama B). */
    val catalogRepository: com.kaan.play.data.provider.CatalogRepository by lazy {
        com.kaan.play.data.provider.CatalogRepository(
            addonDao = database.addonDao(),
            pluginDao = database.pluginDao(),
            csRepository = csRepos,
            csRuntime = csRuntime,
            httpClient = httpClient,
            getDisabledCatalogs = { settings.disabledCatalogs.first() },
            externalCatalogStore = externalCatalogStore,
        )
    }

    /**
     * JS kazıyıcı çalıştırıcısı (QuickJS). Gerçek TMDB anahtarı yalnızca ağ köprüsüne verilir, eklentilere yer tutucu görünür.
     * Aynı anda en çok [PluginStreamProvider.MAX_PARALLEL] eklenti çalışır (her biri ayrı bir QuickJS örneği).
     */
    val pluginRuntime: PluginRuntime by lazy {
        PluginRuntime(
            httpClient, BuildConfig.TMDB_API_KEY,
            maxConcurrent = PluginStreamProvider.MAX_PARALLEL,
            log = { level, message -> Log.d("PlayPlugin", "[$level] $message") },
        )
    }

    /** Kullanıcının eklediği web siteleri (reklamsız web görünümü). */
    val webSites: WebSiteRepository by lazy {
        WebSiteRepository(database.addonDao(), AndroidWebDataCleaner(appContext), onAdded = { sourceSyncRecords.recordAdded(it) })
    }

    /**
     * Wi-Fi senkronizasyonu (aynı ağdaki iki cihaz). Tembel: uygulama açılışında hiçbir sunucu başlamaz; yalnızca
     * kart açılınca [com.kaan.play.data.sync.local.LocalSyncController.open] çağrılır.
     */
    val localSync: com.kaan.play.data.sync.local.LocalSyncController by lazy {
        com.kaan.play.data.sync.local.LocalSyncController(
            data = localSyncData,
            nsd = com.kaan.play.data.sync.local.LocalSyncNsd(appContext),
            scope = appScope,
        )
    }

    /**
     * Kaynaklar tek birleşik sağlayıcıdan gelir: aktif addon'lar ([AddonStreamProvider]),
     * açık Nuvio JS eklentileri ([PluginStreamProvider]) ve açık CS .cs3 eklentileri ([CsStreamProvider]).
     * Zaman aşımı Ayarlar'daki ortak kaynak zaman aşımıdır; her istekte yeniden okunur.
     */
    val streams: StreamProvider by lazy {
        TorrentStreamProvider(recordedRawStreams, server = { settings.torrentServer.first() }, onBuiltIn = torrentEngine::warmUp)
    }

    /** Yerel kaynak sağlığı deposu (hata geçmişi, sunucu güvenilirliği, kara liste, eklenti sağlığı). */
    val sourceHealth: SourceHealthStore by lazy {
        SourceHealthStore(settings.store)
    }

    private val recordedRawStreams: StreamProvider by lazy {
        object : StreamProvider {
            override fun streams(request: StreamRequest): Flow<StreamResult> =
                rawStreams.streams(request).onEach { result ->
                    sourceHealth.recordPluginResult(result)
                }

            override suspend fun sources(request: StreamRequest): List<StreamSource> =
                rawStreams.sources(request)
        }
    }

    /**
     * Yerleşik torrent motoru (libtorrent4j): `magnet:`/infoHash kaynakları, kullanıcı torrent sunucusu girmediyse bununla oynar.
     * Geçici veriler uygulamaya özel önbellek dizininde durur ve son oynatıcı kapanınca silinir.
     */
    val torrentEngine: TorrentEngine by lazy {
        TorrentEngine(
            dir = File(appContext.externalCacheDir ?: appContext.cacheDir, "torrents"),
            stateDir = File(appContext.filesDir, "torrent-state"),
        )
    }

    /** Torrent dosyasını oynatıcıya `127.0.0.1` üzerinden http olarak veren yerel sunucu. */
    val torrentServer: TorrentHttpServer by lazy { TorrentHttpServer(torrentEngine) }

    /** Film/dizi yanlış içerik veren kaynakları kalıcı olarak engelleme deposu (DataStore, en çok 500 kayıt). */
    val wrongContentBlocks: com.kaan.play.data.stream.WrongContentBlockStore by lazy {
        com.kaan.play.data.stream.WrongContentBlockStore(settings.store)
    }

    /** Eklenti başına yerel ses senkronu bozuk bildirim sayacı. */
    val audioSyncReports: com.kaan.play.data.stream.AudioSyncReportStore by lazy {
        com.kaan.play.data.stream.AudioSyncReportStore(settings.store)
    }

    /** Oynatma sırasında "bu içerik değil" diye reddedilen kaynaklar (bellek içi, oturum boyunca): aynı içerikte bir daha listeye girmez. */
    val streamVerdicts: StreamVerdicts by lazy { StreamVerdicts() }

    private val rawStreams: StreamProvider by lazy {
        CompositeStreamProvider(
            providers = listOf(
                AddonStreamProvider(addons = addons::enabledAddons, client = httpClient, timeout = sourceTimeout),
                PluginStreamProvider(
                    plugins = plugins::enabledPlugins,
                    code = plugins::loadCode,
                    runner = { code, request, scraperId, timeoutMs, saved -> pluginRuntime.run(code, request, scraperId, timeoutMs, saved) },
                    settings = pluginSettings::get,
                    // Eklentiler kendi 45 sn bütçeleriyle yazılır; kaynak zaman aşımı ayarı (vars. 15 sn) onları erken öldürmesin.
                    timeout = { PluginStreamProvider.runBudget(sourceTimeout()) },
                    maxParallel = 6,
                ),
                CsStreamProvider(
                    repository = csRepos,
                    runtime = csRuntime,
                    identityResolver = { req ->
                        val fromTmdb = runCatching { tmdb.detail(req.type, req.tmdbId).toContentIdentity(req.season, req.episode) }.getOrNull()
                        fromTmdb ?: run {
                            val title = req.title?.trim()
                            if (!title.isNullOrBlank()) {
                                com.kaan.play.data.match.ContentIdentity.of(
                                    kind = if (req.type == com.kaan.play.data.model.MediaType.Tv) com.kaan.play.data.match.ContentKind.Tv else com.kaan.play.data.match.ContentKind.Movie,
                                    title = title,
                                    originalTitle = null,
                                    alternatives = emptyList(),
                                    year = req.year,
                                    tmdbId = req.tmdbId.takeIf { it > 0 },
                                    imdbId = req.imdbId,
                                    season = req.season,
                                    episode = req.episode,
                                )
                            } else null
                        }
                    },
                    // Toplam bütçe: arama + detay + bağlantı adımlarının her biri 30 sn'ye kadar sürebilir; önceki toplam 30 sn,
                    // yavaş sitelerde bulunan bağlantıları da atıyordu (Nuvio dış sınırı 120 sn).
                    timeoutMs = 30_000L,
                    totalBudgetMs = 90_000L,
                ),
            ),
            verdicts = streamVerdicts,
            isBlocked = { req, src -> wrongContentBlocks.isBlockedCached(req, src) },
        )
    }

    private val sourceTimeout: suspend () -> kotlin.time.Duration = { settings.sourceTimeoutSeconds.first().seconds }

    /**
     * Altyazı (Faz 4/A): `subtitles` kaynağı olan aktif addon'lar paralel sorulur (zaman aşımı kaynaklarla ortak). Yalnızca altyazı
     * veren addon'lar kaynak listesinde görünmez; eklentilerin ve akışın kendi altyazıları seçilen akışla gelir.
     */
    /** Altyazı arama sonuçları (film/bölüm bazında): aynı içerik tekrar açılınca sağlayıcılara yeniden sorulmaz. */
    val subtitleSearchCache: SubtitleSearchCache by lazy { SubtitleSearchCache(File(appContext.cacheDir, "subtitle-search")) }

    val subtitleProvider: SubtitleProvider by lazy {
        val languages: suspend () -> List<String> = { listOf(settings.subtitleLanguage.first(), "en") }
        val imdbFor: suspend (com.kaan.play.data.stream.StreamRequest) -> String? = { req ->
            req.imdbId?.takeIf { it.startsWith("tt") } ?: run {
                val direct = if (req.tmdbId in 1..999_999_999) {
                    runCatching { tmdb.detail(req.type, req.tmdbId).imdbId }.getOrNull()
                } else null
                direct?.takeIf { it.startsWith("tt") } ?: run {
                    val title = req.title
                    if (!title.isNullOrBlank()) {
                        com.kaan.play.data.stream.MediaIdentityResolver.resolveIdentity(
                            rawTitle = title,
                            rawYear = req.year,
                            syncData = null,
                            type = req.type,
                            tmdb = tmdb,
                        ).imdbId
                    } else null
                }
            }
        }
        CompositeSubtitleProvider(
            listOf(
                AddonSubtitleProvider(addons = addons::enabledAddons, client = httpClient, timeout = sourceTimeout),
                // Yerleşik çevrimiçi arama, IMDb (+ sezon/bölüm) ile; sıra: önce SubDL (anahtar yoksa sessizce atlanır), sonra OpenSubtitles.
                // Tercih edilen dil önce, sonra İngilizce.
                SubdlSubtitleProvider(
                    client = httpClient,
                    apiKey = BuildConfig.SUBDL_API_KEY,
                    languages = languages,
                    imdbFor = imdbFor,
                    cache = subtitleSearchCache,
                ),
                OnlineSubtitleProvider(
                    client = httpClient,
                    languages = languages,
                    imdbFor = imdbFor,
                    cache = subtitleSearchCache,
                ),
            ),
        )
    }

    /**
     * Altyazıyı kendimiz indirir: kodlama UTF-8'e çevrilip uygulamanın önbellek dizinine yazılır (sistem boşaltabilir).
     * Kullanıcının dosyadan eklediği altyazı (`content://`) ContentResolver ile okunur.
     */
    val subtitleLoader: SubtitleLoader by lazy {
        SubtitleLoader(httpClient, File(appContext.cacheDir, "subtitles"), openLocal = { uri, limit ->
            appContext.contentResolver.openInputStream(Uri.parse(uri))?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (out.size() < limit) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
        })
    }

    /** Çevrilmiş (İngilizce -> Türkçe) altyazıların önbelleği: `cacheDir/subtitles/tr-*.srt`. */
    val translatedSubtitles: TranslatedSubtitleStore by lazy { TranslatedSubtitleStore(File(appContext.cacheDir, "subtitles")) }

    /** Cihaz üstü çeviri (ML Kit); metin sunucuya gitmez. Model ilk kullanımda iner ("yalnızca Wi-Fi" ayarına uyar). */
    val translationEngine: TranslationEngine by lazy {
        MlKitTranslationEngine(
            context = appContext,
            enabledSetting = { settings.autoTranslateSubtitles.first() },
            wifiOnlySetting = { settings.downloadWifiOnly.first() },
        )
    }

    /** Seçilen altyazı dili (film/dizi başına) ve elle senkron kaydırması (içerik + altyazı başına). */
    val subtitleMemory: SubtitleMemory by lazy { SubtitleMemory(database.subtitleDao()) }

    /**
     * Çevrimdışı izleme (Faz 4/B): Media3 indirme yöneticisi + tek `SimpleCache`, Room `downloads` ile eşli. Uygulama açılırken
     * ([PlayApp]) oluşturulur ki yarım kalan indirmeler kendiliğinden devam etsin. Altyazılar kaynak listesindeki kurallarla
     * (uygulama dili + İngilizce + kullanıcının seçtiği) indirme sırasında saklanır.
     */
    val downloads: DownloadCenter by lazy {
        val files = DownloadFiles.forContext(appContext)
        DownloadCenter(
            context = appContext,
            dao = database.downloadDao(),
            files = files,
            client = httpClient,
            settings = settings,
            subtitleFetcher = DownloadSubtitleFetcher(
                loader = subtitleLoader,
                provider = subtitleProvider,
                memory = subtitleMemory,
                appLanguage = { settings.subtitleLanguage.first() },
                files = files,
            ),
            scope = appScope,
            serviceClass = PlayDownloadService::class.java,
        ).also { it.begin() }
    }

    /**
     * Oynatılabilecek en az bir açık kaynak (akış veren addon, Nuvio eklentisi veya CS eklentisi) var mı?
     * Yoksa Oynat "eklenti ekle"ye götürür. Yalnızca altyazı veren bir addon kaynak sayılmaz.
     */
    suspend fun hasEnabledSources(): Boolean =
        addons.enabledAddons().any { it.manifest.providesStreams } ||
            plugins.enabledPlugins().isNotEmpty() ||
            csRepos.enabledPlugins().isNotEmpty()

    /** Ana sayfa boş durumu için: hiç akış addon'u, Nuvio deposu veya CS deposu yok mu? (null: henüz yüklenmedi). */
    val hasAnySource: Flow<Boolean> by lazy {
        combine(addons.addons, plugins.repos, csRepos.repos) { a, r, cs ->
            a.any { it.manifest.providesStreams || it.manifest.providesCatalogs } || r.isNotEmpty() || cs.isNotEmpty()
        }
    }

    /**
     * Kurulu olan tüm eklenti / kazıyıcıların toplam sayısı (Stremio eklentileri + Nuvio kazıyıcıları + CloudStream eklentileri).
     * Ayarlar ve Eklentiler ekranlarında "Yüklü eklentiler" yanında gösterilir.
     */
    val installedSourcesCount: Flow<Int> by lazy {
        combine(
            addons.addons,
            plugins.repos,
            plugins.plugins,
            csRepos.repos,
            csRepos.plugins,
        ) { a, nRepos, nPlugins, csR, csP ->
            val nRepoIds = nRepos.map { it.id }.toSet()
            val csRepoIds = csR.map { it.id }.toSet()
            val nuvioCount = nPlugins.count { it.repoId in nRepoIds }
            val csCount = csP.count { it.repoId in csRepoIds }
            a.size + nuvioCount + csCount
        }
    }

    /**
     * Dışarıdan (https eklenti bağlantısı) gelen addon adresi. Etkinlik yazar,
     * [com.kaan.play.ui.addons.AddonsViewModel] alıp sıfırlar.
     */
    val pendingAddonUrl = MutableStateFlow<String?>(null)

    /** Bildirimden açılacak favori dizi TMDB kimliği. */
    val pendingSeriesDetailId = MutableStateFlow<Int?>(null)

    /** `play://open` bağlantısıyla açılacak Detay (MainActivity yazar, PlayRoot profil kapısından sonra açıp sıfırlar). */
    val pendingOpenLink = MutableStateFlow<com.kaan.play.data.link.OpenLink?>(null)

    /** `play://open` ile açılan dizi Detay'ında seçilecek sezon/bölüm (Detay bir kez alıp sıfırlar). */
    val pendingDetailEpisode = MutableStateFlow<com.kaan.play.data.link.OpenLink?>(null)

    /** Deep link ile gelen Watch Party oda kodu (`play://party?code=XXXXXX`). Onay penceresi bekler. */
    val pendingPartyCode = MutableStateFlow<String?>(null)

    /** `play://add?repo=` / `play://add?nuvio=` bağlantıları: mevcut [sourceInstaller] ile ekler, sonucu Snackbar'a iletir. */
    val deepLinks: DeepLinkHandler by lazy { DeepLinkHandler(sourceInstaller, appScope) }

    /** Eklentilerin 'depo ekle' istekleri (MegaWio vb.): 1.5 sn toplanır, kullanıcı onaylarsa kurulur. */
    val pluginRepoRequests: PluginRepoRequestHandler by lazy {
        PluginRepoRequestHandler(
            installer = sourceInstaller,
            addonDao = database.addonDao(),
            dataStore = settings.store,
            scope = appScope,
            ownershipStore = subRepoOwnership,
        )
    }

    /** Uygulama içi duyuru kontrolü (GitHub raw announcements.json); oturumda bir kez, arka planda. */
    val announcementChecker: AnnouncementChecker by lazy {
        AnnouncementChecker(httpClient, json, BuildConfig.VERSION_NAME, settings)
    }

    /** Sürüm yükseltmesinden sonraki tek seferlik "Bu sürümde neler yeni?" koordinatörü. */
    val whatsNewCoordinator: WhatsNewCoordinator by lazy {
        WhatsNewCoordinator(
            currentVersionName = BuildConfig.VERSION_NAME,
            settings = settings,
            persist = appScope,
            detectUpgrade = {
                val info = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        appContext.packageManager.getPackageInfo(
                            appContext.packageName,
                            android.content.pm.PackageManager.PackageInfoFlags.of(0),
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        appContext.packageManager.getPackageInfo(appContext.packageName, 0)
                    }
                }.getOrNull()
                val hasPriorStore = runCatching {
                    if (preSeedCaptureStarted) preSeedHasPriorState.await() else settings.hasPriorAppState()
                }.getOrDefault(false)
                WhatsNewRules.isAppUpgrade(
                    firstInstallTime = info?.firstInstallTime ?: 0L,
                    lastUpdateTime = info?.lastUpdateTime ?: 0L,
                    hasPriorStoredState = hasPriorStore,
                )
            },
        )
    }

    /** Uygulama içi güncelleme kontrolü (GitHub releases/latest); oturumda bir kez, etkinlik yeniden oluşsa da tekrarlanmaz. */
    val updateChecker: UpdateChecker by lazy {
        UpdateChecker(httpClient, json, BuildConfig.VERSION_NAME, abis = Build.SUPPORTED_ABIS.toList())
    }

    /** Uygulama içi güncelleme akışı: indir, SHA-256 doğrula, sistem kurulum ekranını aç (bkz. UpdateFlow). */
    val updateFlow: UpdateFlow by lazy {
        lateinit var flow: UpdateFlow
        flow = UpdateFlow(
            checker = updateChecker,
            downloader = UpdateDownloader(httpClient) { updateChecker.debugHost },
            platform = AndroidInstallPlatform(appContext),
            dir = File(appContext.cacheDir, "updates"),
            scope = appScope,
            // İndirme ön plan servisinde (bildirimde ilerleme, uygulamadan çıkılsa da sürer); servis başlatılamazsa doğrudan sürer.
            launcher = DownloadLauncher { info ->
                if (!UpdateDownloadService.start(appContext, info)) flow.launchDownload(info, appScope)
            },
        )
        flow
    }

    /** Coil görsel önbelleğini, katalog önbelleğini ve altyazı önbelleğini temizler; geçmiş/favori/hesap/eklentiler silinmez. */
    suspend fun clearCaches() {
        val loader = coil3.SingletonImageLoader.get(appContext)
        loader.memoryCache?.clear()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { loader.diskCache?.clear() }
            catalogRepository.cache.clear()
            clearDirectoryContents(File(appContext.cacheDir, "subtitle-search"))
            clearDirectoryContents(File(appContext.cacheDir, "subtitles"))
        }
    }

    companion object {
        /** Otomatik eklenti güncellemesi açılıştan bu kadar sonra başlar (açılışı ve ilk ekranı yavaşlatmasın). */
        private const val PLUGIN_AUTO_UPDATE_START_DELAY_MS = 20_000L

        internal fun clearDirectoryContents(dir: File) {
            if (!dir.isDirectory) return
            dir.listFiles()?.forEach { child -> child.deleteRecursively() }
        }
    }
}
