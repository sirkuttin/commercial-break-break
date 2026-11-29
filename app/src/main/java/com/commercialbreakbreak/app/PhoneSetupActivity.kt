package com.commercialbreakbreak.app

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * "Which services do you use?" on a phone or tablet: the services as a list to tick, in two groups
 * (video, then music and social). "Add N to home screen" shows the launcher icons of the ticked
 * services only (see [ServiceChoice.setPhoneShown]) and asks the launcher for a home-screen
 * shortcut to each one that has none yet, one after another (phone launchers ask about each).
 *
 * Shown once, as a fresh install opens its first service ([firstRun]; that service then opens),
 * and any time from "Choose services" on a service icon's long-press menu.
 */
class PhoneSetupActivity : Activity() {

    private val picked = mutableSetOf<String>()
    private lateinit var pinned: Set<String> // services "Add" doesn't ask a shortcut for
    private var service: String? = null // the service whose icon was opened (first run)
    private lateinit var action: TextView
    private val marks = mutableListOf<() -> Unit>()

    // Shortcuts are asked for one at a time: a phone launcher shows a "Add to home screen?" question
    // for each, and a second request while one is showing would replace it.
    private val queue = ArrayDeque<ServiceChoice.PhoneService>()
    private var waiting = false // a request is out
    private var asked = false // and the launcher's question took the screen (this activity paused)
    private val handler = Handler(Looper.getMainLooper())
    private val silent = Runnable { next() } // a launcher that neither asks nor answers
    private val answered = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (waiting && !asked) next()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        service = intent.getStringExtra(SERVICE)
        // Later visits only offer shortcuts for services being added now: the ones already shown have
        // their icons (and were offered theirs before).
        pinned = ServiceChoice.pinned(this) + if (firstRun()) emptySet() else ServiceChoice.phoneShown(this)
        // First run starts from the service just opened; later, from the icons shown now.
        if (firstRun()) service?.let { picked += it } else picked += ServiceChoice.phoneShown(this)

        val filter = IntentFilter(PINNED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(answered, filter, RECEIVER_NOT_EXPORTED) else registerReceiver(answered, filter)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Look.BACKGROUND))
        setContentView(layout())
        refresh()
    }

    private fun firstRun() = service != null || (debuggable() && intent.getBooleanExtra("first_run", false))

    private fun debuggable() = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    private fun dp(value: Int) = Look.dp(this, value)

    private fun layout(): View {
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(16))
            addView(Look.brand(context))
            addView(Look.text(context, "Which services do you use?", 26f, bold = true), wrap(top = 14))
            addView(Look.text(context, "Tap to choose. Each gets its own icon on your home screen.", 15f, Look.DIM), wrap(top = 4))
            addView(group("VIDEO"), wrap(top = 10))
            for (s in ServiceChoice.phone.filter { it.video }) addView(row(s), rowParams())
            addView(group("MUSIC AND SOCIAL (PHONE ONLY)"), wrap(top = 10))
            for (s in ServiceChoice.phone.filter { !it.video }) addView(row(s), rowParams())
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(list)
        }
        action = Look.button(this, "", primary = true, height = 52) { add() }.apply {
            background = Look.rounded(Look.PRIMARY, Look.dpf(context, 26f))
            onFocusChangeListener = null
        }
        val later = Look.text(this, if (firstRun()) "Not now. You can change this later." else "Cancel", 14f, Look.DIM).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
            setOnClickListener { notNow() }
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(0x16, 0x18, 0x1D))
            setPadding(dp(16), dp(12), dp(16), dp(4))
            addView(action, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)))
            addView(later, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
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
                bar.setPadding(dp(16), dp(12), dp(16), dp(4) + bars.bottom)
                insets
            }
        }
        return column
    }

    private fun wrap(top: Int) = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        .apply { topMargin = dp(top) }

    private fun rowParams() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        .apply { bottomMargin = dp(8) }

    private fun group(label: String) = Look.text(this, label, 13f, Color.rgb(0x9F, 0xB4, 0xFF), bold = true).apply {
        setPadding(0, 0, 0, dp(6))
    }

    /** A service's row (the whole row is the touch target): its picture, name, what it gets, and its tick. */
    private fun row(s: ServiceChoice.PhoneService) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(64)
        setPadding(dp(12), dp(8), dp(12), dp(8))
        isClickable = true
        contentDescription = s.name
        // Its TV tile where it has one; the phone-only services show their phone icon's picture.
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
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(Look.text(context, s.name, 16f, bold = true))
            addView(Look.text(context, s.description, 13f, Color.rgb(0xB8, 0xBC, 0xC4)))
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12); marginEnd = dp(12) })
        val tick = Look.tick(context, 28)
        addView(tick, LinearLayout.LayoutParams(dp(28), dp(28)))
        marks += {
            val on = s.id in picked
            Look.setTicked(tick, on)
            background = Look.rounded(if (on) Look.CARD_ON else Look.CARD, Look.dpf(context, 12f))
        }
        setOnClickListener {
            if (!picked.remove(s.id)) picked.add(s.id)
            refresh()
        }
    }

    /** The ticked services "Add" asks a home-screen shortcut for (see [pinned]). */
    private fun toAdd() = ServiceChoice.phone.filter { it.id in picked && it.id !in pinned }

    private fun refresh() {
        marks.forEach { it() }
        val n = toAdd().size
        action.text = when {
            picked.isEmpty() -> "Choose at least one service"
            n == 0 || !ServiceChoice.pinSupported(this) -> "Done"
            else -> "Add $n to home screen"
        }
        action.alpha = if (picked.isEmpty()) 0.4f else 1f
    }

    private fun add() {
        if (picked.isEmpty()) {
            Toast.makeText(this, "Tick one or more to continue.", Toast.LENGTH_SHORT).show()
            return
        }
        ServiceChoice.setPhoneShown(this, picked.toSet())
        if (!ServiceChoice.pinSupported(this)) return done()
        queue.clear()
        queue.addAll(toAdd())
        action.isEnabled = false
        next()
    }

    /** Asks for the next shortcut, or finishes when none are left. */
    private fun next() {
        handler.removeCallbacks(silent)
        waiting = false
        asked = false
        val s = queue.removeFirstOrNull() ?: return done()
        val callback = PendingIntent.getBroadcast(this, s.id.hashCode(), Intent(PINNED).setPackage(packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT).intentSender
        if (!ServiceChoice.pin(this, s.id, s.label, Icon.createWithResource(this, s.icon), s.activity, callback, ServiceChoice.alias(this, s))) return next()
        waiting = true
        handler.postDelayed(silent, SILENT_MS)
    }

    override fun onPause() {
        super.onPause()
        // The launcher's question is up: wait for it to go, however it was answered.
        if (waiting) {
            asked = true
            handler.removeCallbacks(silent)
        }
    }

    override fun onResume() {
        super.onResume()
        if (waiting && asked) next()
    }

    private fun done() {
        if (firstRun()) openService()
        finish()
    }

    /** "Not now" (or Back): nothing changes; on first run the service opened goes on opening. */
    private fun notNow() {
        if (firstRun()) {
            ServiceChoice.phoneAsked(this)
            openService()
        }
        finish()
    }

    private fun openService() {
        val s = ServiceChoice.phone.firstOrNull { it.id == service } ?: return
        // Its activity rather than its icon's alias, which may have just been hidden.
        startActivity(Intent(this, s.activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // Back (the gesture or the button, which arrive as the Back key, as in the services) is "Not now".
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) notNow()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        handler.removeCallbacks(silent)
        unregisterReceiver(answered)
        super.onDestroy()
    }

    companion object {
        private const val SERVICE = "service"
        private const val PINNED = "com.commercialbreakbreak.app.SHORTCUT_PINNED"
        private const val SILENT_MS = 2500L

        /** Asks first, then opens [service] (its icon was opened for the first time). */
        fun firstRun(context: Context, service: String): Intent =
            Intent(context, PhoneSetupActivity::class.java).putExtra(SERVICE, service).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
