package com.commercialbreakbreak.launcher

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent

/**
 * Opens our home screen when the user wants Home, on a TV that would open Google's (see
 * [HomeButton]). Off until the user switches it on in the TV's accessibility settings.
 *
 * It can't see the screen (canRetrieveWindowContent is false) or any key but Home: every other key
 * is passed on untouched, unread and unlogged. Two ways in, the first better where it works:
 * the Home key itself, and failing that Google's home screen appearing (a window-change event,
 * asked for from Google's home packages only; of it, just the package and class names are read).
 *
 * Its log lines (tag HomeButton) carry the milliseconds since boot, for timing the flash.
 */
class HomeButtonService : AccessibilityService() {

    private val limiter = BounceLimiter()
    private var homeTaken = false // we swallowed the current Home press's key down
    private var askedAt = 0L // when we last asked for our home screen
    private var oursInFront = false // our home screen is the one in front
    private var googleSeen = false // Google's home screen came up, and ours hasn't come to the front since
    private val handler = Handler(Looper.getMainLooper())
    private val lookAgain = Runnable {
        if (googleSeen && !oursInFront && HomeButton.windowMethodOn(this) && mayAct()) stepIn()
        else googleSeen = false
    }

    /** Logs how long our home screen took to come up, for the trial. */
    private val timing = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            if (activity !is HomeActivity) return
            val now = SystemClock.uptimeMillis()
            oursInFront = true
            googleSeen = false
            handler.removeCallbacks(lookAgain)
            if (askedAt == 0L) return
            if (now - askedAt < 10_000) Log.i(TAG, "$now: our home screen resumed, ${now - askedAt} ms after asking")
            askedAt = 0
        }

        override fun onActivityCreated(activity: Activity, state: Bundle?) {}
        override fun onActivityStarted(activity: Activity) {}
        override fun onActivityPaused(activity: Activity) {
            if (activity is HomeActivity) oursInFront = false
        }
        override fun onActivityStopped(activity: Activity) {}
        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
        override fun onActivityDestroyed(activity: Activity) {}
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        application.registerActivityLifecycleCallbacks(timing)
        val now = SystemClock.uptimeMillis()
        Log.i(TAG, "$now: on. Key filter ${HomeButton.keyMethodOn(this)}, window watching ${HomeButton.windowMethodOn(this)}, " +
            "needed here ${HomeButton.isNeeded(this)}")
        // Just after a restart Google's home screen may already be up, with no change left to see.
        if (SystemClock.elapsedRealtime() < BOOT_MS && HomeButton.windowMethodOn(this) && mayAct()) openHome("restart")
    }

    override fun onDestroy() {
        handler.removeCallbacks(lookAgain)
        application.unregisterActivityLifecycleCallbacks(timing)
        super.onDestroy()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        val active = HomeButton.keyMethodOn(this) && mayAct()
        val held = event.eventTime - event.downTime
        val verdict = HomeRules.key(
            event.keyCode, event.action, event.repeatCount, held,
            ViewConfiguration.getLongPressTimeout().toLong(), event.isCanceled, active, homeTaken,
        )
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount == 0) Log.i(TAG, "${event.eventTime}: Home key down, $verdict")
            homeTaken = verdict != HomeRules.Key.PASS
        } else {
            Log.i(TAG, "${event.eventTime}: Home key up after $held ms, $verdict")
            homeTaken = false
        }
        when (verdict) {
            HomeRules.Key.OPEN_HOME -> openHome("Home key")
            HomeRules.Key.OPEN_SETTINGS -> open(Intent(Settings.ACTION_SETTINGS), "held Home key")
            else -> {}
        }
        return verdict != HomeRules.Key.PASS
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        if (packageName !in HomeButton.STOCK_HOMES) return
        val className = event.className?.toString()
        val home = HomeRules.isStockHomeScreen(packageName, className, homeClasses(packageName))
        Log.i(TAG, "${event.eventTime}: window $packageName / $className, ${if (home) "the home screen" else "left alone"}")
        if (!home || !HomeButton.windowMethodOn(this) || !mayAct()) return
        googleSeen = true
        // The news can come late, or while ours is just being covered: look again in a moment.
        if (oursInFront) lookAgainIn(LATE_MS) else stepIn()
    }

    private fun lookAgainIn(ms: Long) {
        handler.removeCallbacks(lookAgain)
        handler.postDelayed(lookAgain, ms)
    }

    /**
     * Google's home screen is in front: open ours, unless [limiter] says it's too soon after the
     * last time. Then look again once it may: with Home pressed quickly, Google's screen stays up
     * without another window change to hear of.
     */
    private fun stepIn() {
        val now = SystemClock.uptimeMillis()
        when (limiter.ask(now)) {
            BounceLimiter.Verdict.GO -> openHome("Google's home screen")
            BounceLimiter.Verdict.TOO_SOON -> lookAgainIn(limiter.wait(now))
            BounceLimiter.Verdict.GIVE_UP -> Log.w(TAG, "Google's home screen keeps coming back: leaving it alone for a while")
            BounceLimiter.Verdict.PAUSED -> {}
        }
    }

    override fun onInterrupt() {}

    /** The activities of [packageName] that answer Home, as their windows name them. */
    private fun homeClasses(packageName: String): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(packageName)
        return packageManager.queryIntentActivities(home, PackageManager.MATCH_ALL)
            .flatMap { listOfNotNull(it.activityInfo.name, it.activityInfo.targetActivity) }
            .toSet()
    }

    /** Not where ours is already Home, not on Fire TV, and never while the TV is being set up. */
    private fun mayAct(): Boolean = HomeButton.isNeeded(this) && setUp()

    private fun setUp(): Boolean =
        Settings.Global.getInt(contentResolver, Settings.Global.DEVICE_PROVISIONED, 1) == 1 &&
            Settings.Secure.getInt(contentResolver, "user_setup_complete", 1) == 1 &&
            Settings.Secure.getInt(contentResolver, "tv_user_setup_complete", 1) == 1

    private fun openHome(why: String) =
        open(Intent(this, HomeActivity::class.java).setAction(Intent.ACTION_MAIN), why)

    private fun open(intent: Intent, why: String) {
        askedAt = SystemClock.uptimeMillis()
        Log.i(TAG, "$askedAt: opening for $why")
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Log.w(TAG, "Can't open for $why", e)
        }
    }

    private companion object {
        const val TAG = "HomeButton"
        const val BOOT_MS = 90_000L
        const val LATE_MS = 300L
    }
}
