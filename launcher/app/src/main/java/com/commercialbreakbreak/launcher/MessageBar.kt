package com.commercialbreakbreak.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The home screen's message bar (home-screen spec 5.12): the one place the launcher tells the
 * user something, in the space between the top bar and the first row. An icon, the message and
 * at most two pill buttons, or, for a download, a progress bar instead of buttons. Hidden while
 * there's nothing to say; it sits in the space above the rows. That space is 145 dp high while
 * the bar shows and 110 dp otherwise, so showing or hiding it moves the rows by 35 dp
 * ([visibilityChanged]).
 *
 * One message at a time: [show] replaces whatever was showing. A message can carry a [Message.key]
 * so whoever showed it can take it away later without taking away a newer one ([hide] with that
 * key), e.g. "offline" goes when the network is back, but not if an update message replaced it.
 *
 * The focus never moves here by itself. HomeActivity moves it onto [buttons] (Up from the first
 * row, Down from the top bar) and away again; if the buttons go while one has the focus,
 * [focusLeaving] is called first so HomeActivity can put the focus back in the first row.
 *
 * ```
 * bar.show(MessageBar.Message(MessageBar.Kind.TROUBLE, R.drawable.ic_wifi_off, "No internet.",
 *     buttons = listOf("Network settings" to { openSettings() }), key = "offline"))
 * bar.show(MessageBar.Message(MessageBar.Kind.NORMAL, R.drawable.ic_download, "Downloading…", progress = 0))
 * bar.progress(60)
 * bar.hide("offline")
 * ```
 */
class MessageBar(context: Context, private val views: TileViews) {

    /** How the bar looks: [NORMAL] (blue-grey, blue icon) for news, [TROUBLE] (brown, orange icon) for failures. */
    enum class Kind(val background: Int, val icon: Int) {
        NORMAL(Color.rgb(0x26, 0x30, 0x3f), Color.rgb(0x8a, 0xb4, 0xf8)),
        TROUBLE(Color.rgb(0x3b, 0x2b, 0x1d), Color.rgb(0xff, 0xb7, 0x4d)),
    }

    /**
     * What the bar says. [icon] is a white drawable (tinted with the [kind]'s colour); [buttons]
     * are at most two (label and what Select on it does; the bar stays unless the action hides
     * it); [progress] (0 to 100) shows a progress bar instead of the buttons; [key] names the
     * message for [hide].
     */
    class Message(
        val kind: Kind,
        val icon: Int,
        val text: CharSequence,
        val buttons: List<Pair<String, () -> Unit>> = emptyList(),
        val progress: Int? = null,
        val key: String? = null,
    )

    /** What's showing, or null when the bar is hidden. */
    var current: Message? = null
        private set

    /** The buttons showing, left to right; empty while hidden or showing a progress bar. */
    var buttons: List<View> = emptyList()
        private set

    /** Set by HomeActivity: the buttons are about to go while one has the focus. */
    var focusLeaving: (() -> Unit)? = null

    /**
     * Set by HomeActivity: the bar has just appeared or gone (not when one message replaces
     * another). The rows sit 35 dp lower while it shows (see [HomeSizes.FIRST_TITLE]), so the
     * page makes room for it, or takes the room back.
     */
    var visibilityChanged: (() -> Unit)? = null

    private val icon = ImageView(context)
    private val text = TextView(context)
    private val buttonRow = LinearLayout(context)
    private val track = LinearLayout(context)
    private val fill = View(context)
    private val rest = View(context)

    /** The bar itself, 868 × 50 dp; HomeActivity places it 75 dp from the top of the page. */
    val view: LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        visibility = View.GONE
        clipChildren = false
        clipToPadding = false
        background = GradientDrawable().apply { cornerRadius = views.dp(8).toFloat() }
        setPadding(views.dp(16), 0, views.dp(12), 0)
        addView(icon, LinearLayout.LayoutParams(views.dp(22), views.dp(22)))
        addView(text.apply {
            setTextColor(Color.WHITE)
            textSize = 15f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = views.dp(12)
            marginEnd = views.dp(12)
        })
        // A download's progress: a 4 dp line, yellow (spec 8: yellow only for progress bars).
        addView(track.apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply { setColor(Color.argb(51, 255, 255, 255)); cornerRadius = views.dp(2).toFloat() }
            clipToOutline = true
            addView(fill.apply { setBackgroundColor(PROGRESS) }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0f))
            addView(rest, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 100f))
        }, LinearLayout.LayoutParams(views.dp(PROGRESS_WIDTH), views.dp(4)).apply { marginEnd = views.dp(4) })
        addView(buttonRow.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT))
    }

    /** Shows [message] in place of whatever was showing. */
    fun show(message: Message) {
        require(message.buttons.size <= 2) { "The message bar has room for two buttons" }
        val focusedAt = buttons.indexOfFirst { it.isFocused }
        val keepFocus = focusedAt >= 0 && message.progress == null && message.buttons.isNotEmpty()
        if (focusedAt >= 0 && !keepFocus) focusLeaving?.invoke()
        val appearing = current == null
        current = message
        (view.background as GradientDrawable).setColor(message.kind.background)
        icon.setImageResource(message.icon)
        icon.setColorFilter(message.kind.icon, PorterDuff.Mode.SRC_IN)
        text.text = message.text
        buttonRow.removeAllViews()
        buttons = if (message.progress != null) emptyList() else message.buttons.mapIndexed { i, (label, action) ->
            button(label, action).also { buttonRow.addView(it, buttonPlace(first = i == 0)) }
        }
        track.visibility = if (message.progress != null) View.VISIBLE else View.GONE
        message.progress?.let { progress(it) }
        view.visibility = View.VISIBLE
        if (keepFocus) buttons[focusedAt.coerceAtMost(buttons.lastIndex)].requestFocus()
        if (appearing) visibilityChanged?.invoke()
    }

    /** Hides the bar: whatever shows if [key] is null, otherwise only the message with that key. */
    fun hide(key: String? = null) {
        val showing = current ?: return
        if (key != null && showing.key != key) return
        if (buttons.any { it.isFocused }) focusLeaving?.invoke()
        current = null
        buttons = emptyList()
        buttonRow.removeAllViews()
        view.visibility = View.GONE
        visibilityChanged?.invoke()
    }

    /** Moves the progress bar of the message showing (one shown with a progress) to [percent]. */
    fun progress(percent: Int) {
        val done = percent.coerceIn(0, 100)
        (fill.layoutParams as LinearLayout.LayoutParams).weight = done.toFloat()
        (rest.layoutParams as LinearLayout.LayoutParams).weight = (100 - done).toFloat()
        track.requestLayout()
    }

    /** A pill button, 118 × 32 dp (wider if its label needs it), white with dark text when focused. */
    private fun button(label: String, action: () -> Unit): View = TextView(view.context).apply {
        text = label
        textSize = 14f
        maxLines = 1
        gravity = Gravity.CENTER
        minWidth = views.dp(118)
        setPadding(views.dp(10), 0, views.dp(10), 0)
        setTextColor(Color.WHITE)
        isFocusable = true
        id = View.generateViewId()
        background = GradientDrawable().apply { setColor(BUTTON); cornerRadius = views.dp(16).toFloat() }
        setOnClickListener { action() }
        setOnFocusChangeListener { v, hasFocus ->
            val scale = if (hasFocus) 1.06f else 1f
            v.animate().scaleX(scale).scaleY(scale).setDuration(150).start()
            (v.background as GradientDrawable).setColor(if (hasFocus) Color.WHITE else BUTTON)
            (v as TextView).setTextColor(if (hasFocus) FOCUSED_TEXT else Color.WHITE)
        }
    }

    private fun buttonPlace(first: Boolean) =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, views.dp(32)).apply { if (!first) marginStart = views.dp(8) }

    companion object {
        /** The bar's place on the page, in dp (spec 5.12): margin to margin, between the top bar and the first row. */
        const val TOP = 75
        const val WIDTH = 868
        const val HEIGHT = 50

        /** A download's progress bar width, in dp (spec 7.3). */
        private const val PROGRESS_WIDTH = 260
        private val PROGRESS = Color.rgb(0xff, 0xd5, 0x4a)
        private val BUTTON = Color.rgb(0x3a, 0x45, 0x56)
        private val FOCUSED_TEXT = Color.rgb(0x14, 0x14, 0x16)

        /** Where a bar of [views]' sizes goes in the page's top space (a FrameLayout). */
        fun place(views: TileViews) = FrameLayout.LayoutParams(views.dp(WIDTH), views.dp(HEIGHT), Gravity.TOP or Gravity.START).apply {
            topMargin = views.dp(TOP)
            leftMargin = views.dp(HomeSizes.MARGIN)
        }
    }
}
