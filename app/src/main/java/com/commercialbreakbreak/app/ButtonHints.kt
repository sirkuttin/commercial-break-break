package com.commercialbreakbreak.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Guidance for game-controller users, drawn over the screen (the TV apps only ever show the
 * remote's keys, so nothing else tells a controller user that Y opens a menu or L1 rewinds):
 * - a small corner prompt (top right, 1 or 2 actions, never A or B) on a change of context, not on
 *   movement (see [trigger]), unless turned off on the Controller screen ([ControllerSettings]);
 * - a one-time card on the first controller input in the picker or while browsing (see [showCard]),
 *   which the Controller screen can bring back;
 * - the full guide for the current screen, on holding Start or pressing Select (see [openGuide]),
 *   ending with buttons to the service's Settings and the Controller screen.
 * Glyphs are drawn as on the controller in use (see [Glyph]). It never takes focus; the activity
 * passes it each input event from a device (see [onKey], [onMotion]) and says what is on screen
 * (see [setScreen]). [send] hands a key back to the activity's own handling (a tap of Start, held
 * back to tell it from a hold, goes on as play/pause).
 */
class ButtonHints(context: Context, private val send: (KeyEvent) -> Unit) : FrameLayout(context) {

    /**
     * What a button does on a screen: [label] in the guide, [short] in the corner prompt, [hold] what
     * holding it does.
     */
    class Action(
        val keys: List<PadKey>, val label: String, val short: String = label, val hold: String? = null,
        /** A second line in the guide, in place of [hold]'s. */
        val note: String? = null,
    )

    /**
     * What is on screen: [kind] ("picker", "setup", "browse", "live", "playing", "paused" or
     * "unknown" before the page has said), [title] for the guide ("YouTube · video paused"), the
     * buttons that do something here ([active]) and those that don't ([off]), and what the corner
     * prompt offers ([prompt]).
     */
    class Screen(val kind: String, val title: String, val active: List<Action>, val off: List<Action>, val prompt: List<Action>) {
        /** For the corner prompt's limits: playing and paused are one player. */
        val group get() = when (kind) {
            PLAYING, PAUSED, LIVE -> "player"
            else -> kind
        }
        /** The one-time card may show here: not over a video. */
        val intro get() = kind == "picker" || kind == "setup" || kind == BROWSE
    }

    private val handler = Handler(Looper.getMainLooper())
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private var screen = Screen(UNKNOWN, "", emptyList(), emptyList(), emptyList())
    private var entered = false // the first known screen (entering a service) was seen
    private var enteredWithout = false // ... while no controller was known: its first input shows the prompt instead
    private var quietUntil = 0L // a video just started: no prompt
    private var passing = false // a key handed back through [send]: not ours again
    private var swallowed: Int? = null // a key whose press opened or closed something: the rest of it goes nowhere
    private var startDown: KeyEvent? = null // Start, held back until it is let go (play/pause) or held (the guide)

    /**
     * Opens the service's Settings screen, in a service: the guide then ends with a "CB² settings"
     * button, which A (or OK) while it is open presses.
     */
    var mods: (() -> Unit)? = null

    /**
     * Opens the Controller screen ([ControllerSettings]): the guide then ends with a "Controller
     * settings" button (under "CB² settings", if there is one; Up and Down choose between them).
     */
    var controllerSettings: (() -> Unit)? = null

    /** The guide's buttons, as (label, action), and which one A (or OK) presses. */
    private val guideButtons get() = listOfNotNull(mods?.let { "CB² settings" to it }, controllerSettings?.let { "Controller settings" to it })
    private var guideAt = 0
    private var guideStick: Int? = null // the stick or D-pad direction held in the guide (moved once per push)

    private val prompt = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = GradientDrawable().apply {
            setColor(Color.argb(0xB8, 0x10, 0x10, 0x16)) // 72 %
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), Color.argb(0x1A, 0xFF, 0xFF, 0xFF))
        }
        setPadding(dp(6), 0, dp(14), 0)
        visibility = GONE
    }
    private val hidePrompt = Runnable { fadePrompt() }
    private var card: View? = null
    private var guide: View? = null
    private val startHeld = Runnable { holdStart() }

    init {
        // Purely a picture: the page (or the picker's cards) keeps focus and gets every key.
        isFocusable = false
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addView(prompt, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36), Gravity.TOP or Gravity.END)
            .apply { topMargin = dp(32); marginEnd = dp(48) })
        forgetRetirement()
        // A controller still in hand from the last visit counts from the start (see Controllers.restore).
        Controllers.restore(context)
    }

    /**
     * Up to 0.7.0 each corner-prompt hint retired after showing 5 times or its button being used 3
     * times, counted in "shown.<hint>" and "used.<hint>". The prompt now keeps showing, so the counts
     * are removed (once a run).
     */
    private fun forgetRetirement() {
        if (retirementForgotten) return
        retirementForgotten = true
        val stale = prefs.all.keys.filter { it.startsWith("shown.") || it.startsWith("used.") }
        if (stale.isNotEmpty()) prefs.edit().apply { stale.forEach { remove(it) } }.apply()
    }

    /**
     * What is on screen now. Entering a service, a pause and a switch between browsing and a player
     * that lasts a second may show the corner prompt; the one-time card waits for a screen it can
     * show on. An open guide follows the change.
     */
    fun setScreen(new: Screen) {
        val old = screen
        screen = new
        if (guide != null) fillGuide()
        if (new.kind == old.kind) return
        if (prompt.visibility == VISIBLE) fadePrompt()
        when {
            !entered && new.kind != UNKNOWN -> {
                entered = true
                // Without a controller known yet, the entering prompt waits for its first input.
                enteredWithout = !Controllers.lastWasController
                trigger()
            }
            old.kind == PLAYING && new.kind == PAUSED -> trigger()
            new.group != old.group && old.kind != UNKNOWN -> {
                handler.removeCallbacks(switched)
                switched.group = new.group
                handler.postDelayed(switched, SWITCH_MS)
            }
        }
        if (new.intro && Controllers.lastWasController) showCard()
    }

    // Shows the prompt only if a switch between browsing and a player held for a second.
    private val switched = object : Runnable {
        var group = ""
        override fun run() {
            if (screen.group == group) trigger()
        }
    }

    /**
     * Playback just started: keep the picture clear for its first seconds (the prompt goes, and
     * doesn't show then).
     */
    fun playbackStarted() {
        quietUntil = SystemClock.uptimeMillis() + PLAYBACK_QUIET_MS
        if (prompt.visibility == VISIBLE) fadePrompt()
    }

    /**
     * Takes each key from a device (not keys made from controller input to stand in for the
     * remote's, which would count as the remote); true if it was consumed here: a press that opens
     * or closes the card or the guide, and Start (held back, see [holdStart]). Remote keys hide the
     * prompt at once.
     */
    fun onKey(event: KeyEvent): Boolean {
        if (passing) return false
        val controller = Controllers.onInput(context, event)
        val key = event.keyCode
        if (key == swallowed) {
            if (event.action == KeyEvent.ACTION_UP) swallowed = null
            return true
        }
        val press = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0
        if (!controller) {
            hidePromptNow()
            if (card != null) {
                // The remote's OK and Back stand for A and B; the rest waits for the card to go.
                if (press && (key in selectKeys || key == KeyEvent.KEYCODE_BACK)) closeCard(key)
                return true
            }
            if (guide != null) {
                if (press) guideKey(key)
                return true
            }
            return false
        }
        if (press && controllerInput()) {
            swallowed = key
            return true
        }
        if (card != null) {
            if (press && (key in selectKeys || key in backKeys)) closeCard(key)
            return true
        }
        if (guide != null) {
            if (press) guideKey(key)
            return true
        }
        when (key) {
            KeyEvent.KEYCODE_BUTTON_SELECT -> {
                if (press) {
                    swallowed = key
                    openGuide()
                }
                return true
            }
            KeyEvent.KEYCODE_BUTTON_START -> return startKey(event)
        }
        return false
    }

    /**
     * A press while the guide is open: Up and Down choose between its buttons (when it has two), A
     * (or OK) presses the one chosen and closes it, any other button closes it.
     */
    private fun guideKey(key: Int) {
        if ((key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN) && guideMove(key == KeyEvent.KEYCODE_DPAD_DOWN)) return
        val button = guideButtons.getOrNull(guideAt)
        closeGuide(key)
        if (key in selectKeys) button?.second?.invoke()
    }

    /** Moves the guide's choice down (or up), staying at either end; false if it has under two buttons. */
    private fun guideMove(down: Boolean): Boolean {
        val count = guideButtons.size
        if (count < 2) return false
        val next = (guideAt + if (down) 1 else -1).coerceIn(0, count - 1)
        if (next != guideAt) {
            guideAt = next
            fillGuide()
        }
        return true
    }

    /** Takes controller stick or D-pad movement; true if consumed (while the card or guide is up). */
    fun onMotion(event: MotionEvent): Boolean {
        if (!Controllers.isController(event)) return false
        Controllers.onInput(context, event)
        if (guide != null) {
            guideMotion(event)
            return true
        }
        if (card != null) return true
        return moved(event) && controllerInput()
    }

    /** The D-pad (as the hat axes) or the left stick in the guide: up or down moves its choice, once per push. */
    private fun guideMotion(event: MotionEvent) {
        if (event.actionMasked != MotionEvent.ACTION_MOVE) return
        var y = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        if (y == 0f && event.getAxisValue(MotionEvent.AXIS_HAT_X) == 0f) y = event.getAxisValue(MotionEvent.AXIS_Y)
        val threshold = if (guideStick == null) 0.5f else 0.25f
        val direction = when {
            y >= threshold -> KeyEvent.KEYCODE_DPAD_DOWN
            y <= -threshold -> KeyEvent.KEYCODE_DPAD_UP
            else -> null
        }
        if (direction == guideStick) return
        guideStick = direction
        if (direction != null) guideMove(direction == KeyEvent.KEYCODE_DPAD_DOWN)
    }

    /**
     * Start: a tap still plays or pauses (sent on as it is let go); held [START_HOLD_MS] it opens the
     * guide. Held long enough by the system's long press too (adb's --longpress lets go right then).
     */
    private fun startKey(event: KeyEvent): Boolean {
        val down = startDown
        when {
            event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 -> {
                startDown = event
                handler.postDelayed(startHeld, START_HOLD_MS)
            }
            down == null -> {}
            event.action == KeyEvent.ACTION_DOWN -> if (event.isLongPress || event.eventTime - down.downTime >= START_HOLD_MS) holdStart()
            event.eventTime - down.downTime >= START_HOLD_MS -> {
                handler.removeCallbacks(startHeld)
                startDown = null
                openGuide()
            }
            else -> {
                handler.removeCallbacks(startHeld)
                startDown = null
                passing = true
                try {
                    send(down)
                    send(event)
                } finally {
                    passing = false
                }
            }
        }
        return true
    }

    private fun holdStart() {
        handler.removeCallbacks(startHeld)
        if (startDown == null) return
        startDown = null
        swallowed = KeyEvent.KEYCODE_BUTTON_START
        openGuide()
    }

    /**
     * A controller button press or stick move: the first one ever, on a screen that allows it,
     * shows the one-time card (true: the input is consumed); the first one in a player after
     * [IDLE_MS] without any may show the prompt.
     */
    private fun controllerInput(): Boolean {
        val now = SystemClock.uptimeMillis()
        val idle = now - lastControllerAt > IDLE_MS
        lastControllerAt = now
        if (screen.intro && showCard()) return true
        if (enteredWithout) {
            // The prompt entering would have shown, had the controller been known then.
            enteredWithout = false
            trigger()
        } else if (idle && screen.group == "player") {
            trigger()
        }
        return false
    }

    private fun moved(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_MOVE) return false
        return listOf(MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y, MotionEvent.AXIS_X, MotionEvent.AXIS_Y)
            .any { abs(event.getAxisValue(it)) >= 0.5f }
    }

    // ---- Corner prompt ----

    /**
     * Shows the corner prompt for the current screen, if it has one, the prompt is on (the Controller
     * screen's "Button hints"), a controller was the last input, playback didn't just start, the card
     * and the guide aren't up, and it hasn't shown for this kind of screen in the last minute.
     */
    private fun trigger() {
        val now = SystemClock.uptimeMillis()
        val items = screen.prompt
        if (items.isEmpty() || !Controllers.lastWasController || now < quietUntil || card != null || guide != null) return
        if (lastShown[screen.group]?.let { now - it < REPEAT_MS } == true) return
        if (!ControllerSettings.hintsOn(context)) return
        lastShown[screen.group] = now

        prompt.removeAllViews()
        items.forEachIndexed { index, action ->
            if (index > 0) {
                prompt.addView(View(context).apply { setBackgroundColor(Color.argb(0x2E, 0xFF, 0xFF, 0xFF)) },
                    LinearLayout.LayoutParams(dp(1), dp(18)).apply { marginStart = dp(16); marginEnd = dp(16) })
            }
            prompt.addView(item(action.keys, action.short, 24, 14f, 15f, 7, Color.WHITE))
        }
        handler.removeCallbacks(hidePrompt)
        prompt.animate().cancel()
        prompt.alpha = 0f
        prompt.visibility = VISIBLE
        prompt.animate().alpha(1f).setDuration(PROMPT_IN_MS).start()
        handler.postDelayed(hidePrompt, PROMPT_IN_MS + PROMPT_SHOW_MS)
    }

    private fun fadePrompt() {
        handler.removeCallbacks(hidePrompt)
        if (prompt.visibility != VISIBLE) return
        prompt.animate().cancel()
        prompt.animate().alpha(0f).setDuration(PROMPT_OUT_MS).withEndAction { prompt.visibility = GONE }.start()
    }

    private fun hidePromptNow() {
        handler.removeCallbacks(hidePrompt)
        prompt.animate().cancel()
        prompt.visibility = GONE
    }

    // ---- One-time card ----

    /** The card, once per install; true if it showed. Goes with A or B (see [closeCard]). */
    private fun showCard(): Boolean {
        if (card != null || guide != null || prefs.getBoolean(INTRO_SHOWN, false)) return false
        prefs.edit().putBoolean(INTRO_SHOWN, true).apply()
        hidePromptNow()
        val family = Controllers.family
        val box = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.argb(0xF7, 0x16, 0x16, 0x1C)) // 97 %
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.argb(0x14, 0xFF, 0xFF, 0xFF))
            }
            setPadding(dp(36), dp(28), dp(36), dp(24))
        }
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        column.addView(text("Using a controller", 22f, Color.WHITE, bold = true))
        column.addView(text("The services show the remote's controls. On a controller these buttons do the same:", 15f, LEAD),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(4); bottomMargin = dp(18) })
        CARD_ROWS.forEachIndexed { index, pair ->
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { column, (keys, label, note) ->
                val cell = item(keys, label, 28, 15f, 16f, 10, Color.WHITE)
                note?.let { cell.addView(text(" · $it", 14f, DIM), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)) }
                row.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (column > 0) marginStart = dp(28) })
            }
            column.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { if (index > 0) topMargin = dp(12) })
        }
        box.addView(column)
        val foot = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(text("Hold", 15f, FOOT))
            addView(Glyph(context, PadKey.START, family, 24, 13f), margins(start = 7, end = 7))
            addView(text("any time to see this again", 15f, FOOT))
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(20).toFloat() }
                setPadding(dp(8), 0, dp(18), 0)
                addView(Glyph(context, PadKey.A, family, 26, 14f), margins(end = 8))
                addView(text("Got it", 15f, Color.rgb(0x11, 0x11, 0x11), bold = true))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)))
        }
        box.addView(foot, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        val veil = FrameLayout(context).apply {
            setBackgroundColor(Color.argb(0x8C, 0, 0, 0)) // 55 %
            addView(box, LayoutParams(dp(600), dp(340), Gravity.CENTER))
            alpha = 0f
        }
        addView(veil, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        veil.animate().alpha(1f).setDuration(PROMPT_IN_MS).start()
        card = veil
        return true
    }

    private fun closeCard(key: Int) {
        swallowed = key
        card?.let { removeView(it) }
        card = null
    }

    // ---- Guide ----

    /** The guide: every button and what it does on this screen, those that do nothing dimmed. */
    private fun openGuide() {
        if (card != null) return
        hidePromptNow()
        if (guide != null) return
        guideAt = 0
        guideStick = null
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(32), dp(40), dp(48), dp(27))
        }
        val frame = FrameLayout(context).apply {
            setBackgroundColor(Color.argb(0xED, 0x10, 0x10, 0x16)) // 93 %
            addView(View(context).apply { setBackgroundColor(Color.argb(0x14, 0xFF, 0xFF, 0xFF)) },
                LayoutParams(dp(1), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START))
            addView(panel, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        guide = frame
        fillGuide()
        addView(frame, LayoutParams(dp(GUIDE_WIDTH), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END))
        frame.translationX = dp(GUIDE_WIDTH).toFloat()
        frame.animate().translationX(0f).setDuration(GUIDE_SLIDE_MS).start()
    }

    private fun fillGuide() {
        val panel = (guide as? ViewGroup)?.getChildAt(1) as? LinearLayout ?: return
        val family = Controllers.family
        val buttons = guideButtons
        // Two buttons: the rows a little tighter, so a full screen's list still fits a 540 dp screen.
        val tight = buttons.size > 1
        val rowHeight = if (tight) 40 else 44
        panel.setPadding(dp(32), dp(if (tight) 30 else 40), dp(48), dp(27))
        panel.removeAllViews()
        panel.addView(text("Controller", 20f, Color.WHITE, bold = true))
        panel.addView(text(screen.title, 14f, DIM), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(2); bottomMargin = dp(if (tight) 12 else 18) })
        fun row(action: Action, off: Boolean) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                if (off) alpha = 0.45f
            }
            val glyphs = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumWidth = dp(72)
                action.keys.forEachIndexed { i, key -> addView(Glyph(context, key, family, 32, 18f), margins(start = if (i > 0) 4 else 0)) }
            }
            row.addView(glyphs)
            val labels = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(action.label, 16f, Color.WHITE))
                // "{A}" in a note: the button A as printed on this controller.
                (action.note?.replace("{A}", family.name(PadKey.A)) ?: action.hold?.let { "Hold: $it" })?.let { addView(text(it, 13f, DIM)) }
            }
            row.addView(labels, margins(start = 12))
            panel.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(rowHeight)))
        }
        screen.active.forEach { row(it, off = false) }
        if (screen.off.isNotEmpty()) {
            panel.addView(View(context).apply { setBackgroundColor(Color.argb(0x1F, 0xFF, 0xFF, 0xFF)) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { topMargin = dp(8); bottomMargin = dp(8) })
            screen.off.forEach { row(it, off = true) }
        }
        // In a service: the button to its Settings screen; then the one to the Controller screen. A (or
        // OK) presses the one chosen, ringed in white (see guideKey).
        if (guideAt >= buttons.size) guideAt = 0
        buttons.forEachIndexed { index, (label, _) ->
            val chosen = index == guideAt
            panel.addView(text(label, if (tight) 17f else 18f, Color.WHITE, bold = true).apply {
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    setColor(if (chosen) SETTINGS_BUTTON else GUIDE_BUTTON)
                    cornerRadius = dp(24).toFloat()
                    setStroke(dp(3), if (chosen) Color.WHITE else Color.TRANSPARENT)
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(if (tight) 44 else 48))
                .apply { topMargin = dp(if (index > 0) 8 else if (tight) 12 else 14) })
        }
        panel.addView(View(context), LinearLayout.LayoutParams(1, 0, 1f))
        panel.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(Glyph(context, PadKey.B, family, 22, 12f), margins(end = 7))
            addView(text("or any button closes", 14f, DIM))
        })
    }

    private fun closeGuide(key: Int) {
        swallowed = key
        val frame = guide ?: return
        guide = null
        frame.animate().translationX(dp(GUIDE_WIDTH).toFloat()).setDuration(GUIDE_SLIDE_MS).withEndAction { removeView(frame) }.start()
    }

    // ---- Views ----

    /** Glyphs and a label in a row: "[L1][R1] Seek". */
    private fun item(keys: List<PadKey>, label: String, glyph: Int, letterSp: Float, labelSp: Float, gap: Int, colour: Int) =
        glyphRow(context, keys, label, glyph, letterSp, labelSp, gap, colour, Controllers.family)

    private fun text(label: String, sp: Float, colour: Int, bold: Boolean = false) = label(context, label, sp, colour, bold)

    private fun margins(start: Int = 0, end: Int = 0) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(start)
            marginEnd = dp(end)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    /** One part of the picker's controller line: "[A] Open", or with [held], "Hold [A] ...". */
    class LineItem(val keys: List<PadKey>, val label: String, val held: Boolean = false)

    companion object {
        const val PREFS = "controller"
        /** True once the one-time card has shown (removed to show it again, see [ControllerSettings]). */
        const val INTRO_SHOWN = "intro_shown"
        // playback.js's states, as screen kinds.
        private const val PLAYING = "playing"
        private const val PAUSED = "paused"
        private const val LIVE = "live"
        private const val BROWSE = "browse"
        private const val UNKNOWN = "unknown"

        const val PROMPT_IN_MS = 200L
        const val PROMPT_SHOW_MS = 3000L
        const val PROMPT_OUT_MS = 400L
        const val PLAYBACK_QUIET_MS = 6000L
        const val SWITCH_MS = 1000L // a browse/player switch must last this long to count
        const val IDLE_MS = 30_000L
        const val REPEAT_MS = 60_000L // at most one prompt per kind of screen in this time
        const val START_HOLD_MS = 500L
        const val GUIDE_SLIDE_MS = 200L
        const val GUIDE_WIDTH = 320 // dp

        // Shared by every screen of the app: the user carries the controller from one to the next.
        private val lastShown = mutableMapOf<String, Long>()
        private var lastControllerAt = 0L
        private var retirementForgotten = false

        private val DIM = Color.rgb(0xA9, 0xA9, 0xB6)
        private val LEAD = Color.rgb(0xBF, 0xBF, 0xCA)
        private val FOOT = Color.rgb(0xC9, 0xC9, 0xD3)
        private val SETTINGS_BUTTON = Color.rgb(0x2F, 0x6D, 0xF6)
        private val GUIDE_BUTTON = Color.argb(0x24, 0xFF, 0xFF, 0xFF) // a guide button not chosen

        private val selectKeys = setOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER)
        private val backKeys = setOf(KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK)

        /** The one-time card's rows, two to a line. */
        private val CARD_ROWS = listOf(
            listOf(Triple(listOf(PadKey.A), "Select (OK)", null), Triple(listOf(PadKey.X), "Play / Pause", null)),
            listOf(Triple(listOf(PadKey.B), "Back", "hold: all services"), Triple(listOf(PadKey.Y), "Search, menu or chapters", null)),
            listOf(Triple(listOf(PadKey.MOVE), "Move (D-pad or stick)", null), Triple(listOf(PadKey.L1, PadKey.R1), "Rewind / Forward", null)),
        )

        private val BACK = Action(listOf(PadKey.B), "Back", hold = "back to all services")
        private val MOVE = Action(listOf(PadKey.MOVE), "Move")
        private val SELECT = Action(listOf(PadKey.A), "Select")
        private val OFF_PLAY = Action(listOf(PadKey.X), "Play / Pause")
        private val OFF_SEEK = Action(listOf(PadKey.L1, PadKey.R1), "Rewind / Forward")
        private val HIGHLIGHT = Action(listOf(PadKey.R3), "Jump to highlight")

        /**
         * A service's screen from what playback.js reported ([state]: "playing", "paused", "live",
         * "browse" or null before it has), with [y] what Y does there (null: nothing), [chapters]
         * true while Y opens a video's chapters, and [r3] whether R3 has a SponsorBlock highlight to
         * jump to (null: R3 does nothing in this service).
         */
        fun serviceScreen(name: String, state: String?, y: String?, chapters: Boolean, r3: Boolean? = null): Screen {
            val screen = baseScreen(name, state, y, chapters)
            return when (r3) {
                null -> screen
                true -> Screen(screen.kind, screen.title, screen.active + HIGHLIGHT, screen.off, screen.prompt)
                false -> Screen(screen.kind, screen.title, screen.active, screen.off + HIGHLIGHT, screen.prompt)
            }
        }

        private fun baseScreen(name: String, state: String?, y: String?, chapters: Boolean): Screen = when (state) {
            PLAYING, PAUSED -> {
                val play = Action(listOf(PadKey.X), if (state == PLAYING) "Pause" else "Play")
                val seek = Action(listOf(PadKey.L1, PadKey.R1), "Rewind / Forward", "Seek")
                val menu = y?.let { Action(listOf(PadKey.Y), it) }
                Screen(
                    state, "$name · video $state",
                    listOfNotNull(play, seek, menu, BACK), listOf(SELECT, MOVE),
                    if (chapters && menu != null) listOf(menu, seek) else listOf(play, seek),
                )
            }
            else -> {
                // Browsing, and over live TV (which can't be paused or wound): A selects, Y is the menu.
                val kind = state ?: UNKNOWN
                val menu = y?.let { Action(listOf(PadKey.Y), it) }
                val title = when (state) {
                    LIVE -> "$name · live TV"
                    BROWSE -> "$name · browsing"
                    else -> name
                }
                Screen(kind, title, listOfNotNull(SELECT, BACK, menu, MOVE), listOf(OFF_PLAY, OFF_SEEK), listOfNotNull(menu))
            }
        }

        // The picker's buttons, here so the guide and the picker's line say the same.
        fun pickerScreen() = Screen(
            "picker", "Choosing a service",
            listOf(
                Action(listOf(PadKey.A), "Open", hold = "Settings, add tile"),
                Action(listOf(PadKey.B), "Exit"),
                Action(listOf(PadKey.Y), "Choose services"),
                MOVE,
            ),
            listOf(OFF_PLAY, OFF_SEEK), emptyList(),
        )

        fun setupScreen(firstRun: Boolean) = Screen(
            "setup", "Which services do you use?",
            listOf(Action(listOf(PadKey.A), "Select / tick"), Action(listOf(PadKey.B), if (firstRun) "Back" else "Cancel"), MOVE),
            listOf(OFF_PLAY, Action(listOf(PadKey.Y), "Choose services"), OFF_SEEK), emptyList(),
        )

        /** A service's Settings screen (see ModsActivity), titled [title]: A changes a setting, B goes back. */
        fun modsScreen(title: String) = Screen(
            "mods", title,
            listOf(Action(listOf(PadKey.A), "Change"), BACK_ONLY, MOVE),
            listOf(OFF_PLAY, Action(listOf(PadKey.Y), "Menu"), OFF_SEEK), emptyList(),
        )

        private val BACK_ONLY = Action(listOf(PadKey.B), "Back")

        /**
         * The app's own player (see NativePlayerActivity), titled [name] ("Pluto TV · HD player"):
         * X plays and pauses, L1 and R1 wind (held, they scan), Y opens subtitles and audio, B closes
         * it and returns to the service's page ([back]).
         */
        fun nativePlayerScreen(playing: Boolean, name: String, back: String): Screen {
            val state = if (playing) PLAYING else PAUSED
            val play = Action(listOf(PadKey.X), if (playing) "Pause" else "Play")
            val seek = Action(listOf(PadKey.L1, PadKey.R1), "Rewind / Forward", "Seek", hold = "scan")
            val tracks = Action(listOf(PadKey.Y), "Subtitles & audio", "Subtitles")
            return Screen(
                state, "$name, ${if (playing) "playing" else "paused"}",
                listOf(
                    play, seek, tracks,
                    Action(listOf(PadKey.B), back),
                    Action(listOf(PadKey.MOVE), "Wind (left, right)", note = "Down: subtitles & audio"),
                ),
                emptyList(), listOf(play, tracks),
            )
        }

        /** A service's sheet in the picker (hold OK on its tile): Settings, Add tile to home screen, Cancel. */
        fun menuScreen(name: String) = Screen(
            "menu", "$name · menu",
            listOf(SELECT, Action(listOf(PadKey.B), "Close"), MOVE),
            listOf(OFF_PLAY, Action(listOf(PadKey.Y), "Choose services"), OFF_SEEK), emptyList(),
        )

        /**
         * The picker's line for controller users, in place of the remote's (see [pickerLine]). Holding
         * A opens the service's sheet (Settings, Add tile to home screen).
         */
        val PICKER_LINE = listOf(
            LineItem(listOf(PadKey.A), "Open"),
            LineItem(listOf(PadKey.A), "More (Settings, add tile)", held = true),
            LineItem(listOf(PadKey.Y), "Choose services"),
        )

        /**
         * The picker's help line: [remote] (the remote's), or [PICKER_LINE] with the controller's
         * glyphs while a controller was the last input. In the layout, so it covers nothing.
         */
        fun pickerLine(remote: TextView): View = object : FrameLayout(remote.context) {
            private val listener = { update() }

            init {
                addView(remote, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
                update()
            }

            fun update() {
                while (childCount > 1) removeViewAt(1)
                val controller = Controllers.lastWasController
                remote.visibility = if (controller) INVISIBLE else VISIBLE
                if (!controller) return
                val family = Controllers.family
                val density = resources.displayMetrics.density
                val line = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                PICKER_LINE.forEachIndexed { index, part ->
                    val item = glyphRow(context, part.keys, part.label, 26, 14f, 16f, 8, FOOT, family)
                    if (part.held) {
                        item.addView(label(context, "Hold", 16f, FOOT, false), 0,
                            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                                .apply { marginEnd = (8 * density).toInt() })
                    }
                    line.addView(item, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .apply { if (index > 0) marginStart = (28 * density).toInt() })
                }
                addView(line, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
            }

            override fun onAttachedToWindow() {
                super.onAttachedToWindow()
                Controllers.listen(listener)
                update()
            }

            override fun onDetachedFromWindow() {
                Controllers.forget(listener)
                super.onDetachedFromWindow()
            }
        }

        private fun glyphRow(context: Context, keys: List<PadKey>, text: String, glyph: Int, letterSp: Float, labelSp: Float, gap: Int, colour: Int, family: PadFamily) =
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val px = (gap * resources.displayMetrics.density).toInt()
                keys.forEach { key ->
                    addView(Glyph(context, key, family, glyph, letterSp), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .apply { marginEnd = px })
                }
                addView(label(context, text, labelSp, colour, false))
            }

        private fun label(context: Context, text: String, sp: Float, colour: Int, bold: Boolean) = TextView(context).apply {
            this.text = text
            setTextColor(colour)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
        }

        /** The overlay fills the screen over the page (or the picker). */
        fun overlayParams() = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }
}
