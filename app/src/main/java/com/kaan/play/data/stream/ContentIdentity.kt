package com.kaan.play.data.stream

import com.kaan.play.data.model.MediaType
import java.security.MessageDigest
import java.util.Locale

/**
 * Oynatıcıdaki içeriğin kimliği (altyazı hafızası ve "içerik değişti mi" kararı için tek yer).
 *
 * - TMDB kimliği olan içerik: `movie:603`, `tv:1396` (eski anahtarlarla birebir aynı; kayıtlı veriler geçerli kalır).
 * - TMDB kimliği olmayan içerik (eklentinin kendi içeriği, canlı kanal): tür + eklenti + içerik adresi/IMDb/addon kimliği/başlık
 *   özetinden `movie:p:<16 hane>`. Eskiden bunların hepsi `movie:0` anahtarını paylaşıyordu; bir içerikte seçilen altyazı dili
 *   başka bir içeriğe taşınıyordu.
 */
object ContentIdentity {

    /** Film/dizi düzeyinde anahtar (dizide bütün bölümler için ortak). */
    fun title(request: StreamRequest): String {
        val type = if (request.type == MediaType.Tv) "tv" else "movie"
        if (request.tmdbId > 0) return "$type:${request.tmdbId}"
        val addonId = request.addonContentId?.trim()?.takeIf { it.isNotEmpty() }?.let {
            if (request.type == MediaType.Tv) it.replace(EPISODE_SUFFIX, "") else it
        }
        val ref = request.contentUrl?.trim()?.takeIf { it.isNotEmpty() }
            ?: request.imdbId?.trim()?.takeIf { it.isNotEmpty() }
            ?: addonId
            ?: request.title?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return "$type:p:" + hash("${request.pluginId.orEmpty()}|${request.addonType.orEmpty()}|$ref")
    }

    /** Bölüm düzeyinde anahtar: film `movie:603`, bölüm `tv:1396:1:3`. */
    fun item(request: StreamRequest): String =
        if (request.type == MediaType.Tv) "${title(request)}:${request.season ?: 0}:${request.episode ?: 0}" else title(request)

    /** Yeni oturum başka bir içerik (film, bölüm, kanal) mi? */
    fun isDifferent(current: StreamRequest, next: StreamRequest): Boolean = item(current) != item(next)

    private val EPISODE_SUFFIX = Regex(":\\d+:\\d+$")

    private fun hash(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
}
