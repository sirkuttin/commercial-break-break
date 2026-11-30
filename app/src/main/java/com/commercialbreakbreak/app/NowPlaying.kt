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
 * something plays or is paused in the page, and inactive when the page leaves playback, when the
 * app's own player has the service's title ([NativePlayerSession] then has the session that counts),
 * and released with the screen ([release]).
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

    private val handler = Handler(Looper.getMainLooper())
    private var session: MediaSession? = null
    private var released = false
    /** The page's end of cb2NowPlaying, for the session's controls. */
    private var page: JavaScriptReplyProxy? = null
    private var report: Report? = null
    /** When [report] came (SystemClock.elapsedRealtime), for the position. */
    private var reportedAt = 0L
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
                report = now
                reportedAt = SystemClock.elapsedRealtime()
                show()
            }
        } else {
            Log.w(TAG, "this WebView can't report playback; no media session")
        }
    }

    /** Shows the page's state again (the service's screen is back: the app's player may be done). */
    fun refresh() = show()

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
        val now = report
        if (now == null || !now.active || nativePlayerHasIt()) {
            session?.let {
                if (it.isActive) Log.i(TAG, "media session inactive for $serviceId")
                it.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_NONE, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 0f).build())
                it.isActive = false
            }
            return
        }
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
        override fun onPlay() = command("play")
        override fun onPause() = command("pause")
        override fun onSkipToNext() {
            if (report?.next == true) command("next")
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

        private val artworkLoader = Executors.newSingleThreadExecutor()
    }
}
