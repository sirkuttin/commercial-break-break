package com.commercialbreakbreak.app

import com.commercialbreakbreak.app.ServicePip.Meeting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Picture-in-picture for a TV service's page: when Home takes it into the small window, its shape, and one video at a time. */
class ServicePipTest {

    private val playing = NowPlaying.Report(
        state = NowPlaying.Report.PLAYING, position = 12.0, duration = 600.0, title = "A video", artist = "A channel",
        video = true, width = 1920, height = 1080,
    )

    private fun enter(
        report: NowPlaying.Report? = playing,
        tv: Boolean = true,
        supported: Boolean = true,
        settingOn: Boolean = true,
        playerHasIt: Boolean = false,
        finishing: Boolean = false,
    ) = ServicePip.shouldEnter(tv, supported, settingOn, report, playerHasIt, finishing)

    @Test
    fun homeWithAPlayingVideoGoesIntoTheSmallWindow() {
        assertTrue(enter())
        // Starting (buffering) counts as playing; a live channel too.
        assertTrue(enter(playing.copy(state = NowPlaying.Report.BUFFERING)))
        assertTrue(enter(playing.copy(position = -1.0, duration = -1.0)))
    }

    @Test
    fun otherwiseHomeLeavesWithoutAWindow() {
        // A paused video, nothing playing, sound alone, nothing reported yet.
        assertFalse(enter(playing.copy(state = NowPlaying.Report.PAUSED)))
        assertFalse(enter(NowPlaying.Report(NowPlaying.Report.NONE)))
        assertFalse(enter(playing.copy(video = false)))
        assertFalse(enter(null))
        // The setting off, a box without picture-in-picture, a phone (background play is theirs).
        assertFalse(enter(settingOn = false))
        assertFalse(enter(supported = false))
        assertFalse(enter(tv = false))
        // The app's own player has the title (its own window is the one), or the screen is closing.
        assertFalse(enter(playerHasIt = true))
        assertFalse(enter(finishing = true))
    }

    private fun whyNot(
        report: NowPlaying.Report? = playing,
        tv: Boolean = true,
        supported: Boolean = true,
        settingOn: Boolean = true,
        playerHasIt: Boolean = false,
        finishing: Boolean = false,
    ) = ServicePip.whyNot(tv, supported, settingOn, report, playerHasIt, finishing)

    @Test
    fun everyHomeWithoutAWindowSaysWhy() {
        // The log line every Home gets: no reason when it goes into the small window.
        assertEquals(null, whyNot())
        assertEquals(null, whyNot(playing.copy(state = NowPlaying.Report.BUFFERING)))
        assertEquals("the video is paused", whyNot(playing.copy(state = NowPlaying.Report.PAUSED)))
        assertEquals("no video", whyNot(playing.copy(video = false)))
        assertEquals("no video", whyNot(null))
        assertEquals("turned off in Settings", whyNot(settingOn = false))
        assertEquals("this device has no picture-in-picture", whyNot(supported = false))
        assertEquals("the app's player has the title", whyNot(playerHasIt = true))
        assertEquals("closing", whyNot(finishing = true))
        assertEquals("not a TV", whyNot(tv = false))
    }

    @Test
    fun theWindowHasTheVideosShape() {
        assertEquals(1920 to 1080, ServicePip.ratio(1920, 1080))
        assertEquals(1920 to 816, ServicePip.ratio(1920, 816)) // a film at 2.35:1
        assertEquals(720 to 480, ServicePip.ratio(720, 480))
    }

    @Test
    fun aShapeAndroidRefusesIsKeptWithinItsLimits() {
        assertEquals(239 to 100, ServicePip.ratio(2560, 1000)) // 2.56:1
        assertEquals(100 to 239, ServicePip.ratio(1000, 2560))
        assertEquals(1000 to 500, ServicePip.ratio(1000, 500))
        // Not known yet: 16:9.
        assertEquals(16 to 9, ServicePip.ratio(0, 0))
        assertEquals(16 to 9, ServicePip.ratio(1920, 0))
    }

    @Test
    fun oneVideoAtATime() {
        // YouTube in the small window: another service's screen or page, or the app's player, closes it.
        assertEquals(Meeting.CLOSE, ServicePip.meeting("youtube", "pluto"))
        assertEquals(Meeting.CLOSE, ServicePip.meeting("youtube", "paramount"))
        assertEquals(Meeting.CLOSE, ServicePip.meeting("youtube", null))
        // Its own screen coming to the front is the window coming back full screen; its own page
        // playing is the window itself.
        assertEquals(Meeting.NOTHING, ServicePip.meeting("youtube", "youtube"))
        // No window: nothing to close.
        assertEquals(Meeting.NOTHING, ServicePip.meeting(null, "pluto"))
        assertEquals(Meeting.NOTHING, ServicePip.meeting(null, null))
    }

    @Test
    fun theWindowThatClosesIsTheOneOpen() {
        var closed = ""
        val youtube = { closed += "youtube " }
        val tubi = { closed += "tubi " }
        ServicePip.opened("youtube", youtube)
        // The same service's screen in front: nothing.
        ServicePip.pageShown("youtube")
        assertEquals("", closed)
        ServicePip.pageShown("pluto")
        assertEquals("youtube ", closed)
        // Closed once: nothing left to close.
        ServicePip.playbackStarted("paramount")
        assertEquals("youtube ", closed)
        // A window gone back to full screen isn't closed later; another screen's closing doesn't take a newer window's place.
        ServicePip.opened("tubi", tubi)
        ServicePip.closed(youtube)
        ServicePip.playerShown("pluto")
        assertEquals("youtube tubi ", closed)
        ServicePip.opened("tubi", tubi)
        ServicePip.closed(tubi)
        ServicePip.pageShown("pluto")
        assertEquals("youtube tubi ", closed)
    }

    @Test
    fun theSettingIsOnTvsForEveryServiceThatPlaysVideo() {
        val mod = Mods.byId(ServicePip.MOD)!!
        for (service in listOf("tubi", "youtube", "pluto", "paramount", "primevideo")) {
            assertTrue(service, mod.appliesTo(service, tv = true))
            assertFalse(service, mod.appliesTo(service, tv = false))
        }
        assertFalse(mod.appliesTo(ControllerSettings.SCREEN, tv = true))
        assertTrue(mod.default(tv = true))
        assertEquals("Picture-in-picture when you press Home", mod.title)
        assertEquals(Mods.Apply.NOW, mod.apply)
    }
}
