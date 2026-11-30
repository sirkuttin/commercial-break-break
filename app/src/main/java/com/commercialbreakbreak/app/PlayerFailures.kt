package com.commercialbreakbreak.app

import android.content.Context
import android.util.Log

/**
 * The app's player remembers when it keeps failing for a service on this device: after
 * [LIMIT] hand-backs in a row (the player couldn't play a title and gave it back to the service's
 * page), the service's titles stay with the page for [PAUSE_MS] instead of trying the player first
 * each time (a slow "Starting in HD…" before every title, then the page anyway). The user is told
 * once. It starts afresh after a title plays in the player, after an app update, and when the user
 * turns the service's player setting off or on.
 *
 * Only for services whose page can play a title the player can't ([PlayerSource.pageCanPlay]: Pluto
 * TV, and Paramount+ on TVs); Paramount+ on phones has nothing to fall back to.
 */
object PlayerFailures {

    private const val TAG = "CB2player"
    private const val PREFS = "player-failures"
    /** Hand-backs in a row that pause the player for a service. */
    const val LIMIT = 3
    /** How long it then stays paused. */
    const val PAUSE_MS = 24 * 60 * 60 * 1000L

    /** The settings that send a service's titles to the player; changing one starts afresh. */
    val MODS = setOf(PlutoNative.MOD, ParamountNative.TV_MOD, ParamountNative.MOD)

    /** One service's record: hand-backs in a row, paused until (ms), and whether the user was told. */
    data class Record(val inARow: Int = 0, val until: Long = 0, val told: Boolean = false) {
        fun paused(now: Long) = until > now

        /** A hand-back: the [LIMIT]th in a row pauses the player (and the count starts again). */
        fun failed(now: Long): Record =
            if (inARow + 1 >= LIMIT) Record(0, now + PAUSE_MS, told = false) else copy(inARow = inARow + 1)

        /** A title played in the player: everything is forgotten. */
        fun succeeded(): Record = Record()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The service's record, forgotten if the app was updated since it was written. */
    fun record(context: Context, service: String): Record {
        val prefs = prefs(context)
        val installed = installedAt(context)
        if (prefs.getLong("installed", 0) != installed) {
            prefs.edit().clear().putLong("installed", installed).apply()
            return Record()
        }
        return Record(prefs.getInt("$service.inARow", 0), prefs.getLong("$service.until", 0), prefs.getBoolean("$service.told", false))
    }

    private fun save(context: Context, service: String, record: Record) {
        prefs(context).edit()
            .putLong("installed", installedAt(context))
            .putInt("$service.inARow", record.inARow)
            .putLong("$service.until", record.until)
            .putBoolean("$service.told", record.told)
            .apply()
    }

    /** When this version was installed (an update changes it). */
    private fun installedAt(context: Context): Long =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0)

    /** True while the player is paused for [service]. */
    fun paused(context: Context, service: String): Boolean = record(context, service).paused(System.currentTimeMillis())

    /** The player handed a title of [service] back to its page. */
    fun failed(context: Context, service: String) {
        val next = record(context, service).failed(System.currentTimeMillis())
        save(context, service, next)
        if (next.paused(System.currentTimeMillis())) Log.w(TAG, "$service: $LIMIT hand-backs in a row; the page plays its titles for a day")
        else Log.i(TAG, "$service: hand-back ${next.inARow} of $LIMIT in a row")
    }

    /** A title of [service] played in the player. */
    fun succeeded(context: Context, service: String) {
        val record = record(context, service)
        if (record != Record()) save(context, service, record.succeeded())
    }

    /** Starts afresh for [service] (its player setting was changed). */
    fun reset(context: Context, service: String) {
        if (record(context, service) != Record()) Log.i(TAG, "$service: player setting changed; trying the player again")
        save(context, service, Record())
    }

    /** True the first time it is asked while [service] is paused: the user is told once. */
    fun tellOnce(context: Context, service: String): Boolean {
        val record = record(context, service)
        if (record.told) return false
        save(context, service, record.copy(told = true))
        return true
    }
}
