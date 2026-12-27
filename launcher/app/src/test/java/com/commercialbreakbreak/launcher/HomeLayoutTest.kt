package com.commercialbreakbreak.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [HomeLayout] on the 960 × 540 dp screen, in dp. */
class HomeLayoutTest {

    private val width = 960
    private val height = 540
    private val margin = HomeSizes.MARGIN
    private val banner = HomeSizes.BANNER_WIDTH
    private val tile = HomeSizes.SQUARE // every row's tiles are 92 high
    private val pitch = HomeSizes.TITLE_SPACE + tile + HomeSizes.NAME_SPACE
    private val window = HomeLayout.windowArea(width, height, CornerWindow.WIDTH, CornerWindow.HEIGHT,
        CornerWindow.RIGHT, CornerWindow.BOTTOM)

    private fun tilesTop(row: Int, message: Boolean = false) =
        HomeSizes.firstTitle(message) + HomeSizes.TITLE_SPACE + row * pitch

    private fun scroll(row: Int, message: Boolean = false, most: Int = 1000) =
        HomeLayout.pageScroll(tilesTop(row, message), tile, 5, height, HomeSizes.FOCUSED_ROW, most)

    private fun left(index: Int) = margin + index * (banner + HomeSizes.GAP)

    private fun rowScroll(current: Int, index: Int, count: Int, covered: Boolean): Int {
        val limit = HomeLayout.tileLimit(width, margin, window.takeIf { covered }, banner, CornerWindow.CLEARANCE)
        return HomeLayout.rowScroll(current, left(index), banner, left(count - 1) + banner, margin, limit)
    }

    @Test fun threeRowsFitOnTheFirstScreen() {
        assertEquals(146, pitch)
        assertTrue(tilesTop(2) + tile <= 514)
        (0..2).forEach { assertEquals(0, scroll(it)) }
    }

    @Test fun aRowThatDoesNotFitSitsAt246() {
        assertEquals(tilesTop(3) - 246, scroll(3))
        assertEquals(tilesTop(2, message = true) - 246, scroll(2, message = true))
    }

    @Test fun thePageNeverScrollsPastItsEnd() {
        assertEquals(50, scroll(3, most = 50))
        assertEquals(0, scroll(3, most = -10))
    }

    @Test fun nameStartsAtTheTilesLeftEdge() {
        assertEquals(NamePlace(398, 100), HomeLayout.namePlace(398, 130, 16, 100, width - margin))
    }

    @Test fun nameNeverOverlapsTheTitle() {
        for (tileLeft in -200..960 step 7) for (nameWidth in listOf(20, 200, 700, 2000)) {
            val place = HomeLayout.namePlace(tileLeft, 200, 16, nameWidth, width - margin)
            assertTrue(place.left >= 216)
            assertTrue(place.left + place.width <= width - margin)
        }
    }

    @Test fun nameMovesLeftToStayInsideTheMargin() {
        assertEquals(NamePlace(714, 200), HomeLayout.namePlace(750, 130, 16, 200, width - margin))
    }

    @Test fun tooLongANameIsCut() {
        assertEquals(NamePlace(146, 768), HomeLayout.namePlace(398, 130, 16, 900, width - margin))
    }

    @Test fun rowSlidesOnlyAsFarAsTheFocusedTileNeeds() {
        assertEquals(0, rowScroll(0, 4, 8, covered = false))
        assertEquals(176, rowScroll(0, 5, 8, covered = false))
        assertEquals(176, rowScroll(176, 3, 8, covered = false))
        assertEquals(0, rowScroll(176, 0, 8, covered = false))
    }

    @Test fun focusedTileIsClearOfTheCornerWindow() {
        for (count in 1..12) {
            var at = 0
            for (index in (0 until count) + (count - 1 downTo 0)) {
                at = rowScroll(at, index, count, covered = true)
                val grownRight = left(index) - at + banner + banner / 20
                assertTrue("tile $index of $count", grownRight <= window.left)
                assertTrue(left(index) - at >= margin)
            }
        }
    }

    @Test fun aRowSlidesBackWhenTheWindowNoLongerReachesIt() {
        val covered = rowScroll(0, 7, 8, covered = true)
        val end = left(7) + banner - (width - margin)
        assertTrue(covered > end)
        assertEquals(end, rowScroll(covered, 7, 8, covered = false))
    }

    @Test fun theWindowReachesOnlyTheRowsBesideIt() {
        fun level(row: Int, message: Boolean = false) =
            window.level(tilesTop(row, message) - 5, tilesTop(row, message) + tile + 5)
        assertEquals(listOf(false, false, true), (0..2).map { level(it) })
        assertTrue(level(1, message = true))
    }
}
