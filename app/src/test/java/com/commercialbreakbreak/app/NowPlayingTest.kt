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

    private val short = NowPlaying.Report(
        state = NowPlaying.Report.PLAYING, position = 12.0, duration = 60.0, title = "Earthquakes", artist = "NPR",
        artwork = "https://i.ytimg.com/vi/abc/hqdefault.jpg", next = true,
    )
    private val none = NowPlaying.Report(NowPlaying.Report.NONE)

    @Test
    fun theScreenOutOfSightPausesWhatPlayedInsteadOfEndingIt() {
        val hold = NowPlaying.Hold()
        hold.report(short, 1_000)
        // Home at 3 s; the page's player then unloads its video and the page says "none".
        hold.left(3_000)
        hold.report(none, 3_200)
        val (shown, at) = hold.showing(60_000)!!
        assertEquals(NowPlaying.Report.PAUSED, shown.state)
        assertEquals(PlaybackState.STATE_PAUSED, shown.playbackState)
        assertEquals(14.0, shown.position, 0.001) // counted on to when the screen left
        assertEquals(3_000L, at)
        assertEquals("Earthquakes", shown.title)
        assertEquals("NPR", shown.artist)
        assertEquals("https://i.ytimg.com/vi/abc/hqdefault.jpg", shown.artwork)
        for (action in listOf(PlaybackState.ACTION_PLAY, PlaybackState.ACTION_PLAY_PAUSE, PlaybackState.ACTION_SEEK_TO,
            PlaybackState.ACTION_SKIP_TO_NEXT)) {
            assertTrue(shown.actions and action != 0L)
        }
    }

    @Test
    fun aPauseTheScreenSawIsKeptAsItIs() {
        val hold = NowPlaying.Hold()
        hold.report(short.copy(state = NowPlaying.Report.PAUSED, position = 20.0), 1_000)
        hold.left(5_000)
        hold.report(none, 5_100)
        val (shown, _) = hold.showing(9_000)!!
        assertEquals(NowPlaying.Report.PAUSED, shown.state)
        assertEquals(20.0, shown.position, 0.001)
    }

    @Test
    fun withTheScreenInFrontLeavingPlaybackEndsIt() {
        val hold = NowPlaying.Hold()
        hold.report(short, 1_000)
        // The player closes while the screen is in front (long after it was shown).
        hold.report(none, 20_000)
        assertNull(hold.showing(20_000))
        // And it stays over, even if the screen then goes out of sight.
        hold.left(21_000)
        assertNull(hold.showing(22_000))
    }

    @Test
    fun nextKeepsTheSessionUpWhileThePageChangesVideo() {
        val hold = NowPlaying.Hold()
        hold.report(short, 1_000)
        hold.report(none, 20_000)
        // Next at 20 s: the page unloads the video and says "none" until the next one loads. The session
        // shows the next video loading instead of going inactive (the TV system closed the screen after
        // a session that went inactive and came back).
        hold.changing(19_900)
        val (loading, _) = hold.showing(20_100)!!
        assertEquals(NowPlaying.Report.BUFFERING, loading.state)
        assertEquals("Earthquakes", loading.title)
        // The next video plays: the page's own report counts again.
        val next = short.copy(title = "Aftershocks", position = 0.5)
        hold.report(next, 22_000)
        assertEquals("Aftershocks", hold.showing(22_000)!!.first.title)
        // Should the page never say, the wait ends and the session with it.
        val other = NowPlaying.Hold()
        other.report(short, 1_000)
        other.report(none, 20_000)
        other.changing(19_900)
        assertNull(other.showing(19_900 + NowPlaying.Hold.CHANGING_MS + 1))
    }

    @Test
    fun withoutNextAPageThatLeavesPlaybackEndsTheSession() {
        val hold = NowPlaying.Hold()
        hold.report(short, 1_000)
        hold.report(none, 20_000)
        assertNull(hold.showing(20_100))
    }

    @Test
    fun backInFrontThePageHasAMomentToSayWhatPlays() {
        val hold = NowPlaying.Hold()
        hold.report(short, 1_000)
        hold.left(2_000)
        hold.report(none, 2_100)
        hold.shown(100_000)
        // Within the grace the pause holds; the page then plays it again.
        assertEquals(NowPlaying.Report.PAUSED, hold.showing(101_000)!!.first.state)
        hold.report(short.copy(position = 13.0), 101_500)
        assertEquals(NowPlaying.Report.PLAYING, hold.showing(101_500)!!.first.state)
        // Back with nothing to play after the grace: over.
        hold.left(200_000)
        hold.report(none, 200_100)
        hold.shown(300_000)
        assertTrue(hold.showing(300_000 + NowPlaying.Hold.GRACE_MS - 1) != null)
        assertNull(hold.showing(300_000 + NowPlaying.Hold.GRACE_MS))
    }

    @Test
    fun homeWithoutTheSmallWindowEndsTheSession() {
        val hold = NowPlaying.Hold()
        hold.report(short, 1_000)
        // Home without picture-in-picture: the activity pauses (still there), then stops (over).
        hold.left(3_000)
        assertTrue(hold.showing(3_100) != null)
        hold.gone(3_500)
        assertNull(hold.showing(3_500))
        // The hidden page still says "paused" (now-playing.js keeps what played): still over.
        hold.report(short.copy(state = NowPlaying.Report.PAUSED), 4_000)
        assertNull(hold.showing(60_000))
        // Opened again: the page's video, where it was, counts again.
        hold.shown(100_000)
        assertEquals(NowPlaying.Report.PAUSED, hold.showing(100_000)!!.first.state)
        hold.report(short.copy(position = 15.0), 101_000)
        assertEquals(NowPlaying.Report.PLAYING, hold.showing(101_000)!!.first.state)
    }

    @Test
    fun inTheSmallWindowThePageCountsAsOnScreen() {
        val hold = NowPlaying.Hold()
        hold.report(short, 1_000)
        // Into picture-in-picture: no "left"; the window is shown.
        hold.shown(2_000)
        hold.report(short.copy(position = 40.0), 30_000)
        val (shown, _) = hold.showing(30_000)!!
        assertEquals(NowPlaying.Report.PLAYING, shown.state)
        assertEquals(40.0, shown.position, 0.001)
        // Paused from the remote's media key in the window: paused, still there.
        hold.report(short.copy(state = NowPlaying.Report.PAUSED, position = 41.0), 31_000)
        assertEquals(NowPlaying.Report.PAUSED, hold.showing(31_000)!!.first.state)
        // The window closed: over.
        hold.gone(32_000)
        assertNull(hold.showing(32_000))
    }

    @Test
    fun theVideoEndingInTheSmallWindowEndsTheSession() {
        val hold = NowPlaying.Hold()
        hold.report(short, 1_000)
        hold.shown(2_000)
        hold.report(none, 70_000)
        assertNull(hold.showing(70_000))
    }

    @Test
    fun aReportSaysWhetherItIsAVideoAndItsSize() {
        val report = NowPlaying.Report.parse("""{"state":"playing","duration":10,"video":true,"width":1920,"height":800}""")!!
        assertTrue(report.video)
        assertEquals(1920, report.width)
        assertEquals(800, report.height)
        val sound = NowPlaying.Report.parse("""{"state":"playing","duration":10}""")!!
        assertFalse(sound.video)
        assertEquals(0, sound.width)
    }

    @Test
    fun nothingPlayedNothingHeld() {
        val hold = NowPlaying.Hold()
        hold.left(1_000)
        assertNull(hold.showing(2_000))
        hold.report(none, 3_000)
        assertNull(hold.showing(3_000))
    }

    @Test
    fun aLivePauseHasNoPosition() {
        val live = short.copy(position = -1.0, duration = -1.0)
        assertEquals(-1.0, NowPlaying.Hold.paused(live, 0, 5_000).position, 0.0)
        // A playing position never runs past the end.
        assertEquals(60.0, NowPlaying.Hold.paused(short, 0, 600_000).position, 0.0)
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
