package com.commercialbreakbreak.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupTest {

    @Test
    fun countsWhatIsLeft() {
        assertEquals(3, SetupRules.thingsLeft(homeLeft = true, cb2Installed = false, nowPlayingOn = false))
        assertEquals(2, SetupRules.thingsLeft(homeLeft = false, cb2Installed = false, nowPlayingOn = false))
        assertEquals(0, SetupRules.thingsLeft(homeLeft = false, cb2Installed = true, nowPlayingOn = true))
    }

    @Test
    fun homeIsLeftWhileItCanBeChosenAndHasNotBeenTried() {
        assertTrue(SetupRules.homeLeft(isHome = false, canChooseHome = true, triedHome = false))
    }

    @Test
    fun homeIsNotLeftOnceTheLauncherIsHome() {
        assertFalse(SetupRules.homeLeft(isHome = true, canChooseHome = true, triedHome = false))
        // Became home after an earlier try, or on a TV with no screen for it (chosen some other way).
        assertFalse(SetupRules.homeLeft(isHome = true, canChooseHome = true, triedHome = true))
        assertFalse(SetupRules.homeLeft(isHome = true, canChooseHome = false, triedHome = false))
    }

    @Test
    fun homeIsNotLeftWhereTheTvOffersNoChoice() {
        assertFalse(SetupRules.homeLeft(isHome = false, canChooseHome = false, triedHome = false))
    }

    @Test
    fun homeIsNotLeftAfterTryingWithoutSuccess() {
        assertFalse(SetupRules.homeLeft(isHome = false, canChooseHome = true, triedHome = true))
    }

    @Test
    fun aHomeScreenWithPriorityMakesTheChoiceCountForNothing() {
        assertFalse(SetupRules.choiceCounts(others = listOf(2, -1000))) // Google's, and Android's fallback
        assertTrue(SetupRules.choiceCounts(others = listOf(0, -1000)))
        assertTrue(SetupRules.choiceCounts(others = emptyList()))
    }

    @Test
    fun saysWhatIsLeft() {
        assertEquals("1 thing left", SetupRules.leftText(1))
        assertEquals("2 things left", SetupRules.leftText(2))
    }

    @Test
    fun nothingSavedAndNeverUpdatedIsFresh() {
        assertTrue(SetupRules.freshInstall(hasSavedPreferences = false, firstInstallTime = 100, lastUpdateTime = 100))
    }

    @Test
    fun savedPreferencesOrAnUpdateIsNotFresh() {
        assertFalse(SetupRules.freshInstall(hasSavedPreferences = true, firstInstallTime = 100, lastUpdateTime = 100))
        assertFalse(SetupRules.freshInstall(hasSavedPreferences = true, firstInstallTime = 100, lastUpdateTime = 200))
        assertFalse(SetupRules.freshInstall(hasSavedPreferences = false, firstInstallTime = 100, lastUpdateTime = 200))
    }

    @Test
    fun showsByItselfOnlyOnceAndOnlyWhenFresh() {
        assertTrue(SetupRules.showByItself(decided = false, fresh = true))
        assertFalse(SetupRules.showByItself(decided = true, fresh = true))
        assertFalse(SetupRules.showByItself(decided = false, fresh = false))
    }
}
