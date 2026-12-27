package com.commercialbreakbreak.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.MediaDrm
import java.io.IOException
import java.util.UUID

/**
 * The app's own player ([NativePlayerActivity]) and the hand-over between a service's page and it.
 * One title at a time, from one service at a time: the page hands a title over (Pluto's on TVs,
 * Paramount+'s on TVs and phones), the player plays it from the service's [PlayerSource], and the page is
 * told how it ended (see [Ending]) as it shows again.
 *
 * Adding a service: a [PlayerSource] (its session, stream, licence and next episode), a page script
 * that hands its titles over, and a listener in [ServiceActivity] that calls [begin].
 */
object NativePlayer {

    private const val TAG = "CB2player"

    /**
     * The mods that send a service's titles to this player. Those that do on phones ([Mods.Mod.phone])
     * name the services whose "Play in the background" covers the player (see NativePlayerSession;
     * ModsTest checks that setting's list).
     */
    val MODS = listOf(PlutoNative.MOD, ParamountNative.MOD)

    private val WIDEVINE = UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)

    private var level: String? = null

    /** The device's Widevine security level ("L1" when hardware-backed, "L3", or "none"). */
    fun widevineLevel(): String = level ?: runCatching {
        MediaDrm(WIDEVINE).run {
            try { getPropertyString("securityLevel") } finally { close() }
        }
    }.getOrDefault("none").also {
        level = it
        Cb2Log.i(TAG, "Widevine security level: $it")
    }

    /** True if the device's Widevine is hardware-backed (L1). */
    fun hardwareL1(): Boolean = widevineLevel() == "L1"

    /** How the player ended, for the page. */
    sealed class Ending {
        /** Watched, closed, or it couldn't play and said why: the page goes back to where the title was chosen. */
        object Done : Ending()
        /** It couldn't play: the page plays it instead, from [position] (ms; 0 for its own start). */
        class Page(val position: Long) : Ending()
    }

    /** The title handed over, while the player has it. */
    class Handover(val source: PlayerSource, private val answer: (Ending?) -> Unit) {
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
     * Brings the player back from picture-in-picture (or from the background) to full screen (set by
     * it while it is small or stopped, so also what tells that it is out of sight); true if it did.
     * Opening the service again does that.
     */
    var bringBack: (() -> Boolean)? = null

    /** Starts the player for [source]'s title; [answer] tells the page how it ended (null: let go). */
    fun begin(context: Context, source: PlayerSource, answer: (Ending?) -> Unit) {
        // The title's name never reaches the report log (see ReportLog).
        Redact.title(source.service, source.first)
        Cb2Log.i(TAG, "hand-over from ${source.service}: ${source.first.id}, page start ${source.pageStart}")
        // It kept failing here lately (see PlayerFailures): the page plays the title, as before.
        if (source.pageCanPlay && PlayerFailures.paused(context, source.service)) {
            Cb2Log.i(TAG, "the player is paused for ${source.service} after ${PlayerFailures.LIMIT} hand-backs in a row: the page plays it")
            if (PlayerFailures.tellOnce(context, source.service)) {
                android.widget.Toast.makeText(context, pausedNote(source), android.widget.Toast.LENGTH_LONG).show()
            }
            answer(Ending.Page(0))
            return
        }
        // One player at a time: one left in picture-in-picture closes for the new title.
        // The page can only have asked for it after it was let go (see ServiceActivity), so the old
        // one has nothing more to tell it.
        if (current?.open == true) closeOpen?.invoke()
        // And a service's page in picture-in-picture closes too: one CB² video at a time.
        ServicePip.playerShown(source.service)
        current = Handover(source, answer)
        // A task of its own: picture-in-picture then leaves the service's task alone, and opening the
        // service again can bring the small window back to full screen (see bringBack).
        context.startActivity(Intent(context, NativePlayerActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }

    /**
     * Said once when the player is paused for a service (see [PlayerFailures]); two lines at most,
     * which is all a toast shows on Android 12 and later. The guide says how to try again sooner.
     */
    fun pausedNote(source: PlayerSource) =
        "The app's player failed ${PlayerFailures.LIMIT} times in a row, so ${source.serviceName}'s own player plays its titles until tomorrow."

    /** How a stream's best video compares with what the service's page plays (see [quality]). */
    enum class Quality {
        /** The player can play better than the page (or the page's quality is unknown). */
        BETTER,
        /** The stream lists nothing better than the page: another way of asking for it may. */
        NOT_LISTED,
        /** Better versions are listed, but this device's player can't use them: the page is as good. */
        NOT_PLAYABLE,
    }

    /**
     * Compares the tallest video version [listed] and the tallest the player can play here
     * ([playable], px) with the page's own [page] height (0: unknown, nothing to compare). With
     * [equalIsEnough] (see [PlayerSource.pageHeightIsEnough]) the page's own height counts as better.
     */
    fun quality(listed: Int, playable: Int, page: Int, equalIsEnough: Boolean = false): Quality {
        val enough = if (equalIsEnough) page else page + 1
        return when {
            page <= 0 || playable >= enough -> Quality.BETTER
            listed < enough -> Quality.NOT_LISTED
            else -> Quality.NOT_PLAYABLE
        }
    }

    /** Whether an error's [messages] (its own and its causes') say the licence has no key for what was being played. */
    fun missingKey(messages: List<String?>): Boolean = messages.any {
        it != null && (it.contains("ERROR_DRM_NO_LICENSE") || it.contains("key has not been loaded", ignoreCase = true))
    }

    /** The tallest of the [playable] video heights below [failed], or null. */
    fun nextLower(playable: List<Int>, failed: Int): Int? = playable.filter { it in 1 until failed }.maxOrNull()

    /** The player is done with its title; the page hears of it when it shows (see [ServiceActivity]). */
    fun end(handover: Handover, ending: Ending) {
        if (handover.ending != null) return
        handover.ending = ending
        handover.open = false
    }

    /**
     * A service's screen comes to the front ([service] is its id; every [ServiceActivity] says so as
     * it resumes). The page that handed the title over hears how the player ended; while the player
     * goes on in picture-in-picture (or out of sight), opening that service brings the player back to
     * full screen, and should that fail, the page is let go instead (and can be used meanwhile).
     * Another service's screen closes a player that is out of sight (see [meet]).
     */
    fun pageShown(service: String) = meet(service, playback = false)

    /**
     * Something started playing in a service's page ([service] is its id): now-playing.js on TVs,
     * background-play.js on phones. A player out of sight closes for it (see [meet]).
     */
    fun playbackStarted(service: String) = meet(service, playback = true)

    private fun meet(service: String, playback: Boolean) {
        val handover = current ?: return
        val outOfSight = bringBack != null
        when (meeting(handover.source.service, service, playback, handover.ending != null, handover.open, handover.released, outOfSight)) {
            Meeting.DELIVER -> handover.deliver()
            Meeting.BRING_BACK -> if (bringBack?.invoke() != true) handover.release()
            Meeting.CLOSE -> {
                Cb2Log.i(TAG, "closing the player's ${handover.source.service} title out of sight: $service " +
                    if (playback) "plays something" else "came to the front")
                closeOpen?.invoke()
            }
            Meeting.NOTHING -> {}
        }
    }

    /** What a service's screen coming to the front, or playback starting in it, does to the player. */
    enum class Meeting {
        NOTHING,
        /** The page that handed the title over hears how the player ended. */
        DELIVER,
        /** The player comes back to full screen (or, failing that, lets the page go). */
        BRING_BACK,
        /** The player closes, its media session with it: one CB² stream at a time. */
        CLOSE,
    }

    /**
     * The rule for [pageShown] and [playbackStarted]: the player has [player]'s title, and [other]'s
     * screen came to the front (or, with [playback], started playing). [ended]: the player is done
     * and its page not told yet; [open]: it is open (in sight, small or stopped); [released]: its page
     * was let go; [outOfSight]: it is in picture-in-picture or stopped (Home without picture-in-
     * picture, background play), not on the screen.
     *
     * Another service (or the let-go page itself playing something) closes a player that is out of
     * sight, as one CB² stream is all there should be: its picture-in-picture window doesn't stay
     * over another CB² service. The launcher or another app in front closes nothing (that's what
     * picture-in-picture is for); neither does the page that handed the title over and waits for it.
     */
    fun meeting(player: String, other: String, playback: Boolean, ended: Boolean, open: Boolean, released: Boolean, outOfSight: Boolean): Meeting {
        val same = player == other
        return when {
            ended -> if (same && !playback) Meeting.DELIVER else Meeting.NOTHING
            !open -> Meeting.NOTHING
            same && !playback -> Meeting.BRING_BACK
            !outOfSight -> Meeting.NOTHING
            same && !released -> Meeting.NOTHING
            else -> Meeting.CLOSE
        }
    }
}

/** A movie or episode: [name] and, for an episode, its series, season and number. */
data class PlayerTitle(
    val id: String,
    val name: String,
    val series: String? = null,
    val season: String? = null,
    val episode: String? = null,
    /** The show an episode belongs to (for the next episode), or null for a film. */
    val showId: String? = null,
    /**
     * The title's picture (https), as the service's own answers name it (the page's catalogue, or
     * the next-episode answer), or null: the source may know another ([PlayerSource.artwork]).
     */
    val artwork: String? = null,
) {
    /** The overlay's big line: the series for an episode, else the title (empty if unknown). */
    val heading: String get() = series ?: name

    /** An episode's season and number, "S1 E2"; null for a film or if unknown. */
    val number: String?
        get() {
            if (series == null) return null
            return listOfNotNull(season?.let { "S$it" }, episode?.let { "E$it" }).joinToString(" ").ifEmpty { null }
        }

    /** The overlay's second line for an episode: "S1 E2 · Manhunt". */
    val detail: String?
        get() {
            if (series == null) return null
            return listOfNotNull(number, name.ifEmpty { null }).joinToString(" · ").ifEmpty { null }
        }

    companion object {
        /** [url] if it is a picture's https address, else null (what a page or an answer named). */
        fun picture(url: String?): String? = url?.trim()?.takeIf { it.startsWith("https://") && it.length < 2000 && it.none(Char::isWhitespace) }

        /**
         * The picture an item of Paramount+'s or Pluto's apps API names (both TV apps share the
         * platform): its thumbnail (a 16:9 still), else another of the image fields they use, or null.
         */
        fun pictureOf(item: org.json.JSONObject?): String? {
            item ?: return null
            for (key in PICTURE_KEYS) {
                val value = item.opt(key)
                val url = when (value) {
                    is String -> value
                    is org.json.JSONObject -> value.optString("url").ifEmpty { value.optString("path") }
                    else -> null
                }
                picture(url)?.let { return it }
            }
            return null
        }

        private val PICTURE_KEYS = listOf("thumbnail", "thumbnailUrl", "videoThumbnailUrl", "screenshot16_9", "featuredImage", "image")
    }
}

/**
 * What the app's player's media session names for a title ([NativePlayerSession.metadata]): [title]
 * is the episode's own title or the film's (an episode without one: its number, "S1 E2", else its
 * series), [artist] the series for an episode, else the service; [subtitle] the episode line
 * ("S1 E2 · Pilot") or null; [artwork] the picture's https address or null.
 */
data class SessionText(val title: String, val artist: String, val subtitle: String?, val artwork: String?) {
    companion object {
        fun of(serviceName: String, title: PlayerTitle, artwork: String?) = SessionText(
            title = title.name.ifEmpty { title.number ?: title.heading }.ifEmpty { serviceName },
            artist = title.series ?: serviceName,
            subtitle = title.detail,
            artwork = PlayerTitle.picture(artwork),
        )
    }
}

/**
 * Where a service's titles come from, for [NativePlayerActivity]: its session, each title's stream
 * and licence, the ad breaks, and the next episode. The network calls run on a background thread.
 */
interface PlayerSource {
    /** The service's id ("pluto"): its settings, its saved places, and the page the player returns to. */
    val service: String
    /** The service's name as users know it ("Pluto TV"). */
    val serviceName: String
    /** The service's activity, shown again when the player closes. */
    val page: Class<out Activity>
    /** The title handed over. */
    val first: PlayerTitle
    /** Where the service itself would start [first] (s; its "keep watching" time), or null. */
    val pageStart: Long?
    /** "Start over" was chosen: from the beginning, whatever was saved. */
    val restart: Boolean
    /** The page can play the title itself if the player can't ([NativePlayer.Ending.Page]). */
    val pageCanPlay: Boolean
    /**
     * The video height the service's own player reaches (Pluto's page: 576), or 0 if unknown. Where
     * the page can play the title, the player hands it back when it can do no better (see
     * [NativePlayerActivity]): never worse than the page.
     */
    val pageHeight: Int get() = 0
    /**
     * True if playing at [pageHeight] is worth it already (Paramount+ on TVs: no ads stitched in,
     * HDR, picture-in-picture); false if the player must play taller than the page (Pluto: HD).
     */
    val pageHeightIsEnough: Boolean get() = false
    /** The player's words, which differ by service. */
    val words: Words

    /** Reads what it needs before the first title starts (its name, [pageStart]); background thread. */
    fun prepare() {}

    /**
     * The stream of [title], asked for the [way]th way (0 first: the best; Pluto has a second, 720p
     * way). Null when there is no such way; throws if this way didn't work (the next is tried).
     */
    @Throws(IOException::class)
    fun stream(title: PlayerTitle, way: Int): PlayerStream?

    /** The [way]th way failed after [stream] had answered (the licence, say): it starts afresh next time. */
    fun failed(way: Int) {}

    /** [title] played to its end (before the player goes on to the next episode, or closes). */
    fun ended(title: PlayerTitle) {}

    /** The episode after [title], or null (none, or a film). */
    @Throws(IOException::class)
    fun next(title: PlayerTitle): PlayerTitle?

    /**
     * The address (https) of [title]'s picture, for the media session (a launcher's "Now playing"
     * card, the media notification and lock screen); null for none. Asked as the title starts, after
     * [stream] (which may look it up).
     */
    fun artwork(title: PlayerTitle): String? = title.artwork

    /**
     * Reports the place reached to the service's own "Continue watching" (see [WatchProgress]), or
     * null if the service has no such report.
     */
    val progress: ProgressReporter? get() = null

    /** What the player says, by service. */
    class Words(
        /** Shown while a title starts ("Starting in HD…"). */
        val starting: String,
        /** Shown while the next way is tried. */
        val retrying: String,
        /** The player's name in the controller guide ("HD player"). */
        val playerName: String,
        /** The button and key that close the player and show the service ("Back to Pluto"). */
        val back: String,
        /** Said (briefly) when the title doesn't start and the page plays it instead. */
        val pagePlays: String? = null,
        /** Said when playback stops part way and the page goes on with it. */
        val pageGoesOn: String? = null,
        /** Said when the player can do no better than the page here ([pageHeight]) and the page plays it. */
        val pageAsGood: String? = null,
        /** The words when the title can't play at all (and the page can't either). */
        val cannotPlay: String = "This title didn't start.",
    )
}

/** A title's stream as the player needs it. */
class PlayerStream(
    /** The DASH manifest. */
    val manifest: String,
    /** The Widevine licence server, and the headers its requests carry. */
    val license: String,
    val licenseHeaders: Map<String, String>,
    /** Headers for the manifest and media requests. */
    val headers: Map<String, String>,
    val userAgent: String,
    /** Rewrites the manifest (removing the ad breaks; Prime Video's pieces made one), or null to leave it; returns null to keep it as it is. */
    val rewrite: ((ByteArray) -> ByteArray?)? = null,
    /** The mod whose work [rewrite] is ("pluto.ads"), told when it acted. */
    val rewriteMod: String? = null,
    /** For the logs: which way this is ("L1 androidtv"). */
    val describe: String = "",
    /** Pluto's stitched manifests mix clear clips with encrypted parts: play the clear ones without keys. */
    val mixedClear: Boolean = false,
    /**
     * The licence asked for some other way than posting the challenge to [license] (Prime Video's
     * JSON request): the challenge in, the licence out; loader thread. Null: posted as it is.
     */
    val licenseRequest: ((ByteArray) -> ByteArray)? = null,
    /** Subtitles that are files of their own beside the manifest (Prime Video's TTML), in the title's time. */
    val subtitles: List<PlayerSubtitle> = emptyList(),
)

/** A subtitle file (TTML) for a whole title: its address, language ("en-us") and name ("English"). */
data class PlayerSubtitle(val url: String, val language: String, val name: String)

/** A play request the player can't serve yet, with words for the user (Paramount+ not linked, say). */
class PlayerRefusal(message: String) : IOException(message)
