package com.commercialbreakbreak.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The note "✓ Settings applied", bottom left for 2 s (never top right, the controller prompt's
 * corner): a service shows it when a change made on its Settings screen reloaded or rebuilt it.
 * Purely a picture: it never takes focus or touches.
 */
class SettingsApplied(context: Context) : LinearLayout(context) {

    private val tv = Device.isTv(context)

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = false
        isClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        background = GradientDrawable().apply {
            setColor(Color.rgb(0x23, 0x26, 0x2D))
            cornerRadius = dp(22).toFloat()
            setStroke(dp(1), Color.rgb(0x3A, 0x3D, 0x45))
        }
        setPadding(dp(20), 0, dp(20), 0)
        addView(text("✓", Color.rgb(0x35, 0xC4, 0x6A), Typeface.DEFAULT_BOLD))
        addView(text("Settings applied", Color.rgb(0xF2, 0xF2, 0xF2), Typeface.create("sans-serif-medium", Typeface.NORMAL)),
            LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(10) })
        alpha = 0f
    }

    /** Where it sits: the TV's safe area (48 dp in, 27 dp up), or a phone's corner above its navigation. */
    fun layoutParams() = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44), Gravity.BOTTOM or Gravity.START).apply {
        marginStart = dp(if (tv) 48 else 16)
        bottomMargin = dp(if (tv) 27 else 24)
    }

    /** Fades in (200 ms), stays 2 s, fades out and goes. */
    fun show() {
        post {
            // A phone draws under its navigation bar: keep above it.
            @Suppress("DEPRECATION") // WindowInsets.getInsets(Type) is API 30
            val bottom = if (tv) 0 else rootWindowInsets?.systemWindowInsetBottom ?: 0
            if (bottom > 0) (layoutParams as? FrameLayout.LayoutParams)?.let {
                it.bottomMargin += bottom
                layoutParams = it
            }
            animate().alpha(1f).setDuration(FADE_MS).start()
            // Timed here rather than as the animation's delay, which the animator scale would shorten.
            postDelayed({
                animate().alpha(0f).setDuration(FADE_MS).withEndAction { (parent as? ViewGroup)?.removeView(this) }.start()
            }, FADE_MS + SHOW_MS)
        }
    }

    private fun text(label: String, colour: Int, face: Typeface) = TextView(context).apply {
        text = label
        setTextColor(colour)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        typeface = face
        includeFontPadding = false
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val FADE_MS = 200L
        const val SHOW_MS = 2000L
    }
}
