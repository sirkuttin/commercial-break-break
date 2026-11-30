package com.commercialbreakbreak.app


import android.util.Log
import android.webkit.CookieManager
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Pluto TV's playback session, started by the app itself for the native player (see
 * [NativePlayerActivity], [PlutoSource]).
 *
 * Pluto's TV app starts a session as it opens (`platform/start.json`), telling Pluto which app it is
 * (`ptvAppName`) and which Widevine level the device has (`drmCapabilities`). The session's token
 * then decides which versions of a title Pluto lists: WebView declares the software level (L3) and
 * gets 576p at most. A session started here with the same request but the hardware level (L1) gets
 * 720p, and as Pluto's Android TV app (`androidtv`) 1080p. The page's own session is left alone: the
 * app starts a second one only for the player.
 *
 * The start request is the page's own (its body and address as the page sent them, see
 * pluto-native.js), with those two fields changed; nothing here is a stored token.
 */
object PlutoSession {

    const val ORIGIN = "https://app-lgwebos.pluto.tv"
    private const val REFERER = "$ORIGIN/smart-console-apps/lg-webos/"
    /** Where Pluto's stitcher serves the manifests the streaming-url answer names (the page uses the same). */
    const val STITCHER = "https://ipv4.pluto.tv/apps-api/playout"
    const val LICENSE = "https://service-concierge.clusters.pluto.tv/v1/wv"
    /** Pluto's Android TV app: the identity whose L1 sessions list 1080p (the remote config can replace it, and [STITCHER]). */
    const val ANDROID_TV = "androidtv"
    private const val TAG = "CB2pluto"

    /** One way of asking for a session: the Widevine level declared and the app named. */
    data class Identity(val level: String, val appName: String?)

    /** A started session: [jwt] goes with every request as a bearer token, until [expiresAt] (ms). */
    data class Session(val jwt: String, val expiresAt: Long, val identity: Identity)

    /** What the page sent to start its session, as pluto-native.js saw it. */
    data class PageStart(val url: String, val body: String) {
        /** The app token (`at`) the page's requests carry, decoded. */
        val appToken: String? get() = query(url, "at")
        /** The page's own ptvAppName (its fallback identity: 720p at L1). */
        val appName: String? get() = runCatching { JSONObject(body).optString("ptvAppName").ifEmpty { null } }.getOrNull()
    }

    /** The ways to try, best first: Android TV at L1 (1080p), then the page's own app at L1 (720p). */
    fun identities(page: PageStart): List<Identity> =
        listOf(Identity("L1", RemoteConfig.value("pluto.appName") ?: ANDROID_TV), Identity("L1", null)).distinctBy { it.appName ?: page.appName }

    /** The page's start request body with the Widevine level and (if given) the app name changed. */
    fun startBody(pageBody: String, identity: Identity): String {
        val body = JSONObject(pageBody)
        body.put("drmCapabilities", "widevine:${identity.level}")
        identity.appName?.let { body.put("ptvAppName", it) }
        return body.toString()
    }

    /** The session in a start.json answer, or null if it has none. [now] is in ms. */
    fun parseSession(answer: String, identity: Identity, now: Long): Session? {
        val json = JSONObject(answer)
        val jwt = json.optJSONObject("session")?.optString("jwt")?.ifEmpty { null } ?: return null
        val refresh = json.optLong("refreshInSec", 0).takeIf { it > 0 } ?: 3600
        // Renewed well before Pluto would: a title can run for hours on one session.
        val exp = claims(jwt)?.optLong("exp", 0)?.takeIf { it > 0 }?.let { it * 1000 } ?: (now + refresh * 1000)
        return Session(jwt, minOf(exp, now + refresh * 1000) - RENEW_EARLY_MS, identity)
    }

    /** The Widevine level and app a session's token says it has (for the logs), e.g. "L1 androidtv". */
    fun describe(jwt: String): String {
        val claims = claims(jwt) ?: return "?"
        return "${claims.optJSONObject("drm")?.optString("level") ?: "?"} ${claims.optString("appName")}"
    }

    /** The payload of a JWT (no signature check: only to read what Pluto granted). */
    private fun claims(jwt: String): JSONObject? = runCatching {
        val part = jwt.split('.')[1]
        JSONObject(String(java.util.Base64.getUrlDecoder().decode(part.trimEnd('='))))
    }.getOrNull()

    /** The streaming-url request for an on-demand title, as the page makes it but at [level]. */
    fun streamingUrl(contentId: String, level: String, appToken: String): String =
        "$ORIGIN/apps-api/v4.0/lg/streaming-url.json?streamType=stitcher&contentId=${enc(contentId)}" +
            "&contentType=vod&drm=widevine&drmLevel=$level&at=${enc(appToken)}"

    /** The DASH manifest's address in a streaming-url answer, or null. */
    fun manifestUrl(answer: String): String? {
        val paths = JSONObject(answer).optJSONArray("stitcherPaths") ?: return null
        for (i in 0 until paths.length()) {
            val path = paths.optJSONObject(i) ?: continue
            if (path.optString("type") == "mpd") return (RemoteConfig.value("pluto.stitcher") ?: STITCHER) + path.optString("path").ifEmpty { return null }
        }
        return null
    }

    /**
     * A movie's or episode's picture on Pluto's image server (its 16:9 still, scaled to 640 wide), for
     * the media notification; null for an id that isn't Pluto's (24 hex digits).
     */
    fun artwork(contentId: String): String? =
        if (Regex("[0-9a-f]{24}").matches(contentId)) "https://images.pluto.tv/episodes/$contentId/screenshot16_9.jpg?w=640" else null

    /** The next-episode request (Pluto's own "up next"), for an episode of show [showId]. */
    fun nextItemUrl(contentId: String, showId: String, appToken: String): String =
        "$ORIGIN/apps-api/v3.0/lg/video/autoplay/next-item.json?contentId=${enc(contentId)}" +
            "&contentType=show&showId=${enc(showId)}&locale=en-US&at=${enc(appToken)}"

    /** The next episode in a next-item answer: only an episode of the same show (Pluto suggests other titles after a film). */
    fun parseNext(answer: String, showId: String): PlayerTitle? {
        val first = JSONObject(answer).optJSONArray("recommendations")?.optJSONObject(0) ?: return null
        if (!first.optString("contentType").equals("SHOW", ignoreCase = true)) return null
        if (first.optString("showId") != showId) return null
        val id = first.optString("contentId").ifEmpty { return null }
        val details = first.optJSONObject("contentCANDetails")
        return PlayerTitle(
            id = id,
            name = first.optString("title").ifEmpty { details?.optString("title").orEmpty() },
            series = details?.optString("seriesTitle")?.ifEmpty { null },
            season = (details?.optString("seasonNum") ?: first.optString("seasonNum")).ifEmpty { null }?.takeIf { it != "null" },
            episode = (details?.optString("episodeNum") ?: first.optString("episodeNum")).ifEmpty { null }?.takeIf { it != "null" },
            showId = showId,
            artwork = PlayerTitle.pictureOf(details) ?: PlayerTitle.pictureOf(first),
        )
    }

    // ---- Network (background threads only) ----

    private val sessions = mutableMapOf<Identity, Session>()

    /** A session as [identity], reused while it lasts. */
    @Throws(IOException::class)
    fun session(page: PageStart, identity: Identity, userAgent: String): Session {
        val now = System.currentTimeMillis()
        synchronized(sessions) { sessions[identity]?.takeIf { it.expiresAt > now }?.let { return it } }
        val answer = request(page.url, userAgent, null, body = startBody(page.body, identity))
        val session = parseSession(answer, identity, now) ?: throw IOException("no session in start.json")
        Log.i(TAG, "session started: ${describe(session.jwt)}")
        synchronized(sessions) { sessions[identity] = session }
        return session
    }

    /**
     * The account the page uses (its sign-in, or the guest account Pluto gives every device), from
     * the apps API's login status with the page's own cookies and app token; null if it names none.
     */
    @Throws(IOException::class)
    fun account(page: PageStart, userAgent: String): WatchProgress.Account? {
        val at = page.appToken ?: return null
        return WatchProgress.parseAccount(request("$ORIGIN/apps-api/v3.0/lg/login/status.json?at=${enc(at)}&locale=en-US", userAgent, null))
    }

    /** Forgets a session that didn't work, so the next try starts a new one. */
    fun forget(identity: Identity) = synchronized(sessions) { sessions.remove(identity) }

    /** A GET (or POST of [body]) to Pluto's API as the page would make it; the answer's text. */
    @Throws(IOException::class)
    fun request(url: String, userAgent: String, jwt: String?, body: String? = null): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", userAgent)
            connection.setRequestProperty("Origin", ORIGIN)
            connection.setRequestProperty("Referer", REFERER)
            connection.setRequestProperty("Accept", "application/json, text/plain, */*")
            jwt?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            CookieManager.getInstance().getCookie(url)?.let { connection.setRequestProperty("Cookie", it) }
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val status = connection.responseCode
            if (status != 200) throw IOException("HTTP $status from ${url.substringBefore('?')}")
            return connection.inputStream.use { it.readBytes().decodeToString() }
        } finally {
            connection.disconnect()
        }
    }

    /** A query parameter of [url], decoded. */
    fun query(url: String, name: String): String? =
        url.substringAfter('?', "").split('&').firstOrNull { it.startsWith("$name=") }
            ?.substringAfter('=')?.let { URLDecoder.decode(it, "UTF-8") }

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    private const val TIMEOUT_MS = 15_000
    private const val RENEW_EARLY_MS = 10 * 60 * 1000L
}
