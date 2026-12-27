package com.commercialbreakbreak.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The two Favorites tiles that aren't an app's banner (home-screen spec 5.3): Get Commercial
 * Break², while it isn't installed, and a service Commercial Break² no longer has. Both are
 * TileViews frames, so they grow and get the white outline like every other tile.
 */
class Cb2Tiles(private val context: Context, private val views: TileViews) {

    private var getTile: View? = null // the Get tile on screen
    private var getStatus: TextView? = null // the Get tile on screen: its small line
    private var getTrack: View? = null // and its progress bar
    private var getFill: View? = null
    private var getRest: View? = null

    /**
     * Get Commercial Break²: dark grey (#1D1D22 to #3A3A42), a yellow download arrow, "Get
     * Commercial Break²" and [status] under it ("Ad-free streaming"; "Downloading… 60%" while it
     * downloads, with a 4 dp yellow progress bar along the bottom, see [status]), the white CB²
     * pill in the top-right corner. No menu ([TileViews.frame] without one), and it isn't a
     * favorite, so it can't be moved or removed.
     */
    fun get(tag: String, width: Int, status: String, progress: Int?, focused: ((Boolean) -> Unit)?, onClick: () -> Unit): View {
        val small = line(status, 10.5f, Color.rgb(0xcc, 0xcc, 0xcc), bold = false)
        val words = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_download)
                setColorFilter(YELLOW, PorterDuff.Mode.SRC_IN)
            }, LinearLayout.LayoutParams(views.dp(26), views.dp(26)).apply { bottomMargin = views.dp(4) })
            addView(line("Get Commercial Break²", 13.5f, Color.WHITE, bold = true))
            addView(small)
        }
        val fill = View(context).apply { setBackgroundColor(YELLOW) }
        val rest = View(context)
        val track = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            this.tag = TileViews.BAR
            setBackgroundColor(Color.argb(51, 255, 255, 255))
            addView(fill, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0f))
            addView(rest, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 100f))
        }
        getStatus = small
        getTrack = track
        getFill = fill
        getRest = rest
        status(status, progress)
        val face = FrameLayout(context).apply {
            addView(words, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(track, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, views.dp(4), Gravity.BOTTOM))
            addView(TextView(context).apply {
                text = "CB²"
                setTextColor(Color.BLACK)
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                includeFontPadding = false
                setPadding(views.dp(6), views.dp(2), views.dp(6), views.dp(2))
                background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = views.dp(7).toFloat() }
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END)
                .apply { topMargin = views.dp(6); rightMargin = views.dp(6) })
        }
        return views.frame(face, tag, width, width * 9 / 16, null, focused, onClick).apply {
            getTile = this
            contentDescription = spoken(status)
            (background as GradientDrawable).apply {
                orientation = GradientDrawable.Orientation.TL_BR
                colors = intArrayOf(Color.rgb(0x1d, 0x1d, 0x22), Color.rgb(0x3a, 0x3a, 0x42))
            }
        }
    }

    /**
     * Changes the Get tile on screen in place (no rebuild, so the focus stays): its small line, and
     * its progress bar at [progress] percent (null: no bar; -1, the size not known yet: an empty bar).
     */
    fun status(status: String, progress: Int?) {
        getStatus?.text = status
        getTile?.contentDescription = spoken(status)
        getTrack?.visibility = if (progress != null) View.VISIBLE else View.GONE
        if (progress != null) {
            val done = progress.coerceIn(0, 100)
            (getFill?.layoutParams as? LinearLayout.LayoutParams)?.weight = done.toFloat()
            (getRest?.layoutParams as? LinearLayout.LayoutParams)?.weight = (100 - done).toFloat()
            getTrack?.requestLayout()
        }
    }

    /**
     * A favorite Commercial Break² no longer has: its last known [banner] (or, without one, its
     * [label]) greyed (grayscale, 30% opacity), with a black pill across the bottom, "Not in
     * Commercial Break² any more". No menu: Select ([onClick]) opens the panel that offers to
     * remove it.
     */
    fun dropped(key: String, label: String, banner: Drawable?, width: Int, focused: ((Boolean) -> Unit)?, onClick: () -> Unit): View {
        val picture = if (banner != null) {
            ImageView(context).apply {
                setImageDrawable(banner)
                scaleType = ImageView.ScaleType.FIT_CENTER
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            }
        } else {
            views.label(label).apply { gravity = Gravity.CENTER }
        }
        picture.alpha = 0.3f
        val face = FrameLayout(context).apply {
            addView(picture, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(TextView(context).apply {
                text = "Not in Commercial Break² any more"
                setTextColor(Color.WHITE)
                textSize = 10.5f
                gravity = Gravity.CENTER
                maxLines = 2
                includeFontPadding = false
                setPadding(views.dp(5), views.dp(2), views.dp(5), views.dp(2))
                background = GradientDrawable().apply { setColor(Color.argb(204, 0, 0, 0)); cornerRadius = views.dp(5).toFloat() }
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
                leftMargin = views.dp(6)
                rightMargin = views.dp(6)
                bottomMargin = views.dp(6)
            })
        }
        return views.frame(face, key, width, width * 9 / 16, null, focused, onClick).apply {
            contentDescription = "$label, not in Commercial Break² any more"
        }
    }

    /** What a screen reader says for the Get tile: its name and its small line ("Downloading… 60%"). */
    private fun spoken(status: String) = "Get Commercial Break², $status"

    private fun line(text: String, size: Float, color: Int, bold: Boolean) = TextView(context).apply {
        this.text = text
        setTextColor(color)
        textSize = size
        if (bold) typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        // Two lines if a TV's font is too wide for the tile, rather than cut off.
        maxLines = 2
        includeFontPadding = false
        setPadding(views.dp(3), views.dp(2), views.dp(3), 0)
    }

    companion object {
        /** The Get tile's tag, and the caption its row shows after the title while it's there (UX review P6). */
        const val GET_TAG = "get-cb2"
        const val GET_CAPTION = "Commercial Break² gives you ad-free YouTube, Tubi, Pluto TV, Paramount+ and Prime Video here."
        private val YELLOW = Color.rgb(0xff, 0xd5, 0x4a)
    }
}
