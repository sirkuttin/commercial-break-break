package com.commercialbreakbreak.launcher

import android.view.KeyEvent
import com.commercialbreakbreak.launcher.BounceLimiter.Verdict
import com.commercialbreakbreak.launcher.HomeRules.Key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRulesTest {
    private val home = KeyEvent.KEYCODE_HOME
    private val down = KeyEvent.ACTION_DOWN
    private val up = KeyEvent.ACTION_UP

    private fun key(
        code: Int = home, action: Int = down, repeat: Int = 0, held: Long = 0, canceled: Boolean = false,
        active: Boolean = true, taken: Boolean = false,
    ) = HomeRules.key(code, action, repeat, held, 500, canceled, active, taken)

    @Test fun onlyNeededWithGooglesHomeAndNotOursOrFireTv() {
        assertTrue(HomeRules.needed(fireTv = false, stockHome = true, ourHomeIsDefault = false))
        assertFalse(HomeRules.needed(fireTv = true, stockHome = true, ourHomeIsDefault = false))
        assertFalse(HomeRules.needed(fireTv = false, stockHome = false, ourHomeIsDefault = false))
        assertFalse(HomeRules.needed(fireTv = false, stockHome = true, ourHomeIsDefault = true))
    }

    @Test fun findsOurServiceInTheEnabledList() {
        val service = "a.b.HomeButtonService"
        assertTrue(HomeRules.listed("x.y/x.y.S:a.b/a.b.HomeButtonService", "a.b", service))
        assertTrue(HomeRules.listed("a.b/.HomeButtonService", "a.b", service))
        assertFalse(HomeRules.listed("a.b/a.b.Other", "a.b", service))
        assertFalse(HomeRules.listed("a.bc/a.b.HomeButtonService", "a.b", service))
        assertFalse(HomeRules.listed(null, "a.b", service))
        assertFalse(HomeRules.listed("", "a.b", service))
    }

    @Test fun onlyTheStockHomeScreenItselfCounts() {
        val launcherx = "com.google.android.apps.tv.launcherx"
        val homes = setOf("$launcherx.home.HomeActivity")
        assertTrue(HomeRules.isStockHomeScreen(launcherx, "$launcherx.home.HomeActivity", homes))
        assertFalse(HomeRules.isStockHomeScreen(launcherx, "$launcherx.inputs.InputsActivity", homes))
        assertFalse(HomeRules.isStockHomeScreen(launcherx, "android.widget.FrameLayout", homes))
        assertFalse(HomeRules.isStockHomeScreen(launcherx, null, homes))
        assertFalse(HomeRules.isStockHomeScreen("com.android.tv.settings", "$launcherx.home.HomeActivity", homes))
    }

    @Test fun otherKeysAlwaysPass() {
        for (code in listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_TV_INPUT)) {
            assertEquals(Key.PASS, key(code = code))
            assertEquals(Key.PASS, key(code = code, action = up, taken = true))
        }
    }

    @Test fun shortPressOpensHomeOnRelease() {
        assertEquals(Key.SWALLOW, key())
        assertEquals(Key.SWALLOW, key(repeat = 1, taken = true))
        assertEquals(Key.OPEN_HOME, key(action = up, held = 120, taken = true))
    }

    @Test fun heldPressOpensSettings() {
        assertEquals(Key.OPEN_SETTINGS, key(action = up, held = 500, taken = true))
    }

    @Test fun canceledPressDoesNothing() {
        assertEquals(Key.SWALLOW, key(action = up, held = 100, canceled = true, taken = true))
    }

    @Test fun neverHalfAPress() {
        assertEquals(Key.PASS, key(active = false))
        assertEquals(Key.PASS, key(action = up, taken = false))
        assertEquals(Key.PASS, key(repeat = 3, taken = false))
        // Taken on the way down: still ours if it stops applying before the release.
        assertEquals(Key.OPEN_HOME, key(action = up, active = false, taken = true))
    }

    @Test fun limiterIgnoresDoubledEvents() {
        val limiter = BounceLimiter()
        assertEquals(Verdict.GO, limiter.ask(1_000))
        assertEquals(Verdict.TOO_SOON, limiter.ask(1_300))
        assertEquals(400L, limiter.wait(1_300)) // look again then
        assertEquals(Verdict.GO, limiter.ask(1_700))
        assertEquals(0L, limiter.wait(5_000))
    }

    @Test fun limiterGivesUpAfterQuickBouncesThenTriesAgain() {
        val limiter = BounceLimiter()
        for (i in 0 until 6) assertEquals(Verdict.GO, limiter.ask(1_000L + i * 1_000))
        assertEquals(Verdict.GIVE_UP, limiter.ask(7_000))
        assertEquals(Verdict.PAUSED, limiter.ask(8_000))
        assertEquals(Verdict.PAUSED, limiter.ask(21_999))
        assertEquals(Verdict.GO, limiter.ask(22_000))
    }

    @Test fun limiterLetsOrdinaryUseThrough() {
        val limiter = BounceLimiter()
        for (i in 0 until 30) assertEquals(Verdict.GO, limiter.ask(i * 3_000L))
    }
}
