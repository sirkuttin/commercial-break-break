package com.commercialbreakbreak.app

import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The CB² look of the picker and the service choice screens (TV and phone): colours, type and the
 * few shared pieces (buttons, the brand line, the step dots; key chips are drawn by ButtonHints.keys). Sizes are in dp, laid out
 * for a 960x540 dp TV screen.
 */
object Look {
    val BACKGROUND = Color.rgb(0x10, 0x11, 0x14)
    val TEXT = Color.rgb(0xF2, 0xF2, 0xF2)
    val DIM = Color.rgb(0xA9, 0xAD, 0xB5)
    val CARD = Color.rgb(0x1A, 0x1C, 0x21)
    val CARD_ON = Color.rgb(0x1B, 0x24, 0x36)
    val TICK = Color.rgb(0x35, 0xC4, 0x6A)
    val TICK_OFF = Color.rgb(0x6B, 0x70, 0x78)
    val WARN_TEXT = Color.rgb(0xE8, 0xD4, 0x9A)
    val PRIMARY = Color.rgb(0x2F, 0x6D, 0xF6)
    /** [PRIMARY] lightened for text and marks on video (the native player's scan position). */
    val PRIMARY_LIGHT = Color.rgb(0x7F, 0xA8, 0xFF)
    val SECONDARY = Color.rgb(0x26, 0x28, 0x2E)
    val UPDATE_BAR = Color.rgb(0x1D, 0x2B, 0x4D)
    val KEY = Color.rgb(0x3A, 0x3D, 0x45)
    val SHEET = Color.rgb(0x23, 0x26, 0x2D)
    val SHEET_OPTION = Color.rgb(0x2D, 0x30, 0x39)
    val STEP_OFF = Color.rgb(0x44, 0x44, 0x44)

    /** TV safe area: content stays this far from the screen's sides and top/bottom. */
    const val SAFE_SIDE = 48
    const val SAFE_TOP = 27

    /**
     * Phones: the status bar shown, with light (white) status and navigation bar icons, for the app's
     * dark screens. The app's theme is a TV's (full screen), so a phone screen on it had a blank strip
     * where the status bar belongs (the first-run checklist, on Android 17), and the icons left to the
     * theme could come out dark on the dark background. Every phone screen calls this after
     * setContentView.
     */
    fun lightBarIcons(window: Window) {
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.setSystemBarsAppearance(
                0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = window.decorView.systemUiVisibility and
                (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR).inv()
        }
    }

    fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density).toInt()
    fun dpf(context: Context, value: Float): Float = value * context.resources.displayMetrics.density

    fun text(context: Context, label: CharSequence, size: Float, color: Int = TEXT, bold: Boolean = false) = TextView(context).apply {
        text = label
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    /** The "New" chip on a service added since the user last chose (see [ServiceChoice.tvNew]): yellow, bottom left of its picture (the CB² badge is bottom right). */
    fun newBadge(context: Context) = text(context, "New", 13f, Color.BLACK, bold = true).apply {
        background = rounded(Color.parseColor("#FFD814"), dpf(context, 10f))
        setPadding(dp(context, 8), dp(context, 2), dp(context, 8), dp(context, 2))
        elevation = dpf(context, 2f)
    }

    /** Layout params that put a [newBadge] in a FrameLayout's bottom-left corner. */
    fun newBadgeParams(context: Context) = android.widget.FrameLayout.LayoutParams(
        android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
        android.view.Gravity.BOTTOM or android.view.Gravity.START,
    ).apply { setMargins(dp(context, 6), 0, 0, dp(context, 6)) }

    fun rounded(color: Int, radius: Float, strokeWidth: Int = 0, strokeColor: Int = Color.TRANSPARENT) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
        if (strokeWidth > 0) setStroke(strokeWidth, strokeColor)
    }

    /**
     * A TV button: 48 dp pill, blue when [primary]; focus is a white outline and a 4% grow (never
     * colour alone). A disabled button stays focusable (its OK can explain why) at 40% opacity.
     */
    fun button(context: Context, label: CharSequence, primary: Boolean, height: Int = 48, size: Float = 18f, onClick: () -> Unit) =
        TextView(context).apply {
            text = label
            setTextColor(if (primary) Color.WHITE else TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            minHeight = dp(context, height)
            setPadding(dp(context, 24), 0, dp(context, 24), 0)
            val fill = if (primary) PRIMARY else SECONDARY
            val radius = dpf(context, height / 2f)
            val idle = rounded(fill, radius, dp(context, 3), Color.TRANSPARENT)
            val lit = rounded(fill, radius, dp(context, 3), Color.WHITE)
            background = idle
            setOnFocusChangeListener { v, on ->
                v.background = if (on) lit else idle
                v.animate().scaleX(if (on) 1.04f else 1f).scaleY(if (on) 1.04f else 1f).setDuration(150).start()
            }
            setOnClickListener { onClick() }
        }

    /** The TV Settings lists' rows ([ModsActivity], [SettingsActivity]): a card, and focused a lighter one. */
    val ROW = Color.rgb(0x17, 0x19, 0x1E)
    val ROW_FOCUSED = Color.rgb(0x23, 0x27, 0x36)

    /**
     * A TV Settings list's row: [card] a card (a lighter, indented row has none); focused, a white
     * border, a lighter card and 2% larger (in 150 ms, or at once without [animate]).
     */
    fun styleRow(v: View, card: Boolean, focused: Boolean, animate: Boolean = true) {
        val context = v.context
        v.background = rounded(if (focused) ROW_FOCUSED else if (card) ROW else Color.TRANSPARENT, dpf(context, 12f), dp(context, 3),
            if (focused) Color.WHITE else Color.TRANSPARENT)
        val scale = if (focused) 1.02f else 1f
        v.animate().cancel()
        if (!animate || !focused) {
            v.scaleX = scale
            v.scaleY = scale
        } else {
            v.animate().scaleX(scale).scaleY(scale).setDuration(150).start()
        }
    }

    /** The white "CB²" badge of the tiles. */
    fun badge(context: Context, size: Float = 14f) = text(context, "CB²", size, BACKGROUND, bold = true).apply {
        background = rounded(Color.WHITE, dpf(context, 6f))
        setPadding(dp(context, 7), dp(context, 2), dp(context, 7), dp(context, 2))
    }

    /** "[CB²] Commercial Break²", top left of the welcome screen and the picker. */
    fun brand(context: Context) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(badge(context))
        addView(text(context, "Commercial Break²", 20f, bold = true),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { marginStart = dp(context, 10) })
    }

    /** The first-run step indicator: a dot per step, the current one blue, then "Step n of 3". */
    fun steps(context: Context, step: Int, of: Int = 3) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        for (i in 1..of) {
            addView(View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (i == step) PRIMARY else STEP_OFF)
                }
            }, LinearLayout.LayoutParams(dp(context, 10), dp(context, 10)).apply { marginEnd = dp(context, 6) })
        }
        addView(text(context, "Step $step of $of", 14f, DIM))
    }

    /** The tick of a chosen service: a green circle with a check, or an empty grey ring. */
    fun tick(context: Context, size: Int) = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_PX, dp(context, size) * 0.62f)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(BACKGROUND)
        includeFontPadding = false
    }

    fun setTicked(tick: TextView, on: Boolean) {
        val context = tick.context
        tick.text = if (on) "✓" else ""
        tick.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (on) TICK else BACKGROUND)
            setStroke(dp(context, 3), if (on) TICK else TICK_OFF)
        }
    }

    /** Clips a view to rounded corners ([top] or [bottom] false: only the other side's). */
    fun roundCorners(view: View, radius: Float, top: Boolean = true, bottom: Boolean = true) {
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                outline.setRoundRect(0, if (top) 0 else -radius.toInt(), v.width, v.height + if (bottom) 0 else radius.toInt(), radius)
            }
        }
        view.clipToOutline = true
    }
}
