package com.kaan.play.data.player

import com.kaan.play.data.subtitle.SubtitleLanguages

/** Otomatik ses parçası kararı: seçilecek parça ve günlüğe yazılacak kısa neden. */
data class AudioChoice(val index: Int, val reason: String)

/**
 * Ses dili sırası (Kullanıcı kararı 2026-11-23; Android'den bağımsız, birim testli).
 *
 * "Türkçe dublajı öncele" açıkken: Türkçe → İngilizce → dosyanın varsayılanı; kapalıyken: İngilizce → dosyanın varsayılanı.
 * Yalnızca desteklenen (çalınabilen) parçalar adaydır. Türkçe [TurkishAudioTrackRules.isTurkishTrack] ile, İngilizce
 * [SubtitleLanguages.normalize] == "en" ile (en, eng, English) tanınır. Hiçbir parçada dil bilgisi yoksa karar verilmez
 * (öğrenilmiş parça akışı [AudioTrackLearning] devreye girer). Kullanıcının elle seçimi bu kuralın dışındadır (çağıran bakar).
 *
 * 1.4.2 (dublaj ilkesi): dil etiketi olmayan parça "Türkçe değil" sayılmaz. Dublaj önceliği açıkken etiketsiz bir parça
 * çalıyorsa (ya da dosyanın varsayılanıysa) yalnızca etiketli bir Türkçe parça ona üstün gelir; etiketsiz parçadan
 * İngilizceye otomatik geçilmez. İngilizceye ancak çalan parça açıkça başka bir dilde (ör. "hi", "ja") etiketliyse geçilir.
 */
object AudioLanguagePolicy {

    const val REASON_TURKISH = "turkce-etiketli"
    const val REASON_ENGLISH = "ingilizce-baska-dil-etiketli"
    const val REASON_DUB_UNLABELED = "dublajli-kaynak-etiketsiz"
    const val REASON_UNLABELED_FIRST = "etiketsiz-olasi-turkce"

    /**
     * Oynatıcının ilk parça seçimi için tercih edilen diller (öncelik sırasıyla). Dublaj önceliği açıkken İngilizce listede
     * yoktur: aksi halde oynatıcı etiketsiz (çoğu zaman Türkçe dublaj olan) varsayılan parça yerine en baştan "eng" parçayı seçer.
     * İngilizceye geçiş gerekiyorsa ([choose]) parça listesi gelir gelmez, oynatma başlamadan yapılır.
     */
    fun preferredLanguages(preferDub: Boolean): List<String> = if (preferDub) listOf("tr") else listOf("en")

    /**
     * Seçilmesi gereken parçanın [AudioTrackInfo.index] değeri; zaten seçiliyse, uygun dilde parça yoksa ya da dil bilgisi
     * hiç yoksa null (dokunma: dosyanın varsayılanı kalır). Ayrıntı: [chooseWithReason].
     */
    fun choose(tracks: List<AudioTrackInfo>, preferDub: Boolean, streamDubbed: Boolean = false): Int? =
        chooseWithReason(tracks, preferDub, streamDubbed)?.index

    /**
     * [choose]'un gerekçeli hâli. Dublaj önceliği açıkken sıra:
     * 1. Etiketli Türkçe parça varsa o.
     * 2. Seçili parça etiketsizse dokunulmaz (Türkçe dublaj olabilir; etiket yokluğu kanıt değildir).
     * 3. Seçili parça İngilizceyse dokunulmaz.
     * 4. Seçili parça başka bir dilde etiketliyse (ya da hiçbiri seçili değilse): kaynak dublajlıysa etiketsiz parça (yoksa
     *    dokunulmaz); değilse hiçbir parça seçili değilken etiketsiz parça, aksi halde İngilizce; o da yoksa dokunulmaz.
     */
    fun chooseWithReason(
        tracks: List<AudioTrackInfo>,
        preferDub: Boolean,
        streamDubbed: Boolean = false,
        userChose: Boolean = false,
    ): AudioChoice? {
        if (userChose) return null // Kullanıcının elle seçtiği sese otomatik kural dokunmaz.
        val supported = tracks.filter { it.isSupported && it.index >= 0 }
        if (supported.isEmpty()) return null
        if (!preferDub) {
            if (!AudioTrackRules.hasAnyLanguageInfo(supported)) return null
            val english = supported.firstOrNull(::isEnglish) ?: return null
            return if (english.isSelected) null else AudioChoice(english.index, REASON_ENGLISH)
        }
        val turkish = supported.firstOrNull { TurkishAudioTrackRules.isTurkishTrack(it.language, it.label) }
        if (turkish != null) return if (turkish.isSelected) null else AudioChoice(turkish.index, REASON_TURKISH)
        if (!AudioTrackRules.hasAnyLanguageInfo(supported)) return null
        val selected = supported.firstOrNull { it.isSelected }
        if (selected != null && hasNoLanguage(selected)) return null
        if (selected != null && isEnglish(selected)) {
            // Dublajlı işaretli kaynakta İngilizce çalıyor ama etiketsiz parça var: Türkçe ses odur.
            val unlabeled = if (streamDubbed) supported.firstOrNull(::hasNoLanguage) else null
            return unlabeled?.let { AudioChoice(it.index, REASON_DUB_UNLABELED) }
        }
        val unlabeled = supported.firstOrNull(::hasNoLanguage)
        if (streamDubbed) {
            // Dublajlı kaynakta İngilizceye geçilmez: etiketsiz parça (Türkçe olabilir) yoksa dokunulmaz.
            return unlabeled?.let { AudioChoice(it.index, REASON_DUB_UNLABELED) }
        }
        if (unlabeled != null && selected == null) return AudioChoice(unlabeled.index, REASON_UNLABELED_FIRST)
        val english = supported.firstOrNull(::isEnglish) ?: return null
        return AudioChoice(english.index, REASON_ENGLISH)
    }

    /**
     * Dublaj önceliği açıkken etiketli Türkçe parça yoksa ve çalan parça etiketsizse onun dizini: çağıran bu parçayı sabitler
     * (oynatıcı, parça listesi sonradan değişince kendi tercihiyle başka bir dile geçmesin). Aksi halde null.
     */
    fun pinIndex(tracks: List<AudioTrackInfo>, preferDub: Boolean, userChose: Boolean = false): Int? {
        if (!preferDub || userChose) return null
        val supported = tracks.filter { it.isSupported && it.index >= 0 }
        if (supported.any { TurkishAudioTrackRules.isTurkishTrack(it.language, it.label) }) return null
        val selected = supported.firstOrNull { it.isSelected } ?: return null
        return if (hasNoLanguage(selected)) selected.index else null
    }

    /** Dil bilgisi yok: null, boş ya da "und". */
    fun hasNoLanguage(track: AudioTrackInfo): Boolean =
        track.language.isNullOrBlank() || track.language.trim().equals("und", ignoreCase = true)

    fun isEnglish(track: AudioTrackInfo): Boolean = SubtitleLanguages.normalize(track.language) == "en"
}
