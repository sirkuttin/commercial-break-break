package com.commercialbreakbreak.launcher

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * A panel down the right side of the screen with a list of items, the rest of the screen dimmed
 * behind it (home-screen spec 5.8): a tile's menu, and the lists Settings opens. It's a
 * full-screen see-through dialog of the current activity, so it works over any screen (the home
 * screen, All apps, Settings) without a new activity. Up and Down move between the items, Left
 * and Right do nothing, Select runs one (and closes the panel), Back closes it.
 *
 * [dim]: dims the screen behind. Off over Settings, which is already a panel over a dimmed
 * screen: this one then covers it exactly instead of dimming the home screen twice.
 */
class SidePanel(private val activity: Activity, private val dim: Boolean = true) {

    /** One of the panel's rows: [title] in 18 sp, and a smaller [description] under it, if any. */
    class Item(val title: String, val description: String? = null, val action: () -> Unit)

    /**
     * Shows the panel: [picture] (a tile's banner, or its icon when [banner] is false) and
     * [title] at the top, then [text] (an explanation, if any; it may have bold parts) and
     * [code] (a command to type on a computer, in a dark box), then [items], the focus on the
     * [focus]th (the first, unless said). [onBack] runs when Back closes it (not when an item does).
     */
    fun show(
        title: String, picture: Drawable?, banner: Boolean, items: List<Item>, onBack: (() -> Unit)? = null,
        text: CharSequence? = null, code: String? = null, focus: Int = 0,
    ) {
        val dialog = PanelDialog(activity)
        // The header (picture with the name beside it) stays put; only what's under it scrolls.
        // An app's menu has six items and fits as it is, but All apps may add a seventh.
        val header = header(title, picture, banner)
        val list = column(activity).apply { setPadding(dp(activity, 32), 0, dp(activity, 32), dp(activity, 32)) }
        if (text != null || code != null) list.addView(explanation(text, code))
        val rows = items.map { item ->
            item(activity, item.title, item.description) {
                dialog.dismiss()
                item.action()
            }
        }
        rows.forEach { list.addView(it) }
        dialog.setContentView(screen(activity, list, dim, header))
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            // The panel draws its own dim (the spec's 62%), not the window manager's.
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        if (onBack != null) dialog.setOnCancelListener { onBack() }
        dialog.setOnShowListener { (rows.getOrNull(focus) ?: rows.firstOrNull())?.requestFocus() }
        dialog.show()
    }

    /** The panel's explanation under its title, and the command box (spec 7.6 step 3). */
    private fun explanation(text: CharSequence?, code: String?): View = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(activity, 4), 0, 0, dp(activity, 20))
        if (text != null) {
            addView(TextView(activity).apply {
                this.text = text
                setTextColor(EXPLANATION)
                textSize = 15f
                setLineSpacing(0f, 1.3f)
            })
        }
        if (code != null) {
            addView(TextView(activity).apply {
                this.text = code
                setTextColor(CODE)
                textSize = 12f
                typeface = Typeface.MONOSPACE
                setPadding(dp(activity, 8), dp(activity, 7), dp(activity, 8), dp(activity, 7))
                background = GradientDrawable().apply { setColor(CODE_BOX); cornerRadius = dp(activity, 5).toFloat() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { if (text != null) topMargin = dp(activity, 10) })
        }
    }

    /**
     * The panel's top, pinned: the tile's [picture] 64 dp high with the [title] beside it (not
     * under it, which cost 28 dp more and pushed the sixth item off the screen), or the title
     * alone when there's no picture. UX review P5.
     */
    private fun header(title: String, picture: Drawable?, banner: Boolean): View = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(activity, 32), dp(activity, 32), dp(activity, 32), dp(activity, 16))
        if (picture != null) addView(picture(picture, banner))
        addView(TextView(activity).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            if (picture == null) setPadding(dp(activity, 4), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    }

    /** The tile's banner on a card (114 × 64, 16:9), or its icon (64 × 64). */
    private fun picture(picture: Drawable, banner: Boolean): View {
        // Its own copy: one drawable shared by two views would be drawn at the other's size.
        val copy = picture.constantState?.newDrawable(activity.resources)?.mutate() ?: picture
        val size = if (banner) LinearLayout.LayoutParams(dp(activity, 114), dp(activity, 64))
        else LinearLayout.LayoutParams(dp(activity, 64), dp(activity, 64))
        return ImageView(activity).apply {
            setImageDrawable(copy)
            scaleType = ImageView.ScaleType.FIT_CENTER
            if (banner) {
                background = GradientDrawable().apply { setColor(Look.CARD); cornerRadius = dp(activity, 8).toFloat() }
                clipToOutline = true
            }
            layoutParams = size.apply { marginEnd = dp(activity, 14) }
        }
    }

    /**
     * The panel's window. Left and Right do nothing. Select must start in the panel: the held
     * Select that opened a tile's menu keeps repeating, and its release arrives here, so Select
     * keys count only after a fresh press.
     */
    private class PanelDialog(activity: Activity) : Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen) {
        private var armed = false

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> return true
                in TileViews.SELECT_KEYS -> {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && !event.isLongPress) armed = true
                    if (!armed) return true
                }
            }
            return super.dispatchKeyEvent(event)
        }
    }

    companion object {
        private val EXPLANATION = Color.rgb(0xcf, 0xcf, 0xd4)
        private val CODE = Color.rgb(0xff, 0xd5, 0x4a)
        private val CODE_BOX = Color.rgb(0x11, 0x11, 0x11)

        /** The panel's list: a column with the panel's padding. */
        fun column(context: Context) = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 32), dp(context, 40), dp(context, 32), dp(context, 32))
        }

        /**
         * The whole screen: [list] in a panel on the right, the rest dimmed if [dim]. With a
         * [header], it stays at the top and only [list] scrolls (if it's too tall for the screen).
         */
        fun screen(context: Context, list: View, dim: Boolean, header: View? = null): View = FrameLayout(context).apply {
            if (dim) setBackgroundColor(Look.DIM)
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Look.PANEL)
                if (header != null) addView(header)
                addView(ScrollView(context).apply {
                    isFillViewport = true
                    addView(list)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            }, FrameLayout.LayoutParams(dp(context, Look.PANEL_WIDTH), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.END))
        }

        /**
         * A focusable item, [Look.ITEM_HEIGHT] dp high (more with a [description]): [title] and a
         * smaller description under it, outlined when focused.
         */
        fun item(context: Context, title: String, description: String?, onClick: () -> Unit): View = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            minimumHeight = dp(context, Look.ITEM_HEIGHT)
            setPadding(dp(context, 20), dp(context, 8), dp(context, 20), dp(context, 8))
            background = GradientDrawable().apply { setColor(Look.ITEM); cornerRadius = dp(context, Look.ITEM_CORNER).toFloat() }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(context, 8) }
            addView(TextView(context).apply {
                text = title
                setTextColor(Color.WHITE)
                textSize = 18f
            })
            if (description != null) {
                addView(TextView(context).apply {
                    text = description
                    setTextColor(Color.WHITE)
                    alpha = 0.7f
                    textSize = 14f
                })
            }
            setOnClickListener { onClick() }
            setOnFocusChangeListener { view, hasFocus ->
                (view.background as GradientDrawable).setStroke(if (hasFocus) dp(context, Look.OUTLINE) else 0, Color.WHITE)
            }
        }

        fun dp(context: Context, value: Int) = (value * context.resources.displayMetrics.density).toInt()
    }
}
