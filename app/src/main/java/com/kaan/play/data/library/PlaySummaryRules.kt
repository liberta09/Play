package com.kaan.play.data.library

import com.kaan.play.data.db.WatchHistoryEntity
import com.kaan.play.data.model.MediaType
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId

/** En çok vakit ayrılan ya da en çok bölümü izlenen içerik (afiş + ad). */
data class SummaryTitle(
    val key: String,
    val type: MediaType,
    val title: String,
    val posterPath: String?,
    val watchMs: Long,
    val episodes: Int,
)

/** Bir yılın Play Özeti; yalnızca yerel izleme geçmişinden hesaplanır. */
data class PlaySummary(
    val year: Int,
    val totalWatchMs: Long,
    val moviesFinished: Int,
    val seriesCount: Int,
    val episodeCount: Int,
    val topSeries: SummaryTitle?,
    val topTitles: List<SummaryTitle>,
    /** 1..12; yıl içinde en çok izleme süresinin düştüğü ay. */
    val topMonth: Int,
) {
    /** Toplam saat (en yakın tama yuvarlanır; özet yalnızca ≥ 1 saatte gösterildiği için en az 1). */
    val totalHours: Int get() = ((totalWatchMs + HALF_HOUR_MS) / HOUR_MS).toInt()

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val HALF_HOUR_MS = 1_800_000L
    }
}

sealed interface PlaySummaryResult {
    val year: Int

    /** Hiç kayıt yok ya da toplam süre 1 saatten az: istatistik gösterilmez. */
    data class Empty(override val year: Int) : PlaySummaryResult

    data class Ready(val summary: PlaySummary) : PlaySummaryResult {
        override val year: Int get() = summary.year
    }
}

/**
 * Play Özeti kuralları (Android'siz, birim testli). Kaynak yalnızca etkin kullanıcı + profilin `watch_history` satırlarıdır;
 * tabloda içerik başına tek satır olduğu ve tür/tekrar izleme tutulmadığı için özet bunları içermez.
 */
object PlaySummaryRules {

    const val MIN_TOTAL_MS = 3_600_000L
    const val TOP_TITLES = 3

    /** Ocak ayında önceki yılın özeti gösterilir; diğer aylarda bu yılınki. */
    fun summaryYear(nowMs: Long, zone: ZoneId): Int {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return if (today.month == Month.JANUARY) today.year - 1 else today.year
    }

    const val NAME_MAX_CHARS = 16

    /**
     * Özet başlığındaki profil adı: kırpılır, boşsa null; [NAME_MAX_CHARS] karakterden uzunsa kısaltılıp "…" eklenir
     * (başlıkta yıl ve "Play Özeti" görünür kalsın). Emoji gibi çok birimli karakterler bölünmez.
     */
    fun displayName(name: String?): String? {
        val trimmed = name?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val count = trimmed.codePointCount(0, trimmed.length)
        if (count <= NAME_MAX_CHARS) return trimmed
        val end = trimmed.offsetByCodePoints(0, NAME_MAX_CHARS - 1)
        return trimmed.substring(0, end).trimEnd() + "\u2026"
    }

    /** Canlı TV/kanal satırı: süresi yok ya da TMDB'siz, bölümsüz "dizi" (canlı istek biçimi). Sayılmaz. */
    fun isLive(row: WatchHistoryEntity): Boolean =
        row.durationMs <= 0 || (row.tmdbId <= 0 && row.type == MediaType.Tv && row.season <= 0 && row.episode <= 0)

    /** Yaklaşık izleme süresi: izlendiyse tüm süre, değilse kalınan konum. */
    fun watchMs(row: WatchHistoryEntity): Long {
        if (row.durationMs <= 0) return 0
        return if (WatchRules.isWatched(row.positionMs, row.durationMs)) row.durationMs
        else row.positionMs.coerceIn(0, row.durationMs)
    }

    /** İçerik anahtarı: TMDB kimliği varsa tür + kimlik, yoksa (eklentinin kendi içeriği) eklenti + adres/başlık. */
    fun contentKey(row: WatchHistoryEntity): String =
        if (row.tmdbId > 0) "${row.type.name}:${row.tmdbId}"
        else "${row.type.name}:p:${row.pluginId.orEmpty()}:${row.contentUrl ?: row.dataUrl ?: row.title}"

    fun compute(rows: List<WatchHistoryEntity>, year: Int, zone: ZoneId): PlaySummaryResult {
        val start = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val inYear = rows.filter { it.lastWatchedAt in start until end && !isLive(it) }
        val total = inYear.sumOf(::watchMs)
        if (inYear.isEmpty() || total < MIN_TOTAL_MS) return PlaySummaryResult.Empty(year)

        val movies = inYear.count { it.type == MediaType.Movie && WatchRules.isWatched(it.positionMs, it.durationMs) }
        val episodes = inYear.filter { it.type == MediaType.Tv }
        val titles = inYear.groupBy(::contentKey).map { (key, group) -> titleOf(key, group) }

        val topSeries = titles.filter { it.type == MediaType.Tv }
            .sortedWith(compareByDescending<SummaryTitle> { it.episodes }.then(stableOrder))
            .firstOrNull()
        val topTitles = titles.sortedWith(stableOrder).take(TOP_TITLES)

        val byMonth = inYear.groupBy { Instant.ofEpochMilli(it.lastWatchedAt).atZone(zone).monthValue }
            .mapValues { (_, list) -> list.sumOf(::watchMs) }
        // Eşitlikte önceki ay.
        val topMonth = byMonth.entries.sortedWith(compareByDescending<Map.Entry<Int, Long>> { it.value }.thenBy { it.key }).first().key

        return PlaySummaryResult.Ready(
            PlaySummary(
                year = year,
                totalWatchMs = total,
                moviesFinished = movies,
                seriesCount = episodes.map(::contentKey).distinct().size,
                episodeCount = episodes.size,
                topSeries = topSeries,
                topTitles = topTitles,
                topMonth = topMonth,
            ),
        )
    }

    /** Kararlı sıra: süre (çok önce) → ad (A–Z, büyük/küçük harf duyarsız) → anahtar. */
    private val stableOrder: Comparator<SummaryTitle> =
        compareByDescending<SummaryTitle> { it.watchMs }
            .thenBy { it.title.lowercase() }
            .thenBy { it.key }

    private fun titleOf(key: String, group: List<WatchHistoryEntity>): SummaryTitle {
        // Ad ve afiş en son izlenen satırdan (afişi yoksa afişli en son satırdan).
        val latestFirst = group.sortedWith(compareByDescending<WatchHistoryEntity> { it.lastWatchedAt }.thenByDescending { it.id })
        val latest = latestFirst.first()
        return SummaryTitle(
            key = key,
            type = latest.type,
            title = latest.title,
            posterPath = latestFirst.firstNotNullOfOrNull { it.posterPath?.takeIf(String::isNotBlank) },
            watchMs = group.sumOf(::watchMs),
            episodes = if (latest.type == MediaType.Tv) group.size else 0,
        )
    }
}
