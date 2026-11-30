package com.commercialbreakbreak.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Paramount+ in the app's own player on phones: the page's request, the title page, the token (no device or network needed). */
class ParamountNativeTest {

    @Test
    fun pageRequestsAreVideoPagesOnly() {
        val episode = ParamountNative.parse("""{"type":"play","contentId":"wZuH7xuUxwXSUaJigTg_Scug04ALAVHU","path":"/shows/video/wZuH7xuUxwXSUaJigTg_Scug04ALAVHU/"}""")!!
        assertEquals("wZuH7xuUxwXSUaJigTg_Scug04ALAVHU", episode.contentId)
        assertNotNull(ParamountNative.parse("""{"type":"play","contentId":"abcdEFGH1234","path":"/movies/video/abcdEFGH1234/"}"""))
        // Live TV, other pages, an id that isn't the page's, or anything odd: not handed over.
        assertNull(ParamountNative.parse("""{"type":"play","contentId":"abcdEFGH1234","path":"/live-tv/abcdEFGH1234/"}"""))
        assertNull(ParamountNative.parse("""{"type":"play","contentId":"abcdEFGH1234","path":"/shows/video/otherOTHER99/"}"""))
        assertNull(ParamountNative.parse("""{"type":"play","contentId":"a b","path":"/shows/video/a b/"}"""))
        assertNull(ParamountNative.parse("""{"type":"other"}"""))
        assertNull(ParamountNative.parse("nonsense"))
    }

    private val episodePage = """
        <script>
        var player = {};
        player.apiMetadata = {"contentId":"wZuH7xuUxwXSUaJigTg_Scug04ALAVHU","title":"Everybody Loves Raymond - Pilot","label":"Pilot",
          "seriesTitle":"Everybody Loves Raymond","seasonNum":"1","episodeNum":"1","fullEpisode":true,"cbsShowId":61456195,
          "description":"Debra wants {braces} and \"quotes\".","streamingUrl":"https:\/\/vod-gcs-cedexis.cbsaavideo.com\/a\/stream.mpd"};
        player.tms_program_id = "EP001900610001";
        CBS.Registry.x = JSON.parse('{"cpPre":true,"contPlay":true,"medTime":135}');
        </script>
    """.trimIndent()

    @Test
    fun anEpisodePageGivesItsSeriesNumbersStreamAndResumePoint() {
        val page = ParamountSession.parsePage(episodePage, "wZuH7xuUxwXSUaJigTg_Scug04ALAVHU")!!
        assertEquals("Everybody Loves Raymond", page.title.heading)
        assertEquals("S1 E1 · Pilot", page.title.detail)
        assertEquals("61456195", page.title.showId)
        assertEquals("https://vod-gcs-cedexis.cbsaavideo.com/a/stream.mpd", page.streamingUrl)
        assertEquals(135L, page.resume)
        // Another title's page isn't taken for this one.
        assertNull(ParamountSession.parsePage(episodePage, "somethingElse123"))
    }

    @Test
    fun aFilmPageHasNoSeriesLine() {
        val film = episodePage.replace("\"fullEpisode\":true", "\"fullEpisode\":false").replace(",\"medTime\":135", "")
        val page = ParamountSession.parsePage(film, "wZuH7xuUxwXSUaJigTg_Scug04ALAVHU")!!
        assertNull(page.title.series)
        assertNull(page.title.detail)
        assertNull(page.title.showId)
        assertEquals("Pilot", page.title.heading)
        assertNull(page.resume)
    }

    @Test
    fun thePictureComesFromThePage() {
        // None named: no picture.
        assertNull(ParamountSession.parsePage(episodePage, "wZuH7xuUxwXSUaJigTg_Scug04ALAVHU")!!.artwork)
        // The page's schema.org VideoObject (as the live page has it, slashes escaped or not).
        val still = "https://thumbnails.cbsig.net/CBS_Production_Entertainment_VMS/2014/06/25/288730179812/RAYMOND_9601_1920X1080_1764369_1920x1080.jpg"
        val withObject = episodePage + """<script type="application/ld+json">{"@type":"VideoObject","thumbnailUrl":"${still.replace("/", "\\/")}"}</script>"""
        assertEquals(still, ParamountSession.parsePage(withObject, "wZuH7xuUxwXSUaJigTg_Scug04ALAVHU")!!.artwork)
        // The player data's own, where it has one.
        val own = episodePage.replace("\"label\":\"Pilot\",", "\"label\":\"Pilot\",\"thumbnail\":\"https://example.com/own.jpg\",")
        assertEquals("https://example.com/own.jpg", ParamountSession.parsePage(own + withObject, "wZuH7xuUxwXSUaJigTg_Scug04ALAVHU")!!.artwork)
    }

    @Test
    fun plutoPicturesByContentId() {
        assertEquals("https://images.pluto.tv/episodes/6924978753126d02e28ccec5/screenshot16_9.jpg?w=640",
            PlutoSession.artwork("6924978753126d02e28ccec5"))
        assertNull(PlutoSession.artwork("../etc"))
    }

    @Test
    fun theTokenNamesWidevinesServer() {
        val token = ParamountSession.parseToken(JSONObject(
            """{"ls_session":"jwt","url":"https://cbsi.live.ott.irdeto.com/playready/rightsmanager.asmx?CrmId=cbsi&ContentId=x","streamingUrl":"https://x/stream.mpd"}""",
        ))!!
        assertEquals("https://cbsi.live.ott.irdeto.com/widevine/getlicense?CrmId=cbsi&ContentId=x", token.license)
        assertEquals("jwt", token.session)
        assertEquals("https://x/stream.mpd", token.streamingUrl)
        assertNull(ParamountSession.parseToken(JSONObject("""{"isLoggedIn":false,"success":false}""")))
    }

    @Test
    fun anActivationCodeAnswerIsRead() {
        val now = 1_000L
        val pending = ParamountSession.parsePending(
            JSONObject("""{"retryInterval":5000,"activationCode":"HDB9U","success":true,"retryDuration":1800000,"deviceToken":"t"}"""), now,
        )!!
        assertEquals("HDB9U", pending.code)
        assertEquals(5000L, pending.retryMs)
        assertEquals(now + 1_800_000L, pending.until)
        assertNull(ParamountSession.parsePending(JSONObject("""{"success":false}"""), now))
    }

    @Test
    fun theAppTokenIsTheTvBuildsSecretSealedWithAFreshIv() {
        // Made-up keys: the real ones come with the remote config, never from the source.
        val keys = ParamountSession.AppKeys("000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f", "1000|", "abc")
        val token = Base64.getDecoder().decode(ParamountSession.appToken(keys, SecureRandom()))
        assertEquals(0, token[0].toInt())
        assertEquals(16, token[1].toInt())
        val iv = token.copyOfRange(2, 18)
        val key = keys.salt.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv)) }
        assertEquals("1000|abc", String(cipher.doFinal(token.copyOfRange(18, token.size))))
        // A new IV each time.
        assertFalse(ParamountSession.appToken(keys).contentEquals(ParamountSession.appToken(keys)))
    }

    @Test
    fun withoutTheConfigsKeysTheAppsPlayersWait() {
        // No remote config: both Paramount+ players are off (TVs play in the page's own player).
        assertEquals(RemoteConfig.WAITING, RemoteConfig.NONE.offReason("paramount", ParamountNative.TV_MOD))
        assertEquals(RemoteConfig.WAITING, RemoteConfig.NONE.offReason("paramount", ParamountNative.MOD))
        assertNull(RemoteConfig.NONE.offReason("paramount", ParamountNative.ADS))
        val salt = "ab".repeat(32)
        val partial = RemoteConfig.parse("""{"app":"commercial-break-break","values":{"paramount.salt":"$salt","paramount.prefix":"1|"}}""")!!
        assertEquals(RemoteConfig.WAITING, partial.offReason("paramount", ParamountNative.TV_MOD))
        val full = RemoteConfig.parse("""{"app":"commercial-break-break","values":{"paramount.salt":"$salt","paramount.prefix":"1|","paramount.secret":"s"}}""")!!
        assertNull(full.offReason("paramount", ParamountNative.TV_MOD))
        // Forced off still wins.
        val off = RemoteConfig.parse("""{"app":"commercial-break-break","off":{"paramount.tvPlayer":"Not now."},"values":{"paramount.salt":"$salt","paramount.prefix":"1|","paramount.secret":"s"}}""")!!
        assertEquals("Not now.", off.offReason("paramount", ParamountNative.TV_MOD))
    }

    @Test
    fun theSettingsAreAPlayerForEachFormFactorAndAdsForBoth() {
        val player = Mods.byId(ParamountNative.MOD)!!
        assertTrue(player.appliesTo("paramount", tv = false))
        assertFalse(player.appliesTo("paramount", tv = true))
        assertTrue(player.default(tv = false))
        assertNotNull(player.riskLine)
        val tvPlayer = Mods.byId(ParamountNative.TV_MOD)!!
        assertTrue(tvPlayer.appliesTo("paramount", tv = true))
        assertFalse(tvPlayer.appliesTo("paramount", tv = false))
        assertTrue(tvPlayer.default(tv = true))
        assertEquals(player.title, tvPlayer.title)
        assertEquals(player.riskLine, tvPlayer.riskLine)
        val ads = Mods.byId(ParamountNative.ADS)!!
        assertTrue(ads.appliesTo("paramount", tv = false))
        assertTrue(ads.appliesTo("paramount", tv = true))
    }

    @Test
    fun aTvEpisodeHandOverGivesItsSeriesNumbersAndStart() {
        val request = ParamountNative.parseTv("""{"type":"title","contentId":"kIDlVhoF0qb18G4ugh0_holK_mxEhBY5","start":150,"restart":false,
            "title":{"name":"Stick or Twist","series":"MobLand","season":"1","episode":"1","showId":"955369957","fullEpisode":true,"mediaType":"Full Episode","live":false}}""")!!
        assertEquals("MobLand", request.title.heading)
        assertEquals("S1 E1 · Stick or Twist", request.title.detail)
        assertEquals("955369957", request.title.showId)
        assertEquals(150L, request.pageStart)
        assertFalse(request.restart)
    }

    @Test
    fun aTvFilmHasNoSeriesLineAndNoStartAtZero() {
        val request = ParamountNative.parseTv("""{"type":"title","contentId":"ALVE01KZYT03JWE92VR0HVJ0PPJM5J","start":0,"restart":true,
            "title":{"name":"Scary Movie (2026) - Extended Cut","fullEpisode":false,"mediaType":"Movie","showId":"123"}}""")!!
        assertEquals("Scary Movie (2026) - Extended Cut", request.title.heading)
        assertNull(request.title.detail)
        assertNull(request.title.showId)
        assertNull(request.pageStart)
        assertTrue(request.restart)
        // Details missing (a title the page didn't describe): still its id, no name.
        assertEquals("", ParamountNative.parseTv("""{"type":"title","contentId":"ALVE01KZYT03JWE92VR0HVJ0PPJM5J","start":null}""")!!.title.name)
    }

    @Test
    fun anOddTvHandOverIsRefused() {
        assertNull(ParamountNative.parseTv("""{"type":"play","contentId":"kIDlVhoF0qb18G4ugh0_holK_mxEhBY5"}"""))
        assertNull(ParamountNative.parseTv("""{"type":"title","contentId":"a b"}"""))
        assertNull(ParamountNative.parseTv("""{"type":"title"}"""))
        assertNull(ParamountNative.parseTv("nonsense"))
    }
}
