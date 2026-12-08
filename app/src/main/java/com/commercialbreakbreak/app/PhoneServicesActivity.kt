package com.commercialbreakbreak.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Services on a phone or tablet: every service with what it has now, changed one tap at a time.
 * The tick turns a service on (its app-list icon and its row on the hub) or off ([ServiceChoice.setPhoneOn],
 * which also takes its shortcut off most home screens). Under its name, where it is: on the home screen
 * (as the launcher reports it, [ServiceChoice.pinned], read again each time the screen shows) or not,
 * with **Add to home screen** (one launcher question, [PinQueue]) or **Open**. Turning a service on asks
 * for its shortcut straight away. A request the launcher declined or ignored is said so.
 *
 * Opened from the hub ([PhoneHomeActivity]) and from "Services" on a service icon's long-press menu.
 * The first run's checklist is [PhoneSetupActivity]. Services added in an update show "New" here until
 * it is left ([ServiceChoice.phoneNew]).
 */
class PhoneServicesActivity : Activity() {

    private var on = setOf<String>()
    private var pinned = setOf<String>()
    private val added = mutableSetOf<String>() // accepted just now, before the launcher may report it
    private var asking: ServiceChoice.PhoneService? = null // the launcher's question is about it
    private var pinSupported = true
    private lateinit var newIds: Set<String>
    private lateinit var noPinning: TextView
    private val rows = mutableListOf<() -> Unit>()
    private lateinit var pins: PinQueue
    private val handler = Handler(Looper.getMainLooper())
    private val reread = Runnable { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        newIds = ServiceChoice.phoneNew(this)
        pins = PinQueue(this) { missed ->
            if (missed.isEmpty()) asking?.let { added += it.id }
            asking = null
            // Its row keeps "Add to home screen", to try again.
            PinQueue.summary(1, missed.map { it.name })?.let {
                Toast.makeText(this, it, Toast.LENGTH_LONG).show()
            }
            refresh()
        }
        window.setBackgroundDrawable(ColorDrawable(Look.BACKGROUND))
        setContentView(layout())
        Look.lightBarIcons(window)
    }

    override fun onResume() {
        super.onResume()
        refresh()
        // A shortcut removed on the home screen leaves the launcher's list a few seconds later (after
        // the Pixel launcher's "Undo"): look again then.
        handler.postDelayed(reread, REREAD_MS)
        pins.onResume()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(reread)
        pins.onPause()
    }

    override fun onStop() {
        super.onStop()
        ServiceChoice.phoneNewSeen(this)
        added.clear() // the launcher's own list is right by the next visit
    }

    override fun onDestroy() {
        pins.release()
        super.onDestroy()
    }

    private fun dp(value: Int) = Look.dp(this, value)

    private fun layout(): View {
        noPinning = Look.text(this, "This home screen doesn't take icons from apps: open your services from the app list " +
            "or the Commercial Break² icon.", 14f, Look.WARN_TEXT)
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(16))
            addView(Look.brand(context))
            addView(Look.text(context, "Services", 26f, bold = true), wrap(top = 14))
            addView(Look.text(context, "Ticked services have an icon in your app list and are on the Commercial Break² screen. " +
                "Tap a row to turn one on or off.", 15f, Look.DIM), wrap(top = 4))
            addView(noPinning, wrap(top = 8))
            addView(group("VIDEO"), wrap(top = 10))
            for (s in ServiceChoice.phone.filter { it.video }) addView(row(s), rowParams())
            addView(group("MUSIC AND SOCIAL (PHONE ONLY)"), wrap(top = 10))
            for (s in ServiceChoice.phone.filter { !it.video }) addView(row(s), rowParams())
            addView(Look.text(context, "To take an icon off your home screen, touch and hold it there and remove it. " +
                "Turning a service off here takes it off most home screens too.", 13f, Look.DIM), wrap(top = 8))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(list)
        }
        val done = Look.button(this, "Done", primary = true, height = 52) { finish() }.apply {
            background = Look.rounded(Look.PRIMARY, Look.dpf(context, 26f))
            onFocusChangeListener = null
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(0x16, 0x18, 0x1D))
            setPadding(dp(16), dp(12), dp(16), dp(12))
            addView(done, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)))
        }
        val line = View(this).apply { setBackgroundColor(Color.rgb(0x33, 0x33, 0x33)) }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Look.BACKGROUND)
            addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
            addView(bar)
        }
        // Keep clear of the system bars where the app draws under them (Android 15 and later).
        if (Build.VERSION.SDK_INT >= 30) {
            column.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(bars.left, bars.top, bars.right, 0)
                bar.setPadding(dp(16), dp(12), dp(16), dp(12) + bars.bottom)
                insets
            }
        }
        return column
    }

    private fun wrap(top: Int) = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        .apply { topMargin = dp(top) }

    private fun rowParams() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        .apply { bottomMargin = dp(8) }

    private fun group(label: String) = Look.text(this, label, 13f, Color.rgb(0x9F, 0xB4, 0xFF), bold = true).apply {
        setPadding(0, 0, 0, dp(6))
    }

    /**
     * A service's row: its picture, name ("New" beside it after an update added it), where it is, its
     * button, and its tick. A tap on the row turns it on or off; the button does its own thing.
     */
    private fun row(s: ServiceChoice.PhoneService) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(64)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        isClickable = true
        // As in "Which services do you use?": its TV tile, or its phone icon's picture.
        val picture = ImageView(context).apply {
            if (s.tile != null) {
                setImageResource(s.tile)
                scaleType = ImageView.ScaleType.FIT_XY
            } else {
                setBackgroundColor(context.getColor(s.iconColor))
                setImageResource(s.iconForeground)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            Look.roundCorners(this, Look.dpf(context, 6f))
        }
        addView(picture, LinearLayout.LayoutParams(dp(80), dp(45)))
        val status = Look.text(context, "", 13f, Color.rgb(0xB8, 0xBC, 0xC4))
        val button = Look.text(context, "", 14f, bold = true).apply {
            gravity = Gravity.CENTER
            minHeight = dp(36)
            setPadding(dp(14), 0, dp(14), 0)
            isClickable = true
        }
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(Look.text(context, s.name, 16f, bold = true))
                if (s.id in newIds) addView(Look.newBadge(context), LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
            })
            addView(status)
            addView(button, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36)).apply { topMargin = dp(6) })
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12); marginEnd = dp(12) })
        val tick = Look.tick(context, 28)
        addView(tick, LinearLayout.LayoutParams(dp(28), dp(28)))
        rows += {
            val state = ServiceChoice.phoneState(s.id in on, s.id in pinned, pinSupported)
            Look.setTicked(tick, state != ServiceChoice.PhoneState.OFF)
            background = Look.rounded(if (state == ServiceChoice.PhoneState.OFF) Look.CARD else Look.CARD_ON, Look.dpf(context, 12f))
            contentDescription = "${s.name}, ${if (state == ServiceChoice.PhoneState.OFF) "off" else "on"}"
            status.text = when (state) {
                ServiceChoice.PhoneState.OFF -> "Off"
                ServiceChoice.PhoneState.ON_HOME_SCREEN -> "On your home screen"
                ServiceChoice.PhoneState.NOT_ON_HOME_SCREEN -> "Not on your home screen"
                ServiceChoice.PhoneState.APP_LIST_ONLY -> "In your app list"
            }
            button.visibility = if (state == ServiceChoice.PhoneState.OFF) View.GONE else View.VISIBLE
            val add = state == ServiceChoice.PhoneState.NOT_ON_HOME_SCREEN
            button.text = if (add) "Add to home screen" else "Open"
            button.contentDescription = if (add) "Add ${s.name} to home screen" else "Open ${s.name}"
            button.background = Look.rounded(if (add) Look.PRIMARY else Look.SECONDARY, Look.dpf(context, 18f))
            button.setOnClickListener { if (add) addToHomeScreen(s) else open(s) }
        }
        setOnClickListener { toggle(s) }
    }

    private fun refresh() {
        on = ServiceChoice.phoneShown(this)
        pinned = ServiceChoice.pinned(this) + added
        pinSupported = ServiceChoice.pinSupported(this)
        noPinning.visibility = if (pinSupported) View.GONE else View.VISIBLE
        rows.forEach { it() }
    }

    /** Turns [s] on or off; on, with no shortcut on the home screen yet, it is offered one at once. */
    private fun toggle(s: ServiceChoice.PhoneService) {
        if (pins.busy) return
        val turnOn = s.id !in on
        ServiceChoice.setPhoneOn(this, s, turnOn)
        ServiceChoice.phoneAsked(this)
        if (!turnOn) added -= s.id
        refresh()
        if (turnOn && pinSupported && s.id !in pinned) addToHomeScreen(s)
    }

    private fun addToHomeScreen(s: ServiceChoice.PhoneService) {
        if (pins.busy) return
        asking = s
        pins.start(listOf(s))
    }

    private fun open(s: ServiceChoice.PhoneService) {
        // Its activity (each service has its own task, see the manifest), as its icon opens it.
        startActivity(Intent(this, s.activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    companion object {
        private const val REREAD_MS = 6000L

        /** Services, in the caller's task (from the hub, Back returns to it). */
        fun open(context: Context): Intent = Intent(context, PhoneServicesActivity::class.java)
    }
}
