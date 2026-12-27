package com.commercialbreakbreak.app

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The media session of the app's own player ([NativePlayerActivity]): what the system's media
 * controls, the lock screen, headsets, Bluetooth devices and a TV remote's media keys talk to.
 *
 * It shows the episode's or film's own title, the series (or the service's name for a film) as its
 * artist, and the title's picture ([PlayerSource.artwork]; see [metadata]), with 10 s back,
 * play/pause, 10 s forward, a seek bar and close. Previous and next are left out: the player plays
 * one title at a time, and its next episode comes with its own card at the end.
 *
 * On a phone with the service's "Play in the background" on ([background]), the session goes to
 * [NativePlaybackService], which shows the media notification and keeps the app running while the
 * player is out of sight: the screen off, or the player left without picture-in-picture (see
 * [NativePlayerActivity.onStop]). Elsewhere (TVs, or the setting off) there is the session alone,
 * with no notification, and leaving the player pauses it as before.
 *
 * Stop is offered only while the player is in its picture-in-picture window ([smallWindow]), where
 * it closes the player as the window's own Close does (contract 3, the launcher's Close). Elsewhere
 * the session doesn't offer it and a Stop does nothing: a bare stop would leave a frozen player.
 * TVs only: on a phone the session has the player as it is (see [sessionPlayer]).
 *
 * It also waits for the sleep timer ([SleepTimer]), as each service's screen does: the player is in
 * a task of its own, and the service's screen may be gone meanwhile.
 */
@OptIn(UnstableApi::class)
class NativePlayerSession(
    private val activity: Activity,
    private val source: PlayerSource,
    /** Closes the player: the notification's close, or the sleep timer's "Close the app". */
    private val close: () -> Unit,
) {
    private val tv = Device.isTv(activity)

    /** Plays on with the player out of sight, with the media notification (phones, the setting on). */
    val background = !tv && Mods.state(activity, source.service, false).on(BACKGROUND_PLAY)

    private var session: MediaSession? = null
    private var released = false
    private val handler = Handler(Looper.getMainLooper())

    /** The session's Stop: only in the small window. */
    private val windowStop = WindowStop {
        Cb2Log.i(TAG, "its small window closed, Stop from the media session")
        close()
    }
    /** The session's view of the current player (see [WindowPlayer]). */
    private var shownPlayer: WindowPlayer? = null

    /** The player went into its small window, or out of it: Stop is offered, or isn't. */
    fun smallWindow(small: Boolean) {
        windowStop.small = small
        shownPlayer?.commandsChanged()
    }

    /** When the sleep timer this player waits for goes off. */
    private var sleepAt = 0L
    /** The timer this player has acted on. */
    private var sleptAt = 0L
    private val sleep = Runnable { sleepNow() }
    // Kept in a field: SharedPreferences holds its listeners weakly.
    private val sleepTimerChanged = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> watchSleepTimer() }

    init {
        SleepTimer.prefs(activity).registerOnSharedPreferenceChangeListener(sleepTimerChanged)
        watchSleepTimer()
    }

    /** [player] plays the current title (each title, and each way of starting one, has a new player). */
    fun attach(player: Player) {
        if (released) return
        // Asked once, as playback first starts with the app in front (see BackgroundPlay.askForNotifications).
        if (background) player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && !released) BackgroundPlay.askForNotifications(activity)
            }
        })
        val shown: Player = sessionPlayer(tv, player) { WindowPlayer(player).also { shownPlayer = it } }
        session?.let {
            it.player = shown
            return
        }
        val built = runCatching {
            MediaSession.Builder(activity.applicationContext, shown)
                .setId(SESSION_ID)
                .setSessionActivity(PendingIntent.getActivity(activity, 0, resumeIntent(activity),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                .setMediaButtonPreferences(BUTTONS)
                .setCallback(Callback())
                .build()
        }.onFailure { Cb2Log.w(TAG, "no media session: $it") }.getOrNull() ?: return
        session = built
        Cb2Log.i(TAG, "media session for ${source.service}" + if (background) ", with background play" else "")
        if (background) NativePlaybackService.start(activity, built)
    }

    /** The player is closing: the session, the notification and the service go. */
    fun release() {
        if (released) return
        released = true
        handler.removeCallbacks(sleep)
        SleepTimer.prefs(activity).unregisterOnSharedPreferenceChangeListener(sleepTimerChanged)
        val s = session ?: return
        session = null
        shownPlayer = null
        NativePlaybackService.stop(s)
        s.release()
    }

    /**
     * The player as the session sees it: Stop is among its commands only in the small window, and
     * closes the player there instead of stopping it. Every Stop comes through here: a controller's
     * transportControls.stop() and a Stop key handed to the session alike.
     */
    private inner class WindowPlayer(player: Player) : ForwardingPlayer(player) {
        private val listeners = CopyOnWriteArrayList<Player.Listener>()

        override fun addListener(listener: Player.Listener) {
            super.addListener(listener)
            listeners.add(listener)
        }

        override fun removeListener(listener: Player.Listener) {
            super.removeListener(listener)
            listeners.remove(listener)
        }

        override fun getAvailableCommands(): Player.Commands {
            val commands = super.getAvailableCommands()
            return if (windowStop.small) commands else commands.buildUpon().remove(Player.COMMAND_STOP).build()
        }

        override fun isCommandAvailable(command: Int): Boolean =
            (command != Player.COMMAND_STOP || windowStop.small) && super.isCommandAvailable(command)

        /** Posted: closing releases the session, which is in the middle of handing this Stop over. */
        override fun stop() {
            handler.post { if (!released) windowStop.stop() }
        }

        /** Tells the session to read the commands again. */
        fun commandsChanged() {
            val commands = availableCommands
            listeners.forEach { it.onAvailableCommandsChanged(commands) }
        }
    }

    private inner class Callback : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val trusted = controller.isTrusted
            val sessionCommands = (if (trusted) MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                else MediaSession.ConnectionResult.DEFAULT_UNTRUSTED_SESSION_COMMANDS)
                .buildUpon().add(BACK).add(FORWARD).add(CLOSE).build()
            // No previous or next: the buttons beside play/pause are 10 s back and forward instead.
            val playerCommands = (if (trusted) MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
                else MediaSession.ConnectionResult.DEFAULT_UNTRUSTED_PLAYER_COMMANDS)
                .buildUpon()
                .removeAll(Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(playerCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                BACK.customAction -> step(session.player, -1)
                FORWARD.customAction -> step(session.player, 1)
                CLOSE.customAction -> handler.post { close() }
                else -> return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    private fun step(player: Player, direction: Int) {
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        player.seekTo((player.currentPosition + direction * STEP_MS).coerceIn(0, duration - 1000))
    }

    // ---- The sleep timer ----

    private fun watchSleepTimer() {
        handler.removeCallbacks(sleep)
        if (released) return
        val end = SleepTimer.endAt(activity)
        if (end == null) {
            // Gone off just now in a service's screen, which marks it as fired before this player's
            // own wait is up: that change lands here, and the player has to act on it too.
            if (sleepAt != 0L && sleepAt <= System.currentTimeMillis() && SleepTimer.firedAt(activity) == sleepAt) sleepNow()
            return
        }
        sleepAt = end
        handler.postDelayed(sleep, end - System.currentTimeMillis())
    }

    /** As a service's screen does (ServiceActivity.sleepNow): pause, or close the player. */
    private fun sleepNow() {
        val end = sleepAt
        // Once per timer (marking it fired below comes back through watchSleepTimer).
        if (end == sleptAt) return
        // Cancelled or restarted meanwhile (an open service may have marked it as gone off already).
        if (SleepTimer.storedEnd(activity) != end && SleepTimer.firedAt(activity) != end) return
        sleptAt = end
        SleepTimer.fired(activity, end)
        val mod = Mods.byId(SleepTimer.ID) ?: return
        val action = Mods.choice(activity, source.service, mod, mod.choices.first { it.key == SleepTimer.ACTION })
        Cb2Log.i(TAG, "sleep timer: $action")
        if (action == SleepTimer.CLOSE) close() else session?.player?.pause()
    }

    /** What Stop does: closes the small window, and nothing while the player isn't in one. */
    class WindowStop(private val close: () -> Unit) {
        var small = false

        fun stop() {
            if (small) close()
        }
    }

    companion object {
        private const val TAG = "CB2player"
        const val BACKGROUND_PLAY = "phone.backgroundPlay"
        private const val SESSION_ID = "cb2-player"
        private const val STEP_MS = 10_000L
        /** Set on [resumeIntent]: a player created by it has nothing to play (see NativePlayerActivity.onCreate). */
        const val EXTRA_RESUME = "resume"

        /**
         * The media notification's tap: brings the open player's task (its own, see NativePlayer.begin)
         * to the front as it was, out of picture-in-picture too, without starting another player.
         */
        fun resumeIntent(context: android.content.Context): Intent = Intent(context, NativePlayerActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EXTRA_RESUME, true)

        private val BACK = SessionCommand("cb2.back10", Bundle.EMPTY)
        private val FORWARD = SessionCommand("cb2.forward10", Bundle.EMPTY)
        private val CLOSE = SessionCommand("cb2.close", Bundle.EMPTY)

        /**
         * 10 s back and forward beside play/pause (also on the lock screen: Android 13 and later put
         * the session's first custom actions where previous and next would be), and close.
         */
        private val BUTTONS = listOf(
            CommandButton.Builder(CommandButton.ICON_SKIP_BACK_10).setDisplayName("10 seconds back")
                .setSessionCommand(BACK).setSlots(CommandButton.SLOT_BACK).build(),
            CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_10).setDisplayName("10 seconds forward")
                .setSessionCommand(FORWARD).setSlots(CommandButton.SLOT_FORWARD).build(),
            CommandButton.Builder(CommandButton.ICON_UNDEFINED).setCustomIconResId(R.drawable.ic_media_close).setDisplayName("Close")
                .setSessionCommand(CLOSE).setSlots(CommandButton.SLOT_OVERFLOW).build(),
        )

        /**
         * What the session shows for [title] (see [SessionText]). Media3 hands the picture's address to the
         * platform session (ART_URI, ALBUM_ART_URI, DISPLAY_ICON_URI) and fetches the picture itself, off
         * the main thread and made small, for its bitmap (ALBUM_ART, DISPLAY_ICON): what a launcher's
         * "Now playing" card and the media notification show.
         */
        fun metadata(source: PlayerSource, title: PlayerTitle): MediaMetadata {
            val text = SessionText.of(source.serviceName, title, source.artwork(title))
            return MediaMetadata.Builder()
                .setTitle(text.title)
                .setArtist(text.artist)
                .setSubtitle(text.subtitle)
                .setAlbumTitle(source.serviceName)
                .setArtworkUri(text.artwork?.let { Uri.parse(it) })
                .setMediaType(if (title.series != null) MediaMetadata.MEDIA_TYPE_VIDEO else MediaMetadata.MEDIA_TYPE_MOVIE)
                .build()
        }
    }
}

/**
 * What the session is handed: on a TV the [guarded] player (Stop only in the small window, for the
 * launcher), on a phone the [plain] one, whose notification stops it when swiped away. Outside the
 * class so that it can be tested off a device.
 */
internal fun <T> sessionPlayer(tv: Boolean, plain: T, guarded: () -> T): T = if (tv) guarded() else plain
