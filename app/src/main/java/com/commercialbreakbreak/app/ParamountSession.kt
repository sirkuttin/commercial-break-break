package com.commercialbreakbreak.app

import android.content.Context

import android.util.Log
import android.webkit.CookieManager
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Paramount+ as its Android TV app, for the app's own player ([ParamountSource]). On TVs the TV
 * page's own sign-in is used for the token (see [pageCookies]); what follows is the phones' sign-in.
 *
 * Why: Paramount+'s licence server (Irdeto) only grants Widevine licences to Android for the tokens of
 * its Android apps. The website's token is refused to Android's Widevine at any level, WebView's
 * and the phone's hardware one alike ("The clients' platform status (noVerification) is
 * restricted"). The Android TV app's token (the apps API's `androidtv` session-token, which the TV
 * build already uses, see paramount.js) is granted.
 *
 * The apps API doesn't take the website's sign-in, so the app signs in as a TV does, once: it asks
 * for an activation code (`ott/auth/code.json`), the user confirms it on the website's
 * paramountplus.com/activate/androidtv page (already signed in there, see [ParamountLinkActivity]),
 * and the app's check (`ott/auth/status.json`) then gets the TV sign-in's cookies. Those are kept in
 * the app's own storage, never in WebView's cookies: the website's sign-in, on the same domain, is
 * left as it is.
 *
 * Every apps API request carries an app token (`at`): the TV builds' secret, AES-encrypted with a
 * fresh IV, as the LG build makes it (its build's `api.salt` and `authTokenPrefix`; see [AppKeys]).
 */
object ParamountSession {

    const val ORIGIN = "https://www.paramountplus.com"
    /** The apps API and the platform named in its paths: built in, or the remote config's (see [RemoteConfig]). */
    private val api get() = RemoteConfig.value("paramount.api") ?: "$ORIGIN/apps-api"
    private val platform get() = RemoteConfig.value("paramount.platform") ?: "androidtv"
    const val ACTIVATE_PAGE = "$ORIGIN/activate/androidtv/"
    private const val TAG = "CB2paramount"
    private const val PREFS = "paramount-app"
    private const val COOKIES = "cookies"
    private const val DEVICE = "device"
    private const val PENDING = "pending"

    /**
     * The TV build's app keys: its api.salt (hex: the AES-256 key), its authTokenPrefix and its
     * platform secret. They are not in the source: they come with the remote config
     * ([RemoteConfig.PARAMOUNT_KEYS]); until the app has one, the settings that need them are off
     * (the TV page's own player plays, see [RemoteConfig.offReason]).
     */
    data class AppKeys(val salt: String, val prefix: String, val secret: String)

    /** Paramount+ needs app keys the app doesn't have yet (no remote config). */
    class NoAppKeys : IOException("no Paramount+ app keys yet (they come with the remote config)")

    /** The app keys from the remote config (read first with [context] if given), or [NoAppKeys] (logged). */
    @Throws(IOException::class)
    fun appKeys(context: Context? = null): AppKeys {
        context?.let { RemoteConfig.get(it) }
        val (salt, prefix, secret) = RemoteConfig.PARAMOUNT_KEYS.map { RemoteConfig.value(it) }
        if (salt != null && prefix != null && secret != null) return AppKeys(salt, prefix, secret)
        Log.w(TAG, "no app keys in the remote config yet: the app's player can't ask Paramount+")
        throw NoAppKeys()
    }

    /** A fresh app token: [2-byte IV length][IV][AES-CBC("prefix|secret")], base64. */
    @Throws(IOException::class)
    fun appToken(keys: AppKeys = appKeys(), random: SecureRandom = SecureRandom()): String {
        val iv = ByteArray(16).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(hex(keys.salt), "AES"), IvParameterSpec(iv))
        val sealed = cipher.doFinal((keys.prefix + keys.secret).toByteArray())
        val all = ByteArray(2 + iv.size + sealed.size)
        all[1] = iv.size.toByte()
        iv.copyInto(all, 2)
        sealed.copyInto(all, 2 + iv.size)
        return java.util.Base64.getEncoder().encodeToString(all)
    }

    private fun hex(text: String) = ByteArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    // ---- The app's sign-in (kept in its own storage) ----

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** True once the app has its TV sign-in. */
    fun linked(context: Context) = !prefs(context).getString(COOKIES, null).isNullOrEmpty()

    /** Forgets the app's TV sign-in (Paramount+ no longer takes it). */
    fun unlink(context: Context) = prefs(context).edit().remove(COOKIES).apply()

    /** This app's device id for Paramount+ (made once). */
    private fun deviceId(context: Context): String = prefs(context).getString(DEVICE, null)
        ?: UUID.randomUUID().toString().replace("-", "").take(16).also { prefs(context).edit().putString(DEVICE, it).apply() }

    /** An activation code waiting for the user to confirm it: [code] to type, [deviceToken] for the check. */
    data class Pending(val code: String, val deviceToken: String, val retryMs: Long, val until: Long)

    /** The code asked for earlier and still valid, else a new one (network: background thread). */
    @Throws(IOException::class)
    fun activationCode(context: Context): Pending {
        val now = System.currentTimeMillis()
        prefs(context).getString(PENDING, null)?.let { decodePending(it) }?.takeIf { it.until > now + 60_000 }?.let { return it }
        val answer = JSONObject(request("$api/v2.0/$platform/ott/auth/code.json?deviceId=${enc(deviceId(context))}&locale=en-US&at=${enc(appToken(appKeys(context)))}", null, post = true).body)
        val pending = parsePending(answer, now) ?: throw IOException("no activation code")
        prefs(context).edit().putString(PENDING, encodePending(pending)).apply()
        return pending
    }

    fun parsePending(answer: JSONObject, now: Long): Pending? {
        if (!answer.optBoolean("success")) return null
        val code = answer.optString("activationCode").ifEmpty { return null }
        val token = answer.optString("deviceToken").ifEmpty { return null }
        return Pending(code, token, answer.optLong("retryInterval", 5000).coerceAtLeast(2000), now + answer.optLong("retryDuration", 1_800_000))
    }

    private fun encodePending(p: Pending) = JSONObject().put("c", p.code).put("t", p.deviceToken).put("r", p.retryMs).put("u", p.until).toString()
    private fun decodePending(text: String) = runCatching {
        val j = JSONObject(text)
        Pending(j.getString("c"), j.getString("t"), j.getLong("r"), j.getLong("u"))
    }.getOrNull()

    /**
     * Asks whether the code has been confirmed; true (and the sign-in kept) once it has. Network:
     * background thread.
     */
    @Throws(IOException::class)
    fun checkActivation(context: Context, pending: Pending): Boolean {
        val url = "$api/v2.0/$platform/ott/auth/status.json?deviceId=${enc(deviceId(context))}&activationCode=${enc(pending.code)}&deviceToken=${enc(pending.deviceToken)}" +
            "&locale=en-US&at=${enc(appToken(appKeys(context)))}"
        val answer = request(url, null, post = true, errors = true)
        val json = runCatching { JSONObject(answer.body) }.getOrNull()
        Log.i(TAG, "activation check: HTTP ${answer.status}, success ${json?.optBoolean("success")}, fields ${json?.keys()?.asSequence()?.toList()}, message ${json?.optString("message")?.take(160)}, cookies ${answer.cookies.keys}")
        if (json?.optBoolean("success") != true || answer.cookies.isEmpty()) return false
        val cookies = answer.cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
        prefs(context).edit().putString(COOKIES, cookies).remove(PENDING).apply()
        return true
    }

    // ---- Playback ----

    /** What the Android TV app is given to play a title: the licence token and server, and its stream. */
    data class Token(val session: String, val license: String, val streamingUrl: String?)

    /**
     * The Android TV session token for [contentId] (network: background thread), asked with the
     * app's own sign-in (phones), or with [pageCookies], the TV page's (TVs: its sign-in is the TV
     * app's, which the apps API takes as it is). Throws [NotSignedIn] if Paramount+ doesn't take the
     * sign-in (the app's own is then forgotten).
     *
     * Asked plainly, as the Android TV app does, the token names the Android TV stream: one Period
     * without ads, with Dolby Vision, HDR10 and SDR versions up to 2160p. (The TV page asks it with
     * the PS4 profile's platform and model, which gets a stream without the 1440p and 2160p versions
     * and the parameters for Google's DAI, which puts the ads in.)
     */
    @Throws(IOException::class)
    fun token(context: Context, contentId: String, pageCookies: String? = null): Token {
        val cookies = pageCookies ?: prefs(context).getString(COOKIES, null) ?: throw NotSignedIn()
        val answer = request("$api/v3.1/$platform/irdeto-control/session-token.json?contentId=${enc(contentId)}&locale=en-US&at=${enc(appToken(appKeys(context)))}", cookies)
        val json = JSONObject(answer.body)
        if (json.has("isLoggedIn") && !json.optBoolean("isLoggedIn")) {
            if (pageCookies == null) unlink(context)
            throw NotSignedIn()
        }
        return parseToken(json) ?: throw IOException("no session token: ${json.optString("errors").take(120)}")
    }

    /**
     * TVs: the TV page's sign-in, WebView's cookies for Paramount+ (the TV web app signs in to the
     * apps API with a code, as a TV), or null if it has none. Sent only with the token request.
     */
    fun pageCookies(): String? = CookieManager.getInstance().getCookie(ORIGIN)?.takeIf { it.isNotBlank() }

    fun parseToken(json: JSONObject): Token? {
        val session = json.optString("ls_session").ifEmpty { return null }
        val url = json.optString("url").ifEmpty { return null }
        // The TV builds are handed PlayReady's server; Widevine's is beside it.
        val license = url.replace("/playready/rightsmanager.asmx", "/widevine/getlicense")
        return Token(session, license, json.optString("streamingUrl").ifEmpty { null })
    }

    class NotSignedIn : IOException("not signed in")

    /**
     * The account and profile of the sign-in used for the token (see [token]): the apps API's login
     * status, asked as the Android TV app; null if it names none. Network: background thread.
     */
    @Throws(IOException::class)
    fun account(context: Context, pageCookies: String? = null): WatchProgress.Account? {
        val cookies = pageCookies ?: prefs(context).getString(COOKIES, null) ?: return null
        return WatchProgress.parseAccount(request("$api/v3.0/$platform/login/status.json?locale=en-US&at=${enc(appToken(appKeys(context)))}", cookies).body)
    }

    /** The episode after [contentId] of show [showId] (Paramount+'s own "up next"; no sign-in needed). */
    @Throws(IOException::class)
    fun next(contentId: String, showId: String): PlayerTitle? = PlutoSession.parseNext(
        request("$api/v3.0/$platform/video/autoplay/next-item.json?contentId=${enc(contentId)}&contentType=show&showId=${enc(showId)}" +
            "&locale=en-US&at=${enc(appToken())}", null).body,
        showId,
    )

    /**
     * The picture of [contentId] (its 16:9 thumbnail), from the apps API's video item
     * (`video/cid/<id>.json`, as the Android TV app reads a title; no sign-in needed), or null.
     * For a title handed over without one (the TV page hadn't read its catalogue item). Network:
     * background thread.
     */
    fun picture(context: Context, contentId: String): String? = runCatching {
        parsePicture(request("$api/v2.0/$platform/video/cid/${enc(contentId)}.json?locale=en-US&at=${enc(appToken(appKeys(context)))}", null).body, contentId)
    }.onFailure { Log.w(TAG, "no picture for the title: $it") }.getOrNull()

    /** The picture an apps API video answer names for [contentId] (its itemList), or null. */
    fun parsePicture(answer: String, contentId: String): String? {
        val items = JSONObject(answer).optJSONArray("itemList") ?: return null
        val all = (0 until items.length()).mapNotNull { items.optJSONObject(it) }
        val mine = all.filter { it.optString("contentId") == contentId }.ifEmpty { all }
        return mine.firstNotNullOfOrNull { PlayerTitle.pictureOf(it) }
    }

    // ---- The website's title page ----

    /** A title as the website's video page describes it. */
    data class PageTitle(
        val title: PlayerTitle,
        /** The title's own DASH stream, without ads (the website's player gets ads put in by Google's DAI). */
        val streamingUrl: String?,
        /** Where the website would start it (s; its "continue watching" time), or null. */
        val resume: Long?,
        /** The title's picture (https), for the media notification, or null. */
        val artwork: String? = null,
    )

    /** The video page of [contentId] ([path], e.g. /shows/video/<id>/), read with the website's sign-in. */
    @Throws(IOException::class)
    fun page(path: String, contentId: String, userAgent: String): PageTitle {
        val url = ORIGIN + path
        val html = request(url, CookieManager.getInstance().getCookie(url), userAgent = userAgent, accept = "text/html").body
        return parsePage(html, contentId) ?: throw IOException("no title data on the page")
    }

    /** The title in a video page's `player.apiMetadata` (and its `medTime`), or null. */
    fun parsePage(html: String, contentId: String): PageTitle? {
        val meta = jsonAfter(html, "player.apiMetadata = ") ?: return null
        if (meta.optString("contentId") != contentId) return null
        fun text(key: String) = meta.optString(key).ifEmpty { null }?.takeIf { it != "null" }
        val series = text("seriesTitle")
        val episode = meta.optBoolean("fullEpisode") && series != null && text("episodeNum") != null
        val name = text("label") ?: text("title").orEmpty()
        val title = PlayerTitle(
            id = contentId,
            name = name,
            series = if (episode) series else null,
            season = if (episode) text("seasonNum") else null,
            episode = if (episode) text("episodeNum") else null,
            showId = if (episode) meta.optLong("cbsShowId").takeIf { it > 0 }?.toString() else null,
        )
        val resume = Regex("\"medTime\":(\\d+)").find(html)?.groupValues?.get(1)?.toLongOrNull()?.takeIf { it > 0 }
        return PageTitle(title, text("streamingUrl"), resume, artwork(meta, html))
    }

    /**
     * The title's picture: the player data's own thumbnail where it names one, else the page's
     * schema.org VideoObject (`"thumbnailUrl":"https://thumbnails.cbsig.net/…_1920x1080.jpg"`).
     */
    private fun artwork(meta: JSONObject, html: String): String? {
        for (key in listOf("thumbnail", "thumbnailUrl", "image")) {
            meta.optString(key).takeIf { it.startsWith("https://") }?.let { return it }
        }
        return Regex("\"thumbnailUrl\"\\s*:\\s*\"(https:[^\"]+)\"").find(html)?.groupValues?.get(1)?.replace("\\/", "/")
    }

    /** The JSON object that follows [marker] in [text] (balanced braces, strings respected). */
    private fun jsonAfter(text: String, marker: String): JSONObject? {
        val start = text.indexOf(marker).takeIf { it >= 0 }?.let { it + marker.length } ?: return null
        if (start >= text.length || text[start] != '{') return null
        var depth = 0
        var inString = false
        var i = start
        while (i < text.length) {
            val c = text[i]
            if (inString) {
                if (c == '\\') i++ else if (c == '"') inString = false
            } else when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> if (--depth == 0) return runCatching { JSONObject(text.substring(start, i + 1)) }.getOrNull()
            }
            i++
        }
        return null
    }

    // ---- Network ----

    class Answer(val status: Int, val body: String, val cookies: Map<String, String>)

    /** A request to Paramount+ with only the [cookies] given (never WebView's own, see the top). */
    @Throws(IOException::class)
    private fun request(url: String, cookies: String?, post: Boolean = false, userAgent: String = RemoteConfig.value("paramount.appUserAgent") ?: USER_AGENT, accept: String = "application/json", errors: Boolean = false): Answer {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = true
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", userAgent)
            connection.setRequestProperty("Accept", accept)
            cookies?.let { connection.setRequestProperty("Cookie", it) }
            if (post) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.outputStream.use { }
            }
            val status = connection.responseCode
            val set = linkedMapOf<String, String>()
            connection.headerFields.filterKeys { it != null && it.equals("Set-Cookie", ignoreCase = true) }.values.flatten().forEach { line ->
                val pair = line.substringBefore(';')
                val name = pair.substringBefore('=').trim()
                val value = pair.substringAfter('=', "").trim()
                if (name.isNotEmpty() && value.isNotEmpty() && !line.contains("Max-Age=0", ignoreCase = true)) set[name] = value
            }
            val stream = if (status < 400) connection.inputStream else connection.errorStream
            val body = stream?.use { it.readBytes().decodeToString() }.orEmpty()
            if (status >= 400 && !errors) throw IOException("HTTP $status from ${url.substringBefore('?')}")
            return Answer(status, body, set)
        } finally {
            connection.disconnect()
        }
    }

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    /** The Android TV app's requests name no browser. */
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 12; SHIELD Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    private const val TIMEOUT_MS = 15_000
}
