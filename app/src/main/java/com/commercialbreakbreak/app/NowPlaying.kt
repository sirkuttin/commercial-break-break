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
import android.util.Log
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
 * The screen going out of sight (Home, another app in front) is a pause, never leaving playback
 * ([Hold]): the page's player may stop or unload its video as the page is hidden, and the session
 * then keeps what played last, paused where it was, with its actions, so the launcher's card stays.
 * Play (or Next) from the card meanwhile brings the screen back to the front and plays there
 * ([bringBack]): a hidden page doesn't play video on a TV.
 *
 * It is the platform's MediaSession rather than Media3's: the page isn't a Media3 Player, and the
 * platform session takes the page's reports as they are, as [PlaybackService] (background play on
 * phones) does.
 *
 * Media keys: while the service's screen has the focus, the remote's and controller's media keys go
 * to the screen first and on to the page, as before, and never reach the session. Should Android
 * hand one to the session meanwhile (a key the page didn't take, sent on as a fallback), it goes
 * back through the screen's own key handling ([mediaKey]), so the page gets it exactly as a key
 * from the remote. With the screen out of sight (another app or the launcher in front), the
 * session's usual handling applies: play/pause, play, pause and next act on the page.
 */
class NowPlaying(
    private val activity: Activity,
    private val serviceId: String,
    view: WebView,
    origins: Set<String>,
    /** The screen's key handling, for a media key handed to the session while it has the focus. */
    private val mediaKey: (KeyEvent) -> Boolean,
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
                )
            }.getOrNull()
        }
    }

    /**
     * The rule for the screen out of sight: what the session shows, from the page's reports and
     * whether the screen is in front. The page's own report counts while it plays or is paused; a
     * "none" (or no report) while the screen is out of sight, or within [GRACE_MS] of its return,
     * is a pause: the last thing that played, paused where it stopped (its position counted on to
     * when it stopped, if it was playing). Only a "none" with the screen in front, after the grace,
     * leaves playback. Times are SystemClock.elapsedRealtime.
     */
    class Hold {
        /** The page's latest report, and when it came. */
        private var latest: Report? = null
        private var latestAt = 0L
        /** The last report of something playing or paused, and when it came. */
        private var last: Report? = null
        private var lastAt = 0L
        /** When the page stopped reporting it (its first "none" since), or the screen left: -1 if neither. */
        private var stoppedAt = -1L
        /** False while the screen is out of sight. */
        var front = true
            private set
        private var shownAt = Long.MIN_VALUE / 2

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

        /** The screen went out of sight (the activity paused: Home, another app in front). */
        fun left(at: Long) {
            front = false
            if (stoppedAt < 0) stoppedAt = at
        }

        /** The screen is in front again. */
        fun shown(at: Long) {
            front = true
            shownAt = at
            if (latest?.active == true) stoppedAt = -1
        }

        /** Whether a "none" now would be held, rather than leave playback. */
        fun holding(at: Long) = !front || at < shownAt + GRACE_MS

        /** What the session shows at [at], and the time its position is from; null: nothing (inactive). */
        fun showing(at: Long): Pair<Report, Long>? {
            val now = latest
            if (now != null && now.active) return now to latestAt
            val kept = last ?: return null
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
                // One CB² stream at a time: the app's player, small or out of sight, closes for it.
                if (now.state == Report.PLAYING) NativePlayer.playbackStarted(serviceId)
                show()
            }
        } else {
            Log.w(TAG, "this WebView can't report playback; no media session")
        }
    }

    /** Shows the page's state again (the app's player may have the title now, or be done with it). */
    fun refresh() = show()

    /**
     * The service's screen went out of sight (its activity paused: Home, another app in front): what
     * plays is paused from now on, whatever the page then says, until the screen is back.
     */
    fun screenLeft() {
        hold.left(SystemClock.elapsedRealtime())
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
            Log.i(TAG, "now playing: $serviceId back in front, playing")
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
                if (it.isActive) Log.i(TAG, "media session inactive for $serviceId")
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
                .setActions(now.actions)
                .setState(now.playbackState, position, if (now.state == Report.PLAYING) now.rate.toFloat() else 0f, reportedAt)
                .build(),
        )
        if (!session.isActive) {
            Log.i(TAG, "media session active for $serviceId")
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
    }.onFailure { Log.w(TAG, "no media session: $it") }.getOrNull().also { session = it }

    private inner class Callback : MediaSession.Callback() {
        override fun onPlay() {
            command("play")
            bringBack()
        }

        override fun onPause() = command("pause")
        override fun onSkipToNext() {
            if (hold.showing(SystemClock.elapsedRealtime())?.first?.next != true) return
            command("next")
            bringBack()
        }

        override fun onSeekTo(pos: Long) = command("seek", pos / 1000.0)

        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
            // With the service's screen in front, the page takes media keys as it always has.
            if (activity.hasWindowFocus() && !activity.isFinishing) {
                val key = keyEvent(mediaButtonIntent) ?: return super.onMediaButtonEvent(mediaButtonIntent)
                mediaKey(key)
                return true
            }
            return super.onMediaButtonEvent(mediaButtonIntent)
        }
    }

    @Suppress("DEPRECATION") // the typed getParcelableExtra is API 33
    private fun keyEvent(intent: Intent): KeyEvent? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        else intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)

    private fun command(action: String, position: Double = 0.0) {
        runCatching { page?.postMessage(JSONObject().put("action", action).put("position", position).toString()) }
            .onFailure { Log.w(TAG, "now playing: page gone: $it") }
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
        Log.i(TAG, "now playing: bringing $serviceId to the front to play")
        runCatching { activity.startActivity(Intent(activity, activity.javaClass).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Log.w(TAG, "now playing: can't bring $serviceId to the front: $it") }
        handler.postDelayed({
            if (!released && !hold.front) Log.w(TAG, "now playing: $serviceId didn't come to the front (a start from the background refused?)")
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
            }.onFailure { Log.w(TAG, "now playing: no artwork: $it") }.getOrNull()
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

        private val artworkLoader = Executors.newSingleThreadExecutor()
    }
}
