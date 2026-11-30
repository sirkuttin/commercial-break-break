package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pluto TV's ad cut (PlutoAds.strip) on a real manifest: a movie's, as Pluto's Android TV start
 * gave it on 29 Nov 2026 (manifests/pluto-movie-with-ads.mpd; its session and device ids zeroed).
 * It has 47 Periods: 9 pieces of the movie (clip 6924978653126d02e28ccead, 5057.065 s) and 38 ad
 * and promo clips (1197.714 s).
 */
class PlutoAdsTest {

    private val withAds = Fixtures.bytes("manifests/pluto-movie-with-ads.mpd")
    private val movie = "6924978653126d02e28ccead"

    private fun periods(manifest: String) =
        Regex("""<Period\b[^>]*>""").findAll(manifest).map { it.value }.toList()

    private fun attr(tag: String, name: String) = Regex("""\b$name="([^"]*)"""").find(tag)?.groupValues?.get(1)

    private fun seconds(iso: String) = iso.removePrefix("PT").removeSuffix("S").toDouble()

    @Test
    fun theSavedManifestHasItsAds() {
        val all = periods(String(withAds))
        assertEquals(47, all.size)
        assertEquals(9, all.count { attr(it, "id")!!.startsWith("$movie-") })
    }

    @Test
    fun onlyTheMoviesPeriodsAreLeft() {
        val stripped = PlutoAds.strip(withAds)
        assertNotNull(stripped)
        val out = String(stripped!!)
        val left = periods(out)
        assertEquals(9, left.size)
        assertTrue(left.all { attr(it, "id")!!.startsWith("$movie-") })
    }

    @Test
    fun theGapsAreClosedAndTheLengthIsTheMovies() {
        val out = String(PlutoAds.strip(withAds)!!)
        var expected = 0.0
        for (period in periods(out)) {
            assertEquals(expected, seconds(attr(period, "start")!!), 0.002)
            expected += seconds(attr(period, "duration")!!)
        }
        assertEquals(5057.065, expected, 0.002)
        val mpd = Regex("""<MPD\b[^>]*>""").find(out)!!.value
        assertEquals(5057.065, seconds(attr(mpd, "mediaPresentationDuration")!!), 0.002)
    }

    @Test
    fun theMoviesSegmentsAreKept() {
        val out = String(PlutoAds.strip(withAds)!!)
        // Every piece of the movie keeps its own media (its BaseURLs name the movie's clip).
        val inBefore = Regex("""clip/${movie}_""").findAll(String(withAds)).count()
        val inAfter = Regex("""clip/${movie}_""").findAll(out).count()
        assertTrue(inBefore > 0)
        assertEquals(inBefore, inAfter)
    }

    @Test
    fun aManifestWithoutAdsIsLeftAlone() {
        // Already cut: one clip only.
        assertNull(PlutoAds.strip(PlutoAds.strip(withAds)!!))
        // A real one-Period manifest without ads (Paramount+'s, manifests/paramount-hdr-no-ads.mpd).
        assertNull(PlutoAds.strip(Fixtures.bytes("manifests/paramount-hdr-no-ads.mpd")))
    }

    @Test
    fun aLiveManifestIsLeftAlone() {
        val live = String(withAds).replaceFirst("""type="static"""", """type="dynamic"""")
        assertNull(PlutoAds.strip(live.toByteArray()))
    }
}
