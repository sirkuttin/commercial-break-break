package com.commercialbreakbreak.launcher

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.Log
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Settings, opened by the gear on the home screen: a panel down the right side over the dimmed
 * home screen (like the TV's own Settings panel), one place for every setting on the TV
 * (home-screen spec 5.11). The launcher's own come first, each only while it applies (Show what's
 * playing, Commercial Break² services not in Favorites, Hidden apps, Apps row order), then the ways into
 * Commercial Break²'s settings and the TV's, then the launcher's version.
 */
class SettingsActivity : Activity() {

    private lateinit var list: LinearLayout
    private lateinit var views: TileViews
    private lateinit var menu: AppMenu
    private var askedForAccess = false // Show what's playing opened the TV's Notification access

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        views = TileViews(this)
        // Its lists (Hidden apps) cover this panel; the home screen is dimmed once already.
        menu = AppMenu(this, views) { build() }.apply { dimBehind = false }
        list = SidePanel.column(this)
        // The window is see-through (its theme): the home screen shows, dimmed, beside the panel.
        setContentView(SidePanel.screen(this, list, dim = true))
    }

    /**
     * Built on every start: Commercial Break² may have been installed or removed meanwhile, or
     * Notification access switched on (then Show what's playing says so, and leaves the list).
     */
    override fun onStart() {
        super.onStart()
        if (askedForAccess && NowPlaying.hasAccess(this)) {
            Toast.makeText(this, "Now playing is on. It shows whenever something plays.", Toast.LENGTH_LONG).show()
        }
        askedForAccess = false
        build()
    }

    private fun build() {
        list.removeAllViews()
        list.addView(TextView(this).apply {
            text = "Settings"
            setTextColor(Color.WHITE)
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(4), 0, 0, dp(24))
        })

        // Show what's playing (home-screen spec 5.2 and 7.6), first: while the launcher has no
        // notification access, without which the Now playing row never shows.
        if (!NowPlaying.hasAccess(this)) {
            list.addView(item("Show what's playing", "Lets the home screen show music and videos playing in the background") {
                showWhatsPlaying()
            })
        }

        // The services chosen in Commercial Break² (all of them, for a CB² from before the agreement)
        // that aren't in Favorites. Before CB²'s first-time setup the chosen ones show at the front
        // of Favorites without being added (spec 5.3), so only the ones the user removed count then:
        // otherwise this said "5 not in Favorites" over a row that showed all five.
        val cb2State = Apps.cb2(this)
        val declined = Apps.declinedServices(this)
        val missing = Apps.servicesNotInFavorites(this, cb2State.chosen).filter { cb2State.setUp || it.key in declined }
        if (missing.isNotEmpty()) {
            list.addView(item("Commercial Break² services", "${missing.size} not in Favorites") { addServices(missing) })
        }

        val hidden = Apps.hidden(this)
        val hiddenApps = Apps.installed(this).filter { it.packageName in hidden }
        if (hiddenApps.isNotEmpty()) {
            list.addView(item("Hidden apps", hiddenApps.joinToString(", ") { it.label }) { menu.showHidden(hiddenApps) })
        }

        // Only once an app was moved in the Apps row: back to its own order (yours, then the TV's,
        // games, phone apps; A to Z in each).
        if (Apps.appsArranged(this)) {
            list.addView(item("Apps row order", "Arranged by you. Select to sort it automatically again") {
                Apps.resetAppsOrder(this)
                Toast.makeText(this, "The Apps row is sorted automatically again.", Toast.LENGTH_LONG).show()
                build()
            })
        }

        val cb2 = Apps.cb2Settings(this)
        val cb2Item = when {
            cb2 != null -> item("Commercial Break² settings", "Its services, controller and updates") {
                launch(cb2, "Commercial Break² settings")
            }
            // Installed, but older than 0.9.1, which opened its settings to other apps.
            Apps.cb2Installed(this) -> item("Commercial Break² settings", "Needs Commercial Break² 0.9.1 or newer") {
                Toast.makeText(this, "Update Commercial Break² to 0.9.1 or newer to open its settings from here", Toast.LENGTH_LONG).show()
            }.apply { alpha = 0.5f }
            // The home screen installs it (home-screen spec 7.1): its Get Commercial Break² tile shows the download.
            else -> item("Get Commercial Break²", "Ad-free streaming. Downloads and installs it from GitHub") {
                startActivity(Intent(this, HomeActivity::class.java).setAction(Cb2Flows.ACTION_GET_CB2))
                finish()
            }
        }
        list.addView(cb2Item)
        list.addView(item("TV settings", "Network, display, sound, accounts and everything else") {
            launch(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "TV settings")
        })

        // With five or six items the version and the hint under them are below the screen's edge,
        // and Android only scrolls to what has the focus: so the last item, once focused, takes
        // the panel to its end, where those two lines are.
        (0 until list.childCount).map { list.getChildAt(it) }.lastOrNull { it.isFocusable }?.let { last ->
            val before = last.onFocusChangeListener
            last.setOnFocusChangeListener { view, hasFocus ->
                before?.onFocusChange(view, hasFocus)
                if (hasFocus) (list.parent as? ScrollView)?.post { (list.parent as ScrollView).fullScroll(View.FOCUS_DOWN) }
            }
        }
        list.addView(TextView(this).apply {
            text = "Commercial Break Launcher ${packageManager.getPackageInfo(packageName, 0).versionName}"
            setTextColor(Color.WHITE)
            alpha = 0.5f
            textSize = 14f
            setPadding(dp(4), dp(24), 0, 0)
        })
        list.addView(TextView(this).apply {
            text = Hints.TEXT
            setTextColor(Look.SUBTITLE)
            textSize = 14f
            setPadding(dp(4), dp(4), 0, 0)
        })
        (list.getChildAt(1) as? View)?.requestFocus()
    }

    /**
     * The Commercial Break² services that aren't in Favorites (the user removed them), in a list
     * covering this panel: Select adds one back at the end of Favorites (home-screen spec 5.11).
     */
    private fun addServices(services: List<Tile>) {
        SidePanel(this, dim = false).show("Commercial Break² services", null, false, services.map { tile ->
            SidePanel.Item(tile.label, "Add it to Favorites") {
                Apps.setFavorite(this, tile.key, true)
                Toast.makeText(this, "${tile.label} added to Favorites, at the end of the row.", Toast.LENGTH_LONG).show()
                build()
            }
        })
    }

    /**
     * Show what's playing's panel (spec 7.6): what the switch is for and which one to turn on, then
     * Open the setting or Not now. Some TVs hide the Notification access screen; then the panel
     * gives the command that turns it on from a computer, and OK.
     */
    private fun showWhatsPlaying() {
        val access = NowPlaying.accessIntent(this)
        val panel = SidePanel(this, dim = false)
        if (access != null) {
            val text = SpannableStringBuilder("To show the music or video playing in the background, the TV needs to let the launcher " +
                "see which app is playing. Next: in the list that opens, switch on ")
            text.append(getString(R.string.app_name), StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.append(", then press Back.")
            panel.show("Show what's playing", null, false, listOf(
                SidePanel.Item("Open the setting") {
                    askedForAccess = true
                    launch(access, "notification access")
                },
                SidePanel.Item("Not now") {},
            ), text = text)
        } else {
            panel.show("Show what's playing", null, false, listOf(SidePanel.Item("OK") {}),
                text = "This TV hides the switch that allows it. It can be turned on once from a computer, with this command:",
                code = NowPlaying.ADB_COMMAND)
        }
    }

    /** A focusable line with a title and a smaller description under it. */
    private fun item(title: String, description: String, onClick: () -> Unit): View =
        SidePanel.item(this, title, description, onClick)

    private fun launch(intent: Intent, name: String) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Can't open $name: $intent", e)
            Toast.makeText(this, "Can't open $name", Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to open $name: $intent", e)
            Toast.makeText(this, "Can't open $name", Toast.LENGTH_SHORT).show()
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val TAG = "Settings"
    }
}
