package com.commercialbreakbreak.app

import com.commercialbreakbreak.app.VideoRange.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * VideoRange.keep on a real Paramount+ Android TV manifest (manifests/paramount-hdr-no-ads.mpd,
 * saved 29 Nov 2026): Dolby Vision (set 0), HDR10 (set 1, transfer 16) and SDR (set 2), each
 * from 240p up (to 2160p for the HDR sets, 1080p for SDR).
 */
class VideoRangeRealTest {

    private val mpd = Fixtures.bytes("manifests/paramount-hdr-no-ads.mpd")

    private fun kinds(manifest: ByteArray) = VideoRange.versions(manifest).map { it.kind }.toSet()

    @Test
    fun allThreeRangesAreFound() {
        assertEquals(setOf(Kind.DOLBY_VISION, Kind.HDR10, Kind.SDR), kinds(mpd))
        assertEquals(2160, VideoRange.versions(mpd).filter { it.kind == Kind.HDR10 }.maxOf { it.height })
        assertEquals(1080, VideoRange.versions(mpd).filter { it.kind == Kind.SDR }.maxOf { it.height })
    }

    @Test
    fun anSdrScreenGetsSdrOnly() {
        val out = VideoRange.keep(mpd, setOf(Kind.SDR))!!
        assertEquals(setOf(Kind.SDR), kinds(out))
        assertEquals(VideoRange.versions(mpd).count { it.kind == Kind.SDR }, VideoRange.versions(out).size)
        // The emptied sets are gone; audio, text and thumbnails stay.
        val sets = Regex("""<AdaptationSet\b[^>]*?\bid="(\d+)"""").findAll(String(out)).map { it.groupValues[1].toInt() }.toList()
        assertEquals((2..8).toList(), sets)
    }

    @Test
    fun anHdr10ScreenLosesDolbyVisionOnly() {
        val out = VideoRange.keep(mpd, setOf(Kind.SDR, Kind.HDR10))!!
        assertEquals(setOf(Kind.SDR, Kind.HDR10), kinds(out))
    }

    @Test
    fun aHeightCapKeepsEveryRangeUpTo1080p() {
        val out = VideoRange.keep(mpd, setOf(Kind.SDR, Kind.HDR10, Kind.DOLBY_VISION), 1080)!!
        val versions = VideoRange.versions(out)
        assertEquals(setOf(Kind.DOLBY_VISION, Kind.HDR10, Kind.SDR), versions.map { it.kind }.toSet())
        assertTrue(versions.all { it.height <= 1080 })
        assertEquals(VideoRange.versions(mpd).count { it.height <= 1080 }, versions.size)
    }

    @Test
    fun everythingAllowedOrNothingLeftPlaysItAsItIs() {
        assertNull(VideoRange.keep(mpd, Kind.values().toSet()))
        assertNull(VideoRange.keep(mpd, setOf(Kind.HLG)))
        assertNull(VideoRange.keep(mpd, setOf(Kind.SDR), maxHeight = 100))
    }
}
