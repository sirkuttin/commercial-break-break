package com.commercialbreakbreak.launcher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * All apps, from the top bar's All apps button: every app, in a grid, in three sections (home-screen
 * spec 5.10): TV apps (the ones you installed, then the ones that came with the TV), games, and
 * phone apps (apps with only a phone-style launcher entry, drawn smaller as icons). Apps hidden
 * from the home screen are here too, dimmed, so they can be shown again. Holding Select on one
 * opens its menu ([AppMenu.showInAllApps]). The focused app's name shows next to the title. Back
 * returns to the home screen.
 */
class AllAppsActivity : Activity() {

    private lateinit var views: TileViews
    private lateinit var menu: AppMenu
    private lateinit var grid: LinearLayout
    private lateinit var name: TextView
    private var shown: List<String> = emptyList()

    private val packagesChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        views = TileViews(this)
        menu = AppMenu(this, views) { focus -> refresh(force = true, focus = focus) }
        name = TextView(this).apply {
            setTextColor(Color.WHITE)
            alpha = 0.8f
            textSize = 20f
            maxLines = 1
            setPadding(views.dp(24), 0, 0, 0)
        }
        grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // The focused tile grows past its place: draw it whole, also at the edges.
            clipChildren = false
            clipToPadding = false
            setPadding(views.dp(MARGIN), 0, views.dp(MARGIN), views.dp(32))
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Look.BACKGROUND)
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(views.dp(MARGIN), views.dp(32), views.dp(MARGIN), views.dp(8))
                addView(TextView(context).apply {
                    text = "All apps"
                    setTextColor(Color.WHITE)
                    textSize = 28f
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(name)
            })
            addView(TileViews.Page(context, views.dp(24)).apply {
                isFillViewport = true
                clipToPadding = false
                addView(grid)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        })
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(packagesChanged, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        refresh()
    }

    override fun onStop() {
        unregisterReceiver(packagesChanged)
        super.onStop()
    }

    private fun refresh(force: Boolean = false, focus: String? = null) {
        val hidden = Apps.hidden(this)
        val apps = Apps.installed(this)
        val key = apps.map { it.key + "|" + it.label + "|" + (it.packageName in hidden) } + Apps.favorites(this)
        if (key == shown && !force) return
        val focused = focus ?: currentFocus?.tag as? String
        shown = key
        grid.removeAllViews()

        // Five banners across (about the home screen's size), or eight phone icons, filling the screen's width (each tile has a gap after it).
        val across = resources.configuration.screenWidthDp - 2 * MARGIN
        val bannerWidth = views.dp((across - 5 * GAP) / 5)
        val iconWidth = views.dp((across - 8 * GAP) / 8)
        val tv = apps.filter { it.tv && !it.game }
        val mine = tv.filter { !it.system }
        val cameWithTv = tv.filter { it.system }
        val games = apps.filter { it.tv && it.game }
        val phone = apps.filter { !it.tv }
        val banner = { tile: Tile -> card(tile, tile.packageName in hidden) { named -> views.card(tile, bannerWidth, menu(tile, hidden), named) } }
        if (tv.isNotEmpty()) heading("Apps")
        lines(mine, 5, banner)
        if (cameWithTv.isNotEmpty()) {
            grid.addView(TextView(this).apply {
                text = "Came with the TV"
                setTextColor(Look.SUBTITLE)
                textSize = 13f
                setPadding(0, views.dp(if (mine.isEmpty()) 0 else 12), 0, views.dp(4))
            })
        }
        lines(cameWithTv, 5, banner)
        if (games.isNotEmpty()) heading("Games")
        lines(games, 5, banner)
        if (phone.isNotEmpty()) heading("Phone apps")
        lines(phone, 8) { tile ->
            card(tile, tile.packageName in hidden) { named ->
                views.iconCard(tile.icon, tile.label, tile.key, iconWidth, iconWidth, menu(tile, hidden), named) {
                    views.launch(tile.intent, tile.label)
                }
            }
        }

        val again = focused?.let { grid.findViewWithTag<View>(it) }
        (again ?: firstFocusable())?.requestFocus()
    }

    private fun menu(tile: Tile, hidden: Set<String>): () -> Unit = { menu.showInAllApps(tile, tile.packageName in hidden) }

    /**
     * [tile]'s card, made by [make] with its focus listener. A hidden app's (home-screen spec 5.9)
     * is dimmed to 35% with a "Hidden" pill in its bottom-right corner, and its name says so.
     */
    private fun card(tile: Tile, hidden: Boolean, make: ((Boolean) -> Unit) -> View): View {
        if (!hidden) return make(named(tile.label))
        val card = make(named("${tile.label} (hidden from the home screen)")) as FrameLayout
        card.getChildAt(0).alpha = 0.35f
        card.contentDescription = "${tile.label}, hidden from the home screen"
        card.addView(TextView(this).apply {
            text = "Hidden"
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO // the card's description says it
            setTextColor(Color.WHITE)
            textSize = 11f
            setPadding(views.dp(8), views.dp(2), views.dp(8), views.dp(2))
            background = GradientDrawable().apply { setColor(Color.BLACK); cornerRadius = views.dp(10).toFloat() }
        }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, views.dp(6), views.dp(6)) })
        return card
    }

    private fun heading(title: String) {
        grid.addView(TextView(this).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, views.dp(16), 0, views.dp(8))
        })
    }

    /** [tiles] in rows of [across]. */
    private fun lines(tiles: List<Tile>, across: Int, card: (Tile) -> View) {
        tiles.chunked(across).forEach { line ->
            grid.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                // Its padding would otherwise clip the focused tile as it grows.
                clipChildren = false
                clipToPadding = false
                setPadding(0, views.dp(GAP / 2), 0, views.dp(GAP / 2))
                line.forEach { addView(card(it)) }
            })
        }
    }

    private fun firstFocusable(): View? = grid.getFocusables(View.FOCUS_FORWARD).firstOrNull()

    private fun named(label: String): (Boolean) -> Unit = { hasFocus ->
        if (hasFocus) name.text = label else if (name.text == label) name.text = ""
    }

    private companion object {
        const val MARGIN = 48
        const val GAP = 16
    }
}
