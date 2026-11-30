package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** Down from a picker tile: the bottom button nearest it across the screen. */
class PickerFocusTest {

    // Middles of "Choose services", "Check for updates" and "Controller" (any unit, left to right).
    private val buttons = listOf(140, 400, 610)

    @Test
    fun eachTileGoesToTheButtonBelowIt() {
        // Four tiles: the first two over "Choose services" and "Check for updates", the last two nearer "Controller".
        assertEquals(listOf(0, 1, 2, 2), listOf(130, 350, 570, 790).map { PickerActivity.nearest(it, buttons) })
        // One tile, at the left: the first button.
        assertEquals(0, PickerActivity.nearest(130, buttons))
    }

    @Test
    fun aTieGoesLeft() {
        assertEquals(0, PickerActivity.nearest(270, buttons))
    }
}
