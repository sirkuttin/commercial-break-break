package com.commercialbreakbreak.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Toast

/**
 * The one hint the launcher gives, once (UX review P10): after a tile in Favorites, Continue
 * watching or Apps has had the focus for about 8 seconds with nothing else going on, a toast says
 * "Hold Select for options." Never again after that (kept in SharedPreferences); Settings shows
 * the same line under the version.
 *
 * "Nothing else going on": no key pressed meanwhile (any press restarts the wait, which also
 * keeps it clear of a toast the press caused), the home screen's window has the focus (not while
 * a menu, panel or another app is over it), no tile is being moved, and the message bar isn't
 * showing. If one of those holds it back at the 8 s mark it asks again 8 s later, while the tile
 * still has the focus.
 */
class Hints(private val activity: Activity, private val views: TileViews) {

    private val main = Handler(Looper.getMainLooper())
    private var waiting: View? = null
    private var lastKey = 0L

    private val fire = Runnable {
        val tile = waiting ?: return@Runnable
        if (done(activity)) return@Runnable
        val busy = !tile.isFocused || !tile.hasWindowFocus() || views.moving != null ||
            System.currentTimeMillis() - lastKey < WAIT_MS - 500 || messageShowing(tile)
        if (busy) {
            askAgain()
            return@Runnable
        }
        setDone(activity)
        Toast.makeText(activity, TEXT, Toast.LENGTH_LONG).show()
    }

    private fun askAgain() {
        main.postDelayed(fire, WAIT_MS)
    }

    /** A tile gained or lost the focus. Only the home screen's own tiles count. */
    fun focus(tile: View, hasFocus: Boolean) {
        main.removeCallbacks(fire)
        waiting = null
        if (!hasFocus || activity !is HomeActivity || done(activity)) return
        val tag = tile.tag as? String ?: return
        if (EXCLUDED.any { tag.startsWith(it) }) return
        waiting = tile
        lastKey = System.currentTimeMillis()
        main.postDelayed(fire, WAIT_MS)
    }

    /** A key reached the focused tile: the user is still doing something. */
    fun key() {
        lastKey = System.currentTimeMillis()
    }

    /**
     * The message bar sits in the page's header (the first child of the page's content), which is
     * taller while it shows a message (HomeSizes.FIRST_TITLE_WITH_BAR).
     */
    private fun messageShowing(tile: View): Boolean {
        var v: View? = tile
        while (v != null && v !is HomePage) v = v.parent as? View
        val header = ((v as? HomePage)?.getChildAt(0) as? android.view.ViewGroup)?.getChildAt(0) ?: return false
        return header.layoutParams.height >= views.dp(HomeSizes.FIRST_TITLE_WITH_BAR)
    }

    companion object {
        const val TEXT = "Hold Select for options."
        private const val WAIT_MS = 8000L
        private const val PREFS = "hints"
        private const val SHOWN = "hold-select"
        // Not tiles with a menu to hold: Now playing, the TV shortcuts, Get Commercial Break², All apps.
        private val EXCLUDED = listOf("nowplaying|", "shortcut|", "get-cb2", "all-apps")

        private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        fun done(context: Context) = prefs(context).getBoolean(SHOWN, false)

        private fun setDone(context: Context) = prefs(context).edit().putBoolean(SHOWN, true).apply()

        private fun debuggable(context: Context) = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

        /**
         * Debug builds: `--es hint_reset true` forgets that the hint was shown (it can show again),
         * `--es hint_reset false` marks it shown. Returns true if the extra was there.
         */
        fun debugReset(context: Context, intent: Intent): Boolean {
            if (!debuggable(context) || !intent.hasExtra("hint_reset")) return false
            prefs(context).edit().apply {
                if (intent.getStringExtra("hint_reset") == "false") putBoolean(SHOWN, true) else remove(SHOWN)
            }.apply()
            return true
        }
    }
}
