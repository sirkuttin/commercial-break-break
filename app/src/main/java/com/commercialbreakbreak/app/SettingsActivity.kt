package com.commercialbreakbreak.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * "Commercial Break² settings": the app's one public way into its settings, for launchers and the
 * system (the manifest's exported alias `SettingsEntry`, with the actions [ACTION_SETTINGS] and
 * `android.intent.action.APPLICATION_PREFERENCES`; see docs/development.md, For launchers).
 *
 * On a TV it is one list in the Settings screens' look ([ModsActivity]): each chosen service's
 * Settings, Controller settings, Choose services (the picker's checklist, shown here), Share what I
 * watch with the launcher (on or off, see [ContinueWatching.shared]), Check for
 * updates (its window has Get beta versions), Report a problem, and the version at the foot. Up and
 * Down move, OK opens, Back leaves: back to whoever opened it, since it has a task of its own. It
 * never shows the picker, also on a fresh install.
 *
 * On a phone the Commercial Break² hub ([PhoneHomeActivity]) is this screen already, so it opens
 * the hub and closes.
 *
 * What it is given is never acted on, except one optional extra, [EXTRA_SERVICE]: a service's id,
 * which opens that service's Settings straight away (Back then returns to the caller). Only the ids
 * of the services this device has (and "controller" on a TV) are taken; anything else is ignored,
 * as are the intent's data and every other extra.
 */
class SettingsActivity : Activity() {

    private lateinit var gamepad: Gamepad
    private lateinit var hints: ButtonHints
    /** Holds the list, or the "Which services do you use?" checklist while it is open. */
    private lateinit var content: FrameLayout
    private var scroll: ScrollView? = null
    /** The focusable rows in order, for Up and Down. */
    private val rows = mutableListOf<View>()
    /** "Choose services", while open (see [TvSetup]). */
    private var setup: TvSetup? = null
    private var replaying = false
    /** The row that had the focus as another screen came over this one (see [onResume]). */
    private var focusedWhenLeft: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val tv = Device.isTv(this)
        // A phone only passes the launch on (to the hub, or a service's Settings): nothing to draw.
        if (!tv) setTheme(android.R.style.Theme_NoDisplay)
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && jump(tv, intent)) return
        if (!tv) {
            // The phone's version of this screen is the hub.
            startActivity(Intent(this, PhoneHomeActivity::class.java))
            finish()
            return
        }
        // Opened before the picker ever was (a launcher's settings button): the TV keeps its one tile.
        Device.hidePhoneIcons(this)
        gamepad = Gamepad(null) { replay(it) }
        content = FrameLayout(this).apply { clipChildren = false }
        hints = ButtonHints(this) { dispatchKeyEvent(it) }.apply {
            controllerSettings = { startActivity(ControllerSettings.intent(this@SettingsActivity)) }
            report = { ReportActivity.open(this@SettingsActivity) }
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Look.BACKGROUND)
            addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(hints, ButtonHints.overlayParams())
        })
        render(null)
    }

    /**
     * Opened again while it is open (singleTask): the list as it is, or, if the new launch names a
     * service, that service's Settings in its place, as at a first launch. Whatever else it carries
     * is ignored.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (::content.isInitialized) jump(true, intent)
    }

    /**
     * The optional [EXTRA_SERVICE]: that service's Settings straight away, in this task, and this
     * screen closes so Back returns to the caller. False (show the list) when there is none or it
     * isn't a service of this device.
     */
    private fun jump(tv: Boolean, intent: Intent): Boolean {
        val service = serviceOf(intent, tv) ?: return false
        if (tv) Device.hidePhoneIcons(this)
        startActivity(ModsActivity.intent(this, service))
        finish()
        return true
    }

    override fun onPause() {
        super.onPause()
        if (::content.isInitialized) focusedWhenLeft = rows.firstOrNull { it.isFocused }?.tag as? String
    }

    override fun onResume() {
        super.onResume()
        if (!::content.isInitialized || setup != null) return
        // The chosen services or the version may have changed meanwhile (an update, Choose services).
        render(focusedWhenLeft)
        focusedWhenLeft = null
        // No "Update available" bar here (the picker and Check for updates have it).
        ReportActivity.askAfterCrash(this)
    }

    private fun dp(value: Int) = Look.dp(this, value)

    // ---- The list -------------------------------------------------------------------------------

    /** Draws the list afresh, the focus on the row tagged [focus] (else the first). */
    private fun render(focus: String?) {
        setup = null
        content.removeAllViews()
        rows.clear()
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(Look.SAFE_TOP))
            clipToPadding = false // the focused row grows into it; clipped, it lost its left and right edges
        }
        for (tile in ServiceChoice.tvChosen(this)) {
            body.addView(row("service.${tile.id}", "${tile.name} settings", "What Commercial Break² changes in ${tile.name}", chevron = true) {
                startActivity(ModsActivity.intent(this, tile.id))
            }, rowParams())
        }
        body.addView(row(CONTROLLER, "Controller settings", "Button hints, the controller card and the button style", chevron = true) {
            startActivity(ControllerSettings.intent(this))
        }, rowParams(top = 10))
        body.addView(row(CHOOSE, "Choose services", "Which services the picker shows") { chooseServices() }, rowParams())
        val shared = ContinueWatching.shared(this)
        body.addView(row(SHARE, "Share what I watch with the launcher",
            if (shared) "Its Continue watching row lists your titles" else "Its Continue watching row gets nothing",
            value = if (shared) "On" else "Off") {
            ContinueWatching.setShared(this, !shared)
            render(SHARE)
        }, rowParams())
        body.addView(row(UPDATES, "Check for updates", "Looks for a new version now. Get beta versions is in its window.") {
            Updates.checkNow(this)
        }, rowParams())
        body.addView(row(REPORT, "Report a problem", "Tell the developer what went wrong; you see what is sent first") {
            ReportActivity.open(this)
        }, rowParams())
        body.addView(Look.text(this, "Version ${Updates.installed(this)}", 14f, Look.DIM).apply {
            setPadding(dp(16), dp(10), dp(16), 0)
        })

        val scroll = ScrollView(this).apply {
            isFocusable = false
            isVerticalScrollBarEnabled = false
            addView(body)
        }
        this.scroll = scroll
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // Its children clipped: rows scrolled up must not draw over the title (the list's own
            // padding leaves room for the focused row's border and growth).
            setPadding(dp(Look.SAFE_SIDE), dp(Look.SAFE_TOP), dp(Look.SAFE_SIDE), 0)
            // The list starts 8 dp into the side padding, and must draw there.
            clipToPadding = false
        }
        column.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(Look.badge(context), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(12) })
            addView(Look.text(context, TITLE, 28f, bold = true).apply { includeFontPadding = false })
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)))
        column.addView(ButtonHints.KeyHint(this, "[OK|A] opens, [BACK|B] goes back.", 16f, Look.DIM),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        // As a service's Settings list: 640 dp wide, the scroll running to the screen's foot.
        column.addView(scroll, LinearLayout.LayoutParams(dp(640 + 16), 0, 1f).apply {
            topMargin = dp(10)
            marginStart = -dp(8)
        })
        content.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        hints.setScreen(ButtonHints.settingsScreen(TITLE))
        val target = rows.firstOrNull { it.tag == focus } ?: rows.firstOrNull()
        target?.let { if (it.isInTouchMode) it.requestFocusFromTouch() else it.requestFocus() }
    }

    /** "Which services do you use?", here rather than in the picker; done or Back, the list again. */
    private fun chooseServices() {
        rows.clear()
        scroll = null
        setup = TvSetup(this, content, hints, firstRun = false) { render(CHOOSE) }.also { it.start() }
    }

    /** A row: its name and line, and a chevron where it opens a list of its own. */
    private fun row(tag: String, title: String, line: String, chevron: Boolean = false, value: String? = null, onClick: () -> Unit) = LinearLayout(this).apply {
        this.tag = tag
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        isFocusable = true
        minimumHeight = dp(62)
        setPadding(dp(16), dp(6), dp(16), dp(6))
        contentDescription = if (value == null) title else "$title, $value"
        Look.styleRow(this, card = true, focused = false)
        setOnFocusChangeListener { v, focused ->
            Look.styleRow(v, card = true, focused = focused)
            if (focused && v == rows.lastOrNull()) scroll?.let { s -> s.post { s.smoothScrollTo(0, s.getChildAt(0)?.height ?: 0) } }
        }
        setOnClickListener { onClick() }
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(Look.text(context, title, 20f, bold = true))
            addView(Look.text(context, line, 15f, Look.DIM).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(3) })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (value != null) addView(Look.text(context, value, 18f, bold = true).apply { setPadding(dp(10), 0, 0, 0) })
        if (chevron) addView(TextView(context).apply {
            text = "›"
            setTextColor(Look.DIM)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            includeFontPadding = false
            setPadding(dp(10), 0, 0, dp(3))
        })
        rows += this
    }

    private fun rowParams(top: Int = 0) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        topMargin = dp(top)
        bottomMargin = dp(6)
    }

    // ---- Keys -----------------------------------------------------------------------------------

    private fun back() {
        val choosing = setup
        if (choosing != null) choosing.back() else finish()
    }

    @Deprecated("Back is taken as a key (see dispatchKeyEvent); this is for a Back that comes otherwise.")
    override fun onBackPressed() = back()

    /**
     * Sends a key made from controller input through the usual handling, as the remote's. In the
     * checklist an arrow nothing took moves the focus (see [Gamepad.moveFocus]).
     */
    private fun replay(event: KeyEvent): Boolean {
        replaying = true
        try {
            if (dispatchKeyEvent(event)) return true
            return Gamepad.moveFocus(this, event)
        } finally {
            replaying = false
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!::content.isInitialized) return super.dispatchKeyEvent(event)
        if (!replaying && gamepad.duplicate(event)) return true
        if (!replaying && hints.onKey(event)) return true
        gamepad.translate(event)?.let { return replay(it) }
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) back()
            return true
        }
        if (setup != null) return super.dispatchKeyEvent(event)
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (event.action == KeyEvent.ACTION_DOWN) move(event.keyCode)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /** Up and Down through the rows (staying at either end); Left and Right do nothing. */
    private fun move(key: Int) {
        val at = rows.indexOfFirst { it.isFocused }
        val next = when (key) {
            KeyEvent.KEYCODE_DPAD_UP -> at - 1
            KeyEvent.KEYCODE_DPAD_DOWN -> at + 1
            else -> return
        }
        rows.getOrNull(next.coerceIn(0, rows.size - 1))?.requestFocus()
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (!::content.isInitialized) return super.dispatchGenericMotionEvent(event)
        if (hints.onMotion(event)) return true
        return gamepad.onMotion(event) || super.dispatchGenericMotionEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!::content.isInitialized) return
        // The window can take keys: a row shows the focus, however the screen was opened.
        if (hasFocus && setup == null && rows.none { it.isFocused }) rows.firstOrNull()?.requestFocus()
        if (!hasFocus) gamepad.release()
    }

    companion object {
        /** The documented action a launcher opens this screen with (also APPLICATION_PREFERENCES). */
        const val ACTION_SETTINGS = "com.commercialbreakbreak.app.action.SETTINGS"
        /** Optional: a service's id ("youtube", ...), to open that service's Settings straight away. */
        const val EXTRA_SERVICE = "service"

        private const val TAG = "CB2settings"
        private const val TITLE = "Commercial Break² settings"
        private const val CONTROLLER = "controller"
        private const val CHOOSE = "choose"
        private const val SHARE = "share"
        private const val UPDATES = "updates"
        private const val REPORT = "report"

        /** The services whose Settings [EXTRA_SERVICE] may name on this device. */
        private fun known(tv: Boolean): List<String> =
            if (tv) tiles.map { it.id } + ControllerSettings.SCREEN else ServiceChoice.phone.map { it.id }

        /**
         * The service [intent]'s [EXTRA_SERVICE] names, if it is one of this device's; else null. An
         * extra of another type, or extras that can't be read (another app's class in them), count
         * as none.
         */
        fun serviceOf(intent: Intent?, tv: Boolean): String? {
            val raw = try {
                intent?.getStringExtra(EXTRA_SERVICE)
            } catch (e: RuntimeException) {
                Cb2Log.w(TAG, "extras ignored: ${e.javaClass.simpleName}")
                null
            }
            return accept(raw, known(tv))
        }

        /** [raw] if it is exactly one of [known] (no case folding, no trimming), else null. */
        fun accept(raw: String?, known: Collection<String>): String? = raw?.takeIf { it in known }
    }
}
