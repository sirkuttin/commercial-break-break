package com.commercialbreakbreak.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.webkit.WebView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

/**
 * Background play for a phone service's pages (see [Service.Phone.backgroundPlay]; YouTube): a
 * playing video goes on, as sound, when the app goes to the background or the screen turns off,
 * with a media notification ([PlaybackService]) to control it. Tapping the notification returns to
 * the video where it is.
 *
 * Two things pause a hidden page's video: WebView itself (Chromium pauses media in a page that isn't
 * shown, and again at every play), and the site (YouTube pauses on visibilitychange). So while a
 * video plays in the background, or is paused with its notification still there, [PageView] keeps
 * the page shown as far as WebView is concerned, and background-play.js tells the page it is still
 * visible should it hear otherwise. When the notification goes, WebView learns the page is hidden.
 * The activity never pauses the WebView (WebView.onPause, pauseTimers). Nothing is drawn while the
 * app is out of sight, and the service's wake lock is only held while something plays.
 */
class BackgroundPlay(private val activity: Activity, private val service: String, private val view: PageView, origins: Set<String>) : PlaybackService.Player {

    /**
     * The service's WebView, which can be kept shown to the page while the app isn't: WebView hears
     * that its window is hidden (Home, another app, the screen off) through onWindowVisibilityChanged.
     */
    class PageView(context: Context) : WebView(context) {
        private var windowVisibility = VISIBLE

        /** Keeps the page shown to WebView whatever the window does. */
        var keepShown = false
            set(value) {
                if (field == value) return
                field = value
                // Only a change WebView hasn't heard of: the window is out of sight.
                if (windowVisibility != VISIBLE) super.onWindowVisibilityChanged(if (value) VISIBLE else windowVisibility)
            }

        override fun onWindowVisibilityChanged(visibility: Int) {
            windowVisibility = visibility
            if (visibility == VISIBLE || !keepShown) super.onWindowVisibilityChanged(visibility)
        }
    }

    /** The page's end of cb2Media, for sending it the media controls. */
    private var page: JavaScriptReplyProxy? = null

    override val activityIntent: Intent get() = Intent(activity, activity.javaClass)

    /** The notification went: the page is shown as hidden when it is. */
    override fun ended() {
        view.keepShown = false
    }

    init {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(view, "cb2Media", origins) { _, message, _, isMainFrame, reply ->
                if (isMainFrame) message.data?.let { onReport(it, reply) }
            }
        } else {
            Log.w(TAG, "this WebView can't report playback; no background play")
        }
    }

    private fun onReport(data: String, reply: JavaScriptReplyProxy) {
        page = reply
        val state = runCatching {
            JSONObject(data).run {
                PlaybackService.State(
                    playing = getBoolean("playing"),
                    title = optString("title"),
                    artist = optString("artist"),
                    artwork = if (isNull("artwork")) null else optString("artwork"),
                    duration = optDouble("duration", 0.0),
                    position = optDouble("position", 0.0),
                    rate = optDouble("rate", 1.0),
                    next = optBoolean("next"),
                    previous = optBoolean("previous", true),
                )
            }
        }.getOrElse {
            Log.w(TAG, "bad playback report: $it")
            return
        }
        if (state.playing) {
            // One CB² stream at a time: the app's player, small or out of sight, closes for it.
            NativePlayer.playbackStarted(service)
            view.keepShown = true
            askForNotifications(activity)
        }
        PlaybackService.update(activity, this, state)
    }

    override fun command(action: String, position: Double) {
        page?.postMessage(JSONObject().put("action", action).put("position", position).toString())
    }

    /**
     * The sleep timer went off: background-play.js pauses everything the page plays (its Media
     * Session's pause, then every media element, also one kept out of the document such as
     * SoundCloud's). False if the page has never reported anything playing, so has nothing to pause
     * that the document's media elements don't show.
     */
    fun sleep(): Boolean {
        val page = page ?: return false
        page.postMessage(JSONObject().put("action", "sleep").toString())
        return true
    }

    /** The activity is closing: its video stops with it, and so does the notification. */
    fun close() = PlaybackService.closed(this)

    companion object {
        private const val TAG = "CB2"

        /**
         * Android 13 and later ask before an app shows notifications: asked once for the whole app,
         * the first time something plays with background play (a website's video, or the app's own
         * player), with the app in front. Without it background play still works, but Android may
         * leave the media notification out of the notification shade (the phone hub then offers
         * "Allow notifications", see [PhoneHomeActivity]).
         */
        fun askForNotifications(activity: Activity) {
            if (Build.VERSION.SDK_INT < 33) return
            if (activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
            val prefs = activity.getSharedPreferences("background-play", Activity.MODE_PRIVATE)
            // Not while a dialog or the system's bars have the focus: the next time asks.
            if (prefs.getBoolean("asked", false) || !activity.hasWindowFocus()) return
            Log.i(TAG, "asking to show notifications (background play)")
            prefs.edit().putBoolean("asked", true).apply()
            activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        /** True if the app may show notifications (on Android 13 and later, only once allowed). */
        fun notificationsAllowed(context: Context): Boolean =
            context.getSystemService(android.app.NotificationManager::class.java)?.areNotificationsEnabled() != false
    }
}
