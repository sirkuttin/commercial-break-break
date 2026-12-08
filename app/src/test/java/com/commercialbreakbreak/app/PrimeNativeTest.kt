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
        |"position":1700.4,"license":"$licenseUrl","envelope":"ENV","handoff":"HAND","mains":$mains,"full":3248000,
        |"subtitles":[{"url":"https://cf-timedtext.aux.pv-cdn.net/a/en.ttml2","language":"en-us","name":"English [CC]"},
        |{"url":"https://example.com/de.ttml2","language":"de-de","name":"Deutsch"}]}""".trimMargin()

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
        // Subtitles only from Amazon's CDN.
        assertEquals(listOf(PlayerSubtitle("https://cf-timedtext.aux.pv-cdn.net/a/en.ttml2", "en-us", "English [CC]")), request.subtitles)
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

    @Test
    fun theWatchProgressSessionIsTheWebsites() {
        assertEquals(
            "https://atv-ps.primevideo.com/cdp/playback/pes/UpdateSession?deviceID=d&deviceTypeID=AOAGZA014O5RE&marketplaceID=M&firmware=1&version=1",
            PrimeNative.sessionUrl("https://atv-ps.primevideo.com/playback/drm-vod/GetWidevineLicense?deviceID=d&deviceTypeID=AOAGZA014O5RE&marketplaceID=M&firmware=1&titleId=amzn1.dv.gti.x&nerid=n", "UpdateSession"),
        )
        val info = PrimeNative.streamInfo("PAUSE", 66, 1_796_708_866_542)
        assertEquals("PAUSE", info.getString("eventType"))
        assertEquals("2026-12-08T05:47:46.542Z", info.getString("streamUpdateTime"))
        assertEquals("PT66S", info.getJSONObject("vodProgressInfo").getString("currentProgressTime"))
        assertEquals("ISO8601DURATION", info.getJSONObject("vodProgressInfo").getString("timeFormat"))
    }

    // A piece's manifest as Amazon's look (shortened): byte ranges of the title's files, Amazon's own
    // SegmentDurations after the Representations.
    private fun piece(seconds: String, ranges: List<String>, durations: String, audioRanges: List<String>, audioDurations: String) =
        """<?xml version="1.0"?><MPD xmlns="urn:mpeg:dash:schema:mpd:2011" mediaPresentationDuration="PT$seconds"><Period duration="PT$seconds">""" +
            """<AdaptationSet contentType="video"><ContentProtection value="cenc"/>""" +
            """<Representation id="video=150000" bandwidth="150000"><BaseURL>t_video_1.mp4</BaseURL><SegmentList duration="384000" timescale="96000"><Initialization range="0-99"/>""" +
            ranges.joinToString("") { """<SegmentURL mediaRange="$it"/>""" } + """</SegmentList></Representation>""" +
            """<Representation id="video=300000" bandwidth="300000"><BaseURL>t_video_2.mp4</BaseURL><SegmentList duration="384000" timescale="96000"><Initialization range="0-99"/>""" +
            ranges.joinToString("") { """<SegmentURL mediaRange="$it"/>""" } + """</SegmentList></Representation>""" +
            """<SegmentDurations timescale="96000">$durations</SegmentDurations></AdaptationSet>""" +
            """<AdaptationSet contentType="audio" lang="en"><Representation id="audio=64000" bandwidth="64000"><BaseURL>t_audio.mp4</BaseURL><SegmentList duration="96000" timescale="48000"><Initialization range="0-50"/>""" +
            audioRanges.joinToString("") { """<SegmentURL mediaRange="$it"/>""" } + """</SegmentList></Representation>""" +
            """<SegmentDurations timescale="48000">$audioDurations</SegmentDurations></AdaptationSet>""" +
            """<AdaptationSet contentType="audio" lang="en"><Representation id="audio=20000" bandwidth="20000"><BaseURL>t_he.mp4</BaseURL></Representation></AdaptationSet></Period></MPD>"""

    @Test
    fun aTitlesPiecesBecomeOneManifestInTheTitlesTime() {
        val pieces = listOf(
            PrimeNative.Piece("$cdn-1.mpd", 0, 7_500),
            PrimeNative.Piece("$cdn-2.mpd", 7_500, 10_000),
        )
        val merged = PrimeNative.merge(pieces, listOf(
            piece("7.500S", listOf("100-199", "200-299"), """<S d="384000"/><S d="336000"/>""", listOf("51-60", "61-70", "71-80"), """<S d="96000" r="1"/><S d="168000"/>"""),
            piece("2.500S", listOf("300-399"), """<S d="240000"/>""", listOf("81-90"), """<S d="120000"/>"""),
        ))
        // One Period, the whole title long.
        assertEquals(1, Regex("<Period\\b").findAll(merged).count())
        assertEquals(true, merged.contains("""<Period duration="PT10.000S">"""))
        assertEquals(true, merged.contains("""mediaPresentationDuration="PT10.000S""""))
        // Each AdaptationSet: the times of all segments, each piece starting at its place in the title.
        assertEquals(true, merged.contains("""<SegmentList timescale="96000"><SegmentTimeline><S t="0" d="384000"/><S d="336000"/><S t="720000" d="240000"/></SegmentTimeline></SegmentList><Representation id="video=150000""""))
        assertEquals(true, merged.contains("""<SegmentList timescale="48000"><SegmentTimeline><S t="0" d="96000" r="1"/><S d="168000"/><S t="360000" d="120000"/></SegmentTimeline></SegmentList><Representation id="audio=64000""""))
        // Each Representation: the first piece's file and initialization, every piece's segments.
        assertEquals(true, merged.contains("""<BaseURL>t_video_2.mp4</BaseURL><SegmentList><Initialization range="0-99"/><SegmentURL mediaRange="100-199"/><SegmentURL mediaRange="200-299"/><SegmentURL mediaRange="300-399"/></SegmentList>"""))
        assertEquals(true, merged.contains("""<SegmentList><Initialization range="0-50"/><SegmentURL mediaRange="51-60"/><SegmentURL mediaRange="61-70"/><SegmentURL mediaRange="71-80"/><SegmentURL mediaRange="81-90"/></SegmentList>"""))
        assertEquals(false, merged.contains("SegmentDurations"))
        // Of each audio track only its best version.
        assertEquals(2, Regex("<AdaptationSet\\b").findAll(merged).count())
        assertEquals(false, merged.contains("t_he.mp4"))
        assertEquals(true, merged.contains("""<ContentProtection value="cenc"/>"""))
        // Pieces that don't match up aren't merged.
        assertThrows(IOException::class.java) {
            PrimeNative.merge(pieces, listOf(
                piece("7.500S", listOf("100-199"), """<S d="384000"/>""", listOf("51-60"), """<S d="96000"/>"""),
                piece("2.500S", listOf("300-399"), """<S d="240000"/>""", listOf("81-90"), """<S d="120000"/>""").replace("t_audio.mp4", "other.mp4"),
            ))
        }
    }
}
