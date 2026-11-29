package com.commercialbreakbreak.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** The native Pluto player's session, hand-over and resume rules (no device or network needed). */
class PlutoNativeTest {

    private val pageBody = """{"appVersion":"7.8.0-92","deviceMake":"unknown","ptvAppName":"samsungtizen",""" +
        """"drmCapabilities":"widevine:L3","deviceId":"d-1"}"""
    private val page = PlutoSession.PageStart(
        "https://app-lgwebos.pluto.tv/apps-api/v3.1/lg/platform/start.json?at=AB%2Bcd%2Fe%3D&locale=en-US", pageBody,
    )

    private fun jwt(claims: String) =
        "x." + Base64.getUrlEncoder().withoutPadding().encodeToString(claims.toByteArray()) + ".sig"

    @Test
    fun startBodyDeclaresL1AndTheAndroidTvApp() {
        val body = JSONObject(PlutoSession.startBody(pageBody, PlutoSession.Identity("L1", PlutoSession.ANDROID_TV)))
        assertEquals("widevine:L1", body.getString("drmCapabilities"))
        assertEquals("androidtv", body.getString("ptvAppName"))
        // Everything else is the page's own.
        assertEquals("d-1", body.getString("deviceId"))
        assertEquals("7.8.0-92", body.getString("appVersion"))
        // The fallback keeps the page's app name.
        val fallback = JSONObject(PlutoSession.startBody(pageBody, PlutoSession.Identity("L1", null)))
        assertEquals("samsungtizen", fallback.getString("ptvAppName"))
        assertEquals("widevine:L1", fallback.getString("drmCapabilities"))
    }

    @Test
    fun identitiesAreAndroidTvThenThePagesApp() {
        assertEquals(listOf(PlutoSession.Identity("L1", "androidtv"), PlutoSession.Identity("L1", null)), PlutoSession.identities(page))
        // A page that already is the Android TV app has only the one way.
        val same = page.copy(body = pageBody.replace("samsungtizen", "androidtv"))
        assertEquals(1, PlutoSession.identities(same).size)
    }

    @Test
    fun appTokenIsDecoded() {
        assertEquals("AB+cd/e=", page.appToken)
        assertEquals("samsungtizen", page.appName)
    }

    @Test
    fun sessionExpiresBeforePlutosRefresh() {
        val now = 1_000_000_000_000L
        val token = jwt("""{"exp":${now / 1000 + 86400},"drm":{"level":"L1","name":"widevine"},"appName":"androidtv"}""")
        val answer = """{"session":{"id":"s","jwt":"$token"},"refreshInSec":28800}"""
        val session = PlutoSession.parseSession(answer, PlutoSession.Identity("L1", "androidtv"), now)!!
        assertEquals(token, session.jwt)
        // 8 hours (Pluto's refresh) less 10 minutes, not the token's 24 hours.
        assertEquals(now + 28800_000L - 600_000L, session.expiresAt)
        assertEquals("L1 androidtv", PlutoSession.describe(token))
        assertNull(PlutoSession.parseSession("""{"session":{}}""", PlutoSession.Identity("L1", null), now))
    }

    @Test
    fun manifestComesFromTheDashPath() {
        val answer = """{"success":true,"stitcherPaths":[{"type":"hls","path":"/v2/stitch/hls/episode/abc/master.m3u8"},""" +
            """{"type":"mpd","path":"/v2/stitch/dash/episode/abc/main.mpd"}]}"""
        assertEquals("https://ipv4.pluto.tv/apps-api/playout/v2/stitch/dash/episode/abc/main.mpd", PlutoSession.manifestUrl(answer))
        assertNull(PlutoSession.manifestUrl("""{"success":false}"""))
        val url = PlutoSession.streamingUrl("abc", "L1", "AB+cd/e=")
        assertTrue(url, url.contains("contentId=abc&contentType=vod&drm=widevine&drmLevel=L1&at=AB%2Bcd%2Fe%3D"))
    }

    @Test
    fun nextEpisodeIsTheSameShowsOnly() {
        val answer = """{"recommendations":[{"contentType":"SHOW","title":"Manhunt","contentId":"60e636fbab3ca3001364bf95",""" +
            """"showId":1550011,"contentCANDetails":{"seasonNum":"1","episodeNum":"2","seriesTitle":"The Andy Griffith Show"}}]}"""
        val next = PlutoSession.parseNext(answer, "1550011")!!
        assertEquals("60e636fbab3ca3001364bf95", next.id)
        assertEquals("The Andy Griffith Show", next.heading)
        assertEquals("S1 E2 · Manhunt", next.detail)
        // Another show (or a film suggested after a film) isn't the next episode.
        assertNull(PlutoSession.parseNext(answer, "999"))
        assertNull(PlutoSession.parseNext(answer.replace("SHOW", "MOVIE"), "1550011"))
        assertNull(PlutoSession.parseNext("""{"recommendations":[]}""", "1550011"))
    }

    @Test
    fun handOverMessage() {
        val message = JSONObject().put("type", "play").put("contentId", "60f5f9fe0bb675001324c3ee").put("start", 341)
            .put("title", JSONObject().put("name", "The New Housekeeper").put("series", "The Andy Griffith Show")
                .put("season", "1").put("episode", "1").put("showId", "1550011"))
            .put("startUrl", page.url).put("startBody", pageBody).toString()
        val request = PlutoNative.parse(message)!!
        assertEquals(341L, request.pageStart)
        assertEquals("S1 E1 · The New Housekeeper", request.title.detail)
        assertEquals("1550011", request.title.showId)
        assertEquals(page, request.page)
        assertFalse(request.restart)
        assertTrue(PlutoNative.parse(JSONObject(message).put("restart", true).toString())!!.restart)
        // A film: no series line; no start position from the page.
        val film = PlutoNative.parse(JSONObject(message).put("title", JSONObject().put("name", "The Rock")).put("start", JSONObject.NULL).toString())!!
        assertNull(film.pageStart)
        assertEquals("The Rock", film.title.heading)
        assertNull(film.title.detail)
        // Pluto files a film under a series of its own name.
        val named = PlutoNative.parse(JSONObject(message).put("title", JSONObject().put("name", "Friday After Next")
            .put("series", "Friday After Next")).toString())!!
        assertNull(named.title.detail)
        assertNull(PlutoNative.parse("""{"type":"other"}"""))
        assertNull(PlutoNative.parse("""{"type":"play","contentId":"x"}""")) // no session start
    }

    @Test
    fun resumeFromThePageUnlessTheSavedPlaceIsLater() {
        // Nothing saved: the page's start (s to ms), or the beginning.
        assertEquals(341_000L, PlayerResume.startPosition(341, null))
        assertEquals(0L, PlayerResume.startPosition(null, null))
        assertEquals(0L, PlayerResume.startPosition(0, null))
        // Saved here since the page last moved: the saved place.
        val saved = PlayerResume.Saved(position = 900_000, duration = 5_400_000, pageStart = 341, savedAt = 1)
        assertEquals(900_000L, PlayerResume.startPosition(341, saved))
        assertEquals(900_000L, PlayerResume.startPosition(null, saved))
        // The page's place moved (watched elsewhere): the page's.
        assertEquals(1_200_000L, PlayerResume.startPosition(1200, saved))
        // Near the end: from the start.
        assertEquals(0L, PlayerResume.startPosition(341, saved.copy(position = 5_350_000)))
    }

    @Test
    fun placesNearEitherEndAreNotKept() {
        assertTrue(PlayerResume.finished(10_000, 5_400_000))
        assertTrue(PlayerResume.finished(5_350_000, 5_400_000))
        assertFalse(PlayerResume.finished(600_000, 5_400_000))
        val saved = PlayerResume.Saved(600_000, 5_400_000, null, 42)
        assertEquals(saved, PlayerResume.decode(PlayerResume.encode(saved)))
        assertNotNull(PlayerResume.decode(PlayerResume.encode(saved.copy(pageStart = 7))))
        assertNull(PlayerResume.decode("nonsense"))
    }

    @Test
    fun theSettingIsATvPlaybackModOnByDefault() {
        val mod = Mods.byId(PlutoNative.MOD)!!
        assertTrue(mod.appliesTo("pluto", tv = true))
        assertFalse(mod.appliesTo("pluto", tv = false))
        assertTrue(mod.default(tv = true))
        assertEquals(Mods.Group.PLAYBACK, mod.group)
        assertNotNull(mod.riskLine)
    }
}
