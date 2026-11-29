package com.commercialbreakbreak.app

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * The app's one home-screen tile: a row of services to open. Each service opens in its own task
 * (see Tiles.kt), so switching back to one returns to it as it was left. On first launch it asks
 * which services to show (see [showSetup]).
 */
class PickerActivity : Activity() {

    private lateinit var gamepad: Gamepad
    private lateinit var content: FrameLayout
    private lateinit var hints: ButtonHints
    private val cards = mutableMapOf<String, View>()
    private val prefs by lazy { getSharedPreferences("picker", MODE_PRIVATE) }
    private var held = false // select is held down past a long press
    private var replaying = false // a key made from controller input is being handled (see replay)
    private var setup = false // the "which services" checklist is showing
    private var pickerTitle: View? = null // the picker's title (see showUpdate)
    private lateinit var root: FrameLayout
    private var menu: View? = null // a service's menu (see showMenu)
    private var menuTile: Tile? = null // whose it is

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The picker is the TV's way in: TVs show only it, not the phone icons.
        if (Device.isTv(this)) Device.hidePhoneIcons(this)
        // A controller's A/B and stick act as the remote's select/Back and D-pad here too, the same
        // way as in the services (the virtual controller adb uses has no fallback keys of its own).
        gamepad = Gamepad(null) { replay(it) }

        // The bottom is kept free for the controller's button hints, so they never cover a button.
        content = FrameLayout(this).apply { setPadding(0, 0, 0, dp(72)) }
        hints = ButtonHints(this)
        root = FrameLayout(this).apply {
            setBackgroundColor(BACKGROUND)
            addView(content)
            addView(hints, ButtonHints.overlayParams(context))
        }
        setContentView(root)

        // Asked once, on a fresh install. Installs from before this question existed have a service
        // opened last and keep showing every service, as they did.
        if (!prefs.getBoolean(SET_UP, false) && !prefs.contains(SERVICES) && !prefs.contains(LAST)) {
            showSetup(firstRun = true)
        } else {
            showPicker()
        }
    }

    override fun onResume() {
        super.onResume()
        if (!setup) focusLast()
        Updates.onOpen(this) { showUpdate(it) }
    }

    /**
     * The "Update available" bar (see [Updates]) takes the title's place: the one free space on a
     * TV screen, where D-pad Up from the cards reaches it. The title is back once the bar goes.
     */
    private fun showUpdate(bar: View) {
        val title = pickerTitle?.takeIf { !setup } ?: return
        val column = title.parent as? ViewGroup ?: return
        title.visibility = View.GONE
        column.addView(bar, column.indexOfChild(title), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = (title.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin })
        bar.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                title.visibility = View.VISIBLE
            }
        })
    }

    /** Start on the service opened last (also when coming back from one). */
    private fun focusLast() {
        (cards[prefs.getString(LAST, null)] ?: cards.values.firstOrNull())?.requestFocus()
    }

    /** The services the user chose to see (all of them until they choose). */
    private fun chosen(): List<Tile> {
        val ids = prefs.getStringSet(SERVICES, null) ?: return tiles
        return tiles.filter { it.id in ids }.ifEmpty { tiles }
    }

    private fun showPicker() {
        setup = false
        content.removeAllViews()
        cards.clear()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false // the focused card grows past its slot
        }
        for (tile in chosen()) {
            val card = card(tile, null)
            card.setOnClickListener { open(tile) }
            cards[tile.id] = card
            row.addView(card, cardParams())
        }
        val hint = text("Hold OK on a service for its mods, or to add its own tile to the home screen", 16f, DIM_TEXT)
        val choose = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(button("Choose services") { showSetup(firstRun = false) })
            addView(button("Check for updates") { Updates.checkNow(this@PickerActivity) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { marginStart = dp(24) })
        }
        val heading = title(applicationInfo.loadLabel(packageManager))
        pickerTitle = heading
        content.addView(column(
            heading to 48,
            row to 48,
            hint to 20,
            choose to 0,
        ), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        hints.setHints(pickerHints)
        focusLast()
    }

    /**
     * "Which services do you use?": a checklist of the services, after which the picker shows only
     * those, and optionally a home-screen tile for each. Back keeps things as they were (all services
     * on first launch). Shown on first launch and from the picker's "Choose services" (or Y, or Menu).
     */
    private fun showSetup(firstRun: Boolean) {
        setup = true
        content.removeAllViews()
        cards.clear()
        val picked = chosen().map { it.id }.toMutableSet()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false
        }
        val setupCards = tiles.map { tile ->
            val check = check()
            card(tile, check).also { card ->
                fun mark() {
                    val on = tile.id in picked
                    check.visibility = if (on) View.VISIBLE else View.INVISIBLE
                    // Only the picture dims, so the focus outline stays bright on an unticked card.
                    card.findViewWithTag<ImageView>(PICTURE).imageAlpha = if (on) 255 else 90
                }
                mark()
                card.setOnClickListener {
                    if (!picked.remove(tile.id)) picked.add(tile.id)
                    mark()
                }
                row.addView(card, cardParams())
            }
        }
        fun done(pinTiles: Boolean) {
            if (picked.isEmpty()) {
                Toast.makeText(this, "Choose at least one service", Toast.LENGTH_SHORT).show()
                return
            }
            prefs.edit().putStringSet(SERVICES, picked.toSet()).putBoolean(SET_UP, true).apply()
            if (pinTiles) pin(tiles.filter { it.id in picked })
            showPicker()
        }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(button("Done") { done(pinTiles = false) })
            if (pinSupported()) {
                addView(button("Done, and add their tiles to the home screen") { done(pinTiles = true) },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { marginStart = dp(24) })
            }
        }
        val note = if (pinSupported()) {
            "Press OK to tick or untick a service. Change this any time with Choose services in the picker."
        } else {
            "Press OK to tick or untick a service. This home screen can't add a tile for each service."
        }
        content.addView(column(
            title("Which services do you use?") to 12,
            text(if (firstRun) "Commercial Break² will show only these." else "The picker will show only these.", 18f, DIM_TEXT) to 36,
            row to 36,
            buttons to 20,
            text(note, 16f, DIM_TEXT) to 0,
        ), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        hints.setHints(listOf(
            ButtonHints.Hint(listOf("A"), "Tick / untick"),
            ButtonHints.Hint(listOf("B"), if (firstRun) "Skip" else "Cancel"),
        ))
        backFromSetup = {
            // Skipping on first launch keeps every service and doesn't ask again.
            if (firstRun) prefs.edit().putBoolean(SET_UP, true).apply()
            showPicker()
        }
        setupCards.first().requestFocus()
    }

    private var backFromSetup: () -> Unit = {}

    /**
     * A service's menu, from holding OK (or A) on its card: open it, its Mods screen, or add its own
     * tile to the home screen. Back closes it. The cards behind can't take the focus meanwhile.
     */
    private fun showMenu(tile: Tile) {
        closeMenu()
        val buttons = listOfNotNull(
            button("Open ${tile.name}") { closeMenu(); open(tile) },
            button("Mods") {
                closeMenu()
                startActivity(Intent(this, ModsActivity::class.java).putExtra(ModsActivity.SERVICE, tile.id))
            },
            if (pinSupported()) button("Add its tile to the home screen") { closeMenu(); pin(listOf(tile)) } else null,
        )
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(title(tile.name), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(24) })
            for (button in buttons) {
                addView(button, LinearLayout.LayoutParams(dp(360), LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(12) })
            }
        }
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(0xE6, 0x10, 0x10, 0x16))
            isClickable = true // touches don't reach the cards behind
            addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        content.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        root.addView(overlay, root.indexOfChild(hints))
        menu = overlay
        menuTile = tile
        hints.setHints(listOf(ButtonHints.Hint(listOf("A"), "Select"), ButtonHints.Hint(listOf("B"), "Close")))
        buttons.first().requestFocus()
    }

    private fun closeMenu() {
        val overlay = menu ?: return
        menu = null
        root.removeView(overlay)
        content.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        if (!setup) {
            hints.setHints(pickerHints)
            menuTile?.let { cards[it.id] }?.requestFocus() ?: focusLast()
        }
    }

    /** A service's card: its picture (with [badge] in a corner, if any) and name. */
    private fun card(tile: Tile, badge: View?): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        isFocusable = true
        isClickable = true
        contentDescription = tile.name
        val picture = ImageView(context).apply {
            setImageResource(tile.picture)
            scaleType = ImageView.ScaleType.FIT_XY
            setPadding(dp(OUTLINE), dp(OUTLINE), dp(OUTLINE), dp(OUTLINE))
            tag = PICTURE
        }
        val name = TextView(context).apply {
            text = tile.name
            setTextColor(DIM_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            gravity = Gravity.CENTER
        }
        val frame = FrameLayout(context).apply {
            addView(picture, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            badge?.let {
                // Bottom left: the one corner every picture leaves empty (CB² is bottom right).
                addView(it, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.BOTTOM or Gravity.START)
                    .apply { setMargins(dp(10), 0, 0, dp(10)) })
            }
        }
        addView(frame, LinearLayout.LayoutParams(dp(TILE_WIDTH + 2 * OUTLINE), dp(TILE_WIDTH * 9 / 16 + 2 * OUTLINE)))
        addView(name, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(16) })

        // Focus: the card grows and its picture gets a white outline, readable from the couch.
        val outline = GradientDrawable().apply {
            setStroke(dp(OUTLINE), Color.WHITE)
            cornerRadius = dp(6).toFloat()
        }
        setOnFocusChangeListener { _, focused ->
            picture.background = if (focused) outline else null
            name.setTextColor(if (focused) Color.WHITE else DIM_TEXT)
            animate().scaleX(if (focused) 1.12f else 1f).scaleY(if (focused) 1.12f else 1f).setDuration(150).start()
        }
    }

    /** The tick on a chosen service's card in the checklist. */
    private fun check() = TextView(this).apply {
        text = "✓"
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.rgb(0x3C, 0xA8, 0x45))
            setStroke(dp(2), Color.WHITE)
        }
    }

    /** A focusable text button: grey, turning white when focused. */
    private fun button(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        gravity = Gravity.CENTER
        isFocusable = true
        isClickable = true
        setPadding(dp(28), dp(12), dp(28), dp(12))
        val idle = GradientDrawable().apply { setColor(Color.rgb(0x2A, 0x2A, 0x34)); cornerRadius = dp(24).toFloat() }
        val focused = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(24).toFloat() }
        fun style(on: Boolean) {
            background = if (on) focused else idle
            setTextColor(if (on) BACKGROUND else Color.WHITE)
        }
        style(false)
        setOnFocusChangeListener { _, on -> style(on) }
        setOnClickListener { onClick() }
    }

    private fun title(label: CharSequence) = text(label, 40f, Color.WHITE).apply { typeface = Typeface.DEFAULT_BOLD }

    private fun text(label: CharSequence, size: Float, color: Int) = TextView(this).apply {
        text = label
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        gravity = Gravity.CENTER
    }

    /** Views stacked in the middle of the screen, each with the given space (dp) below it. */
    private fun column(vararg views: Pair<View, Int>) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        clipChildren = false
        for ((view, below) in views) {
            val width = if (view is TextView && !view.isFocusable) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT
            addView(view, LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(below) })
        }
    }

    private fun cardParams() = LinearLayout.LayoutParams(dp(TILE_WIDTH + 2 * OUTLINE), LinearLayout.LayoutParams.WRAP_CONTENT)
        .apply { setMargins(dp(16), 0, dp(16), 0) }

    private fun pinSupported() = getSystemService(ShortcutManager::class.java).isRequestPinShortcutSupported

    /**
     * Asks the launcher for a home-screen shortcut straight to each service. Projectivy adds them to
     * its "Shortcuts" row without asking (other launchers may ask first, or ignore the request); the
     * app keeps its one tile, so this is how someone gets a tile per service they use.
     */
    private fun pin(services: List<Tile>) {
        val shortcuts = getSystemService(ShortcutManager::class.java)
        val added = services.filter { tile ->
            val label = label(tile)
            // A shortcut the app disabled can't be pinned again until it is re-enabled.
            shortcuts.enableShortcuts(listOf(tile.id))
            shortcuts.isRequestPinShortcutSupported && shortcuts.requestPinShortcut(
                ShortcutInfo.Builder(this, tile.id)
                    .setShortLabel(label)
                    .setIcon(Icon.createWithResource(this, tile.picture))
                    .setIntent(Intent(Intent.ACTION_MAIN).setClass(this, tile.activity))
                    .build(),
                null,
            )
        }
        Toast.makeText(
            this,
            if (added.isNotEmpty()) "Added ${added.joinToString { label(it) }} to the home screen" else "This home screen can't add shortcuts",
            Toast.LENGTH_LONG,
        ).show()
    }

    private fun label(tile: Tile): CharSequence =
        packageManager.getActivityInfo(ComponentName(this, tile.activity), 0).loadLabel(packageManager)

    private fun open(tile: Tile) {
        prefs.edit().putString(LAST, tile.id).putBoolean(SET_UP, true).apply()
        startActivity(Intent(this, tile.activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Sends a key made from controller input through the usual handling, as the remote's. */
    private fun replay(event: KeyEvent): Boolean {
        replaying = true
        try {
            return dispatchKeyEvent(event)
        } finally {
            replaying = false
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!replaying) hints.onKey(event)
        gamepad.translate(event)?.let { return replay(it) }
        if (menu != null) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) closeMenu()
                return true
            }
            if (event.keyCode == KeyEvent.KEYCODE_BUTTON_Y || event.keyCode == KeyEvent.KEYCODE_MENU) return true
            if (event.keyCode !in selectKeys || !held) return super.dispatchKeyEvent(event)
        }
        // Y on a controller, or a remote's Menu key, opens the checklist of services.
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_Y || event.keyCode == KeyEvent.KEYCODE_MENU) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled && !setup) showSetup(firstRun = false)
            return true
        }
        if (setup) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) backFromSetup()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
        // Holding select (or A) opens the focused service's menu (see showMenu). Taken from the key's long-press
        // event rather than a long-click listener so a held key is handled the same way however it
        // arrives; its release then reaches the menu as cancelled, so it doesn't also choose its first item.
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
        hints.onMotion(event)
        return gamepad.onMotion(event) || super.dispatchGenericMotionEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) gamepad.release()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val LAST = "last"
        /** The services to show (a set of ids); absent means all. */
        const val SERVICES = "services"
        /** The first-launch question was answered or skipped. */
        const val SET_UP = "set_up"
        const val PICTURE = "picture"
        val pickerHints = listOf(
            ButtonHints.Hint(listOf("A"), "Open"),
            ButtonHints.Hint(listOf("B"), "Exit"),
            ButtonHints.Hint(listOf("A"), "Mods, add tile", hold = true),
            ButtonHints.Hint(listOf("Y"), "Choose services"),
        )
        val selectKeys = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)
        // dp; the pictures are 16:9. Sized so four cards and their gaps fit a 960 dp wide TV screen.
        const val TILE_WIDTH = 192
        const val OUTLINE = 4 // dp
        val BACKGROUND = Color.rgb(0x10, 0x10, 0x16)
        val DIM_TEXT = Color.rgb(0xB0, 0xB0, 0xB8)
    }
}
