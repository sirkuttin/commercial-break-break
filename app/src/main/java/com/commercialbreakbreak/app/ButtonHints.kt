package com.commercialbreakbreak.app

import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.util.Log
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
import kotlin.math.roundToInt

/**
 * Guidance for game-controller users, drawn over the screen (the TV apps only ever show the
 * remote's keys, so nothing else tells a controller user that Y opens a menu or L1 rewinds), as
 * in the chosen design (outputs/controller-hints.html: A + B + the picker's line):
 * - a small corner prompt (top right, 1 or 2 actions, never A or B) on a change of context, not on
 *   movement (see [trigger]), unless turned off on the Controller screen ([ControllerSettings]);
 * - a one-time card on the first controller input in the picker or while browsing (see [showCard]),
 *   which the Controller screen can bring back;
 * - the full guide for the current screen, on holding Start or pressing Select (see [openGuide]),
 *   ending with buttons to the service's Settings and the Controller screen.
 * Glyphs are drawn as on the controller in use (see [GlyphPainter]); text that names keys follows
 * the last input, the remote's keys for the remote and the controller's glyphs for a controller
 * (see [keys] and [KeyHint]), so no screen draws key labels of its own. It never takes focus; the
 * activity passes it each input event from a device (see [onKey], [onMotion]) and says what is on
 * screen (see [setScreen]). [send] hands a key back to the activity's own handling (a tap of
 * Start, held back to tell it from a hold, goes on as play/pause).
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
     * prompt offers ([prompt]). [where] is the screen's place (a service, the picker), for the
     * prompt's once-a-minute limit; [corner] where the prompt goes, as its distance in dp from the
     * screen's top and right (the design's 32 and 48, unless the service draws something there).
     */
    class Screen(
        val kind: String, val title: String, val active: List<Action>, val off: List<Action>, val prompt: List<Action>,
        val where: String = title, val corner: Corner = Corner.DEFAULT,
    ) {
        /** For the corner prompt's limits: playing and paused are one player. */
        val group get() = when (kind) {
            PLAYING, PAUSED, LIVE -> "player"
            else -> kind
        }
        /** The one-time card may show here: not over a video. */
        val intro get() = kind == "picker" || kind == "setup" || kind == BROWSE

        fun with(active: List<Action> = this.active, off: List<Action> = this.off, corner: Corner = this.corner) =
            Screen(kind, title, active, off, prompt, where, corner)
    }

    /** Where the corner prompt sits: [top] dp from the screen's top, its right edge [end] dp from the right. */
    data class Corner(val top: Int, val end: Int) {
        companion object {
            val DEFAULT = Corner(32, 48)
        }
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

    /** Opens "Report a problem" ([ReportActivity]): the guide's last button. */
    var report: (() -> Unit)? = null

    /** The guide's buttons, as (label, action), and which one A (or OK) presses. */
    private val guideButtons get() = listOfNotNull(mods?.let { "CB² settings" to it }, controllerSettings?.let { "Controller settings" to it }, report?.let { "Report a problem" to it })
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
    private val hidePrompt = Runnable { fadePrompt("shown") }
    private var card: View? = null
    private var guide: View? = null
    private val startHeld = Runnable { holdStart() }
    // The prompt's buttons follow a change of controller (or of the Button style) while it shows.
    private val restyled = { if (prompt.visibility == VISIBLE) fillPrompt() }

    init {
        // Purely a picture: the page (or the picker's cards) keeps focus and gets every key.
        isFocusable = false
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addView(prompt, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36), Gravity.TOP or Gravity.END))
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
        Log.i(TAG, "screen: ${new.title} (${new.kind})")
        // Out of a player its buttons go at once: they don't work on the screen it went back to.
        if (old.group == "player" && new.group != "player") hidePromptNow("player closed")
        else if (prompt.visibility == VISIBLE) fadePrompt("screen changed")
        when {
            !entered && new.kind != UNKNOWN -> {
                entered = true
                // Without a controller known yet, the entering prompt waits for its first input.
                enteredWithout = !Controllers.lastWasController
                settled(new.group, ENTER_MS)
            }
            old.kind == PLAYING && new.kind == PAUSED -> trigger(always = true)
            new.group != old.group && old.kind != UNKNOWN -> settled(new.group, SWITCH_MS)
        }
        if (new.intro && Controllers.lastWasController) showCard()
    }

    /**
     * Shows the prompt [ms] from now if the screen is still of [group] then: entering waits for the
     * page to be drawn, a switch between browsing and a player must last.
     */
    private fun settled(group: String, ms: Long) {
        handler.removeCallbacks(switched)
        switched.group = group
        handler.postDelayed(switched, ms)
    }

    private val switched = object : Runnable {
        var group = ""
        override fun run() {
            if (screen.group == group) trigger()
        }
    }

    /**
     * The screen shows again (back from another screen of the app, or a service's window brought
     * back from the picker or its home-screen tile): that is entering it again, for the prompt.
     */
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE && entered && screen.kind != UNKNOWN) settled(screen.group, ENTER_MS)
        if (visibility != VISIBLE) hidePromptNow("screen hidden")
    }

    /**
     * Playback just started: keep the picture clear for its first seconds (in a player the prompt
     * goes, and doesn't show then; a browse screen's preview or a splash's video doesn't count, and
     * a video opening from a browse screen changes the screen, which takes the prompt away anyway).
     */
    fun playbackStarted() {
        quietUntil = SystemClock.uptimeMillis() + PLAYBACK_QUIET_MS
        if (prompt.visibility == VISIBLE && screen.group == "player") fadePrompt("playback started")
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
            hidePromptNow("remote key")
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
        if (press && controllerInput(leaving = key in backKeys)) {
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
    private fun controllerInput(leaving: Boolean = false): Boolean {
        val now = SystemClock.uptimeMillis()
        val idle = now - lastControllerAt > IDLE_MS
        lastControllerAt = now
        if (screen.intro && showCard()) return true
        if (enteredWithout) {
            // The prompt entering would have shown, had the controller been known then.
            enteredWithout = false
            trigger()
        } else if (idle && screen.group == "player" && !leaving) {
            // Not on B (or Back): it leaves the player, and the player's buttons would show over the
            // screen it goes back to (a title page) until the page says the player closed.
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
     * screen's "Button hints"), a controller was the last input, playback didn't just start, and the
     * card and the guide aren't up. Unless [always] (a pause: the user is looking), not if it showed
     * for this kind of screen in this place in the last minute.
     */
    private fun trigger(always: Boolean = false) {
        val now = SystemClock.uptimeMillis()
        val shownAt = "${screen.where}/${screen.group}"
        val not = when {
            screen.prompt.isEmpty() -> return
            !Controllers.lastWasController -> "the remote was last"
            // In a player only: browse screens play muted previews and splash videos (Pluto's welcome).
            now < quietUntil && screen.group == "player" -> "playback just started"
            card != null || guide != null -> "card or guide up"
            windowVisibility != VISIBLE -> "screen hidden"
            !always && lastShown[shownAt]?.let { now - it < REPEAT_MS } == true -> "shown in the last minute"
            !ControllerSettings.hintsOn(context) -> "turned off"
            else -> null
        }
        if (not != null) {
            Log.i(TAG, "no prompt: $not")
            return
        }
        lastShown[shownAt] = now
        fillPrompt()
        val place = place
        if (place == null || width == 0) {
            showPrompt(screen.corner)
            return
        }
        // Clear of what the page draws there (its tabs, a logo, chips): the first of a few places
        // with nothing under it, else none.
        prompt.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(dp(36), MeasureSpec.EXACTLY))
        val wide = prompt.measuredWidth
        val corners = listOf(0, 44, 88, 132).map { Corner(screen.corner.top + it, screen.corner.end) }
        val boxes = corners.map { c ->
            Rect(width - dp(c.end) - wide, dp(c.top), width - dp(c.end), dp(c.top) + dp(36))
        }
        val asked = screen
        place(boxes) { index ->
            if (screen.kind != asked.kind || screen.where != asked.where || card != null || guide != null || windowVisibility != VISIBLE) return@place
            if (index < 0) Log.i(TAG, "no prompt: the page has something under each place for it")
            else showPrompt(corners[index])
        }
    }

    /**
     * Asks where the corner prompt has room, for a page that can tell ([ServiceActivity]): given
     * boxes in this view's pixels, in order of preference, it calls back with the first free one's
     * index (-1: none). Null: the screen's own corner.
     */
    var place: ((List<Rect>, (Int) -> Unit) -> Unit)? = null

    private fun showPrompt(corner: Corner) {
        Log.i(TAG, "prompt: ${screen.title}: ${screen.prompt.joinToString(" | ") { it.short }}")
        // Set anew, so the end margin is resolved again (a changed marginEnd alone isn't).
        prompt.layoutParams = LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(corner.top)
            marginEnd = dp(corner.end)
        }
        handler.removeCallbacks(hidePrompt)
        prompt.animate().cancel()
        prompt.alpha = 0f
        prompt.visibility = VISIBLE
        prompt.animate().alpha(1f).setDuration(PROMPT_IN_MS).start()
        handler.postDelayed(hidePrompt, PROMPT_IN_MS + PROMPT_SHOW_MS)
    }

    /** The prompt's items, the mockup's B: 24 dp glyphs, 15 sp labels, a hairline between two. */
    private fun fillPrompt() {
        prompt.removeAllViews()
        screen.prompt.forEachIndexed { index, action ->
            if (index > 0) {
                prompt.addView(View(context).apply { setBackgroundColor(Color.argb(0x2E, 0xFF, 0xFF, 0xFF)) },
                    LinearLayout.LayoutParams(dp(1), dp(18)).apply { marginStart = dp(16); marginEnd = dp(16) })
            }
            prompt.addView(item(action.keys, action.short, 24, 14f, 15f, 7, Color.WHITE))
        }
    }

    /** The prompt fades out ([why] for the log: "shown" its time is up). */
    private fun fadePrompt(why: String) {
        handler.removeCallbacks(hidePrompt)
        if (prompt.visibility != VISIBLE) return
        Log.i(TAG, "prompt goes: $why")
        prompt.animate().cancel()
        prompt.animate().alpha(0f).setDuration(PROMPT_OUT_MS).withEndAction { prompt.visibility = GONE }.start()
    }

    private fun hidePromptNow(why: String) {
        handler.removeCallbacks(hidePrompt)
        if (prompt.visibility == VISIBLE) Log.i(TAG, "prompt hidden: $why")
        prompt.animate().cancel()
        prompt.visibility = GONE
    }

    // ---- One-time card ----

    /** The card, once per install; true if it showed. Goes with A or B (see [closeCard]). */
    private fun showCard(): Boolean {
        if (card != null || guide != null || prefs.getBoolean(INTRO_SHOWN, false)) return false
        prefs.edit().putBoolean(INTRO_SHOWN, true).apply()
        hidePromptNow("card")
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
        hidePromptNow("guide")
        if (guide != null) return
        guideAt = 0
        guideStick = null
        val panel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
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

    /**
     * Fills the guide in the roomiest of [GUIDE_FITS] that fits the screen's height: the mockup's
     * (rows 44 dp, glyphs 32), or tighter for a long list with both buttons (YouTube's paused player:
     * seven rows, CB² settings and Controller settings in 540 dp).
     */
    private fun fillGuide() {
        val panel = (guide as? ViewGroup)?.getChildAt(1) as? LinearLayout ?: return
        val available = if (height > 0) height else resources.displayMetrics.heightPixels
        val widthSpec = MeasureSpec.makeMeasureSpec(dp(GUIDE_WIDTH), MeasureSpec.EXACTLY)
        for (fit in GUIDE_FITS) {
            fillGuide(panel, fit)
            panel.measure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            if (panel.measuredHeight <= available) return
        }
    }

    private fun fillGuide(panel: LinearLayout, fit: GuideFit) {
        val family = Controllers.family
        val buttons = guideButtons
        panel.setPadding(dp(32), dp(fit.top), dp(48), dp(27))
        panel.removeAllViews()
        panel.addView(text("Controller", 20f, Color.WHITE, bold = true))
        panel.addView(text(screen.title, 14f, DIM), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(2); bottomMargin = dp(fit.afterTitle) })
        fun row(action: Action, off: Boolean) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                if (off) alpha = 0.45f
            }
            val glyphs = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                minimumWidth = dp(72)
                action.keys.forEachIndexed { i, key -> addView(Glyph(context, key, family, fit.glyph, fit.letterSp), margins(start = if (i > 0) 4 else 0)) }
            }
            row.addView(glyphs)
            val labels = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                // One line each, so a row never outgrows its height.
                addView(text(action.label, 16f, Color.WHITE).apply { oneLine() })
                // "{A}" in a note: the button A as printed on this controller.
                (action.note?.replace("{A}", family.name(PadKey.A)) ?: action.hold?.let { "Hold: $it" })?.let { addView(text(it, 13f, DIM).apply { oneLine() }) }
            }
            row.addView(labels, margins(start = 12))
            panel.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(fit.row)))
        }
        screen.active.forEach { row(it, off = false) }
        if (screen.off.isNotEmpty()) {
            panel.addView(View(context).apply { setBackgroundColor(Color.argb(0x1F, 0xFF, 0xFF, 0xFF)) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { topMargin = dp(fit.rule); bottomMargin = dp(fit.rule) })
            screen.off.forEach { row(it, off = true) }
        }
        // In a service: the button to its Settings screen; then the one to the Controller screen. A (or
        // OK) presses the one chosen, ringed in white (see guideKey).
        if (guideAt >= buttons.size) guideAt = 0
        buttons.forEachIndexed { index, (label, _) ->
            val chosen = index == guideAt
            panel.addView(text(label, fit.buttonSp, Color.WHITE, bold = true).apply {
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    setColor(if (chosen) SETTINGS_BUTTON else GUIDE_BUTTON)
                    cornerRadius = dp(fit.button / 2).toFloat()
                    setStroke(dp(3), if (chosen) Color.WHITE else Color.TRANSPARENT)
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(fit.button))
                .apply { topMargin = dp(if (index > 0) 8 else fit.beforeButtons) })
        }
        // At least 10 dp between the last button and the closing line.
        panel.addView(View(context), LinearLayout.LayoutParams(1, dp(10), 1f))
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

    private fun TextView.oneLine() {
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
    }

    private fun margins(start: Int = 0, end: Int = 0) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(start)
            marginEnd = dp(end)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Controllers.listen(restyled)
    }

    override fun onDetachedFromWindow() {
        Controllers.forget(restyled)
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    /** One part of the picker's controller line: "[A] Open", or with [held], "Hold [A] ...". */
    class LineItem(val keys: List<PadKey>, val label: String, val held: Boolean = false)

    /**
     * How tightly the guide is laid out (dp, sp): [top] padding, the space after the title, rows
     * [row] high with [glyph]-dp glyphs, [rule] around the line before the dimmed rows, and buttons
     * [button] high, [beforeButtons] below the rows.
     */
    private class GuideFit(
        val top: Int, val afterTitle: Int, val row: Int, val glyph: Int, val letterSp: Float, val rule: Int,
        val button: Int, val buttonSp: Float, val beforeButtons: Int,
    )

    /**
     * Text that names keys, following the last input: "Press [OK|A] to tick" shows the remote's OK
     * in a chip for the remote, the controller's A as a glyph for a controller (see [keys]). For
     * text that stays on screen while the user switches between the two.
     */
    class KeyHint(context: Context, template: String, private val sp: Float, colour: Int) : TextView(context) {
        var template: String = template
            set(value) {
                if (field == value) return
                field = value
                update()
            }
        private val listener = { update() }

        init {
            setTextColor(colour)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            update()
        }

        private fun update() {
            text = keys(context, template, Controllers.lastWasController, Controllers.family, sp)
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

    companion object {
        const val PREFS = "controller"
        private const val TAG = "CB2hints"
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
        const val ENTER_MS = 700L // entering: the page's first screen is drawn before the prompt shows
        const val SWITCH_MS = 1000L // a browse/player switch must last this long to count
        const val IDLE_MS = 30_000L
        const val REPEAT_MS = 60_000L // at most one prompt per kind of screen and place in this time (a pause excepted)
        const val START_HOLD_MS = 500L
        const val GUIDE_SLIDE_MS = 200L
        const val GUIDE_WIDTH = 320 // dp

        /** The guide's layouts, roomiest (the mockup's) first: see [fillGuide]. */
        private val GUIDE_FITS = listOf(
            GuideFit(top = 40, afterTitle = 18, row = 44, glyph = 32, letterSp = 18f, rule = 8, button = 48, buttonSp = 18f, beforeButtons = 14),
            GuideFit(top = 32, afterTitle = 14, row = 40, glyph = 32, letterSp = 18f, rule = 6, button = 44, buttonSp = 17f, beforeButtons = 12),
            GuideFit(top = 28, afterTitle = 10, row = 37, glyph = 30, letterSp = 17f, rule = 5, button = 42, buttonSp = 17f, beforeButtons = 10),
            GuideFit(top = 24, afterTitle = 8, row = 35, glyph = 28, letterSp = 16f, rule = 4, button = 40, buttonSp = 16f, beforeButtons = 8),
            // Three buttons (CB² settings, Controller settings, Report a problem) under YouTube's seven rows.
            GuideFit(top = 20, afterTitle = 6, row = 32, glyph = 26, letterSp = 15f, rule = 3, button = 36, buttonSp = 15f, beforeButtons = 6),
        )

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
         * jump to (null: R3 does nothing in this service). [corner] places the prompt clear of what
         * the service draws in the top-right corner (its logo).
         */
        fun serviceScreen(name: String, state: String?, y: String?, chapters: Boolean, r3: Boolean? = null, corner: Corner = Corner.DEFAULT): Screen {
            val placed = baseScreen(name, state, y, chapters).with(corner = corner)
            return when (r3) {
                null -> placed
                true -> placed.with(active = placed.active + HIGHLIGHT)
                false -> placed.with(off = placed.off + HIGHLIGHT)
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
                    where = name,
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
                Screen(kind, title, listOfNotNull(SELECT, BACK, menu, MOVE), listOf(OFF_PLAY, OFF_SEEK), listOfNotNull(menu), where = name)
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
            listOf(OFF_PLAY, OFF_SEEK), emptyList(), where = "picker",
        )

        fun setupScreen(firstRun: Boolean) = Screen(
            "setup", "Which services do you use?",
            listOf(Action(listOf(PadKey.A), "Select / tick"), Action(listOf(PadKey.B), if (firstRun) "Back" else "Cancel"), MOVE),
            listOf(OFF_PLAY, Action(listOf(PadKey.Y), "Choose services"), OFF_SEEK), emptyList(), where = "setup",
        )

        /** A service's Settings screen (see ModsActivity), titled [title]: A changes a setting, B goes back. */
        fun modsScreen(title: String) = Screen(
            "mods", title,
            listOf(Action(listOf(PadKey.A), "Change"), BACK_ONLY, MOVE),
            listOf(OFF_PLAY, Action(listOf(PadKey.Y), "Menu"), OFF_SEEK), emptyList(), where = "mods",
        )

        /** The app's settings (see SettingsActivity), titled [title]: A opens a row, B goes back. */
        fun settingsScreen(title: String) = Screen(
            "settings", title,
            listOf(Action(listOf(PadKey.A), "Open"), BACK_ONLY, MOVE),
            listOf(OFF_PLAY, Action(listOf(PadKey.Y), "Menu"), OFF_SEEK), emptyList(), where = "settings",
        )

        /** The update window (see UpdateActivity): A presses the button chosen, B closes it. */
        fun updateScreen() = Screen(
            "update", "Updates",
            listOf(SELECT, Action(listOf(PadKey.B), "Close"), MOVE),
            listOf(OFF_PLAY, Action(listOf(PadKey.Y), "Menu"), OFF_SEEK), emptyList(), where = "update",
        )

        private val BACK_ONLY = Action(listOf(PadKey.B), "Back")

        /**
         * The app's own player (see NativePlayerActivity), titled [name] ("Pluto TV · HD player"):
         * X plays and pauses, L1 and R1 wind (held, they scan), Y opens subtitles and audio, B closes
         * it and returns to the service's page ([back]). The corner prompt is the mockup's for the
         * other services' players: X Play (or Pause) and L1 R1 Seek.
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
                emptyList(), listOf(play, seek), where = name,
            )
        }

        /** A service's sheet in the picker (hold OK on its tile): Settings, Add tile to home screen, Cancel. */
        fun menuScreen(name: String) = Screen(
            "menu", "$name · menu",
            listOf(SELECT, Action(listOf(PadKey.B), "Close"), MOVE),
            listOf(OFF_PLAY, Action(listOf(PadKey.Y), "Choose services"), OFF_SEEK), emptyList(), where = "picker",
        )

        /** The picker's line for the remote (see [pickerLine]): what OK does, and holding it. */
        const val PICKER_REMOTE = "[OK] open    Hold [OK] for Settings and home-screen tile"

        /**
         * The picker's line for controller users, in place of the remote's (see [pickerLine]). Holding
         * A opens the service's sheet (Settings, Add tile to home screen).
         */
        val PICKER_LINE = listOf(
            LineItem(listOf(PadKey.A), "Open"),
            LineItem(listOf(PadKey.A), "Settings and home-screen tile", held = true),
            LineItem(listOf(PadKey.Y), "Choose services"),
        )

        /**
         * The picker's help line: [remote] (the remote's, [PICKER_REMOTE]), or [PICKER_LINE] with the
         * controller's glyphs while a controller was the last input (the mockup's picker line: 26 dp
         * glyphs, 16 sp labels, 28 dp apart). In the layout, so it covers nothing; both start where
         * the line starts.
         */
        fun pickerLine(remote: TextView): View = object : FrameLayout(remote.context) {
            private val listener = { update() }

            init {
                addView(remote, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL))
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
                                .apply { marginEnd = (8 * density).roundToInt() })
                    }
                    line.addView(item, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .apply { if (index > 0) marginStart = (28 * density).roundToInt() })
                }
                addView(line, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL))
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

        /**
         * Text with its keys drawn (see [KeyTemplate]): for the remote ([controller] false) each key's
         * name in a chip, as "[OK] open"; for a controller its glyphs as on [family]'s buttons, sized
         * for text of [sp] (the corner prompt's 24 dp glyphs beside 15 sp).
         */
        fun keys(context: Context, template: String, controller: Boolean, family: PadFamily = Controllers.family, sp: Float = 15f): CharSequence {
            val out = SpannableStringBuilder()
            val glyph = (sp * 1.6f).coerceIn(22f, 28f)
            for (part in KeyTemplate.parse(template)) {
                when {
                    part is KeyPart.Text -> out.append(part.text)
                    part is KeyPart.Key && controller && part.pad.isNotEmpty() -> {
                        val at = out.length
                        out.append(part.pad.joinToString(" ") { family.label(it) })
                        out.setSpan(GlyphSpan(context, part.pad, family, glyph, glyph * 0.58f), at, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    part is KeyPart.Key -> {
                        val at = out.length
                        out.append(part.remote)
                        out.setSpan(RemoteKeySpan(context), at, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
            }
            return out
        }

        /**
         * A row of a Button style's buttons as it draws them, for its choice on the Controller
         * settings' page: A B X Y, the shoulders and Start.
         */
        fun stylePreview(context: Context, family: PadFamily): View = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            val density = resources.displayMetrics.density
            // In the order printed (A B X Y): on a Nintendo pad Android's B is the button printed A.
            val face = if (family == PadFamily.NINTENDO) listOf(PadKey.B, PadKey.A, PadKey.Y, PadKey.X) else listOf(PadKey.A, PadKey.B, PadKey.X, PadKey.Y)
            (face + listOf(PadKey.L1, PadKey.R1, PadKey.START)).forEachIndexed { i, key ->
                addView(Glyph(context, key, family, 24, 14f), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { if (i > 0) marginStart = ((if (key == PadKey.L1 || key == PadKey.START) 14 else 5) * density).roundToInt() })
            }
        }

        private fun glyphRow(context: Context, keys: List<PadKey>, text: String, glyph: Int, letterSp: Float, labelSp: Float, gap: Int, colour: Int, family: PadFamily) =
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val px = (gap * resources.displayMetrics.density).roundToInt()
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

/** A part of a key template (see [KeyTemplate]): plain text, or a key as the remote and a controller name it. */
sealed class KeyPart {
    data class Text(val text: String) : KeyPart()
    /** [remote] the remote key's name ("OK"), [pad] the controller's buttons (empty: the remote's chip for both). */
    data class Key(val remote: String, val pad: List<PadKey>) : KeyPart()
}

/**
 * Text that names keys for the remote and a controller at once, drawn by [ButtonHints.keys]:
 * "[OK|A] open" is the key OK on the remote and A on a controller, then " open". The controller side
 * names [PadKey]s, several apart by spaces ("[◀ ▶|L1 R1]"); "[OK]" alone is the remote's key for
 * both. A bracket with an unknown button name is left as it is.
 */
object KeyTemplate {
    fun parse(template: String): List<KeyPart> {
        val parts = mutableListOf<KeyPart>()
        var rest = template
        while (true) {
            val start = rest.indexOf('[')
            val end = rest.indexOf(']', start + 1)
            if (start < 0 || end < 0) break
            if (start > 0) parts += KeyPart.Text(rest.substring(0, start))
            val inside = rest.substring(start + 1, end)
            val remote = inside.substringBefore('|')
            val pad = if ('|' in inside) inside.substringAfter('|').split(' ').filter { it.isNotEmpty() } else emptyList()
            val keys = pad.mapNotNull { name -> PadKey.entries.firstOrNull { it.name == name } }
            parts += if (keys.size == pad.size) KeyPart.Key(remote, keys) else KeyPart.Text("[$inside]")
            rest = rest.substring(end + 1)
        }
        if (rest.isNotEmpty()) parts += KeyPart.Text(rest)
        return parts
    }
}
