package com.commercialbreakbreak.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Background play's foreground service (see [BackgroundPlay]): while a phone service's video plays,
 * it keeps the app's process running with the screen off or the app in the background, and shows
 * the media notification (also on the lock screen) through a [MediaSession], so the notification,
 * the lock screen, headsets and Bluetooth devices can play, pause, skip and seek.
 *
 * The page stays in the activity's WebView; this only passes the controls on to it ([Player]). It
 * starts when a video starts playing (the app is in front then, as Android requires), and stops when
 * the video has been paused for [PAUSED_FOR], when the notification's close button is pressed, or
 * when the service's activity closes (Back out of it, or swiping it away in the recent apps).
 */
class PlaybackService : Service() {

    /** The page playing: takes the media controls. */
    interface Player {
        /** "play", "pause", "next", "previous" or "seek" (to [position], in seconds). */
        fun command(action: String, position: Double = 0.0)

        /** Opens the service's activity (the notification's tap). */
        val activityIntent: Intent
    }

    /** What the page plays, as background-play.js reports it. Times in seconds. */
    data class State(
        val playing: Boolean,
        val title: String,
        val artist: String,
        val artwork: String?,
        val duration: Double,
        val position: Double,
        val rate: Double,
        val next: Boolean,
        /** When [position] was reported (SystemClock.elapsedRealtime). */
        val at: Long = SystemClock.elapsedRealtime(),
    )

    private lateinit var session: MediaSession
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var audio: AudioManager
    private lateinit var focus: AudioFocusRequest
    private val handler = Handler(Looper.getMainLooper())
    private val stopWhenPaused = Runnable { end() }
    /** The picture of what plays, fetched from [artworkUrl]. */
    private var artwork: Bitmap? = null
    private var artworkUrl: String? = null
    private var hasFocus = false
    /** Paused by Android for a while (a call, another app's short sound); resumes when that ends. */
    private var pausedForFocus = false

    // Headphones unplugged or a Bluetooth headset gone: pause rather than play out loud.
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (state?.playing == true) player?.command("pause")
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Playing in the background", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            },
        )
        session = MediaSession(this, "CB2").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = control("play")
                override fun onPause() = control("pause")
                override fun onSkipToNext() = control("next")
                override fun onSkipToPrevious() = control("previous")
                override fun onSeekTo(pos: Long) = control("seek", pos / 1000.0)
                override fun onStop() = close()
                override fun onCustomAction(action: String, extras: Bundle?) {
                    if (action == ACTION_CLOSE) close()
                }
            }, handler)
            isActive = true
        }
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cb2:playback")
        wakeLock.setReferenceCounted(false)
        audio = getSystemService(AudioManager::class.java)
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            .setOnAudioFocusChangeListener({ change -> onFocusChange(change) }, handler)
            .build()
        registerReceiver(noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CLOSE -> close()
            ACTION_PLAY -> control("play")
            ACTION_PAUSE -> control("pause")
            ACTION_NEXT -> control("next")
            ACTION_PREVIOUS -> control("previous")
        }
        // Started to play (or by a button): it must be in the foreground within seconds.
        if (instance === this) show()
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?) = null

    // The service's activity swiped away in the recent apps: closing it stops its video.
    override fun onTaskRemoved(rootIntent: Intent?) = close()

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        unregisterReceiver(noisy)
        audio.abandonAudioFocusRequest(focus)
        if (wakeLock.isHeld) wakeLock.release()
        session.release()
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun control(action: String, position: Double = 0.0) {
        if (action == "play") pausedForFocus = false
        player?.command(action, position)
    }

    /** The notification's close button or the media controls' stop: pauses the video and goes. */
    private fun close() {
        if (state?.playing == true) player?.command("pause")
        end()
    }

    private fun end() {
        handler.removeCallbacks(stopWhenPaused)
        state = null
        if (instance === this) instance = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun onFocusChange(change: Int) {
        val playing = state?.playing == true
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                // Another app plays now; asked again the next time the video plays.
                hasFocus = false
                if (playing) player?.command("pause")
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> if (playing) {
                pausedForFocus = true
                player?.command("pause")
            }
            AudioManager.AUDIOFOCUS_GAIN -> if (pausedForFocus) {
                pausedForFocus = false
                player?.command("play")
            }
        }
    }

    /** Shows [state] in the media session and the notification. */
    private fun show() {
        val state = state ?: return end()
        val playing = state.playing
        handler.removeCallbacks(stopWhenPaused)
        if (playing) {
            // The page's sound and network need the processor with the screen off.
            wakeLock.acquire(WAKE_LOCK_FOR)
            if (!hasFocus) hasFocus = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            if (wakeLock.isHeld) wakeLock.release()
            handler.postDelayed(stopWhenPaused, PAUSED_FOR)
        }
        loadArtwork(state.artwork)

        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, state.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, state.artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, (state.duration * 1000).toLong())
                .apply { artwork?.let { putBitmap(MediaMetadata.METADATA_KEY_ART, it) } }
                .build(),
        )
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_STOP or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        if (state.duration > 0) actions = actions or PlaybackState.ACTION_SEEK_TO
        if (state.next) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(
                    if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    (state.position * 1000).toLong(), if (playing) state.rate.toFloat() else 0f, state.at,
                )
                // Android 13 and later build the controls from the session: the close button.
                .addCustomAction(PlaybackState.CustomAction.Builder(ACTION_CLOSE, "Close", R.drawable.ic_media_close).build())
                .build(),
        )

        val open = player?.activityIntent?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(state.title)
            .setContentText(state.artist)
            .setLargeIcon(artwork)
            .setContentIntent(open)
            .setDeleteIntent(action(ACTION_CLOSE))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setOngoing(playing)
            .setShowWhen(false)
            .addAction(button(R.drawable.ic_media_previous, "Previous", ACTION_PREVIOUS))
            .addAction(
                if (playing) button(R.drawable.ic_media_pause, "Pause", ACTION_PAUSE)
                else button(R.drawable.ic_media_play, "Play", ACTION_PLAY),
            )
        if (state.next) builder.addAction(button(R.drawable.ic_media_next, "Next", ACTION_NEXT))
        builder.addAction(button(R.drawable.ic_media_close, "Close", ACTION_CLOSE))
        val notification = builder
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, *(if (state.next) intArrayOf(2) else intArrayOf())))
            .build()

        // Started with startForegroundService, so in the foreground at once; it stays there while
        // paused too, so the video can resume from the lock screen or a headset.
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION, notification)
        }
    }

    private fun action(name: String) = PendingIntent.getService(
        this, name.hashCode(), Intent(this, PlaybackService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun button(icon: Int, title: String, name: String) =
        Notification.Action.Builder(Icon.createWithResource(this, icon), title, action(name)).build()

    /** Fetches the picture of what plays (YouTube's thumbnail), shown in the notification. */
    private fun loadArtwork(url: String?) {
        if (url == artworkUrl) return
        artworkUrl = url
        artwork = null
        if (url == null || !url.startsWith("https://")) return
        artworkLoader.execute {
            val bitmap = runCatching {
                (URL(url).openConnection() as HttpURLConnection).run {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    try {
                        inputStream.use { BitmapFactory.decodeStream(it) }
                    } finally {
                        disconnect()
                    }
                }
            }.onFailure { Log.w(TAG, "no artwork: $it") }.getOrNull()
            handler.post {
                if (artworkUrl == url && bitmap != null && instance === this) {
                    artwork = scaled(bitmap)
                    show()
                }
            }
        }
    }

    private fun scaled(bitmap: Bitmap): Bitmap {
        val scale = ARTWORK_SIZE.toFloat() / maxOf(bitmap.width, bitmap.height)
        if (scale >= 1) return bitmap
        return Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
    }

    companion object {
        private const val TAG = "CB2"
        private const val CHANNEL = "playback"
        private const val NOTIFICATION = 1
        private const val ACTION_CLOSE = "close"
        private const val ACTION_PLAY = "play"
        private const val ACTION_PAUSE = "pause"
        private const val ACTION_NEXT = "next"
        private const val ACTION_PREVIOUS = "previous"
        /** How long a paused video keeps the service (and its notification) before it goes. */
        private const val PAUSED_FOR = 10 * 60 * 1000L
        /** Renewed on every report while playing (at least every video), so a stuck page can't hold it forever. */
        private const val WAKE_LOCK_FOR = 4 * 60 * 60 * 1000L
        private const val ARTWORK_SIZE = 512

        private val artworkLoader = Executors.newSingleThreadExecutor()
        private var instance: PlaybackService? = null
        private var player: Player? = null
        private var state: State? = null

        /**
         * What [from]'s page plays now. Starts the service when something starts playing; while it
         * runs, the page last playing has the controls.
         */
        fun update(context: Context, from: Player, now: State) {
            if (from !== player && player != null && !now.playing) return // another page's pause
            player = from
            state = now
            val running = instance
            if (running != null) {
                running.show()
            } else if (now.playing) {
                runCatching { context.startForegroundService(Intent(context, PlaybackService::class.java)) }
                    .onFailure { Log.w(TAG, "can't play in the background: $it") }
            }
        }

        /** [from]'s page is gone (its activity closed): its video stops, and the notification goes. */
        fun closed(from: Player) {
            if (from !== player) return
            player = null
            instance?.end() ?: run { state = null }
        }
    }
}
