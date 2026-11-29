package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which glyphs a controller gets, from its ids and name (real pads other than the Shield's aren't at hand). */
class PadFamilyTest {

    @Test
    fun familiesFromIds() {
        assertEquals(PadFamily.XBOX, PadFamily.of(0x045E, 0x0B13, "Xbox Wireless Controller"))
        assertEquals(PadFamily.STANDARD, PadFamily.of(0x0955, 0x7214, "NVIDIA Controller v01.04"))
        assertEquals(PadFamily.DUALSENSE, PadFamily.of(0x054C, 0x0CE6, "Wireless Controller"))
        assertEquals(PadFamily.DUALSENSE, PadFamily.of(0x054C, 0x0DF2, "DualSense Edge Wireless Controller"))
        assertEquals(PadFamily.DUALSHOCK, PadFamily.of(0x054C, 0x09CC, "Wireless Controller"))
        assertEquals(PadFamily.NINTENDO, PadFamily.of(0x057E, 0x2009, "Pro Controller"))
        assertEquals(PadFamily.NINTENDO, PadFamily.of(0x057E, 0x2007, "Joy-Con (R)"))
    }

    @Test
    fun familiesFromNames() {
        assertEquals(PadFamily.NINTENDO, PadFamily.of(0x20D6, 0xA711, "PowerA Core Plus Wired Controller for Nintendo Switch"))
        assertEquals(PadFamily.NINTENDO, PadFamily.of(0x0F0D, 0x00C1, "HORIPAD for Nintendo Switch"))
        assertEquals(PadFamily.XBOX, PadFamily.of(0x24C6, 0x581A, "Xbox One wired controller (PowerA)"))
        assertEquals(PadFamily.DUALSHOCK, PadFamily.of(0x1234, 0x0001, "DualShock 4 compatible"))
        // adb's virtual controller, and anything unknown: Xbox-style letters.
        assertEquals(PadFamily.STANDARD, PadFamily.of(0, 0, "Virtual"))
        assertEquals(PadFamily.STANDARD, PadFamily.of(0x2DC8, 0x6001, "8BitDo SN30 Pro"))
    }

    @Test
    fun nintendoLabelsArePrintedLetters() {
        // Android's BUTTON_A is the bottom button, which Nintendo prints "B" (and so on round the diamond).
        assertEquals("B", PadFamily.NINTENDO.label(PadKey.A))
        assertEquals("A", PadFamily.NINTENDO.label(PadKey.B))
        assertEquals("Y", PadFamily.NINTENDO.label(PadKey.X))
        assertEquals("X", PadFamily.NINTENDO.label(PadKey.Y))
        assertEquals("+", PadFamily.NINTENDO.label(PadKey.START))
        assertEquals("−", PadFamily.NINTENDO.label(PadKey.SELECT))
        assertEquals("A", PadFamily.XBOX.label(PadKey.A))
        assertEquals("Menu", PadFamily.XBOX.label(PadKey.START))
        assertEquals("View", PadFamily.XBOX.label(PadKey.SELECT))
        assertEquals("Create", PadFamily.DUALSENSE.label(PadKey.SELECT))
        assertEquals("Share", PadFamily.DUALSHOCK.label(PadKey.SELECT))
        assertEquals("Options", PadFamily.DUALSHOCK.label(PadKey.START))
    }

    @Test
    fun chosenButtonStyle() {
        // Automatic: as detected. A chosen style wins, keeping the detected pad where it is of that kind.
        for (detected in PadFamily.entries) assertEquals(detected, ControllerSettings.family(ControllerSettings.AUTO, detected))
        assertEquals(PadFamily.STANDARD, ControllerSettings.family(ControllerSettings.STANDARD, PadFamily.NINTENDO))
        assertEquals(PadFamily.XBOX, ControllerSettings.family(ControllerSettings.STANDARD, PadFamily.XBOX))
        assertEquals(PadFamily.DUALSENSE, ControllerSettings.family(ControllerSettings.PLAYSTATION, PadFamily.STANDARD))
        assertEquals(PadFamily.DUALSHOCK, ControllerSettings.family(ControllerSettings.PLAYSTATION, PadFamily.DUALSHOCK))
        assertEquals(PadFamily.NINTENDO, ControllerSettings.family(ControllerSettings.NINTENDO, PadFamily.STANDARD))
        assertEquals(PadFamily.NINTENDO, ControllerSettings.family(ControllerSettings.NINTENDO, PadFamily.DUALSENSE))
    }
}
