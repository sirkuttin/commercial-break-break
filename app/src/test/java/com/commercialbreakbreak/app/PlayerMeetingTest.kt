package com.commercialbreakbreak.app

import com.commercialbreakbreak.app.NativePlayer.Meeting
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * One CB² stream at a time: what a service's screen coming to the front, or playback starting in a
 * service's page, does to the app's own player (NativePlayer.meeting).
 */
class PlayerMeetingTest {

    private fun meeting(
        other: String,
        playback: Boolean = false,
        ended: Boolean = false,
        open: Boolean = true,
        released: Boolean = false,
        outOfSight: Boolean = true,
    ) = NativePlayer.meeting("paramount", other, playback, ended, open, released, outOfSight)

    @Test
    fun anotherServicesScreenClosesTheSmallWindow() {
        // Paramount+ in picture-in-picture, Pluto TV CB² opened: the window doesn't stay over it.
        assertEquals(Meeting.CLOSE, meeting("pluto"))
        // Any service screen, not only those with a player of their own.
        assertEquals(Meeting.CLOSE, meeting("youtube"))
        assertEquals(Meeting.CLOSE, meeting("bluesky"))
    }

    @Test
    fun anotherServicesPlaybackClosesAPlayerOutOfSight() {
        assertEquals(Meeting.CLOSE, meeting("youtube", playback = true))
    }

    @Test
    fun aPlayerOnTheScreenIsLeftAlone() {
        assertEquals(Meeting.NOTHING, meeting("pluto", outOfSight = false))
        assertEquals(Meeting.NOTHING, meeting("youtube", playback = true, outOfSight = false))
    }

    @Test
    fun itsOwnServiceBringsItBack() {
        assertEquals(Meeting.BRING_BACK, meeting("paramount"))
        // Also when it isn't out of sight (it lets the page go if it can't come back).
        assertEquals(Meeting.BRING_BACK, meeting("paramount", outOfSight = false))
    }

    @Test
    fun itsOwnPagePlayingClosesItOnlyOnceLetGo() {
        // The page that handed the title over and waits for it: nothing.
        assertEquals(Meeting.NOTHING, meeting("paramount", playback = true))
        // Let go while the player went on (it couldn't come back): the page's own playback wins.
        assertEquals(Meeting.CLOSE, meeting("paramount", playback = true, released = true))
    }

    @Test
    fun anEndedPlayerTellsOnlyItsOwnPage() {
        assertEquals(Meeting.DELIVER, meeting("paramount", ended = true, open = false))
        assertEquals(Meeting.NOTHING, meeting("pluto", ended = true, open = false))
        assertEquals(Meeting.NOTHING, meeting("paramount", playback = true, ended = true, open = false))
    }

    @Test
    fun aClosedPlayerHasNothingToClose() {
        assertEquals(Meeting.NOTHING, meeting("pluto", open = false))
        assertEquals(Meeting.NOTHING, meeting("pluto", playback = true, open = false))
    }
}
