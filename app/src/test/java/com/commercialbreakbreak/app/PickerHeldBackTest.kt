package com.commercialbreakbreak.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Back held down in a service that leaves on its first Back: what reaches the picker is not the picker's to act on. */
class PickerHeldBackTest {

    @Test
    fun aBackThatWentDownBeforeThePickerHadTheFocusIsLeftOver() {
        // Its repeats and its release carry the first press's down time.
        assertTrue(PickerActivity.pressedBefore(downTime = 1_000, focusedAt = 1_700))
    }

    @Test
    fun aBackPressedWithThePickerOnScreenCounts() {
        assertFalse(PickerActivity.pressedBefore(downTime = 2_500, focusedAt = 1_700))
        assertFalse(PickerActivity.pressedBefore(downTime = 1_700, focusedAt = 1_700))
    }
}
