package com.commercialbreakbreak.app

import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.webkit.ServiceWorkerClientCompat
import androidx.webkit.ServiceWorkerControllerCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.net.HttpURLConnection
import java.net.URL

/**
 * Ad blocking and response rewriting for a service's pages, called from WebView's
 * shouldInterceptRequest (on a background thread) for every request the page makes. The ad rules
 * are the service's ads mod (tubi.ads, pluto.ads, ...; see [Mods]) and apply while it is on.
 */
class Requests(
    private val service: Service,
    private val userAgent: String,
    /** The service's mods as they are now (updated by the activity as they change). */
    @Volatile var mods: Mods.State,
    /** Tells the mod's health that it acted (see [Mods.acted]). */
    private val acted: (String) -> Unit,
) {
    /** The service's ads mod is on (a service without one has no ad rules but the core ones). */
    private val adsOn: Boolean get() = Mods.byId(ADS_MOD.format(service.id)) == null || mods.on(ADS_MOD.format(service.id))

    /** The path of the page the service is on now, for [isLivePage]. */
    @Volatile private var pagePath: String? = null

    fun pageChanged(url: String) {
        pagePath = Uri.parse(url).path
    }

    private val onLivePage: Boolean get() = isLivePage(service.id, pagePath)

    private fun blockedAd(request: WebResourceRequest): WebResourceResponse {
        Cb2Log.i(TAG, "blocked ${request.url.toString().take(120)}")
        acted(ADS_MOD.format(service.id))
        return if (request.url.host == TUBI_DISPLAY_ADS) noDisplayAds(request) else blocked()
    }

    /** PlutoAds.strip, reporting a manifest it changed. */
    private fun stripPluto(manifest: ByteArray): ByteArray? = PlutoAds.strip(manifest)?.also { acted(PLUTO_ADS) }

    /** A replacement response, or null to let WebView load the request itself. */
    fun intercept(request: WebResourceRequest): WebResourceResponse? {
        if (service.onPhone) return interceptPhone(request)
        val url = request.url
        val host = url.host ?: return null
        if (adsOn && isAd(service.id, false, host, url.path, onLivePage)) return blockedAd(request)
        if (request.method != "GET") return null
        val path = url.path ?: return null
        return when {
            adsOn && isPlutoTitle(false, host, path) -> rewrite(request) { stripPluto(it) }
            // Pluto's player shows a title's running time from its playout session, which lists the
            // ad clips at their original places; with the ads removed from the manifest it showed
            // a 1:32 movie as 1:15. Without the session it uses the video's own (now real) length.
            // Answered with an empty session rather than blocked: a failed request was asked again
            // up to 20 times (every title, live channels too); an empty one (no clips, no next
            // update) is taken as it is and not asked for again.
            host.endsWith(".pluto.tv") && adsOn && path.endsWith("/playout/v3/session.json") -> emptySession()
            host == "www.youtube.com" && path.startsWith(SPONSORBLOCK_PATH) -> sponsorBlock(url)
            else -> null
        }
    }

    /**
     * The mobile websites' rules. They fetch their ads differently from the TV apps, so these were
     * worked out (and tested) on a phone separately.
     */
    private fun interceptPhone(request: WebResourceRequest): WebResourceResponse? {
        val url = request.url
        val host = url.host ?: return null
        if (adsOn && isAd(service.id, true, host, url.path, onLivePage)) return blockedAd(request)
        val path = url.path ?: return null
        if (request.method != "GET") return null
        return when {
            // The website's on-demand manifests are the TV app's, under another path.
            adsOn && isPlutoTitle(true, host, path) -> rewrite(request) { stripPluto(it) }
            // As on TV (see intercept): an empty session, not a failure, which the site asked again
            // 20 times in a quarter of a second.
            host.endsWith(".pluto.tv") && adsOn && path.endsWith("/v3/session.json") && path.contains("/playout/") -> emptySession()
            YOUTUBE_HOSTS.contains(host) && path.startsWith(SPONSORBLOCK_PATH) -> sponsorBlock(url)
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
                runCatching { change(body) }.onFailure { Cb2Log.w(TAG, "response left unchanged: $it") }.getOrNull() ?: body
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
            Cb2Log.w(TAG, "couldn't load $url: $e")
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
            Cb2Log.w(TAG, "sponsorblock lookup failed: $e")
            json(200, "OK", "[]")
        }
    }

    /** An empty playout session for Pluto's player, on TV and the website (see [intercept]), readable cross-origin. */
    private fun emptySession() = WebResourceResponse(
        "application/json", "utf-8", 200, "OK",
        mapOf("Access-Control-Allow-Origin" to service.origin, "Access-Control-Allow-Credentials" to "true"),
        ByteArrayInputStream("{}".toByteArray()),
    )

    /**
     * "No ads" for Tubi's pause and home screen ads: its home screen asked again after a failed
     * request (5 times in 9 seconds). It posts JSON, so the browser first asks permission (OPTIONS).
     */
    private fun noDisplayAds(request: WebResourceRequest): WebResourceResponse {
        val asked = request.requestHeaders.entries
            .firstOrNull { it.key.equals("Access-Control-Request-Headers", ignoreCase = true) }?.value
        return WebResourceResponse(
            "application/json", "utf-8", 200, "OK",
            mapOf(
                "Access-Control-Allow-Origin" to service.origin,
                "Access-Control-Allow-Credentials" to "true",
                "Access-Control-Allow-Methods" to "GET, POST, OPTIONS",
                "Access-Control-Allow-Headers" to (asked ?: "content-type"),
            ),
            ByteArrayInputStream("{}".toByteArray()),
        )
    }

    private fun json(status: Int, reason: String, body: String) =
        WebResourceResponse("application/json", "utf-8", status, reason, emptyMap(), ByteArrayInputStream(body.toByteArray()))

    /** A blocked host; [only], when set, narrows a "*." wildcard to hostnames matching it. */
    internal class Blocked(val host: String, val only: Regex? = null) {
        fun matches(hostname: String): Boolean {
            val hit = if (host.startsWith("*.")) {
                hostname == host.drop(2) || hostname.endsWith(host.drop(1))
            } else {
                hostname == host
            }
            return hit && (only == null || only.containsMatchIn(hostname))
        }
    }

    /** Requests under [prefix] on [domain] or its subdomains: ads from hosts that also serve the service itself. */
    internal class BlockedPath(val domain: String, val prefix: String) {
        fun matches(hostname: String, path: String) =
            (hostname == domain || hostname.endsWith(".$domain")) && path.startsWith(prefix)
    }

    /** True for a request to one of the service's own domains (see [Service.Phone.domains]). */
    private fun isOwn(request: WebResourceRequest): Boolean {
        val host = request.url.host ?: return false
        return service.phone?.domains.orEmpty().any { host == it || host.endsWith(".$it") }
    }

    companion object {
        private const val TAG = "CB2"

        /** The open phone services, for their service workers' requests. */
        private val open = CopyOnWriteArrayList<Requests>()

        /**
         * Applies [requests]'s rules to its website's service workers too (until [forget]). The
         * websites run service workers that make some of the page's requests themselves; WebView
         * reports those to one app-wide client, not to the page's, and doesn't say which page
         * they're for, so they are matched to a service by its domains.
         */
        fun watchServiceWorkers(requests: Requests) {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_BASIC_USAGE) ||
                !WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_SHOULD_INTERCEPT_REQUEST)
            ) return
            open.add(requests)
            ServiceWorkerControllerCompat.getInstance().setServiceWorkerClient(object : ServiceWorkerClientCompat() {
                override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? =
                    open.firstOrNull { it.isOwn(request) }?.intercept(request)
            })
        }

        fun forget(requests: Requests) {
            open.remove(requests)
        }

        const val SPONSORBLOCK_PATH = "/cb2-sponsorblock/"

        /**
         * True for one of [serviceId]'s ad requests, blocked while its ads mod is on: the TV apps'
         * hosts, or on a phone ([onPhone]) the website's hosts and paths (see RequestsTest). On a
         * live channel's page ([onLivePage]) the hosts that carry its stream are never blocked.
         */
        internal fun isAd(serviceId: String, onPhone: Boolean, host: String, path: String?, onLivePage: Boolean = false): Boolean =
            if (onLivePage && LIVE_STREAM_HOSTS[serviceId]?.contains(host) == true) {
                false
            } else if (!onPhone) {
                BLOCKLIST.any { it.matches(host) }
            } else {
                PHONE_BLOCKLISTS[serviceId].orEmpty().any { it.matches(host) } ||
                    (path != null && PHONE_BLOCKED_PATHS[serviceId].orEmpty().any { it.matches(host, path) })
            }

        /** True for a page of a service's live TV (a channel's player, or the guide with its live picture). */
        internal fun isLivePage(serviceId: String, path: String?): Boolean =
            serviceId == "tubi" && path != null && TUBI_LIVE_PAGE.containsMatchIn(path)

        /** True for a Pluto movie's or episode's manifest (not a live channel's): its ads are cut out (PlutoAds). */
        internal fun isPlutoTitle(onPhone: Boolean, host: String, path: String): Boolean =
            host.endsWith(".pluto.tv") && (if (onPhone) PLUTO_WEB_EPISODE else PLUTO_EPISODE).containsMatchIn(path)

        /** Each service's ads mod: tubi.ads, pluto.ads, ... */
        private const val ADS_MOD = "%s.ads"
        private const val PLUTO_ADS = "pluto.ads"

        // On-demand titles only; live channels use .../stitch/dash/channel/...
        private val PLUTO_EPISODE = Regex("^/apps-api/playout/[^/]+/stitch/dash/episode/")

        // /ott/live/<id> and /mode/live on TV, /live/<id> on the website.
        private val TUBI_LIVE_PAGE = Regex("^/(?:(?:ott|mode)/)?live(?:/|$)")

        // Hosts that serve a live channel's stream as well as ad videos (Tubi's ark.tubi.video): a
        // live stream's ads are part of it, and blocking its segments ended the stream ("problem
        // with live TV stream playback").
        private val LIVE_STREAM_HOSTS = mapOf("tubi" to setOf("ark.tubi.video"))

        // Recomputed for the new body, or no longer true of it.
        private val DROPPED_HEADERS = setOf("content-length", "content-encoding", "transfer-encoding", "content-type")

        // Ad request hosts. A blocked ad request makes the service skip the ad break.
        private val BLOCKLIST = listOf(
            // Tubi's ad server (rainmaker*.production-public.tubi.io) decides each ad break.
            // Tested: with it blocked, the movie starts at once and plays normally.
            Blocked("*.production-public.tubi.io", only = Regex("^rainmaker\\d*\\.")),
            // Its picture and video ads outside the breaks, since December 2026: over a paused title
            // (/pause/v1, /pause/v2) and on the home screen (/<id>/inapp). Its app uses the
            // host for nothing else. Answered with "no ads" (see noDisplayAds).
            Blocked(TUBI_DISPLAY_ADS),
            // Tubi's ad videos.
            Blocked("ark.tubi.video"),

            // Third-party ad and ad-measurement servers seen on Tubi's pages.
            Blocked("*.amazon-adsystem.com"),
            Blocked("*.doubleclick.net"),
            Blocked("imasdk.googleapis.com"),
        )

        private const val TUBI_DISPLAY_ADS = "ads.production-public.tubi.io"

        private val YOUTUBE_HOSTS = setOf("m.youtube.com", "www.youtube.com")

        private val PLUTO_WEB_EPISODE = Regex("^/api/tn/video/playout/[^/]+/stitch/dash/episode/")

        // Ad request hosts of the websites (see interceptPhone), per service: YouTube's ads are
        // removed from its data instead (youtube-ads.js), and blocking its ad hosts can set off its
        // ad-blocker checks.
        private val PHONE_BLOCKLISTS = mapOf(
            // Tubi's website asks the same ad server as its TV app (rainmaker.../vod/WEB).
            "tubi" to listOf(
                Blocked("*.production-public.tubi.io", only = Regex("^rainmaker\\d*\\.")),
                Blocked(TUBI_DISPLAY_ADS),
                Blocked("ark.tubi.video"),
                Blocked("*.amazon-adsystem.com"),
                Blocked("*.doubleclick.net"),
                Blocked("imasdk.googleapis.com"),
            ),
            // Pluto's website covers a paused movie with an ad picture ("ADVERTISEMENT", "Click to
            // return to the video"), which it asks this server for.
            "pluto" to listOf(Blocked("service-ad-image.prd.pluto.tv")),
            // SoundCloud's ad impressions and clicks, and Pandora's ad server (SoundCloud's ad seller).
            "soundcloud" to listOf(
                Blocked("promoted.soundcloud.com"),
                Blocked("promoted.sndcdn.com"),
                Blocked("soundcloud-pax.pandora.com"),
                Blocked("*.doubleclick.net"),
                Blocked("imasdk.googleapis.com"),
            ),
            // Spotify's ad audio and pictures (its Ad Studio and in-house ad creatives) and its ad
            // event counter.
            "spotify" to listOf(
                Blocked("adstudio-assets.scdn.co"),
                Blocked("creativeservice-production.scdn.co"),
                Blocked("adeventtracker.spotify.com"),
                Blocked("*.doubleclick.net"),
            ),
        )

        // Ad requests to hosts that also serve the service itself (see interceptPhone), per service.
        private val PHONE_BLOCKED_PATHS = mapOf(
            // SoundCloud's web player asks api-mobi.soundcloud.com/audio-ads whether to play an ad
            // before a track.
            "soundcloud" to listOf(BlockedPath("soundcloud.com", "/audio-ads")),
            // Spotify's web player's ad decisions (spclient.wg.spotify.com/ad-logic/...).
            "spotify" to listOf(BlockedPath("spotify.com", "/ad-logic/")),
        )
    }
}
