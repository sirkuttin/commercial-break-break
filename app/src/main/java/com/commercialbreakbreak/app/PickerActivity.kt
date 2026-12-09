package com.commercialbreakbreak.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * The app's one home-screen tile: a row of services to open. Each service opens in its own task
 * (see Tiles.kt), so switching back to one returns to it as it was left. On first launch it asks
 * which services to show (see [TvSetup]).
 */
class PickerActivity : Activity() {

    private lateinit var gamepad: Gamepad
    private lateinit var content: FrameLayout
    private lateinit var hints: ButtonHints
    private val cards = mutableMapOf<String, View>()
    private var tileWidth = TILE_WIDTH // dp: smaller with five tiles shown
    /** Services added since the user last chose (see [ServiceChoice.tvNew]), as the picker opened. */
    private val newTiles by lazy { ServiceChoice.tvNew(this) }
    private val prefs by lazy { ServiceChoice.tvPrefs(this) }
    private var held = false // select is held down past a long press
    private var replaying = false // a key made from controller input is being handled (see replay)
    private var setup: TvSetup? = null // choosing services (first run, or "Choose services")
    private var updateSlot: FrameLayout? = null // where the "Update available" bar goes (see showUpdate)
    private lateinit var root: FrameLayout
    private var menu: View? = null // a service's sheet (see showMenu)
    private var menuTile: Tile? = null // whose it is
    private var hintLine: View? = null // the line under the tiles, hidden while a sheet is up

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The picker is the TV's way in: TVs show only it, not the phone icons.
        if (Device.isTv(this)) Device.hidePhoneIcons(this)
        // A controller's A/B and stick act as the remote's select/Back and D-pad here too, the same
        // way as in the services (the virtual controller adb uses has no fallback keys of its own).
        gamepad = Gamepad(null) { replay(it) }

        content = FrameLayout(this).apply { clipChildren = false }
        // The controller's card, corner prompt and guide are drawn over the picker (see ButtonHints).
        hints = ButtonHints(this) { dispatchKeyEvent(it) }.apply {
            controllerSettings = { openControllerSettings() }
            report = { ReportActivity.open(this@PickerActivity) }
        }
        root =FrameLayout(this).apply {
            setBackgroundColor(Look.BACKGROUND)
            addView(content)
            addView(hints, ButtonHints.overlayParams())
        }
        setContentView(root)

        if (ServiceChoice.tvFirstRun(this) || previewFirstRun()) showSetup(firstRun = true) else showPicker()
    }

    /**
     * Debug builds only: `--ez first_run true` shows the first-run steps on an install that is
     * already set up (to check them without clearing the app's data). Finishing them saves the
     * choice as usual.
     */
    private fun previewFirstRun() =
        applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0 && intent.getBooleanExtra("first_run", false)

    /** What had the focus as another screen or dialog came over the picker (see [onResume]). */
    private var focusedWhenLeft: View? = null
    /** The service opened last as the picker was left: another one since means a service was used (see [restoreFocus]). */
    private var lastWhenLeft: String? = null

    override fun onPause() {
        super.onPause()
        focusedWhenLeft = currentFocus
        lastWhenLeft = prefs.getString(ServiceChoice.LAST, null)
    }

    // The "New" badges have been seen once the picker is left (a service opened, Home).
    override fun onStop() {
        super.onStop()
        if (newTiles.isNotEmpty()) ServiceChoice.tvNewSeen(this)
    }

    override fun onResume() {
        super.onResume()
        noted = 0
        notedStick = false
        if (setup == null && menu == null) restoreFocus()
        Updates.onOpen(this) { showUpdate(it) }
        // After a crash: "Commercial Break² closed unexpectedly. Report it?" (once).
        if (setup == null) ReportActivity.askAfterCrash(this)
    }

    /**
     * Back from a screen or dialog opened here (Check for updates, Controller, a service's Settings):
     * the control that opened it keeps the focus. Up to 0.8 a tile took it every time, so the next
     * A or OK opened a service by accident. Only when nothing usable had it (the first opening, or
     * the control has gone, as the update bar does) does the tile chosen last take it.
     * Coming back from a service opened another way (a home-screen tile, the launcher's row) the
     * focus goes to that service, the one just left, rather than the tile focused before (it came
     * back on YouTube after Paramount+ opened from a tile, seen on the emulator, 9 Dec 2026).
     */
    private fun restoreFocus() {
        val view = focusedWhenLeft
        focusedWhenLeft = null
        val opened = prefs.getString(ServiceChoice.LAST, null) != lastWhenLeft
        if (view == null || opened || !usable(view)) return focusLast()
        if (view.isFocused) return
        if (view.isInTouchMode) view.requestFocusFromTouch() else view.requestFocus()
    }

    /** True if [view] is still on screen in the picker (not a sheet that has closed) and can take the focus. */
    private fun usable(view: View): Boolean {
        if (!view.isAttachedToWindow || !view.isShown || !view.isFocusable || !view.isEnabled) return false
        var parent = view.parent
        while (parent is View) {
            if (parent === content) return true
            parent = parent.parent
        }
        return false
    }

    /** The "Update available" bar (see [Updates]) goes above the tiles, where D-pad Up reaches it. */
    private fun showUpdate(bar: View) {
        val slot = updateSlot?.takeIf { setup == null } ?: return
        slot.removeAllViews()
        slot.addView(bar, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    /**
     * Start on the service opened last (also when coming back from one). In touch mode (left on by
     * something else on the device) the tiles can't take the focus, so it is left first.
     */
    private fun focusLast() {
        val card = cards[prefs.getString(ServiceChoice.LAST, null)] ?: cards.values.firstOrNull() ?: return
        if (card.isInTouchMode) card.requestFocusFromTouch() else card.requestFocus()
    }

    private fun showPicker() {
        setup = null
        content.removeAllViews()
        cards.clear()
        val screen = FrameLayout(this).apply {
            setPadding(dp(Look.SAFE_SIDE), dp(Look.SAFE_TOP), dp(Look.SAFE_SIDE), dp(Look.SAFE_TOP))
            clipChildren = false
            clipToPadding = false
        }
        val choose = Look.button(this, "Choose services", primary = false) { showSetup(firstRun = false) }
            .apply { id = View.generateViewId() }
        val check = Look.button(this, "Check for updates", primary = false) { Updates.checkNow(this) }
            .apply { id = View.generateViewId() }
        // The app's Controller settings (see ControllerSettings): button hints, the card, the button style.
        val controller = Look.button(this, "Controller", primary = false) { openControllerSettings() }
            .apply { id = View.generateViewId() }
        // "Report a problem" (see ReportActivity): what went wrong, with the app's log, only on Send.
        val report = Look.button(this, "Report a problem", primary = false) { ReportActivity.open(this) }
            .apply { id = View.generateViewId() }
        val buttons = listOf(choose, check, controller, report)
        // The ends of the row stay put (Right from the last button found the nearest tile up there).
        report.nextFocusRightId = report.id
        choose.nextFocusLeftId = choose.id

        val shown = ServiceChoice.tvChosen(this)
        // Gaps that keep four tiles inside the safe area; fewer get more room.
        val gap = if (shown.size >= 4) 16 else 24
        // Five tiles (and their gaps) fit the same 864 dp only smaller.
        tileWidth = if (shown.size >= 5) 156 else TILE_WIDTH
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false // the focused tile grows past its slot
            clipToPadding = false
        }
        shown.forEachIndexed { i, tile ->
            // Up from the buttons returns to the tile focused last.
            val card = card(tile) { tileView -> buttons.forEach { it.nextFocusUpId = tileView.id } }
            card.id = View.generateViewId()
            card.setOnClickListener { open(tile) }
            cards[tile.id] = card
            row.addView(card, LinearLayout.LayoutParams(dp(tileWidth + 2 * RING), LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { if (i > 0) marginStart = dp(gap - 2 * RING) })
        }
        // The remote's line; with a controller, the same with its buttons (see ButtonHints.PICKER_LINE).
        val hint = ButtonHints.pickerLine(PickerHintLine(this))
        hintLine = hint
        val slot = FrameLayout(this)
        updateSlot = slot

        screen.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            addView(Look.brand(context), params(top = 2))
            addView(slot, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)).apply { topMargin = dp(16) })
            addView(row, params(top = 30))
            addView(hint, params(top = 22).apply { marginStart = dp(RING) })
        })
        screen.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            buttons.forEachIndexed { i, button -> addView(button, params().apply { if (i > 0) marginStart = dp(16) }) }
        }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START))
        // Down from a tile goes to the button nearest it across the screen (up to 0.8.1 always to
        // "Choose services", so Down from the third of four tiles jumped far to the left). Set once
        // the screen is laid out, and again whenever it changes (another screen size, the update bar).
        val tileCards = shown.mapNotNull { cards[it.id] }
        screen.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val buttonCenters = buttons.map { centerX(screen, it) }
            for (card in tileCards) card.nextFocusDownId = buttons[nearest(centerX(screen, card), buttonCenters)].id
        }
        content.addView(screen, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        hints.setScreen(ButtonHints.pickerScreen())
        focusLast()
    }

    /**
     * "Which services do you use?" (see [TvSetup]): on first launch with a welcome and the
     * home-screen tiles step, from the picker's "Choose services" (or Y, or Menu) the checklist alone.
     */
    private fun showSetup(firstRun: Boolean) {
        updateSlot = null
        cards.clear()
        setup = TvSetup(this, content, hints, firstRun) { showPicker() }.also { it.start() }
    }

    /**
     * A service's sheet, from holding OK (or A) on its tile: its Settings screen, or add its own tile to
     * the home screen (a short press opens the service). Back or Cancel closes it. The tiles behind
     * can't take the focus meanwhile.
     */
    private fun showMenu(tile: Tile) {
        closeMenu()
        val card = cards[tile.id] ?: return
        val options = listOf(
            option("Settings") {
                closeMenu()
                startActivity(ModsActivity.intent(this, tile.id))
            },
            option("Add tile to home screen") { closeMenu(); TvSetup.pinTiles(this, listOf(tile)) },
            option("Cancel") { closeMenu() },
        )
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = Look.rounded(Look.SHEET, Look.dpf(context, 14f), dp(1), Color.rgb(0x44, 0x44, 0x44))
            elevation = dp(16).toFloat()
            addView(Look.text(context, tile.name, 18f, bold = true).apply { setPadding(dp(4), dp(2), dp(4), dp(2)) })
            for (option in options) {
                addView(option, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40)).apply { topMargin = dp(6) })
            }
        }
        val overlay = FrameLayout(this).apply {
            isClickable = true // touches don't reach the tiles behind
            addView(sheet, FrameLayout.LayoutParams(dp(SHEET_WIDTH), FrameLayout.LayoutParams.WRAP_CONTENT))
        }
        // Under the tile, over the line of hints (hidden meanwhile) and above the buttons, lined up
        // with the tile inside the safe area: beside it, it covered the next tiles and cut the line.
        val at = IntArray(2).also { card.getLocationInWindow(it) }
        val from = IntArray(2).also { root.getLocationInWindow(it) }
        val left = at[0] - from[0]
        val bottom = at[1] - from[1] + (card.height * card.scaleY).toInt()
        val side = dp(Look.SAFE_SIDE)
        val x = left.coerceIn(side, (root.width - side - dp(SHEET_WIDTH)).coerceAtLeast(side))
        val y = (bottom + dp(6)).coerceAtMost(root.height - dp(SHEET_HEIGHT) - dp(8))
        (sheet.layoutParams as FrameLayout.LayoutParams).setMargins(x, y, 0, 0)
        hintLine?.visibility = View.INVISIBLE
        content.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        root.addView(overlay, root.indexOfChild(hints))
        menu = overlay
        menuTile = tile
        hints.setScreen(ButtonHints.menuScreen(tile.name))
        options.first().requestFocus()
    }

    private fun closeMenu() {
        val overlay = menu ?: return
        menu = null
        root.removeView(overlay)
        hintLine?.visibility = View.VISIBLE
        content.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        if (setup == null) {
            hints.setScreen(ButtonHints.pickerScreen())
            menuTile?.let { cards[it.id] }?.requestFocus() ?: focusLast()
        }
    }

    /** An option in a service's sheet: a white outline when focused. */
    private fun option(label: String, onClick: () -> Unit) = Look.text(this, label, 18f).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), 0, dp(14), 0)
        isFocusable = true
        isClickable = true
        val radius = Look.dpf(context, 10f)
        val idle = Look.rounded(Look.SHEET_OPTION, radius, dp(3), Color.TRANSPARENT)
        val lit = Look.rounded(Look.SHEET_OPTION, radius, dp(3), Color.WHITE)
        background = idle
        setOnFocusChangeListener { v, on -> v.background = if (on) lit else idle }
        setOnClickListener { onClick() }
    }

    /** A service's tile in the picker: its picture and name; focus rings the picture and grows it. */
    private fun card(tile: Tile, focused: (View) -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        isFocusable = true
        isClickable = true
        clipChildren = false
        contentDescription = tile.name
        val picture = ImageView(context).apply {
            setImageResource(tile.picture)
            scaleType = ImageView.ScaleType.FIT_XY
            Look.roundCorners(this, Look.dpf(context, 8f))
        }
        // The ring sits 2 dp outside the picture, so the frame is that much (and its width) bigger.
        val frame = FrameLayout(context).apply {
            setPadding(dp(RING), dp(RING), dp(RING), dp(RING))
            addView(picture, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        addView(frame, LinearLayout.LayoutParams(dp(tileWidth + 2 * RING), dp(tileWidth * 9 / 16 + 2 * RING)))
        // The name, and for a service added since the user last chose "New" beside it until the
        // picker is left (on the picture it covered part of Prime Video's logo).
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(Look.text(context, tile.name, 18f).apply { typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) })
            if (tile.id in newTiles) addView(Look.newBadge(context), LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
        }, params(top = 0).apply { marginStart = dp(RING) })
        val ring = Look.rounded(Color.TRANSPARENT, Look.dpf(context, 13f), dp(4), Color.WHITE)
        setOnFocusChangeListener { v, on ->
            frame.background = if (on) ring else null
            if (on) focused(v)
            translationZ = if (on) dp(8).toFloat() else 0f
            animate().scaleX(if (on) 1.08f else 1f).scaleY(if (on) 1.08f else 1f).setDuration(150).start()
        }
    }

    private fun params(top: Int = 0) = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        .apply { topMargin = dp(top) }

    private fun openControllerSettings() = startActivity(ControllerSettings.intent(this))

    private fun open(tile: Tile) {
        prefs.edit().putString(ServiceChoice.LAST, tile.id).putBoolean(ServiceChoice.SET_UP, true).apply()
        startActivity(Intent(this, tile.activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /**
     * Sends a key made from controller input through the usual handling, as the remote's. An arrow
     * nothing took moves the focus here (see [Gamepad.moveFocus]): handed to the activity directly,
     * it never reaches the window's own focus handling, so the controller's D-pad and stick did
     * nothing in the picker.
     */
    private fun replay(event: KeyEvent): Boolean {
        replaying = true
        try {
            if (dispatchKeyEvent(event)) return true
            if (event.action == KeyEvent.ACTION_DOWN && currentFocus == null && setup == null && menu == null && event.keyCode in arrows) {
                focusLast()
                return true
            }
            return Gamepad.moveFocus(this, event)
        } finally {
            replaying = false
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!replaying) note(event)
        // A service leaves on the first Back, so the rest of a held Back (its repeats, its release)
        // arrives here: it must not close the setup or a sheet, or take the picker away again.
        if (event.keyCode == KeyEvent.KEYCODE_BACK && pressedBefore(event.downTime, focusedAt)) return true
        // The system's own key for a D-pad push the hat already made (see Gamepad.duplicate).
        if (!replaying && gamepad.duplicate(event)) return true
        if (!replaying && hints.onKey(event)) return true
        // An arrow with nothing focused (the window got its focus late, or touch mode kept the tiles
        // from taking it): the tile chosen last takes it, rather than the key doing nothing.
        if (!replaying && event.keyCode in arrows && currentFocus == null && setup == null && menu == null) {
            if (event.action == KeyEvent.ACTION_DOWN) focusLast()
            return true
        }
        gamepad.translate(event)?.let { return replay(it) }
        if (menu != null) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) closeMenu()
                return true
            }
            if (event.keyCode == KeyEvent.KEYCODE_BUTTON_Y || event.keyCode == KeyEvent.KEYCODE_MENU) return true
            if (event.keyCode !in selectKeys || !held) return super.dispatchKeyEvent(event)
        }
        val choosing = setup
        // Y on a controller, or a remote's Menu key, opens the checklist of services.
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_Y || event.keyCode == KeyEvent.KEYCODE_MENU) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled && choosing == null) showSetup(firstRun = false)
            return true
        }
        if (choosing != null) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) choosing.back()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
        // Holding select (or A) opens the focused service's sheet (see showMenu). Taken from the key's long-press
        // event rather than a long-click listener so a held key is handled the same way however it
        // arrives; its release then reaches the sheet as cancelled, so it doesn't also choose its first item.
        if (event.keyCode in selectKeys) {
            if (event.action == KeyEvent.ACTION_DOWN && event.isLongPress) {
                held = true
                tiles.firstOrNull { cards[it.id]?.isFocused == true }?.let { showMenu(it) }
                return true
            }
            if (held) {
                if (event.action == KeyEvent.ACTION_UP) {
                    held = false
                    super.dispatchKeyEvent(KeyEvent.changeFlags(event, event.flags or KeyEvent.FLAG_CANCELED))
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        note(event)
        if (hints.onMotion(event)) return true
        return gamepad.onMotion(event) || super.dispatchGenericMotionEvent(event)
    }

    private var focusedAt = 0L // uptime when the window last took the focus (see dispatchKeyEvent)

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) focusedAt = SystemClock.uptimeMillis()
        // Once the window can take keys, a tile is focused (and shows it), however the picker opened;
        // only when nothing usable has the focus, so a button that opened a dialog keeps it.
        if (hasFocus && currentFocus?.let { usable(it) } != true && setup == null && menu == null) focusLast()
        Cb2Log.i(TAG, "window focus $hasFocus, focused ${currentFocus?.contentDescription ?: currentFocus?.javaClass?.simpleName}, touch mode ${window.decorView.isInTouchMode}")
        if (!hasFocus) gamepad.release()
    }

    // ---- The first input of each opening, for the log (what a controller sends differs by device) ----

    private var noted = 0
    private var notedStick = false

    private fun note(event: KeyEvent) {
        if (noted >= NOTE_MAX) return
        noted++
        Cb2Log.i(TAG, "key ${KeyEvent.keyCodeToString(event.keyCode)} ${if (event.action == KeyEvent.ACTION_DOWN) "down" else "up"}" +
            " repeat ${event.repeatCount} source 0x${Integer.toHexString(event.source)} device ${event.deviceId}" +
            " flags 0x${Integer.toHexString(event.flags)}, focused ${currentFocus?.contentDescription ?: currentFocus?.javaClass?.simpleName}")
    }

    private fun note(event: MotionEvent) {
        if (noted >= NOTE_MAX) return
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val pushed = hatX != 0f || hatY != 0f || abs(event.getAxisValue(MotionEvent.AXIS_X)) >= 0.5f || abs(event.getAxisValue(MotionEvent.AXIS_Y)) >= 0.5f
        // Stick drift arrives all the time: only its first event, then pushes.
        if (!pushed && notedStick) return
        notedStick = true
        noted++
        Cb2Log.i(TAG, "motion source 0x${Integer.toHexString(event.source)} device ${event.deviceId} hat $hatX,$hatY" +
            " stick ${event.getAxisValue(MotionEvent.AXIS_X)},${event.getAxisValue(MotionEvent.AXIS_Y)}")
    }

    /** [view]'s horizontal middle in [screen], as laid out (a focused tile's growth doesn't move it). */
    private fun centerX(screen: ViewGroup, view: View): Int {
        val box = Rect(0, 0, view.width, view.height)
        screen.offsetDescendantRectToMyCoords(view, box)
        return box.centerX()
    }

    private fun dp(value: Int): Int = Look.dp(this, value)

    companion object {
        /** Which of [centers] (the bottom buttons' middles) is nearest [x] (a tile's middle); the first on a tie. */
        fun nearest(x: Int, centers: List<Int>): Int = centers.indices.minBy { abs(centers[it] - x) }

        /**
         * True if a key pressed at [downTime] (the same for its repeats and its release) went down
         * before the window took the focus at [focusedAt]: it belongs to the screen the picker came over.
         */
        fun pressedBefore(downTime: Long, focusedAt: Long): Boolean = downTime < focusedAt

        private const val TAG = "CB2picker"
        /** Input events logged per opening (see note). */
        const val NOTE_MAX = 40
        val arrows = setOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)
        val selectKeys = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)
        // dp; the pictures are 16:9. Four tiles and their gaps fit the 864 dp between the safe area's sides.
        const val TILE_WIDTH = 200
        const val RING = 6 // dp: the focus ring (4) and its gap to the picture (2)
        const val SHEET_WIDTH = 300
        const val SHEET_HEIGHT = 182 // dp, about: its name and three 40 dp options, between the tiles and the buttons
    }
}
