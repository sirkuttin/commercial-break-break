package com.commercialbreakbreak.app

import android.content.Context
import org.json.JSONObject
import java.io.IOException

/**
 * Pluto TV's titles in the app's own HD player ([NativePlayerActivity]), for the pluto.nativePlayer
 * mod: the page's play request (pluto-native.js) and [PlutoSource], where the player gets Pluto's
 * HD stream from.
 */
object PlutoNative {

    const val MOD = "pluto.nativePlayer"
    const val SCRIPT = "pluto-native.js"

    /**
     * True if the device's Widevine is hardware-backed (L1). Only then does the native player take
     * over: elsewhere it could only get the software level's 576p, as the page does.
     */
    fun hardwareL1(): Boolean = NativePlayer.hardwareL1()

    /** True if Pluto's on-demand titles go to the native player here (the mod is on and the device has L1). */
    fun enabled(service: Service, mods: Mods.State, tv: Boolean) =
        tv && service.id == "pluto" && mods.on(MOD) && hardwareL1()

    /** A play request from the page: what to play, where the page would start it (s), and its session start. */
    data class Request(
        val title: PlayerTitle, val pageStart: Long?, val page: PlutoSession.PageStart,
        /** "Start over" was chosen on the title's page: from the beginning, whatever was saved. */
        val restart: Boolean = false,
    )

    /** The page's message (see pluto-native.js), or null if it isn't a usable play request. */
    fun parse(message: String): Request? = runCatching {
        val json = JSONObject(message)
        if (json.optString("type") != "play") return null
        val id = json.optString("contentId").ifEmpty { return null }
        val title = json.optJSONObject("title") ?: JSONObject()
        fun text(key: String) = title.optString(key).ifEmpty { null }?.takeIf { it != "null" }
        val name = text("name").orEmpty()
        // Pluto files a film under a "series" of its own name: no series line for it.
        val series = text("series")?.takeIf { !it.equals(name, ignoreCase = true) }
        Request(
            PlayerTitle(id, name, series, text("season"), text("episode"), text("showId"), PlayerTitle.picture(text("artwork"))),
            if (json.isNull("start") || !json.has("start")) null else json.optDouble("start").toLong(),
            PlutoSession.PageStart(json.getString("startUrl"), json.getString("startBody")),
            json.optBoolean("restart"),
        )
    }.getOrNull()
}

/**
 * Pluto's HD stream for a title handed over by its page (see [PlutoSession]): a session of the
 * app's own as Pluto's Android TV app at L1 (1080p), else as the page's app at L1 (720p); the ad
 * breaks cut from the manifest while pluto.ads is on; Pluto's own "up next".
 */
class PlutoSource(
    private val context: Context,
    private val request: PlutoNative.Request,
    private val userAgent: String,
) : PlayerSource {
    override val service = "pluto"
    override val serviceName = "Pluto TV"
    override val page = PlutoCB2::class.java
    override val first get() = request.title
    override val pageStart get() = request.pageStart
    override val restart get() = request.restart
    override val pageCanPlay = true
    /** Pluto's web player plays at up to 576p (1024x576), see [PlutoSession]. */
    override val pageHeight = 576
    override val words = PlayerSource.Words(
        starting = "Starting in HD…",
        retrying = "Trying again…",
        playerName = "HD player",
        back = "Back to Pluto",
        pagePlays = "HD didn't start. Playing in Pluto's own player.",
        pageGoesOn = "HD playback stopped. Continuing in Pluto's own player.",
        pageAsGood = "HD isn't available on this TV. Playing in Pluto's own player.",
    )

    private val identities = PlutoSession.identities(request.page)
    /** The session the playing title was started with (for the next episode). */
    @Volatile private var session: PlutoSession.Session? = null

    override fun stream(title: PlayerTitle, way: Int): PlayerStream? {
        val identity = identities.getOrNull(way) ?: return null
        val page = request.page
        try {
            val session = PlutoSession.session(page, identity, userAgent)
            val at = page.appToken ?: throw IOException("no app token")
            val answer = PlutoSession.request(PlutoSession.streamingUrl(title.id, identity.level, at), userAgent, session.jwt)
            val manifest = PlutoSession.manifestUrl(answer) ?: throw IOException("no DASH stream")
            this.session = session
            val headers = mapOf("Authorization" to "Bearer ${session.jwt}", "Origin" to PlutoSession.ORIGIN)
            val strip = Mods.state(context, service, true).on(ADS)
            return PlayerStream(
                manifest = manifest,
                license = PlutoSession.LICENSE,
                licenseHeaders = headers,
                headers = headers + ("x-api-access-token" to at),
                userAgent = userAgent,
                rewrite = if (strip) { body -> PlutoAds.strip(body) } else null,
                rewriteMod = ADS,
                describe = PlutoSession.describe(session.jwt),
                mixedClear = true,
            )
        } catch (e: IOException) {
            PlutoSession.forget(identity)
            throw IOException("${identity.appName ?: "page app"} ${identity.level}: ${e.message}", e)
        } catch (e: Exception) {
            PlutoSession.forget(identity)
            throw IOException("${identity.appName ?: "page app"} ${identity.level}: $e", e)
        }
    }

    override fun failed(way: Int) {
        identities.getOrNull(way)?.let { PlutoSession.forget(it) }
    }

    override fun next(title: PlayerTitle): PlayerTitle? {
        val showId = title.showId ?: return null
        val session = session ?: return null
        val at = request.page.appToken ?: return null
        val found = PlutoSession.parseNext(PlutoSession.request(PlutoSession.nextItemUrl(title.id, showId, at), userAgent, session.jwt), showId)
        return found?.let { if (it.series == null) it.copy(series = title.series) else it }
    }

    /** The picture Pluto's catalogue named for the title (see pluto-native.js), else its still on Pluto's image server. */
    override fun artwork(title: PlayerTitle): String? = title.artwork ?: PlutoSession.artwork(title.id)

    /** Pluto's "Continue watching", for the account the page uses (its sign-in, or its guest account). */
    override val progress by lazy {
        WatchProgress.Reporter(WatchProgress.PLUTO, serviceName) { PlutoSession.account(request.page, userAgent) }
    }

    private companion object {
        const val ADS = "pluto.ads"
    }
}
