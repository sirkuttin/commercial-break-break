package com.commercialbreakbreak.launcher

import android.app.Activity
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** The rules behind the first start page and Settings' "Finish setting up", free of Android. */
object SetupRules {
    /**
     * Whether "Make this your home screen" is still worth doing: not once it's done, nor where the
     * TV offers no way to choose, nor after the user has tried (some TVs ask and then ignore it).
     */
    fun homeLeft(isHome: Boolean, canChooseHome: Boolean, triedHome: Boolean): Boolean =
        !isHome && canChooseHome && !triedHome

    /**
     * Whether Android would listen to a choice of home app: it always opens the home screen with the
     * highest priority in its manifest, and only the TV's own may have one above 0. Google's have 2
     * (tvlauncher on Android 11 and launcherx on 14, seen in emulators), so there "Set as default"
     * is accepted and then changes nothing. [others]: the other home screens' priorities.
     */
    fun choiceCounts(others: List<Int>): Boolean = others.none { it > 0 }

    /** How many of the three things are still left to do. */
    fun thingsLeft(homeLeft: Boolean, cb2Installed: Boolean, nowPlayingOn: Boolean): Int =
        listOf(homeLeft, !cb2Installed, !nowPlayingOn).count { it }

    fun leftText(left: Int): String = if (left == 1) "1 thing left" else "$left things left"

    /**
     * A genuinely fresh install: nothing saved by the launcher, and the app never updated (so
     * someone who updates doesn't count, even with nothing saved).
     */
    fun freshInstall(hasSavedPreferences: Boolean, firstInstallTime: Long, lastUpdateTime: Long): Boolean =
        !hasSavedPreferences && firstInstallTime == lastUpdateTime

    /** The first start page opens by itself once: [decided] is that this was settled before. */
    fun showByItself(decided: Boolean, fresh: Boolean): Boolean = !decided && fresh
}

/** What the first start page and Settings share: the live state, and the panels both open. */
object Setup {
    private const val TAG = "Setup"

    /** Every preferences file the launcher writes: any of them with something in it isn't fresh. */
    private val SAVED = listOf(
        "home", "hints", "tv-shortcuts", "cb2-flows", "cb2-updates", "continue-watching", "launcher-updates",
        HomeRowsChoice.PREFS,
    )

    /** The launcher is what the Home button opens now (needs the HOME query in the manifest). */
    fun isHome(context: Context): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val found = context.packageManager.resolveActivity(home, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        return found?.activityInfo?.packageName == context.packageName
    }

    fun thingsLeft(context: Context): Int = SetupRules.thingsLeft(
        SetupRules.homeLeft(homeDone(context), canChooseHome(context), prefs(context).getBoolean(TRIED_HOME, false)),
        Apps.cb2Installed(context), NowPlaying.hasAccess(context),
    )

    /** Home brings the user here: this is the home app, or the Home button's service is on. */
    fun homeDone(context: Context): Boolean = isHome(context) || (HomeButton.isNeeded(context) && HomeButton.isOn(context))

    /** Whether the TV keeps to a chosen home app ([SetupRules.choiceCounts]). */
    fun choiceCounts(context: Context): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val found = context.packageManager.queryIntentActivities(home, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        return SetupRules.choiceCounts(found.filter { it.activityInfo.packageName != context.packageName }.map { it.priority })
    }

    /** There's a way to make Home come here: the Home button's service, or a choice the TV keeps to. */
    private fun canChooseHome(context: Context): Boolean = HomeButton.isNeeded(context) || homeSettings(context) != null ||
        (choiceCounts(context) && Build.VERSION.SDK_INT >= 29 &&
            context.getSystemService(RoleManager::class.java)?.isRoleAvailable(RoleManager.ROLE_HOME) == true)

    /** The user has tried to make this the home screen: it no longer counts as left. */
    fun triedHome(context: Context) = prefs(context).edit().putBoolean(TRIED_HOME, true).apply()

    /** The first start page's own preferences: not in [SAVED], so they never make an install look used. */
    private fun prefs(context: Context) = context.getSharedPreferences("setup", Context.MODE_PRIVATE)

    private const val TRIED_HOME = "triedHome"

    /**
     * Opens the first start page on a fresh install, once. Must run before the home screen saves
     * anything (it's how a fresh install is told from an update).
     */
    fun showOnFirstStart(activity: Activity) {
        val prefs = prefs(activity)
        val decided = prefs.getBoolean("decided", false)
        if (decided) return
        val saved = SAVED.any { activity.getSharedPreferences(it, Context.MODE_PRIVATE).all.isNotEmpty() }
        val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
        val fresh = SetupRules.freshInstall(saved, info.firstInstallTime, info.lastUpdateTime)
        prefs.edit().putBoolean("decided", true).apply()
        if (SetupRules.showByItself(decided, fresh)) activity.startActivity(Intent(activity, SetupActivity::class.java))
    }

    /** The TV's screen for choosing the home app, or null where it has none or ignores the choice. */
    fun homeSettings(context: Context): Intent? =
        Intent(Settings.ACTION_HOME_SETTINGS).takeIf { choiceCounts(context) && hasScreen(context, it) }

    /** [intent] opens a real screen: TVs answer for some they don't have with an empty "stub" that closes at once. */
    fun hasScreen(context: Context, intent: Intent): Boolean =
        context.packageManager.resolveActivity(intent, 0)?.activityInfo?.name?.contains("Stub") == false

    /** Opens [intent], saying so if the TV won't. */
    fun open(activity: Activity, intent: Intent, name: String): Boolean = try {
        activity.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        cantOpen(activity, intent, name, e)
    } catch (e: SecurityException) {
        cantOpen(activity, intent, name, e)
    }

    private fun cantOpen(activity: Activity, intent: Intent, name: String, e: Exception): Boolean {
        Log.w(TAG, "Can't open $name: $intent", e)
        Toast.makeText(activity, "Can't open $name", Toast.LENGTH_SHORT).show()
        return false
    }

    /**
     * Show what's playing's panel (spec 7.6): what the switch is for and which one to turn on, then
     * Open the setting or Not now. Some TVs hide the Notification access screen; then the panel
     * gives the command that turns it on from a computer, and OK. [opened] runs when the TV's
     * screen is opened.
     */
    fun showWhatsPlaying(activity: Activity, dim: Boolean, opened: () -> Unit) {
        val access = NowPlaying.accessIntent(activity)
        val panel = SidePanel(activity, dim)
        if (access != null) {
            val text = SpannableStringBuilder("To show the music or video playing in the background, the TV needs to let the launcher " +
                "see which app is playing. Next: in the list that opens, switch on ")
            text.append(activity.getString(R.string.app_name), StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.append(", then press Back.")
            panel.show("Show what's playing", null, false, listOf(
                SidePanel.Item("Open the setting") {
                    opened()
                    open(activity, access, "notification access")
                },
                SidePanel.Item("Not now") {},
            ), text = text)
        } else {
            panel.show("Show what's playing", null, false, listOf(SidePanel.Item("OK") {}),
                text = "This TV hides the switch that allows it. It can be turned on once from a computer, with this command:",
                code = NowPlaying.ADB_COMMAND)
        }
    }

    /** Said once when the user comes back from the Notification access screen with it on. */
    const val NOW_PLAYING_ON = "Now playing is on. It shows whenever something plays."
}

/**
 * The first start page: what a new user can set up, and Start watching. Shown once on a fresh
 * install ([Setup.showOnFirstStart]) and later from Settings' "Finish setting up". Nothing is
 * stored: each item's Done is read from the TV as the page shows. Back is Start watching.
 */
class SetupActivity : Activity() {

    private lateinit var items: LinearLayout
    private var askedForAccess = false
    private var roleAskedAt = 0L
    private var built = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        items = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val intro = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, dp(48), 0)
            addView(text("A home screen with no ads on it", 32f, Color.WHITE).apply { typeface = Typeface.DEFAULT_BOLD })
            addView(text("Three things make it yours. Do them now or later: nothing here is required.", 17f, Look.SUBTITLE)
                .apply { setPadding(0, dp(16), 0, 0) })
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Look.BACKGROUND)
            setPadding(dp(46), dp(32), dp(46), dp(32))
            addView(intro, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 2f))
            addView(ScrollView(this@SetupActivity).apply {
                isFillViewport = true
                addView(items.apply { gravity = Gravity.CENTER_VERTICAL })
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 3f))
        })
    }

    override fun onResume() {
        super.onResume()
        if (askedForAccess && NowPlaying.hasAccess(this)) {
            Toast.makeText(this, Setup.NOW_PLAYING_ON, Toast.LENGTH_LONG).show()
        }
        askedForAccess = false
        build()
    }

    private fun build() {
        val focused = (0 until items.childCount).firstOrNull { items.getChildAt(it).hasFocus() }
        items.removeAllViews()
        val home = Setup.homeDone(this)
        val cb2 = Apps.cb2Installed(this)
        val playing = NowPlaying.hasAccess(this)
        items.addView(item("Make this your home screen", "So the Home button brings you here", home) {
            if (home) say("This is already your home screen.") else chooseHome()
        })
        items.addView(item("Get Commercial Break²", "Ad-free YouTube, Tubi, Pluto TV, Paramount+ and Prime Video", cb2) {
            if (cb2) say("Commercial Break² is already installed.") else {
                // The home screen installs it (spec 7.1): its Get Commercial Break² tile shows the download.
                startActivity(Intent(this, HomeActivity::class.java).setAction(Cb2Flows.ACTION_GET_CB2))
                finish()
            }
        })
        items.addView(item("Show what's playing", "Control music and corner videos from here. Optional", playing) {
            if (playing) say("Now playing is already on.") else Setup.showWhatsPlaying(this, true) { askedForAccess = true }
        })
        items.addView(startWatching())
        // First time: the first thing still to do (or Start watching). After that, where it was.
        val first = listOf(home, cb2, playing).indexOf(false).takeIf { it >= 0 } ?: 3
        items.getChildAt(focused ?: if (built) 0 else first).requestFocus()
        built = true
    }

    private fun item(title: String, description: String, done: Boolean, onClick: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(76)
            setPadding(dp(20), dp(12), dp(20), dp(12))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(title, 18f, Color.WHITE))
                addView(text(description, 14f, Look.SUBTITLE))
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (done) addView(text("Done", 15f, DONE).apply { setPadding(dp(16), 0, 0, 0) })
            contentDescription = listOfNotNull(title, description, "Done".takeIf { done }).joinToString(". ")
            focusable(this, onClick)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(10) }
        }

    private fun startWatching(): View = text("Start watching", 16f, Color.WHITE).apply {
        setPadding(dp(24), dp(10), dp(24), dp(10))
        focusable(this) { finish() }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(8) }
    }

    private fun focusable(view: View, onClick: () -> Unit) {
        view.isFocusable = true
        view.background = GradientDrawable().apply { setColor(Look.ITEM); cornerRadius = dp(Look.ITEM_CORNER).toFloat() }
        view.setOnClickListener { onClick() }
        view.setOnFocusChangeListener { v, hasFocus ->
            (v.background as GradientDrawable).setStroke(if (hasFocus) dp(Look.OUTLINE) else 0, Color.WHITE)
        }
    }

    /**
     * Android's "use as your home app?" question (Android 10+), else the TV's home app screen, both
     * only where the TV keeps to the answer; else the Home button's service, else an explanation.
     */
    private fun chooseHome() {
        if (Build.VERSION.SDK_INT >= 29 && Setup.choiceCounts(this)) {
            val roles = getSystemService(RoleManager::class.java)
            if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME) && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
                try {
                    roleAskedAt = SystemClock.elapsedRealtime()
                    @Suppress("DEPRECATION") // Activity Result APIs are AndroidX; plain views here
                    startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), REQUEST_HOME)
                    return
                } catch (e: ActivityNotFoundException) {
                    Log.i(TAG, "No home role question on this TV", e)
                }
            }
        }
        chooseHomeInSettings()
    }

    private fun chooseHomeInSettings() {
        Setup.triedHome(this) // whatever the TV does next; being the home app still shows as Done
        val settings = Setup.homeSettings(this)
        if (settings != null && Setup.open(this, settings, "the home app setting")) return
        if (HomeButton.isNeeded(this)) return HomeButton.setup(this) { build() }
        SidePanel(this).show("Make this your home screen", null, false, listOf(SidePanel.Item("OK") {}),
            text = "This TV always opens its own home screen. You can open Commercial Break Launcher like any app.")
    }

    /**
     * The home question answered. One that ends at once without a yes was never shown (Android
     * stops asking after two refusals, and some TVs close it): try the settings screen instead.
     */
    @Deprecated("Activity Result APIs are AndroidX; plain views here")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != REQUEST_HOME) {
            @Suppress("DEPRECATION")
            return super.onActivityResult(requestCode, resultCode, data)
        }
        if (resultCode != RESULT_OK && SystemClock.elapsedRealtime() - roleAskedAt < NEVER_SHOWN) chooseHomeInSettings()
        else Setup.triedHome(this)
    }

    private fun say(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun text(text: String, size: Float, color: Int) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
    }

    private fun dp(value: Int) = SidePanel.dp(this, value)

    private companion object {
        const val TAG = "Setup"
        const val REQUEST_HOME = 31
        const val NEVER_SHOWN = 700L
        val DONE = Color.rgb(0x6f, 0xd6, 0x7a)
    }
}
