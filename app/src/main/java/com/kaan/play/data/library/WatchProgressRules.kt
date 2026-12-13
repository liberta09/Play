package com.kaan.play.data.library

import com.kaan.play.data.db.WatchHistoryEntity
import kotlin.math.roundToInt

/** Bir film/bölümün izleme durumu (Detay'daki bölüm satırları, film Oynat'ın altı, oynatıcıdaki Bölümler paneli). */
sealed interface WatchProgress {
    /** Çubuğun dolu oranı (0..1). */
    val fraction: Float

    /** [WatchRules.isWatched]: çubuk tam dolu, "Tamamlandı". */
    data object Completed : WatchProgress {
        override val fraction: Float = 1f
    }

    /** Kayıt eşiğin üstünde ama izlenmedi: çubuk [percent] kadar dolu, "%45". [remainingMs] süreden kalan. */
    data class Partial(val percent: Int, val remainingMs: Long) : WatchProgress {
        override val fraction: Float get() = percent / 100f
    }

    /** Kayıt yok ya da eşiğin altında: çubuk boş, "İzlenmedi". */
    data object NotWatched : WatchProgress {
        override val fraction: Float = 0f
    }
}

/** İzleme ilerlemesi kuralları (Android'den bağımsız; yalnızca yerel `watch_history`, ağ yok). */
object WatchProgressRules {

    fun of(positionMs: Long, durationMs: Long): WatchProgress = when {
        WatchRules.isWatched(positionMs, durationMs) -> WatchProgress.Completed
        WatchRules.shouldRecord(positionMs, durationMs) -> WatchProgress.Partial(
            percent = (positionMs * 100.0 / durationMs).roundToInt().coerceIn(1, 99),
            remainingMs = (durationMs - positionMs).coerceAtLeast(0L),
        )
        else -> WatchProgress.NotWatched
    }

    fun of(entry: WatchHistoryEntity?): WatchProgress =
        entry?.let { of(it.positionMs, it.durationMs) } ?: WatchProgress.NotWatched

    /** Filmin kaydı (sezon/bölüm 0); [rows] tek içeriğe ait satırlardır. */
    fun movie(rows: List<WatchHistoryEntity>): WatchProgress =
        of(rows.firstOrNull { it.season <= 0 && it.episode <= 0 } ?: rows.firstOrNull())

    /** Bir sezonun bölüm numarası → durum; kaydı olmayan bölüm haritada yoktur (= [WatchProgress.NotWatched]). */
    fun season(rows: List<WatchHistoryEntity>, season: Int): Map<Int, WatchProgress> =
        rows.filter { it.season == season && it.episode > 0 }
            .groupBy { it.episode }
            .mapValues { (_, list) -> of(list.maxBy { it.lastWatchedAt }) }

    fun episode(rows: List<WatchHistoryEntity>, season: Int, episode: Int): WatchProgress =
        season(rows, season)[episode] ?: WatchProgress.NotWatched

    /** Film: yalnızca kayıt varken gösterilir (Tamamlandı ya da Yarım); izlenmediyse hiçbir şey çizilmez. */
    fun showForMovie(progress: WatchProgress): Boolean = progress != WatchProgress.NotWatched

    /** Kalan dakika (yukarı yuvarlanır, en az 1). */
    fun remainingMinutes(remainingMs: Long): Int =
        ((remainingMs.coerceAtLeast(0L) + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
}
