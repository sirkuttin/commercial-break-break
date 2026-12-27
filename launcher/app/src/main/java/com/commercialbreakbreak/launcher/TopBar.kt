package com.commercialbreakbreak.launcher

import android.app.Activity
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView

/**
 * The home screen's top bar: Search (the TV's own search and assistant) and All apps on the left; on the right
 * the notifications (a count, opening the TV's own notifications panel), the network, the gear
 * (Settings) and the clock. Search and notifications only show where the TV has them.
 *
 * The network symbol shows Wi-Fi or cable while the TV has internet, and turns red and crossed
 * out while it hasn't (spec 7.5); [online] tells HomeActivity, which says so in the message bar.
 */
class TopBar(private val activity: Activity, private val views: TileViews) {

    val view: LinearLayout
    private val network = ImageView(activity)
    private var connected: Boolean? = null // what [online] was last told; null: not yet
    private var bell: View? = null
    private var bellCount: TextView? = null
    private val main = Handler(Looper.getMainLooper())

    private val connectivity = activity.getSystemService(ConnectivityManager::class.java)
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(net: Network, caps: NetworkCapabilities) {
            main.post { showNetwork(caps) }
        }

        override fun onLost(net: Network) {
            main.post { showNetwork(null) }
        }
    }

    private val notificationsChanged = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = updateCount()
    }

    init {
        val search = searchIntent()
        val panel = Intent(NOTIFICATIONS_PANEL).takeIf { it.resolveActivity(activity.packageManager) != null }
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        view = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            // The screen's margins at the sides; the buttons 12 dp from the top (spec section 3).
            setPadding(views.dp(46), views.dp(12), views.dp(46), 0)
            // The focused button grows past its place: draw it whole.
            clipChildren = false
            clipToPadding = false
            if (search != null) {
                addView(button(R.drawable.ic_mic, "Search") { views.launch(search, "Search") }, buttonPlace(first = true))
            }
            addView(button(R.drawable.ic_apps, "All apps", iconSize = 20) {
                activity.startActivity(Intent(activity, AllAppsActivity::class.java))
            }, buttonPlace(first = search == null))
            addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
            if (panel != null) {
                val count = TextView(context).apply {
                    setTextColor(Color.WHITE)
                    textSize = 12f
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.rgb(0xd9, 0x30, 0x25)) }
                    visibility = View.GONE
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO // the bell's description says it
                }
                bellCount = count
                bell = button(R.drawable.ic_notifications, "Notifications") { views.launch(panel, "Notifications") }.apply {
                    (this as FrameLayout).addView(count, FrameLayout.LayoutParams(views.dp(20), views.dp(20), Gravity.TOP or Gravity.END))
                }
                addView(bell, buttonPlace())
            }
            addView(network, LinearLayout.LayoutParams(views.dp(26), views.dp(26)).apply { marginStart = views.dp(GAP) })
            addView(button(R.drawable.ic_settings, "Settings") {
                activity.startActivity(Intent(activity, SettingsActivity::class.java))
            }, buttonPlace())
            addView(TextClock(context).apply {
                format12Hour = "h:mm"
                format24Hour = "H:mm"
                setTextColor(Color.WHITE)
                textSize = 32f
                // As tall as its digits, so it centres with the buttons instead of pushing them down.
                includeFontPadding = false
            }, gap())
        }
    }

    init {
        // Left from the first button and Right from the last go nowhere: otherwise Android looks
        // for anything further that way and jumps down into a row (the half-shown tile at a row's
        // end, past the gear).
        buttons.forEach { it.id = View.generateViewId() }
        buttons.firstOrNull()?.let { it.nextFocusLeftId = it.id }
        buttons.lastOrNull()?.let { it.nextFocusRightId = it.id }
    }

    /**
     * The buttons, left to right: Up from the home screen's first row goes to the nearest one, and
     * Down from any of them to the first row (HomeActivity moves the focus, not Android).
     */
    val buttons: List<View> get() = (0 until view.childCount).map { view.getChildAt(it) }.filter { it.isFocusable }

    /**
     * Set by HomeActivity: called with false when the TV loses its internet, with true when it's
     * back (and once at the first [start], whichever it is). Only on a change, though Android
     * reports the network again and again.
     */
    var online: ((Boolean) -> Unit)? = null

    /** Listens for the network and notifications while the home screen is showing. */
    fun start() {
        showNetwork(connectivity.activeNetwork?.let { connectivity.getNetworkCapabilities(it) })
        connectivity.registerDefaultNetworkCallback(networkCallback)
        if (bell != null) {
            try {
                activity.contentResolver.registerContentObserver(NOTIFICATIONS, true, notificationsChanged)
            } catch (e: SecurityException) {
                Log.i(TAG, "Can't watch the TV's notifications: ${e.message}")
            }
            updateCount()
        }
    }

    fun stop() {
        connectivity.unregisterNetworkCallback(networkCallback)
        activity.contentResolver.unregisterContentObserver(notificationsChanged)
    }

    private fun showNetwork(caps: NetworkCapabilities?) {
        val icon = when {
            caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> null
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> R.drawable.ic_ethernet
            else -> R.drawable.ic_wifi
        }
        if (icon != null) {
            network.setImageResource(icon)
            network.clearColorFilter()
        } else {
            network.setImageResource(R.drawable.ic_wifi_off)
            network.setColorFilter(OFFLINE, PorterDuff.Mode.SRC_IN)
        }
        network.contentDescription = if (icon != null) "Connected" else "No internet"
        val now = icon != null
        if (now != connected) {
            connected = now
            online?.invoke(now)
        }
    }

    /**
     * The number of the TV's notifications, from the provider the stock launcher reads. Android TV
     * may keep it to the system's own apps; then the bell shows without a number.
     */
    private fun updateCount() {
        Thread {
            val count = try {
                activity.contentResolver.query(NOTIFICATIONS, null, null, null, null)?.use { it.count }
            } catch (e: Exception) {
                Log.i(TAG, "Can't read the TV's notifications: ${e.message}")
                null
            }
            main.post {
                bellCount?.apply {
                    text = count?.toString().orEmpty()
                    visibility = if (count != null && count > 0) View.VISIBLE else View.GONE
                }
                bell?.contentDescription = if (count != null && count > 0) "Notifications, $count" else "Notifications"
            }
        }.start()
    }

    /** The TV's search: its assistant, or failing that its search screen. Null if it has neither. */
    private fun searchIntent(): Intent? =
        listOf(Intent(Intent.ACTION_ASSIST), Intent(GLOBAL_SEARCH))
            .firstOrNull { it.resolveActivity(activity.packageManager) != null }
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** A round icon button that grows and gets an outline when focused. */
    private fun button(icon: Int, name: String, iconSize: Int = 24, onClick: () -> Unit): View = FrameLayout(activity).apply {
        isFocusable = true
        contentDescription = name
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Look.CARD) }
        addView(ImageView(context).apply { setImageResource(icon) },
            FrameLayout.LayoutParams(views.dp(iconSize), views.dp(iconSize), Gravity.CENTER))
        setOnClickListener { onClick() }
        setOnFocusChangeListener { v, hasFocus ->
            val scale = if (hasFocus) 1.15f else 1f
            v.animate().scaleX(scale).scaleY(scale).setDuration(150).start()
            (v.background as GradientDrawable).setStroke(if (hasFocus) views.dp(3) else 0, Color.WHITE)
        }
    }

    /** A button's size (44 dp, spec section 3) and its gap from what's before it. */
    private fun buttonPlace(first: Boolean = false) = LinearLayout.LayoutParams(views.dp(44), views.dp(44))
        .apply { if (!first) marginStart = views.dp(GAP) }

    private fun gap() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        .apply { marginStart = views.dp(GAP) }

    private companion object {
        const val TAG = "TopBar"
        const val GAP = 12 // dp between buttons, as between tiles
        val OFFLINE = Color.rgb(0xff, 0x8a, 0x7a) // the network symbol without internet (spec 7.5)
        const val NOTIFICATIONS_PANEL = "com.android.tv.action.OPEN_NOTIFICATIONS_PANEL"
        const val GLOBAL_SEARCH = "android.search.action.GLOBAL_SEARCH"
        val NOTIFICATIONS: Uri = Uri.parse("content://com.android.tv.notifications.NotificationContentProvider/notifications")
    }
}
