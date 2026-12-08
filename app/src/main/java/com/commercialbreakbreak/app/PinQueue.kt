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
 * replace it. Used by the first-run "Which services do you use?" ([PhoneSetupActivity]) for the ticked
 * services, and by Services ([PhoneServicesActivity]) for the one whose "Add to home screen" was tapped.
 * The activity passes on its [onPause] and [onResume], and calls [release] as it is destroyed. [done]
 * is called when the last request has been answered, with the services that didn't get a shortcut
 * (declined, or a launcher that ignored the request): see [summary].
 */
class PinQueue(private val activity: Activity, private val done: (missed: List<ServiceChoice.PhoneService>) -> Unit) {

    private val queue = ArrayDeque<ServiceChoice.PhoneService>()
    private val asked = mutableListOf<ServiceChoice.PhoneService>()
    private val added = mutableSetOf<String>() // the launcher said so (the callback)
    private var waiting = false // a request is out
    private var shown = false // and the launcher's question took the screen (the activity paused)
    private val handler = Handler(Looper.getMainLooper())
    private val silent = Runnable { next() } // a launcher that neither asks nor answers
    private val answered = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            intent.getStringExtra(SERVICE)?.let { added += it }
            if (waiting && !shown) next()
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
        asked.clear()
        added.clear()
        next()
    }

    /** Asks for the next shortcut, or finishes when none are left. */
    private fun next() {
        handler.removeCallbacks(silent)
        waiting = false
        shown = false
        val s = queue.removeFirstOrNull() ?: return finish()
        asked += s
        val callback = PendingIntent.getBroadcast(activity, s.id.hashCode(),
            Intent(PINNED).setPackage(activity.packageName).putExtra(SERVICE, s.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT).intentSender
        if (!ServiceChoice.pin(activity, s.id, s.label, Icon.createWithResource(activity, s.icon), s.activity, callback, ServiceChoice.alias(activity, s))) return next()
        waiting = true
        handler.postDelayed(silent, SILENT_MS)
    }

    /** All answered: what the launcher reports pinned now, or told us it added, got its shortcut. */
    private fun finish() {
        val pinned = ServiceChoice.pinned(activity) + added
        done(asked.filter { it.id !in pinned })
    }

    fun onPause() {
        // The launcher's question is up: wait for it to go, however it was answered.
        if (waiting) {
            shown = true
            handler.removeCallbacks(silent)
        }
    }

    fun onResume() {
        if (waiting && shown) next()
    }

    fun release() {
        handler.removeCallbacks(silent)
        queue.clear()
        activity.unregisterReceiver(answered)
    }

    companion object {
        private const val PINNED = "com.commercialbreakbreak.app.SHORTCUT_PINNED"
        private const val SERVICE = "service"
        private const val SILENT_MS = 2500L

        /**
         * What to tell the user when [missed] (names) of the shortcuts asked for didn't get on the home
         * screen, ending with [later] (how to add them later, or nothing); null when all did. Android
         * itself shows nothing when one is declined. Short: a toast shows two lines at most.
         */
        fun summary(asked: Int, missed: List<String>, later: String = ""): String? {
            val what = when {
                missed.isEmpty() -> return null
                asked == 1 -> "${missed[0]} wasn't added to your home screen."
                missed.size == asked -> "None were added to your home screen."
                else -> "Added ${asked - missed.size} of $asked. Not added: ${missed.joinToString(", ")}."
            }
            return if (later.isEmpty()) what else "$what $later"
        }

        /** [summary]'s [later] on the first run: where to add them afterwards. */
        const val LATER = "Add later from Services."
    }
}
