package com.commercialbreakbreak.launcher

import android.app.Activity
import android.app.ActivityOptions
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Now playing's permission, for the Settings screen's "Show what's playing" (home-screen spec 5.2).
 * Android only shows a launcher other apps' media sessions while it has Notification access, a
 * switch the user turns on in the TV's settings, or, where the TV hides that screen, from a
 * computer with [ADB_COMMAND].
 */
object NowPlaying {
    /** Turns on Notification access from a computer, for TVs that hide its settings screen. */
    const val ADB_COMMAND = "adb shell cmd notification allow_listener com.commercialbreakbreak.launcher/.NowPlayingListener"

    /** The listener Android checks for the access (see [NowPlayingListener]). */
    fun listener(context: Context) = ComponentName(context, NowPlayingListener::class.java)

    /** The launcher has Notification access, so Now playing can show. */
    fun hasAccess(context: Context): Boolean {
        val listener = listener(context)
        if (Build.VERSION.SDK_INT >= 27) {
            return context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(listener)
        }
        // Before Android 8.1 there's no call for it, only the setting Android keeps the allowed
        // listeners in (later versions keep apps from reading it).
        val allowed = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
        return allowed.split(':').any { ComponentName.unflattenFromString(it) == listener }
    }

    /** The TV's Notification access screen, or null where the TV hides it (then show [ADB_COMMAND]). */
    fun accessIntent(context: Context): Intent? =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            .takeIf { context.packageManager.resolveActivity(it, 0) != null }
}

/**
 * The home screen's first row, "Now playing" (home-screen spec 5.2): while an app plays music or
 * video in the background (or has paused it), a wide card with what's playing, then Pause (or
 * Play), if the app can skip, Next, and for a Commercial Break² video in its corner window, Close
 * ([canClose]). Select on the card opens the app. No menus. The row goes
 * when the app's session ends and stays while it's paused. With several sessions it shows the one
 * playing, else the one paused most recently.
 *
 * Without Notification access ([NowPlaying.hasAccess]) Android refuses the sessions and the row
 * never shows; [start] asks again each time the home screen comes back, so it appears once the
 * access is turned on.
 *
 * The home screen is rebuilt ([changed]) only when the card would show something else (another
 * app or track, Next or Close appearing). Pause turning into Play and the progress bar are updated in the
 * views already showing, so the focus doesn't move and nothing flickers once a second.
 */
class NowPlayingRow(private val activity: Activity) : HomeRow {

    override val title = "Now playing"

    override var changed: (() -> Unit)? = null

    private val handler = Handler(Looper.getMainLooper())
    private val sessionManager = activity.getSystemService(MediaSessionManager::class.java)
    private val watched = LinkedHashMap<MediaSession.Token, Watched>()
    private var started = false
    private var current: MediaController? = null
    private var shown: List<Any?>? = null // what the card shows, to rebuild only on a change
    /**
     * Commercial Break²'s agreement number, for Close ([canClose]). Read as the row starts and as
     * sessions come and go, not on every session callback: CB² updated (or installed, or removed)
     * while the home screen shows ends its sessions, so the new number is read before its next
     * session shows.
     */
    private var cb2Contract = 0

    // The views showing now (from the last [cards]), updated in place.
    private var bar: View? = null
    private var playPause: SquareTile? = null

    /** A session being listened to, and when it last played or paused. */
    private inner class Watched(val controller: MediaController, var lastActive: Long) : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            lastActive = SystemClock.elapsedRealtime()
            update()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) = update()

        override fun onSessionDestroyed() {
            controller.unregisterCallback(this)
            watched.remove(controller.sessionToken)
            update()
        }
    }

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        cb2Contract = Apps.cb2Contract(activity)
        watch(controllers.orEmpty())
        update()
    }

    private val tick = object : Runnable {
        override fun run() {
            showProgress()
            if (started && isPlaying(current?.playbackState)) handler.postDelayed(this, 1000)
        }
    }

    override fun start() {
        started = true
        cb2Contract = Apps.cb2Contract(activity)
        val listener = NowPlaying.listener(activity)
        val controllers = try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsChanged, listener, handler)
            sessionManager.getActiveSessions(listener)
        } catch (e: SecurityException) {
            emptyList() // no Notification access: no row
        }
        watch(controllers)
        update()
    }

    override fun stop() {
        started = false
        handler.removeCallbacks(tick)
        sessionManager.removeOnActiveSessionsChangedListener(sessionsChanged)
        watch(emptyList())
    }

    /** Listens to exactly [controllers], newly found ones dated by their last position update. */
    private fun watch(controllers: List<MediaController>) {
        val tokens = controllers.map { it.sessionToken }.toSet()
        watched.entries.removeAll { (token, session) ->
            (token !in tokens).also { gone -> if (gone) session.controller.unregisterCallback(session) }
        }
        for (controller in controllers) {
            if (controller.sessionToken in watched) continue
            val session = Watched(controller, controller.playbackState?.lastPositionUpdateTime ?: 0L)
            controller.registerCallback(session, handler)
            watched[controller.sessionToken] = session
        }
    }

    /** The session to show: the one playing, else the one paused most recently, else none. */
    private fun pick(): MediaController? {
        val sessions = watched.values
        return (sessions.filter { isPlaying(it.controller.playbackState) }.takeIf { it.isNotEmpty() }
            ?: sessions.filter { it.controller.playbackState?.state == PlaybackState.STATE_PAUSED })
            .maxByOrNull { it.lastActive }?.controller
    }

    /** Picks the session again; rebuilds the home screen if the card changes, else updates it. */
    private fun update() {
        val controller = pick()
        current = controller
        val now = controller?.let { show(it) }
        if (now != shown) {
            shown = now
            changed?.invoke()
        } else {
            playPause?.let { square -> showPlayPause(square, isPlaying(controller?.playbackState)) }
            showProgress()
        }
        handler.removeCallbacks(tick)
        if (started && isPlaying(controller?.playbackState)) handler.postDelayed(tick, 1000)
    }

    /** What the card shows for [controller], minus playing or paused and the position. */
    private fun show(controller: MediaController): List<Any?> {
        val metadata = controller.metadata
        val art = artwork(metadata)
        return listOf(
            controller.sessionToken, title(metadata), artist(metadata), art?.width, art?.height,
            duration(metadata) > 0, canSkip(controller.playbackState), canClose(controller), cornerVideo,
        )
    }

    /**
     * Commercial Break² has a session only while its video is visible, and with the launcher in
     * front that means in the corner window. Any of its sessions counts, not just the one on the
     * card.
     */
    val cornerVideo: Boolean
        get() = watched.values.any {
            val state = it.controller.playbackState
            isVideo(it.controller) && (isPlaying(state) || state?.state == PlaybackState.STATE_PAUSED)
        }

    override fun cards(views: TileViews, named: (String) -> (Boolean) -> Unit): List<View> {
        bar = null
        playPause = null
        val controller = current?.takeIf { HomeRowsChoice.on(activity, HomeRowsChoice.Row.NOW_PLAYING) } ?: return emptyList()
        val metadata = controller.metadata
        val app = App(controller.packageName)
        val cards = mutableListOf(card(views, controller, app, named))

        // The squares say what they do themselves: no name under the row (UX review P4).
        val unnamed: (String) -> (Boolean) -> Unit = { { } }
        val square = SquareTile(activity, views, "nowplaying|playpause", R.drawable.ic_pause, "Pause", unnamed) {
            val c = current ?: return@SquareTile
            val playing = isPlaying(c.playbackState)
            if (playing) c.transportControls.pause() else c.transportControls.play()
            // At once, not when the app reports it (the session's callback then agrees).
            playPause?.let { showPlayPause(it, !playing) }
            // A Commercial Break² video can't play hidden behind the launcher, and Android won't let
            // CB² bring its own screen back from the background (tried on the Shield): the
            // launcher, in front, opens it, so Play means watching it again.
            if (!playing && isVideo(c)) open(views, c, App(c.packageName))
        }
        showPlayPause(square, isPlaying(controller.playbackState))
        playPause = square
        cards += square.view

        if (canSkip(controller.playbackState)) {
            cards += SquareTile(activity, views, "nowplaying|next", R.drawable.ic_skip_next, "Next", unnamed) {
                val c = current ?: return@SquareTile
                c.transportControls.skipToNext()
                if (isVideo(c)) open(views, c, App(c.packageName))
            }.view
        }

        if (canClose(controller)) {
            cards += SquareTile(activity, views, "nowplaying|close", R.drawable.ic_close, "Close", unnamed) {
                // Commercial Break² then closes its corner window and ends the session, as when the
                // window is closed from the TV's own picture-in-picture menu; the session going takes
                // the card with it (and the focus moves to the next row, see HomeActivity.sameTile).
                // Its screen isn't opened: closing is the point.
                current?.transportControls?.stop()
            }.view
        }
        if (duration(metadata) > 0) showProgress()
        return cards
    }

    /** A session whose app shows video on screen (Commercial Break²'s services): Play opens it. */
    private fun isVideo(controller: MediaController) = controller.packageName == Apps.CB2

    /**
     * Close shows: a Commercial Break² video that says it can be stopped (PlaybackState.ACTION_STOP),
     * from a CB² with contract 3 or later. That CB² says so while the video is in its corner window,
     * where Stop closes the window and ends the session (the agreement, docs/cb2-contract.md section
     * 8). It's the window's remote: on the Shield, double-pressing Home (Google TV's way to the
     * window's Full screen, Close and Pause) is NVIDIA's own shortcut, which the owner keeps
     * (2026-12-07). Older CB² builds get no Close rather than a button that does the wrong thing: the
     * session of CB²'s own player (Media3) may say it can be stopped already, and there Stop only
     * stops the player, leaving a frozen window. Only CB²: another app's Stop may just stop the
     * music, which Pause already does.
     */
    private fun canClose(controller: MediaController) =
        isVideo(controller) && cb2Contract >= 3 &&
            (controller.playbackState?.actions ?: 0L) and PlaybackState.ACTION_STOP != 0L

    /** The wide card: the artwork (or the app's banner or icon), the title, artist and app. */
    private fun card(views: TileViews, controller: MediaController, app: App, named: (String) -> (Boolean) -> Unit): View {
        val metadata = controller.metadata
        val art = artwork(metadata)
        val picture = ImageView(activity)
        val pictureWidth: Int
        when {
            art != null -> {
                picture.setImageBitmap(art)
                picture.scaleType = ImageView.ScaleType.CENTER_CROP
                pictureWidth = views.dp(CARD_HEIGHT)
            }
            app.banner != null -> {
                picture.setImageDrawable(app.banner)
                picture.scaleType = ImageView.ScaleType.FIT_CENTER
                pictureWidth = views.dp(BANNER_WIDTH)
            }
            else -> {
                picture.setImageDrawable(app.icon)
                picture.scaleType = ImageView.ScaleType.FIT_CENTER
                val pad = views.dp((CARD_HEIGHT - ICON) / 2)
                picture.setPadding(pad, pad, pad, pad)
                pictureWidth = views.dp(CARD_HEIGHT)
            }
        }
        val text = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(views.dp(12), 0, views.dp(12), views.dp(4))
            addView(line(title(metadata) ?: app.label, 18f, Color.WHITE).apply { typeface = Typeface.DEFAULT_BOLD })
            artist(metadata)?.let { addView(line(it, 12f, GREY)) }
            addView(line(app.label, 12f, GREY))
        }
        val progress = View(activity).apply {
            setBackgroundColor(PROGRESS)
            pivotX = 0f
            scaleX = 0f
            visibility = if (duration(metadata) > 0) View.VISIBLE else View.GONE
        }
        progress.tag = TileViews.BAR
        bar = progress
        val face = FrameLayout(activity).apply {
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(picture, LinearLayout.LayoutParams(pictureWidth, ViewGroup.LayoutParams.MATCH_PARENT))
                addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(progress, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, views.dp(4), Gravity.BOTTOM))
        }
        // No name under the row: the card already says the title and the app (UX review P4).
        return views.frame(face, "nowplaying|card", views.dp(CARD_WIDTH), views.dp(CARD_HEIGHT), null, null) {
            open(views, controller, app)
        }.apply {
            contentDescription = listOfNotNull(title(metadata), artist(metadata), app.label).joinToString(", ")
        }
    }

    private fun line(text: String, size: Float, color: Int) = TextView(activity).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun showPlayPause(square: SquareTile, playing: Boolean) {
        if (playing) square.set(R.drawable.ic_pause, "Pause") else square.set(R.drawable.ic_play, "Play")
    }

    /** Sets the progress bar from the session's position, counted on from its last update. */
    private fun showProgress() {
        val progress = bar ?: return
        val controller = current ?: return
        val state = controller.playbackState ?: return
        val duration = duration(controller.metadata)
        if (duration <= 0 || state.position < 0) return
        var position = state.position
        if (isPlaying(state) && state.lastPositionUpdateTime > 0) {
            position += ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong()
        }
        progress.scaleX = (position.toFloat() / duration).coerceIn(0f, 1f)
    }

    /**
     * Opens the playing app: where the session says (often the player itself), else the app's TV
     * or phone launch entry. Android 14+ only lets another app's PendingIntent open a screen if the
     * sender (the launcher, in front) says so.
     */
    private fun open(views: TileViews, controller: MediaController, app: App) {
        controller.sessionActivity?.let { pending ->
            try {
                val options = if (Build.VERSION.SDK_INT >= 34) {
                    @Suppress("DEPRECATION")
                    ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                        .toBundle()
                } else {
                    null
                }
                pending.send(activity, 0, null, null, null, null, options)
                return
            } catch (e: PendingIntent.CanceledException) {
                Log.w(TAG, "${app.label}'s session screen is gone, opening the app instead", e)
            }
        }
        val pm = activity.packageManager
        val launch = pm.getLeanbackLaunchIntentForPackage(controller.packageName)
            ?: pm.getLaunchIntentForPackage(controller.packageName)
        if (launch == null) {
            Toast.makeText(activity, "Can't open ${app.label}", Toast.LENGTH_SHORT).show()
            return
        }
        views.launch(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), app.label)
    }

    /** The playing app's name, banner and icon (its package name if Android won't say). */
    private inner class App(packageName: String) {
        val label: String
        val banner: Drawable?
        val icon: Drawable

        init {
            val pm = activity.packageManager
            val info = try {
                pm.getApplicationInfo(packageName, 0)
            } catch (e: PackageManager.NameNotFoundException) {
                null
            }
            label = info?.loadLabel(pm)?.toString() ?: packageName
            banner = info?.loadBanner(pm)
            icon = info?.loadIcon(pm) ?: pm.defaultActivityIcon
        }
    }

    private companion object {
        const val TAG = "NowPlaying"
        const val CARD_WIDTH = 340
        const val CARD_HEIGHT = 92
        const val BANNER_WIDTH = 164
        const val ICON = 48
        val GREY = Color.rgb(0x9a, 0x9a, 0xa2)
        val PROGRESS = Color.rgb(0xff, 0xd5, 0x4a)

        /** Playing, or about to (buffering, skipping): Pause shows, the position moves. */
        val PLAYING = setOf(
            PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING,
            PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING,
            PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
            PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM,
        )

        fun isPlaying(state: PlaybackState?) = state != null && state.state in PLAYING

        fun canSkip(state: PlaybackState?) = state != null && state.actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L

        fun duration(metadata: MediaMetadata?) = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L

        fun title(metadata: MediaMetadata?): String? =
            metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)?.takeIf { it.isNotBlank() }
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }

        fun artist(metadata: MediaMetadata?): String? =
            listOf(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                .firstNotNullOfOrNull { key -> metadata?.getString(key)?.takeIf { it.isNotBlank() } }

        fun artwork(metadata: MediaMetadata?): Bitmap? =
            listOf(MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                .firstNotNullOfOrNull { metadata?.getBitmap(it) }
    }
}
