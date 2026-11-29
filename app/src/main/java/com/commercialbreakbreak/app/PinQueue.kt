package com.commercialbreakbreak.app

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Asks the launcher for a home-screen shortcut per phone service, one at a time: a phone launcher
 * shows an "Add to home screen?" question for each, and a second request while one is showing would
 * replace it. Used by "Which services do you use?" ([PhoneSetupActivity]) and the hub's "Add icons to
 * home screen" ([PhoneHomeActivity]). The activity passes on its [onPause] and [onResume], and calls
 * [release] as it is destroyed. [done] is called when the last request has been answered.
 */
class PinQueue(private val activity: Activity, private val done: () -> Unit) {

    private val queue = ArrayDeque<ServiceChoice.PhoneService>()
    private var waiting = false // a request is out
    private var asked = false // and the launcher's question took the screen (the activity paused)
    private val handler = Handler(Looper.getMainLooper())
    private val silent = Runnable { next() } // a launcher that neither asks nor answers
    private val answered = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (waiting && !asked) next()
        }
    }

    init {
        val filter = IntentFilter(PINNED)
        if (Build.VERSION.SDK_INT >= 33) activity.registerReceiver(answered, filter, Context.RECEIVER_NOT_EXPORTED)
        else activity.registerReceiver(answered, filter)
    }

    /** True while shortcuts are being asked for. */
    val busy get() = waiting || queue.isNotEmpty()

    /** Asks for a shortcut to each of [services] in turn. */
    fun start(services: List<ServiceChoice.PhoneService>) {
        queue.clear()
        queue.addAll(services)
        next()
    }

    /** Asks for the next shortcut, or finishes when none are left. */
    private fun next() {
        handler.removeCallbacks(silent)
        waiting = false
        asked = false
        val s = queue.removeFirstOrNull() ?: return done()
        val callback = PendingIntent.getBroadcast(activity, s.id.hashCode(), Intent(PINNED).setPackage(activity.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT).intentSender
        if (!ServiceChoice.pin(activity, s.id, s.label, Icon.createWithResource(activity, s.icon), s.activity, callback, ServiceChoice.alias(activity, s))) return next()
        waiting = true
        handler.postDelayed(silent, SILENT_MS)
    }

    fun onPause() {
        // The launcher's question is up: wait for it to go, however it was answered.
        if (waiting) {
            asked = true
            handler.removeCallbacks(silent)
        }
    }

    fun onResume() {
        if (waiting && asked) next()
    }

    fun release() {
        handler.removeCallbacks(silent)
        queue.clear()
        activity.unregisterReceiver(answered)
    }

    private companion object {
        const val PINNED = "com.commercialbreakbreak.app.SHORTCUT_PINNED"
        const val SILENT_MS = 2500L
    }
}
