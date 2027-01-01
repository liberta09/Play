package com.kaan.play.ui.components

import android.view.KeyEvent

/**
 * Açılış animasyonunun kuralları (birim testli; Android'den yalnızca derlemede gömülen tuş sabitleri kullanılır):
 * ne zaman gösterilir, ne zaman kendiliğinden kapanır, hangi tuş ne yapar.
 */
object SplashRules {
    const val ACTION_MAIN = "android.intent.action.MAIN"
    private val LAUNCHER_CATEGORIES = setOf(
        "android.intent.category.LAUNCHER",
        "android.intent.category.LEANBACK_LAUNCHER",
    )

    /** Uygulamanın kendini yeniden başlatması simge açılışıyla aynı niyeti kullanır; bu ek onu ayırır. */
    const val EXTRA_NO_SPLASH = "play_no_splash"

    /** Açılıştan itibaren ilk kare için tanınan süre. */
    const val FIRST_FRAME_TIMEOUT_MS = 4_000L

    /** İlk kareden sonra konum bu kadar ilerlemezse video takılmış sayılır. */
    const val STALL_MS = 1_000L

    /** Çözücü bitişi hiç bildirmezse son sınır (video 3,8 sn). */
    const val MAX_PLAY_MS = 6_000L

    /** Yalnızca simgeden soğuk açılış: bağlantı, bildirim, son uygulamalar ve yeniden oluşturma girmez. */
    fun shouldShow(
        action: String?,
        categories: Set<String>?,
        hasData: Boolean,
        optedOut: Boolean,
        fromRecents: Boolean,
        restored: Boolean,
        firstInProcess: Boolean,
        /** Ayarlar > "Açılış animasyonu" (yalnızca diğer koşullar tutarsa okunur). */
        enabled: () -> Boolean,
    ): Boolean = firstInProcess && !restored && !fromRecents && !optedOut && !hasData &&
        action == ACTION_MAIN && categories.orEmpty().any { it in LAUNCHER_CATEGORIES } && enabled()

    /** Kendiliğinden kapanma nedeni; sürüyorsa null. Süreler aynı saatten, [firstFrameAt] ilk kare gelmediyse null. */
    fun timeoutReason(now: Long, startedAt: Long, firstFrameAt: Long?, lastProgressAt: Long): String? = when {
        firstFrameAt == null -> if (now - startedAt >= FIRST_FRAME_TIMEOUT_MS) "ilk kare gelmedi" else null
        now - firstFrameAt >= MAX_PLAY_MS -> "süre sınırı"
        now - maxOf(lastProgressAt, firstFrameAt) >= STALL_MS -> "takıldı"
        else -> null
    }

    enum class KeyAction { Skip, Swallow, Pass }

    /** Tamam ve Geri atlar; gezinme tuşları alttaki ekrana sızmaz; ses gibi diğer tuşlar sisteme gider. */
    fun keyAction(keyCode: Int): KeyAction = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A,
        KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> KeyAction.Skip
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_MENU -> KeyAction.Swallow
        else -> KeyAction.Pass
    }
}
