package com.kaan.play.data.plugin

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Açılışta eklentileri kendiliğinden günceller (Nuvio depoları, CloudStream depoları, adresle kurulan addon'lar).
 * Denetim ve uygulama elle güncellemeyle aynı motordur ([PluginUpdateEngine]); kural [PluginAutoUpdateRules].
 *
 * Oynatma sürerken başlamaz, her öğeden önce oynatmanın bitmesini bekler. Hata sessizdir: eski sürüm çalışmaya devam eder.
 * CloudStream kodu değişse de yeniden başlatma penceresi gösterilmez; yeni kod sonraki açılışta yüklenir.
 */
class PluginAutoUpdater(
    private val enabled: suspend () -> Boolean,
    private val lastSuccess: suspend () -> Long,
    private val saveSuccess: suspend (Long) -> Unit,
    private val lastAttempt: suspend () -> Long,
    private val saveAttempt: suspend (Long) -> Unit,
    private val targets: suspend () -> List<UpdateTarget>,
    private val isPlaying: () -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idlePollMs: Long = 30_000,
) {

    sealed interface Result {
        data object Disabled : Result
        data object NotDue : Result
        /** Denetim ya da uygulama başarısız (sessiz); son başarı değişmedi, sonra yeniden denenir. */
        data class Failed(val updated: Int) : Result
        data class Done(val updated: Int, val codeReplaced: Boolean) : Result
    }

    /** Vakti geldiyse denetler ve bulunanları kurar. Hiçbir hata dışarı sızmaz (iptal hariç). */
    suspend fun runIfDue(): Result {
        try {
            val now = clock()
            if (!enabled()) return Result.Disabled
            if (!PluginAutoUpdateRules.shouldRun(true, now, lastSuccess(), lastAttempt())) return Result.NotDue
            awaitIdle()
            saveAttempt(clock())
            val list = targets()
            val check = PluginUpdateEngine.checkAll(list) { awaitIdle() }
            // Denetim sürerken anahtar kapatıldıysa hiçbir şey kurulmaz.
            if (check.found.isNotEmpty() && !enabled()) return Result.Disabled
            val applied = if (check.found.isEmpty()) UpdateApplyResult(0, 0, false)
            else PluginUpdateEngine.applyAll(check.found) { awaitIdle() }
            val ok = PluginAutoUpdateRules.isSuccessful(list.size, check.checked)
            log("otomatik: öğe=${list.size} denetlenen=${check.checked} denetlenemeyen=${check.failed.size} " +
                "güncellenen=${applied.updated} atlanan=${applied.skipped} başarılı=$ok")
            if (!ok) return Result.Failed(applied.updated)
            saveSuccess(clock())
            return Result.Done(applied.updated, applied.codeReplaced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("otomatik: hata neden=${e.javaClass.simpleName}")
            return Result.Failed(0)
        }
    }

    /** Oynatıcı açıkken bekler. */
    suspend fun awaitIdle() {
        while (isPlaying()) delay(idlePollMs)
    }

    private fun log(message: String) {
        Log.i(PluginUpdateEngine.TAG, message)
    }
}
