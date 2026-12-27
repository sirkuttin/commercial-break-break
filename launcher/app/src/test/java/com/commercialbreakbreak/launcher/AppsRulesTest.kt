package com.commercialbreakbreak.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Favorites, the Apps row's order, hiding and Commercial Break²'s services. */
class AppsRulesTest {
    private class App(val key: String, val tv: Boolean = true, val game: Boolean = false, val system: Boolean = false)

    private val tubi = "${Apps.CB2}/.TubiCB2"
    private val youtube = "${Apps.CB2}/.YouTubeCB2"
    private val pluto = "${Apps.CB2}/.PlutoCB2"
    private val netflix = "com.netflix/.Main"

    private fun sorted(vararg apps: App) =
        AppRules.sortedRow(apps.toList(), { AppRules.rowGroup(it.tv, it.game, it.system) }, { it.key }).map { it.key }

    @Test fun appsRowGroupsThenNames() {
        assertEquals(
            listOf("b", "C", "a-system", "a-game", "a-phone"),
            sorted(App("a-phone", tv = false), App("C"), App("a-game", game = true), App("a-system", system = true), App("b")),
        )
    }

    @Test fun phoneBeatsGameAndGameBeatsSystem() {
        assertEquals(3, AppRules.rowGroup(tv = false, game = true, system = true))
        assertEquals(2, AppRules.rowGroup(tv = true, game = true, system = true))
    }

    @Test fun savedOrderThenTheRestSorted() {
        val shown = listOf("a", "b", "c", "d")
        assertEquals(listOf("c", "a", "b", "d"), AppRules.arranged(listOf("c", "gone", "a"), shown) { it })
        assertEquals(shown, AppRules.arranged(emptyList(), shown) { it })
    }

    @Test fun moving() {
        val list = listOf("a", "b", "c")
        assertEquals(listOf("b", "a", "c"), AppRules.moved(list, "a", 1))
        assertEquals(listOf("a", "c", "b"), AppRules.moved(list, "c", -1))
        assertNull(AppRules.moved(list, "a", -1))
        assertNull(AppRules.moved(list, "c", 1))
        assertNull(AppRules.moved(list, "x", 1))
    }

    @Test fun packageOfAKey() {
        assertEquals("com.netflix", AppRules.packageOf(netflix))
        assertNull(AppRules.packageOf("com.netflix"))
        assertNull(AppRules.packageOf("com.netflix/"))
    }

    @Test fun hidingTakesAllOfAPackageOutOfTheOrder() {
        val order = listOf(netflix, "com.netflix/.Other", "com.netflix.kids/.Main")
        assertEquals(listOf("com.netflix.kids/.Main"), AppRules.without(order, "com.netflix"))
    }

    @Test fun serviceKeysAreCommercialBreaks() {
        assertEquals(Apps.CB2, AppRules.packageOf(tubi))
        assertFalse(AppRules.packageOf(netflix) == Apps.CB2)
        assertFalse(AppRules.packageOf("${Apps.CB2}.test/.TubiCB2") == Apps.CB2)
    }

    @Test fun addingAndRemovingFavorites() {
        assertEquals(listOf("a", "b"), AppRules.withFavorite(listOf("a"), "b", true))
        assertEquals(listOf("b", "a"), AppRules.withFavorite(listOf("a", "b"), "a", true))
        assertEquals(listOf("b"), AppRules.withFavorite(listOf("a", "b"), "a", false))
    }

    @Test fun firstServicesGoInFrontInOrder() {
        val added = AppRules.withNewServices(listOf(tubi, youtube), emptySet(), emptySet(), listOf(netflix))!!
        assertEquals(listOf(tubi, youtube, netflix), added.favorites)
        assertEquals(setOf(tubi, youtube), added.seen)
        assertTrue(added.changed)
    }

    @Test fun aLaterServiceGoesAtTheEnd() {
        val added = AppRules.withNewServices(listOf(tubi, pluto), setOf(tubi), emptySet(), listOf(netflix))!!
        assertEquals(listOf(netflix, pluto), added.favorites)
        assertEquals(setOf(tubi, pluto), added.seen)
    }

    @Test fun seenAndDeclinedServicesStayOut() {
        assertNull(AppRules.withNewServices(listOf(tubi), setOf(tubi), emptySet(), emptyList()))
        assertNull(AppRules.withNewServices(listOf(tubi), emptySet(), setOf(tubi), emptyList()))
        val added = AppRules.withNewServices(listOf(tubi, youtube), emptySet(), setOf(tubi), emptyList())!!
        assertEquals(listOf(youtube), added.favorites)
        // A declined one isn't marked seen.
        assertEquals(setOf(youtube), added.seen)
    }

    @Test fun aServiceAlreadyFavoriteIsOnlyMarkedSeen() {
        val added = AppRules.withNewServices(listOf(tubi), emptySet(), emptySet(), listOf(netflix, tubi))!!
        assertEquals(listOf(netflix, tubi), added.favorites)
        assertEquals(setOf(tubi), added.seen)
        assertFalse(added.changed)
    }
}
