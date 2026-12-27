package com.commercialbreakbreak.app

import com.commercialbreakbreak.app.NativePlayer.Quality
import org.junit.Assert.assertEquals
import org.junit.Test

/** The app's own player never plays worse than the page: the rule, and reading a manifest's video versions. */
class PlayerQualityTest {

    @Test
    fun betterThanThePageKeepsPlaying() {
        assertEquals(Quality.BETTER, NativePlayer.quality(listed = 1080, playable = 1080, page = 576))
        assertEquals(Quality.BETTER, NativePlayer.quality(listed = 1080, playable = 720, page = 576))
    }

    @Test
    fun noBetterThanThePageGoesBackToIt() {
        // The onn 4K Pro before the fix: 1080p listed, 480p usable.
        assertEquals(Quality.NOT_PLAYABLE, NativePlayer.quality(listed = 1080, playable = 480, page = 576))
        // Equal is not better.
        assertEquals(Quality.NOT_PLAYABLE, NativePlayer.quality(listed = 720, playable = 576, page = 576))
        // The stream itself has nothing better: another way may.
        assertEquals(Quality.NOT_LISTED, NativePlayer.quality(listed = 576, playable = 576, page = 576))
        assertEquals(Quality.NOT_LISTED, NativePlayer.quality(listed = 480, playable = 480, page = 576))
    }

    @Test
    fun whereThePagesHeightIsEnoughEqualPlays() {
        // Paramount+ on TVs: 1080p like the page, but without ads stitched in and with HDR.
        assertEquals(Quality.BETTER, NativePlayer.quality(listed = 1080, playable = 1080, page = 1080, equalIsEnough = true))
        assertEquals(Quality.BETTER, NativePlayer.quality(listed = 2160, playable = 1080, page = 1080, equalIsEnough = true))
        // Below the page is still worse.
        assertEquals(Quality.NOT_PLAYABLE, NativePlayer.quality(listed = 1080, playable = 720, page = 1080, equalIsEnough = true))
        assertEquals(Quality.NOT_LISTED, NativePlayer.quality(listed = 720, playable = 720, page = 1080, equalIsEnough = true))
    }

    @Test
    fun aVersionWithoutAKeyGivesWayToTheNextLower() {
        // Paramount+ on the onn 4K Pro: 2160p listed, no key for it in the licence.
        assertEquals(true, NativePlayer.missingKey(listOf("Source error", "Error decrypting data: requested key has not been loaded: ERROR_DRM_NO_LICENSE")))
        assertEquals(false, NativePlayer.missingKey(listOf(null, "Required output protections are not active")))
        assertEquals(1440, NativePlayer.nextLower(listOf(1080, 720, 1440, 2160), failed = 2160))
        assertEquals(1080, NativePlayer.nextLower(listOf(1080, 720, 1440, 2160), failed = 1440))
        assertEquals(null, NativePlayer.nextLower(listOf(240, -1), failed = 240))
    }

    @Test
    fun anUnknownPageQualityIsNeverCompared() {
        assertEquals(Quality.BETTER, NativePlayer.quality(listed = 480, playable = 240, page = 0))
    }

    @Test
    fun manifestVideoVersionsBestFirst() {
        val mpd = """<?xml version="1.0"?>
            <MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static">
              <Period id="clip-1">
                <AdaptationSet mimeType="video/mp4" codecs="avc1.64001f">
                  <Representation id="v1" width="854" height="480" bandwidth="1218000"/>
                  <Representation id="v2" width="1280" height="720" bandwidth="2724000"/>
                  <Representation id="v3" width="1920" height="1080" bandwidth="4696000" codecs="avc1.640028"/>
                </AdaptationSet>
                <AdaptationSet contentType="audio" mimeType="audio/mp4">
                  <Representation id="a1" bandwidth="128000" codecs="mp4a.40.2"/>
                </AdaptationSet>
              </Period>
              <Period id="clip-2">
                <AdaptationSet contentType="video">
                  <Representation id="v1" mimeType="video/mp4" width="854" height="480" bandwidth="1218000" codecs="avc1.64001f"/>
                </AdaptationSet>
              </Period>
            </MPD>""".trimIndent()
        val found = PlayerDiagnostics.videoRenditions(mpd.toByteArray())
        assertEquals(listOf(1080, 720, 480), found.map { it.height })
        assertEquals(PlayerDiagnostics.Rendition(1920, 1080, 4696000, "avc1.640028"), found.first())
        assertEquals("avc1.64001f", found.last().codecs)
    }
}
