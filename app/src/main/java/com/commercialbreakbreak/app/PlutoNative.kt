package com.commercialbreakbreak.app

import android.content.Context
import android.content.Intent
import android.media.MediaDrm
import android.util.Log
import org.json.JSONObject
import java.util.UUID

/**
 * The hand-over between Pluto's page (pluto-native.js, in [ServiceActivity]) and the native HD player
 * ([PlutoPlayerActivity]), for the pluto.nativePlayer mod. One title at a time: the page holds its
 * stream request while the player has it, and is told how it ended (see [Ending]).
 */
object PlutoNative {

    const val MOD = "pluto.nativePlayer"
    const val SCRIPT = "pluto-native.js"
    private const val TAG = "CB2pluto"
    private val WIDEVINE = UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)

    private var level: String? = null

    /**
     * True if the device's Widevine is hardware-backed (L1). Only then does the native player take
     * over: elsewhere it could only get the software level's 576p, as the page does.
     */
    fun hardwareL1(): Boolean {
        val known = level ?: runCatching {
            MediaDrm(WIDEVINE).run {
                try { getPropertyString("securityLevel") } finally { close() }
            }
        }.getOrDefault("none").also {
            level = it
            Log.i(TAG, "Widevine security level: $it")
        }
        return known == "L1"
    }

    /** True if Pluto's on-demand titles go to the native player here (the mod is on and the device has L1). */
    fun enabled(service: Service, mods: Mods.State, tv: Boolean) =
        tv && service.id == "pluto" && mods.on(MOD) && hardwareL1()

    /** A play request from the page: what to play, where the page would start it (s), and its session start. */
    data class Request(
        val title: PlutoTitle, val pageStart: Long?, val page: PlutoSession.PageStart,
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
            PlutoTitle(id, name, series, text("season"), text("episode"), text("showId")),
            if (json.isNull("start") || !json.has("start")) null else json.optDouble("start").toLong(),
            PlutoSession.PageStart(json.getString("startUrl"), json.getString("startBody")),
            json.optBoolean("restart"),
        )
    }.getOrNull()

    /** How the native player ended, for the page. */
    sealed class Ending {
        /** Watched (or closed): the page's loading screen goes. */
        object Done : Ending()
        /** It couldn't play: the page plays it instead, from [position] (ms; 0 for its own start). */
        class Page(val position: Long) : Ending()
    }

    /** The title handed over, while the player has it. */
    class Handover(val request: Request, val userAgent: String, private val answer: (Ending?) -> Unit) {
        /** The player is open (or in picture-in-picture). */
        @Volatile var open = true
        /** The page was let go while the player went on (it showed again during picture-in-picture). */
        @Volatile var released = false
        /** How the player ended, until the page has been told. */
        @Volatile var ending: Ending? = null

        /** Lets the page go: it is shown again while the player goes on in picture-in-picture. */
        fun release() {
            if (released || ending != null) return
            released = true
            answer(null)
        }

        /** Tells the page how the player ended (once; nothing if it was let go). */
        fun deliver() {
            val ending = ending ?: return
            if (current === this) current = null
            if (!released) answer(ending)
        }
    }

    @Volatile var current: Handover? = null
        private set

    /** Closes the open player (set by it), for a new title handed over while one is still open. */
    var closeOpen: (() -> Unit)? = null

    /**
     * Brings the player back from picture-in-picture to full screen (set by it while it is in the
     * small window); true if it did. Opening Pluto again while the player is small does that.
     */
    var bringBack: (() -> Boolean)? = null

    /** Starts the native player for [request]; [answer] tells the page how it ended (null: let go). */
    fun begin(context: Context, request: Request, userAgent: String, answer: (Ending?) -> Unit) {
        Log.i(TAG, "hand-over: ${request.title.id} (${request.title.heading}), page start ${request.pageStart}")
        // One player at a time: one left in picture-in-picture closes for the new title.
        // The page can only have asked for it after it was let go (see ServiceActivity), so the old
        // one has nothing more to tell it.
        if (current?.open == true) closeOpen?.invoke()
        current = Handover(request, userAgent, answer)
        // A task of its own: picture-in-picture then leaves Pluto's task alone, and opening Pluto again
        // can bring the small window back to full screen (see bringBack). One player at a time.
        context.startActivity(Intent(context, PlutoPlayerActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }

    /** The player is done with its title ([PlutoPlayerActivity]); the page hears of it when it shows (see [ServiceActivity]). */
    fun end(handover: Handover, ending: Ending) {
        if (handover.ending != null) return
        handover.ending = ending
        handover.open = false
    }
}
