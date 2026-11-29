package com.commercialbreakbreak.app

import android.content.Context
import android.content.Intent
import android.util.Log
import org.json.JSONObject
import java.io.IOException

/**
 * Paramount+'s movies and episodes in the app's own player on phones (the paramount.nativePlayer
 * mod): the website's player can't play them on Android (see [ParamountSession]).
 *
 * paramount-native.js tells the app when the website opens a title's video page; the app reads the
 * title from that page, gets the Android TV app's licence token for it, and plays its stream. The
 * first time, the app has to be linked to the user's account once, like a TV ([ParamountLinkActivity]).
 */
object ParamountNative {

    const val MOD = "paramount.nativePlayer"
    const val ADS = "paramount.ads"
    private const val TAG = "CB2paramount"

    /** True if the website's movies and episodes go to the app's player here (a phone, with the mod on). */
    fun enabled(service: Service, mods: Mods.State, tv: Boolean) = !tv && service.id == "paramount" && mods.on(MOD)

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
 * A Paramount+ title for [NativePlayerActivity]: its details and the website's resume point from its
 * video page, the Android TV app's licence token, and the title's own stream (its DASH without the
 * ads Google's DAI puts into the website's, while paramount.ads is on; else the stream the token
 * names). The licence comes from Irdeto with that token.
 */
class ParamountSource(
    private val context: Context,
    private val request: ParamountNative.Request,
    private val userAgent: String,
) : PlayerSource {
    override val service = "paramount"
    override val serviceName = "Paramount+"
    override val page = ParamountCB2::class.java
    override val restart = false
    override val pageCanPlay = false
    override val words = PlayerSource.Words(
        starting = "Starting…",
        retrying = "Trying again…",
        playerName = "player",
        back = "Back to Paramount+",
        cannotPlay = "Paramount+ didn't play this title here. Try it again in a while; live TV plays on the website as before.",
    )

    /** Each title's page details, read once. */
    private val details = java.util.concurrent.ConcurrentHashMap<String, ParamountSession.PageTitle>()

    override var first: PlayerTitle = PlayerTitle(request.contentId, "")
        private set
    override var pageStart: Long? = null
        private set

    /** The first title's name and resume point, from its page. */
    override fun prepare() {
        val read = runCatching { load(request.contentId, request.path) }.onFailure { Log.w(TAG, "title page: $it") }.getOrNull() ?: return
        first = read.title
        pageStart = read.resume
    }

    /** Reads a title's video page (network: background thread). */
    @Throws(IOException::class)
    private fun load(id: String, path: String): ParamountSession.PageTitle =
        details[id] ?: ParamountSession.page(path, id, userAgent).also { details[id] = it }

    override fun stream(title: PlayerTitle, way: Int): PlayerStream? {
        if (way > 0) return null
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

    override fun next(title: PlayerTitle): PlayerTitle? {
        val showId = title.showId ?: return null
        return ParamountSession.next(title.id, showId)?.let { if (it.series == null) it.copy(series = title.series) else it }
    }

    private companion object {
        const val TAG = "CB2paramount"
    }
}
