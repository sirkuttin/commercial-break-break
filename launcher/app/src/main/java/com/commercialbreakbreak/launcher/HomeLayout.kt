package com.commercialbreakbreak.launcher

/*
 * The home screen's layout arithmetic (home-screen spec, sections 3 and 4), with no Android types,
 * so it can be unit tested. Every function takes and gives numbers in one unit, whichever the
 * caller uses: the app passes pixels, the tests dp.
 */

/**
 * Where Android puts a picture-in-picture video window: the bottom-right corner. Android does not
 * tell an app the window's place, so this is the area it stays inside, in dp on a 960 × 540 dp
 * screen. Measured on the onn 4K Pro (Android 14, 2026-12-27) with its frame and a film as wide as
 * Android allows (2.39:1): 670 to 936 across, 376 to 516 down, counting the seconds it sits higher
 * to say "double press Home". Android TV 11's emulator has a smaller one inside this area.
 * STILL TO MEASURE on the NVIDIA Shield.
 */
object CornerWindow {
    const val WIDTH = 266
    const val HEIGHT = 140
    const val RIGHT = 24 // from the screen's right edge
    const val BOTTOM = 24 // from the screen's bottom edge
    const val CLEARANCE = 6 // kept between a grown focused tile (or its name) and the window
}

/** A rectangle on screen. */
data class Area(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    /** Whether something from [from] down to [to] is level with part of this area. */
    fun level(from: Int, to: Int) = to > top && from < bottom
}

/** Where the focused tile's name goes: its left edge, and the most it may be wide. */
data class NamePlace(val left: Int, val width: Int)

object HomeLayout {

    /** The corner window's [Area] on a screen, from its size and its distance from the edges. */
    fun windowArea(screenWidth: Int, screenHeight: Int, width: Int, height: Int, right: Int, bottom: Int) =
        Area(screenWidth - right - width, screenHeight - bottom - height, screenWidth - right, screenHeight - bottom)

    /**
     * How far down the page is scrolled for a focused row whose tiles are [tilesTop] down the page:
     * not at all while the focused tile, [grow] taller at each edge, is whole on the screen that
     * way; otherwise so that the tiles sit [focusedRow] down, never past the page's end ([most]).
     */
    fun pageScroll(tilesTop: Int, tileHeight: Int, grow: Int, screenHeight: Int, focusedRow: Int, most: Int): Int =
        if (tilesTop + tileHeight + grow <= screenHeight) 0 else (tilesTop - focusedRow).coerceIn(0, most.coerceAtLeast(0))

    /**
     * The furthest right the focused tile's (ungrown) right edge may be: the screen's margin, or,
     * in a row level with the corner [window], far enough left of it that the tile, grown to 110%,
     * stays [clearance] clear. [window] is null for a row the window doesn't reach.
     */
    fun tileLimit(screenWidth: Int, margin: Int, window: Area?, tileWidth: Int, clearance: Int): Int {
        val edge = screenWidth - margin
        return if (window == null) edge else minOf(edge, window.left - tileWidth / 20 - clearance)
    }

    /**
     * How far a row is slid so its focused tile shows whole between the left [margin] and [limit]
     * (see [tileLimit]), moving from [current] only as far as needed. [tileLeft] is the tile's left
     * edge and [rowEnd] the last tile's right edge with the row not slid (both from the screen's left
     * edge). The row never slides past the point where its last tile reaches [limit].
     */
    fun rowScroll(current: Int, tileLeft: Int, tileWidth: Int, rowEnd: Int, margin: Int, limit: Int): Int {
        val least = tileLeft + tileWidth - limit
        val most = (rowEnd - limit).coerceAtLeast(0)
        return current.coerceIn(least, (tileLeft - margin).coerceAtLeast(least)).coerceIn(0, most)
    }

    /**
     * Where the focused tile's name goes on its row's title line: starting at the tile's left edge
     * ([tileLeft]), but at least [gap] after the title ([titleEnd]), and moved left so that its
     * [nameWidth] ends by [rightLimit]. When it can't do both, it starts after the title and is
     * narrower than its text (ellipsized).
     */
    fun namePlace(tileLeft: Int, titleEnd: Int, gap: Int, nameWidth: Int, rightLimit: Int): NamePlace {
        val first = titleEnd + gap
        val left = minOf(maxOf(tileLeft, first), rightLimit - nameWidth).coerceAtLeast(first)
        return NamePlace(left, minOf(nameWidth, rightLimit - left).coerceAtLeast(0))
    }
}
