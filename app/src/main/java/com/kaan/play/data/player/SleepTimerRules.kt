package com.kaan.play.data.player

import kotlin.math.ceil

/** Uyku zamanlayıcısı seçenekleri (oturumluk; kalıcı değil). [EndOfItem]: dizide "Bölüm sonunda", filmde "Film sonunda". */
enum class SleepTimerOption(val minutes: Int) {
    Off(0),
    Minutes15(15),
    Minutes30(30),
    Minutes60(60),
    EndOfItem(0),
}

/**
 * Uyku zamanlayıcısının Android'den bağımsız kuralları.
 *
 * - Süreli seçeneklerde geri sayım **yalnızca oynarken** işler (duraklatınca durur); duvar saatiyle ölçülür.
 * - "Bölüm/Film sonunda" seçeneğinde kalan süre videonun kalan süresidir; bitişi oynatıcının bitiş olayı belirler.
 * - Son [FADE_MS] içinde ses doğrusal olarak kısılır ([volumeFactor]); süre dolunca oynatma duraklatılır.
 */
object SleepTimerRules {
    /** Bitişten önce sesin yumuşakça kısıldığı süre. */
    const val FADE_MS = 10_000L

    /** Tek bir tick'te sayılacak en uzun süre: uygulama arka plandan dönünce sayaç bir anda tükenmesin. */
    const val MAX_TICK_MS = 2_000L

    /** Kısmanın indiği en düşük ses (tam sessizlik yerine çok kısık; duraklatma zaten anında gelir). */
    const val MIN_VOLUME = 0f

    data class State(
        val option: SleepTimerOption = SleepTimerOption.Off,
        /** Süreli seçenekte kalan oynatma süresi (ms); diğerlerinde null. */
        val remainingMs: Long? = null,
    ) {
        val active: Boolean get() = option != SleepTimerOption.Off
    }

    /** Seçenek başlatılır. [overrideMs] (yalnızca debug testi) süreli seçeneğin süresini değiştirir. */
    fun start(option: SleepTimerOption, overrideMs: Long? = null): State = when (option) {
        SleepTimerOption.Off -> State()
        SleepTimerOption.EndOfItem -> State(option, null)
        else -> State(option, (overrideMs ?: (option.minutes * 60_000L)).coerceAtLeast(0L))
    }

    /** Debug testi için doğrudan süre (sn) ile süreli zamanlayıcı. */
    fun startSeconds(seconds: Int): State =
        State(SleepTimerOption.Minutes15, seconds.coerceAtLeast(0) * 1_000L)

    /** [elapsedMs] kadar zaman geçti; yalnızca [playing] iken süreli sayaç azalır. */
    fun tick(state: State, elapsedMs: Long, playing: Boolean): State {
        val remaining = state.remainingMs ?: return state
        if (!playing || elapsedMs <= 0) return state
        val step = elapsedMs.coerceAtMost(MAX_TICK_MS)
        return state.copy(remainingMs = (remaining - step).coerceAtLeast(0L))
    }

    /**
     * Bitişe kalan süre (ms). Süreli seçenekte sayaç; "sonunda" seçeneğinde videonun kalan süresi (süre bilinmiyorsa null);
     * kapalıyken null.
     */
    fun remainingMs(state: State, positionMs: Long, durationMs: Long): Long? = when (state.option) {
        SleepTimerOption.Off -> null
        SleepTimerOption.EndOfItem -> if (durationMs > 0) (durationMs - positionMs).coerceAtLeast(0L) else null
        else -> state.remainingMs
    }

    /** Süreli sayaç doldu mu ("sonunda" seçeneğinin bitişini oynatıcının bitiş olayı verir). */
    fun isExpired(state: State): Boolean = state.remainingMs != null && state.remainingMs <= 0L

    /** Ses çarpanı: son [FADE_MS] içinde 1'den [MIN_VOLUME]'a doğrusal iner; diğer her durumda 1. */
    fun volumeFactor(remainingMs: Long?): Float {
        if (remainingMs == null || remainingMs >= FADE_MS) return 1f
        val f = remainingMs.coerceAtLeast(0L).toFloat() / FADE_MS
        return (MIN_VOLUME + (1f - MIN_VOLUME) * f).coerceIn(0f, 1f)
    }

    /** Rozette gösterilen dakika (yukarı yuvarlanır, en az 1). Kalan süre bilinmiyorsa null. */
    fun badgeMinutes(remainingMs: Long?): Int? {
        if (remainingMs == null) return null
        return ceil(remainingMs.coerceAtLeast(0L) / 60_000.0).toInt().coerceAtLeast(1)
    }

    /** "Sonunda" seçeneği seçiliyken otomatik sonraki bölüm bu oturumda çalışmaz. */
    fun blocksAutoNext(state: State): Boolean = state.option == SleepTimerOption.EndOfItem

    /** Canlı yayında bitiş olmadığından "sonunda" seçeneği sunulmaz. */
    fun options(isLive: Boolean): List<SleepTimerOption> =
        if (isLive) SleepTimerOption.entries.filter { it != SleepTimerOption.EndOfItem } else SleepTimerOption.entries
}
