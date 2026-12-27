package com.commercialbreakbreak.launcher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

/**
 * The home screen, design D (docs/design/home-screen-spec.md): a page that scrolls up and down,
 * with the top bar ([TopBar]) and then rows, each shown only when it has tiles: the rows from
 * [HomeRows.top] (Now playing), Favorites (Commercial Break²'s services, added by themselves, and
 * the apps the user added), Apps (in [Apps.appsRowOrder]: its own order until the user moves an
 * app, then theirs; ending with an All apps tile), then the rows from [HomeRows.bottom] (TV
 * shortcuts). Favorites and Apps can be arranged: a tile's menu has Move ([startMove]). The focused tile's name shows above it, on its row's title line. Rebuilt
 * when apps are installed, removed or updated, after a change from a tile's menu, and when a
 * [HomeRow] says its tiles changed.
 *
 * Moving around is done here rather than by Android's focus search, which picks oddly between rows
 * of different tile sizes: Left and Right stay in the row and stop at its ends; Up and Down go to
 * the tile in the next row whose centre is nearest, and from the first row up to the message bar's
 * buttons ([MessageBar], while it shows some) and on to the top bar; Down goes back the same way. Rows
 * slide sideways only as far as the focused tile needs; the page stays at the top while the
 * focused tile fits, otherwise it puts the row's tiles 246 dp down (spec section 4). While a video
 * plays in the corner ([CornerWindow]), a row level with it slides on until the focused tile is
 * left of it.
 *
 * Where the focus lands: back from an app, on the tile that opened it (it never moved); Home
 * while the home screen shows, the first time it shows after the screen went off, and Back, on
 * the first tile of the first row under Now playing (the first favorite; with no favorites, the
 * first app), the page at the top. It never lands on the message bar or Now playing by itself
 * (spec 4 and 7.7). When a tile goes, the focus takes the one that took its place (or the one
 * before); when its whole row goes, the same place in the row below. Holding Back opens the TV's Settings panel (on the Shield its
 * first item is "Sleep now").
 *
 * Favorites also holds the two tiles of [Cb2Tiles]: Get Commercial Break² while it isn't
 * installed (Select installs it), and, greyed, any favorite service Commercial Break² no longer has
 * (spec 5.3); before Commercial Break²'s first-time choice, its services show at the front without
 * being added. The Commercial Break² flows (install, setup, updates, failures: spec section 7) are
 * [Cb2Flows]'. While the TV has no internet, the message bar says so (spec 7.5).
 */
class HomeActivity : Activity() {

    private lateinit var views: TileViews
    private lateinit var menu: AppMenu
    private lateinit var topBar: TopBar
    private lateinit var messageBar: MessageBar
    private lateinit var cb2Tiles: Cb2Tiles
    private lateinit var flows: Cb2Flows
    private lateinit var header: FrameLayout // the top bar and message bar, above the first row
    private lateinit var content: LinearLayout
    private lateinit var page: HomePage
    private lateinit var topRows: List<HomeRow>
    private lateinit var middleRows: List<HomeRow>
    private lateinit var bottomRows: List<HomeRow>
    private var lines: List<HomeLine> = emptyList() // the rows on screen, top to bottom
    private var shown: List<String>? = null // the tiles on screen, to rebuild only on a change
    private var favoriteShown: List<String> = emptyList() // the favorites on screen (Apps.moveFavorite)
    private var appKeys: List<String> = emptyList() // the Apps row's tiles as on screen (Apps.moveApp)
    private var moving: Moving? = null // the tile being moved, and in which row
    private var firstTile: View? = null // the first tile under Now playing, where Home and Back go
    private var slept = false // the screen went off since the home screen last showed
    private var backDown = false // Back was pressed here (not in the app that just closed)
    private var backHeld = false // Back is held and the Settings panel opened
    private var rebuilding = false // the rows are being rebuilt: focus changes meanwhile mean nothing
    private var settleAfterLayout: Boolean? = null // place the page once laid out (true: smoothly)
    private var held: Refresh? = null // coming to the front: what to refresh once a frame is drawn

    /** A [refresh] put off until the screen shows (see [holdRefresh]). */
    private class Refresh(val wanted: Boolean, val force: Boolean, val focus: String?)

    private val packagesChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refresh()
    }

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            slept = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) Setup.showOnFirstStart(this) // before anything is saved
        views = TileViews(this)
        menu = AppMenu(this, views) { focus -> refresh(force = true, focus = focus) }
        topBar = TopBar(this, views)
        messageBar = MessageBar(this, views)
        cb2Tiles = Cb2Tiles(this, views)
        flows = Cb2Flows(this, views, messageBar, cb2Tiles) { focus -> refresh(force = focus != null, focus = focus) }
        Hints.debugReset(this, intent) // debug builds only: --es hint_reset true
        if (debugExtras(intent)) Toast.makeText(this, "Commercial Break² test settings changed", Toast.LENGTH_SHORT).show()
        // The bar's buttons are going while focused: the focus goes down to the first row.
        messageBar.focusLeaving = {
            val from = currentFocus
            val to = lines.firstOrNull()?.tiles.orEmpty().let { if (from != null) nearest(it, from) else it.firstOrNull() }
            if (to != null) to.requestFocus() else focusFirst()
        }
        topBar.online = { online -> showOnline(online) }
        topRows = HomeRows.top(this)
        middleRows = HomeRows.middle(this)
        bottomRows = HomeRows.bottom(this)
        (topRows + middleRows + bottomRows).forEach { row -> row.changed = { runOnUiThread { refresh(force = true) } } }

        // The top bar scrolls away with the page; the first row title is 100 dp down, or 135 while
        // the message bar shows (it sits in this header and needs the room, see
        // HomeSizes.FIRST_TITLE). So the bar appearing or going moves the rows by 35 dp:
        // [headerChanged] resizes the header, and the page is placed again once it's laid out
        // (settle and pageFor read the rows' live places, never a fixed 135).
        header = FrameLayout(this).apply {
            clipChildren = false
            addView(topBar.view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
            addView(messageBar.view, MessageBar.place(views))
        }
        messageBar.visibilityChanged = { headerChanged() }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(0, 0, 0, views.dp(HomeSizes.PAGE_END))
            addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, views.dp(HomeSizes.firstTitle(false))))
        }
        page = HomePage(this).apply { addView(content) }
        // Whatever moved the focus (the D-pad, a rebuild, Home), the row and page follow it.
        page.viewTreeObserver.addOnGlobalFocusChangeListener { _, now ->
            if (!rebuilding && now != null) settle(now, animate = true)
        }
        page.viewTreeObserver.addOnGlobalLayoutListener {
            val animate = settleAfterLayout ?: return@addOnGlobalLayoutListener
            settleAfterLayout = null
            currentFocus?.let { settle(it, animate) }
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Look.BACKGROUND)
            addView(page)
        })
        // Registered for the activity's whole life: the screen goes off while another app shows.
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    override fun onDestroy() {
        unregisterReceiver(screenOff)
        flows.destroy()
        super.onDestroy()
    }

    /**
     * Coming to the front, the screen is drawn first as it was, and refreshed right after. Building
     * the rows takes the better part of a second on a TV, and a video going into its corner window
     * can't wait for it: Android 14 on the onn 4K Pro gives the whole move 3 seconds from the Home
     * press, about 2 of them its animation, which starts when this screen has drawn. Later than
     * that it takes the window for a leftover and removes it ("remove staled PiP task", 2026-12-27);
     * a newly opened film, whose Now playing card has the rows rebuilt, ran into it.
     */
    private fun holdRefresh() {
        if (held != null) return
        held = Refresh(wanted = false, force = false, focus = null)
        // The next frame, then what comes after it.
        page.postOnAnimation {
            page.post {
                val put = held
                held = null
                if (put != null && put.wanted && !isDestroyed) refresh(put.force, put.focus)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        holdRefresh()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        registerReceiver(packagesChanged, filter)
        topBar.start()
        (topRows + middleRows + bottomRows).forEach { it.start() }
        flows.start()
        if (slept) {
            slept = false
            focusFirst()
        }
    }

    /**
     * All apps and Settings may have changed favorites or hidden apps meanwhile. On resume, not
     * start: Settings is a panel over the home screen, which doesn't stop behind it.
     */
    override fun onResume() {
        super.onResume()
        refresh()
        flows.resume()
    }

    override fun onPause() {
        flows.pause()
        super.onPause()
    }

    /** Commercial Break²'s setup came back (see [Cb2Flows.setupResult]). */
    @Deprecated("Activity Result APIs are AndroidX; plain views here")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        if (!flows.setupResult(requestCode, resultCode)) super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onStop() {
        unregisterReceiver(packagesChanged)
        topBar.stop()
        (topRows + middleRows + bottomRows).forEach { it.stop() }
        flows.stop()
        endMove()
        backDown = false
        super.onStop()
    }

    /** The debug builds' test extras for CB²'s and the launcher's own updates (both read, whichever the intent has). */
    private fun debugExtras(intent: Intent): Boolean {
        val cb2 = Cb2Updates.debugExtras(this, intent)
        val launcher = LauncherUpdates.debugExtras(this, intent)
        return cb2 || launcher
    }

    /** Home while the home screen is showing: back to the first favorite, the page at the top. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Hints.debugReset(this, intent) // debug builds only: --es hint_reset true
        if (debugExtras(intent)) {
            Toast.makeText(this, "Commercial Break² test settings changed", Toast.LENGTH_SHORT).show()
            refresh(force = true)
        }
        // Settings' Get Commercial Break²: Settings closed; the install starts here.
        if (intent.action == Cb2Flows.ACTION_GET_CB2) {
            flows.getSelected()
            return
        }
        if (Intent.ACTION_MAIN == intent.action && hasWindowFocus()) {
            endMove()
            focusFirst()
        }
    }

    /**
     * The D-pad moves the focus as described above. Back: while a tile is being moved, ends the
     * move; held, opens the TV's Settings panel; pressed, goes to the first tile under Now
     * playing (if the focus isn't there already). While moving, Left and Right move the tile in
     * its row (a favorite in Favorites, an app in Apps, saving that row's order) and Select ends
     * the move.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val moving = this.moving
        if (moving != null) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        val by = if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
                        val moved = if (moving.row == APPS) Apps.moveApp(this, moving.key, by, appKeys)
                            else Apps.moveFavorite(this, moving.key, by, favoriteShown)
                        if (moved) refresh(force = true, focus = moving.key)
                    }
                    return true
                }
                KeyEvent.KEYCODE_BACK, in TileViews.SELECT_KEYS -> {
                    if (event.action == KeyEvent.ACTION_UP) endMove()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> return true
            }
        }
        if (event.keyCode in ARROWS && event.action == KeyEvent.ACTION_DOWN && navigate(event.keyCode)) return true
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        when {
            event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && !event.isLongPress -> {
                backDown = true
                backHeld = false
            }
            event.action == KeyEvent.ACTION_DOWN && !backHeld -> {
                backHeld = true
                views.launch(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), "TV settings")
            }
            // Only a press that started here: an app closing on Back leaves its release to us.
            event.action == KeyEvent.ACTION_UP -> {
                if (backDown && !backHeld && !event.isCanceled && currentFocus != firstTile) focusFirst()
                backDown = false
            }
        }
        return true
    }

    /**
     * Moves the focus for an arrow key; false leaves it to Android (Left and Right in the top bar,
     * which has its own ends). Top to bottom: the top bar, the message bar's buttons (while it
     * shows some; Left and Right move between them and stop at the ends), then the rows.
     */
    private fun navigate(keyCode: Int): Boolean {
        val focused = currentFocus
        val bar = topBar.buttons
        val message = messageBar.buttons
        val inBar = focused != null && focused in bar
        val inMessage = focused != null && focused in message
        val at = lines.indexOfFirst { focused in it.tiles }
        if (focused == null || (!inBar && !inMessage && at < 0)) {
            focusFirst()
            return true
        }
        val firstRow = lines.firstOrNull()?.tiles.orEmpty()
        val next = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (inBar) return false
                val tiles = if (inMessage) message else lines[at].tiles
                tiles.getOrNull(tiles.indexOf(focused) + if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
            }
            KeyEvent.KEYCODE_DPAD_UP -> when {
                inBar -> null
                inMessage -> nearest(bar, focused)
                at == 0 -> nearest(message.ifEmpty { bar }, focused)
                else -> nearest(lines[at - 1].tiles, focused)
            }
            else -> when {
                inBar -> nearest(message.ifEmpty { firstRow }, focused)
                inMessage -> nearest(firstRow, focused)
                else -> nearest(lines.getOrNull(at + 1)?.tiles.orEmpty(), focused)
            }
        }
        next?.requestFocus()
        return true
    }

    /** The one of [candidates] whose centre is horizontally nearest [from]'s, as on screen now. */
    private fun nearest(candidates: List<View>, from: View): View? {
        val x = centre(from)
        return candidates.minByOrNull { abs(centre(it) - x) }
    }

    private fun centre(view: View): Float {
        val at = IntArray(2)
        view.getLocationOnScreen(at)
        return at[0] + view.width * view.scaleX / 2 // the location is the grown tile's corner
    }

    /**
     * The message bar appeared or went: the header above the rows takes the height it needs (135
     * dp with the bar, 100 without), and the page is placed again, without sliding, once laid
     * out, so the focused row stays where [pageFor] puts it.
     */
    private fun headerChanged() {
        val height = views.dp(HomeSizes.firstTitle(messageBar.current != null))
        if (header.layoutParams.height == height) return
        header.layoutParams = header.layoutParams.apply { this.height = height }
        settleAfterLayout = settleAfterLayout ?: false
    }

    /** The row and the page follow [focused]: the row slides to show it, the page to show the row. */
    private fun settle(focused: View, animate: Boolean) {
        if (page.isLayoutRequested) {
            // Sizes and places are about to change: wait for them.
            settleAfterLayout = (settleAfterLayout ?: false) || animate
            return
        }
        if (focused in topBar.buttons || focused in messageBar.buttons) {
            page.slideTo(0, animate)
            return
        }
        val line = lines.firstOrNull { focused in it.tiles } ?: return
        val scroll = pageFor(line)
        // Is the corner video beside this row, with the page where it's going?
        val corner = cornerWindow()
        val top = line.tilesTop - scroll
        val grow = line.row.height / 20
        line.row.limit = HomeLayout.tileLimit(page.width, views.dp(HomeSizes.MARGIN),
            corner?.takeIf { it.level(top - grow, top + line.row.height + grow) }, focused.width,
            views.dp(CornerWindow.CLEARANCE))
        line.nameLimit = corner?.takeIf { it.level(top - views.dp(HomeSizes.TITLE_SPACE), top - grow) }
            ?.let { it.left - views.dp(CornerWindow.CLEARANCE) }
        line.row.reveal(focused, animate)
        line.placeName(focused)
        page.slideTo(scroll, animate)
    }

    /** The area a video in the corner covers, or null while none does (as far as Now playing knows). */
    private fun cornerWindow(): Area? {
        if (topRows.none { it is NowPlayingRow && it.cornerVideo }) return null
        val screen = resources.displayMetrics
        return HomeLayout.windowArea(screen.widthPixels, screen.heightPixels, views.dp(CornerWindow.WIDTH),
            views.dp(CornerWindow.HEIGHT), views.dp(CornerWindow.RIGHT), views.dp(CornerWindow.BOTTOM))
    }

    /**
     * Where the page sits for a focused [line]: at the top while the focused tile, grown, fits on
     * the screen that way; otherwise with the row's tiles 246 dp down (one row showing above, about one
     * below), never past the page's end.
     */
    private fun pageFor(line: HomeLine): Int {
        val height = line.row.height
        return HomeLayout.pageScroll(line.tilesTop, height, height / 20, page.height,
            views.dp(HomeSizes.FOCUSED_ROW), page.most)
    }

    private fun refresh(force: Boolean = false, focus: String? = null) {
        held?.let {
            held = Refresh(wanted = true, force = it.force || force, focus = focus ?: it.focus)
            return
        }
        val cb2 = Apps.cb2(this)
        val services = cb2.services
        // Commercial Break²'s services join Favorites by themselves (spec 5.3), before it's read:
        // with the agreement, only the ones chosen in CB², once its first-time choice is made.
        if (cb2.setUp) Apps.addNewServices(this, cb2.chosen)
        Apps.rememberServices(this, services)
        flows.updateBar(cb2)
        middleRows.forEach { it.load(cb2) }
        val getCb2 = !cb2.installed
        // Before CB²'s first-time choice (agreement, set_up = 0): its services show at the front of
        // Favorites without being added; Select runs its setup first (see Cb2Flows.serviceSelected).
        // Not the ones the user removed: they stay removed (spec 5.3), or Remove would do nothing.
        val declined = Apps.declinedServices(this)
        val provisional = if (cb2.setUp) emptyList()
            else cb2.chosen.filter { it.key !in Apps.favorites(this) && it.key !in declined }
        val hidden = Apps.hidden(this)
        val apps = Apps.appsRowOrder(this, Apps.installed(this).filter { it.packageName !in hidden })
        val byKey = (services + apps).associateBy { it.key }
        // Favorite services Commercial Break² no longer has (spec 5.3). Only while it has some
        // services: without any it's missing or broken, and then its services simply don't show.
        val dropped = if (services.isEmpty()) emptySet()
            else Apps.favorites(this).filter { Apps.isService(it) && it !in byKey }.toSet()
        val favoriteKeys = Apps.favorites(this).filter { it in byKey || it in dropped }
        val favorites = favoriteKeys.mapNotNull { byKey[it] }
        favoriteShown = favoriteKeys
        val key = listOf("get-cb2|$getCb2", HomeRowsChoice.key(this)) + provisional.map { "new|" + it.key } +
            favoriteKeys.map { k -> byKey[k]?.let { "fav|" + k + "|" + it.label } ?: ("gone|" + k + "|" + Apps.lastLabel(this, k)) } +
            apps.map { "app|" + it.key + "|" + it.label } + middleRows.map { "row|" + it.title + "|" + it.key }
        if (key == shown && !force) return
        shown = key

        // Where the focus is, to put it back on the same tile, or failing that the same place.
        val before = currentFocus
        val old = lines
        val at = old.indexOfFirst { before in it.tiles }
        val index = if (at >= 0) old[at].tiles.indexOf(before) else 0
        val wanted = focus ?: before?.tag as? String

        rebuilding = true
        content.removeViews(1, content.childCount - 1)
        val built = mutableListOf<HomeLine>()
        fun add(key: String, title: String, cards: (HomeLine) -> List<View>) {
            val line = HomeLine(this, views, key, title)
            val tiles = cards(line)
            if (tiles.isEmpty()) return
            line.setTiles(tiles)
            // With a video in the corner, a row may slide on until its last tile is left of it.
            cornerWindow()?.let { line.row.endRoom = resources.displayMetrics.widthPixels - it.left + views.dp(HomeSizes.MARGIN) }
            old.firstOrNull { it.key == key }?.let { line.row.startAt(it.row.target) }
            content.addView(line.view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            built += line
        }
        val banner = views.dp(HomeSizes.BANNER_WIDTH)
        topRows.forEach { row -> add(TOP + row.title, row.title) { line -> row.cards(views) { line.named(it) } } }

        // Favorites: "Get Commercial Break²" first while it isn't installed (Select installs it, spec
        // 7.1), or CB²'s services before its first-time choice, then the favorites.
        add(FAVORITES, "Favorites") { line ->
            val (status, progress) = flows.getStatus()
            val get = if (!getCb2) emptyList() else listOf(
                // No name above it: the tile says it, and the row's caption keeps the title line.
                cb2Tiles.get(GET_CB2, banner, status, progress, line.named("")) { flows.getSelected() })
            val fresh = provisional.map { tile ->
                views.card(tile, banner, null, line.named(tile.label)) { flows.serviceSelected(tile) }
            }
            get + fresh + favoriteKeys.map { key ->
                val tile = byKey[key]
                if (tile != null) {
                    val click = if (tile.service) ({ flows.serviceSelected(tile) }) else null
                    views.card(tile, banner, { menu.show(tile, favorites) { startMove(tile, FAVORITES) } }, line.named(tile.label), click)
                } else {
                    val label = Apps.lastLabel(this, key) ?: "A Commercial Break² service"
                    cb2Tiles.dropped(key, label, Apps.lastBanner(this, key), banner, line.named(label)) {
                        droppedPanel(key, label, favoriteKeys)
                    }
                }
            }
        }

        // Continue watching, from Commercial Break² (spec 5.4): only while it has something.
        middleRows.forEach { row -> add("middle|" + row.title, row.title) { line -> row.cards(views) { line.named(it) } } }

        // Apps: TV apps as banners, phone apps as squares with their icon, then All apps (which
        // has no menu, so it can't be moved and stays last). Every app can be moved (spec 5.5).
        appKeys = apps.map { it.key }
        add(APPS, "Apps") { line ->
            val square = views.dp(HomeSizes.SQUARE)
            apps.map { tile ->
                val held = { menu.show(tile, apps) { startMove(tile, APPS) } }
                if (tile.tv) {
                    views.card(tile, banner, held, line.named(tile.label))
                } else {
                    views.iconCard(tile.icon, tile.label, tile.key, square, square, held,
                        line.named(tile.label), iconSize = views.dp(48)) { views.launch(tile.intent, tile.label) }
                }
            } + allAppsTile(line)
        }
        bottomRows.forEach { row -> add("bottom|" + row.title, row.title) { line -> row.cards(views) { line.named(it) } } }

        lines = built
        // Home and Back go to the first row under Now playing: Favorites, or with none, Apps (7.7).
        firstTile = built.firstOrNull { !it.key.startsWith(TOP) }?.tiles?.firstOrNull()
        rebuilding = false

        // The tile being moved, found again in its own row only (the same app may be in the other
        // one), and told to TileViews before it takes the focus, so its outline is drawn yellow.
        val movingTile = moving?.let { m -> built.firstOrNull { it.key == m.row }?.tiles?.firstOrNull { it.tag == m.key } }
        views.moving = movingTile
        if (moving != null && movingTile == null) moving = null // gone from its row (uninstalled, hidden)

        val again = when {
            movingTile != null -> movingTile
            // Before the first rows, Android puts the focus on the top bar by itself: not kept.
            old.isNotEmpty() && before != null && (before in topBar.buttons || before in messageBar.buttons) -> before
            at >= 0 -> sameTile(old, at, index, wanted)
            wanted != null -> built.flatMap { it.tiles }.firstOrNull { it.tag == wanted }
            else -> null
        }
        if (again != null) again.requestFocus() else focusFirst()
        // Placed at once, without sliding: the screen was just rebuilt.
        settleAfterLayout = false
        movingTile?.let { views.outline(it, true) }
    }

    /**
     * Where the focus goes after a rebuild, when it was on the [index]th tile of [old]'s [at]th
     * row: the tile with the [wanted] key in the same row; or the tile that took its place there
     * (the one before it, if it was the last); or, if the row went, the same place in the row
     * below (above, if it was the last).
     */
    private fun sameTile(old: List<HomeLine>, at: Int, index: Int, wanted: String?): View? {
        val keys = old.map { it.key }
        val line = (listOf(keys[at]) + keys.drop(at + 1) + keys.take(at).reversed())
            .firstNotNullOfOrNull { key -> lines.firstOrNull { it.key == key } } ?: return null
        if (line.key == keys[at]) line.tiles.firstOrNull { wanted != null && it.tag == wanted }?.let { return it }
        return line.tiles.getOrNull(index.coerceAtMost(line.tiles.lastIndex))
    }

    /**
     * The panel Select opens on a favorite service Commercial Break² no longer has (spec 5.3):
     * Remove from favorites (the focus then goes to the tile after it in [around], the
     * favorites' keys, or the one before) or Keep it for now.
     */
    private fun droppedPanel(key: String, label: String, around: List<String>) {
        val at = around.indexOf(key)
        val neighbour = around.getOrNull(at + 1) ?: around.getOrNull(at - 1)
        SidePanel(this).show(label, Apps.lastBanner(this, key), true, listOf(
            SidePanel.Item("Remove from favorites") {
                Apps.setFavorite(this, key, false)
                refresh(force = true, focus = neighbour)
                Toast.makeText(this, "$label removed from Favorites.", Toast.LENGTH_LONG).show()
            },
            SidePanel.Item("Keep it for now") {},
        ), text = "Commercial Break² doesn't have this service any more. It may have been removed in an update.")
    }

    /**
     * No internet (spec 7.5): the top bar's symbol is already red and crossed out; the message bar
     * (trouble) says so, with Network settings, and goes by itself when the network is back.
     */
    private fun showOnline(online: Boolean) {
        if (online) {
            messageBar.hide(OFFLINE)
            return
        }
        messageBar.show(MessageBar.Message(MessageBar.Kind.TROUBLE, R.drawable.ic_wifi_off,
            "No internet. Streaming services won't load until the TV is back online.",
            buttons = listOf("Network settings" to { openNetworkSettings() }), key = OFFLINE))
    }

    /** The TV's Wi-Fi settings, or where it has none answering that, its settings. */
    private fun openNetworkSettings() {
        val wifi = Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val intent = if (wifi.resolveActivity(packageManager) != null) wifi
            else Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        views.launch(intent, "Network settings")
    }

    /** The tile at the end of Apps that opens All apps: dark, with a dashed outline. No menu. */
    private fun allAppsTile(line: HomeLine): View {
        val face = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(ImageView(context).apply { setImageResource(R.drawable.ic_apps); alpha = 0.87f },
                LinearLayout.LayoutParams(views.dp(28), views.dp(28)))
            addView(TextView(context).apply {
                text = "All apps"
                setTextColor(Color.rgb(0xdd, 0xdd, 0xdd))
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(0, views.dp(5), 0, 0)
            })
        }
        return views.frame(face, ALL_APPS, views.dp(HomeSizes.BANNER_WIDTH), views.dp(HomeSizes.SQUARE), null,
            line.named("All apps")) {
            startActivity(Intent(this, AllAppsActivity::class.java))
        }.apply {
            contentDescription = "All apps"
            (background as GradientDrawable).apply {
                setColor(Color.rgb(0x23, 0x23, 0x28))
                setStroke(views.dp(1), Color.rgb(0x4a, 0x4a, 0x52), views.dp(5).toFloat(), views.dp(3).toFloat())
            }
        }
    }

    /** A tile being moved: its key, and the row it's moved in ([FAVORITES] or [APPS]). */
    private class Moving(val key: String, val row: String)

    /**
     * Starts moving a tile in its [row] (Favorites or Apps): Left and Right move it, Select or
     * Back ends the move. Only that row's tile is outlined and moved, even when the app is in
     * both rows.
     */
    private fun startMove(tile: Tile, row: String) {
        moving = Moving(tile.key, row)
        refresh(force = true, focus = tile.key)
        Toast.makeText(this, "Moving ${tile.label}: Left and Right to move it, Select when it's in place", Toast.LENGTH_LONG).show()
    }

    private fun endMove() {
        moving = null
        val tile = views.moving ?: return
        views.moving = null
        views.outline(tile, tile.hasFocus())
    }

    /** The page and every row back to their start, the focus on the first tile under Now playing. */
    private fun focusFirst() {
        lines.forEach { it.row.slideTo(0, animate = false) }
        page.slideTo(0, animate = false)
        firstTile?.requestFocus()
    }

    private companion object {
        const val TOP = "top|" // the keys of the rows above Favorites (Now playing)
        const val FAVORITES = "favorites"
        const val APPS = "apps"
        const val GET_CB2 = "get-cb2"
        const val ALL_APPS = "all-apps"
        const val OFFLINE = "offline" // the message bar's no-internet message
        val ARROWS = setOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN)
    }
}
