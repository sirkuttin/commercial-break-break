package com.commercialbreakbreak.app

import android.content.Context
import android.content.Intent
import android.util.Log
import org.json.JSONObject
import java.io.IOException

/**
 * Paramount+'s movies and episodes in the app's own player.
 *
 * - Phones (the paramount.nativePlayer mod): the website's player can't play them on Android (see
 *   [ParamountSession]). paramount-native.js tells the app when the website opens a title's video
 *   page; the app reads the title from that page, gets the Android TV app's licence token for it,
 *   and plays its stream. The first time, the app has to be linked to the user's account once, like
 *   a TV ([ParamountLinkActivity]).
 * - TVs (the paramount.tvPlayer mod, on boxes with hardware Widevine): the TV web app plays them in
 *   WebView's software Widevine, at up to 1080p, without HDR, and with ad breaks stitched in (cut by
 *   paramount-ads.js). paramount-tv-native.js holds the page's licence token request for a movie or
 *   episode and hands the title over; the player asks for the Android TV token itself, with the TV
 *   page's own sign-in (no linking), and plays the stream that token names: the Android TV app's,
 *   without ads, in up to 4K with HDR10 and Dolby Vision versions (see [ParamountSource]).
 */
object ParamountNative {

    const val MOD = "paramount.nativePlayer"
    const val TV_MOD = "paramount.tvPlayer"
    const val TV_SCRIPT = "paramount-tv-native.js"
    const val ADS = "paramount.ads"
    private const val TAG = "CB2paramount"

    /** True if the website's movies and episodes go to the app's player here (a phone, with the mod on). */
    fun enabled(service: Service, mods: Mods.State, tv: Boolean) = !tv && service.id == "paramount" && mods.on(MOD)

    /**
     * True if the TV web app's movies and episodes go to the app's player here: a TV whose Widevine
     * is hardware-backed (L1; elsewhere the player could do no better than the page), with the mod
     * on and Remove ads on. With Remove ads off the page plays them with their ads, as chosen: the
     * Android TV stream the player plays has none.
     */
    fun tvEnabled(service: Service, mods: Mods.State, tv: Boolean) =
        tv && service.id == "paramount" && mods.on(TV_MOD) && mods.on(ADS) && NativePlayer.hardwareL1()

    /** A title the page opened: its id and its video page's path. */
    data class Request(val contentId: String, val path: String)

    /** The page's message (see paramount-native.js), or null if it isn't a usable play request. */
    fun parse(message: String): Request? = runCatching {
        val json = JSONObject(message)
        if (json.optString("type") != "play") return null
        val id = json.optString("contentId").takeIf { ID.matches(it) } ?: return null
        val path = json.optString("path").takeIf { PATH.matches(it) && it.contains(id) } ?: return null
        Request(id, path)
    }.getOrNull()

    /** A title the TV page was about to play: its details, where Paramount+ would start it (s), and "Start over". */
    data class TvRequest(val title: PlayerTitle, val pageStart: Long?, val restart: Boolean = false)

    /** The TV page's message (see paramount-tv-native.js), or null if it isn't a usable play request. */
    fun parseTv(message: String): TvRequest? = runCatching {
        val json = JSONObject(message)
        if (json.optString("type") != "title") return null
        val id = json.optString("contentId").takeIf { ID.matches(it) } ?: return null
        val details = json.optJSONObject("title") ?: JSONObject()
        fun text(key: String) = details.optString(key).ifEmpty { null }?.takeIf { it != "null" }
        // An episode has its series and numbers; a film is its name alone.
        val episode = details.optBoolean("fullEpisode") && text("series") != null && text("episode") != null
        val title = PlayerTitle(
            id = id,
            name = text("name").orEmpty(),
            series = if (episode) text("series") else null,
            season = if (episode) text("season") else null,
            episode = if (episode) text("episode") else null,
            showId = if (episode) text("showId")?.takeIf { it.all(Char::isDigit) } else null,
            artwork = PlayerTitle.picture(text("artwork")),
        )
        val start = if (json.isNull("start") || !json.has("start")) null else json.optDouble("start").toLong().takeIf { it > 0 }
        TvRequest(title, start, json.optBoolean("restart"))
    }.getOrNull()

    private val ID = Regex("[A-Za-z0-9_-]{8,64}")
    private val PATH = Regex("/(shows|movies)/video/[A-Za-z0-9_-]+/?")

    /** A title waiting for the app to be linked (see [ParamountLinkActivity]). */
    class Waiting(val request: Request, val userAgent: String, val answer: (NativePlayer.Ending?) -> Unit)

    @Volatile var waiting: Waiting? = null

    /** Plays [request] in the app's player, after linking the app first if it isn't yet. */
    fun play(context: Context, request: Request, userAgent: String, answer: (NativePlayer.Ending?) -> Unit) {
        if (!ParamountSession.linked(context)) {
            Log.i(TAG, "not linked yet: linking first")
            waiting?.answer?.invoke(NativePlayer.Ending.Done)
            waiting = Waiting(request, userAgent, answer)
            context.startActivity(Intent(context, ParamountLinkActivity::class.java))
            return
        }
        NativePlayer.begin(context, ParamountSource(context.applicationContext, request, userAgent), answer)
    }

    /** TVs: plays the TV page's title in the app's player (the page's sign-in is used: no linking). */
    fun playTv(context: Context, request: TvRequest, userAgent: String, answer: (NativePlayer.Ending?) -> Unit) {
        NativePlayer.begin(context, ParamountSource(context.applicationContext, request, userAgent), answer)
    }

    /** The app is linked: the title that was waiting plays. */
    fun linked(context: Context) {
        val w = waiting ?: return
        waiting = null
        NativePlayer.begin(context, ParamountSource(context.applicationContext, w.request, w.userAgent), w.answer)
    }

    /** Linking was given up: the page goes back from the title. */
    fun notLinked() {
        val w = waiting ?: return
        waiting = null
        w.answer(NativePlayer.Ending.Done)
    }
}

/**
 * A Paramount+ title for [NativePlayerActivity], with the Android TV app's licence token (the
 * licence comes from Irdeto with it).
 *
 * - Phones ([ParamountNative.Request]): its details and the website's resume point from its video
 *   page, and the title's own stream (its DASH without the ads Google's DAI puts into the website's,
 *   while paramount.ads is on; else the stream the token names).
 * - TVs ([ParamountNative.TvRequest]): its details and resume point from the TV page, the token asked
 *   with the TV page's sign-in, and the stream it names: one Period without ads, with Dolby Vision,
 *   HDR10 and SDR versions up to 2160p. Only the versions the screen shows are kept
 *   ([VideoRange.keep]): HDR goes to a screen that reports it; should that not start, smaller or
 *   SDR versions are tried (see tvWays). When none starts, or the box can only play it below the
 *   page's 1080p, the page plays it.
 */
class ParamountSource private constructor(
    private val context: Context,
    private val userAgent: String,
    private val request: ParamountNative.Request?,
    private val tvRequest: ParamountNative.TvRequest?,
) : PlayerSource {

    constructor(context: Context, request: ParamountNative.Request, userAgent: String) : this(context, userAgent, request, null)
    constructor(context: Context, request: ParamountNative.TvRequest, userAgent: String) : this(context, userAgent, null, request)

    private val tv = tvRequest != null

    override val service = "paramount"
    override val serviceName = "Paramount+"
    override val page = ParamountCB2::class.java
    override val restart = tvRequest?.restart ?: false
    /** On a TV the page plays the title itself if the player can't (its own player, ads cut). */
    override val pageCanPlay = tv
    /** The TV page plays up to 1080p (WebView's software Widevine); the player is used if it plays as well. */
    override val pageHeight = if (tv) PAGE_HEIGHT else 0
    override val pageHeightIsEnough = true
    override val words = if (tv) PlayerSource.Words(
        starting = "Starting…",
        retrying = "Trying again…",
        playerName = "player",
        back = "Back to Paramount+",
        pagePlays = "This title didn't start here. Playing in Paramount+'s own player.",
        pageGoesOn = "Playback stopped. Continuing in Paramount+'s own player.",
        pageAsGood = "This TV box can't play it better here. Playing in Paramount+'s own player.",
    ) else PlayerSource.Words(
        starting = "Starting…",
        retrying = "Trying again…",
        playerName = "player",
        back = "Back to Paramount+",
        cannotPlay = "Paramount+ didn't play this title here. Try it again in a while; live TV plays on the website as before.",
    )

    /** Each title's page details, read once (phones). */
    private val details = java.util.concurrent.ConcurrentHashMap<String, ParamountSession.PageTitle>()

    override var first: PlayerTitle = tvRequest?.title ?: PlayerTitle(request!!.contentId, "")
        private set
    override var pageStart: Long? = tvRequest?.pageStart
        private set

    /** Phones: the first title's name and resume point, from its page (a TV's came with the hand-over). */
    override fun prepare() {
        val request = request ?: return
        val read = runCatching { load(request.contentId, request.path) }.onFailure { Log.w(TAG, "title page: $it") }.getOrNull() ?: return
        first = read.title
        pageStart = read.resume
    }

    /** Reads a title's video page (network: background thread). */
    @Throws(IOException::class)
    private fun load(id: String, path: String): ParamountSession.PageTitle =
        details[id] ?: ParamountSession.page(path, id, userAgent).also { details[id] = it }

    override fun stream(title: PlayerTitle, way: Int): PlayerStream? {
        if (!tv) return phoneStream(title, way)
        // TVs: a title handed over without a picture has it looked up beside the token, and waited
        // for a little at most: it never holds the title up. (Phones read it from the title's page.)
        val picture = lookUps.submit { lookUpPicture(title) }
        val stream = tvStream(title, way)
        runCatching { picture.get(PICTURE_WAIT_MS, java.util.concurrent.TimeUnit.MILLISECONDS) }
        return stream
    }

    private fun phoneStream(title: PlayerTitle, way: Int): PlayerStream? {
        if (way > 0) return null
        val request = request!!
        // Episodes have /shows/video/<id>/ pages, films /movies/video/<id>/; the next episode is an episode.
        val path = if (title.id == request.contentId) request.path else "/shows/video/${title.id}/"
        val streamingUrl = runCatching { load(title.id, path).streamingUrl }.onFailure { Log.w(TAG, "title page: $it") }.getOrNull()
        val token = try {
            ParamountSession.token(context, title.id)
        } catch (e: ParamountSession.NotSignedIn) {
            throw PlayerRefusal("Paramount+ no longer accepts this app's link to your account. Open the title again to link it once more.")
        }
        val adFree = Mods.state(context, service, false).on(ParamountNative.ADS)
        // Without ads: the title's own stream. With: the one the Android TV app is handed.
        val manifest = (if (adFree) streamingUrl ?: token.streamingUrl else token.streamingUrl ?: streamingUrl)
            ?: throw IOException("no stream")
        if (adFree && streamingUrl != null) Mods.acted(context, service, ParamountNative.ADS)
        return PlayerStream(
            manifest = manifest,
            license = token.license,
            licenseHeaders = mapOf("Authorization" to "Bearer ${token.session}"),
            headers = emptyMap(),
            userAgent = userAgent,
            describe = "androidtv token, ${if (manifest == streamingUrl) "the title's own stream" else "the token's stream"}",
        )
    }

    /**
     * TVs: the ways a title is asked for, best first: the versions the screen shows (HDR where it
     * reports it) at any size; on a screen taller than 1080p, the same up to 1080p (the 1440p and
     * 2160p versions have a key of their own, which the licence may leave out: it did on the test
     * account, an Essential plan); on an HDR screen, SDR alone.
     */
    private val tvWays: List<Pair<Set<VideoRange.Kind>, Int>> by lazy {
        val ranges = VideoRange.screen(context)
        val height = runCatching {
            context.getSystemService(android.hardware.display.DisplayManager::class.java)
                .getDisplay(android.view.Display.DEFAULT_DISPLAY).mode.let { minOf(it.physicalWidth, it.physicalHeight) }
        }.getOrDefault(0)
        val sdr = setOf(VideoRange.Kind.SDR)
        listOfNotNull(
            ranges to Int.MAX_VALUE,
            (ranges to PAGE_HEIGHT).takeIf { height > PAGE_HEIGHT },
            (sdr to Int.MAX_VALUE).takeIf { ranges != sdr },
        )
    }

    /**
     * TVs: the Android TV token's stream, asked with the TV page's sign-in, with the versions of
     * the [way]th of [tvWays].
     */
    private fun tvStream(title: PlayerTitle, way: Int): PlayerStream? {
        val (ranges, maxHeight) = tvWays.getOrNull(way) ?: return null
        val upTo = if (maxHeight == Int.MAX_VALUE) "" else " up to ${maxHeight}p"
        val token = try {
            ParamountSession.token(context, title.id, ParamountSession.pageCookies())
        } catch (e: ParamountSession.NotSignedIn) {
            // Signed out of the TV page: the page asks for sign-in itself.
            throw IOException("the TV page isn't signed in")
        }
        val manifest = token.streamingUrl ?: throw IOException("no stream in the token")
        // The Android TV app's stream is one Period without ads (Google's DAI only adds them to the
        // TV page's own stream): Remove ads did its work.
        Mods.acted(context, service, ParamountNative.ADS)
        return PlayerStream(
            manifest = manifest,
            license = token.license,
            licenseHeaders = mapOf("Authorization" to "Bearer ${token.session}"),
            headers = emptyMap(),
            userAgent = userAgent,
            rewrite = { body ->
                // What Paramount+ offers (and so what a 4K HDR screen would get), and what this screen gets.
                runCatching { VideoRange.describe(VideoRange.versions(body)) }.onSuccess {
                    Log.i(TAG, "manifest offers $it; the screen gets ${ranges.joinToString("+") { r -> r.label }}$upTo")
                }
                VideoRange.keep(body, ranges, maxHeight)
            },
            describe = "androidtv token, the Android TV stream, ${ranges.joinToString("+") { it.label }} versions$upTo",
        )
    }

    /**
     * Paramount+'s "Keep watching", for the account of the TV page's sign-in (TVs) or of the app's
     * link (phones).
     */
    override val progress by lazy {
        WatchProgress.Reporter(WatchProgress.PARAMOUNT, serviceName) {
            ParamountSession.account(context, if (tv) ParamountSession.pageCookies() else null)
        }
    }

    /** Pictures looked up from the apps API (titles handed over without one), by id; "" for none. */
    private val pictures = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * The title's picture: the one its hand-over or next-episode answer named (TVs: the TV page's
     * catalogue item, see paramount-tv-native.js), else the one its video page names (phones), else
     * the apps API's (TVs: looked up as it starts, see [lookUpPicture]).
     */
    override fun artwork(title: PlayerTitle): String? =
        title.artwork ?: details[title.id]?.artwork ?: pictures[title.id]?.ifEmpty { null }

    /** Looks up the picture of a title that has none yet, once (network: called from [stream], a background thread). */
    private fun lookUpPicture(title: PlayerTitle) {
        if (title.artwork != null || details[title.id]?.artwork != null || pictures.containsKey(title.id)) return
        pictures[title.id] = ParamountSession.picture(context, title.id).orEmpty()
    }

    override fun next(title: PlayerTitle): PlayerTitle? {
        val showId = title.showId ?: return null
        return ParamountSession.next(title.id, showId)?.let { if (it.series == null) it.copy(series = title.series) else it }
    }

    private companion object {
        const val TAG = "CB2paramount"
        /** The TV page's best: 1080p, the most WebView's software Widevine is licensed for. */
        const val PAGE_HEIGHT = 1080
        /** How long a title's start waits for its picture's lookup once its stream is known. */
        const val PICTURE_WAIT_MS = 2_000L
        val lookUps: java.util.concurrent.ExecutorService = java.util.concurrent.Executors.newSingleThreadExecutor()
    }
}
