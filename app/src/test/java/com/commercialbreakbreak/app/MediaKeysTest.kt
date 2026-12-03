package com.commercialbreakbreak.app

import android.view.KeyEvent
import com.commercialbreakbreak.app.MediaKeys.Plan
import com.commercialbreakbreak.app.NowPlaying.Report
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The media keys of a TV service's screen: all taken, volume never, Play and Pause explicit. */
class MediaKeysTest {

    private val toggle = Plan.Send(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)

    @Test
    fun everyMediaKeyHasAPlanSoAndroidNeverSeesOne() {
        for (code in listOf(
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_MEDIA_STOP, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD, KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD,
            KeyEvent.KEYCODE_MEDIA_STEP_FORWARD, KeyEvent.KEYCODE_MEDIA_STEP_BACKWARD,
            KeyEvent.KEYCODE_MEDIA_RECORD, KeyEvent.KEYCODE_MEDIA_CLOSE, KeyEvent.KEYCODE_MEDIA_EJECT,
            KeyEvent.KEYCODE_HEADSETHOOK,
        )) {
            assertTrue("$code", MediaKeys.isMediaKey(code))
            for (state in listOf(null, Report.NONE, Report.PLAYING, Report.BUFFERING, Report.PAUSED)) {
                assertTrue("$code in $state", MediaKeys.plan(code, state) != null)
            }
        }
    }

    @Test
    fun volumeAndOtherKeysAreNotMediaKeys() {
        for (code in listOf(
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_MENU,
        )) {
            assertFalse("$code", MediaKeys.isMediaKey(code))
            assertNull("$code", MediaKeys.plan(code, Report.PLAYING))
        }
    }

    @Test
    fun playPauseTogglesInAnyState() {
        for (state in listOf(null, Report.PLAYING, Report.PAUSED)) {
            assertEquals(toggle, MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, state))
        }
    }

    @Test
    fun playOnlyPlaysAndPauseOnlyPauses() {
        assertEquals(Plan.Drop, MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_PLAY, Report.PLAYING))
        assertEquals(Plan.Drop, MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_PLAY, Report.BUFFERING))
        assertEquals(toggle, MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_PLAY, Report.PAUSED))
        assertEquals(toggle, MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_PLAY, null))

        assertEquals(toggle, MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_PAUSE, Report.PLAYING))
        assertEquals(toggle, MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_PAUSE, Report.BUFFERING))
        assertEquals(Plan.Drop, MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_PAUSE, Report.PAUSED))
        assertEquals(Plan.Drop, MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_PAUSE, Report.NONE))
        assertEquals(Plan.Drop, MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_PAUSE, null))
    }

    @Test
    fun seekAndEpisodeKeysGoToThePage() {
        assertEquals(Plan.Send(KeyEvent.KEYCODE_MEDIA_REWIND), MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_REWIND, Report.PLAYING))
        assertEquals(Plan.Send(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD), MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, Report.PAUSED))
        assertEquals(Plan.Send(KeyEvent.KEYCODE_MEDIA_REWIND), MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD, Report.PLAYING))
        assertEquals(Plan.Send(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD), MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD, Report.PLAYING))
        assertEquals(Plan.Send(KeyEvent.KEYCODE_MEDIA_NEXT), MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_NEXT, Report.PLAYING))
        assertEquals(Plan.Send(KeyEvent.KEYCODE_MEDIA_PREVIOUS), MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_PREVIOUS, null))
        assertEquals(Plan.Send(KeyEvent.KEYCODE_MEDIA_STEP_FORWARD), MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_STEP_FORWARD, Report.PLAYING))
    }

    @Test
    fun stopLeavesThePlayerOnlyWhileSomethingPlays() {
        for (state in listOf(Report.PLAYING, Report.BUFFERING, Report.PAUSED)) {
            assertEquals(Plan.Leave, MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_STOP, state))
        }
        assertEquals(Plan.Drop, MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_STOP, Report.NONE))
        assertEquals(Plan.Drop, MediaKeys.plan(KeyEvent.KEYCODE_MEDIA_STOP, null))
    }

    @Test
    fun theHeadsetButtonToggles() {
        assertEquals(toggle, MediaKeys.plan(KeyEvent.KEYCODE_HEADSETHOOK, Report.PLAYING))
    }
    @Test
    fun aServiceWithoutTheSharedRulesGetsEveryMediaKeyAsItIs() {
        for (code in listOf(
            KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP,
            KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD, KeyEvent.KEYCODE_HEADSETHOOK,
        )) {
            assertEquals("$code", Plan.Send(code), MediaKeys.pageOnly(code))
        }
        assertNull(MediaKeys.pageOnly(KeyEvent.KEYCODE_VOLUME_UP))
        assertNull(MediaKeys.pageOnly(KeyEvent.KEYCODE_DPAD_LEFT))
    }

    @Test
    fun onlyYouTubeKeepsItsOwnRules() {
        assertFalse(Service.byId("youtube")!!.sharedTvRules)
        for (id in listOf("tubi", "pluto", "paramount", "primevideo")) assertTrue(id, Service.byId(id)!!.sharedTvRules)
        assertFalse("seek-keys.js" in Service.byId("youtube")!!.pageAssets)
    }

    @Test
    fun theAppsOwnPlayerWindsWithRewindAndFastForwardAndTheirSkipKeys() {
        assertEquals(-1, MediaKeys.seekDirection(KeyEvent.KEYCODE_MEDIA_REWIND))
        assertEquals(-1, MediaKeys.seekDirection(KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD))
        assertEquals(1, MediaKeys.seekDirection(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD))
        assertEquals(1, MediaKeys.seekDirection(KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD))
        for (code in listOf(KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_VOLUME_UP)) {
            assertEquals("$code", 0, MediaKeys.seekDirection(code))
        }
    }
}