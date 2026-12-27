package com.commercialbreakbreak.app

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.drm.MediaDrmCallback
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The app's own player for a service's movies and episodes (see [NativePlayer]): Pluto TV's on TVs
 * (the pluto.nativePlayer mod), Paramount+'s on phones (paramount.nativePlayer).
 *
 * The page hands over a title; this asks the service's [PlayerSource] for its stream (the source
 * starts its own session and removes the ad breaks it can) and plays it with Media3 and the
 * device's Widevine. If that fails before the first picture, the source's next way is tried (Pluto:
 * 1080p, then 720p); when none is left, the page plays the title itself as before where it can
 * (Pluto), or the player says it couldn't play it (Paramount+); a failure later hands the page the
 * position.
 *
 * On a TV, built for a remote and a controller: OK, Play/Pause, X and Start play and pause; left and
 * right (L1, R1, the media keys) wind back and forward, held to scan; down, Menu or Y open subtitles
 * and audio; Back hides the controls while they show, else closes it and returns to the page. Home (or a PiP key) shrinks it into a corner.
 * On a phone or tablet, by touch, in landscape: a tap shows the controls (close, subtitles and audio,
 * 10 s back, play/pause, 10 s forward, a seek bar to drag); Back closes; Home goes on in a small window.
 */
@OptIn(UnstableApi::class)
class NativePlayerActivity : Activity() {

    private var handover: NativePlayer.Handover? = null
    private lateinit var source: PlayerSource
    private lateinit var title: PlayerTitle
    /** The page's start position (s) for the title it handed over; none for later episodes. */
    private var pageStart: Long? = null
    /** The next way of starting the title to try (see [PlayerSource.stream]). */
    private var attempt = 0
    /** The way the playing title was started. */
    private var way = 0
    private var player: ExoPlayer? = null
    /** Where the current title started (ms), for a fallback to the page before it played. */
    private var startPosition = 0L
    /** The first picture of the current title is on screen. */
    private var started = false
    private var closing = false
    private var inPip = false
    private var wasInPip = false
    /** The next episode, once looked up (see [lookUpNext]). */
    private var next: PlayerTitle? = null
    private var nextLookedUp = false
    private var videoLine = ""
    /** The current title's quality was compared with the page's (see [checkTracks]). */
    private var qualityChecked = false
    /** Times the current title played on after its output protection dropped (see onPlayerError). */
    private var outputRecoveries = 0

    // For [playLower]; noted as they come, as the player forgets them when it stops on an error.
    private var playableHeights = emptyList<Int>()
    private var videoHeight = 0 // of the version playing now; after [playLower], at most its limit
    /**
     * The title went back to the page for lack of the TV's copy protection (HDCP: the TV is off, or
     * the link doesn't do it): not the player's failure, so it doesn't count towards pausing it.
     */
    private var noHdcp = false
    /** A touch screen (a phone or tablet): touch controls, in landscape. */
    private var touch = false
    /** The media session, notification and background play (see [NativePlayerSession]). */
    private lateinit var media: NativePlayerSession
    /** Out of sight (between onStop and onStart). */
    private var stopped = false
    /** The user left the player (Home, another app: onUserLeaveHint) since it was last in front. */
    private var userLeft = false
    /**
     * This player's [NativePlayer.closeOpen] and [NativePlayer.bringBack], kept so that only this
     * player takes back its own: an old player destroyed after a new one has started (a new title
     * handed over) must not take away the new one's.
     */
    private val closeMe: () -> Unit = { close(NativePlayer.Ending.Done, showPage = false) }
    private val bringMeBack: () -> Boolean = { bringBack() }

    private val handler = Handler(Looper.getMainLooper())
    private val background = Executors.newSingleThreadExecutor()

    private lateinit var playerView: PlayerView
    private lateinit var overlay: LinearLayout
    private lateinit var heading: TextView
    private lateinit var detail: TextView
    private lateinit var quality: TextView
    private lateinit var elapsed: TextView
    private lateinit var remaining: TextView
    private lateinit var bar: SeekBarView
    private lateinit var keysLine: ButtonHints.KeyHint
    private lateinit var pausedBadge: TextView
    private lateinit var status: TextView
    private lateinit var spinner: ProgressBar
    /** Touch screens: the close and subtitles buttons along the top, and the play buttons in the middle. */
    private var topBar: View? = null
    private var centre: View? = null
    private var playButton: TextView? = null
    private var sheet: View? = null
    private var nextCard: View? = null
    /** The message shown when the title can't play (with its Close button). */
    private var errorCard: View? = null
    private lateinit var hints: ButtonHints
    private lateinit var gamepad: Gamepad
    private var replaying = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val handover = NativePlayer.current
        // The notification's tap brings an open player's task to the front without creating one (see
        // resumeIntent): an instance created by it found the player gone (a notification left over).
        if (handover == null || !handover.open || savedInstanceState != null || intent.getBooleanExtra(NativePlayerSession.EXTRA_RESUME, false)) {
            // Nothing to play (an old instance brought back after the app was stopped): back to the page.
            finish()
            return
        }
        this.handover = handover
        source = handover.source
        touch = !Device.isTv(this)
        // Named after the service ("Pluto TV CB²"), as its picture-in-picture window and menus show it.
        @Suppress("DEPRECATION") // the String constructor: the Builder is API 33
        setTaskDescription(android.app.ActivityManager.TaskDescription("${source.serviceName} CB²"))
        NativePlayer.closeOpen = closeMe
        // The notification's close and the sleep timer: back to the page only if the player is in sight.
        media = NativePlayerSession(this, source) { close(NativePlayer.Ending.Done, showPage = !stopped && !inPip) }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        requestedOrientation = if (touch) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        buildViews()
        if (touch) fullScreen()
        gamepad = Gamepad(KeyEvent.KEYCODE_MENU) { replay(it) }
        title = source.first
        showTitle()
        showStatus(source.words.starting)
        // The source may first read the title's details (Paramount+: its page), then it starts.
        background.execute {
            runCatching { source.prepare() }.onFailure { Cb2Log.w(TAG, "prepare: $it") }
            handler.post {
                if (closing) return@post
                title = source.first
                Redact.title(source.service, title)
                pageStart = source.pageStart
                val saved = PlayerResume.saved(this, source.service, title.id)
                load(if (source.restart) 0 else PlayerResume.startPosition(pageStart, saved))
            }
        }
        handler.post(tick)
    }

    /** Touch screens: no status or navigation bars (a swipe from the edge shows them for a moment). */
    private fun fullScreen() {
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.apply {
                hide(WindowInsets.Type.systemBars())
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    // ---- Starting a title ----

    /** Starts the current [title] at [position] (ms), from the first way of asking for it. */
    private fun load(position: Long) {
        startPosition = position
        attempt = 0
        started = false
        qualityChecked = false
        outputRecoveries = 0
        next = null
        nextLookedUp = false
        showTitle()
        tryNext()
    }

    /** Tries the next way of starting the title; when none is left, says so (or the page plays it). */
    private fun tryNext() {
        val current = attempt++
        val name = title.detail ?: heading.text
        showStatus((if (current == 0) source.words.starting else source.words.retrying) + "\n" + name)
        val wanted = title
        background.execute {
            val result = runCatching { source.stream(wanted, current) }
            handler.post {
                if (closing || wanted.id != title.id) return@post
                result.fold(
                    onSuccess = { stream -> if (stream == null) cannotPlay(null) else play(stream, current) },
                    onFailure = { e ->
                        Cb2Log.w(TAG, "couldn't start ${wanted.id} (way ${current + 1}): $e")
                        if (e is PlayerRefusal) cannotPlay(e.message) else tryNext()
                    },
                )
            }
        }
    }

    /** No way of starting the title worked: the page plays it where it can, else the player says why ([reason]). */
    private fun cannotPlay(reason: String?) {
        val handover = handover ?: return
        Cb2Log.w(TAG, "${title.id} didn't start natively${reason?.let { ": $it" } ?: ""}")
        if (title.id != handover.source.first.id) {
            Toast.makeText(this, "The next episode didn't start", Toast.LENGTH_LONG).show()
            close(NativePlayer.Ending.Done)
        } else if (source.pageCanPlay && reason == null) {
            source.words.pagePlays?.let { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
            close(NativePlayer.Ending.Page(startPosition))
        } else {
            showError(reason ?: source.words.cannotPlay)
        }
    }

    // ---- Never worse than the page ----

    /** True while the title playing is the one the page handed over and could play itself as well. */
    private fun pageComparable() =
        source.pageCanPlay && source.pageHeight > 0 && title.id == handover?.source?.first?.id

    /**
     * The manifest [title] was started with, as played (the ad breaks removed); loader thread. If it
     * lists nothing better than the page plays, the next way is tried (Pluto: the page's app at
     * L1), and when none is left the page plays it.
     */
    private fun manifestRead(manifest: ByteArray, wanted: PlayerTitle, way: Int) {
        val renditions = runCatching { PlayerDiagnostics.videoRenditions(manifest) }.getOrNull() ?: return
        val listed = renditions.maxOfOrNull { it.height } ?: return
        Cb2Log.i(TAG, "manifest video: ${renditions.distinctBy { it.height }.joinToString(", ")} (${renditions.size} in all)")
        handler.post {
            if (closing || started || wanted.id != title.id || way != this.way || !pageComparable()) return@post
            if (NativePlayer.quality(listed, listed, source.pageHeight, source.pageHeightIsEnough) != NativePlayer.Quality.NOT_LISTED) return@post
            Cb2Log.w(TAG, "way ${way + 1} lists ${listed}p at best, no better than the page's ${source.pageHeight}p")
            player?.release()
            player = null
            source.failed(way)
            tryNext()
        }
    }

    /**
     * A period's tracks are known: if it lists versions better than the page plays but the player
     * can use none of them here (the device's limits), the page's own player is as good, and takes
     * over from the same place. Decided once per title, on the first period that lists better.
     */
    private fun checkTracks(tracks: Tracks) {
        val heights = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
            .flatMap { group -> (0 until group.length).filter { group.isTrackSupported(it) }.map { group.getTrackFormat(it).height } }
        if (heights.isNotEmpty()) playableHeights = heights
        if (qualityChecked || closing || !pageComparable()) return
        val video = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO && it.length > 0 }
        if (video.isEmpty()) return
        fun best(group: Tracks.Group, use: (Int) -> Boolean) = (0 until group.length).filter(use).maxOfOrNull { group.getTrackFormat(it).height } ?: 0
        val listed = video.maxOf { group -> best(group) { true } }
        val playable = video.maxOf { group -> best(group) { group.isTrackSupported(it) && group.isTrackSelected(it) } }
        // A period with nothing better (a clip, or a stream without HD, which manifestRead handles): wait.
        if (NativePlayer.quality(listed, listed, source.pageHeight, source.pageHeightIsEnough) == NativePlayer.Quality.NOT_LISTED) return
        qualityChecked = true
        Cb2Log.i(TAG, "best version ${playable}p playable of ${listed}p listed; the page plays ${source.pageHeight}p")
        if (NativePlayer.quality(listed, playable, source.pageHeight, source.pageHeightIsEnough) != NativePlayer.Quality.NOT_PLAYABLE) return
        val position = if (started) player?.currentPosition ?: startPosition else startPosition
        Cb2Log.w(TAG, "can't play better than the page here: the page plays ${title.id} from ${position / 1000} s")
        savePosition()
        source.words.pageAsGood?.let { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
        close(NativePlayer.Ending.Page(position))
    }

    /**
     * Video versions up to the screen's real size. On a TV, Media3 takes the screen size from the
     * vendor.display-size property when it is set, over the display's mode; the onn 4K Pro (on a TV
     * whose EDID it doesn't recognise) reports a smaller size there than its 1080p mode, which
     * capped the versions at 480p. The larger of the two is used.
     */
    private fun limitToScreen(p: ExoPlayer) {
        val media3 = Util.getCurrentDisplayModeSize(this)
        val mode = runCatching {
            getSystemService(android.hardware.display.DisplayManager::class.java)
                .getDisplay(android.view.Display.DEFAULT_DISPLAY).mode.let { android.graphics.Point(it.physicalWidth, it.physicalHeight) }
        }.getOrNull()
        val bigger = mode != null && mode.x.toLong() * mode.y > media3.x.toLong() * media3.y
        Cb2Log.i(TAG, "screen: Media3 ${media3.x}x${media3.y}, display mode ${mode?.let { "${it.x}x${it.y}" } ?: "?"}" +
            if (bigger) ": the display mode is used" else "")
        if (bigger) p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setViewportSize(mode!!.x, mode.y, true).build()
    }

    private fun play(stream: PlayerStream, way: Int) {
        this.way = way
        player?.release()
        playableHeights = emptyList()
        videoHeight = 0
        val http = DefaultHttpDataSource.Factory().setUserAgent(stream.userAgent).setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(stream.headers)
        val posted = HttpMediaDrmCallback(stream.license, true,
            DefaultHttpDataSource.Factory().setUserAgent(stream.userAgent).setDefaultRequestProperties(stream.licenseHeaders))
        val license: MediaDrmCallback = stream.licenseRequest?.let { OwnLicenseRequest(stream.license, it, posted) } ?: posted
        val drm = DefaultDrmSessionManager.Builder()
            .setUuidAndExoMediaDrmProvider(C.WIDEVINE_UUID) { uuid ->
                FrameworkMediaDrm.DEFAULT_PROVIDER.acquireExoMediaDrm(uuid).also { drm ->
                    // The licence's keys and whether each may be used (an HD key held back for want
                    // of HDCP shows as "output not allowed").
                    runCatching {
                        drm.setOnKeyStatusChangeListener { _, _, keys, _ ->
                            Cb2Log.i(TAG, "licence keys: " + keys.joinToString(", ") { k ->
                                k.keyId.takeLast(4).joinToString("") { "%02x".format(it) } + " " + keyStatus(k.statusCode)
                            })
                        }
                    }
                }
            }
            .apply {
                if (stream.mixedClear) {
                    // Pluto's stitched manifests can mix clear clips with encrypted parts of the title.
                    setMultiSession(true)
                    setPlayClearSamplesWithoutKeys(true)
                    setUseDrmSessionsForClearContent(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)
                }
            }
            .build(license)
        val rewrite = stream.rewrite
        val mod = stream.rewriteMod
        val wanted = title
        val read = { manifest: ByteArray -> manifestRead(manifest, wanted, way) }
        val sources = DefaultMediaSourceFactory(DataSource.Factory {
            ManifestRewriting(http.createDataSource(), stream.manifest, rewrite, read) { if (mod != null) Mods.acted(applicationContext, source.service, mod) }
        }).setDrmSessionManagerProvider { drm }
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(sources)
            // Starts near the top rather than climbing from the lowest quality.
            .setBandwidthMeter(DefaultBandwidthMeter.Builder(this).setInitialBitrateEstimate(INITIAL_BITRATE).build())
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            // Phones: unplugging headphones pauses, as in other players.
            .setHandleAudioBecomingNoisy(touch)
            // Background play: the processor and Wi-Fi stay awake while it plays with the screen off.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player = p
        media.attach(p)
        applyTrackChoices(p)
        PlayerDiagnostics.logDevice(this)
        limitToScreen(p)
        tracksLine = ""
        playerView.player = p
        p.addListener(PlayerEvents())
        p.addAnalyticsListener(Analytics())
        val drmConfig = MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID).setLicenseUri(stream.license).build()
        val subtitles = subtitlesToOffer(stream.subtitles)
        if (subtitles.isNotEmpty()) Cb2Log.i(TAG, "subtitles offered: ${subtitles.joinToString { it.language }} (of ${stream.subtitles.size})")
        p.setMediaItem(MediaItem.Builder().setUri(stream.manifest).setMimeType(MimeTypes.APPLICATION_MPD)
            .setMediaMetadata(NativePlayerSession.metadata(source, title))
            .setDrmConfiguration(drmConfig)
            .setSubtitleConfigurations(subtitles.map {
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(it.url))
                    .setMimeType(MimeTypes.APPLICATION_TTML)
                    .setLanguage(it.language)
                    .setLabel(it.name)
                    .build()
            })
            .build())
        if (startPosition > 0) p.seekTo(startPosition)
        p.prepare()
        p.playWhenReady = true
        Cb2Log.i(TAG, "playing ${title.id} as ${stream.describe} from ${startPosition / 1000} s")
    }

    private inner class PlayerEvents : Player.Listener {
        override fun onRenderedFirstFrame() {
            if (started) return
            started = true
            hideStatus()
            showOverlay()
            hints.playbackStarted()
        }

        override fun onPlayerError(error: PlaybackException) {
            Cb2Log.w(TAG, "player error ${error.errorCodeName}: ${error.cause}")
            val p = player ?: return
            if (started && error.errorCode == PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION && outputRecoveries < MAX_OUTPUT_RECOVERIES) {
                // The licence's output protection (HDCP) dropped ("Required output protections are
                // not active"; Paramount+'s HD keys need HDCP, Pluto's don't): seen on the Shield
                // during picture-in-picture as its TV's HDCP link went down. It plays on from the
                // same place once the link is back; a link that stays down ends as any other error.
                outputRecoveries++
                Cb2Log.w(TAG, "output protection dropped; playing on from ${p.currentPosition / 1000} s (${outputRecoveries} of $MAX_OUTPUT_RECOVERIES)")
                handler.postDelayed({ if (!closing && player === p) p.prepare() }, OUTPUT_RECOVERY_MS)
                return
            }
            if (missingKey(error) && playLower(p)) return
            if (outputProtection(error)) {
                // No HDCP to the TV ("Required output protections are not active": the TV is off, or
                // the link doesn't do it). Every way of starting asks for the same keys, so trying
                // again only delays it: the page plays it, saying why once.
                Cb2Log.w(TAG, "no output protection (HDCP): the page plays ${title.id}")
                val position = if (started) p.currentPosition else startPosition
                if (started) savePosition()
                p.release()
                player = null
                if (source.pageCanPlay && title.id == handover?.source?.first?.id) {
                    noHdcp = true
                    Toast.makeText(this@NativePlayerActivity, noHdcpNote(), Toast.LENGTH_LONG).show()
                    close(NativePlayer.Ending.Page(position))
                } else {
                    showError("HD needs the TV's copy protection (HDCP), which isn't on. Check that the TV is on and the box is plugged into it directly, then play the title again.")
                }
                return
            }
            if (!started) {
                // The license or the stream didn't work this way: the next one.
                p.release()
                player = null
                source.failed(way)
                tryNext()
            } else {
                savePosition()
                if (source.pageCanPlay && title.id == handover?.source?.first?.id) {
                    source.words.pageGoesOn?.let { Toast.makeText(this@NativePlayerActivity, it, Toast.LENGTH_LONG).show() }
                    close(NativePlayer.Ending.Page(p.currentPosition))
                } else if (source.pageCanPlay) {
                    source.words.pageGoesOn?.let { Toast.makeText(this@NativePlayerActivity, it, Toast.LENGTH_LONG).show() }
                    close(NativePlayer.Ending.Done)
                } else {
                    p.release()
                    player = null
                    showError("Playback stopped (${error.errorCodeName}). Your place is kept: play the title again to go on from there.")
                }
            }
        }

        override fun onPlaybackStateChanged(state: Int) {
            spinner.visibility = if ((state == Player.STATE_BUFFERING && started) || status.visibility == View.VISIBLE) View.VISIBLE else View.GONE
            if (state == Player.STATE_ENDED) ended()
            updateOverlay()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // Another app's (or a service page's) sound took the audio focus: the player pauses, as
            // players do. In picture-in-picture that looks like a stopped window; the log says why.
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) {
                Cb2Log.i(TAG, "paused: another app took the sound (audio focus)" + if (inPip) ", in picture-in-picture" else "")
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) savePosition()
            updateOverlay()
            if (isPlaying) scheduleHide() else showOverlay()
            hints.setScreen(controllerScreen())
            updatePip()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            updatePip()
            // The badge says what is on screen now, not what the decoder was last fed (an
            // adaptive switch reaches the screen seconds after the new version starts loading).
            if (videoSize.height > 0) {
                quality.text = qualityLabel(videoSize.height)
                Cb2Log.i(TAG, "on screen ${videoSize.width}x${videoSize.height}")
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            checkTracks(tracks)
            val line = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }.joinToString(" | ") { group ->
                (0 until group.length).joinToString(", ") { i ->
                    val f = group.getTrackFormat(i)
                    "${f.width}x${f.height} ${f.bitrate / 1000}k ${f.codecs} ${C.getFormatSupportString(group.getTrackSupport(i))}" +
                        if (group.isTrackSelected(i)) " (selected)" else ""
                }
            }
            if (line != tracksLine) {
                tracksLine = line
                Cb2Log.i(TAG, "video tracks: ${line.ifEmpty { "none" }}")
            }
        }
    }

    /** The video tracks last logged (only changes are logged: Pluto's titles are many periods). */
    private var tracksLine = ""

    private inner class Analytics : AnalyticsListener {
        override fun onVideoInputFormatChanged(eventTime: AnalyticsListener.EventTime, format: Format, decoderReuseEvaluation: DecoderReuseEvaluation?) {
            videoHeight = format.height
            videoLine = "${format.width}x${format.height} ${format.bitrate / 1000} kbps ${format.codecs}"
            Cb2Log.i(TAG, "video $videoLine")
        }

        override fun onVideoDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
            Cb2Log.i(TAG, "video decoder $decoderName")
        }

        override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
            Cb2Log.i(TAG, "dropped $droppedFrames frames in $elapsedMs ms")
        }
    }

    // ---- The end of a title, and the next episode ----

    /** Looks up the episode after this one (once, near the end), with the service's own "up next". */
    private fun lookUpNext() {
        if (nextLookedUp) return
        nextLookedUp = true
        if (title.showId == null) return
        val current = title
        background.execute {
            val found = runCatching { source.next(current) }.onFailure { Cb2Log.w(TAG, "next episode lookup failed: $it") }.getOrNull()
            handler.post { if (current.id == title.id) next = found }
        }
    }

    private fun ended() {
        source.ended(title)
        PlayerResume.save(this, source.service, title.id, Long.MAX_VALUE, Long.MAX_VALUE, null)
        // Watched to the end: the service hears the end (its own player reports the last place too).
        player?.duration?.takeIf { started && it != C.TIME_UNSET && it > 0 }?.let { source.progress?.report(title.id, it / 1000, force = true, PlayState.STOPPED) }
        if (inPip) return close(NativePlayer.Ending.Done)
        val upNext = next
        if (upNext == null) {
            if (title.showId != null && !nextLookedUp) {
                // Looked up now (it usually is already), then decided again.
                lookUpNext()
                handler.postDelayed({ if (next != null) ended() else close(NativePlayer.Ending.Done) }, 2500)
                return
            }
            return close(NativePlayer.Ending.Done)
        }
        showNextCard(upNext)
    }

    private var countdown = 0
    private val countdownTick = object : Runnable {
        override fun run() {
            val card = nextCard ?: return
            countdown--
            if (countdown <= 0) return playNext()
            card.findViewWithTag<TextView>(COUNTDOWN)?.text = "Starts in $countdown"
            handler.postDelayed(this, 1000)
        }
    }

    private fun showNextCard(upNext: PlayerTitle) {
        hideOverlay()
        countdown = NEXT_SECONDS
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Look.rounded(Look.CARD, Look.dpf(context, 16f))
            setPadding(dp(24), dp(20), dp(24), dp(20))
            addView(Look.text(context, "Up next", 15f, Look.DIM))
            addView(Look.text(context, upNext.detail ?: upNext.heading, 22f, bold = true).apply { maxLines = 2 })
            addView(Look.text(context, "Starts in $countdown", 16f, Look.DIM).apply { tag = COUNTDOWN }, margins(top = 4))
            // Room for the focused button to grow (Look.button scales it up 4 %).
            clipChildren = false
            clipToPadding = false
            val buttons = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
                setPadding(dp(4), dp(4), dp(4), dp(4))
            }
            val play = Look.button(context, "Play now", true) { playNext() }
            buttons.addView(play)
            buttons.addView(Look.button(context, source.words.back, false) { close(NativePlayer.Ending.Done) }, margins(start = 16))
            addView(buttons, margins(top = 16))
            play.post { play.requestFocus() }
        }
        nextCard = card
        root.addView(card, root.childCount - 1, FrameLayout.LayoutParams(dp(460), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END)
            .apply { marginEnd = dp(Look.SAFE_SIDE); bottomMargin = dp(40) })
        handler.postDelayed(countdownTick, 1000)
    }

    private fun closeNextCard() {
        handler.removeCallbacks(countdownTick)
        nextCard?.let { root.removeView(it) }
        nextCard = null
    }

    private fun playNext() {
        val upNext = next ?: return
        Redact.title(source.service, upNext)
        closeNextCard()
        Cb2Log.i(TAG, "next episode ${upNext.id}")
        player?.release()
        player = null
        title = upNext
        pageStart = null
        load(PlayerResume.startPosition(null, PlayerResume.saved(this, source.service, upNext.id)))
    }

    // ---- When it can't play ----

    /** Says the title can't play here, and why ([message]); Close (or Back) goes back to the page. */
    private fun showError(message: String) {
        hideStatus()
        hideOverlay()
        errorCard?.let { root.removeView(it) }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Look.rounded(Look.CARD, Look.dpf(context, 16f))
            setPadding(dp(28), dp(24), dp(28), dp(24))
            addView(Look.text(context, heading.text.ifEmpty { source.serviceName }, 22f, bold = true).apply { maxLines = 2 })
            addView(Look.text(context, message, 17f, Look.DIM), margins(top = 10))
            clipChildren = false
            clipToPadding = false
            val ok = Look.button(context, "Close", true) { close(NativePlayer.Ending.Done) }
            addView(ok, margins(top = 18))
            ok.post { ok.requestFocus() }
        }
        errorCard = card
        root.addView(card, root.childCount - 1, FrameLayout.LayoutParams(dp(520), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    }

    /** The licence refused the output: no HDCP to the TV (the DRM's "Required output protections are not active"). */
    private fun outputProtection(error: PlaybackException): Boolean {
        if (error.errorCode == PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION) return true
        return generateSequence<Throwable>(error) { it.cause }.take(5)
            .any { it.message?.contains("output protection", ignoreCase = true) == true }
    }

    /** The licence came without the key for the version being played (Paramount+ lists 4K it doesn't always license). */
    private fun missingKey(error: PlaybackException): Boolean =
        NativePlayer.missingKey(generateSequence<Throwable>(error) { it.cause }.take(5).map { it.message }.toList())

    /**
     * Goes on from the same place with the versions below the one playing now, for the rest of the
     * title. False if there is none (then it ends as any other error).
     */
    private fun playLower(p: ExoPlayer): Boolean {
        val failed = videoHeight
        val lower = NativePlayer.nextLower(playableHeights, failed) ?: return false
        videoHeight = lower
        Cb2Log.w(TAG, "no licence key for ${failed}p; playing on at up to ${lower}p from ${p.currentPosition / 1000} s")
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setMaxVideoSize(Int.MAX_VALUE, lower).build()
        p.prepare()
        return true
    }

    /** The one note when HD can't play for lack of HDCP, and the page's own player takes over. */
    private fun noHdcpNote() = "HD needs the TV's copy protection (HDCP); playing in ${source.serviceName}'s own player."

    // ---- Closing ----

    /** Closes the player; the page hears how it ended as it shows again (see [NativePlayer]). */
    private fun close(ending: NativePlayer.Ending, showPage: Boolean = true) {
        if (closing) return
        closing = true
        logFrames()
        savePosition()
        source.progress?.close()
        // Remembered: a hand-back to the page counts towards pausing the player for the service, a
        // title that played starts afresh (see PlayerFailures).
        if (ending is NativePlayer.Ending.Page && source.pageCanPlay && !noHdcp) PlayerFailures.failed(this, source.service)
        else if (started) PlayerFailures.succeeded(this, source.service)
        handover?.let { NativePlayer.end(it, ending) }
        // Closed: nothing is left to bring back, and nothing out of sight for a service to close.
        forgetCallbacks()
        media.release()
        player?.release()
        player = null
        // The player is a task of its own (see NativePlayer.begin): back to the service's page
        // explicitly, rather than whatever was behind it (after picture-in-picture, the home screen).
        if (showPage) startActivity(Intent(this, source.page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    /** Takes this player's callbacks out of [NativePlayer] (never a newer player's). */
    private fun forgetCallbacks() {
        if (NativePlayer.closeOpen === closeMe) NativePlayer.closeOpen = null
        if (NativePlayer.bringBack === bringMeBack) NativePlayer.bringBack = null
    }

    /** The video decoder's counts so far (the evidence of smooth playback in the logs). */
    private fun logFrames() {
        val counters = player?.videoDecoderCounters ?: return
        counters.ensureUpdated()
        Cb2Log.i(TAG, "frames: ${counters.renderedOutputBufferCount} shown, ${counters.droppedBufferCount} dropped, $videoLine")
    }

    private fun savePosition() {
        val p = player ?: return
        if (!started || p.playbackState == Player.STATE_ENDED) return
        val duration = p.duration.takeIf { it != C.TIME_UNSET } ?: 0
        PlayerResume.save(this, source.service, title.id, p.currentPosition, duration, pageStart)
        // The service's own "Continue watching" too: every so often while playing, at once on a
        // pause, a stop or Back (this is only reached after the title's first picture).
        // Loading on the way is still playing (not a pause to the service).
        val state = when {
            closing -> PlayState.STOPPED
            stopped || !p.playWhenReady -> PlayState.PAUSED
            else -> PlayState.PLAYING
        }
        source.progress?.report(title.id, p.currentPosition / 1000, force = closing || stopped || !p.isPlaying, state)
    }

    override fun onResume() {
        super.onResume()
        userLeft = false
        // Back full screen from a window only [pipCheck] knew of, should Android not say so.
        if (pipRecovered && !isInPictureInPictureMode) pipModeChanged(false)
        if (!inPip) NativePlayer.bringBack = null
        if (touch && ::playerView.isInitialized) fullScreen()
        // One CB² video at a time: a service's page in picture-in-picture closes for the player.
        if (handover != null && !closing) ServicePip.playerShown(source.service)
    }

    override fun onStart() {
        super.onStart()
        stopped = false
    }

    /**
     * Out of sight. Home while a title plays goes into picture-in-picture first (see
     * [onUserLeaveHint]), so this is: the small window closed (the player closes, as before), the
     * screen turned off, or the player left without picture-in-picture (Android's picture-in-picture
     * turned off for the app, or not paused into it). With background play ([NativePlayerSession.background])
     * the last two play on as sound, with the media notification; without it they pause.
     *
     * TVs: Home or another app without picture-in-picture (the setting "Picture-in-picture when you
     * press Home" off, or the title paused) closes the player like the small window's close: a CB²
     * video's media session is only there while the video can be seen (the launcher's contract), and
     * the place is kept ([PlayerResume]) for the title's next start. A screensaver or the screen
     * turning off (no Home) pauses, as before.
     */
    override fun onStop() {
        super.onStop()
        stopped = true
        if (closing || handover == null) return
        val screenOff = !getSystemService(android.os.PowerManager::class.java).isInteractive
        if (inPip && !screenOff) {
            // The small window was closed (the user is elsewhere: the page stays where it is).
            close(NativePlayer.Ending.Done, showPage = false)
            return
        }
        if (!touch && !inPip && userLeft && !screenOff) {
            Cb2Log.i(TAG, "left without picture-in-picture: closing, its session ends")
            savePosition()
            close(NativePlayer.Ending.Done, showPage = false)
            return
        }
        // Opening the service again (or the notification) brings it back from here.
        if (!inPip) NativePlayer.bringBack = bringMeBack
        if (media.background && player?.playWhenReady == true) {
            Cb2Log.i(TAG, "plays on in the background" + if (screenOff) " (screen off)" else "")
        } else {
            player?.pause()
        }
        savePosition()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        background.shutdownNow()
        runCatching { unregisterReceiver(pipActions) }
        handover?.let { if (!closing) NativePlayer.end(it, NativePlayer.Ending.Done) }
        if (::media.isInitialized) media.release()
        forgetCallbacks()
        player?.release()
        player = null
        super.onDestroy()
    }

    // ---- Picture-in-picture ----

    private val pipSupported by lazy {
        Build.VERSION.SDK_INT >= 26 && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    private val pipActions = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val p = player ?: return
            if (p.isPlaying) p.pause() else p.play()
        }
    }

    /** Home (or a PiP key) while a title plays: on into a small window in the corner, where supported. */
    private fun enterPip(): Boolean {
        if (!pipSupported || !started || closing) return false
        closeSheet()
        val entered = runCatching { enterPictureInPictureMode(pipParams()) }
            .onFailure { Cb2Log.w(TAG, "picture-in-picture refused: $it") }.getOrDefault(false)
        if (entered && !touch) handler.postDelayed(pipCheck, PIP_CHECK_MS)
        return entered
    }

    /**
     * Android said yes to [enterPip] but may never call [onPictureInPictureModeChanged] (seen on
     * the Shield with a service's page, see ServiceActivity.pipCheck): the session would then offer
     * no Stop. Checked a moment later, and handled as the callback would be. TVs only.
     */
    private val pipCheck = Runnable {
        if (!closing && !inPip && isInPictureInPictureMode) {
            Cb2Log.i(TAG, "in picture-in-picture without Android saying so; handled as if it had")
            pipRecovered = true
            pipModeChanged(true)
        }
    }
    /** [pipCheck] found the window: Android may not say when it goes either (see [onResume]). */
    private var pipRecovered = false

    private fun pipParams(): PictureInPictureParams {
        val size = player?.videoSize
        val ratio = if (size != null && size.width > 0 && size.height > 0) {
            Rational(size.width, size.height).let { r ->
                // Android refuses ratios outside 1:2.39 to 2.39:1.
                if (r.toFloat() > 2.39f) Rational(239, 100) else if (r.toFloat() < 1 / 2.39f) Rational(100, 239) else r
            }
        } else {
            Rational(16, 9)
        }
        val playing = player?.isPlaying == true
        val action = RemoteAction(
            Icon.createWithResource(this, if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play),
            if (playing) "Pause" else "Play", if (playing) "Pause" else "Play",
            PendingIntent.getBroadcast(this, 0, Intent(PIP_ACTION).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        )
        return PictureInPictureParams.Builder().setAspectRatio(ratio).setActions(listOf(action)).build()
    }

    private fun updatePip() {
        if (inPip && pipSupported) runCatching { setPictureInPictureParams(pipParams()) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        userLeft = true
        // TVs: only with the service's "Picture-in-picture when you press Home" on (see ServicePip).
        // The remote's picture-in-picture key (KEYCODE_WINDOW) still opens the window either way.
        if (inPip) return
        // One log line on every Home: into picture-in-picture, or why not.
        val why = when {
            player?.isPlaying != true -> "nothing playing"
            !touch && !pipSettingOn() -> "turned off in Settings"
            !pipSupported -> "this device has no picture-in-picture"
            !started -> "the title hasn't started"
            closing -> "closing"
            else -> null
        }
        when {
            why != null -> Cb2Log.i(TAG, "left without picture-in-picture ($why)")
            enterPip() -> Cb2Log.i(TAG, "into picture-in-picture (asked as the user left)")
            else -> Cb2Log.i(TAG, "left without picture-in-picture (Android refused it)")
        }
    }

    private fun pipSettingOn(): Boolean {
        val mod = Mods.byId(ServicePip.MOD) ?: return true
        return !mod.appliesTo(source.service, tv = true) || Mods.isOn(this, source.service, true, mod)
    }

    /**
     * Back to full screen from picture-in-picture (the service was opened again): the small
     * window's task is brought to the front, which ends picture-in-picture. True if it could be.
     */
    private fun bringBack(): Boolean = runCatching {
        val tasks = getSystemService(android.app.ActivityManager::class.java).appTasks
        @Suppress("DEPRECATION") // RecentTaskInfo.id: taskId is API 29
        val task = tasks.firstOrNull { val info = it.taskInfo ?: return@firstOrNull false; (if (Build.VERSION.SDK_INT >= 29) info.taskId else info.id) == taskId }
            ?: return@runCatching false
        Cb2Log.i(TAG, "back to full screen")
        task.moveToFront()
        true
    }.getOrDefault(false)

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipModeChanged(isInPictureInPictureMode)
    }

    /** The player went into the small window or out of it (from Android's callback, or [pipCheck]). */
    private fun pipModeChanged(isInPictureInPictureMode: Boolean) {
        handler.removeCallbacks(pipCheck)
        if (isInPictureInPictureMode && inPip) return // the late callback after pipCheck
        inPip = isInPictureInPictureMode
        if (!inPip) pipRecovered = false
        if (::media.isInitialized) media.smallWindow(inPip)
        Cb2Log.i(TAG, (if (inPip) "into" else "out of") + " picture-in-picture, " +
            (if (player?.isPlaying == true) "playing" else "not playing (state ${player?.playbackState})"))
        if (inPip) {
            wasInPip = true
            hideOverlay()
            hints.visibility = View.GONE
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(pipActions, IntentFilter(PIP_ACTION), Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(pipActions, IntentFilter(PIP_ACTION))
            NativePlayer.bringBack = bringMeBack
        } else {
            NativePlayer.bringBack = null
            runCatching { unregisterReceiver(pipActions) }
            hints.visibility = View.VISIBLE
            showOverlay()
        }
    }

    // ---- Keys ----

    private fun replay(event: KeyEvent) {
        replaying = true
        try {
            dispatchKeyEvent(event)
        } finally {
            replaying = false
        }
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (hints.onMotion(event)) return true
        return gamepad.onMotion(event) || super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (closing || inPip) return super.dispatchKeyEvent(event)
        if (!replaying && hints.onKey(event)) return true
        gamepad.translate(event)?.let {
            replay(it)
            return true
        }
        val key = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN
        val press = down && event.repeatCount == 0
        // The subtitles and audio sheet, the next-episode card and the error card are ordinary focusable views.
        // Every media key is taken here, so none goes on to the media session and back (see MediaKeys).
        val media = MediaKeys.isMediaKey(key)
        if (sheet != null) {
            if (key == KeyEvent.KEYCODE_BACK || key == KeyEvent.KEYCODE_MENU) {
                if (press) closeSheet()
                return true
            }
            return media || super.dispatchKeyEvent(event)
        }
        if (nextCard != null || errorCard != null) {
            if (key == KeyEvent.KEYCODE_BACK || key == KeyEvent.KEYCODE_MEDIA_STOP) {
                if (press) close(NativePlayer.Ending.Done)
                return true
            }
            if (key == KeyEvent.KEYCODE_MEDIA_NEXT && nextCard != null) {
                if (press) playNext()
                return true
            }
            return media || super.dispatchKeyEvent(event)
        }
        val direction = MediaKeys.seekDirection(key)
        when (key) {
            // Back hides the controls first (on a TV), then leaves; Stop leaves at once.
            KeyEvent.KEYCODE_BACK -> if (press) {
                if (!touch && overlay.visibility == View.VISIBLE) hideOverlay() else close(NativePlayer.Ending.Done)
            }
            KeyEvent.KEYCODE_MEDIA_STOP -> if (press) close(NativePlayer.Ending.Done)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> if (press) togglePlay()
            KeyEvent.KEYCODE_MEDIA_PLAY -> if (press) player?.play()
            KeyEvent.KEYCODE_MEDIA_PAUSE -> if (press) player?.pause()
            KeyEvent.KEYCODE_DPAD_LEFT -> scan(event, -1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> scan(event, 1)
            KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD, KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD -> scan(event, direction)
            KeyEvent.KEYCODE_DPAD_UP -> if (press) showOverlay()
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_CAPTIONS -> if (press) openSheet()
            KeyEvent.KEYCODE_MEDIA_NEXT -> if (press && next != null) playNext()
            KeyEvent.KEYCODE_WINDOW -> if (press) enterPip()
            else -> if (!media) return super.dispatchKeyEvent(event) // the other media keys (Previous, ...) do nothing here
        }
        return true
    }

    private fun togglePlay() {
        val p = player ?: return
        if (p.playbackState == Player.STATE_ENDED) return
        if (p.isPlaying) p.pause() else p.play()
        showOverlay()
    }

    /** Where a held left or right key (or a finger on the bar) has scanned to (ms), until let go; null when not scanning. */
    private var scanTarget: Long? = null
    private var scanStartedAt = 0L
    private var scanLastAt = 0L

    /**
     * Left and right: a press winds 10 s back or forward; held, the position runs on, faster the
     * longer it is held (1, then 3, then 8 minutes a second), and the video jumps there when the key
     * is let go.
     */
    private fun scan(event: KeyEvent, direction: Int) {
        val p = player ?: return
        if (!started) return
        val duration = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        val now = event.eventTime
        if (event.action == KeyEvent.ACTION_DOWN) {
            val target = scanTarget
            if (target == null || event.repeatCount == 0) {
                scanTarget = (target ?: p.currentPosition) + direction * STEP_MS
                scanStartedAt = now
            } else {
                val held = now - scanStartedAt
                val speed = when {
                    held < 2000 -> 60
                    held < 5000 -> 180
                    else -> 480
                }
                scanTarget = target + direction * speed * (now - scanLastAt)
            }
            scanLastAt = now
            scanTarget = scanTarget!!.coerceIn(0, duration - 1000)
            showOverlay()
            updateOverlay()
        } else {
            scanTarget?.let { p.seekTo(it) }
            scanTarget = null
            showOverlay()
            updateOverlay()
        }
    }

    /** A touch button's 10 s back or forward. */
    private fun step(direction: Int) {
        val p = player ?: return
        if (!started) return
        val duration = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        p.seekTo((p.currentPosition + direction * STEP_MS).coerceIn(0, duration - 1000))
        showOverlay()
    }

    /** A finger on the seek bar at [fraction] of its length; [done] when it is lifted (the video jumps there). */
    private fun scrub(fraction: Float, done: Boolean) {
        val p = player ?: return
        if (!started) return
        val duration = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        val target = (duration * fraction.coerceIn(0f, 1f)).toLong().coerceIn(0, duration - 1000)
        if (done) {
            p.seekTo(target)
            scanTarget = null
        } else {
            scanTarget = target
        }
        showOverlay()
        updateOverlay()
    }

    // ---- Subtitles and audio ----

    /** The choices are kept per service ("pluto-player": Pluto's since the player was Pluto's alone). */
    private fun prefs() = getSharedPreferences("${source.service}-player", MODE_PRIVATE)

    /** The subtitles and audio language last chosen, for every title. */
    private fun applyTrackChoices(p: ExoPlayer) {
        val prefs = prefs()
        val text = prefs.getString(TEXT, null)
        val audio = prefs.getString(AUDIO, null)
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().apply {
            if (text == null || text == OFF) setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            else setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguage(text)
            if (audio != null) setPreferredAudioLanguage(audio)
        }.build()
    }

    /**
     * The subtitle files offered, at most [MAX_SUBTITLES] (each is loaded as the title starts): the
     * language last chosen, the device's, English, then the rest in the service's order.
     */
    private fun subtitlesToOffer(all: List<PlayerSubtitle>): List<PlayerSubtitle> {
        val chosen = prefs().getString(TEXT, null)?.takeIf { it != OFF }?.substringBefore('-')
        val device = Locale.getDefault().language
        fun rank(s: PlayerSubtitle): Int = when (s.language.substringBefore('-').lowercase()) {
            chosen -> 0
            device -> 1
            "en" -> 2
            else -> 3
        }
        return all.withIndex().sortedWith(compareBy({ rank(it.value) }, { it.index })).map { it.value }.take(MAX_SUBTITLES)
    }

    /** One choice in the sheet: its label, whether it is on, and what choosing it does. */
    private class Option(val label: String, val on: Boolean, val choose: () -> Unit)

    private fun subtitleOptions(p: ExoPlayer): List<Option> {
        val disabled = C.TRACK_TYPE_TEXT in p.trackSelectionParameters.disabledTrackTypes
        val languages = tracks(p.currentTracks, C.TRACK_TYPE_TEXT)
        return listOf(Option("Off", disabled || languages.none { it.second }) { chooseText(p, null) }) +
            languages.map { (format, selected) ->
                Option(label(format), selected && !disabled) { chooseText(p, format.language) }
            }
    }

    private fun audioOptions(p: ExoPlayer): List<Option> =
        tracks(p.currentTracks, C.TRACK_TYPE_AUDIO).map { (format, selected) ->
            Option(label(format), selected) { chooseAudio(p, format.language) }
        }

    /** A type's tracks, one per language (the period's own groups; Pluto's titles are many periods). */
    private fun tracks(tracks: Tracks, type: Int): List<Pair<Format, Boolean>> {
        val found = linkedMapOf<String, Pair<Format, Boolean>>()
        for (group in tracks.groups) {
            if (group.type != type) continue
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val format = group.getTrackFormat(i)
                val key = (format.language ?: "und") + "|" + (format.roleFlags and C.ROLE_FLAG_DESCRIBES_VIDEO)
                val selected = group.isTrackSelected(i)
                val known = found[key]
                if (known == null || (!known.second && selected)) found[key] = format to selected
            }
        }
        return found.values.toList()
    }

    private fun label(format: Format): String {
        val language = format.language?.takeIf { it != "und" }?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.getDefault()) }
            ?.replaceFirstChar { it.titlecase(Locale.getDefault()) }
        val name = language ?: format.label ?: "Unknown"
        return if (format.roleFlags and C.ROLE_FLAG_DESCRIBES_VIDEO != 0) "$name (audio description)" else name
    }

    private fun chooseText(p: ExoPlayer, language: String?) {
        prefs().edit().putString(TEXT, language ?: OFF).apply()
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().apply {
            if (language == null) setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            else setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguage(language)
        }.build()
    }

    private fun chooseAudio(p: ExoPlayer, language: String?) {
        prefs().edit().putString(AUDIO, language).apply()
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setPreferredAudioLanguage(language).build()
    }

    /** The subtitles and audio sheet, on the right; Back or Menu (or a tap beside it) closes it. */
    private fun openSheet() {
        val p = player ?: return
        if (!started) return
        hideOverlay()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), dp(Look.SAFE_TOP + 8), dp(Look.SAFE_SIDE), dp(Look.SAFE_TOP))
            addView(Look.text(context, "Subtitles & audio", 24f, bold = true), margins(bottom = 16))
        }
        var first: View? = null
        fun section(name: String, options: List<Option>) {
            if (options.isEmpty()) return
            panel.addView(Look.text(this, name, 15f, Look.DIM), margins(top = 12, bottom = 6))
            for (option in options) {
                val row = optionRow(option)
                panel.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { bottomMargin = dp(6) })
                if (first == null || option.on && name == "Subtitles") first = row
            }
        }
        section("Subtitles", subtitleOptions(p))
        section("Audio", audioOptions(p).takeIf { it.size > 1 } ?: emptyList())
        if (audioOptions(p).size <= 1) {
            panel.addView(Look.text(this, "Audio: ${audioOptions(p).firstOrNull()?.label ?: "one track"}", 15f, Look.DIM), margins(top = 12))
        }
        if (!touch) panel.addView(ButtonHints.KeyHint(this, "[OK|A] choose   [BACK|B] close", 15f, Look.DIM), margins(top = 20))
        val scroll = android.widget.ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Look.SHEET)
            addView(panel)
        }
        sheet = scroll
        root.addView(scroll, root.childCount - 1, FrameLayout.LayoutParams(dp(380), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END))
        scroll.translationX = dp(380).toFloat()
        scroll.animate().translationX(0f).setDuration(200).start()
        if (!touch) first?.post { first?.requestFocus() }
    }

    private fun optionRow(option: Option): View = TextView(this).apply {
        text = (if (option.on) "✓  " else "    ") + option.label
        setTextColor(if (option.on) Look.TEXT else Look.DIM)
        textSize = 20f
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dp(52)
        setPadding(dp(16), 0, dp(16), 0)
        isFocusable = true
        isClickable = true
        val idle = Look.rounded(Look.SHEET_OPTION, Look.dpf(context, 10f), dp(3), Color.TRANSPARENT)
        val lit = Look.rounded(Look.SHEET_OPTION, Look.dpf(context, 10f), dp(3), Color.WHITE)
        background = idle
        setOnFocusChangeListener { v, on ->
            v.background = if (on) lit else idle
            (v as TextView).setTextColor(if (on || option.on) Look.TEXT else Look.DIM)
        }
        setOnClickListener {
            option.choose()
            closeSheet()
        }
    }

    private fun closeSheet() {
        val view = sheet ?: return
        sheet = null
        root.removeView(view)
        showOverlay()
    }

    // ---- Overlay ----

    private lateinit var root: FrameLayout

    @SuppressLint("ClickableViewAccessibility")
    private fun buildViews() {
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        playerView = PlayerView(this).apply {
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShutterBackgroundColor(Color.BLACK)
            setKeepContentOnPlayerReset(false)
            subtitleView?.apply {
                setUserDefaultStyle()
                setUserDefaultTextSize()
            }
            isFocusable = false
        }
        root.addView(playerView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        status = Look.text(this, "", 22f).apply { gravity = Gravity.CENTER }
        spinner = ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            visibility = View.GONE
        }
        root.addView(spinner, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
        root.addView(status, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            .apply { topMargin = dp(90) })

        pausedBadge = Look.text(this, "❚❚  Paused", 22f, bold = true).apply {
            background = Look.rounded(Color.argb(0xB8, 0x10, 0x11, 0x14), Look.dpf(context, 28f))
            setPadding(dp(28), dp(12), dp(28), dp(12))
            visibility = View.GONE
        }
        // Touch screens show the big play button in the middle instead.
        if (!touch) root.addView(pausedBadge, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        heading = Look.text(this, "", 28f, bold = true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        quality = Look.text(this, "", 16f, Look.TEXT, bold = true).apply {
            background = Look.rounded(Look.KEY, Look.dpf(context, 6f))
            setPadding(dp(10), dp(3), dp(10), dp(3))
            visibility = View.GONE
        }
        detail = Look.text(this, "", 18f, Look.DIM)
        elapsed = Look.text(this, "0:00", 16f)
        remaining = Look.text(this, "", 16f, Look.DIM)
        bar = SeekBarView(this)
        keysLine = ButtonHints.KeyHint(this, "", 15f, Look.DIM)
        val side = if (touch) 24 else Look.SAFE_SIDE
        overlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                intArrayOf(Color.argb(0xF0, 0x10, 0x11, 0x14), Color.argb(0xC0, 0x10, 0x11, 0x14), Color.TRANSPARENT))
            setPadding(dp(side), dp(if (touch) 48 else 80), dp(side), dp(if (touch) 16 else Look.SAFE_TOP + 4))
            val top = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(heading, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(quality)
            }
            addView(top)
            addView(detail, margins(top = 2))
            val progress = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(elapsed, LinearLayout.LayoutParams(dp(84), ViewGroup.LayoutParams.WRAP_CONTENT))
                // A finger needs a taller bar to land on.
                addView(bar, LinearLayout.LayoutParams(0, dp(if (touch) 40 else 20), 1f))
                addView(remaining, LinearLayout.LayoutParams(dp(84), ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(12) })
            }
            addView(progress, margins(top = if (touch) 8 else 16))
            if (!touch) addView(keysLine, margins(top = 14))
            visibility = View.GONE
        }
        root.addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        if (touch) buildTouchControls()

        hints = ButtonHints(this) { dispatchKeyEvent(it) }.apply {
            mods = { startActivity(ModsActivity.intent(this@NativePlayerActivity, source.service)) }
            controllerSettings = { startActivity(ControllerSettings.intent(this@NativePlayerActivity)) }
            // The title is still loading: no prompt over the spinner; the first frame starts the
            // playback quiet again (see ButtonHints.playbackStarted).
            playbackStarted()
            setScreen(controllerScreen())
        }
        root.addView(hints, ButtonHints.overlayParams())
        setContentView(root)
    }

    /**
     * Touch screens: a tap shows or hides the controls; along the top, close (left) and subtitles and
     * audio (right); in the middle, 10 s back, play/pause and 10 s forward; the seek bar can be dragged.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun buildTouchControls() {
        root.setOnClickListener {
            when {
                sheet != null -> closeSheet()
                overlay.visibility == View.VISIBLE -> hideOverlay()
                else -> showOverlay()
            }
        }
        fun round(label: String, size: Float, diameter: Int, onClick: () -> Unit) = Look.text(this, label, size, bold = true).apply {
            gravity = Gravity.CENTER
            background = Look.rounded(Color.argb(0x99, 0x10, 0x11, 0x14), Look.dpf(context, diameter / 2f))
            setOnClickListener { onClick(); scheduleHide() }
            layoutParams = LinearLayout.LayoutParams(dp(diameter), dp(diameter))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(0xC0, 0x10, 0x11, 0x14), Color.TRANSPARENT))
            setPadding(dp(16), dp(12), dp(16), dp(32))
            addView(round("✕", 22f, 48) { close(NativePlayer.Ending.Done) }.apply { contentDescription = "Close" })
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(Look.text(context, "Subtitles & audio", 16f, bold = true).apply {
                gravity = Gravity.CENTER
                background = Look.rounded(Color.argb(0x99, 0x10, 0x11, 0x14), Look.dpf(context, 24f))
                setPadding(dp(18), 0, dp(18), 0)
                minHeight = dp(48)
                setOnClickListener { openSheet() }
            })
            visibility = View.GONE
        }
        topBar = top
        root.addView(top, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        val play = round("❚❚", 30f, 76) { togglePlay() }.apply { contentDescription = "Play or pause" }
        playButton = play
        val middle = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(round("↺10", 17f, 60) { step(-1) }.apply { contentDescription = "10 seconds back" })
            addView(play, LinearLayout.LayoutParams(dp(76), dp(76)).apply { marginStart = dp(40); marginEnd = dp(40) })
            addView(round("10↻", 17f, 60) { step(1) }.apply { contentDescription = "10 seconds forward" })
            visibility = View.GONE
        }
        centre = middle
        root.addView(middle, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        bar.onScrub = { fraction, done -> scrub(fraction, done) }
    }

    private fun controllerScreen() =
        ButtonHints.nativePlayerScreen(player?.isPlaying != false, "${source.serviceName} · ${source.words.playerName}", source.words.back)

    /** The quality badge: "HD 1080p" and the like. */
    private fun qualityLabel(height: Int) = when {
        height >= 2000 -> "4K"
        height >= 1400 -> "QHD 1440p"
        height >= 1000 -> "HD 1080p"
        height >= 700 -> "HD 720p"
        else -> "${height}p"
    }

    private fun showTitle() {
        heading.text = title.heading.ifEmpty { source.serviceName }
        val line = title.detail
        detail.text = line ?: ""
        detail.visibility = if (line == null) View.GONE else View.VISIBLE
        quality.visibility = View.GONE
        quality.text = ""
    }

    private fun showStatus(text: String) {
        status.text = text
        status.visibility = View.VISIBLE
        spinner.visibility = View.VISIBLE
    }

    private fun hideStatus() {
        status.visibility = View.GONE
        spinner.visibility = View.GONE
    }

    private val hide = Runnable { hideOverlay() }

    private fun showOverlay() {
        if (inPip || !started || sheet != null || nextCard != null || errorCard != null) return
        overlay.visibility = View.VISIBLE
        topBar?.visibility = View.VISIBLE
        centre?.visibility = View.VISIBLE
        // Subtitles move up above the overlay while it shows.
        overlay.post {
            // Their usual place is 8 % up from the bottom; now just above the title.
            val lift = overlay.height - overlay.paddingTop - playerView.height * 0.08f
            playerView.subtitleView?.animate()?.translationY(-lift.coerceAtLeast(0f))?.setDuration(150)?.start()
        }
        updateOverlay()
        scheduleHide()
    }

    private fun scheduleHide() {
        handler.removeCallbacks(hide)
        if (player?.isPlaying == true) handler.postDelayed(hide, HIDE_MS)
    }

    private fun hideOverlay() {
        handler.removeCallbacks(hide)
        overlay.visibility = View.GONE
        topBar?.visibility = View.GONE
        centre?.visibility = View.GONE
        playerView.subtitleView?.animate()?.translationY(0f)?.setDuration(150)?.start()
    }

    private fun updateOverlay() {
        val p = player ?: return
        val playing = p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING)
        pausedBadge.visibility = if (started && !playing && p.playbackState != Player.STATE_ENDED && !inPip && nextCard == null) View.VISIBLE else View.GONE
        playButton?.text = if (playing) "❚❚" else "▶"
        if (overlay.visibility != View.VISIBLE) return
        val duration = p.duration.takeIf { it != C.TIME_UNSET } ?: 0
        val target = scanTarget
        val position = target ?: p.currentPosition
        elapsed.text = time(position)
        elapsed.setTextColor(if (target != null) Look.PRIMARY_LIGHT else Look.TEXT)
        remaining.text = if (duration > 0) "-" + time(duration - position) else ""
        bar.set(position, p.bufferedPosition, duration, target != null)
        if (!touch) keysLine.template = keysTemplate(playing)
        if (quality.text.isNotEmpty()) quality.visibility = View.VISIBLE
    }

    /**
     * The overlay's keys line: the remote's keys, or the controller's buttons while a controller was
     * the last input (see ButtonHints.keys). Start's tap and A also play and pause, the D-pad also winds.
     */
    private fun keysTemplate(playing: Boolean) =
        "[OK|X] ${if (playing) "Pause" else "Play"}     [◀ ▶|L1 R1] Back / forward (hold to scan)     [▼|Y] Subtitles & audio     [BACK|B] Hide / close"

    /** Once a second: the overlay's times, saving the place now and then, and the next episode near the end. */
    private val tick = object : Runnable {
        private var count = 0
        override fun run() {
            updateOverlay()
            val p = player
            if (p != null && started && p.isPlaying) {
                if (++count % 10 == 0) savePosition()
                if (count % 60 == 0) logFrames()
                val duration = p.duration
                if (duration != C.TIME_UNSET && duration - p.currentPosition < NEXT_LOOKUP_MS) lookUpNext()
            }
            handler.postDelayed(this, 1000)
        }
    }

    private fun time(ms: Long): String {
        val s = (ms.coerceAtLeast(0) / 1000).toInt()
        return if (s >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
        else String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
    }

    private fun dp(value: Int) = Look.dp(this, value)

    private fun margins(start: Int = 0, top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(start)
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        }

    /**
     * The progress bar: played, buffered, the rest, and the position as a dot (blue while scanning).
     * With [onScrub] set (touch screens) it can be dragged: the video jumps where it is let go.
     */
    private class SeekBarView(context: Context) : View(context) {
        private var position = 0L
        private var buffered = 0L
        private var duration = 0L
        private var scanning = false
        var onScrub: ((fraction: Float, done: Boolean) -> Unit)? = null
        private val track = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(0x55, 0xFF, 0xFF, 0xFF) }
        private val loaded = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(0x88, 0xFF, 0xFF, 0xFF) }
        private val played = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Look.PRIMARY }
        private val dot = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        fun set(position: Long, buffered: Long, duration: Long, scanning: Boolean) {
            this.position = position
            this.buffered = buffered
            this.duration = duration
            this.scanning = scanning
            invalidate()
        }

        private val radius get() = (if (scanning) 11 else 8) * resources.displayMetrics.density

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val scrub = onScrub ?: return super.onTouchEvent(event)
            val r = 8 * resources.displayMetrics.density
            val fraction = ((event.x - r) / (width - 2 * r)).coerceIn(0f, 1f)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    scrub(fraction, false)
                }
                MotionEvent.ACTION_MOVE -> scrub(fraction, false)
                MotionEvent.ACTION_UP -> scrub(fraction, true)
                MotionEvent.ACTION_CANCEL -> scrub(position.toFloat() / duration.coerceAtLeast(1), true)
            }
            return true
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            val density = resources.displayMetrics.density
            val h = 6 * density
            val r = radius
            val left = r
            val right = width - r
            val y = height / 2f
            fun x(ms: Long) = if (duration <= 0) left else left + (right - left) * (ms.coerceIn(0, duration).toFloat() / duration)
            canvas.drawRoundRect(left, y - h / 2, right, y + h / 2, h / 2, h / 2, track)
            canvas.drawRoundRect(left, y - h / 2, x(buffered), y + h / 2, h / 2, h / 2, loaded)
            canvas.drawRoundRect(left, y - h / 2, x(position), y + h / 2, h / 2, h / 2, played)
            dot.color = if (scanning) Look.PRIMARY_LIGHT else Color.WHITE
            canvas.drawCircle(x(position), y, r, dot)
        }
    }

    /**
     * Hands every request through, but serves the manifest rewritten by [rewrite] (the ad breaks
     * removed) when it has one, and tells [read] the manifest as served.
     */
    private class ManifestRewriting(
        private val upstream: DataSource, manifest: String, private val rewrite: ((ByteArray) -> ByteArray?)?,
        private val read: (ByteArray) -> Unit, private val acted: () -> Unit,
    ) : DataSource {
        private val manifestPath = Uri.parse(manifest).path
        private var buffered: ByteArrayDataSource? = null
        private var uri: Uri? = null

        override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

        override fun open(dataSpec: DataSpec): Long {
            uri = dataSpec.uri
            if (dataSpec.uri.path != manifestPath) return upstream.open(dataSpec)
            upstream.open(dataSpec)
            val body = try { readAll(upstream) } finally { upstream.close() }
            val rewritten = rewrite?.let { runCatching { it(body) }.onFailure { Cb2Log.w(TAG, "manifest left unchanged: $it") }.getOrNull() }
            if (rewritten != null) acted()
            runCatching { read(rewritten ?: body) }.onFailure { Cb2Log.w(TAG, "manifest not read: $it") }
            val source = ByteArrayDataSource(rewritten ?: body)
            buffered = source
            return source.open(DataSpec(dataSpec.uri))
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            buffered?.read(buffer, offset, length) ?: upstream.read(buffer, offset, length)

        override fun getUri(): Uri? = uri
        override fun getResponseHeaders(): Map<String, List<String>> = if (buffered != null) emptyMap() else upstream.responseHeaders

        override fun close() {
            val b = buffered
            buffered = null
            if (b != null) b.close() else upstream.close()
        }

        private fun readAll(source: DataSource): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(65536)
            while (true) {
                val n = source.read(chunk, 0, chunk.size)
                if (n == C.RESULT_END_OF_INPUT) break
                out.write(chunk, 0, n)
            }
            return out.toByteArray()
        }
    }

    private fun keyStatus(code: Int) = when (code) {
        0 -> "usable"
        1 -> "expired"
        2 -> "output not allowed"
        3 -> "pending"
        4 -> "internal error"
        5 -> "usable in future"
        else -> "status $code"
    }

    private companion object {
        const val TAG = "CB2player"
        const val INITIAL_BITRATE = 10_000_000L
        const val STEP_MS = 10_000L
        const val HIDE_MS = 4000L
        const val NEXT_SECONDS = 10
        /** Subtitle files offered for a title whose subtitles are files of their own (see subtitlesToOffer). */
        const val MAX_SUBTITLES = 6
        /** How often a title plays on after its output protection dropped, and how soon. */
        const val MAX_OUTPUT_RECOVERIES = 5
        const val OUTPUT_RECOVERY_MS = 1000L
        const val NEXT_LOOKUP_MS = 120_000L
        const val COUNTDOWN = "countdown"
        const val TEXT = "text"
        const val AUDIO = "audio"
        const val OFF = "off"
        /** How long after Android said yes to picture-in-picture [pipCheck] looks. */
        const val PIP_CHECK_MS = 1000L
        const val PIP_ACTION = "com.commercialbreakbreak.app.PLAYER_PLAY_PAUSE"
    }
}

/**
 * A licence asked for by the source itself ([PlayerStream.licenseRequest]: Prime Video's JSON request);
 * provisioning, should the device need it, goes to Google's server as usual ([provisioning]).
 */
private class OwnLicenseRequest(
    private val url: String,
    private val request: (ByteArray) -> ByteArray,
    private val provisioning: HttpMediaDrmCallback,
) : MediaDrmCallback {
    override fun executeProvisionRequest(uuid: java.util.UUID, request: androidx.media3.exoplayer.drm.ExoMediaDrm.ProvisionRequest) =
        provisioning.executeProvisionRequest(uuid, request)

    override fun executeKeyRequest(uuid: java.util.UUID, request: androidx.media3.exoplayer.drm.ExoMediaDrm.KeyRequest): MediaDrmCallback.Response =
        try {
            MediaDrmCallback.Response(this.request(request.data))
        } catch (e: Exception) {
            throw androidx.media3.exoplayer.drm.MediaDrmCallbackException(
                androidx.media3.datasource.DataSpec(android.net.Uri.parse(url)), android.net.Uri.parse(url), emptyMap(), 0, e,
            )
        }
}
