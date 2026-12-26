package com.kaan.play.data.watchlist

import com.kaan.play.data.db.FavoriteEntity
import com.kaan.play.data.db.WatchHistoryEntity
import com.kaan.play.data.library.WatchRules
import com.kaan.play.data.model.MediaType
import java.security.MessageDigest

/**
 * Watch List ile izlenenleri paylaşma (Kullanıcı kararı 2026-12-22). Sözleşme `docs/watchlist-izlenenler.md`.
 * Android'siz, birim testli: hangi kayıt verilir, hangi profil, kim okuyabilir.
 */
object WatchedShareRules {

    const val AUTHORITY = "com.kaan.play.watched"
    const val PATH_ITEMS = "items"

    const val COL_TYPE = "type"
    const val COL_TMDB_ID = "tmdb_id"
    const val COL_SEASON = "season"
    const val COL_EPISODE = "episode"
    const val COL_WATCHED_AT = "watched_at"
    val COLUMNS: List<String> = listOf(COL_TYPE, COL_TMDB_ID, COL_SEASON, COL_EPISODE, COL_WATCHED_AT)

    const val PATH_PROGRESS = "progress"
    const val COL_POSITION_MS = "position_ms"
    const val COL_DURATION_MS = "duration_ms"
    const val COL_UPDATED_AT = "updated_at"
    const val COL_TITLE = "title"
    const val COL_POSTER_PATH = "poster_path"
    val PROGRESS_COLUMNS: List<String> = listOf(
        COL_TYPE, COL_TMDB_ID, COL_SEASON, COL_EPISODE, COL_POSITION_MS, COL_DURATION_MS, COL_UPDATED_AT, COL_TITLE, COL_POSTER_PATH,
    )

    const val PATH_FAVORITES = "favorites"
    const val COL_ADDED_AT = "added_at"
    val FAVORITE_COLUMNS: List<String> = listOf(COL_TYPE, COL_TMDB_ID, COL_ADDED_AT, COL_TITLE, COL_POSTER_PATH)

    /** Okumasına izin verilen tek uygulama. */
    const val WATCHLIST_PACKAGE = "com.kaan.watchlist"

    /** Watch List imza sertifikasının SHA-256'sı (`apksigner verify --print-certs`, WatchList 1.1.22). */
    const val WATCHLIST_CERT_SHA256 = "977af77ae6049ae41b34a2571a9ac6e2436bffae2e053771e24508d081f814ce"

    /** Ayarda saklanan "Kapalı" değeri. Anahtar yoksa varsayılan (ilk profil) geçerlidir. */
    const val PROFILE_OFF = "__off__"

    data class WatchedItem(
        val type: String,
        val tmdbId: Int,
        val season: Int,
        val episode: Int,
        val watchedAt: Long,
    )

    /** Yalnızca izlendi sayılan (%90'ın üstü, [WatchRules.isWatched]) ve TMDB kimliği olan kayıtlar; yeni izlenen önce. */
    fun items(rows: List<WatchHistoryEntity>): List<WatchedItem> =
        rows.asSequence()
            .filter { it.tmdbId > 0 && WatchRules.isWatched(it.positionMs, it.durationMs) }
            .map { row ->
                val movie = row.type == MediaType.Movie
                WatchedItem(
                    type = if (movie) "movie" else "tv",
                    tmdbId = row.tmdbId,
                    season = if (movie) 0 else row.season,
                    episode = if (movie) 0 else row.episode,
                    watchedAt = row.lastWatchedAt,
                )
            }
            .sortedByDescending { it.watchedAt }
            .toList()

    data class ProgressItem(
        val type: String,
        val tmdbId: Int,
        val season: Int,
        val episode: Int,
        val positionMs: Long,
        val durationMs: Long,
        val updatedAt: Long,
        val title: String,
        val posterPath: String?,
    )

    data class FavoriteItem(
        val type: String,
        val tmdbId: Int,
        val addedAt: Long,
        val title: String,
        val posterPath: String?,
    )

    /**
     * Yarım kalanlar: her içeriğin (film ya da dizi; tür + TMDB kimliği) EN SON izlenen satırı alınır ve yalnızca o satır
     * [WatchRules.isResumable] ise (≥ 30 sn, süre biliniyor, %90'ı geçmemiş) verilir. Dizide son izlenen bölüm bitmişse
     * dizi gelmez (eski yarım bölüm öne çıkmaz). Play'in kendi "İzlemeye devam et" satırıyla aynı seçim. Yeni önce.
     */
    fun progress(rows: List<WatchHistoryEntity>): List<ProgressItem> =
        rows.asSequence()
            .filter { it.tmdbId > 0 }
            .groupBy { it.type to it.tmdbId }
            .values
            .mapNotNull { group -> group.maxWithOrNull(compareBy<WatchHistoryEntity>({ it.lastWatchedAt }, { it.id })) }
            .filter { WatchRules.isResumable(it.positionMs, it.durationMs) }
            .map { row ->
                val movie = row.type == MediaType.Movie
                ProgressItem(
                    type = if (movie) "movie" else "tv",
                    tmdbId = row.tmdbId,
                    season = if (movie) 0 else row.season,
                    episode = if (movie) 0 else row.episode,
                    positionMs = row.positionMs,
                    durationMs = row.durationMs,
                    updatedAt = row.lastWatchedAt,
                    title = row.title,
                    posterPath = tmdbPosterPath(row.posterPath),
                )
            }
            .sortedByDescending { it.updatedAt }

    /** Favoriler: yalnızca TMDB kimliği olanlar, tür + kimlik başına bir satır, yeni eklenen önce. */
    fun favorites(rows: List<FavoriteEntity>): List<FavoriteItem> =
        rows.asSequence()
            .filter { it.tmdbId > 0 }
            .sortedByDescending { it.addedAt }
            .distinctBy { it.type to it.tmdbId }
            .map { row ->
                FavoriteItem(
                    type = if (row.type == MediaType.Movie) "movie" else "tv",
                    tmdbId = row.tmdbId,
                    addedAt = row.addedAt,
                    title = row.title,
                    posterPath = tmdbPosterPath(row.posterPath),
                )
            }
            .toList()

    /** Yalnızca TMDB görsel yolu (`/abc.jpg`) verilir; eklenti afişi gibi tam adresler verilmez. */
    fun tmdbPosterPath(value: String?): String? =
        value?.trim()?.takeIf { it.startsWith("/") && !it.startsWith("//") && it.length > 1 }

    /**
     * Paylaşılan profil: ayar yoksa ilk (ana) profil (tek profil varsa o); "Kapalı" ya da artık olmayan bir profil
     * seçiliyse hiçbiri. O an açık olan profile bakılmaz.
     */
    fun effectiveProfile(stored: String?, profileIds: List<String>): String? = when (stored) {
        null -> profileIds.firstOrNull()
        PROFILE_OFF -> null
        in profileIds -> stored
        else -> null
    }

    /** Profil silinirken yeni ayar değeri: silinen profil paylaşılıyorduysa "Kapalı", değilse aynen. */
    fun storedAfterDelete(stored: String?, profileIdsBefore: List<String>, deletedId: String): String? =
        if (effectiveProfile(stored, profileIdsBefore) == deletedId) PROFILE_OFF else stored

    /** Senkron bir profil kimliğini başka kimliğe taşıdıysa seçim de taşınır. */
    fun remapStored(stored: String?, remappedIds: Map<String, String>): String? =
        stored?.let { remappedIds[it] } ?: stored

    /**
     * Çağıran okuyabilir mi: çağıranın UID'sine ait paketlerde [WATCHLIST_PACKAGE] olmalı ve o paketin TÜM imza
     * sertifikaları [WATCHLIST_CERT_SHA256] olmalı. İmza okunamazsa ([signerDigests] null/boş) reddedilir.
     */
    fun isAuthorized(callerPackages: Collection<String>, signerDigests: (String) -> Collection<String>?): Boolean {
        if (WATCHLIST_PACKAGE !in callerPackages) return false
        val digests = runCatching { signerDigests(WATCHLIST_PACKAGE) }.getOrNull()
        if (digests.isNullOrEmpty()) return false
        return digests.all { normalizeDigest(it) == WATCHLIST_CERT_SHA256 }
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun normalizeDigest(value: String): String = value.replace(":", "").trim().lowercase()
}
