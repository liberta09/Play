package com.kaan.play.data.player

import com.kaan.play.data.stream.PlayableStream
import com.kaan.play.data.stream.StreamLog

/**
 * Ses dili yüzünden otomatik kaynak değişiminin oynatma başına tek hakkı ve Türkçe olmadığı anlaşılan kaynaklar (1.4.5;
 * Android'siz, birim testli). Bir oynatmanın (tek içerik, tek oynatıcı) ömrü boyunca yaşar.
 *
 * - **Tek geçiş:** geç gelen dublaja geçiş ve "sesi Türkçe değil" geçişi aynı hakkı kullanır. Hak bitince çalan kaynakta kalınır.
 * - **Türkçe değil:** kaynak adresle değil kimlikle tanınır ([isSameSource]): aynı eklenti iki depodan kuruluysa ya da arama
 *   yenilenince adres (belirteç) değişir, ses aynı kalır.
 */
class AudioSwitchGuard {
    private val notTurkish = ArrayList<PlayableStream>()

    /** Oynatma başına tek hak kullanıldı mı? */
    var used = false
        private set

    /** Hakkı kullanır; zaten kullanılmışsa false döner ve geçiş yapılmamalıdır. */
    fun tryUse(): Boolean {
        if (used) return false
        used = true
        return true
    }

    fun markNotTurkish(stream: PlayableStream) {
        if (!isNotTurkish(stream)) notTurkish += stream
    }

    fun isNotTurkish(stream: PlayableStream): Boolean = notTurkish.any { isSameSource(it, stream) }

    companion object {
        /**
         * Aynı kaynak mı: adres aynı, ya da ikisi de dublaj etiketli ve eklenti adı, sunucu, çözünürlük ve etiket aynı.
         * Dublajsız kaynak yalnızca adresiyle eşleşir (dublaj etiketi olmayan kaynak "Türkçe değil" diye elenmez).
         */
        fun isSameSource(a: PlayableStream, b: PlayableStream): Boolean =
            a.url == b.url || (a.dubbed && b.dubbed && identity(a).let { it != null && it == identity(b) })

        /** Sunucusu bilinmeyen adreslerde (torrent) null: bunlar yalnızca adresle eşleşir. */
        private fun identity(s: PlayableStream): List<Any?>? {
            val host = StreamLog.hostOf(s.url).takeIf { it != "?" } ?: return null
            return listOf(
                TurkishAudioTrackRules.fold(s.source.addonName.trim()),
                host,
                s.resolution,
                s.label?.trim()?.let(TurkishAudioTrackRules::fold),
            )
        }
    }
}
