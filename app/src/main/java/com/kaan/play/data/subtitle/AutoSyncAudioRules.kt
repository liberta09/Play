package com.kaan.play.data.subtitle

import com.kaan.play.data.player.TurkishAudioTrackRules

/**
 * Otomatik eşitlemenin ses kapısı (Android'siz; birim testli). Kullanıcı kararı 2026-12-21: dublajlı seste otomatik eşitleme
 * yapılmaz. Gerçek veride dublajlı ses + başka içeriğin altyazısı yanlış uygulamaların yarısını veriyordu (dublajın konuşma
 * ritmi özgün altyazıyla uyuşmaz; ilinti rastlantısal tepeler verir).
 *
 * Kural: çalan kaynak dublajlı işaretliyse ([com.kaan.play.data.stream.PlayableStream.dubbed]) ya da seçili ses parçası
 * Türkçe ve içeriğin özgün dili (TMDB) biliniyor ve Türkçe değilse engellenir. Özgün dil bilinmiyorsa yalnızca kaynağın dublaj
 * işaretine bakılır. Türkçe yapımda (özgün dil `tr`) Türkçe ses eşitlenebilir.
 */
object AutoSyncAudioRules {

    /** Kararın nedeni (günlük için; adres/başlık içermez). */
    enum class Reason {
        /** Engel yok. */
        Allowed,

        /** Kaynak dublajlı işaretli. */
        DubbedSource,

        /** Seçili ses Türkçe, içeriğin özgün dili Türkçe değil. */
        TurkishAudioForeignOriginal,
    }

    /**
     * [streamDubbed]: çalan kaynağın dublaj işareti. [audioLanguage]/[audioLabel]: seçili ses parçası (yoksa null).
     * [originalLanguage]: TMDB özgün dili (`en`, `tr`…; bilinmiyorsa null).
     */
    fun check(streamDubbed: Boolean, audioLanguage: String?, audioLabel: String?, originalLanguage: String?): Reason {
        if (streamDubbed) return Reason.DubbedSource
        val original = SubtitleLanguages.normalize(originalLanguage) ?: return Reason.Allowed
        val turkishAudio = TurkishAudioTrackRules.isTurkishTrack(audioLanguage, audioLabel)
        return if (turkishAudio && original != "tr") Reason.TurkishAudioForeignOriginal else Reason.Allowed
    }

    fun blocked(reason: Reason): Boolean = reason != Reason.Allowed
}
