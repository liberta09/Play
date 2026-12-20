package com.kaan.play.data.player

/**
 * Türkçe dublajın otomatik kurallarla bozulmaması için ortak kurallar (1.4.2; Android'den bağımsız, birim testli).
 *
 * İlke: kullanıcı sesi elle değiştirmediyse çalan Türkçe dublaj yalnızca etiket eksik olduğu için hiçbir otomatik kuralla
 * başka dile çevrilmez; etiket yokluğu "Türkçe değil" kanıtı değildir. Otomatik ses/kaynak değişimi yalnızca açık kanıtla olur:
 * çalan parça açıkça başka dilde etiketli ve çalınabilir Türkçe etiketli parça var, ya da kaynak gerçekten bozuk (hata,
 * çalınamaz ses). Dublaj önceliği açıkken her otomatik geçiş dublajlı kaynağı dublajsızın önüne koyar.
 */
object DubAudioRules {

    /**
     * Sesin Türkçe olmadığına açık kanıt var mı: desteklenen en az bir parça var, hiçbiri Türkçe değil ve hepsinin dili
     * etiketli. Tek bir etiketsiz parça bile varsa kanıt yoktur (o parça Türkçe dublaj olabilir).
     */
    fun hasNonTurkishEvidence(tracks: List<AudioTrackInfo>): Boolean {
        val supported = tracks.filter { it.isSupported }
        if (supported.isEmpty()) return false
        if (supported.any { TurkishAudioTrackRules.isTurkishTrack(it.language, it.label) }) return false
        return supported.none(AudioLanguagePolicy::hasNoLanguage)
    }

    /** Dublaj önceliği açıkken dublajlıları öne alır; her grubun kendi sırası korunur (kararlı). Kapalıyken liste aynen döner. */
    fun <T> dubFirst(items: List<T>, preferDub: Boolean, isDubbed: (T) -> Boolean): List<T> {
        if (!preferDub) return items
        val (dubbed, others) = items.partition(isDubbed)
        return dubbed + others
    }

    /**
     * Dublajsız kaynak çalarken otomatik dublaj geçişine/önerisine aday mı? Daha önce denenmiş ([attempted]) kaynak aday
     * değildir; ancak yalnızca ses etiketi doğrulanamadığı için bırakılmış ([labelOnly]) ve gerçek bir hata vermemiş
     * ([hardFailed]) dublajlı kaynak aday kalır.
     */
    fun isDubSuggestionCandidate(
        url: String,
        dubbed: Boolean,
        tooHeavy: Boolean,
        blacklisted: Boolean,
        playingUrl: String?,
        attempted: Set<String>,
        labelOnly: Set<String>,
        hardFailed: Set<String>,
    ): Boolean {
        if (!dubbed || tooHeavy || blacklisted || url == playingUrl) return false
        if (url in hardFailed) return false
        return url !in attempted || url in labelOnly
    }

    /** Günlük için parça özeti: "dil/etiket" (bilinmeyen dil "und", etiket yoksa "-"). Adres içermez. */
    fun describeTrack(track: AudioTrackInfo?): String {
        if (track == null) return "yok"
        val lang = track.language?.trim()?.takeIf { it.isNotEmpty() } ?: "und"
        val label = track.label?.trim()?.takeIf { it.isNotEmpty() }?.replace(Regex("""\s+"""), " ")?.take(40) ?: "-"
        return "$lang/$label"
    }

    /** Günlük için kaynak özeti: "dublajlı|altyazılı/eklenti adı" (adres yok). */
    fun describeSource(dubbed: Boolean?, addonName: String?): String {
        if (dubbed == null) return "yok"
        val kind = if (dubbed) "dublajlı" else "altyazılı"
        val name = addonName?.trim()?.takeIf { it.isNotEmpty() }?.take(40) ?: "-"
        return "$kind/$name"
    }

    /** Tek satırlık karar günlüğü: "ses kararı: neden=..., eski=..., yeni=...". */
    fun decisionLine(reason: String, old: String, new: String): String = "ses kararı: neden=$reason, eski=$old, yeni=$new"
}
