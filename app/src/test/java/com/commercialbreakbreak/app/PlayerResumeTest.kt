package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Where the app's own player starts a title again: its saved place, or the service's own "keep
 * watching" time (Pluto's playability.json, Paramount+'s medTime) when that moved since.
 */
class PlayerResumeTest {

    /** Shield QA: the player was given Pluto's 5:41 and reached 8:50. */
    private val qa = PlayerResume.Saved(position = 530_000, duration = 5_040_000, pageStart = 341, savedAt = 1)

    @Test
    fun theSavedPlaceWinsWhenThePageOnlyDriftedForward() {
        // Pluto then said 5:48 (its page had played a few seconds): 8:50, not 5:48.
        assertEquals(530_000L, PlayerResume.startPosition(348, qa))
        // ... or 6:17: moved further, but still short of where the player got.
        assertEquals(530_000L, PlayerResume.startPosition(377, qa))
        // ... or just past it.
        assertEquals(530_000L, PlayerResume.startPosition(560, qa))
        assertEquals(530_000L, PlayerResume.startPosition(341, qa))
        assertEquals(530_000L, PlayerResume.startPosition(null, qa))
    }

    @Test
    fun thePageWinsWhenWatchedElsewherePastTheSavedPlace() {
        assertEquals(1_800_000L, PlayerResume.startPosition(1800, qa))
        assertTrue(PlayerResume.pageMoved(1800, qa))
        assertFalse(PlayerResume.pageMoved(348, qa))
    }

    @Test
    fun thePageWinsWhenWatchedAgainFromEarlier() {
        // Started over elsewhere and left at 1:40: the service's place is the newer one.
        assertEquals(100_000L, PlayerResume.startPosition(100, qa))
        // A drift backwards within the slack isn't a move.
        assertEquals(530_000L, PlayerResume.startPosition(300, qa))
    }

    @Test
    fun aPlaceSavedWithoutThePagesStart() {
        // A next episode the player went on to: only a page's place past the saved one wins.
        val next = PlayerResume.Saved(position = 600_000, duration = 1_300_000, pageStart = null, savedAt = 1)
        assertEquals(600_000L, PlayerResume.startPosition(0, next))
        assertEquals(600_000L, PlayerResume.startPosition(200, next))
        assertEquals(900_000L, PlayerResume.startPosition(900, next))
    }

    @Test
    fun paramountsResumePointFollowsTheSameRule() {
        // medTime (s) from the title's page; the player saved 20:00 after starting at 3:00.
        val saved = PlayerResume.Saved(position = 1_200_000, duration = 1_290_000 * 2, pageStart = 180, savedAt = 1)
        assertEquals(1_200_000L, PlayerResume.startPosition(180, saved))
        assertEquals(1_200_000L, PlayerResume.startPosition(185, saved))
        assertEquals(2_000_000L, PlayerResume.startPosition(2000, saved))
    }

    @Test
    fun nearTheEndStartsOver() {
        assertEquals(0L, PlayerResume.startPosition(341, qa.copy(position = 5_000_000)))
        assertEquals(0L, PlayerResume.startPosition(4_990, qa))
    }
}
