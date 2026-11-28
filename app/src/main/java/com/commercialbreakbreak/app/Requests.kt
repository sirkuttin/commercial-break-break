package com.commercialbreakbreak.app

import android.net.Uri
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Ad blocking and response rewriting for a service's pages, called from WebView's
 * shouldInterceptRequest (on a background thread) for every request the page makes.
 */
class Requests(private val service: Service, private val userAgent: String) {

    /** A replacement response, or null to let WebView load the request itself. */
    fun intercept(request: WebResourceRequest): WebResourceResponse? {
        val url = request.url
        val host = url.host ?: return null
        if (BLOCKLIST.any { it.matches(host) }) {
            Log.i(TAG, "blocked ${url.toString().take(120)}")
            return blocked()
        }
        if (request.method != "GET") return null
        val path = url.path ?: return null
        return when {
            host.endsWith(".pluto.tv") && PLUTO_EPISODE.containsMatchIn(path) -> rewrite(request) { PlutoAds.strip(it) }
            // Pluto's player shows a title's running time from its playout session, which lists the
            // ad clips at their original places; with the ads removed from the manifest it showed
            // a 1:32 movie as 1:15. Without the session it uses the video's own (now real) length.
            host.endsWith(".pluto.tv") && path.endsWith("/playout/v3/session.json") -> blocked()
            host == "www.youtube.com" && path.startsWith(SPONSORBLOCK_PATH) -> sponsorBlock(url)
            else -> null
        }
    }

    /**
     * An empty response without CORS headers: to the page's script it is a failed cross-origin
     * request (like a cancelled one), and as a video it fails to load. Either way the service skips
     * the ad break.
     */
    private fun blocked() = WebResourceResponse("text/plain", "utf-8", 204, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    /**
     * Loads the request here instead of in WebView and hands the page [change]'s version of the
     * body (or the original if [change] returns null). The page's headers and cookies go along,
     * and the response keeps its CORS headers, so the page can't tell the difference.
     */
    private fun rewrite(request: WebResourceRequest, change: (ByteArray) -> ByteArray?): WebResourceResponse? {
        val url = request.url.toString()
        return try {
            val connection = URL(url).openConnection() as HttpURLConnection
            request.requestHeaders
                // Leave compression to HttpURLConnection, so the body arrives decoded.
                .filterKeys { !it.equals("Accept-Encoding", ignoreCase = true) }
                .forEach { (name, value) -> connection.setRequestProperty(name, value) }
            connection.setRequestProperty("User-Agent", userAgent)
            CookieManager.getInstance().getCookie(url)?.let { connection.setRequestProperty("Cookie", it) }
            val status = connection.responseCode
            val body = (if (status < 400) connection.inputStream else connection.errorStream)?.use { it.readBytes() } ?: ByteArray(0)
            connection.headerFields["Set-Cookie"]?.forEach { CookieManager.getInstance().setCookie(url, it) }

            val output = if (status == 200) {
                runCatching { change(body) }.onFailure { Log.w(TAG, "response left unchanged: $it") }.getOrNull() ?: body
            } else {
                body
            }
            val headers = connection.headerFields
                .filterKeys { it != null && it.lowercase() !in DROPPED_HEADERS }
                .mapValues { it.value.joinToString(", ") }
                .toMutableMap()
            if (headers.keys.none { it.equals("Access-Control-Allow-Origin", ignoreCase = true) }) {
                headers["Access-Control-Allow-Origin"] = service.origin
                headers["Access-Control-Allow-Credentials"] = "true"
            }
            val type = (connection.contentType ?: "application/octet-stream").substringBefore(";").trim()
            WebResourceResponse(
                type, "utf-8", status, connection.responseMessage?.ifEmpty { null } ?: "OK", headers,
                ByteArrayInputStream(output),
            )
        } catch (e: Exception) {
            // Let WebView load it unchanged rather than break playback.
            Log.w(TAG, "couldn't load $url: $e")
            null
        }
    }

    /**
     * SponsorBlock lookups for youtube.js. YouTube's page may only connect to its own and Google's
     * servers (Content-Security-Policy connect-src), so the page asks its own origin under
     * [SPONSORBLOCK_PATH] and the request is answered from sponsor.ajay.app here. The lookup is by
     * the first 4 hex digits of the video ID's SHA-256, so the server never learns the video.
     */
    private fun sponsorBlock(url: Uri): WebResourceResponse {
        val prefix = url.path!!.removePrefix(SPONSORBLOCK_PATH)
        if (!Regex("[0-9a-f]{4}").matches(prefix)) return json(400, "Bad Request", "[]")
        return try {
            val query = url.encodedQuery?.let { "?$it" } ?: ""
            val connection = URL("https://sponsor.ajay.app/api/skipSegments/$prefix$query").openConnection() as HttpURLConnection
            val status = connection.responseCode
            // 404 = no segments for any video with this prefix.
            if (status != 200) return json(200, "OK", "[]")
            json(200, "OK", connection.inputStream.use { it.readBytes().decodeToString() })
        } catch (e: Exception) {
            Log.w(TAG, "sponsorblock lookup failed: $e")
            json(200, "OK", "[]")
        }
    }

    private fun json(status: Int, reason: String, body: String) =
        WebResourceResponse("application/json", "utf-8", status, reason, emptyMap(), ByteArrayInputStream(body.toByteArray()))

    /** A blocked host; [only], when set, narrows a "*." wildcard to hostnames matching it. */
    private class Blocked(val host: String, val only: Regex? = null) {
        fun matches(hostname: String): Boolean {
            val hit = if (host.startsWith("*.")) {
                hostname == host.drop(2) || hostname.endsWith(host.drop(1))
            } else {
                hostname == host
            }
            return hit && (only == null || only.containsMatchIn(hostname))
        }
    }

    companion object {
        private const val TAG = "CB2"

        const val SPONSORBLOCK_PATH = "/cb2-sponsorblock/"

        // On-demand titles only; live channels use .../stitch/dash/channel/...
        private val PLUTO_EPISODE = Regex("^/apps-api/playout/[^/]+/stitch/dash/episode/")

        // Recomputed for the new body, or no longer true of it.
        private val DROPPED_HEADERS = setOf("content-length", "content-encoding", "transfer-encoding", "content-type")

        // Ad request hosts. A blocked ad request makes the service skip the ad break.
        private val BLOCKLIST = listOf(
            // Tubi's ad server (rainmaker*.production-public.tubi.io) decides each ad break.
            // Tested: with it blocked, the movie starts at once and plays normally.
            Blocked("*.production-public.tubi.io", only = Regex("^rainmaker\\d*\\.")),
            // Tubi's ad videos.
            Blocked("ark.tubi.video"),

            // Third-party ad and ad-measurement servers seen on Tubi's pages.
            Blocked("*.amazon-adsystem.com"),
            Blocked("*.doubleclick.net"),
            Blocked("imasdk.googleapis.com"),
        )
    }
}
