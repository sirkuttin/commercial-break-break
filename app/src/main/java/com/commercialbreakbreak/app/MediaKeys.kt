package com.commercialbreakbreak.app

import android.view.KeyEvent

/**
 * What the remote's (and a controller's) media keys do in a TV service's screen, the same in every
 * service ([ServiceActivity] carries it out; unit-tested in MediaKeysTest). Volume is never touched:
 * VOLUME_UP, VOLUME_DOWN and VOLUME_MUTE are not media keys here and go to the system.
 *
 * Every media key is offered to the page and then taken by the screen, so Android never sees one the
 * page ignored. Left to Android, it hands the key to the media session (our own, from [NowPlaying]),
 * which handed it back to the screen: an endless loop of key events.
 *
 * - Play/pause: toggles, as the page does for its own key.
 * - Play and Pause: explicit. WebView sends both as the page's single play/pause key, which toggles, so
 *   the key is only sent when the video isn't in the state asked for (Play with a video playing, or
 *   Pause with one paused or none, does nothing).
 * - Rewind, Fast forward (and Skip backward, Skip forward): the page's own seek, where it has one
 *   (Prime Video's is 10 seconds; Pluto TV's and Paramount+'s through the S and F of their key maps).
 * - Next, Previous: the page's own next or previous video where it has one, else ignored.
 * - Stop: pauses the video and sends Back to the page, which leaves the player (the closest the
 *   services have to stopping); ignored while nothing plays.
 * - The others (frame steps, record, eject, ...): offered to the page, else ignored.
 */
object MediaKeys {

    /** What the screen does with a media key's press. */
    sealed interface Plan {
        /** Send the page this key (the service's key map applies; [keyCode] may differ from the key pressed). */
        data class Send(val keyCode: Int) : Plan

        /** Pause the video and send the page Back. */
        object Leave : Plan

        /** Do nothing with it. */
        object Drop : Plan
    }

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

    /** For a service without [Service.sharedTvRules]: the page gets every media key as it is, and nothing else happens. */
    fun pageOnly(keyCode: Int): Plan? = if (isMediaKey(keyCode)) Plan.Send(keyCode) else null

    /**
     * What to do with the media key [keyCode] pressed while the page's video is in [state] (a
     * [NowPlaying.Report] state; null before the page reported). Null if it isn't a media key.
     */
    fun plan(keyCode: Int, state: String?): Plan? {
        if (!isMediaKey(keyCode)) return null
        val playing = state == NowPlaying.Report.PLAYING || state == NowPlaying.Report.BUFFERING
        val active = state != null && state != NowPlaying.Report.NONE
        return when (keyCode) {
            KeyEvent.KEYCODE_HEADSETHOOK -> Plan.Send(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            KeyEvent.KEYCODE_MEDIA_PLAY -> if (playing) Plan.Drop else Plan.Send(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            KeyEvent.KEYCODE_MEDIA_PAUSE -> if (playing) Plan.Send(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) else Plan.Drop
            KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD -> Plan.Send(KeyEvent.KEYCODE_MEDIA_REWIND)
            KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD -> Plan.Send(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
            KeyEvent.KEYCODE_MEDIA_STOP -> if (active) Plan.Leave else Plan.Drop
            else -> Plan.Send(keyCode)
        }
    }
}
