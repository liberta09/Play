package com.kaan.play.ui.detail

/**
 * Oynatıcıdan Detay'a dönünce kumanda odağının nereye gideceği (Android'siz, birim testli).
 *
 * Dizide: oynatılan bölümün satırı (o sezon listede ise); yoksa ya da filmde ana düğme (Oynat).
 * İlk açılıştaki odak davranışı bu kuralın dışındadır.
 */
internal object DetailReturnFocusRules {

    sealed interface Target {
        /** Oynat düğmesi (film; ya da dizide oynatılan bölüm görünür listede değilse). */
        data object Primary : Target

        /** Bölüm listesinde [position]. satır (0'dan). */
        data class Episode(val position: Int) : Target
    }

    fun target(
        isSeries: Boolean,
        playedSeason: Int?,
        playedEpisode: Int?,
        selectedSeason: Int?,
        episodeNumbers: List<Int>,
    ): Target {
        if (!isSeries || playedEpisode == null) return Target.Primary
        if ((playedSeason ?: 1) != (selectedSeason ?: 1)) return Target.Primary
        val position = episodeNumbers.indexOf(playedEpisode)
        return if (position >= 0) Target.Episode(position) else Target.Primary
    }

    /**
     * Bölümler listenin son öğeleridir (bölüm bölümü en sonda); satırın tembel liste sırası.
     * Liste boşsa ya da sayılar tutarsızsa 0'a sıkıştırılır.
     */
    fun lazyIndex(totalItems: Int, episodeCount: Int, position: Int): Int =
        (totalItems - episodeCount + position).coerceIn(0, (totalItems - 1).coerceAtLeast(0))
}
