package com.commercialbreakbreak.launcher

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * The home screen's sizes, in dp on a 960 × 540 dp screen (home-screen spec, section 3). Five
 * banners make the width exactly: 46 + 5 × 164 + 4 × 12 + 46 = 960.
 */
object HomeSizes {
    const val MARGIN = 46 // left and right
    const val BANNER_WIDTH = 164 // banners are 164 × 92
    const val SQUARE = 92 // phone apps (and Inputs, TV shortcuts) are 92 × 92
    const val GAP = 12 // between tiles
    const val TITLE_SPACE = 30 // from a row title's top to its tiles
    // Under the tiles, for the focused tile's name. The spec says 32, which put the name right on
    // the next row's title; the owner agreed to 16 more on the Shield (2026-11-30).
    const val NAME_SPACE = 48
    const val NAME_DROP = 10 // from the tile's bottom to its name
    // The first row title's top, with the page at the top. 145 was the owner's "rows lower" and
    // is still what the page uses while the message bar shows something: the bar sits at
    // MessageBar.TOP (75) and is MessageBar.HEIGHT (50) high, so it needs the 145. With nothing to
    // say the header is only 110, which lifts every row 35 dp and brings the Apps row (about
    // 515 to 607 dp at 145, on a 540 dp screen) much nearer the first screen (UX review P1,
    // option b; the owner approved it 2026-12-07). The price: the bar appearing or going moves the
    // rows by 35 dp (spec 5.12). Use [firstTitle], never these two directly.
    const val FIRST_TITLE = 110
    const val FIRST_TITLE_WITH_BAR = 145

    /** The header's height for the page: [FIRST_TITLE_WITH_BAR] while a message shows, else [FIRST_TITLE]. */
    fun firstTitle(messageShowing: Boolean) = if (messageShowing) FIRST_TITLE_WITH_BAR else FIRST_TITLE
    const val FOCUSED_ROW = 246 // where the focused row's tiles sit once the page has to move
    const val PAGE_END = 32 // below the last row: 12 more than before, so a TV that crops its edge leaves the last row clear (UX review P12)
}

/**
 * The home screen's page: the top bar and the rows, scrolling up and down only when told to
 * ([slideTo]). Android's own scrolling (towards the focus, on a layout change) is switched off:
 * HomeActivity decides where the page sits (spec section 4: at the top while the focused row fits,
 * otherwise with its tiles 246 dp down).
 */
class HomePage(context: Context) : ScrollView(context) {
    private var slide: ValueAnimator? = null

    init {
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        isFillViewport = true
    }

    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int = 0

    /** How far down the page can go: never past its end. */
    val most: Int get() = ((getChildAt(0)?.height ?: 0) - height).coerceAtLeast(0)

    /** Slides (about 200 ms; or, with [animate] false, jumps) so the page's [y] is at the top. */
    fun slideTo(y: Int, animate: Boolean) {
        slide?.cancel()
        val to = y.coerceIn(0, most)
        if (!animate || scrollY == to) {
            scrollTo(0, to)
            return
        }
        slide = ValueAnimator.ofInt(scrollY, to).apply {
            duration = TileViews.SLIDE_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { scrollTo(0, it.animatedValue as Int) }
            start()
        }
    }
}

/**
 * One row of the home screen: its title, its tiles in a [TileViews.Row] that slides sideways, and
 * the line under it that shows the focused tile's name. [key] tells the same row apart across
 * rebuilds ("favorites"), so the focus and the row's place survive one.
 */
class HomeLine(context: Context, private val views: TileViews, val key: String, title: String) {

    val row = TileViews.Row(context, views.dp(HomeSizes.MARGIN))
    private val strip = LinearLayout(context)
    private val name = TextView(context)
    private val caption = TextView(context) // grey, after the title

    /** The tiles, left to right: each is the focusable view itself. */
    var tiles: List<View> = emptyList()
        private set

    /** The whole row: title, tiles and the name line. Nothing clips a focused tile as it grows. */
    val view: LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        clipToPadding = false
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            setPadding(views.dp(HomeSizes.MARGIN), 0, views.dp(HomeSizes.MARGIN), 0)
            addView(TextView(context).apply {
                text = title
                setTextColor(Color.WHITE)
                textSize = 18f
                typeface = Typeface.DEFAULT_BOLD
                // The text's own top 30 dp above the tiles, so a focused tile's growth never reaches it.
                includeFontPadding = false
                maxLines = 1
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            // Next to the title, on its baseline, so it moves nothing (see [setTiles]).
            addView(caption.apply {
                setTextColor(Look.SUBTITLE)
                textSize = 13f
                includeFontPadding = false
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                visibility = View.GONE
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = views.dp(16) })
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, views.dp(HomeSizes.TITLE_SPACE)))
        addView(row.apply {
            clipChildren = false
            clipToPadding = false
            // The row spans the screen; its tiles start and end at the margins and slide under them.
            setPadding(views.dp(HomeSizes.MARGIN), 0, views.dp(HomeSizes.MARGIN), 0)
            addView(strip.apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
            })
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(name.apply {
            setTextColor(Color.WHITE)
            textSize = 17f
            includeFontPadding = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, views.dp(HomeSizes.NAME_SPACE)))
    }

    /** Where the tiles' top is on the page, in px. */
    val tilesTop: Int get() = view.top + row.top

    /**
     * Puts [cards] in the row, 12 dp apart. Left from the first and Right from the last go nowhere
     * (HomeActivity handles the D-pad itself; this is in case a key reaches the tiles another way).
     */
    fun setTiles(cards: List<View>) {
        tiles = cards
        // Get Commercial Break²'s one-sentence caption, in the title line (UX review P6).
        if (cards.any { it.tag == Cb2Tiles.GET_TAG }) {
            caption.text = Cb2Tiles.GET_CAPTION
            caption.visibility = View.VISIBLE
        }
        cards.forEachIndexed { i, card ->
            val place = card.layoutParams as? LinearLayout.LayoutParams
                ?: LinearLayout.LayoutParams(card.layoutParams ?: ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            place.marginStart = 0
            place.marginEnd = if (i < cards.lastIndex) views.dp(HomeSizes.GAP) else 0
            if (card.id == View.NO_ID) card.id = View.generateViewId()
            strip.addView(card, place)
        }
        cards.firstOrNull()?.let { it.nextFocusLeftId = it.id }
        cards.lastOrNull()?.let { it.nextFocusRightId = it.id }
    }

    /** A tile's focus listener that shows [text] under the row while the tile has the focus. */
    fun named(text: String): (Boolean) -> Unit = { hasFocus ->
        if (hasFocus) {
            name.text = text
            tiles.firstOrNull { it.isFocused }?.let { placeName(it) }
        } else if (name.text == text) {
            name.text = ""
        }
    }

    /**
     * Lines the name up with [tile] where the tile will be once the row has slid: 10 dp under it,
     * starting at its left edge, or ending at its right edge when it's in the right half of the
     * screen (so a long name never runs off the screen).
     */
    fun placeName(tile: View) {
        val width = view.width
        if (width == 0) return // not laid out yet: HomeActivity places it again after the layout
        val (left, right) = row.placeOf(tile)
        val top = views.dp(HomeSizes.NAME_DROP)
        if ((left + right) / 2 > width / 2) {
            name.gravity = Gravity.END or Gravity.TOP
            name.setPadding(views.dp(HomeSizes.MARGIN) / 2, top, (width - right).coerceAtLeast(0), 0)
        } else {
            name.gravity = Gravity.START or Gravity.TOP
            name.setPadding(left.coerceAtLeast(0), top, views.dp(HomeSizes.MARGIN) / 2, 0)
        }
    }
}
