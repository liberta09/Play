package com.kaan.play.ui.components

import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.TextureView
import android.view.ViewTreeObserver
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.kaan.play.R
import kotlinx.coroutines.delay

private const val TAG = "PlaySplash"
private const val FADE_MS = 250
private const val TICK_MS = 100L

/** Videonun en/boy oranı ([R.raw.acilis], 720×1280); logo ortadaki kareyi doldurur, üstü ve altı siyahtır. */
private const val VIDEO_RATIO = 9f / 16f

/**
 * Açılış animasyonunun durumu; etkinlik kurar, çünkü tuşlar odak nerede olursa olsun burada karşılanır
 * (alttaki ekran bu sırada kurulup kendi odağını ister).
 *
 * @param debugFault yalnızca debug derlemede: "hata", "kare_yok" ya da "takil".
 */
@Stable
class SplashState(show: Boolean, val debugFault: String? = null) {
    var active by mutableStateOf(show)
        private set

    val startedAt: Long = SystemClock.elapsedRealtime()

    /** Kapanınca bir kez çağrılır. */
    var onFinished: (() -> Unit)? = null

    /** Atlatan tuş: bırakılana dek tekrarları ve bırakma olayı alttaki ekrana geçmez. */
    private var heldKey: Int? = null

    /** Dokunma kipinden çıkaran tuşun basışını sistem tüketti; yalnızca bırakması gelecek. */
    private var swallowNextUp = false

    /** Dokunma kipindeyken ilk gezinme/Tamam tuşunun basışı etkinliğe hiç ulaşmaz; kipten çıkış o basış sayılır. */
    fun onLeftTouchMode() {
        if (!active) return
        swallowNextUp = true
        finish("tuş (dokunma kipi)")
    }

    fun finish(reason: String) {
        if (!active) return
        active = false
        Log.i(TAG, "kapandı: $reason, ${SystemClock.elapsedRealtime() - startedAt} ms")
        onFinished?.invoke()
        onFinished = null
    }

    /** true: olay burada tüketildi. */
    fun onKey(event: KeyEvent): Boolean {
        val firstPress = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0
        if (swallowNextUp) {
            swallowNextUp = false
            if (event.action == KeyEvent.ACTION_UP) return true
        }
        if (event.keyCode == heldKey) {
            if (event.action == KeyEvent.ACTION_UP || firstPress) heldKey = null
            if (!firstPress) return true
        }
        if (!active) return false
        return when (SplashRules.keyAction(event.keyCode)) {
            SplashRules.KeyAction.Pass -> false
            SplashRules.KeyAction.Swallow -> true
            SplashRules.KeyAction.Skip -> {
                // Uygulamayı açan tuşun geç gelen bırakması ya da tekrarı atlatmaz.
                if (firstPress) {
                    heldKey = event.keyCode
                    finish("tuş")
                }
                true
            }
        }
    }
}

/**
 * Açılış animasyonu: siyah zeminde sessiz video, bitince ya da atlanınca solar. Altındaki ekran bu sırada zaten
 * kurulur. Ne zaman gösterileceği ve kendiliğinden kapanma [SplashRules]'tadır; ses odağı istenmez.
 */
@Composable
fun SplashOverlay(state: SplashState) {
    AnimatedVisibility(visible = state.active, enter = EnterTransition.None, exit = fadeOut(tween(FADE_MS))) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clipToBounds()
                .pointerInput(state) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false).consume()
                        state.finish("dokunma")
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            // Dikeyde genişliği doldurur; yatayda (TV) logo küçülmesin diye yalnızca siyah üst/alt kırpılır.
            val videoWidth = minOf(maxWidth, maxHeight * 0.8f)
            SplashVideo(state, Modifier.requiredSize(videoWidth, videoWidth / VIDEO_RATIO))
        }
    }
}

@Composable
private fun SplashVideo(state: SplashState, modifier: Modifier) {
    val context = LocalContext.current
    val player = remember {
        runCatching {
            ExoPlayer.Builder(context).build().apply {
                // Ses parçası hiç açılmaz; ses odağı istenmez (handleAudioFocus varsayılanı kapalı).
                volume = 0f
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                val resource = if (state.debugFault == "hata") 0 else R.raw.acilis
                setMediaItem(MediaItem.fromUri("android.resource://${context.packageName}/$resource"))
                playWhenReady = true
            }
        }.getOrNull()
    }
    if (player == null) {
        LaunchedEffect(Unit) { state.finish("oynatıcı kurulamadı") }
        return
    }

    var firstFrameAt by remember { mutableStateOf<Long?>(null) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                if (firstFrameAt != null) return
                firstFrameAt = SystemClock.elapsedRealtime()
                Log.i(TAG, "ilk kare: ${SystemClock.elapsedRealtime() - state.startedAt} ms")
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) state.finish("video bitti")
            }

            override fun onPlayerError(error: PlaybackException) = state.finish("oynatma hatası ${error.errorCodeName}")
        }
        player.addListener(listener)
        if (state.debugFault != "kare_yok") player.prepare()
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player) {
        var lastPosition = -1L
        var lastProgressAt = SystemClock.elapsedRealtime()
        while (state.active) {
            val now = SystemClock.elapsedRealtime()
            val position = player.currentPosition
            if (position != lastPosition) {
                lastPosition = position
                lastProgressAt = now
            }
            if (state.debugFault == "takil" && position > 1_000) player.pause()
            SplashRules.timeoutReason(now, state.startedAt, firstFrameAt, lastProgressAt)?.let(state::finish)
            delay(TICK_MS)
        }
    }
    val view = LocalView.current
    DisposableEffect(view) {
        val observer = view.viewTreeObserver
        val listener = ViewTreeObserver.OnTouchModeChangeListener { inTouch -> if (!inTouch) state.onLeftTouchMode() }
        observer.addOnTouchModeChangeListener(listener)
        onDispose { (if (observer.isAlive) observer else view.viewTreeObserver).removeOnTouchModeChangeListener(listener) }
    }
    // Video sürerken uygulamadan çıkılırsa dönüşte yeniden beklenmez.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { state.finish("arka plan") }

    AndroidView(
        factory = { TextureView(it).apply { isOpaque = false }.also(player::setVideoTextureView) },
        modifier = modifier,
    )
}
