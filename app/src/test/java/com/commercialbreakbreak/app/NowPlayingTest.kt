package com.commercialbreakbreak.app

import android.media.session.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What now-playing.js reports, and what the media session makes of it (see NowPlaying). */
class NowPlayingTest {

    @Test
    fun aYouTubeVideoHasEveryAction() {
        val report = NowPlaying.Report.parse(
            """{"state":"playing","position":12.5,"duration":300,"rate":1,"title":"A video","artist":"A channel",""" +
                """"artwork":"https://i.ytimg.com/vi/abc/hqdefault.jpg","next":true}""",
        )!!
        assertEquals("A video", report.title)
        assertEquals("A channel", report.artist)
        assertEquals(PlaybackState.STATE_PLAYING, report.playbackState)
        assertFalse(report.live)
        val actions = report.actions
        for (action in listOf(PlaybackState.ACTION_PLAY, PlaybackState.ACTION_PAUSE, PlaybackState.ACTION_PLAY_PAUSE,
            PlaybackState.ACTION_SEEK_TO, PlaybackState.ACTION_SKIP_TO_NEXT)) {
            assertTrue(actions and action != 0L)
        }
    }

    @Test
    fun aLiveChannelCantSeekOrSkip() {
        val report = NowPlaying.Report.parse(
            """{"state":"paused","position":-1,"duration":-1,"rate":1,"title":"News","artist":"Pluto TV","artwork":null,"next":false}""",
        )!!
        assertTrue(report.live)
        assertEquals(PlaybackState.STATE_PAUSED, report.playbackState)
        assertEquals(0L, report.actions and PlaybackState.ACTION_SEEK_TO)
        assertEquals(0L, report.actions and PlaybackState.ACTION_SKIP_TO_NEXT)
        assertTrue(report.actions and PlaybackState.ACTION_PLAY_PAUSE != 0L)
        assertNull(report.artwork)
    }

    @Test
    fun nothingPlayingIsInactive() {
        val report = NowPlaying.Report.parse("""{"state":"none"}""")!!
        assertFalse(report.active)
        assertEquals(PlaybackState.STATE_NONE, report.playbackState)
    }

    @Test
    fun onlySecurePicturesAndKnownStates() {
        val report = NowPlaying.Report.parse("""{"state":"buffering","duration":10,"artwork":"http://example.com/a.jpg"}""")!!
        assertEquals(PlaybackState.STATE_BUFFERING, report.playbackState)
        assertNull(report.artwork)
        assertNull(NowPlaying.Report.parse("""{"state":"stopped"}"""))
        assertNull(NowPlaying.Report.parse("not json"))
    }
}
