package com.commercialbreakbreak.launcher

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Settings, opened by the gear on the home screen: a panel down the right side over the dimmed
 * home screen (like the TV's own Settings panel), one place for every setting on the TV
 * (home-screen spec 5.11). The items stay put: Finish setting up (only while something is left),
 * Home screen (rows and what's hidden), Commercial Break²'s settings, the TV's settings, Help,
 * then the launcher's version.
 */
class SettingsActivity : Activity() {

    private lateinit var list: LinearLayout
    private var focusedItem: String? = null // the title of the item last selected, focused again after a rebuild

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        list = SidePanel.column(this)
        // The window is see-through (its theme): the home screen shows, dimmed, beside the panel.
        setContentView(SidePanel.screen(this, list, dim = true))
    }

    /** Built every time it comes to the front: Commercial Break² or the home app may have changed meanwhile. */
    override fun onResume() {
        super.onResume()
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

        val left = Setup.thingsLeft(this)
        if (left > 0) {
            list.addView(item("Finish setting up", SetupRules.leftText(left)) {
                startActivity(Intent(this, SetupActivity::class.java))
            })
        }
        list.addView(item("Home screen", "Which rows show, and what's hidden") { homeScreen(0) })

        val cb2 = Apps.cb2Settings(this)
        val cb2Item = when {
            cb2 != null -> item("Commercial Break²", "Services, controller and updates") {
                Setup.open(this, cb2, "Commercial Break² settings")
            }
            // Installed, but older than 0.9.1, which opened its settings to other apps.
            Apps.cb2Installed(this) -> item("Commercial Break²", "Needs Commercial Break² 0.9.1 or newer") {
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
            Setup.open(this, Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "TV settings")
        })
        list.addView(item("Help", "The remote's buttons, and your old home screen") { help() })

        // With five items the version and the hint under them are below the screen's edge, and
        // Android only scrolls to what has the focus: so the last item, once focused, takes the
        // panel to its end, where those two lines are.
        val items = (0 until list.childCount).map { list.getChildAt(it) }.filter { it.isFocusable }
        items.lastOrNull()?.let { last ->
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
        (items.firstOrNull { it.tag == focusedItem } ?: items.firstOrNull())?.requestFocus()
    }

    /** A panel over Settings (which is dimmed once already). */
    private fun panel() = SidePanel(this, dim = false)

    /** Home screen's list, the focus on its [focus]th item (where it was, after a switch). */
    private fun homeScreen(focus: Int) {
        val rows = HomeRowsChoice.Row.values().mapIndexed { index, row ->
            val on = HomeRowsChoice.on(this, row)
            val about = when (row) {
                HomeRowsChoice.Row.CONTINUE_WATCHING -> "Everyone who uses this TV can see it"
                HomeRowsChoice.Row.NOW_PLAYING -> "Music and video playing in the background"
                HomeRowsChoice.Row.TV_SHORTCUTS -> "Wi-Fi, sound and other TV settings"
            }
            SidePanel.Item("${row.title}: ${if (on) "On" else "Off"}", about) {
                HomeRowsChoice.set(this, row, !on)
                homeScreen(index)
            }
        }
        val hidden = hiddenThings().size
        panel().show("Home screen", null, false, rows + listOf(
            SidePanel.Item("Hidden apps and services", if (hidden == 0) "Nothing is hidden" else "$hidden hidden") { showHidden() },
            SidePanel.Item("Put it back to how it started", "Favorites, order, hidden apps and rows") { confirmReset() },
        ), focus = focus)
    }

    /**
     * Hidden apps, to show again, and the Commercial Break² services removed from Favorites, to
     * add back. Before CB²'s first-time setup the chosen services show at the front of Favorites
     * without being added (spec 5.3), so only the ones the user removed count then.
     */
    private fun hiddenThings(): List<SidePanel.Item> {
        val hidden = Apps.hidden(this)
        val apps = Apps.installed(this).filter { it.packageName in hidden }.map { tile ->
            SidePanel.Item(tile.label, "Show on home screen") {
                Apps.setHidden(this, tile.packageName, false)
                toast("${tile.label} is back on the home screen.")
                showHidden()
            }
        }
        val cb2 = Apps.cb2(this)
        val declined = Apps.declinedServices(this)
        val services = Apps.servicesNotInFavorites(this, cb2.chosen).filter { cb2.setUp || it.key in declined }.map { tile ->
            SidePanel.Item(tile.label, "Add it to Favorites") {
                Apps.setFavorite(this, tile.key, true)
                toast("${tile.label} added to Favorites, at the end of the row.")
                showHidden()
            }
        }
        return apps + services
    }

    /** [hiddenThings]' list, or Home screen's again once there's nothing left in it. */
    private fun showHidden() {
        val things = hiddenThings()
        if (things.isEmpty()) return homeScreen(HomeRowsChoice.Row.values().size)
        panel().show("Hidden apps and services", null, false, things, onBack = { homeScreen(HomeRowsChoice.Row.values().size) })
    }

    private fun confirmReset() {
        val back = { homeScreen(HomeRowsChoice.Row.values().size + 1) }
        panel().show("Put it back to how it started", null, false, listOf(
            SidePanel.Item("Cancel") { back() },
            SidePanel.Item("Put it back") {
                Apps.reset(this)
                HomeRowsChoice.reset(this)
                toast("The home screen is how it started.")
                build()
            },
        ), onBack = back, text = "Your favorites, the order of your apps, hidden apps and the row switches go back to " +
            "how they started. No app is removed.")
    }

    private fun help() {
        panel().show("Help", null, false, listOf(
            SidePanel.Item("Go back to my old home screen") { oldHome() },
            SidePanel.Item("Close") {},
        ), text = "Hold Select on a tile for its options.\n\nHold Back on the home screen for the TV's settings.\n\n" +
            "Press Home to return to the first favorite. Where this isn't your home screen, Home opens the TV's own " +
            "and you open the launcher like any app.")
    }

    /** The TV's home app screen where there is one; elsewhere, how to get the old one by uninstalling. */
    private fun oldHome() {
        val settings = Setup.homeSettings(this)
        if (settings != null && Setup.open(this, settings, "the home app setting")) return
        panel().show("Go back to my old home screen", null, false, listOf(SidePanel.Item("OK") {}),
            text = "This TV has no setting that changes its home screen. To stop using this one, uninstall Commercial " +
                "Break Launcher in the TV's settings, under Apps. The TV's own home screen stays as it was.")
    }

    /** A focusable line with a title and a smaller description under it. */
    private fun item(title: String, description: String, onClick: () -> Unit): View =
        SidePanel.item(this, title, description) {
            focusedItem = title
            onClick()
        }.apply { tag = title }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private fun dp(value: Int) = SidePanel.dp(this, value)
}
