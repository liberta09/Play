package com.kaan.play

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaan.play.data.settings.ThemeMode
import com.kaan.play.data.settings.ThemeRules
import com.kaan.play.data.link.OpenLinkParser
import com.kaan.play.data.plugin.DeepLink
import com.kaan.play.data.subtitle.DebugEndpoints
import com.kaan.play.ui.player.PlayerNoticeLogic
import com.kaan.play.data.notify.NewEpisodeNotifier
import com.kaan.play.data.notify.NewEpisodeScheduler
import com.kaan.play.data.update.UpdateNotifications
import com.kaan.play.ui.components.SplashOverlay
import com.kaan.play.ui.components.SplashRules
import com.kaan.play.ui.components.SplashState
import com.kaan.play.ui.nav.PlayRoot
import com.kaan.play.ui.theme.PlayTheme
import com.kaan.play.ui.addons.DeepLinkHost
import com.kaan.play.ui.settings.WhatsNewDialog
import com.kaan.play.ui.update.UpdateDialog
import com.kaan.play.ui.announcement.AnnouncementDialog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

// AppCompatActivity: uygulama başına dil (AppCompatDelegate.setApplicationLocales) için gerekli.
class MainActivity : AppCompatActivity() {

    private var splash = SplashState(show = false)

    override fun onCreate(savedInstanceState: Bundle?) {
        val intentSafe = intent?.getBooleanExtra(StartupGuardRules.EXTRA_SAFE_WINDOW, false) ?: false
        val storedSafe = StartupGuardRules.isSafeWindow(this)
        if (StartupGuardRules.shouldUseSafeTheme(intentSafe, storedSafe)) {
            setTheme(R.style.Theme_Play_Safe)
        } else {
            // Manifest'teki Theme.Play.Launch yalnızca başlangıç penceresini siyah yapar.
            setTheme(R.style.Theme_Play)
        }
        super.onCreate(savedInstanceState)
        splash = createSplash(savedInstanceState)
        val container = (application as PlayApp).container
        val settings = container.settings
        // Arka planda, oturumda bir kez; hata/zaman aşımı sessiz (bkz. UpdateChecker).
        // Yalnızca debug derlemede, sahte release sunucusuyla denemek için: --es play_update_endpoint <adres>.
        val debugEndpoint = if (BuildConfig.DEBUG) intent.getStringExtra("play_update_endpoint") else null
        container.updateChecker.checkOnce(container.appScope, debugEndpoint)
        val debugWhatsNew = BuildConfig.DEBUG && intent.getBooleanExtra("play_test_whats_new", false)
        val debugUpgradeWhatsNew = BuildConfig.DEBUG && intent.getBooleanExtra("play_test_upgrade_whats_new", false)
        container.whatsNewCoordinator.checkOnce(container.appScope, container.updateChecker, debugForceShow = debugWhatsNew, debugSimulateUpgrade = debugUpgradeWhatsNew)
        val debugAnnounce = if (BuildConfig.DEBUG) intent.getStringExtra("play_announcements_endpoint") else null
        container.announcementChecker.checkOnce(container.appScope, container.updateChecker, debugAnnounce, container.whatsNewCoordinator)
        // Eklentileri otomatik güncelle: süreç başına bir kez, gecikmeli ve arka planda; oynatma sürerken bekler.
        container.startPluginAutoUpdate()
        if (BuildConfig.DEBUG && intent?.hasExtra("play_debug_disable_label_filtering") == true) {
            com.kaan.play.data.match.EpisodeSourceLabelRules.debugDisableFiltering =
                intent.getBooleanExtra("play_debug_disable_label_filtering", false)
        }
        container.appScope.launch(Dispatchers.IO) {
            if (settings.newEpisodeNotifications.first()) {
                NewEpisodeScheduler.schedule(applicationContext)
            } else {
                NewEpisodeScheduler.cancel(applicationContext)
            }
        }

        // SubtitleDao / CursorWindow koruma ve onbellek budama kalkani
        container.appScope.launch(Dispatchers.IO) {
            try {
                container.subtitleMemory.pruneAll()
            } catch (t: Throwable) {
                android.util.Log.e("MainActivity", "Altyazi onbellek kontrol hatasi: ${t.message}", t)
                if (t.javaClass.name.contains("CursorWindow") || t is android.database.sqlite.SQLiteException) {
                    runCatching { container.database.subtitleDao().clearAll() }
                }
            }
        }
        // Yalnızca debug derlemede, sahte altyazı servisiyle denemek için: --es play_subs_endpoint http://host:port (SubDL + OpenSubtitles).
        if (BuildConfig.DEBUG) {
            intent.getStringExtra("play_subs_endpoint")?.let { DebugEndpoints.subsBase = it.trimEnd('/') }
            // Sahte TheIntroDB sunucusu: --es play_introdb_endpoint http://127.0.0.1:port/v4/media (adb reverse ile). Yerel adres
            // PlayNetworkGuard'da engelli olduğundan yalnızca bu port (yalnızca debug derlemede) açılır.
            intent.getStringExtra("play_introdb_endpoint")?.let { raw ->
                DebugEndpoints.introDbBase = raw
                val uri = android.net.Uri.parse(raw)
                if (uri.host == "127.0.0.1" || uri.host == "localhost") {
                    com.kaan.play.data.cloudstream.PlayNetworkGuard.allowLoopbackPort(uri.port)
                }
            }
            // Sahte bulut hesabı sunucusu: --es play_supabase_endpoint http://127.0.0.1:port (adb reverse ile).
            intent.getStringExtra("play_supabase_endpoint")?.let { DebugEndpoints.supabaseBase = it }
            // Sahte eklenti deposu sunucusu (eklenti güncelleme denetimi): --ei play_test_repo_port N (adb reverse ile).
            // Yalnızca bu loopback portu açılır; yayın derlemesinde okunmaz.
            intent.getIntExtra("play_test_repo_port", 0).takeIf { it in 1..65535 }?.let {
                com.kaan.play.data.cloudstream.PlayNetworkGuard.allowLoopbackPort(it)
            }
            if (intent.hasExtra("simulate_release")) {
                PlayerNoticeLogic.simulateRelease = intent.getBooleanExtra("simulate_release", false)
            }
            if (intent.hasExtra("test_simulate_skip")) {
                PlayerNoticeLogic.simulateSkipOnce = intent.getBooleanExtra("test_simulate_skip", false)
            }
            if (intent.hasExtra("test_force_notice")) {
                PlayerNoticeLogic.forceNoticeForTest = intent.getBooleanExtra("test_force_notice", false)
            }
            if (intent.hasExtra("test_many_providers")) {
                testManyProviders = intent.getBooleanExtra("test_many_providers", false)
            }
            if (intent.hasExtra("test_big_buffer")) {
                PlayerNoticeLogic.testBigBuffer = intent.getBooleanExtra("test_big_buffer", false)
            }
            if (intent.hasExtra("test_force_stall")) {
                PlayerNoticeLogic.testForceStall = intent.getBooleanExtra("test_force_stall", false)
            }
            if (intent.hasExtra("play_flag_startup_focus")) {
                com.kaan.play.data.torrent.TorrentEngine.STARTUP_FOCUS_ENABLED = intent.getBooleanExtra("play_flag_startup_focus", true)
            }
            if (intent.hasExtra("play_flag_session_state")) {
                com.kaan.play.data.torrent.TorrentEngine.SESSION_STATE_ENABLED = intent.getBooleanExtra("play_flag_session_state", true)
            }
            if (intent.hasExtra("play_flag_keep_alive")) {
                com.kaan.play.data.torrent.TorrentEngine.KEEP_ALIVE_ENABLED = intent.getBooleanExtra("play_flag_keep_alive", true)
            }
            if (intent.hasExtra("play_flag_tuned_settings")) {
                com.kaan.play.data.torrent.TorrentEngine.TUNED_SETTINGS_ENABLED = intent.getBooleanExtra("play_flag_tuned_settings", true)
            }
            if (intent.hasExtra("play_idle_timeout_ms")) {
                com.kaan.play.data.torrent.TorrentEngine.IDLE_TIMEOUT_MS = intent.getLongExtra("play_idle_timeout_ms", 180_000L)
            }
        }
        if (BuildConfig.DEBUG) {
            // Duman testi: oynatıcıyı test videosuyla doğrudan aç (geçmişe yazılmaz). --es play_test_video <adres>
            if (intent.hasExtra("play_debug_fail_native")) {
                com.kaan.play.data.torrent.TorrentSupport.debugForceFailNative =
                    intent.getBooleanExtra("play_debug_fail_native", false) ||
                    intent.getStringExtra("play_debug_fail_native") == "true"
            }
            intent.getStringExtra("play_test_video")?.let { url ->
                val startMs = intent.getLongExtra("play_start_position", 0L)
                startActivity(com.kaan.play.ui.player.PlaySession.testVideo(url, startPositionMs = startMs).toIntent(this))
            }
            intent.getStringExtra("select_provider")?.let { raw ->
                val ids = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                container.appScope.launch { container.providers.setSelectedProviders(ids) }
            }
            if (intent.getBooleanExtra("play_test_seed_health", false)) {
                container.appScope.launch {
                    container.sourceHealth.seedSampleForDebug()
                    val syncSrc = com.kaan.play.data.stream.StreamSource(902L, "HDFilmDemo")
                    container.audioSyncReports.increment(syncSrc)
                    container.audioSyncReports.increment(syncSrc)
                    val sampleReq = com.kaan.play.data.stream.StreamRequest(
                        tmdbId = 999_901,
                        imdbId = "tt9999901",
                        type = com.kaan.play.data.model.MediaType.Movie,
                        title = "Örnek Test Filmi",
                        year = 2024,
                    )
                    container.wrongContentBlocks.block(sampleReq, com.kaan.play.data.stream.StreamSource(904L, "WrongAddonDemo"))
                }
            }
            if (intent.getBooleanExtra("play_test_clear_health", false)) {
                container.appScope.launch {
                    container.sourceHealth.clearHealthLogs()
                    container.audioSyncReports.clear()
                    val sampleReq = com.kaan.play.data.stream.StreamRequest(
                        tmdbId = 999_901,
                        imdbId = "tt9999901",
                        type = com.kaan.play.data.model.MediaType.Movie,
                        title = "Örnek Test Filmi",
                        year = 2024,
                    )
                    val key = com.kaan.play.data.stream.WrongContentBlocker.blockKey(sampleReq, com.kaan.play.data.stream.StreamSource(904L, "WrongAddonDemo"))
                    container.wrongContentBlocks.remove(key)
                }
            }
            val runDiag = intent.getBooleanExtra("play_diag", false) || intent.getStringExtra("play_diag") == "true"
            if (runDiag) {
                val filter = intent.getStringExtra("diag_plugins")?.split(",")?.map { it.trim() }
                container.appScope.launch {
                    com.kaan.play.data.diag.PlayDiagRunner.runDiagnostics(this@MainActivity, container, filter)
                }
            }
        }
        intent.getStringExtra("sync_email")?.let { testSyncEmail = it }
        intent.getStringExtra("sync_password")?.let { testSyncPassword = it }

        // Açılışta tek seferlik okuma (milisaniyeler): kayıtlı tema ilk karede doğru çıksın, yanıp sönmesin.
        val initialTheme = runBlocking { settings.themeMode.first() }
        val initialPerf = runBlocking { settings.performanceMode.first() }

        // Yalnızca ilk açılışta: dil değişimi gibi yeniden oluşturmalarda aynı bağlantı tekrar işlenmesin.
        if (savedInstanceState == null) {
            handleLink(intent)
            handleUpdateIntent(intent)
            handleNotificationIntent(intent)
            handlePlayIntent(intent)
        if (BuildConfig.DEBUG && intent?.hasExtra("play_debug_disable_label_filtering") == true) {
            com.kaan.play.data.match.EpisodeSourceLabelRules.debugDisableFiltering =
                intent.getBooleanExtra("play_debug_disable_label_filtering", false)
        }
        }

        try {
            StartupWindowGuard.checkDebugFailSetContent(intent)
            setContent {
            val mode by settings.themeMode.collectAsStateWithLifecycle(initialValue = initialTheme)
            val performanceMode by settings.performanceMode.collectAsStateWithLifecycle(initialValue = initialPerf)
            val systemDark = isSystemInDarkTheme()
            val resolvedTheme = ThemeRules.resolve(mode, systemDark)
            val dark = ThemeRules.isDark(mode, systemDark)
            // Durum/gezinme çubuğu ikonları temaya uysun.
            // Durum/gezinme çubuğu ikonları temaya uysun (TV Box zırhı: getChildAt / decorView korumalı).
            DisposableEffect(dark) {
                runCatching {
                    val style = if (dark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                    val decor = runCatching { window.peekDecorView() ?: window.decorView }.getOrNull()
                    if (decor != null) {
                        decor.post {
                            runCatching {
                                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                            }
                        }
                    } else {
                        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                    }
                }.onFailure { e ->
                    android.util.Log.w("MainActivity", "enableEdgeToEdge TV Box koruması: ${e.message}")
                }
                onDispose { }
            }
            PlayTheme(themeMode = resolvedTheme, performanceMode = performanceMode) {
                Box {
                    PlayRoot()
                    SplashOverlay(splash)
                    // Pencereler açılış animasyonunun üstüne çıkmasın.
                    if (!splash.active) {
                        UpdateDialog(container.updateFlow)
                        WhatsNewDialog(container.whatsNewCoordinator)
                        AnnouncementDialog(container.announcementChecker, container.updateFlow)
                    }
                    DeepLinkHost(container.deepLinks)
                }
            }
        }
            StartupGuardRules.recordSuccess(this, "MainActivity")
        } catch (e: RuntimeException) {
            StartupWindowGuard.handleStartupContentFailure(this, "MainActivity", e)
            return
        }

        // TV Box zırhı: sistem çubuğu ve pencere ayarları setContent sonrasında decorView.post içinde güvenle uygulanır
        runCatching {
            val decor = runCatching { window.peekDecorView() ?: window.decorView }.getOrNull()
            decor?.post {
                runCatching {
                    WindowCompat.setDecorFitsSystemWindows(window, false)
                }
            }
        }.onFailure { e ->
            android.util.Log.w("MainActivity", "Pencere ayarları TV Box koruması: ${e.message}")
        }
    }

    /** Açılış animasyonu yalnızca simgeden soğuk açılışta (bkz. [SplashRules.shouldShow]). */
    private fun createSplash(savedInstanceState: Bundle?): SplashState {
        val show = SplashRules.shouldShow(
            action = intent?.action,
            categories = intent?.categories,
            hasData = intent?.data != null,
            optedOut = intent?.getBooleanExtra(SplashRules.EXTRA_NO_SPLASH, false) ?: false,
            fromRecents = ((intent?.flags ?: 0) and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0,
            restored = savedInstanceState != null,
            firstInProcess = firstCreateInProcess,
            enabled = { runBlocking { (application as PlayApp).container.settings.splashAnimation.first() } },
        )
        firstCreateInProcess = false
        // Yalnızca debug: --es play_test_splash hata|kare_yok|takil
        val state = SplashState(show, if (BuildConfig.DEBUG) intent?.getStringExtra("play_test_splash") else null)
        if (!show) return state
        // İçerik sistem çubuklarının altına uzanmadığı anlarda kalan şerit de siyah olsun; bitince eski rengine döner.
        window.setBackgroundDrawableResource(android.R.color.black)
        state.onFinished = { window.setBackgroundDrawableResource(R.color.play_background) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Yeni sistemlerde Geri tuş olayı olarak gelmeyebilir; alttaki ekranın Geri işleyicilerinden önce karşılanır.
            val callback = OnBackInvokedCallback { state.finish("geri") }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback)
            state.onFinished = {
                window.setBackgroundDrawableResource(R.color.play_background)
                onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback)
            }
        }
        return state
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean = splash.onKey(event) || super.dispatchKeyEvent(event)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Animasyon sürerken bağlantı ya da bildirim gelirse içerik beklemez.
        splash.finish("yeni niyet")
        intent.getStringExtra("sync_email")?.let { testSyncEmail = it }
        intent.getStringExtra("sync_password")?.let { testSyncPassword = it }
        handleLink(intent)
        handleUpdateIntent(intent)
        handleNotificationIntent(intent)
        if (BuildConfig.DEBUG && intent.getBooleanExtra("play_test_whats_new", false)) {
            (application as PlayApp).container.whatsNewCoordinator.forceDebugShow()
        }
        handlePlayIntent(intent)
        if (BuildConfig.DEBUG) {
            if (intent.hasExtra("play_debug_fail_native")) {
                com.kaan.play.data.torrent.TorrentSupport.debugForceFailNative =
                    intent.getBooleanExtra("play_debug_fail_native", false) ||
                    intent.getStringExtra("play_debug_fail_native") == "true"
            }
            intent.getStringExtra("play_test_video")?.let { url ->
                val startMs = intent.getLongExtra("play_start_position", 0L)
                startActivity(com.kaan.play.ui.player.PlaySession.testVideo(url, startPositionMs = startMs).toIntent(this))
            }
            intent.getStringExtra("select_provider")?.let { raw ->
                val ids = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                val container = (application as PlayApp).container
                container.appScope.launch { container.providers.setSelectedProviders(ids) }
            }
            val runDiag = intent.getBooleanExtra("play_diag", false) || intent.getStringExtra("play_diag") == "true"
            if (runDiag) {
                val container = (application as PlayApp).container
                val filter = intent.getStringExtra("diag_plugins")?.split(",")?.map { it.trim() }
                container.appScope.launch {
                    com.kaan.play.data.diag.PlayDiagRunner.runDiagnostics(this@MainActivity, container, filter)
                }
            }
        }
    }

    /**
     * "Güncelleme indirildi" bildirimine dokunuldu: doğrulanmış APK hazırsa kurulum ekranı açılır
     * (bkz. [com.kaan.play.data.update.UpdateFlow.restoreReady]).
     */
    private fun handlePlayIntent(intent: Intent?) {
        if (BuildConfig.DEBUG) {
            if (intent?.getBooleanExtra("play_test_sub_repo_prompt", false) == true) triggerDebugSubRepoPrompt((application as PlayApp).container)
            val testUrl = intent?.getStringExtra("play_test_video")
            if (!testUrl.isNullOrBlank()) {
                val scheme = runCatching { android.net.Uri.parse(testUrl)?.scheme?.lowercase() }.getOrNull()
                if (scheme in listOf("http", "https", "file", "content")) {
                    val fallback = intent?.getStringExtra("play_test_fallback")
                    val session = com.kaan.play.ui.player.PlaySession.testVideo(testUrl, fallback)
                    val playIntent = session.toIntent(this)
                    if (intent?.hasExtra("play_test_fail_after_ms") == true) {
                        playIntent.putExtra("play_test_fail_after_ms", intent.getLongExtra("play_test_fail_after_ms", 0L))
                    }
                    if (intent?.hasExtra("play_test_fail_repeats") == true) {
                        playIntent.putExtra("play_test_fail_repeats", intent.getIntExtra("play_test_fail_repeats", 1))
                    }
                    if (intent?.getBooleanExtra("play_test_slow_prompt", false) == true) {
                        playIntent.putExtra("play_test_slow_prompt", true)
                    }
                    if (intent?.hasExtra("play_test_offline_seconds") == true) {
                        playIntent.putExtra("play_test_offline_seconds", intent.getIntExtra("play_test_offline_seconds", 0))
                    }
                    if (intent?.getBooleanExtra("play_autosync_full", false) == true) {
                        playIntent.putExtra("play_autosync_full", true)
                    }
                    if (intent?.hasExtra("play_sleep_test_seconds") == true) {
                        playIntent.putExtra("play_sleep_test_seconds", intent.getIntExtra("play_sleep_test_seconds", 0))
                    }
                    startActivity(playIntent)
                    return
                } else {
                    android.util.Log.w("MainActivity", "play_test_video rejected: invalid scheme $scheme")
                    return
                }
            }
        }
        val tmdbId = intent?.getIntExtra("play_tmdb_id", 0) ?: 0
        if (tmdbId > 0) {
            val typeStr = intent?.getStringExtra("play_type") ?: "movie"
            val type = if (typeStr == "tv") com.kaan.play.data.model.MediaType.Tv else com.kaan.play.data.model.MediaType.Movie
            val season = intent?.getIntExtra("play_season", -1)?.takeIf { it >= 0 }
            val episode = intent?.getIntExtra("play_episode", -1)?.takeIf { it >= 0 }
            val title = intent?.getStringExtra("play_title") ?: "Title"
            val imdbId = intent?.getStringExtra("play_imdb_id")
            val target = com.kaan.play.data.stream.PlayTarget(
                request = com.kaan.play.data.stream.StreamRequest(
                    tmdbId = tmdbId,
                    imdbId = imdbId,
                    type = type,
                    season = season,
                    episode = episode,
                    title = title,
                ),
                title = title,
                posterPath = null,
            )
            val session = com.kaan.play.ui.player.PlaySession(
                target = target,
                stream = null,
                startPositionMs = 0L,
                autoResumed = false,
            )
            val playIntent = session.toIntent(this)
            if (BuildConfig.DEBUG) {
                if (intent?.hasExtra("play_test_fail_after_ms") == true) {
                    playIntent.putExtra("play_test_fail_after_ms", intent.getLongExtra("play_test_fail_after_ms", 0L))
                }
                if (intent?.hasExtra("play_test_fail_repeats") == true) {
                    playIntent.putExtra("play_test_fail_repeats", intent.getIntExtra("play_test_fail_repeats", 1))
                }
                if (intent?.getBooleanExtra("play_test_slow_prompt", false) == true) {
                    playIntent.putExtra("play_test_slow_prompt", true)
                }
                if (intent?.hasExtra("play_test_start_ms") == true) {
                    playIntent.putExtra("play_test_start_ms", intent.getLongExtra("play_test_start_ms", -1L))
                }
                if (intent?.hasExtra("play_test_delay_dubbed_ms") == true) {
                    playIntent.putExtra("play_test_delay_dubbed_ms", intent.getLongExtra("play_test_delay_dubbed_ms", 0L))
                }
                if (intent?.hasExtra("play_test_offline_seconds") == true) {
                    playIntent.putExtra("play_test_offline_seconds", intent.getIntExtra("play_test_offline_seconds", 0))
                }
                if (intent?.getBooleanExtra("play_autosync_full", false) == true) {
                    playIntent.putExtra("play_autosync_full", true)
                }
                if (intent?.hasExtra("play_sleep_test_seconds") == true) {
                    playIntent.putExtra("play_sleep_test_seconds", intent.getIntExtra("play_sleep_test_seconds", 0))
                }
                if (intent?.hasExtra("play_test_switch_tmdb_id") == true) {
                    playIntent.putExtra("play_test_switch_tmdb_id", intent.getIntExtra("play_test_switch_tmdb_id", 0))
                    playIntent.putExtra("play_test_switch_type", intent.getStringExtra("play_test_switch_type"))
                    playIntent.putExtra("play_test_switch_title", intent.getStringExtra("play_test_switch_title"))
                    playIntent.putExtra("play_test_switch_after_ms", intent.getLongExtra("play_test_switch_after_ms", 20_000L))
                }
            }
            startActivity(playIntent)
        }
    }

    private fun handleUpdateIntent(intent: Intent?) {
        if (intent?.action != UpdateNotifications.ACTION_INSTALL) return
        val info = UpdateNotifications.decode(intent.getStringExtra(UpdateNotifications.EXTRA_INFO)) ?: return
        (application as PlayApp).container.updateFlow.restoreReady(info)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (BuildConfig.DEBUG && intent?.hasExtra("play_test_new_episode_id") == true) {
            val testId = intent.getIntExtra("play_test_new_episode_id", 0)
            val testTitle = intent.getStringExtra("play_test_new_episode_title") ?: "Test Dizi"
            val testSeason = intent.getIntExtra("play_test_new_episode_season", 1)
            val testEp = intent.getIntExtra("play_test_new_episode_number", 2)
            NewEpisodeNotifier.notify(this, testId, testTitle, testSeason, testEp)
        }
        if (intent?.action != NewEpisodeNotifier.ACTION_OPEN_SERIES) return
        val tmdbId = intent.getIntExtra(NewEpisodeNotifier.EXTRA_TMDB_ID, 0)
        if (tmdbId > 0) {
            (application as PlayApp).container.pendingSeriesDetailId.value = tmdbId
        }
    }

    /**
     * Tarayıcıdan/başka uygulamadan gelen bağlantı: https manifest bağlantısı "eklenti ekle" akışını başlatır,
     * `play://add?repo=` / `play://add?nuvio=` önce onay penceresi açar, onaylanırsa ekler (sonuç Snackbar ile).
     */
    private fun handleLink(intent: Intent?) {
        val uri = intent?.data ?: return
        if (intent.action != Intent.ACTION_VIEW) return
        val container = (application as PlayApp).container
        when (uri.scheme) {
            "https" -> container.pendingAddonUrl.value = uri.toString()
            DeepLink.SCHEME -> {
                if (uri.host == OpenLinkParser.HOST) {
                    // play://open: yalnızca Detay açılır; geçersizse uygulama her zamanki gibi açılır.
                    val params = if (uri.isHierarchical) uri.queryParameterNames.associateWith { uri.getQueryParameters(it) } else emptyMap()
                    val link = OpenLinkParser.parse(uri.scheme, uri.host, params)
                    if (link != null) {
                        android.util.Log.i("PlayLink", link.logLine())
                        container.pendingOpenLink.value = link
                    } else {
                        android.util.Log.i("PlayLink", "PlayLink open geçersiz bağlantı")
                    }
                } else if (uri.host == "party") {
                    val code = if (uri.isHierarchical) uri.getQueryParameter("code") else null
                    if (!code.isNullOrBlank()) {
                        container.pendingPartyCode.value = code.trim().uppercase()
                    }
                } else {
                    // Opak ya da hiyerarşik olmayan bağlantıda (play:add?...) getQueryParameter fırlatır.
                    val repo = if (uri.isHierarchical) uri.getQueryParameter("repo") else null
                    val nuvio = if (uri.isHierarchical) uri.getQueryParameter("nuvio") else null
                    val nuvioPlugin = if (uri.isHierarchical) uri.getQueryParameter("nuvio_plugin") else null
                    container.deepLinks.handle(uri.scheme, uri.host, repo, nuvio, nuvioPlugin)
                }
            }
        }
    }
    private fun triggerDebugSubRepoPrompt(container: AppContainer) {
        if (!BuildConfig.DEBUG) return
        container.pluginRepoRequests.enqueueFromParent(
            parentRepoUrl = "https://parent.example.com/repo.json",
            candidates = listOf(
                com.kaan.play.data.cloudstream.PluginRepoItem("Örnek Alt Depo 1", "https://example.com/sub1/repo.json"),
                com.kaan.play.data.cloudstream.PluginRepoItem("Örnek Alt Depo 2", "https://example.org/sub2/repo.json"),
            ),
        )
    }

    companion object {
        private var firstCreateInProcess = true
        var testManyProviders: Boolean = false
        var testSyncEmail: String? = null
        var testSyncPassword: String? = null
    }
}
