package com.commercialbreakbreak.launcher

import android.service.notification.NotificationListenerService

/**
 * Does nothing itself: Android only lets an app see other apps' media sessions (Now playing) if it
 * has a notification listener the user has allowed ("Notification access"). This is that listener;
 * [NowPlaying] names it when asking for the sessions and when checking for the access.
 */
class NowPlayingListener : NotificationListenerService()
