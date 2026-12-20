package com.kaan.play.ui.player

/**
 * Oynatma başladıktan sonra kaynak aramasının ne kadar açık kalacağı (1.4.2; Android'siz, birim testli).
 *
 * Bugünkü davranış: arama ilk kareden [GRACE_MS] sonra oynatmaya öncelik için kapanır. Yavaş eklentilerin (ör. sırası geç gelen
 * CloudStream eklentisi) dublajlı sonucu bu pencereye yetişmiyordu. Dublaj önceliği ve otomatik dublaj geçişi açıkken ve henüz
 * dublaj (ya da Türkçe ses) çalmıyorken arama ilk kareden [EXTENDED_MS]'e kadar açık kalır; yeni istek açılmaz, yalnızca süren
 * aramanın yanıtları beklenir. Dublaj çalmaya başlayınca ya da süre dolunca arama kapanır.
 */
object DiscoveryWindowRules {
    /** Bugünkü pencere: ilk kareden sonra arama bu kadar açık kalır. */
    const val GRACE_MS = 10_000L

    /** Dublaj beklenirken pencere: ilk kareden sonra en çok bu kadar. */
    const val EXTENDED_MS = 30_000L

    sealed interface Decision {
        /** Arama şimdi kapanır. */
        data object Stop : Decision

        /** Arama açık kalır; en geç [recheckInMs] sonra yeniden sorulur. */
        data class KeepOpen(val recheckInMs: Long) : Decision
    }

    /** İlk kareden sonra aramanın açık kalacağı toplam süre. */
    fun windowMs(preferDub: Boolean, autoDubSwitch: Boolean, dubPlaying: Boolean): Long =
        if (preferDub && autoDubSwitch && !dubPlaying) EXTENDED_MS else GRACE_MS

    /**
     * [sincePlaybackStartMs]: oturumda ilk karenin geldiği andan beri geçen süre. [dubPlaying]: çalan kaynak dublajlı ya da çalan ses
     * Türkçe. [autoDubSwitch]: otomatik dublaj geçişi bu oturumda mümkün (ayar açık, elle kaynak/ses seçilmedi).
     */
    fun decide(preferDub: Boolean, autoDubSwitch: Boolean, dubPlaying: Boolean, sincePlaybackStartMs: Long): Decision {
        val remaining = windowMs(preferDub, autoDubSwitch, dubPlaying) - sincePlaybackStartMs.coerceAtLeast(0L)
        return if (remaining <= 0L) Decision.Stop else Decision.KeepOpen(minOf(remaining, RECHECK_MS))
    }

    /** Dublaj çalmaya başlayınca kapanış gecikmesin diye en geç bu aralıkla yeniden bakılır. */
    const val RECHECK_MS = 1_000L
}
