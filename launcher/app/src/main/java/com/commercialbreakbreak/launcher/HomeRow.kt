package com.commercialbreakbreak.launcher

import android.app.Activity
import android.view.View

/**
 * A row the home screen shows only while it has tiles, built outside HomeActivity: Now playing at
 * the top, TV shortcuts at the bottom (home-screen spec 5.2 and 5.7). HomeActivity asks for its
 * tiles on every rebuild, calls [start] and [stop] with its own start and stop, and rebuilds when
 * the row calls [changed].
 */
interface HomeRow {
    /** The row's title ("Now playing"). */
    val title: String

    /**
     * The row's tiles, empty when the row shouldn't show. [named] gives the focus listener that
     * shows a tile's name under the row (pass it to TileViews' cards as their `focused`).
     */
    fun cards(views: TileViews, named: (String) -> (Boolean) -> Unit): List<View>

    /** Set by HomeActivity: call it when the row's tiles change. */
    var changed: (() -> Unit)?

    /**
     * For a row whose tiles come from somewhere that takes a moment to read (Continue watching):
     * HomeActivity calls this at the start of each refresh, with Commercial Break²'s state, before
     * it compares [key] and asks for [cards]. Rows that look at their surroundings in [cards]
     * don't need it.
     */
    fun load(cb2: Apps.Cb2) {}

    /** What the row's tiles are made of: HomeActivity rebuilds the screen when it changes. */
    val key: String get() = ""

    fun start() {}

    fun stop() {}
}

/**
 * The rows the home screen shows above Favorites, between Favorites and Apps, and below Apps, in
 * order. Each call makes new rows, so ask once (in onCreate) and keep them.
 */
object HomeRows {
    fun top(activity: Activity): List<HomeRow> = listOf(NowPlayingRow(activity))

    fun middle(activity: Activity): List<HomeRow> = listOf(ContinueWatching(activity))

    fun bottom(activity: Activity): List<HomeRow> = listOf(TvShortcuts(activity))
}
