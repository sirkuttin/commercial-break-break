package com.commercialbreakbreak.app

import android.view.KeyEvent

/**
 * The remote's (and a controller's) media keys in a TV service's screen ([ServiceActivity.mediaKey];
 * unit-tested in MediaKeysTest). Each goes to the page exactly as pressed (through the service's key
 * map), so what it does is the service's own: CB² gives no media key a meaning of its own. Volume is
 * never touched: VOLUME_UP, VOLUME_DOWN and VOLUME_MUTE are not media keys here and go to the system.
 *
 * Every media key is offered to the page and then taken by the screen, so Android never sees one the
 * page ignored. Left to Android, it hands the key to the media session (our own, from [NowPlaying]),
 * which handed it back to the screen: an endless loop of key events.
 */
object MediaKeys {

    private val keys = setOf(
        KeyEvent.KEYCODE_HEADSETHOOK,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_STOP, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
        KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD, KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD,
        KeyEvent.KEYCODE_MEDIA_STEP_BACKWARD, KeyEvent.KEYCODE_MEDIA_STEP_FORWARD,
        KeyEvent.KEYCODE_MEDIA_RECORD, KeyEvent.KEYCODE_MEDIA_CLOSE, KeyEvent.KEYCODE_MEDIA_EJECT,
        KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK, KeyEvent.KEYCODE_MEDIA_TOP_MENU,
    )

    fun isMediaKey(keyCode: Int) = keyCode in keys

    /** The app's own player: -1 for the keys that wind back (Rewind, Skip backward), 1 for those that wind on, else 0. */
    fun seekDirection(keyCode: Int) = when (keyCode) {
        KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD -> -1
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD -> 1
        else -> 0
    }
}
