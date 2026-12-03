package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The launcher's Continue watching list: what is kept, listed and dropped (see ContinueWatching). */
class ContinueWatchingTest {

    private class Memory : ContinueWatching.Storage {
        var items = emptyList<ContinueWatching.Item>()
        override fun load() = items
        override fun save(items: List<ContinueWatching.Item>) {
            this.items = items
        }
    }

    private val storage = Memory()
    private var changes = 0
    private val tracker = ContinueWatching.Tracker(storage, "youtube", "YouTube", { changes++ })

    private fun report(
        item: String? = "abc", position: Double = 30.0, duration: Double = 600.0, state: String = NowPlaying.Report.PLAYING,
        title: String = "A video", picture: String? = "https://i.ytimg.com/vi/abc/hqdefault.jpg", video: Boolean = true,
    ) = NowPlaying.Report(
        state = state, position = position, duration = duration, title = title, artwork = picture, video = video,
        item = item, link = item?.let { "https://www.youtube.com/tv?v=$it" },
    )

    private val none = NowPlaying.Report(NowPlaying.Report.NONE)

    @Test
    fun aTitleIsListedOnceItWasWatchedForAWhile() {
        tracker.onReport(report(position = 3.0), 1_000)
        assertTrue(storage.items.isEmpty())
        assertEquals(0, changes)
        tracker.onReport(report(position = 35.0), 36_000)
        assertEquals(1, storage.items.size)
        val row = storage.items.single()
        assertEquals("youtube:abc", row.id)
        assertEquals("youtube", row.service)
        assertEquals("A video", row.title)
        assertEquals("https://i.ytimg.com/vi/abc/hqdefault.jpg", row.picture)
        assertEquals(35_000L, row.positionMs)
        assertEquals(600_000L, row.durationMs)
        assertFalse(row.live)
        assertEquals(36_000L, row.lastWatched)
        assertEquals("abc", row.item)
        assertEquals(1, changes)
    }

    @Test
    fun theProgressIsWrittenOnceAMinuteWhilePlaying() {
        tracker.onReport(report(position = 30.0), 0)
        tracker.onReport(report(position = 31.0), 1_000)
        tracker.onReport(report(position = 59.0), 59_000)
        assertEquals(30_000L, storage.items.single().positionMs)
        assertEquals(1, changes)
        tracker.onReport(report(position = 90.0), 60_000)
        assertEquals(90_000L, storage.items.single().positionMs)
        assertEquals(2, changes)
    }

    @Test
    fun aPauseAndAStopKeepThePlace() {
        tracker.onReport(report(position = 30.0), 0)
        tracker.onReport(report(position = 41.0, state = NowPlaying.Report.PAUSED), 11_000)
        assertEquals(41_000L, storage.items.single().positionMs)
        assertEquals(2, changes)
        tracker.onReport(report(position = 41.0, state = NowPlaying.Report.PLAYING), 20_000)
        tracker.onReport(report(position = 45.0), 24_000)
        tracker.stop()
        assertEquals(45_000L, storage.items.single().positionMs)
        assertEquals(24_000L, storage.items.single().lastWatched)
    }

    @Test
    fun aFinishedTitleLeavesTheList() {
        tracker.onReport(report(position = 30.0), 0)
        assertEquals(1, storage.items.size)
        tracker.onReport(report(position = 575.0), 545_000)
        assertTrue(storage.items.isEmpty())
        // The video ending says nothing more.
        tracker.onReport(none, 546_000)
        assertTrue(storage.items.isEmpty())
    }

    @Test
    fun finishedIsThePastFiveHundredthsOrTheLastSeconds() {
        assertFalse(ContinueWatching.finished(0, 0))
        assertFalse(ContinueWatching.finished(100_000, 0))
        assertFalse(ContinueWatching.finished(5_000_000, 7_200_000))
        assertTrue(ContinueWatching.finished(6_900_000, 7_200_000))
        assertFalse(ContinueWatching.finished(100_000, 200_000))
        assertTrue(ContinueWatching.finished(195_000, 200_000))
        assertTrue(ContinueWatching.finished(55_000, 60_000))
    }

    @Test
    fun watchingTheSameTitleAgainUpdatesItsRow() {
        tracker.onReport(report(position = 30.0), 1_000_000)
        tracker.stop()
        val other = ContinueWatching.Tracker(storage, "youtube", "YouTube", { changes++ })
        other.onReport(report(position = 80.0), 2_000_000)
        assertEquals(1, storage.items.size)
        assertEquals(80_000L, storage.items.single().positionMs)
        assertEquals(2_000_000L, storage.items.single().lastWatched)
    }

    @Test
    fun theNewestIsFirstAndTheListIsCapped() {
        for (i in 1..30) {
            tracker.onReport(report(item = "v$i", position = 30.0), i * 1_000L)
        }
        tracker.stop()
        val listed = ContinueWatching.listed(storage.items)
        assertEquals(ContinueWatching.MAX_ROWS, listed.size)
        assertEquals("youtube:v30", listed.first().id)
        assertEquals(listed.map { it.lastWatched }.sortedDescending(), listed.map { it.lastWatched })
    }

    @Test
    fun aLiveChannelCountsAsWatchedAfterAWhileWithNoPlace() {
        val live = report(position = -1.0, duration = -1.0)
        tracker.onReport(live, 0)
        tracker.onReport(live, 5_000)
        assertTrue(storage.items.isEmpty())
        tracker.onReport(live, 31_000)
        val row = storage.items.single()
        assertTrue(row.live)
        assertEquals(0L, row.positionMs)
        assertEquals(0L, row.durationMs)
        // Live is never finished.
        assertEquals(1, ContinueWatching.listed(storage.items).size)
    }

    @Test
    fun theTitleHasToBeNamed() {
        tracker.onReport(report(title = "YouTube", position = 30.0), 0)
        tracker.onReport(report(title = "YouTube on TV", position = 31.0), 1_000)
        assertTrue(storage.items.isEmpty())
        tracker.onReport(report(title = "A video", position = 32.0), 2_000)
        assertEquals("A video", storage.items.single().title)
        // And a later report with the placeholder doesn't take the name away.
        tracker.onReport(report(title = "YouTube", position = 33.0), 3_000)
        tracker.stop()
        assertEquals("A video", storage.items.single().title)
    }

    @Test
    fun nothingWithoutAnItemOrAVideoIsKept() {
        tracker.onReport(report(item = null), 0)
        tracker.onReport(report(video = false), 1_000)
        assertTrue(storage.items.isEmpty())
        val pluto = ContinueWatching.Tracker(storage, "pluto", "Pluto TV", { changes++ })
        pluto.onReport(report(), 2_000)
        assertTrue(storage.items.isEmpty())
        assertEquals(0, changes)
    }

    @Test
    fun aTitleTheServiceDoesntNameIsLookedUp() {
        val tubi = ContinueWatching.Tracker(
            storage, "tubi", "Tubi", { changes++ },
            lookUp = { id -> ContinueWatching.Found("Sidelined 3: End Game for $id", "https://canvas.example/p.jpg") },
        )
        tubi.onReport(report(item = "100066346", title = "Tubi", picture = null, position = 30.0), 0)
        val row = storage.items.single()
        assertEquals("Sidelined 3: End Game for 100066346", row.title)
        assertEquals("https://canvas.example/p.jpg", row.picture)
        assertEquals("tubi:100066346", row.id)
    }

    @Test
    fun theStoredListSurvivesBeingWrittenAndRead() {
        tracker.onReport(report(position = 30.0, picture = null), 5_000)
        val text = ContinueWatching.encode(storage.items)
        assertEquals(storage.items, ContinueWatching.decode(text))
        assertNull(ContinueWatching.decode(text).single().picture)
        assertTrue(ContinueWatching.decode("not json").isEmpty())
        assertTrue(ContinueWatching.decode(null).isEmpty())
    }

    @Test
    fun aTubiAnswerGivesTheTitleAndAThumbnail() {
        val found = ContinueWatching.parseTubi(
            """{"title":"Pilot","series_title":"The Show","thumbnails":["https://canvas-lb.tubitv.com/t.jpg"],"posterarts":["https://canvas-lb.tubitv.com/p.jpg"]}""",
        )!!
        assertEquals("The Show: Pilot", found.title)
        assertEquals("https://canvas-lb.tubitv.com/t.jpg", found.picture)
        val movie = ContinueWatching.parseTubi("""{"title":"A Movie","posterarts":["https://canvas-lb.tubitv.com/p.jpg"]}""")!!
        assertEquals("A Movie", movie.title)
        assertEquals("https://canvas-lb.tubitv.com/p.jpg", movie.picture)
        assertNull(ContinueWatching.parseTubi("""{"title":""}"""))
        assertNull(ContinueWatching.parseTubi("nope"))
    }

    @Test
    fun theReportsItemAndLinkComeFromThePage() {
        val parsed = NowPlaying.Report.parse(
            """{"state":"playing","position":1,"duration":2,"item":"abc","link":"https://www.youtube.com/tv?v=abc","video":true}""",
        )!!
        assertEquals("abc", parsed.item)
        assertEquals("https://www.youtube.com/tv?v=abc", parsed.link)
        val without = NowPlaying.Report.parse("""{"state":"playing","position":1,"duration":2,"item":null,"link":"http://x"}""")!!
        assertNull(without.item)
        assertNull(without.link)
    }
}
