package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The public settings entry's one extra, "service": only a known id, exactly as written. */
class SettingsEntryTest {

    private val known = listOf("tubi", "youtube", "pluto", "paramount", "controller")

    @Test
    fun aKnownIdIsTaken() {
        assertEquals("youtube", SettingsActivity.accept("youtube", known))
        assertEquals("controller", SettingsActivity.accept("controller", known))
    }

    @Test
    fun anythingElseIsIgnored() {
        for (raw in listOf(null, "", "YouTube", " youtube", "youtube/", "../youtube", "spotify", "https://example.com", "cb2://settings/youtube")) {
            assertNull(raw, SettingsActivity.accept(raw, known))
        }
    }
}
