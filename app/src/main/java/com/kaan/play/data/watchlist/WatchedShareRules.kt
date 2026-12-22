package com.kaan.play.data.watchlist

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
