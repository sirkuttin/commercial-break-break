package com.commercialbreakbreak.app

import android.content.Context
import org.json.JSONObject
import kotlin.math.abs

/**
 * Where to start a title in the app's own player, and where it was left: per service, on this
 * device only (the player's position isn't sent to the service, see docs/development.md).
 *
 * The page knows a start position too (the service's own "keep watching" time, which its play
 * request carries). It wins when it moved since the player last saved its place (the title was
 * watched on another device, or in the page's player; see [pageMoved] for what counts); otherwise
 * the place saved here is the later one.
 */
object PlayerResume {

    /** A place saved by the player: [position] and [duration] in ms, and the page's start position (s) at the time. */
    data class Saved(val position: Long, val duration: Long, val pageStart: Long?, val savedAt: Long)

    /**
     * Where to start (ms): the saved place unless the page's start position ([pageStart], s) moved
     * since it was saved (see [pageMoved]), else the page's. A place within [END_MS] of the end
     * starts over.
     */
    fun startPosition(pageStart: Long?, saved: Saved?): Long {
        val fromSaved = saved?.takeIf { pageStart == null || !pageMoved(pageStart, it) }?.position
        val start = fromSaved ?: (pageStart?.takeIf { it > 0 }?.times(1000) ?: 0)
        val duration = saved?.duration ?: 0
        return if (duration > 0 && start > duration - END_MS) 0 else start
    }

    /**
     * True if the page's start position ([pageStart], s) moved since [saved] was saved: the title
     * was watched elsewhere (another device, or the page's own player), so the service's place is
     * the newer one. Not moved:
     * - within [PAGE_SLACK_S] of the page's start the player was given then (the service rounds and
     *   reports its place now and then; a page that played a few seconds of the title before handing
     *   it over, or after the player closed, moves it a little);
     * - forward, but not past the saved place: the page went on from its old place without reaching
     *   where the player got, which is where the user was last (Pluto's page moving from 5:41 to
     *   5:48 while the player had reached 8:50 must not start the title at 5:48 again).
     * A place saved without the page's (a next episode the player went on to) counts the page's as 0
     * then: only a place past the saved one wins.
     */
    fun pageMoved(pageStart: Long, saved: Saved): Boolean {
        val then = saved.pageStart ?: 0
        if (abs(pageStart - then) <= PAGE_SLACK_S) return false
        val savedAt = saved.position / 1000
        if (pageStart in then..savedAt + PAGE_SLACK_S) return false
        return true
    }

    /** True for a place too close to either end to be worth keeping. */
    fun finished(position: Long, duration: Long): Boolean =
        position < MIN_MS || (duration > 0 && position > duration - END_MS)

    /** How far (s) the page's start may drift without counting as moved (see [pageMoved]). */
    const val PAGE_SLACK_S = 60L
    /** Under this from the start, a place isn't kept (a title opened by mistake). */
    const val MIN_MS = 30_000L
    /** Within this of the end, a title counts as watched (its credits). */
    const val END_MS = 90_000L
    /** The most titles remembered per service (the oldest go first). */
    private const val KEEP = 200

    /** Each service's places ("pluto-resume": the name Pluto's have had since the player was Pluto's alone). */
    private fun prefs(context: Context, service: String) = context.getSharedPreferences("$service-resume", Context.MODE_PRIVATE)

    fun saved(context: Context, service: String, contentId: String): Saved? =
        prefs(context, service).getString(contentId, null)?.let { decode(it) }

    /** Remembers [position] in [contentId] (or forgets it once watched to the end). */
    fun save(context: Context, service: String, contentId: String, position: Long, duration: Long, pageStart: Long?) {
        val prefs = prefs(context, service)
        if (finished(position, duration)) {
            prefs.edit().remove(contentId).apply()
            return
        }
        val edit = prefs.edit().putString(contentId, encode(Saved(position, duration, pageStart, System.currentTimeMillis())))
        // Keeps the list short: the oldest places go.
        val all = prefs.all
        if (all.size > KEEP) {
            all.entries.mapNotNull { (id, value) -> (value as? String)?.let { decode(it) }?.let { id to it.savedAt } }
                .sortedBy { it.second }.take(all.size - KEEP).forEach { edit.remove(it.first) }
        }
        edit.apply()
    }

    fun encode(saved: Saved): String = JSONObject().apply {
        put("p", saved.position)
        put("d", saved.duration)
        saved.pageStart?.let { put("s", it) }
        put("t", saved.savedAt)
    }.toString()

    fun decode(text: String): Saved? = runCatching {
        val json = JSONObject(text)
        Saved(json.getLong("p"), json.optLong("d"), if (json.has("s")) json.getLong("s") else null, json.optLong("t"))
    }.getOrNull()
}
