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
        val token = Base64.getDecoder().decode(ParamountSession.appToken(SecureRandom()))
        assertEquals(0, token[0].toInt())
        assertEquals(16, token[1].toInt())
        val iv = token.copyOfRange(2, 18)
        val key = "302a6a0d70a7e9b967f91d39fef3e387816e3095925ae4537bce96063311f9c5".chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv)) }
        assertEquals("1426730400|23bc6ef76d1dd8c1", String(cipher.doFinal(token.copyOfRange(18, token.size))))
        // A new IV each time.
        assertFalse(ParamountSession.appToken().contentEquals(ParamountSession.appToken()))
    }

    @Test
    fun theSettingsArePhoneOnlyPlayerAndPhoneAds() {
        val player = Mods.byId(ParamountNative.MOD)!!
        assertTrue(player.appliesTo("paramount", tv = false))
        assertFalse(player.appliesTo("paramount", tv = true))
        assertTrue(player.default(tv = false))
        assertNotNull(player.riskLine)
        val ads = Mods.byId(ParamountNative.ADS)!!
        assertTrue(ads.appliesTo("paramount", tv = false))
        assertTrue(ads.appliesTo("paramount", tv = true))
    }
}
