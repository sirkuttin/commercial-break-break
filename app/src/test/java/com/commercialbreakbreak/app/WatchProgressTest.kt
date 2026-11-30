package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchProgressTest {

    @Test
    fun accountOfTheMainProfileIsProfileZero() {
        val answer = """{"success":true,"isLoggedIn":true,"userId":452803554016,
            "activeProfile":{"id":452800274016,"userId":452803554016,"isMasterProfile":true}}"""
        assertEquals(WatchProgress.Account("452803554016", "0"), WatchProgress.parseAccount(answer))
    }

    @Test
    fun anotherProfileGoesByItsId() {
        val answer = """{"isLoggedIn":true,"activeProfile":{"id":77,"userId":318541504082,"isMasterProfile":false}}"""
        assertEquals(WatchProgress.Account("318541504082", "77"), WatchProgress.parseAccount(answer))
    }

    @Test
    fun signedOutHasNoAccount() {
        assertNull(WatchProgress.parseAccount("""{"isLoggedIn":false,"userId":5}"""))
        assertNull(WatchProgress.parseAccount("""{"success":true}"""))
        assertNull(WatchProgress.parseAccount("not json"))
    }

    @Test
    fun beaconAsThePagesSendIt() {
        val account = WatchProgress.Account("318541504082", "0")
        val url = WatchProgress.beaconUrl(WatchProgress.PARAMOUNT, "kIDlVhoF0qb18G4ugh0_holK_mxEhBY5", account, "1796011556592", 210, 1796011613014)
        assertEquals(
            "https://sparrow.paramountplus.com/streamer/v1.0/ingest/beacon.json?contentid=kIDlVhoF0qb18G4ugh0_holK_mxEhBY5" +
                "&userid=318541504082&siteid=164&sessionid=1796011556592&platformName=androidtv&platform=androidtv&premium=true" +
                "&affiliate=false&profileid=0&medtime=210&ts=1796011613014",
            url,
        )
        val pluto = WatchProgress.beaconUrl(WatchProgress.PLUTO, "60f5f9fe0bb675001324c3ee", account, "a-b", 306, 1)
        assertTrue(pluto.startsWith("https://sparrow.pluto.tv/streamer/v1.0/ingest/beacon.json?contentid=60f5f9fe0bb675001324c3ee&"))
        assertTrue(pluto.contains("&premium=false&profileid=0&medtime=306&ts=1"))
        assertFalse(pluto.contains("affiliate"))
    }

    @Test
    fun scheduleSendsEveryIntervalAndAtOnceOnAPause() {
        val schedule = WatchProgress.Schedule(10_000)
        assertFalse("nothing before the first second", schedule.due("a", 0, 0, force = true))
        assertTrue(schedule.due("a", 5, 1_000, force = false))
        assertFalse("too soon", schedule.due("a", 9, 5_000, force = false))
        assertTrue("a pause goes at once", schedule.due("a", 9, 5_100, force = true))
        assertFalse("never the same place twice", schedule.due("a", 9, 30_000, force = true))
        assertTrue(schedule.due("a", 30, 30_000, force = false))
        assertTrue("a new title at once", schedule.due("b", 3, 30_500, force = false))
    }
}
