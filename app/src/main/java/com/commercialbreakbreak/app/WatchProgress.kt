package com.commercialbreakbreak.app

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * The service's own "Continue watching" / "Keep watching", kept up to date while the app's player
 * plays one of its titles.
 *
 * Paramount+'s and Pluto TV's TV web apps (one platform, the same apps API) report the place in a
 * title to their "sparrow" service as it plays: a GET of `streamer/v1.0/ingest/beacon.json` with the
 * title (`contentid`), the account (`userid`, `profileid`), a session id of the player's own and the
 * place in seconds (`medtime`). Paramount+'s page sends one every 10 s of playback and as it closes;
 * Pluto's (from its player's worker) as a title starts and as it closes, and about once a minute
 * between. The service's "Keep watching" row, its history (`video/streams/history.json`) and its
 * resume point (`content/playability.json`, `dynamicplay`'s `medTime`) then show that place on every
 * device. The beacon carries no cookie or token: the account is named by its id, which the apps API's
 * `login/status.json` gives with the sign-in the page (or, for Paramount+ on phones, the app's
 * link) already has.
 *
 * Only titles the user watched are reported: the player reports a title only after its first
 * picture was shown, and only the place it reached.
 */
/** Reports the place reached in a title to the service's own "Continue watching" ([WatchProgress], [PrimeProgress]). */
interface ProgressReporter {
    /** [seconds] into title [contentId] were watched; [force] for a pause, a stop or Back; [state] what playback does. Main thread. */
    fun report(contentId: String, seconds: Long, force: Boolean, state: PlayState = PlayState.PLAYING)

    /** Stops after what is queued (the last place, sent as the player closes). */
    fun close()
}

/** What playback is doing as a place is reported. */
enum class PlayState { PLAYING, PAUSED, STOPPED }

object WatchProgress {

    private const val TAG = "CB2sync"

    /** The account a place is reported for: its user id and the active profile ("0": the main one). */
    data class Account(val userId: String, val profileId: String)

    /**
     * The account in an apps API `login/status.json` answer, or null (signed out, or no user id). The
     * pages report the main profile as "0" (seen on both services); another profile goes by its id.
     */
    fun parseAccount(answer: String): Account? = runCatching {
        val json = JSONObject(answer)
        if (json.has("isLoggedIn") && !json.optBoolean("isLoggedIn")) return null
        val profile = json.optJSONObject("activeProfile")
        val user = json.optLong("userId").takeIf { it > 0 } ?: profile?.optLong("userId")?.takeIf { it > 0 } ?: return null
        val profileId = when {
            profile == null || profile.optBoolean("isMasterProfile", true) -> "0"
            else -> profile.optLong("id").takeIf { it > 0 }?.toString() ?: return null
        }
        Account(user.toString(), profileId)
    }.getOrNull()

    /** A service's beacon: where it goes, what the page says about the plan, and how often it is sent. */
    data class Service(val host: String, val premium: Boolean, val intervalMs: Long, val affiliate: Boolean)

    /** Paramount+: every 10 s of playback, as its TV page does (`premium=true` as the page sent on an Essential plan). */
    val PARAMOUNT = Service("https://sparrow.paramountplus.com", premium = true, intervalMs = 10_000, affiliate = true)

    /** Pluto TV: about once a minute, as its TV page does. */
    val PLUTO = Service("https://sparrow.pluto.tv", premium = false, intervalMs = 60_000, affiliate = false)

    /**
     * The beacon for [seconds] into [contentId]. The player plays as the services' Android TV apps
     * (see PlutoSession, ParamountSession), so it says so (`androidtv`); the beacon is refused without
     * a `platform`.
     */
    fun beaconUrl(service: Service, contentId: String, account: Account, sessionId: String, seconds: Long, now: Long): String =
        "${service.host}/streamer/v1.0/ingest/beacon.json?contentid=${enc(contentId)}&userid=${enc(account.userId)}" +
            "&siteid=164&sessionid=${enc(sessionId)}&platformName=androidtv&platform=androidtv&premium=${service.premium}" +
            (if (service.affiliate) "&affiliate=false" else "") +
            "&profileid=${enc(account.profileId)}&medtime=$seconds&ts=$now"

    /**
     * When to report: a new place at most every [intervalMs] while playing, and at once when
     * playback pauses or stops ([force]). Nothing before the first second, and never the same place
     * twice.
     */
    class Schedule(private val intervalMs: Long) {
        private var lastTitle: String? = null
        private var lastSeconds = -1L
        private var lastAt = 0L

        fun due(title: String, seconds: Long, now: Long, force: Boolean): Boolean {
            if (seconds < 1) return false
            if (title == lastTitle && seconds == lastSeconds) return false
            if (!force && title == lastTitle && now - lastAt < intervalMs) return false
            lastTitle = title
            lastSeconds = seconds
            lastAt = now
            return true
        }
    }

    /**
     * Reports the place in the titles one player session plays, for [service], the account found by
     * [account] (network; asked once, again a minute after a failure) and a session id of its own.
     */
    class Reporter(private val service: Service, private val name: String, private val account: () -> Account?) : ProgressReporter {
        private val schedule = Schedule(service.intervalMs)
        private val sessionId = if (service === PARAMOUNT) System.currentTimeMillis().toString() else java.util.UUID.randomUUID().toString()
        private val network = Executors.newSingleThreadExecutor()
        @Volatile private var found: Account? = null
        @Volatile private var triedAt = 0L

        override fun report(contentId: String, seconds: Long, force: Boolean, state: PlayState) {
            val now = System.currentTimeMillis()
            if (!schedule.due(contentId, seconds, now, force)) return
            network.execute { send(contentId, seconds, now) }
        }

        private fun send(contentId: String, seconds: Long, now: Long) {
            val who = found ?: run {
                if (System.currentTimeMillis() - triedAt < RETRY_MS) return
                triedAt = System.currentTimeMillis()
                runCatching { account() }.onFailure { Cb2Log.w(TAG, "$name: no account for progress: $it") }.getOrNull()
                    ?.also { found = it } ?: return
            }
            try {
                val status = get(beaconUrl(service, contentId, who, sessionId, seconds, now))
                Cb2Log.i(TAG, "$name: reported ${seconds}s (HTTP $status)")
            } catch (e: IOException) {
                Cb2Log.w(TAG, "$name: progress not reported: $e")
            }
        }

        override fun close() = network.shutdown()
    }

    private fun get(url: String): Int {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            (if (status < 400) connection.inputStream else connection.errorStream)?.use { it.readBytes() }
            return status
        } finally {
            connection.disconnect()
        }
    }

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    private const val RETRY_MS = 60_000L
}
