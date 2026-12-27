package com.commercialbreakbreak.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * The home screen's "Continue watching" row (home-screen spec 5.4): what the user was watching in
 * Commercial Break²'s services, newest first, at most [MAX] tiles. Select opens that service at
 * that item; Hold Select offers Resume, Remove from Continue watching and Hide this row.
 *
 * The list is CB²'s (docs/cb2-contract.md section 7, contract 2): only CB² knows it, and Android
 * keeps other apps' lists from a launcher. The row shows only while there is something in it, so
 * with a CB² that doesn't offer the list (contract 1 or older) it simply isn't there. CB² can't be
 * written to, so removals are remembered here, by item and the time it was last watched: it
 * comes back when CB² reports a later time.
 */
class ContinueWatching(private val activity: Activity) : HomeRow {

    override val title = "Continue watching"

    override var changed: (() -> Unit)? = null

    /** One item of the list: see the contract for the columns. */
    class Item(
        val id: String,
        val title: String,
        val picture: String?,
        val positionMs: Long,
        val durationMs: Long,
        val live: Boolean,
        val lastWatched: Long,
        val intent: Intent,
    )

    private val handler = Handler(Looper.getMainLooper())
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            changed?.invoke()
        }
    }

    private var items: List<Item> = emptyList()
    private var services: List<Tile> = emptyList()
    private var currentKey = ""
    private var source: Uri? = null
    private var observing: Uri? = null
    private var started = false

    override val key: String get() = currentKey

    override fun start() {
        started = true
        observe()
    }

    override fun stop() {
        started = false
        observe()
    }

    override fun load(cb2: Apps.Cb2) {
        services = cb2.services
        val shows = cb2.installed && HomeRowsChoice.on(activity, HomeRowsChoice.Row.CONTINUE_WATCHING)
        source = if (!shows) null else Cb2Updates.debugContinue(activity) ?: CONTINUE.takeIf { cb2.contract >= 2 }
        items = source?.let { read(it) }.orEmpty()
        currentKey = items.joinToString(";") { "${it.id}|${it.lastWatched}|${it.positionMs}" }
        observe()
    }

    /** Listens to the list's address while the home screen is in front, so a change shows at once. */
    private fun observe() {
        val wanted = if (started) source?.let { if (it.authority == DEBUG_AUTHORITY) DEBUG_BASE else CONTINUE } else null
        if (wanted == observing) return
        activity.contentResolver.unregisterContentObserver(observer)
        observing = wanted
        if (wanted != null) activity.contentResolver.registerContentObserver(wanted, true, observer)
    }

    /**
     * CB²'s list, newest first, without what was removed here and not watched since, and at most
     * [MAX]. A row that can't be understood (no id, title or CB² intent) is skipped. Null if the
     * list can't be read.
     */
    private fun read(uri: Uri): List<Item>? {
        val cursor = try {
            activity.contentResolver.query(uri, null, null, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "Can't read Commercial Break²'s Continue watching", e)
            null
        } ?: return null
        val listed = mutableListOf<Item>()
        cursor.use {
            fun column(name: String) = it.getColumnIndex(name)
            val id = column("id")
            val title = column("title")
            val picture = column("picture")
            val position = column("position_ms")
            val duration = column("duration_ms")
            val live = column("live")
            val last = column("last_watched")
            val intent = column("intent")
            if (id < 0 || title < 0 || intent < 0) return null
            while (it.moveToNext()) {
                val resume = resumeIntent(it.getString(intent)) ?: continue
                listed += Item(
                    id = it.getString(id)?.takeIf { s -> s.isNotEmpty() } ?: continue,
                    title = it.getString(title)?.takeIf { s -> s.isNotEmpty() } ?: continue,
                    picture = if (picture >= 0) it.getString(picture)?.takeIf { s -> s.isNotEmpty() } else null,
                    positionMs = if (position >= 0) it.getLong(position) else 0,
                    durationMs = if (duration >= 0) it.getLong(duration) else 0,
                    live = live >= 0 && it.getInt(live) == 1,
                    lastWatched = if (last >= 0) it.getLong(last) else 0,
                    intent = resume,
                )
            }
        }
        forgetRemoved(listed.map { it.id }.toSet())
        val removed = prefs().all
        return listed.sortedByDescending { it.lastWatched }
            .filter { item -> ((removed[REMOVED + item.id] as? Long) ?: Long.MIN_VALUE) < item.lastWatched }
            .take(MAX)
    }

    /** The intent to resume an item: only ever one that opens Commercial Break². */
    private fun resumeIntent(uri: String?): Intent? {
        if (uri.isNullOrEmpty()) return null
        val intent = try {
            Intent.parseUri(uri, Intent.URI_INTENT_SCHEME)
        } catch (e: Exception) {
            return null
        }
        if (intent.component?.packageName != Apps.CB2) return null
        intent.selector = null
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun prefs() = activity.getSharedPreferences("continue-watching", Context.MODE_PRIVATE)

    /** Items CB² no longer lists can't come back, so what was remembered about them can go. */
    private fun forgetRemoved(listed: Set<String>) {
        val stale = prefs().all.keys.filter { it.startsWith(REMOVED) && it.removePrefix(REMOVED) !in listed }
        if (stale.isEmpty()) return
        prefs().edit().apply { stale.forEach { remove(it) } }.apply()
    }

    override fun cards(views: TileViews, named: (String) -> (Boolean) -> Unit): List<View> = items.map { item ->
        val service = services.firstOrNull { it.component == item.intent.component }
        val left = timeLeft(item)
        views.frame(
            face(views, item, service, left), "continue|" + item.id,
            views.dp(HomeSizes.BANNER_WIDTH), views.dp(HomeSizes.SQUARE),
            { menu(views, item, service) }, named(item.title),
        ) { views.launch(item.intent, item.title) }.apply {
            contentDescription = listOfNotNull(item.title, left).joinToString(", ")
        }
    }

    /**
     * The tile (spec 5.4): the picture filling it (or a dark gradient), the service's banner small
     * at the top left, the title in up to two lines, the time left, and a progress bar along the
     * bottom (none for a live channel).
     */
    private fun face(views: TileViews, item: Item, service: Tile?, left: String?): View {
        val root = FrameLayout(activity).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF2A2A33.toInt(), 0xFF16161B.toInt()))
        }
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        if (item.picture != null) {
            val picture = Pictures.PictureView(activity).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            root.addView(picture, FrameLayout.LayoutParams(match, match))
            Pictures.load(picture, item.picture, views.dp(HomeSizes.BANNER_WIDTH) * 2)
        }
        // Dark towards the bottom, so the title reads on any picture, even a busy one with its own
        // lettering (UX review P3): from clear at the tile's middle to black at 85% at the bottom.
        // 52 dp is about 55% of the 92 dp tile, enough for a two-line title and the time left.
        root.addView(View(activity).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x00000000, 0xD9000000.toInt()))
        }, FrameLayout.LayoutParams(match, views.dp(52), Gravity.BOTTOM))

        badge(views, service)?.let { root.addView(it) }

        val progress = progress(item)
        root.addView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
            setPadding(views.dp(8), 0, views.dp(8), views.dp(if (progress != null) 9 else 6))
            addView(TextView(activity).apply {
                text = item.title
                setTextColor(Color.WHITE)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setShadowLayer(views.dp(3).toFloat(), 0f, views.dp(1).toFloat(), Color.BLACK)
            })
            if (left != null) addView(TextView(activity).apply {
                text = left
                setTextColor(Color.rgb(0xdd, 0xdd, 0xdd))
                textSize = 10.5f
                setShadowLayer(views.dp(3).toFloat(), 0f, views.dp(1).toFloat(), Color.BLACK)
            })
        }, FrameLayout.LayoutParams(match, match))

        if (progress != null) root.addView(bar(views, progress).apply { tag = TileViews.BAR }, FrameLayout.LayoutParams(match, views.dp(4), Gravity.BOTTOM))
        return root
    }

    /** The service's banner, 48 × 27, in the tile's top left corner (none if CB² has dropped it). */
    private fun badge(views: TileViews, service: Tile?): View? {
        val banner = service?.banner ?: return null
        return ImageView(activity).apply {
            setImageDrawable(banner.constantState?.newDrawable()?.mutate() ?: banner)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = GradientDrawable().apply { setColor(Color.BLACK); cornerRadius = views.dp(4).toFloat() }
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
            layoutParams = FrameLayout.LayoutParams(views.dp(48), views.dp(27)).apply {
                gravity = Gravity.TOP or Gravity.START
                topMargin = views.dp(6)
                marginStart = views.dp(6)
            }
        }
    }

    /** A 4 dp bar: the watched part in yellow over a dark track. [fraction] is 0 to 1. */
    private fun bar(views: TileViews, fraction: Float): View = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        setBackgroundColor(0x99000000.toInt())
        weightSum = 1000f
        addView(View(activity).apply { setBackgroundColor(Color.rgb(0xff, 0xd5, 0x4a)) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, fraction * 1000f))
    }

    /** Hold Select (or Menu): Resume, or Remove from Continue watching. */
    private fun menu(views: TileViews, item: Item, service: Tile?) {
        SidePanel(activity).show(item.title, service?.banner, true, listOf(
            SidePanel.Item("Resume") { views.launch(item.intent, item.title) },
            SidePanel.Item("Remove from Continue watching") { remove(item) },
            SidePanel.Item("Hide this row", "Bring it back in Settings, Home screen") { hideRow() },
        ))
    }

    /** Remembers the removal and has the home screen rebuilt (the focus goes to the tile that took its place). */
    private fun remove(item: Item) {
        prefs().edit().putLong(REMOVED + item.id, item.lastWatched).apply()
        Toast.makeText(activity, "Removed from Continue watching.", Toast.LENGTH_SHORT).show()
        changed?.invoke()
    }

    /** The tile menu's Hide this row: the same switch as Settings, Home screen. */
    private fun hideRow() {
        HomeRowsChoice.set(activity, HomeRowsChoice.Row.CONTINUE_WATCHING, false)
        Toast.makeText(activity, "Continue watching is hidden. Bring it back in Settings, Home screen.", Toast.LENGTH_LONG).show()
        changed?.invoke()
    }

    companion object {
        private const val TAG = "ContinueWatching"
        private const val MAX = 10
        private const val REMOVED = "removed|"
        private const val DEBUG_AUTHORITY = "com.commercialbreakbreak.launcher.debug"
        private val DEBUG_BASE: Uri = Uri.parse("content://$DEBUG_AUTHORITY/continue")

        /** CB²'s list (docs/cb2-contract.md, section 7); CB² notifies it whenever it changes. */
        val CONTINUE: Uri = Uri.parse("content://com.commercialbreakbreak.app.launcher/continue")

        /** "42 min left", "1 h 12 min left", "Live"; null when the length isn't known. */
        fun timeLeft(item: Item): String? {
            if (item.live) return "Live"
            if (item.durationMs <= 0) return null
            val minutes = ((item.durationMs - item.positionMs).coerceAtLeast(0) + 59_999) / 60_000
            return when {
                minutes <= 0 -> "Almost done"
                minutes < 60 -> "$minutes min left"
                minutes % 60 == 0L -> "${minutes / 60} h left"
                else -> "${minutes / 60} h ${minutes % 60} min left"
            }
        }

        /** How much is watched, 0 to 1; null for a live channel or an unknown length (no bar). */
        fun progress(item: Item): Float? {
            if (item.live || item.durationMs <= 0) return null
            return (item.positionMs.toFloat() / item.durationMs).coerceIn(0f, 1f)
        }
    }
}
