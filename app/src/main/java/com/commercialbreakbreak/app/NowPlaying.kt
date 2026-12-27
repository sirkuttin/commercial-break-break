package com.commercialbreakbreak.app

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.webkit.WebView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Announces what a TV service's page plays to Android, in a media session of its own (one per
 * service screen), so launchers can show it (the Commercial Break Launcher's "Now playing" card finds
 * it with MediaSessionManager.getActiveSessions) and control it. WebView announces nothing itself.
 *
 * now-playing.js reports over cb2NowPlaying what the page's video or audio is doing, its title,
 * artist, picture and whether there's a next video ([Report]); the session shows that, and its
 * controls (play, pause, seek, next) go back to the page as JavaScript. It is active while
 * something plays or is paused in the page, and inactive when the page leaves playback with the
 * screen in front, when the app's own player has the service's title ([NativePlayerSession] then has
 * the session that counts), and released with the screen ([release]).
 *
 * A CB² video's session is active only while the video can be seen ([Hold]): full screen, or in the
 * screen's picture-in-picture window ([ServicePip]), where it plays on and the session's controls
 * (the launcher's card, the remote's media keys) act on it. The screen out of sight altogether (Home
 * or another app without the small window, the window closed) stops the video and ends the
 * session, so the launcher's card goes ([screenGone]). While the screen is only paused (something
 * over it, or Home on its way) a "none" from the page is held as a pause; Play (or Next) from the
 * card meanwhile brings the screen back to the front and plays there ([bringBack]).
 *
 * It is the platform's MediaSession rather than Media3's: the page isn't a Media3 Player, and the
 * platform session takes the page's reports as they are, as [PlaybackService] (background play on
 * phones) does.
 *
 * Media keys: while the service's screen has the focus, the remote's and controller's media keys go
 * to the screen, which offers them to the page and takes them all ([MediaKeys]), so Android has no
 * key left to hand to the session. WebView still passes one the page ignored on to the session: that
 * is ignored here ([offered]), and never sent back through the screen, as it once was, where a key
 * the page ignored came round again without end. Any other media key (a headset's button) and every
 * one with the screen out of sight (another app or the launcher in front) gets the session's usual
 * handling: play/pause, play, pause and next act on the page.
 *
 * In the small window only, the session also offers Stop ([Hold.stopAction], the launcher's Close,
 * contract 3): it closes the window ([closeWindow]), as the TV's own menu does.
 */
class NowPlaying(
    private val activity: Activity,
    private val serviceId: String,
    view: WebView,
    origins: Set<String>,
    /** Whether the screen offered the page this media key just now (see [MediaKeys]). */
    private val offered: (Int) -> Boolean,
) {
    /** What now-playing.js reports. Times in seconds; -1 for a live stream's position and duration. */
    data class Report(
        /** [PLAYING], [BUFFERING], [PAUSED] or [NONE]. */
        val state: String,
        val position: Double = -1.0,
        val duration: Double = -1.0,
        val rate: Double = 1.0,
        val title: String = "",
        val artist: String = "",
        val artwork: String? = null,
        val next: Boolean = false,
        /** A video, not sound alone: what Home can take into picture-in-picture (see [ServicePip]). */
        val video: Boolean = false,
        /** The video's size in px (0 if unknown): the small window's shape. */
        val width: Int = 0,
        val height: Int = 0,
        /**
         * The service's own id for the title (a YouTube video's id), and the address of the service's
         * page that opens it again: null where a page can't be opened again (see [ContinueWatching]).
         */
        val item: String? = null,
        val link: String? = null,
    ) {
        val live: Boolean get() = duration < 0
        val active: Boolean get() = state != NONE

        /** The session's actions: play and pause always, seek unless live, next where the page has one. */
        val actions: Long
            get() {
                var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE
                if (!live && duration > 0) actions = actions or PlaybackState.ACTION_SEEK_TO
                if (next) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
                return actions
            }

        val playbackState: Int
            get() = when (state) {
                PLAYING -> PlaybackState.STATE_PLAYING
                BUFFERING -> PlaybackState.STATE_BUFFERING
                PAUSED -> PlaybackState.STATE_PAUSED
                else -> PlaybackState.STATE_NONE
            }

        companion object {
            const val PLAYING = "playing"
            const val BUFFERING = "buffering"
            const val PAUSED = "paused"
            const val NONE = "none"

            /** A report from the page; null if it isn't one. Only https pictures are kept. */
            fun parse(data: String): Report? = runCatching {
                val json = JSONObject(data)
                val state = json.getString("state")
                if (state !in listOf(PLAYING, BUFFERING, PAUSED, NONE)) return null
                if (state == NONE) return Report(NONE)
                Report(
                    state = state,
                    position = json.optDouble("position", -1.0).takeIf { it.isFinite() } ?: -1.0,
                    duration = json.optDouble("duration", -1.0).takeIf { it.isFinite() } ?: -1.0,
                    rate = json.optDouble("rate", 1.0).takeIf { it.isFinite() && it > 0 } ?: 1.0,
                    title = json.optString("title").take(MAX_TEXT),
                    artist = json.optString("artist").take(MAX_TEXT),
                    artwork = if (json.isNull("artwork")) null else json.optString("artwork").takeIf { it.startsWith("https://") },
                    next = json.optBoolean("next"),
                    video = json.optBoolean("video"),
                    width = json.optInt("width").coerceAtLeast(0),
                    height = json.optInt("height").coerceAtLeast(0),
                    item = if (json.isNull("item")) null else json.optString("item").takeIf { it.isNotEmpty() && it.length <= 100 },
                    link = if (json.isNull("link")) null else json.optString("link").takeIf { it.startsWith("https://") && it.length < 2000 },
                )
            }.getOrNull()
        }
    }

    /**
     * The rule for the screen leaving: what the session shows, from the page's reports and where the
     * screen is. A CB² video's session is active only while the video can be seen (the launcher's
     * contract, section 6): full screen or in its picture-in-picture window.
     *
     * - In front, or in the small window ([shown]): the page's own report counts while it plays or is
     *   paused. A "none" within [GRACE_MS] of the screen's return is still a pause; after that it
     *   leaves playback.
     * - Paused but maybe still seen ([left]: the activity paused, something over it such as the TV's
     *   settings panel, or Home on its way): a "none" (or no report) is a pause: the last thing that
     *   played, paused where it stopped (its position counted on to when it stopped, if it was
     *   playing).
     * - Out of sight altogether ([gone]: the activity stopped; Home or another app without the small
     *   window, the small window closed, the screen off): nothing; the session ends, until the
     *   screen is back.
     *
     * Times are SystemClock.elapsedRealtime.
     */
    class Hold {
        /** The page's latest report, and when it came. */
        var latest: Report? = null
            private set
        private var latestAt = 0L
        /** The last report of something playing or paused, and when it came. */
        private var last: Report? = null
        private var lastAt = 0L
        /** When the page stopped reporting it (its first "none" since), or the screen left: -1 if neither. */
        private var stoppedAt = -1L
        /** False while the screen is out of sight (or may be). */
        var front = true
            private set
        /** True while the screen is out of sight altogether (see [gone]). */
        var away = false
            private set
        private var shownAt = Long.MIN_VALUE / 2
        /** True while the screen is in its picture-in-picture window (see [smallWindow]). */
        var small = false
            private set

        /** Stop is offered, and does anything, only in the small window: [PlaybackState.ACTION_STOP] then, else nothing. */
        val stopAction: Long get() = if (small) PlaybackState.ACTION_STOP else 0L

        /** The screen went into its picture-in-picture window: on screen, and Stop is offered. */
        fun smallWindow(at: Long) {
            shown(at)
            small = true
        }

        /** The screen is out of the small window (expanded, or closed): no Stop. */
        fun outOfSmallWindow() {
            small = false
        }

        fun report(report: Report, at: Long) {
            latest = report
            latestAt = at
            if (report.active) {
                last = report
                lastAt = at
                stoppedAt = -1
            } else if (stoppedAt < 0) {
                stoppedAt = at
            }
        }

        /** The screen may be going out of sight (the activity paused, not into picture-in-picture). */
        fun left(at: Long) {
            front = false
            if (stoppedAt < 0) stoppedAt = at
        }

        /** The screen is out of sight altogether (the activity stopped): the session ends. */
        fun gone(at: Long) {
            left(at)
            away = true
            small = false
        }

        /** The screen is in front again, or in the small window (picture-in-picture). */
        fun shown(at: Long) {
            front = true
            away = false
            small = false
            shownAt = at
            if (latest?.active == true) stoppedAt = -1
        }

        /** Whether a "none" now would be held, rather than leave playback. */
        fun holding(at: Long) = !front || at < shownAt + GRACE_MS

        /** Until when the page is changing video at the session's own request (see [changing]). */
        private var changingUntil = Long.MIN_VALUE / 2

        /**
         * Next was asked at [at]: the page unloads the video and loads the next, and reports "none" in
         * between. The session shows that as the next video loading (buffering) instead of ending: a
         * session that goes inactive and comes back is what Android's TV system took for the end of
         * what its small window played, and closed the screen 3.5 s later (seen on the Shield, after
         * the screen had been in the window and brought back full screen).
         */
        fun changing(at: Long) {
            changingUntil = at + CHANGING_MS
        }

        /** What the session shows at [at], and the time its position is from; null: nothing (inactive). */
        fun showing(at: Long): Pair<Report, Long>? {
            if (away) return null
            val now = latest
            if (now != null && now.active) return now to latestAt
            val kept = last ?: return null
            if (at < changingUntil) return kept.copy(state = Report.BUFFERING) to at
            if (!holding(at)) {
                last = null
                return null
            }
            val stopped = if (stoppedAt >= 0) stoppedAt else at
            return paused(kept, lastAt, stopped) to stopped
        }

        companion object {
            /** After the screen comes back, how long the page has to say what plays before a "none" counts. */
            const val GRACE_MS = 3_000L

            /** How long after Next the session shows the next video loading, whatever the page reports (see [changing]). */
            const val CHANGING_MS = 8_000L

            /** [report] (from [reportAt]) paused at [stoppedAt]: a playing position counted on to then. */
            fun paused(report: Report, reportAt: Long, stoppedAt: Long): Report {
                if (report.state == Report.PAUSED) return report
                val position = when {
                    report.live -> -1.0
                    report.state == Report.PLAYING -> {
                        val counted = report.position + maxOf(0L, stoppedAt - reportAt) / 1000.0 * report.rate
                        if (report.duration > 0) counted.coerceAtMost(report.duration) else counted
                    }
                    else -> report.position
                }
                return report.copy(state = Report.PAUSED, position = position)
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var session: MediaSession? = null
    private var released = false
    /** The page's end of cb2NowPlaying, for the session's controls. */
    private var page: JavaScriptReplyProxy? = null
    private val hold = Hold()
    /** When Play (or Next) brought the screen back to the front, to play there; 0 if not asked. */
    private var playAskedAt = 0L
    private var artworkUrl: String? = null
    private var artwork: Bitmap? = null
    /** What the session's metadata shows now (title, artist, duration, picture address, picture). */
    private var shownMetadata: List<Any?>? = null

    init {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(view, CHANNEL, origins) { _, message, _, isMainFrame, reply ->
                if (!isMainFrame) return@addWebMessageListener
                val now = message.data?.let { Report.parse(it) } ?: return@addWebMessageListener
                page = reply
                hold.report(now, SystemClock.elapsedRealtime())
                // Continue watching: what is on screen. A screen out of sight has ended its video (see
                // [screenGone]); the page's last words as it is paused there add nothing.
                if (!hold.away) tracker?.onReport(now, System.currentTimeMillis())
                resumeIfAsked(now)
                // One CB² video at a time: the app's player, small or out of sight, closes for it, and
                // so does another service's screen in picture-in-picture.
                if (now.state == Report.PLAYING) {
                    NativePlayer.playbackStarted(serviceId)
                    ServicePip.playbackStarted(serviceId)
                }
                show()
                changed?.invoke()
            }
        } else {
            Cb2Log.w(TAG, "this WebView can't report playback; no media session")
        }
    }

    /** Told after each report from the page (the screen's picture-in-picture follows what plays). */
    var changed: (() -> Unit)? = null

    /** Closes the screen's small window: the session's Stop (see [Hold.stopAction]). */
    var closeWindow: (() -> Unit)? = null

    /** Keeps the launcher's Continue watching list up to date with what the page plays (see [ContinueWatching]). */
    var tracker: ContinueWatching.Tracker? = null

    /** A title the page was asked to open and seek in (see [resume]). */
    private class Resume(val item: String, val positionMs: Long)

    private var resume: Resume? = null

    /** Told when [resume] has been carried out, or given up. */
    var resumed: (() -> Unit)? = null

    /**
     * The screen was opened on [item] at [positionMs] (the launcher's Continue watching): once the page
     * plays that title, it seeks to the place and plays. Gives up after [RESUME_MS], or when the page
     * plays something else for good. A start that is shorter than the place (a Tubi ad before the
     * title) waits for the title.
     */
    fun resume(item: String, positionMs: Long) {
        resume = Resume(item, positionMs)
        handler.removeCallbacks(resumeTimeout)
        handler.postDelayed(resumeTimeout, RESUME_MS)
    }

    private val resumeTimeout = Runnable { if (resume != null) giveUpResume("took too long") }

    private fun resumeIfAsked(now: Report) {
        val wanted = resume ?: return
        if (!now.active || now.item != wanted.item) return
        if (!now.live && wanted.positionMs > 0) {
            // A clip shorter than the place is an ad before the title.
            if (now.duration * 1000 <= wanted.positionMs) return
            if (now.position * 1000 < wanted.positionMs - RESUME_SLACK_MS) command("seek", wanted.positionMs / 1000.0)
        }
        if (now.state != Report.PLAYING) command("play")
        Cb2Log.i(TAG, "now playing: $serviceId resumed ${now.item} at ${wanted.positionMs / 1000} s")
        giveUpResume(null)
    }

    private fun giveUpResume(why: String?) {
        resume = null
        handler.removeCallbacks(resumeTimeout)
        if (why != null) Cb2Log.i(TAG, "now playing: $serviceId didn't resume: $why")
        resumed?.invoke()
    }

    /** What the page reported last (null before it has): what plays, for picture-in-picture. */
    val latest: Report? get() = hold.latest

    /** Shows the page's state again (the app's player may have the title now, or be done with it). */
    fun refresh() = show()

    /**
     * The service's screen may be going out of sight (its activity paused, not into picture-in-
     * picture: Home on its way, something over it): what plays is paused from now on, whatever the
     * page then says, until the screen is back or gone ([screenGone]).
     */
    fun screenLeft() {
        hold.left(SystemClock.elapsedRealtime())
        show()
    }

    /**
     * The service's screen is out of sight altogether (its activity stopped: Home or another app
     * without picture-in-picture, the small window closed, the screen off): the page's video stops
     * and the session ends (the launcher's card goes), until the screen is back. A CB² video's session
     * is only there while the video can be seen. Up to this version it stayed, paused, after Home.
     */
    fun screenGone(why: String) {
        val wasShowing = session?.isActive == true
        hold.gone(SystemClock.elapsedRealtime())
        tracker?.stop()
        if (hold.latest?.state == Report.PLAYING || hold.latest?.state == Report.BUFFERING) {
            Cb2Log.i(TAG, "now playing: $serviceId out of sight ($why), stopping its video")
        }
        command("pause")
        show()
        if (wasShowing) Cb2Log.i(TAG, "now playing: $serviceId's session ends ($why)")
    }

    /** The service's screen went into its picture-in-picture window: what plays counts as on screen. */
    fun screenSmall() {
        hold.smallWindow(SystemClock.elapsedRealtime())
        playAskedAt = 0
        show()
    }

    /** The screen is out of the small window: Stop is no longer offered. */
    fun screenNotSmall() {
        hold.outOfSmallWindow()
        show()
    }

    /**
     * The service's screen is in front again: the page's reports count as they are once it has had
     * [Hold.GRACE_MS] to say what plays. If Play or Next from the session brought it back, it plays.
     */
    fun screenShown() {
        hold.shown(SystemClock.elapsedRealtime())
        handler.removeCallbacks(graceOver)
        handler.postDelayed(graceOver, Hold.GRACE_MS)
        if (playAskedAt > 0 && SystemClock.elapsedRealtime() - playAskedAt < PLAY_ASKED_MS) {
            Cb2Log.i(TAG, "now playing: $serviceId back in front, playing")
            command("play")
            // Again once the page has seen it is shown (a player that resumes on its own ignores it).
            handler.postDelayed({ command("play") }, 1_000)
        }
        playAskedAt = 0
        show()
    }

    private val graceOver = Runnable { show() }

    /** The service's screen is closing: the session goes. */
    fun release() {
        if (released) return
        released = true
        tracker?.stop()
        handler.removeCallbacksAndMessages(null)
        session?.run {
            isActive = false
            release()
        }
        session = null
    }

    /** True while the app's own player has this service's title: its session is the one that counts. */
    private fun nativePlayerHasIt(): Boolean {
        val handover = NativePlayer.current ?: return false
        return handover.open && !handover.released && handover.source.service == serviceId
    }

    private fun show() {
        if (released) return
        val showing = hold.showing(SystemClock.elapsedRealtime())
        if (showing == null || nativePlayerHasIt()) {
            session?.let {
                if (it.isActive) Cb2Log.i(TAG, "media session inactive for $serviceId")
                it.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_NONE, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 0f).build())
                it.isActive = false
            }
            return
        }
        val (now, reportedAt) = showing
        val session = session ?: create() ?: return
        loadArtwork(now.artwork)
        // Only as it changes: the position comes about once a second, the picture with it would too.
        val duration = if (!now.live && now.duration > 0) (now.duration * 1000).toLong() else -1L
        val shown = listOf(now.title, now.artist, duration, now.artwork, artwork)
        if (shown != shownMetadata) {
            shownMetadata = shown
            session.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, now.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, now.artist)
                    .apply {
                        if (duration > 0) putLong(MediaMetadata.METADATA_KEY_DURATION, duration)
                        now.artwork?.let { putString(MediaMetadata.METADATA_KEY_ART_URI, it) }
                        artwork?.let { putBitmap(MediaMetadata.METADATA_KEY_ART, it) }
                    }
                    .build(),
            )
        }
        val position = if (now.live) PlaybackState.PLAYBACK_POSITION_UNKNOWN else (now.position * 1000).toLong()
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(now.actions or hold.stopAction)
                .setState(now.playbackState, position, if (now.state == Report.PLAYING) now.rate.toFloat() else 0f, reportedAt)
                .build(),
        )
        if (!session.isActive) {
            Cb2Log.i(TAG, "media session active for $serviceId")
            session.isActive = true
        }
    }

    private fun create(): MediaSession? = runCatching {
        MediaSession(activity, "CB2 $serviceId").apply {
            setCallback(Callback(), handler)
            // Brings the service's screen back as it was (it is singleTask: the existing one comes up).
            setSessionActivity(
                PendingIntent.getActivity(
                    activity, activity.javaClass.name.hashCode(), Intent(activity, activity.javaClass),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        }
    }.onFailure { Cb2Log.w(TAG, "no media session: $it") }.getOrNull().also { session = it }

    private inner class Callback : MediaSession.Callback() {
        override fun onPlay() {
            command("play")
            bringBack()
        }

        override fun onPause() = command("pause")
        override fun onSkipToNext() {
            if (hold.showing(SystemClock.elapsedRealtime())?.first?.next != true) return
            nextAsked()
            command("next")
            bringBack()
        }

        override fun onSeekTo(pos: Long) = command("seek", pos / 1000.0)

        /** The launcher's Close, or a Stop key handed to the session: only in the small window. */
        override fun onStop() {
            if (hold.small) closeWindow?.invoke()
        }

        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
            // A key the screen just offered the page, which WebView passes on to Android when the page
            // leaves it: the page has had it, so it is not acted on again (and never sent back to the screen).
            val key = keyEvent(mediaButtonIntent)
            if (key != null && activity.hasWindowFocus() && !activity.isFinishing && offered(key.keyCode)) return true
            return super.onMediaButtonEvent(mediaButtonIntent)
        }
    }

    @Suppress("DEPRECATION") // the typed getParcelableExtra is API 33
    private fun keyEvent(intent: Intent): KeyEvent? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        else intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)

    /**
     * Next was asked of the page (the session's button, or the remote's key sent to it): the session
     * stays up while the page changes video (see [Hold.changing]), and is shown again at once, then
     * at the end of the wait, should the page say nothing.
     */
    fun nextAsked() {
        hold.changing(SystemClock.elapsedRealtime())
        show()
        handler.postDelayed({ show() }, Hold.CHANGING_MS + 100)
    }

    private fun command(action: String, position: Double = 0.0) {
        runCatching { page?.postMessage(JSONObject().put("action", action).put("position", position).toString()) }
            .onFailure { Cb2Log.w(TAG, "now playing: page gone: $it") }
    }

    /**
     * Play or Next with the screen out of sight: brings it back to the front (it is singleTask: the
     * existing screen comes up, as the session activity does), where the page plays ([screenShown]).
     * A hidden page doesn't play video on a TV (its player pauses or unloads it as the page is hidden),
     * and a video playing unseen isn't what Play on a card means. The page was told already, so should
     * Android refuse the start (Android 10 and later block starts from the background, with
     * exceptions), a page that can play hidden still does.
     */
    private fun bringBack() {
        if (hold.front || released || activity.isFinishing || activity.isDestroyed) return
        playAskedAt = SystemClock.elapsedRealtime()
        Cb2Log.i(TAG, "now playing: bringing $serviceId to the front to play")
        runCatching { activity.startActivity(Intent(activity, activity.javaClass).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Cb2Log.w(TAG, "now playing: can't bring $serviceId to the front: $it") }
        handler.postDelayed({
            if (!released && !hold.front) Cb2Log.w(TAG, "now playing: $serviceId didn't come to the front (a start from the background refused?)")
        }, BRING_BACK_CHECK_MS)
    }

    /** Fetches the picture of what plays and makes it small (~[ARTWORK_SIZE] px), off the main thread. */
    private fun loadArtwork(url: String?) {
        if (url == artworkUrl) return
        artworkUrl = url
        artwork = null
        if (url == null) return
        artworkLoader.execute {
            val bitmap = runCatching {
                (URL(url).openConnection() as HttpURLConnection).run {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    try {
                        inputStream.use { BitmapFactory.decodeStream(it) }?.let { scaled(it) }
                    } finally {
                        disconnect()
                    }
                }
            }.onFailure { Cb2Log.w(TAG, "now playing: no artwork: $it") }.getOrNull()
            handler.post {
                if (!released && artworkUrl == url && bitmap != null) {
                    artwork = bitmap
                    show()
                }
            }
        }
    }

    private fun scaled(bitmap: Bitmap): Bitmap {
        val scale = ARTWORK_SIZE.toFloat() / maxOf(bitmap.width, bitmap.height)
        if (scale >= 1) return bitmap
        return Bitmap.createScaledBitmap(bitmap, maxOf(1, (bitmap.width * scale).toInt()), maxOf(1, (bitmap.height * scale).toInt()), true)
    }

    companion object {
        private const val TAG = "CB2"
        /** The page's message channel (now-playing.js). */
        const val CHANNEL = "cb2NowPlaying"
        /** The page script, added to every TV service's pages. */
        const val SCRIPT = "now-playing.js"
        private const val ARTWORK_SIZE = 320
        private const val MAX_TEXT = 300
        /** How long Play's wish to play lasts, should the screen come back late. */
        private const val PLAY_ASKED_MS = 10_000L
        private const val BRING_BACK_CHECK_MS = 3_000L
        /** How long a screen opened on a title waits for the page to play it (a YouTube profile choice comes first). */
        private const val RESUME_MS = 180_000L
        /** Closer than this to the place, the page's own resume has done it. */
        private const val RESUME_SLACK_MS = 5_000L

        private val artworkLoader = Executors.newSingleThreadExecutor()
    }
}
