package com.kaan.play.data.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Otomatik eşitleme zamanlaması (Android'siz, birim testli). */
object AutoSyncRules {
    /** Art arda gelen tetiklemeler bu sürede birleşir; oynatma konumu da bu arada veritabanına yazılmış olur. */
    const val DEBOUNCE_MS = 2_500L

    /** Arka plana geçerken süreç dondurulabilir: kısa beklenir. */
    const val BACKGROUND_DEBOUNCE_MS = 700L
    const val MIN_INTERVAL_MS = 60_000L
    private val RETRY_MS = longArrayOf(60_000L, 120_000L, 300_000L, 900_000L)

    /** Bir önceki başlangıçtan bu yana en az bir dakika geçsin; saat geri alındıysa beklenmez. */
    fun waitMs(now: Long, lastStart: Long): Long =
        if (lastStart <= 0L || lastStart > now) 0L else (lastStart + MIN_INTERVAL_MS - now).coerceAtLeast(0L)

    fun retryMs(failures: Int): Long = RETRY_MS[(failures - 1).coerceIn(0, RETRY_MS.lastIndex)]
}

/**
 * Otomatik hesap eşitlemesi: tetiklemeleri birleştirir, en çok dakikada bir çalıştırır. Her şey arka plandadır; hata
 * gösterilmez, artan aralıklarla yeniden denenir. İnternet yoksa vazgeçilir, bağlantı gelince ([onNetworkAvailable]) sürer.
 */
class CloudAutoSync(
    private val scope: CoroutineScope,
    private val signedIn: () -> Boolean,
    private val online: () -> Boolean,
    /** Elle ya da otomatik son eşitlemenin başladığı an (yeniden başlatmada da korunur). */
    private val lastStart: () -> Long,
    private val now: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
    private val onSynced: () -> Unit = {},
    private val sync: suspend () -> Result<Unit>,
) {
    enum class Reason { Foreground, Background, Playback, Sources, Account, Network }

    private val signals = Channel<Reason>(Channel.CONFLATED)

    @Volatile
    private var waitingForNetwork = false

    init {
        scope.launch { for (reason in signals) handle(reason) }
    }

    fun request(reason: Reason) {
        if (signedIn()) signals.trySend(reason)
    }

    fun onNetworkAvailable() {
        if (waitingForNetwork) request(Reason.Network)
    }

    private suspend fun handle(first: Reason) {
        var reason = first
        var failures = 0
        while (true) {
            delay(if (reason == Reason.Background) AutoSyncRules.BACKGROUND_DEBOUNCE_MS else AutoSyncRules.DEBOUNCE_MS)
            while (true) {
                val wait = AutoSyncRules.waitMs(now(), lastStart())
                if (wait == 0L) break
                delay(wait)
            }
            // Beklerken gelenler bu çalışmaya dahildir.
            signals.tryReceive().getOrNull()?.let { reason = it }
            if (!signedIn()) return
            waitingForNetwork = !online()
            if (waitingForNetwork) {
                log("otomatik eşitleme: neden=$reason internet yok, bağlantı bekleniyor")
                return
            }
            val result = sync()
            log("otomatik eşitleme: neden=$reason sonuç=${result.exceptionOrNull()?.javaClass?.simpleName ?: "tamam"}")
            if (result.isSuccess) {
                onSynced()
                return
            }
            failures++
            withTimeoutOrNull(AutoSyncRules.retryMs(failures)) { signals.receive() }?.let { reason = it }
        }
    }
}
