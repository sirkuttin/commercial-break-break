package com.commercialbreakbreak.app

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The media keys of a TV service's screen: all taken, volume never. */
class MediaKeysTest {

    @Test
    fun everyMediaKeyIsOneSoAndroidNeverSeesOne() {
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
        }
    }

    @Test
    fun volumeAndOtherKeysAreNotMediaKeys() {
        for (code in listOf(
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_MENU,
        )) {
            assertFalse("$code", MediaKeys.isMediaKey(code))
        }
    }

    @Test
    fun onlyYouTubeKeepsItsScreenAndErrorPageHandling() {
        assertFalse(Service.byId("youtube")!!.sharedTvRules)
        for (id in listOf("tubi", "pluto", "paramount", "primevideo")) assertTrue(id, Service.byId(id)!!.sharedTvRules)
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