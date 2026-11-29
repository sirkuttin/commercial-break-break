package com.commercialbreakbreak.app

import android.Manifest
import android.app.Activity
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
 * Sites pause their video when their page is hidden; background-play.js tells the page it is still
 * visible while something plays, and reports what plays here. The activity never pauses the WebView
 * (WebView.onPause, pauseTimers), so the page keeps running in the background; it only uses the
 * processor while something plays (the video isn't drawn, and the service's wake lock goes on pause).
 */
class BackgroundPlay(private val activity: Activity, view: WebView, origins: Set<String>) : PlaybackService.Player {

    /** The page's end of cb2Media, for sending it the media controls. */
    private var page: JavaScriptReplyProxy? = null

    override val activityIntent: Intent get() = Intent(activity, activity.javaClass)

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
                )
            }
        }.getOrElse {
            Log.w(TAG, "bad playback report: $it")
            return
        }
        if (state.playing) askForNotifications()
        PlaybackService.update(activity, this, state)
    }

    override fun command(action: String, position: Double) {
        page?.postMessage(JSONObject().put("action", action).put("position", position).toString())
    }

    /** The activity is closing: its video stops with it, and so does the notification. */
    fun close() = PlaybackService.closed(this)

    /**
     * Android 13 and later ask before an app shows notifications: asked once, the first time a video
     * plays (with the app in front). Without it background play still works, but Android may leave
     * the media notification out of the notification shade.
     */
    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT < 33) return
        if (activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = activity.getSharedPreferences("background-play", Activity.MODE_PRIVATE)
        if (prefs.getBoolean("asked", false) || !activity.hasWindowFocus()) return
        prefs.edit().putBoolean("asked", true).apply()
        activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    private companion object {
        const val TAG = "CB2"
    }
}
