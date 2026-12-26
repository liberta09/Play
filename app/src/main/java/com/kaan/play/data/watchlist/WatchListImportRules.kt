package com.kaan.play.data.watchlist

import com.kaan.play.data.model.MediaType

/**
 * Watch List'in izlenecekler listesini Kütüphane'de gösterme (Kullanıcı kararı 2026-12-26). Sözleşme
 * `docs/watchlist-izlenenler.md` "Watch List → Play". Android'siz, birim testli: satır temizliği, sıra, görünürlük ve
 * sağlayıcının gerçekten Watch List olduğunun denetimi. Veri canlı okunur, Play'in veritabanına yazılmaz.
 */
object WatchListImportRules {

    const val AUTHORITY = "com.kaan.watchlist.list"
    const val PATH_ITEMS = "items"

    const val COL_TYPE = "type"
    const val COL_TMDB_ID = "tmdb_id"
    const val COL_TITLE = "title"
    const val COL_POSTER_PATH = "poster_path"
    const val COL_ADDED_AT = "added_at"
    val COLUMNS: List<String> = listOf(COL_TYPE, COL_TMDB_ID, COL_TITLE, COL_POSTER_PATH, COL_ADDED_AT)

    /** Kütüphane'de en çok bu kadar kart. */
    const val MAX_ITEMS = 50

    data class RawRow(val type: String?, val tmdbId: Long, val title: String?, val posterPath: String?, val addedAt: Long)

    data class Item(val type: MediaType, val tmdbId: Int, val title: String, val posterPath: String?, val addedAt: Long)

    /**
     * Geçerli satırlar: tür yalnızca `movie` / `tv` (büyük/küçük harf fark etmez), TMDB kimliği pozitif tam sayı, başlık
     * boş değil. Afiş yalnızca TMDB görsel yolu (`/…`). Aynı tür + kimlik tek kart (en yeni eklenen kalır); yeni önce.
     */
    fun items(rows: List<RawRow>): List<Item> =
        rows.asSequence()
            .mapNotNull { row ->
                val type = when (row.type?.trim()?.lowercase()) {
                    "movie" -> MediaType.Movie
                    "tv" -> MediaType.Tv
                    else -> return@mapNotNull null
                }
                val id = row.tmdbId.takeIf { it in 1..Int.MAX_VALUE }?.toInt() ?: return@mapNotNull null
                val title = row.title?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                Item(type, id, title.take(200), WatchedShareRules.tmdbPosterPath(row.posterPath), row.addedAt)
            }
            .sortedByDescending { it.addedAt }
            .distinctBy { it.type to it.tmdbId }
            .take(MAX_ITEMS)
            .toList()

    /**
     * Sıra yalnızca açık profil, Watch List için seçilen profilse görünür ("Kapalı" ya da başka profil açıksa görünmez).
     */
    fun visibleFor(activeProfileId: String?, watchListProfileId: String?): Boolean =
        !activeProfileId.isNullOrEmpty() && activeProfileId == watchListProfileId

    /**
     * Sağlayıcıyı sunan uygulama gerçekten Watch List mi: paket adı [WatchedShareRules.WATCHLIST_PACKAGE] ve tüm imza
     * sertifikaları [WatchedShareRules.WATCHLIST_CERT_SHA256]. Başka bir uygulama aynı adresi sahiplenmişse okunmaz.
     */
    fun isTrustedProvider(providerPackage: String?, signerDigests: (String) -> Collection<String>?): Boolean =
        providerPackage == WatchedShareRules.WATCHLIST_PACKAGE &&
            WatchedShareRules.isAuthorized(listOf(providerPackage), signerDigests)
}
