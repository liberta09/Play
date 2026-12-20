package com.kaan.play.ui.player

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Log
import android.util.Rational
import android.view.ViewGroup
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.kaan.play.R
import com.kaan.play.data.settings.SubtitleStyle
import com.kaan.play.ui.rememberContainer

/**
 * Oynatıcının resim içinde resim (PiP) bağlantısı: pencere parametreleri (video en-boy oranı, kaynak dikdörtgeni, Android 12+
 * kendiliğinden giriş) ve PiP penceresindeki tek uzak eylem (Oynat/Duraklat). Kurallar [PipRules]'tadır. Yalnızca dokunmatik
 * cihazda etkindir; TV/kumandada hiçbir şey yapmaz.
 */
class PictureInPicture(
    private val activity: Activity,
    private val controller: PlaybackController,
) {
    val supported: Boolean = isSupported(activity)
    private var receiver: BroadcastReceiver? = null

    /** PiP'teyken ekran kapanınca duraklatmak için (ACTION_SCREEN_OFF). */
    var onScreenOff: (() -> Unit)? = null
    private var lastKey: Any? = null

    /** Uzak eylem alıcısı (yalnızca bu uygulamadan; dışa kapalı). */
    fun register() {
        if (!supported || receiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    ACTION_PLAY_PAUSE -> if (controller.player.playWhenReady) controller.pause() else controller.player.play()
                    Intent.ACTION_SCREEN_OFF -> onScreenOff?.invoke()
                }
            }
        }
        val filter = IntentFilter(ACTION_PLAY_PAUSE).apply { addAction(Intent.ACTION_SCREEN_OFF) }
        ContextCompat.registerReceiver(activity, r, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiver = r
    }

    fun unregister() {
        val r = receiver ?: return
        receiver = null
        runCatching { activity.unregisterReceiver(r) }
    }

    /** Parametreleri yalnızca değiştiğinde sisteme verir (giriş izni, oran, oynat/duraklat ikonu). */
    fun update(canEnter: Boolean) {
        if (!supported || Build.VERSION.SDK_INT < PipRules.MIN_SDK) return
        val size = controller.player.videoSize
        val ratio = PipRules.aspectRatio(size.width, size.height, size.pixelWidthHeightRatio)
        val playing = controller.player.playWhenReady
        val key = Triple(canEnter, ratio, playing)
        if (key == lastKey) return
        lastKey = key
        runCatching { activity.setPictureInPictureParams(buildParams(canEnter, ratio, playing)) }
            .onFailure { Log.w(TAG, "PiP parametreleri verilemedi: ${it.message}") }
    }

    /** Android 12 öncesinde Ana ekran tuşunda (onUserLeaveHint) girer; 12+ kendiliğinden girişle yapılır. */
    fun enterOnUserLeave(canEnter: Boolean) {
        if (!supported || !canEnter || Build.VERSION.SDK_INT < PipRules.MIN_SDK) return
        if (Build.VERSION.SDK_INT >= PipRules.AUTO_ENTER_SDK) return
        val size = controller.player.videoSize
        val ratio = PipRules.aspectRatio(size.width, size.height, size.pixelWidthHeightRatio)
        runCatching { activity.enterPictureInPictureMode(buildParams(true, ratio, controller.player.playWhenReady)) }
            .onFailure { Log.w(TAG, "PiP'e girilemedi: ${it.message}") }
    }

    @RequiresApi(PipRules.MIN_SDK)
    private fun buildParams(canEnter: Boolean, ratio: Pair<Int, Int>, playing: Boolean): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(ratio.first, ratio.second))
            .setActions(listOf(playPauseAction(playing)))
        videoRect()?.let(builder::setSourceRectHint)
        if (Build.VERSION.SDK_INT >= PipRules.AUTO_ENTER_SDK) {
            builder.setAutoEnterEnabled(canEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    @RequiresApi(PipRules.MIN_SDK)
    private fun playPauseAction(playing: Boolean): RemoteAction {
        val label = activity.getString(if (playing) R.string.player_pause else R.string.player_play)
        val icon = Icon.createWithResource(activity, if (playing) R.drawable.ic_pip_pause else R.drawable.ic_stat_play)
        val intent = Intent(ACTION_PLAY_PAUSE).setPackage(activity.packageName)
        val pending = PendingIntent.getBroadcast(activity, REQUEST_PLAY_PAUSE, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return RemoteAction(icon, label, label, pending)
    }

    /** Videonun ekrandaki dikdörtgeni (PiP geçiş animasyonu için); bulunamazsa null. */
    @androidx.annotation.OptIn(UnstableApi::class)
    private fun videoRect(): Rect? = runCatching {
        val view = activity.findViewById<PlayerView>(R.id.player_view) ?: return@runCatching null
        val target = view.videoSurfaceView ?: view
        Rect().takeIf { target.getGlobalVisibleRect(it) && !it.isEmpty }
    }.getOrNull()

    companion object {
        private const val TAG = "PlayPip"
        private const val ACTION_PLAY_PAUSE = "com.kaan.play.action.PIP_PLAY_PAUSE"
        private const val REQUEST_PLAY_PAUSE = 4201

        /** Cihaz PiP'i destekliyor ve dokunmatik mi (TV/leanback değil). */
        fun isSupported(context: Context): Boolean {
            val pm = context.packageManager
            val uiMode = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
            return PipRules.isSupported(
                sdkInt = Build.VERSION.SDK_INT,
                hasPipFeature = pm.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE),
                hasTouchscreen = pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN),
                isTelevision = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
                    uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION,
            )
        }
    }
}

/**
 * PiP penceresinin içeriği: yalnızca video ve altyazı (kontroller, üst çubuk, paneller, bildirim kartları ve açık pencereler yok).
 * Oynatıcı ekranı ([PlayerScreen]) PiP süresince kompozisyondan çıkar; pencere büyütülünce kontroller açık olarak yeniden kurulur.
 */
@SuppressLint("InflateParams")
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PipPlayerView(controller: PlaybackController, subtitles: SubtitleController) {
    val container = rememberContainer()
    val subtitleStyle by container.settings.subtitleStyle.collectAsStateWithLifecycle(initialValue = SubtitleStyle())
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                val view = runCatching {
                    android.view.LayoutInflater.from(ctx).inflate(R.layout.view_player, null, false) as PlayerView
                }.getOrElse { PlayerView(ctx).apply { useController = false } }
                view.apply {
                    isFocusable = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    // Tam ekran görünümü bırakıldıktan sonra bağlanır (onun kapanışı altyazı/oynatıcı bağını sıfırlar).
                    post {
                        runCatching {
                            player = controller.player
                            controller.onSurfaceReady()
                            // Oynatıcı bu karede bağlandı: görünüm (büyük harf kancası dahil) yeniden uygulanır.
                            subtitleView?.let { SubtitleStyling.apply(it, subtitleStyle) }
                            subtitles.attach { cues -> runCatching { SubtitleStyling.show(subtitleView, SubtitleCues.toCues(cues)) } }
                        }.onFailure { Log.w("PlayPip", "PiP görünümü bağlanamadı: ${it.message}") }
                    }
                }
            },
            update = { view ->
                runCatching {
                    view.resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                    view.subtitleView?.let { SubtitleStyling.apply(it, subtitleStyle) }
                }
            },
            onRelease = { view ->
                runCatching {
                    subtitles.attach(null)
                    view.player = null
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
