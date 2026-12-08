package com.commercialbreakbreak.app

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

/** Prime Video's hand-over to the app's player and its licence request (see PrimeNative). */
class PrimeNativeTest {

    private val license = "https://atv-ps.primevideo.com/playback/drm-vod/GetWidevineLicense?deviceTypeID=AOAGZA014O5RE&titleId=amzn1.dv.gti.x"
    private val cdn = "https://abc.ta.pop-vod-dash.main.amazon.pv-cdn.net/dm/3\$x/piece"

    // As primevideo-native.js sends it (Reacher S1 E8 on the onn: two pieces with an ad break between).
    private fun message(
        mains: String = """[{"url":"$cdn-2.mpd","startMs":2488944,"endMs":3248000},{"url":"$cdn-1.mpd","startMs":0,"endMs":2488944}]""",
        licenseUrl: String = license,
    ) = """{"type":"play","titleId":"amzn1.dv.gti.x","title":{"name":"Pie","series":"Reacher","season":"1","episode":"8"},
        |"position":1700.4,"license":"$licenseUrl","envelope":"ENV","handoff":"HAND","mains":$mains,"full":3248000}""".trimMargin()

    @Test
    fun aHandOverGivesTheTitleItsPiecesInOrderAndWhereToStart() {
        val request = PrimeNative.parse(message())!!
        assertEquals("amzn1.dv.gti.x", request.title.id)
        assertEquals("Pie", request.title.name)
        assertEquals("Reacher", request.title.series)
        assertEquals("S1 E8", request.title.number)
        assertEquals(1700.4, request.position, 0.001)
        assertEquals(listOf(0L, 2488944L), request.pieces.map { it.startMs })
        assertEquals("$cdn-1.mpd", request.pieces.first().manifest)
        assertEquals("ENV", request.envelope)
        assertEquals("HAND", request.handoff)
    }

    @Test
    fun onlyAmazonsOwnAddressesAreTaken() {
        assertNull(PrimeNative.parse(message(licenseUrl = "https://example.com/GetWidevineLicense")))
        assertNull(PrimeNative.parse(message(licenseUrl = license.replace("https://", "http://"))))
        // A piece on another host is left out; none left, nothing to play.
        assertNull(PrimeNative.parse(message(mains = """[{"url":"https://example.com/a.mpd","startMs":0,"endMs":10}]""")))
        val one = PrimeNative.parse(message(mains = """[{"url":"https://example.com/a.mpd","startMs":0,"endMs":10},{"url":"$cdn.mpd","startMs":10,"endMs":20}]"""))!!
        assertEquals(1, one.pieces.size)
        assertNull(PrimeNative.parse("""{"type":"other"}"""))
        assertNull(PrimeNative.parse("not json"))
    }

    @Test
    fun theLicenceIsAmazonsJsonRequestAndAnswer() {
        val request = PrimeNative.parse(message())!!
        val body = JSONObject(PrimeNative.licenseBody(request, byteArrayOf(1, 2, 3)))
        assertEquals(true, body.getBoolean("includeHdcpTestKey"))
        assertEquals("ENV", body.getString("playbackEnvelope"))
        assertEquals("HAND", body.getString("sessionHandoffToken"))
        assertEquals("AQID", body.getString("licenseChallenge"))
        assertArrayEquals(byteArrayOf(4, 5, 6), PrimeNative.license("""{"widevineLicense":{"license":"BAUG","metadata":{}}}"""))
        assertThrows(IOException::class.java) { PrimeNative.license("""{"errorsByResource":{"Widevine2License":{"errorCode":"PRS.NoRights"}}}""") }
        assertThrows(IOException::class.java) { PrimeNative.license("<html>") }
    }
}
