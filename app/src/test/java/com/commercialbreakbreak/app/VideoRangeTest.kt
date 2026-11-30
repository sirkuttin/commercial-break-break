package com.commercialbreakbreak.app

import com.commercialbreakbreak.app.VideoRange.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Only the video versions the screen shows: Paramount+'s Android TV stream offers Dolby Vision, HDR10 and SDR side by side. */
class VideoRangeTest {

    /** The shape of Paramount+'s Android TV manifest (one title, trimmed): sets switch within each range. */
    private val mpd = """<?xml version="1.0" encoding="UTF-8"?>
        <MPD xmlns="urn:mpeg:dash:schema:mpd:2011" xmlns:cenc="urn:mpeg:cenc:2013" type="static" mediaPresentationDuration="PT3558.054443S">
          <Period id="0">
            <AdaptationSet id="0" contentType="video" maxHeight="1080">
              <SupplementalProperty schemeIdUri="urn:mpeg:mpegB:cicp:TransferCharacteristics" value="16"/>
              <SupplementalProperty schemeIdUri="urn:mpeg:dash:adaptation-set-switching:2016" value="1,2"/>
              <Representation id="1" bandwidth="5679211" codecs="dvhe.05.03" mimeType="video/mp4" width="1920" height="1080"/>
            </AdaptationSet>
            <AdaptationSet id="2" contentType="video" maxHeight="2160">
              <SupplementalProperty schemeIdUri="urn:mpeg:mpegB:cicp:TransferCharacteristics" value="16"/>
              <SupplementalProperty schemeIdUri="urn:mpeg:dash:adaptation-set-switching:2016" value="0,1"/>
              <Representation id="6" bandwidth="10847127" codecs="dvhe.05.06" mimeType="video/mp4" width="3840" height="2160"/>
            </AdaptationSet>
            <AdaptationSet id="3" contentType="video" maxHeight="1080">
              <SupplementalProperty schemeIdUri="urn:mpeg:mpegB:cicp:TransferCharacteristics" value="16"/>
              <SupplementalProperty schemeIdUri="urn:mpeg:dash:adaptation-set-switching:2016" value="4,5"/>
              <Representation id="9" bandwidth="5235787" codecs="hvc1.2.4.L120.90" mimeType="video/mp4" width="1920" height="1080"/>
            </AdaptationSet>
            <AdaptationSet id="5" contentType="video" maxHeight="2160">
              <SupplementalProperty schemeIdUri="urn:mpeg:mpegB:cicp:TransferCharacteristics" value="16"/>
              <SupplementalProperty schemeIdUri="urn:mpeg:dash:adaptation-set-switching:2016" value="3,4"/>
              <Representation id="13" bandwidth="7600754" codecs="hvc1.2.4.L150.90" mimeType="video/mp4" width="2560" height="1440"/>
              <Representation id="14" bandwidth="10736031" codecs="hvc1.2.4.L150.90" mimeType="video/mp4" width="3840" height="2160"/>
            </AdaptationSet>
            <AdaptationSet id="6" contentType="video" maxHeight="1080">
              <SupplementalProperty schemeIdUri="urn:mpeg:mpegB:cicp:TransferCharacteristics" value="1"/>
              <SupplementalProperty schemeIdUri="urn:mpeg:dash:adaptation-set-switching:2016" value="7"/>
              <Representation id="17" bandwidth="5542955" codecs="avc1.640028" mimeType="video/mp4" width="1920" height="1080"/>
            </AdaptationSet>
            <AdaptationSet id="7" contentType="video" maxHeight="540">
              <SupplementalProperty schemeIdUri="urn:mpeg:mpegB:cicp:TransferCharacteristics" value="1"/>
              <SupplementalProperty schemeIdUri="urn:mpeg:dash:adaptation-set-switching:2016" value="6"/>
              <Representation id="21" bandwidth="1151484" codecs="avc1.640028" mimeType="video/mp4" width="960" height="540"/>
            </AdaptationSet>
            <AdaptationSet id="8" contentType="audio" lang="en-GB">
              <Representation id="22" bandwidth="194216" codecs="ec-3" mimeType="audio/mp4"/>
            </AdaptationSet>
          </Period>
        </MPD>""".trimIndent().toByteArray()

    @Test
    fun rangesAreReadFromCodecAndTransfer() {
        assertEquals(Kind.DOLBY_VISION, VideoRange.kind("dvhe.05.06", "16"))
        assertEquals(Kind.DOLBY_VISION, VideoRange.kind("dvh1.08.06", null))
        assertEquals(Kind.HDR10, VideoRange.kind("hvc1.2.4.L150.90", "16"))
        assertEquals(Kind.HLG, VideoRange.kind("hvc1.2.4.L150.90", "18"))
        assertEquals(Kind.SDR, VideoRange.kind("avc1.640028", "1"))
        assertEquals(Kind.SDR, VideoRange.kind("avc1.640028", null))
    }

    @Test
    fun whatTheManifestOffersIsSummedUp() {
        val versions = VideoRange.versions(mpd)
        assertEquals(7, versions.size)
        assertEquals(
            "SDR up to 1920x1080 (avc1.640028), HDR10 up to 3840x2160 (hvc1.2.4.L150.90), Dolby Vision up to 3840x2160 (dvhe.05.06)",
            VideoRange.describe(versions),
        )
    }

    @Test
    fun anSdrScreenGetsSdrAlone() {
        val kept = VideoRange.versions(VideoRange.keep(mpd, setOf(Kind.SDR))!!)
        assertEquals(listOf(1080, 540), kept.map { it.height })
        assertTrue(kept.all { it.kind == Kind.SDR })
        val text = String(VideoRange.keep(mpd, setOf(Kind.SDR))!!)
        // The emptied sets went, the SDR sets still switch between each other, audio stays.
        assertTrue("""id="7"""" in text && """value="7"""" in text && """value="6"""" in text)
        assertTrue("ec-3" in text)
        assertTrue("dvhe" !in text && "hvc1" !in text)
    }

    @Test
    fun anHdr10ScreenKeepsHdr10AndSdr() {
        val text = String(VideoRange.keep(mpd, setOf(Kind.SDR, Kind.HDR10))!!)
        assertTrue("dvhe" !in text)
        assertEquals(listOf(2160, 1440, 1080, 1080, 540), VideoRange.versions(text.toByteArray()).map { it.height }.sortedDescending())
    }

    @Test
    fun aHeightCapLeavesTheTallVersionsOutAndTrimsTheirSwitchingGroups() {
        val out = VideoRange.keep(mpd, setOf(Kind.SDR, Kind.HDR10, Kind.DOLBY_VISION), 1080)!!
        val kept = VideoRange.versions(out)
        assertTrue(kept.all { it.height <= 1080 })
        assertEquals(setOf(Kind.SDR, Kind.HDR10, Kind.DOLBY_VISION), kept.map { it.kind }.toSet())
        // Sets 2 and 5 (2160p) went: set 0 named 1 and 2, set 3 named 4 and 5.
        val text = String(out)
        assertTrue("""value="1"""" in text && """value="4"""" in text)
        assertTrue("1,2" !in text && "4,5" !in text)
    }

    @Test
    fun nothingToRemoveOrNothingLeftPlaysItAsItIs() {
        assertNull(VideoRange.keep(mpd, Kind.values().toSet()))
        assertNull(VideoRange.keep(mpd, setOf(Kind.HLG)))
    }
}
