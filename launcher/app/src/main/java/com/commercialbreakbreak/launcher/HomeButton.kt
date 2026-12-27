package com.commercialbreakbreak.launcher

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent

/**
 * The Home button on Google TV, which always opens its own home screen: the user may switch on an
 * accessibility service ([HomeButtonService]) that brings ours forward instead. This is the setup
 * panel and the questions about the TV; the rules for what the service does are in [HomeRules].
 * The launcher can't and doesn't switch the service on itself: only the user can, in the TV's
 * settings. Switching it off there puts everything back.
 *
 * Being tried out: docs/research/home-button-trial.md.
 */
object HomeButton {

    /** Google's own home screens. Also the only packages the service gets window events from
     *  (res/xml/home_button_service.xml) and, for Android 11+, found by the manifest's queries. */
    val STOCK_HOMES = listOf("com.google.android.apps.tv.launcherx", "com.google.android.tvlauncher")

    private const val TAG = "HomeButton"

    // Preferences ("home-button"), debug builds only: a method switched off for the trial.
    private const val KEY_OFF = "debug-key-off"
    private const val WINDOW_OFF = "debug-window-off"

    /**
     * Whether to offer this at all: a build that has the service, on a TV with Google's home screen
     * where ours isn't the Home app.
     */
    fun isNeeded(context: Context): Boolean =
        inThisBuild(context) && HomeRules.needed(fireTv(), stockHomeInstalled(context), ourHomeIsDefault(context))

    /** The manifest declares the service: debug builds only, until the trial is done. */
    private fun inThisBuild(context: Context): Boolean = try {
        context.packageManager.getServiceInfo(ComponentName(context, HomeButtonService::class.java), 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** Whether the user has the service switched on. */
    fun isOn(context: Context): Boolean {
        val resolver = context.contentResolver
        if (Settings.Secure.getInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) != 1) return false
        val list = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        return HomeRules.listed(list, context.packageName, HomeButtonService::class.java.name)
    }

    fun fireTv(): Boolean = Build.MANUFACTURER.equals("Amazon", ignoreCase = true)

    private fun stockHomeInstalled(context: Context): Boolean = STOCK_HOMES.any {
        try {
            context.packageManager.getPackageInfo(it, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    /** Android's own answer to "which app is Home?" is this launcher (as on a Shield once chosen). */
    fun ourHomeIsDefault(context: Context): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    private fun prefs(context: Context) = context.getSharedPreferences("home-button", Context.MODE_PRIVATE)

    private fun debuggable(context: Context) = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** The two ways the service works; both on, except in a debug build that switched one off. */
    fun keyMethodOn(context: Context) = !(debuggable(context) && prefs(context).getBoolean(KEY_OFF, false))

    fun windowMethodOn(context: Context) = !(debuggable(context) && prefs(context).getBoolean(WINDOW_OFF, false))

    /** Debug builds: switches a method on or off for the trial (null: leave it). */
    fun debugMethods(context: Context, key: Boolean?, window: Boolean?) {
        if (!debuggable(context)) return
        val edit = prefs(context).edit()
        if (key != null) edit.putBoolean(KEY_OFF, !key)
        if (window != null) edit.putBoolean(WINDOW_OFF, !window)
        edit.apply()
        Log.i(TAG, "debug: key filter ${if (key ?: keyMethodOn(context)) "on" else "off"}, " +
            "window watching ${if (window ?: windowMethodOn(context)) "on" else "off"}")
    }

    /**
     * The setup panel. After "Open the setting", the next time one of the launcher's screens comes
     * back it says how it went. [closed] runs once the user is done with the panels.
     */
    fun setup(activity: Activity, closed: () -> Unit = {}) {
        if (!inThisBuild(activity)) return closed()
        if (isOn(activity)) return showOn(activity, closed)
        val canOpen = settingsIntent(activity) != null
        val text = "Google TV always opens its own home screen. With one switch on, the launcher steps in " +
            "whenever that happens.\n\n" +
            (if (canOpen) "In the list that opens, go down to Services and choose Commercial Break Launcher."
            else "In the TV's settings, open Device Preferences, then Accessibility, and choose Commercial Break Launcher.") +
            "\n\nThe TV will warn that this can collect what you type. It says that about any app that notices a " +
            "button. The launcher only acts on Home, passes every other button on, and can't read your screen."
        val items = listOf(
            SidePanel.Item(if (canOpen) "Open the setting" else "Open TV settings") { openSetting(activity, closed) },
            SidePanel.Item("Not now") { closed() },
        )
        SidePanel(activity).show("Home button", null, false, items, onBack = closed, text = text)
    }

    /** The accessibility settings, or null where the TV only opens them from its own settings (Android TV 11). */
    private fun settingsIntent(context: Context): Intent? = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        .takeIf { Setup.hasScreen(context, it) }

    private fun openSetting(activity: Activity, closed: () -> Unit) {
        val intent = settingsIntent(activity) ?: Intent(Settings.ACTION_SETTINGS)
        awaitReturn(activity.application) { back -> if (isOn(back)) showOn(back, closed) else showStillOff(back, closed) }
        try {
            activity.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Can't open the accessibility settings", e)
            stopWaiting(activity.application)
            showStillOff(activity, closed)
        }
    }

    private var waiting: Application.ActivityLifecycleCallbacks? = null

    private fun stopWaiting(app: Application) {
        waiting?.let { app.unregisterActivityLifecycleCallbacks(it) }
        waiting = null
    }

    /**
     * Runs [then] once, on whichever of the launcher's screens is next resumed after the user has
     * left (Back returns to the screen they came from; Home, with the service now on, to the home
     * screen). Forgotten after ten minutes.
     */
    private fun awaitReturn(app: Application, then: (Activity) -> Unit) {
        stopWaiting(app)
        val asked = SystemClock.elapsedRealtime()
        var left = false
        val callbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityPaused(activity: Activity) {
                left = true
            }

            override fun onActivityResumed(activity: Activity) {
                if (!left) return
                stopWaiting(app)
                if (SystemClock.elapsedRealtime() - asked > 10 * 60_000L) return
                activity.window.decorView.post { if (!activity.isFinishing && !activity.isDestroyed) then(activity) }
            }

            override fun onActivityCreated(activity: Activity, state: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        }
        waiting = callbacks
        app.registerActivityLifecycleCallbacks(callbacks)
    }

    private fun showOn(activity: Activity, closed: () -> Unit) {
        SidePanel(activity).show(
            "It's on. Let's check it", null, false, listOf(SidePanel.Item("Close") { closed() }), onBack = closed,
            text = "Press the Home button on your remote now. If you land back here, it works.",
        )
    }

    private fun showStillOff(activity: Activity, closed: () -> Unit) {
        // Android 13 and later may refuse the switch to an app that wasn't installed from a store.
        val restrictable = Build.VERSION.SDK_INT >= 33
        val text = if (restrictable) {
            "The switch is still off. If the TV wouldn't let you turn it on (some say \"restricted setting\", " +
                "others say nothing and just leave it off), Android is holding it back because this app didn't come from a store. Some TVs have no menu to " +
                "allow it. From a computer connected to the TV with adb, run this, then try the switch again:"
        } else {
            "The switch is still off. In the TV's accessibility settings, choose Commercial Break Launcher and turn it on."
        }
        val items = listOf(
            SidePanel.Item("Try again") { openSetting(activity, closed) },
            SidePanel.Item("Not now") { closed() },
        )
        SidePanel(activity).show(
            "Home button", null, false, items, onBack = closed, text = text,
            code = "adb shell appops set ${activity.packageName} ACCESS_RESTRICTED_SETTINGS allow".takeIf { restrictable },
        )
    }
}

/** What the Home button's service does about each thing it sees: no Android objects, so it's tested off a TV. */
object HomeRules {

    fun needed(fireTv: Boolean, stockHome: Boolean, ourHomeIsDefault: Boolean): Boolean =
        !fireTv && stockHome && !ourHomeIsDefault

    /** [list] (Android's enabled accessibility services, ':' between) names [packageName]'s [className]. */
    fun listed(list: String?, packageName: String, className: String): Boolean = list.orEmpty().split(':').any {
        val slash = it.indexOf('/')
        if (slash < 0 || it.substring(0, slash) != packageName) return@any false
        val name = it.substring(slash + 1)
        (if (name.startsWith(".")) packageName + name else name) == className
    }

    /**
     * A window came up in one of Google's home packages: is it the home screen itself? Only its
     * activities that answer Home count ([homeClasses]), so the package's other screens (settings
     * panels, inputs, profiles, setup) are left alone.
     */
    fun isStockHomeScreen(packageName: String?, className: String?, homeClasses: Set<String>): Boolean =
        packageName in HomeButton.STOCK_HOMES && className != null && className in homeClasses

    enum class Key {
        /** Not ours: Android gets it as usual. */
        PASS,
        /** Ours, nothing to do yet. */
        SWALLOW,
        /** A short press released: open our home screen. */
        OPEN_HOME,
        /** A held press released: open the TV's Settings (we took the TV's own held-Home away). */
        OPEN_SETTINGS,
    }

    /**
     * One key event. [active]: the key method applies here and now; [taken]: we swallowed this
     * press's key down, so its repeats and release are ours too (Android never gets half a press).
     */
    fun key(
        keyCode: Int, action: Int, repeat: Int, heldMs: Long, longPressMs: Long, canceled: Boolean,
        active: Boolean, taken: Boolean,
    ): Key {
        if (keyCode != KeyEvent.KEYCODE_HOME) return Key.PASS
        if (action == KeyEvent.ACTION_DOWN) {
            return if (taken || (repeat == 0 && active)) Key.SWALLOW else Key.PASS
        }
        if (action != KeyEvent.ACTION_UP || !taken) return Key.PASS
        return when {
            canceled -> Key.SWALLOW
            heldMs >= longPressMs -> Key.OPEN_SETTINGS
            else -> Key.OPEN_HOME
        }
    }
}

/**
 * Stops the window watching from fighting the TV. It steps in at most once per [minGapMs]; after
 * [limit] times within [windowMs], it leaves Google's home screen alone for [pauseMs].
 */
class BounceLimiter(
    private val limit: Int = 6,
    private val windowMs: Long = 10_000,
    private val pauseMs: Long = 15_000,
    private val minGapMs: Long = 700,
) {
    enum class Verdict { GO, TOO_SOON, GIVE_UP, PAUSED }

    private val times = ArrayDeque<Long>()
    private var pausedUntil = 0L

    /** After TOO_SOON: how long from [now] until it may step in again. */
    fun wait(now: Long): Long = times.lastOrNull()?.let { (it + minGapMs - now).coerceAtLeast(0) } ?: 0

    /** [now] in milliseconds of a clock that never goes back. GIVE_UP is said once per pause. */
    fun ask(now: Long): Verdict {
        if (now < pausedUntil) return Verdict.PAUSED
        while (times.isNotEmpty() && now - times.first() >= windowMs) times.removeFirst()
        if (times.isNotEmpty() && now - times.last() < minGapMs) return Verdict.TOO_SOON
        if (times.size >= limit) {
            pausedUntil = now + pauseMs
            times.clear()
            return Verdict.GIVE_UP
        }
        times.addLast(now)
        return Verdict.GO
    }
}
