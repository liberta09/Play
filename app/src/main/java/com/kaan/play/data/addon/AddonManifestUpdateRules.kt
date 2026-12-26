package com.kaan.play.data.addon

import com.kaan.play.data.net.PlayJson
import com.kaan.play.data.plugin.VersionCompare

/**
 * Adresle kurulan addon'ların (katalog, altyazı, akış) manifest güncellemesi (Android'siz; birim testli).
 *
 * Yeni manifest eskisinin yerine **ancak doğrulanırsa** konur:
 * - kurulumdaki ayrıştırıcıdan geçer (yalnızca katalog addon'u yine yalnızca katalog olarak okunur);
 * - aynı `id`'yi taşır (adresteki başka bir addon eskisinin yerine geçmez);
 * - eskisinin sunduğu yetenekleri (akış, altyazı, katalog) kaybetmez.
 * Doğrulanamayan manifest reddedilir; eski kayıt aynen kalır. Sürüm geriye gittiyse (eklentilerdeki kural gibi) güncellenmez,
 * değişmemiş sayılır.
 */
object AddonManifestUpdateRules {

    sealed interface Decision {
        /** Manifest değişmemiş. */
        data object Unchanged : Decision

        /** Doğrulandı ve farklı: [manifest] eskisinin yerine yazılır. */
        data class Update(val manifest: AddonManifest) : Decision

        /** Doğrulanamadı: eski manifest kalır. [reason] günlük için kısa etiket. */
        data class Rejected(val reason: String) : Decision
    }

    /** Kayıtlı manifest yalnızca katalog sunuyorsa (akış/altyazı kaynağı yok) yalnızca katalog olarak kurulmuştur. */
    fun isCatalogOnly(stored: AddonManifest): Boolean =
        stored.resources.none { it.name == AddonManifest.STREAM || it.name == AddonManifest.SUBTITLES }

    fun decide(stored: AddonManifest, raw: String): Decision {
        val fresh = try {
            if (isCatalogOnly(stored)) AddonManifestParser.parseCatalogOnly(raw) else AddonManifestParser.parse(raw)
        } catch (e: AddonException) {
            return Decision.Rejected("parse:${e.kind}")
        }
        if (fresh.id != stored.id) return Decision.Rejected("id")
        if (stored.providesStreams && !fresh.providesStreams) return Decision.Rejected("lost-streams")
        if (stored.providesSubtitles && !fresh.providesSubtitles) return Decision.Rejected("lost-subtitles")
        if (stored.providesCatalogs && !fresh.providesCatalogs) return Decision.Rejected("lost-catalogs")
        if (VersionCompare.compare(stored.version ?: "0", fresh.version ?: "0") < 0) return Decision.Unchanged
        return if (encode(fresh) == encode(stored)) Decision.Unchanged else Decision.Update(fresh)
    }

    fun encode(manifest: AddonManifest): String = PlayJson.encodeToString(AddonManifest.serializer(), manifest)
}
