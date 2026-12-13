package com.kaan.play.ui.detail

import com.kaan.play.ui.detail.DetailReturnFocusRules.Target
import org.junit.Assert.assertEquals
import org.junit.Test

class DetailReturnFocusRulesTest {
    private val numbers = listOf(1, 2, 3, 4)

    @Test fun series_playedEpisodeInSelectedSeason_focusesItsRow() {
        assertEquals(Target.Episode(2), DetailReturnFocusRules.target(true, 1, 3, 1, numbers))
    }

    @Test fun series_nullSeasonsMeanSeasonOne() {
        assertEquals(Target.Episode(0), DetailReturnFocusRules.target(true, null, 1, null, numbers))
    }

    @Test fun series_otherSeasonSelected_fallsBackToPrimary() {
        assertEquals(Target.Primary, DetailReturnFocusRules.target(true, 1, 3, 2, numbers))
    }

    @Test fun series_episodeNotInList_fallsBackToPrimary() {
        assertEquals(Target.Primary, DetailReturnFocusRules.target(true, 1, 9, 1, numbers))
    }

    @Test fun series_noEpisode_primary() {
        assertEquals(Target.Primary, DetailReturnFocusRules.target(true, 1, null, 1, numbers))
    }

    @Test fun movie_alwaysPrimary() {
        assertEquals(Target.Primary, DetailReturnFocusRules.target(false, null, null, null, emptyList()))
        assertEquals(Target.Primary, DetailReturnFocusRules.target(false, 1, 3, 1, numbers))
    }

    @Test fun lazyIndex_episodesAreLastItems() {
        assertEquals(10, DetailReturnFocusRules.lazyIndex(totalItems = 14, episodeCount = 4, position = 0))
        assertEquals(13, DetailReturnFocusRules.lazyIndex(totalItems = 14, episodeCount = 4, position = 3))
    }

    @Test fun lazyIndex_clamps() {
        assertEquals(0, DetailReturnFocusRules.lazyIndex(totalItems = 0, episodeCount = 4, position = 1))
        assertEquals(2, DetailReturnFocusRules.lazyIndex(totalItems = 3, episodeCount = 1, position = 5))
    }
}
