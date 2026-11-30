package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerFailuresTest {

    private val day = PlayerFailures.PAUSE_MS

    @Test
    fun threeHandBacksInARowPauseThePlayerForADay() {
        var record = PlayerFailures.Record()
        record = record.failed(1_000)
        record = record.failed(2_000)
        assertFalse("two aren't enough", record.paused(2_000))
        record = record.failed(3_000)
        assertTrue(record.paused(3_000))
        assertTrue(record.paused(3_000 + day - 1))
        assertFalse("a day later it tries again", record.paused(3_000 + day))
        assertEquals("the count starts again", 0, record.inARow)
        assertFalse("the user is yet to be told", record.told)
    }

    @Test
    fun aTitleThatPlaysStartsAfresh() {
        val record = PlayerFailures.Record().failed(1).failed(2).succeeded().failed(3).failed(4)
        assertFalse(record.paused(5))
        assertEquals(2, record.inARow)
    }

    @Test
    fun theModsThatResetItAreThePlayerSettings() {
        assertEquals(setOf("pluto.nativePlayer", "paramount.tvPlayer", "paramount.nativePlayer"), PlayerFailures.MODS)
    }
}
