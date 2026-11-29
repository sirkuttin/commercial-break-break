package com.commercialbreakbreak.app

import android.content.Context
import android.content.SharedPreferences
import java.text.DateFormat
import java.util.Date

/**
 * The sleep timer (the mod app.sleepTimer, see [Mods]): after the chosen number of minutes, playback
 * pauses (or the service closes) in every open service. It is a tool rather than a setting: turning
 * the mod on starts it, it is on while it runs, and it turns itself off when it goes off.
 * Each open service watches it (see ServiceActivity.watchSleepTimer).
 */
object SleepTimer {
    const val ID = "app.sleepTimer"
    const val MINUTES = "minutes"
    const val ACTION = "action"
    const val PAUSE = "pause"
    const val CLOSE = "close"

    /** The lengths offered, in minutes. */
    val LENGTHS = listOf(15, 30, 45, 60, 90, 120)

    /** "15 minutes", "1 hour", "1½ hours". */
    fun lengthLabel(minutes: Int): String = when {
        minutes < 60 -> "$minutes minutes"
        minutes == 60 -> "1 hour"
        minutes % 60 == 0 -> "${minutes / 60} hours"
        minutes % 60 == 30 -> "${minutes / 60}½ hours"
        else -> "$minutes minutes"
    }

    /** Its settings; open services listen to them, so a timer started anywhere reaches them all. */
    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences("sleep-timer", Context.MODE_PRIVATE)

    /** When it goes (or went) off, as last set, or 0. */
    fun storedEnd(context: Context): Long = prefs(context).getLong(END, 0)

    /** When it goes off (ms), or null if it isn't running. */
    fun endAt(context: Context): Long? = prefs(context).getLong(END, 0).takeIf { it > System.currentTimeMillis() }

    /** The time it last went off at (ms): open services that were waiting for it still act on it. */
    fun firedAt(context: Context): Long = prefs(context).getLong(FIRED, 0)

    fun start(context: Context, minutes: Int) {
        prefs(context).edit().putLong(END, System.currentTimeMillis() + minutes * 60_000L).apply()
    }

    fun cancel(context: Context) {
        prefs(context).edit().remove(END).apply()
    }

    /** It went off at [end]: it is off from now on. */
    fun fired(context: Context, end: Long) {
        val prefs = prefs(context)
        if (prefs.getLong(END, 0) == end) prefs.edit().remove(END).putLong(FIRED, end).apply()
    }

    /** "Pauses at 23:40" for the Settings screen. */
    fun describe(context: Context, action: String): String? {
        val end = endAt(context) ?: return null
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(end))
        return if (action == CLOSE) "Closes at $time" else "Pauses at $time"
    }

    private const val END = "end"
    private const val FIRED = "fired"
}
