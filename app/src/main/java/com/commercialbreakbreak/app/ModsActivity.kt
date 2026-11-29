package com.commercialbreakbreak.app

import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/**
 * The Mods screen of one service (see [Mods]): its mods by group, each on or off, with their options.
 * On a TV it is driven by the D-pad: groups on the left, the group's mods on the right; OK turns the
 * focused mod on or off, Right opens its options (OK changes one), Back goes back. On a phone it is a
 * list of switches. Changes are stored at once; an open service applies them as it comes back to the
 * screen (reloading its page at the same address, see ServiceActivity.applyMods).
 *
 * Opened from the picker (hold OK on a service), from inside a TV service (a controller's L3 or
 * Select, or holding Menu), and from a phone icon's long-press menu.
 */
class ModsActivity : Activity() {

    private var tv = true
    private lateinit var service: String
    private lateinit var serviceName: String
    private lateinit var mods: List<Mods.Mod>
    private lateinit var gamepad: Gamepad
    private var hints: ButtonHints? = null
    private var replaying = false

    // TV: the group shown on the right, its buttons, and the list (or a mod's options) there.
    private var group: Mods.Group? = null
    private val groupButtons = mutableMapOf<Mods.Group, TextView>()
    private lateinit var list: LinearLayout
    private lateinit var listScroll: ScrollView
    private lateinit var detail: TextView
    /** The mod whose options are shown, or null for the group's list. */
    private var optionsOf: Mods.Mod? = null
    /** True while the right side is rebuilt: the focus it loses lands on a group, which mustn't switch groups. */
    private var rebuilding = false

    private fun clearList() {
        rebuilding = true
        list.removeAllViews()
        rebuilding = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        tv = Device.isTv(this)
        // A phone gets the system's own look for switches and dialogs, with its status bar.
        if (!tv) setTheme(android.R.style.Theme_DeviceDefault_NoActionBar)
        super.onCreate(savedInstanceState)
        gamepad = Gamepad(null) { replay(it) }
        show()
    }

    private fun show() {
        service = intent.getStringExtra(SERVICE) ?: return finish()
        serviceName = serviceName(service)
        mods = Mods.of(service, tv)
        groupButtons.clear()
        group = null
        optionsOf = null
        if (tv) showTv() else showPhone()
    }

    // Shown again (a phone shortcut brings back the screen left open, maybe for another service):
    // settings may have changed meanwhile, so it is drawn afresh.
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        show()
    }

    override fun onRestart() {
        super.onRestart()
        show()
    }

    /** The service's name as its tile or icon says it ("YouTube CB²" -> "YouTube"). */
    private fun serviceName(id: String): String {
        tiles.firstOrNull { it.id == id }?.let { return it.name }
        @Suppress("DEPRECATION") // getPackageInfo(String, PackageInfoFlags) is API 33
        val activities = packageManager.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES or PackageManager.GET_META_DATA).activities
        val activity = activities?.firstOrNull { it.metaData?.getString("service") == id }
        return activity?.loadLabel(packageManager)?.toString()?.removeSuffix(" CB²") ?: id
    }

    private fun groups(): List<Mods.Group> = mods.map { it.group }.distinct()

    private fun isOn(mod: Mods.Mod) = Mods.isOn(this, service, tv, mod)

    private fun toggle(mod: Mods.Mod) {
        Mods.set(this, service, mod, !isOn(mod))
    }

    /** The mod's one-line state under its summary: its options as set, and any health warning. */
    private fun sleepStatus(mod: Mods.Mod): String? =
        if (mod.id != SleepTimer.ID) null
        else SleepTimer.describe(this, Mods.choice(this, service, mod, mod.choices.first { it.key == SleepTimer.ACTION }))

    private fun healthStatus(mod: Mods.Mod): String? =
        "May not be working: on for ${mod.healthDays} days without acting once.".takeIf { isOn(mod) && Mods.mayNotWork(this, service, mod) }

    private fun status(mod: Mods.Mod): String = listOfNotNull(
        sleepStatus(mod),
        mod.choices.takeIf { it.isNotEmpty() && (isOn(mod) || mod.id == SleepTimer.ID) }?.joinToString(" · ") { "${it.title}: ${it.label(Mods.choice(this, service, mod, it))}" },
        healthStatus(mod),
    ).joinToString("\n")

    private fun allOff() {
        Mods.allOff(this, service, tv)
        Toast.makeText(this, "All mods are off for $serviceName", Toast.LENGTH_SHORT).show()
    }

    private fun reset() {
        Mods.reset(this, service)
        Toast.makeText(this, "$serviceName's mods are back to their defaults", Toast.LENGTH_SHORT).show()
    }

    // ---- TV -------------------------------------------------------------------------------------

    private fun showTv() {
        val root = FrameLayout(this).apply { setBackgroundColor(BACKGROUND) }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(32), dp(48), dp(72))
        }
        column.addView(text("Mods · $serviceName", 30f, Color.WHITE).apply { typeface = Typeface.DEFAULT_BOLD })
        column.addView(text("OK turns a mod on or off, Right shows its options. Changes apply as you return to $serviceName (it reloads).", 15f, DIM_TEXT),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4); bottomMargin = dp(20) })

        val panes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (g in groups()) {
            val button = pill(g.title) { }
            button.setOnFocusChangeListener { _, focused ->
                styleGroup(button, g, focused)
                if (focused && !rebuilding && (group != g || optionsOf != null)) showGroup(g)
            }
            button.setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && event.action == KeyEvent.ACTION_DOWN) {
                    list.getChildAt(0)?.requestFocus()
                    true
                } else {
                    false
                }
            }
            button.setOnClickListener { list.getChildAt(0)?.requestFocus() }
            groupButtons[g] = button
            left.addView(button, LinearLayout.LayoutParams(dp(200), LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        }
        left.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        for ((label, action) in listOf("Turn all off" to ::allOff, "Reset to defaults" to ::reset)) {
            val button = pill(label) {
                action()
                group?.let { showGroup(it) }
            }
            button.setOnFocusChangeListener { v, focused -> stylePill(v as TextView, focused, selected = false) }
            left.addView(button, LinearLayout.LayoutParams(dp(200), LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        }
        panes.addView(left, LinearLayout.LayoutParams(dp(200), LinearLayout.LayoutParams.MATCH_PARENT).apply { marginEnd = dp(32) })

        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listScroll = ScrollView(this).apply {
            isFillViewport = true
            isFocusable = false
            addView(list)
        }
        right.addView(listScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        detail = text("", 15f, DIM_TEXT).apply { gravity = Gravity.START }
        right.addView(detail, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        panes.addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        column.addView(panes, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        root.addView(column)
        val hints = ButtonHints(this)
        this.hints = hints
        root.addView(hints, ButtonHints.overlayParams(this))
        setContentView(root)

        if (mods.isEmpty()) {
            list.addView(text("$serviceName has no mods yet.", 18f, DIM_TEXT).apply { gravity = Gravity.START })
            return
        }
        val first = intent.getStringExtra(FOCUS)?.let { Mods.byId(it) }?.takeIf { it in mods } ?: mods.first()
        showGroup(first.group)
        (list.findViewWithTag<View>(first.id) ?: groupButtons[first.group])?.requestFocus()
    }

    private fun styleGroup(button: TextView, g: Mods.Group, focused: Boolean) = stylePill(button, focused, selected = g == group)

    private fun showGroup(g: Mods.Group) {
        group = g
        optionsOf = null
        for ((other, button) in groupButtons) styleGroup(button, other, button.isFocused)
        clearList()
        for (mod in mods.filter { it.group == g }) list.addView(modRow(mod), rowParams())
        detail.text = ""
        hints?.setHints(listOf(
            ButtonHints.Hint(listOf("A"), "On / off"),
            ButtonHints.Hint(listOf("B"), "Back"),
        ))
    }

    /** A mod's row on the TV: title, summary and options; On or Off on the right. */
    private fun modRow(mod: Mods.Mod): View = row(mod.id) { title, summary, state ->
        fun update() {
            val on = isOn(mod)
            title.text = mod.title + if (mod.choices.isNotEmpty()) "   ›" else ""
            summary.text = listOf(mod.summary, status(mod)).filter { it.isNotEmpty() }.joinToString("\n")
            state.text = if (on) "On" else "Off"
            (state.background as GradientDrawable).setColor(if (on) ON else OFF)
        }
        update()
        setOnClickListener {
            toggle(mod)
            update()
        }
        setOnKeyListener { _, keyCode, event ->
            if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (mod.choices.isNotEmpty()) showOptions(mod)
                    true
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    groupButtons[mod.group]?.requestFocus()
                    true
                }
                else -> false
            }
        }
        setOnFocusChangeListener { v, focused ->
            styleRow(v, focused)
            if (focused) detail.text = detailOf(mod)
        }
    }

    /** What the bottom of the TV screen says about the focused mod: its risk and its credit. */
    private fun detailOf(mod: Mods.Mod): CharSequence = listOfNotNull(
        mod.risk?.let { "⚠ $it" },
        mod.credit,
    ).joinToString("\n")

    /** A mod's options in place of the list: OK steps through an option's values, Left or Back returns. */
    private fun showOptions(mod: Mods.Mod) {
        optionsOf = mod
        clearList()
        list.addView(text("${mod.title}: options", 20f, Color.WHITE).apply { gravity = Gravity.START; typeface = Typeface.DEFAULT_BOLD },
            rowParams())
        for (choice in mod.choices) {
            list.addView(row("${mod.id}.${choice.key}") { title, summary, state ->
                summary.visibility = View.GONE
                title.text = choice.title
                fun update() {
                    state.text = choice.label(Mods.choice(context, service, mod, choice))
                    (state.background as GradientDrawable).setColor(OFF)
                }
                update()
                setOnClickListener {
                    val values = choice.values.map { it.first }
                    val next = values[(values.indexOf(Mods.choice(context, service, mod, choice)) + 1) % values.size]
                    Mods.setChoice(context, service, mod, choice, next)
                    update()
                }
                setOnKeyListener { _, keyCode, event ->
                    if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && event.action == KeyEvent.ACTION_DOWN) {
                        closeOptions()
                        true
                    } else {
                        false
                    }
                }
                setOnFocusChangeListener { v, focused -> styleRow(v, focused) }
            }, rowParams())
        }
        detail.text = if (isOn(mod)) "" else "${mod.title} is off: these apply once it is on."
        list.getChildAt(1)?.requestFocus()
        listScroll.scrollTo(0, 0)
        hints?.setHints(listOf(
            ButtonHints.Hint(listOf("A"), "Change"),
            ButtonHints.Hint(listOf("B"), "Back"),
        ))
    }

    private fun closeOptions() {
        val mod = optionsOf ?: return
        showGroup(mod.group)
        list.findViewWithTag<View>(mod.id)?.requestFocus()
    }

    /** A focusable row: [build] fills in its title, summary and the state on its right. */
    private fun row(tag: String, build: LinearLayout.(TextView, TextView, TextView) -> Unit): View = LinearLayout(this).apply {
        this.tag = tag
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isClickable = true
        setPadding(dp(20), dp(12), dp(20), dp(12))
        val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val title = text("", 20f, Color.WHITE).apply { gravity = Gravity.START }
        val summary = text("", 15f, DIM_TEXT).apply { gravity = Gravity.START }
        texts.addView(title)
        texts.addView(summary)
        addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val state = text("", 16f, Color.WHITE).apply {
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(6), dp(16), dp(6))
            background = GradientDrawable().apply { cornerRadius = dp(16).toFloat() }
        }
        addView(state, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(16) })
        styleRow(this, false)
        build(title, summary, state)
    }

    private fun styleRow(v: View, focused: Boolean) {
        v.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(if (focused) ROW_FOCUSED else Color.TRANSPARENT)
            if (focused) setStroke(dp(3), Color.WHITE)
        }
    }

    private fun rowParams() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }

    /** A focusable button in the picker's style. */
    private fun pill(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isClickable = true
        setPadding(dp(20), dp(10), dp(20), dp(10))
        stylePill(this, false, selected = false)
        setOnClickListener { onClick() }
    }

    /** Focused: white; the group shown on the right: a lighter grey; otherwise dark. */
    private fun stylePill(view: TextView, focused: Boolean, selected: Boolean) {
        view.background = GradientDrawable().apply {
            setColor(if (focused) Color.WHITE else if (selected) Color.rgb(0x44, 0x44, 0x52) else Color.rgb(0x2A, 0x2A, 0x34))
            cornerRadius = dp(22).toFloat()
        }
        view.setTextColor(if (focused) BACKGROUND else Color.WHITE)
    }

    // ---- Phone ----------------------------------------------------------------------------------

    private fun showPhone() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        content.addView(text("Mods · $serviceName", 24f, Color.WHITE).apply { gravity = Gravity.START; typeface = Typeface.DEFAULT_BOLD })
        content.addView(text("Changes apply as you return to $serviceName (it reloads).", 14f, DIM_TEXT).apply { gravity = Gravity.START },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        if (mods.isEmpty()) content.addView(text("$serviceName has no mods yet.", 16f, DIM_TEXT).apply { gravity = Gravity.START })
        val rows = mutableListOf<() -> Unit>() // refreshes every row (after "Turn all off" or "Reset")
        for (g in groups()) {
            content.addView(text(g.title.uppercase(), 13f, ACCENT).apply { gravity = Gravity.START; typeface = Typeface.DEFAULT_BOLD },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(20); bottomMargin = dp(4) })
            for (mod in mods.filter { it.group == g }) {
                val (view, refresh) = phoneMod(mod)
                rows += refresh
                content.addView(view)
            }
        }
        if (mods.isNotEmpty()) {
            for ((label, action) in listOf("Turn all mods off for $serviceName" to ::allOff, "Reset to defaults" to ::reset)) {
                content.addView(phoneButton(label) {
                    action()
                    rows.forEach { it() }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
            }
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(BACKGROUND)
            addView(content)
        }
        // Edge to edge (Android 15 and later draw under the system bars): keep the list between them.
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        }
        setContentView(scroll)
    }

    /** A mod on the phone: title and switch, summary, options, risk and credit; and its refresh. */
    private fun phoneMod(mod: Mods.Mod): Pair<View, () -> Unit> {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }
        val switch = Switch(this).apply {
            text = mod.title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTextColor(Color.WHITE)
        }
        box.addView(switch, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        box.addView(text(mod.summary, 14f, DIM_TEXT).apply { gravity = Gravity.START })
        mod.risk?.let { box.addView(text("⚠ $it", 14f, WARNING).apply { gravity = Gravity.START }, topMargin(4)) }
        mod.credit?.let { box.addView(text(it, 12f, DIM_TEXT).apply { gravity = Gravity.START }, topMargin(4)) }
        val health = text("", 13f, WARNING).apply { gravity = Gravity.START }
        box.addView(health, topMargin(4))
        var refresh: () -> Unit = {}
        val options = mod.choices.map { choice ->
            val option = text("", 15f, Color.WHITE).apply {
                gravity = Gravity.START
                setPadding(dp(16), dp(8), 0, dp(8))
                isClickable = true
                setOnClickListener { pickChoice(mod, choice) { refresh() } }
            }
            box.addView(option)
            choice to option
        }
        refresh = {
            val on = isOn(mod)
            switch.setOnCheckedChangeListener(null)
            switch.isChecked = on
            switch.setOnCheckedChangeListener { _, checked ->
                Mods.set(this, service, mod, checked)
                refresh()
            }
            for ((choice, option) in options) {
                option.text = "${choice.title}:  ${choice.label(Mods.choice(this, service, mod, choice))}  ▾"
                option.alpha = if (on) 1f else 0.5f
            }
            // The sleep timer's time, or the health warning (the options are listed below instead).
            val warning = listOfNotNull(sleepStatus(mod), healthStatus(mod)).joinToString("\n")
            health.text = warning
            health.visibility = if (warning.isEmpty()) View.GONE else View.VISIBLE
        }
        refresh()
        return box to refresh
    }

    private fun pickChoice(mod: Mods.Mod, choice: Mods.Choice, done: () -> Unit) {
        val current = choice.values.indexOfFirst { it.first == Mods.choice(this, service, mod, choice) }
        AlertDialog.Builder(this)
            .setTitle(choice.title)
            .setSingleChoiceItems(choice.values.map { it.second }.toTypedArray(), current) { dialog, which ->
                Mods.setChoice(this, service, mod, choice, choice.values[which].first)
                dialog.dismiss()
                done()
            }
            .show()
    }

    private fun phoneButton(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        isClickable = true
        setPadding(dp(16), dp(12), dp(16), dp(12))
        background = GradientDrawable().apply { setColor(Color.rgb(0x2A, 0x2A, 0x34)); cornerRadius = dp(24).toFloat() }
        setOnClickListener { onClick() }
    }

    private fun topMargin(value: Int) =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(value) }

    // ---- Shared ---------------------------------------------------------------------------------

    private fun text(label: CharSequence, size: Float, color: Int) = TextView(this).apply {
        text = label
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
    }

    /** Sends a key made from controller input through the usual handling, as the remote's. */
    private fun replay(event: KeyEvent): Boolean {
        replaying = true
        try {
            return dispatchKeyEvent(event)
        } finally {
            replaying = false
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!tv) return super.dispatchKeyEvent(event)
        if (!replaying) hints?.onKey(event)
        gamepad.translate(event)?.let { return replay(it) }
        // Back from a mod's options returns to the list; from the list it leaves.
        if (event.keyCode == KeyEvent.KEYCODE_BACK && optionsOf != null) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) closeOptions()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (!tv) return super.dispatchGenericMotionEvent(event)
        hints?.onMotion(event)
        return gamepad.onMotion(event) || super.dispatchGenericMotionEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus && ::gamepad.isInitialized) gamepad.release()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        /** The service whose mods to show (an id, see [Service]). */
        const val SERVICE = "service"
        /** Optionally, a mod to start on. */
        const val FOCUS = "focus"
        private val BACKGROUND = Color.rgb(0x10, 0x10, 0x16)
        private val DIM_TEXT = Color.rgb(0xB0, 0xB0, 0xB8)
        private val ROW_FOCUSED = Color.rgb(0x22, 0x22, 0x2C)
        private val ON = Color.rgb(0x3C, 0xA8, 0x45)
        private val OFF = Color.rgb(0x5A, 0x5A, 0x66)
        private val ACCENT = Color.rgb(0x8A, 0xB4, 0xF8)
        private val WARNING = Color.rgb(0xFF, 0xB0, 0x40)
    }
}
