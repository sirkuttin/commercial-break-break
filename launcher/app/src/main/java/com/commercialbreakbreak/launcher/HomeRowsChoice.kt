package com.commercialbreakbreak.launcher

import android.content.Context

/**
 * Which of the home screen's optional rows show (Settings, Home screen). All on until the user
 * turns one off; a row that's off gives no tiles, so the home screen leaves it out.
 */
object HomeRowsChoice {
    enum class Row(val pref: String, val title: String) {
        CONTINUE_WATCHING("continueWatching", "Continue watching"),
        NOW_PLAYING("nowPlaying", "Now playing"),
        TV_SHORTCUTS("tvShortcuts", "TV shortcuts"),
    }

    const val PREFS = "home-rows"

    fun on(context: Context, row: Row): Boolean = prefs(context).getBoolean(row.pref, true)

    fun set(context: Context, row: Row, on: Boolean) = prefs(context).edit().putBoolean(row.pref, on).apply()

    /** Every row back on. */
    fun reset(context: Context) = prefs(context).edit().clear().apply()

    /** The switches as one string, for the home screen to notice a change and rebuild. */
    fun key(context: Context): String = "rows|" + Row.values().joinToString("") { if (on(context, it)) "1" else "0" }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
