package com.commercialbreakbreak.app

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Background play for the app's own player on phones (see [NativePlayerSession]): Media3's media
 * session service, which shows the player's media notification (also on the lock screen) and runs
 * in the foreground while it plays, so the title goes on as sound with the screen off or the player
 * out of sight. Paused, it leaves the foreground after Media3's 10 minutes; the notification then
 * stays until it is swiped away or the player closes.
 *
 * The session and its player stay the player activity's: this only holds the session while the
 * player is open, and stops when it closes ([stop]). It isn't exported, and offers no playback
 * resumption: a media button after the app has gone starts nothing.
 */
@OptIn(UnstableApi::class)
class NativePlaybackService : MediaSessionService() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CHANNEL)
                .setChannelName(R.string.player_notification_channel)
                .setNotificationId(NOTIFICATION)
                .build()
                .apply { setSmallIcon(R.drawable.ic_notification) },
        )
        // Started for a session (see start); one that closed before the service came up has gone.
        val session = current
        if (session == null) {
            stopSelf()
        } else {
            addSession(session)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = current

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "CB2player"
        private const val CHANNEL = "player"
        /** PlaybackService (the websites') has 1. */
        private const val NOTIFICATION = 2

        private var instance: NativePlaybackService? = null
        private var current: MediaSession? = null

        /** Shows [session] in the notification while it plays (the player is in front: Android lets it start). */
        fun start(context: Context, session: MediaSession) {
            current = session
            val running = instance
            if (running != null) {
                if (!running.isSessionAdded(session)) running.addSession(session)
                return
            }
            runCatching { context.startService(Intent(context, NativePlaybackService::class.java)) }
                .onFailure { Log.w(TAG, "no background play: $it") }
        }

        /** [session] was released (the player closed): its notification goes, and so does the service. */
        fun stop(session: MediaSession) {
            if (current !== session) return
            current = null
            val running = instance ?: return
            if (running.isSessionAdded(session)) running.removeSession(session)
            running.pauseAllPlayersAndStopSelf()
        }
    }
}
