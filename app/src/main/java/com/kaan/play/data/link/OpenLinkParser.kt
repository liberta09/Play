package com.kaan.play.data.link

import com.kaan.play.data.model.MediaType

/**
 * `play://open` bağlantısının hedefi: bir içeriğin Detay sayfası. [season] ve [episode] yalnızca dizide ve ikisi birlikte
 * geçerliyse doludur. Bağlantı yalnızca Detay'ı açar: oynatmaz, indirmez, eklenti eklemez, veri değiştirmez.
 */
data class OpenLink(val type: MediaType, val tmdbId: Int, val season: Int? = null, val episode: Int? = null) {
    /** Günlük satırı: yalnızca tür ve TMDB kimliği (ör. "PlayLink open type=movie tmdb=603"). */
    fun logLine(): String = "PlayLink open type=${type.tmdbPath} tmdb=$tmdbId"
}

/**
 * `play://open?type=movie|tv&tmdb=<id>[&s=<sezon>&e=<bölüm>]` ayrıştırıcısı (Android'siz; birim testli).
 *
 * - `type` yalnızca `movie` ya da `tv` (büyük/küçük harf fark etmez); `tmdb` pozitif tam sayı. Biri eksik/geçersizse null.
 * - `s` ve `e` yalnızca `tv`'de ve ikisi de pozitif tam sayıysa kullanılır; aksi halde yok sayılır (bağlantı yine geçerli).
 * - Bilinmeyen parametreler yok sayılır. Aynı parametre birden çok kez verilmişse ilk değer geçerlidir.
 */
object OpenLinkParser {
    const val SCHEME = "play"
    const val HOST = "open"

    /** [params]: sorgu parametreleri (ad → değerler, geliş sırasıyla). */
    fun parse(scheme: String?, host: String?, params: Map<String, List<String>>): OpenLink? {
        if (!scheme.equals(SCHEME, ignoreCase = true) || !host.equals(HOST, ignoreCase = true)) return null
        fun first(name: String): String? = params[name]?.firstOrNull()?.trim()
        val type = when (first("type")?.lowercase()) {
            "movie" -> MediaType.Movie
            "tv" -> MediaType.Tv
            else -> return null
        }
        val tmdb = positive(first("tmdb")) ?: return null
        if (type != MediaType.Tv) return OpenLink(type, tmdb)
        val season = positive(first("s"))
        val episode = positive(first("e"))
        return if (season != null && episode != null) OpenLink(type, tmdb, season, episode) else OpenLink(type, tmdb)
    }

    /** Yalnızca rakamlardan oluşan, 1…Int.MAX_VALUE arası sayı; değilse null ("+5", "1e3", "07a" geçersiz). */
    private fun positive(value: String?): Int? {
        if (value.isNullOrEmpty() || value.length > 10 || !value.all { it in '0'..'9' }) return null
        return value.toLongOrNull()?.takeIf { it in 1..Int.MAX_VALUE }?.toInt()
    }

    /** Detay'da seçilecek sezon: istenen sezon dizide varsa o, yoksa null (Detay her zamanki gibi ilk sezonu seçer). */
    fun seasonToSelect(available: List<Int>, requested: Int?): Int? = requested?.takeIf { it in available }
}
