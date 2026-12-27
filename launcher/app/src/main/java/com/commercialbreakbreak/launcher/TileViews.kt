package com.commercialbreakbreak.launcher

import android.animation.ValueAnimator
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Draws the launcher's tiles, the same on every screen: a focusable frame that grows and gets an
 * outline when focused, opens its menu when Select is held (or on Menu), and opens what it stands
 * for on Select.
 */
class TileViews(private val activity: Activity) {

    /**
     * The tile being moved (see HomeActivity): its outline is drawn in [MOVING]. The tile itself,
     * not its key: an app that's a favorite has the same key in Favorites and in Apps, and only
     * the one in the row being arranged is outlined. HomeActivity sets it again after each
     * rebuild, before the new tile takes the focus, so the focus change draws it yellow.
     */
    var moving: View? = null

    private val hints = Hints(activity, this)
    private var menuShown = false // Select is held on a tile and its menu opened (see frame)

    /**
     * A tile: the app's banner, or its icon and name on a card when it has no banner. Select opens
     * it, or does [click] instead if given.
     */
    fun card(tile: Tile, width: Int, menu: (() -> Unit)?, focused: ((Boolean) -> Unit)?, click: (() -> Unit)? = null): View {
        val onClick = click ?: { launch(tile.intent, tile.label) }
        val banner = tile.banner ?: return iconCard(tile.icon, tile.label, tile.key, width, width * 9 / 16, menu, focused, onClick = onClick)
        val face = ImageView(activity).apply {
            setImageDrawable(banner)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        return frame(face, tile.key, width, width * 9 / 16, menu, focused, onClick).apply { contentDescription = tile.label }
    }

    /**
     * A card with an icon and a name under it. [iconSize] (px) is the icon's size: by default 40 dp
     * on small cards and 48 on larger ones (the home screen's phone-app squares ask for 48).
     */
    fun iconCard(
        icon: Drawable, name: String, tag: String, width: Int, height: Int,
        menu: (() -> Unit)?, focused: ((Boolean) -> Unit)?,
        iconSize: Int = if (height < dp(100)) dp(40) else dp(48),
        onClick: () -> Unit,
    ): View {
        val face = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(ImageView(context).apply { setImageDrawable(icon) }, LinearLayout.LayoutParams(iconSize, iconSize))
            addView(label(name).apply { if (height < dp(100)) { textSize = 11f; maxLines = 1 } })
        }
        return frame(face, tag, width, height, menu, focused, onClick).apply { contentDescription = name }
    }

    fun label(text: String) = TextView(activity).apply {
        this.text = text
        setTextColor(Color.WHITE)
        textSize = 14f
        gravity = Gravity.CENTER
        maxLines = 2
        setPadding(dp(8), dp(6), dp(8), 0)
    }

    /**
     * The focusable frame every tile sits in. [focused] hears when it gains or loses the focus. A
     * screen reader is told nothing about [face], so give the frame a contentDescription.
     */
    fun frame(
        face: View, tag: String, width: Int, height: Int,
        menu: (() -> Unit)?, focused: ((Boolean) -> Unit)?, onClick: () -> Unit,
    ): View = FrameLayout(activity).apply {
        this.tag = tag
        isFocusable = true
        background = GradientDrawable().apply { setColor(Look.CARD); cornerRadius = dp(8).toFloat() }
        foreground = ring()
        // The frame's contentDescription speaks for the tile: its pictures and words aren't said again.
        face.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addView(face, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        layoutParams = LinearLayout.LayoutParams(width, height).apply { marginEnd = dp(16) }
        clipToOutline = true
        outlineProvider = ViewOutlineProvider.BACKGROUND
        setOnClickListener { onClick() }
        // Held Select is told by the key's repeats (or adb's long-press flag), not by View's
        // long-click timer, which adb's quick long press never reaches. Its release then must
        // not also open the app. A tile without a menu takes a held Select the same way, but
        // does nothing with it: it doesn't act as a plain Select (Menu does nothing there too).
        setOnKeyListener { _, keyCode, event ->
            hints.key()
            when {
                keyCode == KeyEvent.KEYCODE_MENU && menu != null -> {
                    if (event.action == KeyEvent.ACTION_UP) menu()
                    true
                }
                keyCode !in SELECT_KEYS -> false
                // A new press (the menu's dialog usually gets the last one's release).
                event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && !event.isLongPress -> {
                    menuShown = false
                    false
                }
                event.action == KeyEvent.ACTION_DOWN && (event.repeatCount > 0 || event.isLongPress) -> {
                    if (!menuShown) {
                        menuShown = true
                        menu?.invoke()
                    }
                    true
                }
                event.action == KeyEvent.ACTION_UP && menuShown -> {
                    menuShown = false
                    true
                }
                else -> false
            }
        }
        setOnFocusChangeListener { view, hasFocus ->
            val scale = if (hasFocus) 1.1f else 1f
            view.animate().scaleX(scale).scaleY(scale).setDuration(150).start()
            outline(view, hasFocus)
            view.elevation = if (hasFocus) dp(8).toFloat() else 0f
            hints.focus(view, hasFocus)
            focused?.invoke(hasFocus)
        }
    }

    /**
     * The focus ring, drawn as a tile's foreground: two strokes. The outer one is 3 dp (white, or
     * [MOVING] yellow) with 8 dp corners, as the tile itself. Directly inside it sits a 2 dp ring
     * in the page's own colour ([Look.BACKGROUND]) with 5 dp corners (the outer corner less its
     * 3 dp), so on a near-white banner (Play Store, YouTube) the white ring doesn't merge with the
     * banner: you see a white frame, a thin dark line, then the banner. On a dark or coloured
     * banner the dark line is nearly invisible. No colour, no glow (review 2026-12-07, section 3).
     *
     * This is the simple version of the review's two: both rings are a foreground over the banner,
     * so they cover the banner's outer 5 dp (about 3% of its width). Drawing them outside the tile
     * would keep full-bleed art untouched, but needs a non-clipping parent for every tile and room
     * between neighbours (the gap is 12 dp, the growth already takes some); on the Shield's
     * banners the 5 dp is spared without loss, so the simple one was taken.
     */
    private fun ring(): Drawable {
        val outer = GradientDrawable().apply { cornerRadius = dp(8).toFloat() }
        val inner = GradientDrawable().apply { cornerRadius = dp(5).toFloat() }
        return LayerDrawable(arrayOf(outer, inner)).apply { setLayerInset(1, dp(3), dp(3), dp(3), dp(3)) }
    }

    /**
     * Draws [view]'s outline: white when focused, [MOVING] while it's the tile being moved, each
     * with the dark inner ring (see [ring]).
     */
    fun outline(view: View, hasFocus: Boolean) {
        val moving = view === moving
        val on = hasFocus || moving
        val layers = view.foreground as LayerDrawable
        (layers.getDrawable(0) as GradientDrawable).setStroke(if (on) dp(3) else 0, if (moving) MOVING else Color.WHITE)
        (layers.getDrawable(1) as GradientDrawable).setStroke(if (on) dp(2) else 0, Look.BACKGROUND)
        // A progress bar along the tile's bottom sits just above the ring, which would cover it.
        view.findViewWithTag<View>(BAR)?.translationY = if (on) -dp(5).toFloat() else 0f
    }

    fun launch(intent: Intent, name: String) {
        try {
            activity.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Can't open $name: $intent", e)
            Toast.makeText(activity, "Can't open $name", Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to open $name: $intent", e)
            Toast.makeText(activity, "Can't open $name", Toast.LENGTH_SHORT).show()
        }
    }

    fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    /**
     * A home-screen row of tiles that slides sideways only when told to ([reveal]), never by
     * itself: Android's own scrolling (on focus, on a layout change) is switched off. So the row
     * moves only as far as needed for the focused tile to show whole between the screen's
     * [margin]s (home-screen spec, section 4), and the focused tile's name can be placed where the
     * tile will end up before the slide has finished.
     */
    class Row(context: Context, private val margin: Int) : HorizontalScrollView(context) {
        /** Where the row is sliding to, or sits. */
        var target = 0
            private set
        private var slide: ValueAnimator? = null

        /** Where the focused tile's right edge may be at most, px from the left; null: the margin. */
        var limit: Int? = null

        /**
         * Room after the last tile, so the row can slide further than its margin (the corner video
         * window). Set it before [startAt], or the old place is cut short.
         */
        var endRoom: Int
            get() = paddingRight
            set(value) = setPadding(paddingLeft, paddingTop, value, paddingBottom)
        private var placed = false // laid out once, so scrolling means something

        init {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }

        override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int = 0

        /**
         * Where a rebuilt row starts (the old row's place, so a rebuild doesn't make it jump back
         * to its start). Before its first layout a scroll would be lost, so it's applied then.
         */
        fun startAt(x: Int) {
            target = x
            if (placed) scrollTo(x, 0)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            super.onLayout(changed, l, t, r, b)
            if (!placed) {
                placed = true
                scrollTo(target, 0)
                target = scrollX // as far as the row really goes
            }
        }

        /** Where the row's scroll must be for [tile] (one of its tiles) to show whole. */
        fun scrollFor(tile: View): Int {
            val content = getChildAt(0) ?: return 0
            return HomeLayout.rowScroll(target, content.left + tile.left, tile.width, content.right, margin,
                limit ?: (width - margin))
        }

        /** Where [tile] is on screen once the row has slid to it: its left and right, in px. */
        fun placeOf(tile: View): Pair<Int, Int> {
            val content = getChildAt(0) ?: return 0 to 0
            val left = content.left + tile.left - scrollFor(tile)
            return left to left + tile.width
        }

        /** Slides (or, with [animate] false, jumps) so [tile] shows whole. */
        fun reveal(tile: View, animate: Boolean) = slideTo(scrollFor(tile), animate)

        fun slideTo(x: Int, animate: Boolean) {
            slide?.cancel()
            target = x
            if (!animate || scrollX == x) {
                scrollTo(x, 0)
                return
            }
            slide = ValueAnimator.ofInt(scrollX, x).apply {
                duration = SLIDE_MS
                interpolator = DecelerateInterpolator()
                addUpdateListener { scrollTo(it.animatedValue as Int, 0) }
                start()
            }
        }
    }

    /**
     * A page scrolling up and down (All apps) a little further than Android would, so the focused
     * tile, grown and outlined, stays clear of the page's ends instead of being cut off there.
     */
    class Page(context: Context, private val margin: Int) : ScrollView(context) {
        override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int =
            super.computeScrollDeltaToGetChildRectOnScreen(Rect(rect).apply { inset(0, -margin) })
    }

    companion object {
        private const val TAG = "Tiles"

        /** The tag of a progress bar along a tile's bottom: [outline] lifts it clear of the ring. */
        const val BAR = "bar"
        val SELECT_KEYS = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)
        val MOVING = Color.rgb(0xff, 0xd4, 0x00)

        /** How long the home screen's rows and page take to slide (spec section 4: about 200 ms). */
        const val SLIDE_MS = 200L
    }
}
