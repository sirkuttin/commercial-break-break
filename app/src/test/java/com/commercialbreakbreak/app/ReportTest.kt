package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class ReportTest {

    // ---- Redaction ----

    @Test
    fun emailsTokensAndCookiesGo() {
        val line = Redact.line("signed in as jane.doe@example.com with Bearer abc.def-123 cookies CBS_COM=xyz; other=1")
        assertFalse(line.contains("jane"))
        assertFalse(line.contains("abc.def"))
        assertFalse(line.contains("CBS_COM=xyz"))
        assertTrue(line.contains("<email>"))
        assertTrue(line.contains("Bearer <token>"))
        val jwt = Redact.line("session eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0In0.c2lnbmF0dXJl ok")
        assertEquals("session <token> ok", jwt)
    }

    @Test
    fun addressesLoseQueriesAndIds() {
        assertEquals("https://www.paramountplus.com/apps-api/v3.0/lg/content/playability.json?…",
            Redact.url("https://www.paramountplus.com/apps-api/v3.0/lg/content/playability.json?at=SECRET&contentId=kIDlVhoF0qb18G4ugh0_holK_mxEhBY5"))
        assertEquals("https://www.paramountplus.com/shows/video/<id>/", Redact.url("https://www.paramountplus.com/shows/video/kIDlVhoF0qb18G4ugh0_holK_mxEhBY5/"))
        assertEquals("https://ipv4.pluto.tv/apps-api/playout/v2/stitch/dash/episode/<id>/main.mpd?…",
            Redact.url("https://ipv4.pluto.tv/apps-api/playout/v2/stitch/dash/episode/60f5f9fe0bb675001324c3ee/main.mpd?jwt=x"))
        val line = Redact.line("CB2: blocked https://securepubads.g.doubleclick.net/gampad/ads?iu=/123&cust_params=abc")
        assertEquals("CB2: blocked https://securepubads.g.doubleclick.net/gampad/ads?…", line)
    }

    @Test
    fun idsAndKeyValuesGo() {
        assertEquals("hand-over from pluto: <id>, page start 370", Redact.line("hand-over from pluto: 60f5f9fe0bb675001324c3ee, page start 370"))
        assertEquals("playing <id> as androidtv token", Redact.line("playing kIDlVhoF0qb18G4ugh0_holK_mxEhBY5 as androidtv token"))
        assertEquals("userid=<redacted>&medtime=10", Redact.line("userid=318541504082&medtime=10"))
        assertEquals("""{"deviceId":"<redacted>","x":1}""", Redact.line("""{"deviceId":"6c3e2dbb-93d4","x":1}"""))
        assertEquals("device <id>", Redact.line("device 6c3e2dbb-93d4-4869-8a25-a3b64fdc8216"))
        assertEquals("CB2 sponsorblock <id>: sponsor", Redact.line("CB2 sponsorblock dQw4w9WgXcQ: sponsor"))
        assertEquals("user <n>", Redact.line("user 452803554016"))
        // What a report needs stays: error codes, sizes, seconds.
        assertEquals("error code: 3304, 1920x1080, from 268 s", Redact.line("error code: 3304, 1920x1080, from 268 s"))
    }

    @Test
    fun watchedTitlesBecomeServiceAndKind() {
        Redact.title("pluto", PlayerTitle("60f5f9fe0bb675001324c3ee", "The New Housekeeper", "The Andy Griffith Show", "1", "1", "1550011"))
        assertEquals("next: <pluto series> S1 E1 · <pluto episode>", Redact.line("next: The Andy Griffith Show S1 E1 · The New Housekeeper"))
        Redact.title("paramount", PlayerTitle("abc", "Scary Movie"))
        assertEquals("started <paramount film>", Redact.line("started scary movie"))
    }

    // ---- The rolling log ----

    @Test
    fun pruningKeepsTheLast30MinutesWithinTheCap() {
        val now = 10_000_000L
        val lines = listOf(
            ReportLog.Line(now - ReportLog.WINDOW_MS - 1, "too old"),
            ReportLog.Line(now - 60_000, "a".repeat(10)),
            ReportLog.Line(now - 30_000, "b".repeat(10)),
            ReportLog.Line(now, "c".repeat(10)),
        )
        assertEquals(listOf("a".repeat(10), "b".repeat(10), "c".repeat(10)), ReportLog.prune(lines, now, ReportLog.WINDOW_MS, 1000).map { it.text })
        assertEquals("the newest kept", listOf("b".repeat(10), "c".repeat(10)), ReportLog.prune(lines, now, ReportLog.WINDOW_MS, 22).map { it.text })
        assertEquals("c", ReportLog.tail(listOf("a", "b", "c"), 2))
        assertEquals("b\nc", ReportLog.tail(listOf("a", "b", "c"), 4))
    }

    @Test
    fun onlyTheAppsOwnLinesAreKept() {
        assertTrue(ReportLog.keep("CB2player", "x"))
        assertFalse(ReportLog.keep("chromium", "x"))
        assertTrue(ReportLog.keep("CB2Console", "CB2 youtube: removed 2 ad item(s)"))
        assertFalse("the services' own console lines", ReportLog.keep("CB2Console", "Welcome back, Jane"))
    }

    @Test
    fun theAppsLoggingCallsFillTheLogWithoutLogcat() {
        // No logcat in a unit test (and none reliably in some release builds): the lines must come
        // from the logging calls themselves, redacted, with the services' console lines left out.
        Cb2Log.i("CB2player", "hand-over from pluto: 60f5f9fe0bb675001324c3ee, page start 0")
        Cb2Log.w("CB2report", "relay failed", RuntimeException("HTTP 502"))
        Cb2Log.i("CB2Console", "Welcome back, Jane")
        Cb2Log.i("CB2Console", "CB2 pluto-native: app says done")
        Cb2Log.i("chromium", "not ours")
        val log = ReportLog.text()
        assertTrue(log, log.contains(" I CB2player: hand-over from pluto: <id>, page start 0"))
        assertTrue(log, log.contains(" W CB2report: relay failed: java.lang.RuntimeException: HTTP 502"))
        assertTrue(log, log.contains(" I CB2Console: CB2 pluto-native: app says done"))
        assertFalse(log.contains("60f5f9fe0bb675001324c3ee"))
        assertFalse(log.contains("Jane"))
        assertFalse(log.contains("not ours"))
        assertTrue("text, not a line count", log.lines().size >= 3)
    }

    // ---- The prefilled GitHub issue ----

    private fun report(logLines: Int) = Report(
        kind = "bug",
        title = "Pluto won't start",
        body = "Pluto won't start\n\n**Device**\n- App: 0.8.1\n\n**Services and settings that are on**\n- Pluto TV: Remove ads\n\n**Ad blocking: last acted**\n- pluto.ads: never",
        labels = listOf("report", "tv", "pluto", "v0.8.1"),
        log = (1..logLines).joinToString("\n") { "11-29 21:23:08.576 I CB2player: line $it with some words in it" },
        version = "0.8.1",
    )

    @Test
    fun theLinkFitsAndKeepsTheNewestLines() {
        val link = Report.issueLink(report(2000), 7000)
        assertTrue(link.url.length <= 7000)
        assertTrue(link.shortened)
        assertTrue(link.url.startsWith("https://github.com/sirkuttin/commercial-break-break/issues/new?title="))
        assertTrue(link.url.contains("&labels=report%2Ctv%2Cpluto%2Cv0.8.1&body="))
        val body = URLDecoder.decode(link.url.substringAfter("&body="), "UTF-8")
        assertEquals(link.body, body)
        assertTrue(body.contains("line 2000 with"))
        assertFalse(body.contains("line 1 with"))
        assertTrue(body.contains("**Device**"))
    }

    @Test
    fun aShortReportIsNotShortened() {
        val link = Report.issueLink(report(5), 7000)
        assertFalse(link.shortened)
        assertTrue(link.body.contains("line 1 with"))
    }

    @Test
    fun aTinyLinkDropsTheLeastImportantPartsFirst() {
        val link = Report.issueLink(report(50), 330)
        assertTrue(link.url.length <= 330)
        assertTrue(link.shortened)
        assertTrue(link.body.contains("Pluto won't start"))
        assertFalse(link.body.contains("Ad blocking"))
    }

    @Test
    fun theRelayGetsTheWorkersFields() {
        val json = org.json.JSONObject(report(3).relayJson())
        assertEquals("commercial-break-break", json.getString("app"))
        assertEquals("0.8.1", json.getString("version"))
        assertEquals("bug", json.getString("kind"))
        assertEquals("Pluto won't start", json.getString("title"))
        assertEquals(4, json.getJSONArray("labels").length())
        assertTrue(json.getString("log").contains("line 3 with"))
        assertTrue(json.getString("body").startsWith("Pluto won't start"))
    }
}