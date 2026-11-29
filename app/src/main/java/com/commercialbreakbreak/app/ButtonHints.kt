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
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * A bar of controller buttons and what they do, drawn over the screen's bottom edge while a game
 * controller is in use: the TV apps only ever show the remote's keys, so nothing else tells a
 * controller user that Y opens a menu or L1 rewinds. The activity sets the buttons that matter on
 * the current screen (see [setHints]). It never takes focus or keys; the activity passes it each
 * input event (before translating controller buttons, see [onKey]).
 */
class ButtonHints(context: Context) : LinearLayout(context) {

    /** One entry: "[A] Select", or with [hold], "Hold [A] Add tile". */
    data class Hint(val buttons: List<String>, val label: String, val hold: Boolean = false)

    private val handler = Handler(Looper.getMainLooper())
    private val fade = Runnable { animate().alpha(0f).setDuration(FADE_MS).withEndAction { visibility = GONE }.start() }
    private var quietUntil = 0L // playback just started: only a button press shows the bar
    private var lastPlayPause = 0L
    private var shown: List<Hint>? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = GradientDrawable().apply {
            setColor(Color.argb(0xCC, 0x10, 0x10, 0x16))
            cornerRadius = dp(28).toFloat()
        }
        setPadding(dp(24), dp(10), dp(24), dp(10))
        // Purely a picture: the page (or the picker's cards) keeps focus and gets every key.
        isFocusable = false
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        visibility = GONE
    }

    /** Shows [hints] from now on (at once if the bar is up); the same hints again change nothing. */
    fun setHints(hints: List<Hint>) {
        if (hints == shown) return
        shown = hints
        removeAllViews()
        hints.forEachIndexed { index, hint ->
            val item = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
            if (hint.hold) item.addView(label("Hold"), margins(end = 8))
            hint.buttons.forEach { item.addView(glyph(it), margins(end = 6)) }
            item.addView(label(hint.label), margins(start = 4))
            addView(item, margins(start = if (index == 0) 0 else 28))
        }
    }

    /**
     * Shows the bar for a controller's button (on press) and hides it at once for any other key
     * (the remote, a keyboard). Pass only events that came from a device, not ones made from
     * controller input to stand in for the remote's keys, which would otherwise count as the remote.
     */
    fun onKey(event: KeyEvent) {
        if (event.action != KeyEvent.ACTION_DOWN) return
        when {
            !fromController(event) -> hide()
            // Some controllers send their D-pad as keys: movement, like the stick.
            event.keyCode in dpadKeys -> if (SystemClock.uptimeMillis() >= quietUntil) show()
            else -> {
                if (event.keyCode in playPauseButtons) lastPlayPause = SystemClock.uptimeMillis()
                show()
            }
        }
    }

    /** Shows the bar for controller stick or D-pad movement, except as a video starts playing. */
    fun onMotion(event: MotionEvent) {
        if (fromController(event) && SystemClock.uptimeMillis() >= quietUntil) show()
    }

    /**
     * Playback just started: keep the picture clear for its first seconds. Moving the stick doesn't
     * show the bar then, and it goes away, unless play/pause was pressed just now (resuming a
     * paused video, the user is looking at the controls anyway).
     */
    fun playbackStarted() {
        val now = SystemClock.uptimeMillis()
        quietUntil = now + PLAYBACK_QUIET_MS
        if (now - lastPlayPause > JUST_PRESSED_MS && visibility == VISIBLE) {
            handler.removeCallbacks(fade)
            fade.run()
        }
    }

    fun hide() {
        handler.removeCallbacks(fade)
        animate().cancel()
        visibility = GONE
    }

    private fun show() {
        handler.removeCallbacks(fade)
        if (visibility != VISIBLE || alpha < 1f) {
            animate().cancel()
            visibility = VISIBLE
            animate().alpha(1f).setDuration(FADE_MS).start()
        }
        handler.postDelayed(fade, SHOW_MS)
    }

    private fun fromController(event: InputEvent) =
        event.isFromSource(InputDevice.SOURCE_GAMEPAD) || event.isFromSource(InputDevice.SOURCE_JOYSTICK)

    /** A controller button: coloured as on most controllers (A green, B red, X blue, Y yellow). */
    private fun glyph(button: String): View = TextView(context).apply {
        text = button
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (button.length > 1) 13f else 16f)
        val (fill, ink) = when (button) {
            "A" -> Color.rgb(0x3C, 0xA8, 0x45) to Color.WHITE
            "B" -> Color.rgb(0xD8, 0x3A, 0x3A) to Color.WHITE
            "X" -> Color.rgb(0x2F, 0x7C, 0xE0) to Color.WHITE
            "Y" -> Color.rgb(0xF0, 0xB8, 0x10) to Color.rgb(0x20, 0x20, 0x20)
            else -> Color.rgb(0x5A, 0x5A, 0x66) to Color.WHITE // shoulder buttons
        }
        setTextColor(ink)
        // Face buttons are round; shoulder buttons (L1, R1) are wider pills.
        background = GradientDrawable().apply {
            setColor(fill)
            if (button.length > 1) cornerRadius = dp(8).toFloat() else shape = GradientDrawable.OVAL
        }
        minWidth = dp(if (button.length > 1) 40 else 30)
        height = dp(30)
        setPadding(dp(4), 0, dp(4), 0)
    }

    private fun label(text: String) = TextView(context).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
    }

    private fun margins(start: Int = 0, end: Int = 0) =
        LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(start)
            marginEnd = dp(end)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(fade)
        super.onDetachedFromWindow()
    }

    companion object {
        const val SHOW_MS = 4000L // after the last controller input
        const val FADE_MS = 250L
        const val PLAYBACK_QUIET_MS = 6000L
        const val JUST_PRESSED_MS = 1000L
        private val dpadKeys = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        )
        private val playPauseButtons = setOf(KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_START)

        /** Where the bar goes in a FrameLayout over the screen: centred on the bottom edge. */
        fun overlayParams(context: Context) = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
        ).apply { bottomMargin = (24 * context.resources.displayMetrics.density).toInt() }
    }
}
