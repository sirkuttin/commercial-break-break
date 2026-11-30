package com.commercialbreakbreak.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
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
import android.widget.TextView

/**
 * The Settings screen of one service (the code calls them mods, see [Mods]): one flat list of its
 * mods, each a switch, in the registry's order. An on/off option of a mod is a smaller switch under
 * it, shown while the mod is on; a mod with many options opens a page of its own ("Choose what to
 * skip", the sleep timer). A risky mod asks before it turns on. "Use recommended settings" shows once
 * anything differs from the defaults, and the mods' credits are one line at the end.
 *
 * On a TV: Up and Down move, OK changes, Back leaves (from a page, back to the list); Left and Right
 * do nothing. On a phone: tap a row. Changes are stored at once; an open service applies them as it
 * comes back to the screen (see ServiceActivity.applyMods, which says "Settings applied" if it had to
 * reload).
 *
 * Opened from the picker (hold OK on a service), from inside a TV service (holding Menu, or the
 * controller guide's "CB² settings" button), and from a phone icon's long-press menu.
 *
 * On a TV it also shows the app's Controller settings ([ControllerSettings], screen id
 * "controller"), from the picker's "Controller" button and the controller guide's "Controller
 * settings" row: a switch, an action row (the controller card) and a one-of-several page (the
 * button style, see [picksOne]).
 */
class ModsActivity : Activity() {

    private var tv = true
    private lateinit var service: String
    private lateinit var serviceName: String
    private lateinit var mods: List<Mods.Mod>
    private lateinit var gamepad: Gamepad
    private var hints: ButtonHints? = null
    private var replaying = false

    private lateinit var root: FrameLayout
    /** Holds the page shown (the list, or a mod's own page), rebuilt on every change. */
    private lateinit var pageHolder: FrameLayout
    private var scroll: ScrollView? = null
    /** The mod whose own page is open, or null for the list. */
    private var page: Mods.Mod? = null
    /** TV: the focusable rows in order, for Up and Down. */
    private val rows = mutableListOf<View>()
    /** The confirmation over the screen, and its buttons ("Keep it off" first). */
    private var dialog: View? = null
    /** The row the confirmation is for, which gets the focus back. */
    private var dialogFor: String? = null
    private val dialogButtons = mutableListOf<View>()
    /** True while the screen is rebuilt: the row that gets focus back doesn't animate. */
    private var restoring = false

    override fun onCreate(savedInstanceState: Bundle?) {
        tv = Device.isTv(this)
        // A phone keeps its status bar (drawn over, see the insets below).
        if (!tv) setTheme(android.R.style.Theme_DeviceDefault_NoActionBar)
        super.onCreate(savedInstanceState)
        gamepad = Gamepad(null) { replay(it) }
        root = FrameLayout(this).apply { setBackgroundColor(BACKGROUND) }
        pageHolder = FrameLayout(this)
        root.addView(pageHolder, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        if (tv) {
            // The controller guide (hold Start or press Select) for this screen.
            val hints = ButtonHints(this) { dispatchKeyEvent(it) }
            this.hints = hints
            root.addView(hints, ButtonHints.overlayParams())
        } else if (Build.VERSION.SDK_INT >= 30) {
            // Edge to edge (Android 15 and later draw under the system bars): keep between them.
            root.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        }
        setContentView(root)
        if (!tv) Look.lightBarIcons(window)
        show()
    }

    private fun show() {
        service = serviceOf(intent) ?: return finish()
        serviceName = serviceName(service)
        // A service's Settings: the guide ends with the way to the Controller settings (not on those).
        hints?.controllerSettings = if (service == ControllerSettings.SCREEN) null else ({ startActivity(ControllerSettings.intent(this)) })
        mods = Mods.of(service, tv)
        page = null
        closeDialog()
        render(intent.getStringExtra(FOCUS)?.takeIf { id -> mods.any { it.id == id } }, keepScroll = false)
    }

    // Shown again with a new intent (singleTop: launched again while on top, maybe for another
    // service): settings may have changed meanwhile, so it is drawn afresh.
    override fun onNewIntent(intent: Intent) {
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
        if (id == ControllerSettings.SCREEN) return "Controller"
        tiles.firstOrNull { it.id == id }?.let { return it.name }
        @Suppress("DEPRECATION") // getPackageInfo(String, PackageInfoFlags) is API 33
        val activities = packageManager.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES or PackageManager.GET_META_DATA).activities
        val activity = activities?.firstOrNull { it.metaData?.getString("service") == id }
        // substringBefore: newUser builds' labels go on ("X CB² test").
        return activity?.loadLabel(packageManager)?.toString()?.substringBefore(" CB²") ?: id
    }

    private fun isOn(mod: Mods.Mod) = Mods.isOn(this, service, tv, mod)

    private fun choiceOn(mod: Mods.Mod, choice: Mods.Choice) = Mods.choice(this, service, mod, choice) != Mods.OFF

    /** Mods whose row opens their page rather than being a switch (the sleep timer, the button style). */
    private fun opensPage(mod: Mods.Mod) = mod.id == SleepTimer.ID || picksOne(mod)

    /**
     * A mod that is one choice of several, always in force (the button style): its row shows the
     * value and opens a page of the values, the chosen one ticked, as the sleep timer's.
     */
    private fun picksOne(mod: Mods.Mod) = mod.choicesPage != null && mod.choices.size == 1 && !mod.choices[0].isSwitch

    // ---- Building the screen --------------------------------------------------------------------

    /**
     * Draws the page shown afresh, with the focus (TV) on the row tagged [focus] (else the first), and
     * on a phone where it was scrolled to.
     */
    private fun render(focus: String? = null, keepScroll: Boolean = true) {
        // The Controller settings: a changed (or reset) Button style redraws every glyph in it.
        if (service == ControllerSettings.SCREEN) Controllers.restyle(this)
        val scrollY = if (keepScroll) scroll?.scrollY ?: 0 else 0
        pageHolder.removeAllViews()
        rows.clear()
        val current = page
        val title = current?.choicesPage ?: "$serviceName settings"
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        when {
            current == null -> fillList(body)
            picksOne(current) -> fillPickPage(body, current)
            opensPage(current) -> fillSleepPage(body, current)
            else -> fillChoicesPage(body, current)
        }

        val scroll = ScrollView(this).apply {
            isFocusable = false
            isVerticalScrollBarEnabled = !tv
            // Clipped, so rows scrolled up don't draw over the header; the body's side padding
            // leaves room for the focused row's growth.
            addView(body)
        }
        this.scroll = scroll
        val help = current?.choicesHelp?.let { if (tv && !opensPage(current)) "$it [OK|A] turns a row on or off." else it }
        if (tv) {
            val column = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(Look.SAFE_SIDE), dp(Look.SAFE_TOP), dp(Look.SAFE_SIDE), 0)
                clipChildren = false
                clipToPadding = false
            }
            column.addView(header(title, badge = current == null, 28f), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)))
            if (help != null) {
                column.addView(ButtonHints.KeyHint(this, help, 16f, DIM), params(top = 6))
            }
            // The list is 640 dp wide; the scroll runs to the screen's foot, its end kept in the safe area.
            body.setPadding(dp(8), dp(6), dp(8), dp(Look.SAFE_TOP))
            column.addView(scroll, LinearLayout.LayoutParams(dp(640 + 16), 0, 1f).apply {
                topMargin = dp(if (help != null) 10 else 20)
                marginStart = -dp(8)
            })
            pageHolder.addView(column)
            hints?.setScreen(ButtonHints.modsScreen(title))
        } else {
            val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            column.addView(phoneBar(title, badge = current == null), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)))
            if (help != null) column.addView(text(help, 14f, DIM).apply { setPadding(dp(16), dp(4), dp(16), dp(14)) })
            column.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            pageHolder.addView(column)
        }
        if (tv) {
            val target = rows.firstOrNull { it.tag == focus } ?: rows.firstOrNull()
            restoring = true
            target?.requestFocus()
            restoring = false
            if (keepScroll) scroll.post { scroll.scrollTo(0, scrollY); target?.let { reveal(it) } }
        } else if (keepScroll) {
            scroll.post { scroll.scrollTo(0, scrollY) }
        }
    }

    /** The main list: each mod, its options under it while it is on, the reset and the credits. */
    private fun fillList(body: LinearLayout) {
        // What a phone list's switches don't cover (Paramount+'s live TV and its ads).
        if (!tv) PHONE_NOTES[service]?.let { note -> body.addView(text(note, 14f, DIM).apply { setPadding(dp(16), dp(12), dp(16), dp(12)) }) }
        if (mods.isEmpty()) body.addView(text("$serviceName has no settings yet.", if (tv) 18f else 16f, DIM).apply { if (!tv) setPadding(dp(16), dp(16), dp(16), 0) })
        for (mod in mods) {
            val on = isOn(mod)
            body.addView(modRow(mod, on), rowParams(main = true))
            if (on && !opensPage(mod)) {
                if (mod.choicesPage != null) {
                    body.addView(childRow("${mod.id}.page", mod.choicesPage, null, chevron = true) { openPage(mod) }, rowParams(main = false))
                } else {
                    for (choice in mod.choicesFor(service).filter { it.isSwitch }) {
                        body.addView(childRow("${mod.id}.${choice.key}", choice.title, choice.summary, switch = choiceOn(mod, choice)) {
                            Mods.setChoice(this, service, mod, choice, if (choiceOn(mod, choice)) Mods.OFF else choice.onValue)
                            render("${mod.id}.${choice.key}")
                        }, rowParams(main = false))
                    }
                }
            }
            if (!tv) body.addView(divider())
        }
        if (Mods.differsFromDefaults(this, service, tv)) {
            body.addView(plainRow(RESET, "Use recommended settings") {
                Mods.reset(this, service)
                scroll?.scrollTo(0, 0)
                render(null, keepScroll = false)
            }, rowParams(main = false).apply { topMargin = dp(if (tv) 4 else 8) })
        }
        Mods.creditLine(mods)?.let { credit ->
            body.addView(text(credit, if (tv) 14f else 13f, CREDIT).apply {
                if (tv) setPadding(dp(16), dp(8), dp(16), 0) else setPadding(dp(16), dp(14), dp(16), dp(14))
                setLineSpacing(0f, 1.25f)
            })
        }
    }

    /** A mod's row: name, its one line (or its risk, or the health warning), and its switch or value. */
    private fun modRow(mod: Mods.Mod, on: Boolean): View {
        if (mod.id == ControllerSettings.CARD) return cardRow(mod)
        if (picksOne(mod)) return pickRow(mod)
        val sleep = opensPage(mod)
        // Turned off by the remote config: says why, and stays off until the config lets it go.
        val forced = if (sleep) null else RemoteConfig.offReason(this, service, mod.id)
        val (line, warn) = when {
            forced != null -> forced to true
            mod.riskLine != null -> mod.riskLine to true
            on && Mods.mayNotWork(this, service, mod) -> HEALTH to true
            sleep -> (SleepTimer.describe(this, Mods.choice(this, service, mod, mod.choices.first { it.key == SleepTimer.ACTION })) ?: mod.summary) to false
            else -> mod.summary to false
        }
        val row = row(mod.id, main = true)
        row.addView(texts(mod.title, line, if (warn) AMBER else DIM, main = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (sleep) {
            row.addView(text(if (on) "On" else "Off", if (tv) 18f else 15f, CHILD, medium = true))
            row.addView(chevron())
            row.setOnClickListener { openPage(mod) }
        } else {
            row.addView(SwitchView(this, tv, on), switchParams())
            row.setOnClickListener {
                if (forced != null) {
                    android.widget.Toast.makeText(this, forced, android.widget.Toast.LENGTH_LONG).show()
                } else if (!isOn(mod) && mod.risk != null) {
                    confirm(mod)
                } else {
                    Mods.set(this, service, mod, !isOn(mod))
                    render(mod.id)
                }
            }
        }
        return row
    }

    /**
     * The controller card's row: not a switch but an action. OK shows the one-time card again (on the
     * next controller use in the picker or while browsing); while it is due the row says so, ticked.
     */
    private fun cardRow(mod: Mods.Mod): View {
        val due = ControllerSettings.cardDue(this)
        val row = row(mod.id, main = true)
        row.addView(texts(mod.title, if (due) CARD_DUE else mod.summary, DIM, main = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (due) {
            row.addView(text("✓", if (tv) 22f else 20f, ON, bold = true).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(dp(34), ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(14) })
        } else {
            row.addView(text("Show again", if (tv) 18f else 15f, CHILD, medium = true), switchParams())
        }
        row.setOnClickListener {
            ControllerSettings.showCardAgain(this)
            render(mod.id)
        }
        return row
    }

    /** A one-of-several mod's row (see [picksOne]): its name and line, the chosen value and a chevron. */
    private fun pickRow(mod: Mods.Mod): View {
        val choice = mod.choices.single()
        val row = row(mod.id, main = true)
        row.addView(texts(mod.title, mod.summary, DIM, main = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(text(choice.label(Mods.choice(this, service, mod, choice)), if (tv) 18f else 15f, CHILD, medium = true), switchParams())
        row.addView(chevron())
        row.setOnClickListener { openPage(mod) }
        return row
    }

    /** A one-of-several mod's page: each value a row, the chosen one ticked; OK chooses (and stays). */
    private fun fillPickPage(body: LinearLayout, mod: Mods.Mod) {
        val choice = mod.choices.single()
        val chosen = Mods.choice(this, service, mod, choice)
        for ((value, label) in choice.values) {
            val tag = "${mod.id}.$value"
            val row = pageRow(tag)
            row.addView(text(label, if (tv) 19f else 16f, TEXT, bold = tv), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            // Button style: each style's buttons as it draws them (Automatic: the controller last used).
            if (mod.id == ControllerSettings.STYLE) {
                row.addView(ButtonHints.stylePreview(this, ControllerSettings.family(value, Controllers.detected)),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(16) })
            }
            row.addView(text(if (value == chosen) "✓" else "", if (tv) 22f else 20f, ON, bold = true).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(dp(34), ViewGroup.LayoutParams.WRAP_CONTENT))
            row.setOnClickListener {
                Mods.setChoice(this, service, mod, choice, value)
                render(tag)
            }
            body.addView(row, pageRowParams())
            if (!tv) body.addView(divider())
        }
    }

    /** A row under a mod, indented: an on/off option, or the way to the mod's own page. */
    private fun childRow(tag: String, title: String, summary: String?, switch: Boolean? = null, chevron: Boolean = false, onClick: () -> Unit): View {
        val row = row(tag, main = false)
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(title, if (tv) 18f else 16f, CHILD, medium = true))
        summary?.let { texts.addView(text(it, if (tv) 14f else 13f, DIM).apply { singleLine() }) }
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        switch?.let { row.addView(SwitchView(this, tv, it), switchParams()) }
        if (chevron) row.addView(chevron())
        row.setOnClickListener { onClick() }
        return row
    }

    /** A plain text button row ("Use recommended settings"). */
    private fun plainRow(tag: String, label: String, onClick: () -> Unit): View {
        // Lined up with the mods' names, not indented like an option.
        val row = row(tag, main = false).apply { setPaddingRelative(dp(16), paddingTop, paddingEnd, paddingBottom) }
        row.addView(text(label, if (tv) 18f else 16f, TEXT, medium = true))
        row.setOnClickListener { onClick() }
        return row
    }

    /** "Choose what to skip": each option a switch. */
    private fun fillChoicesPage(body: LinearLayout, mod: Mods.Mod) {
        for (choice in mod.choicesFor(service)) {
            val tag = "${mod.id}.${choice.key}"
            val row = pageRow(tag)
            row.addView(text(choice.title, if (tv) 19f else 16f, TEXT, bold = tv), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(SwitchView(this, tv, choiceOn(mod, choice)), switchParams())
            row.setOnClickListener {
                Mods.setChoice(this, service, mod, choice, if (choiceOn(mod, choice)) Mods.OFF else choice.onValue)
                render(tag)
            }
            body.addView(row, pageRowParams())
            if (!tv) body.addView(divider())
        }
    }

    /** The sleep timer's page: Off or a length (choosing one starts it), then what happens at the end. */
    private fun fillSleepPage(body: LinearLayout, mod: Mods.Mod) {
        val minutes = mod.choices.first { it.key == SleepTimer.MINUTES }
        val action = mod.choices.first { it.key == SleepTimer.ACTION }
        val running = isOn(mod)
        val chosen = Mods.choice(this, service, mod, minutes)
        val options = listOf(Mods.OFF to "Off") + minutes.values
        for ((value, label) in options) {
            val tag = "${mod.id}.$value"
            val ticked = if (value == Mods.OFF) !running else running && value == chosen
            val row = pageRow(tag)
            row.addView(text(label, if (tv) 19f else 16f, TEXT, bold = tv), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(text(if (ticked) "✓" else "", if (tv) 22f else 20f, ON, bold = true).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(dp(34), ViewGroup.LayoutParams.WRAP_CONTENT))
            row.setOnClickListener {
                if (value == Mods.OFF) {
                    Mods.set(this, service, mod, false)
                } else {
                    Mods.setChoice(this, service, mod, minutes, value)
                    Mods.set(this, service, mod, true)
                }
                render(tag)
            }
            body.addView(row, pageRowParams())
            if (!tv) body.addView(divider())
        }
        val tag = "${mod.id}.${action.key}"
        val row = pageRow(tag)
        row.addView(text(action.title, if (tv) 19f else 16f, TEXT, bold = tv), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val now = Mods.choice(this, service, mod, action)
        if (tv) {
            row.addView(text(action.label(now), 18f, CHILD, medium = true))
            row.setOnClickListener {
                val values = action.values.map { it.first }
                Mods.setChoice(this, service, mod, action, values[(values.indexOf(now) + 1) % values.size])
                render(tag)
            }
        } else {
            row.addView(segmented(action.values, now) { value ->
                Mods.setChoice(this, service, mod, action, value)
                render(tag)
            })
        }
        body.addView(row, pageRowParams().apply { topMargin = dp(if (tv) 10 else 0) })
    }

    private fun openPage(mod: Mods.Mod) {
        page = mod
        // A one-of-several page starts on the value chosen.
        val chosen = if (picksOne(mod)) mod.choices.single().let { "${mod.id}.${Mods.choice(this, service, mod, it)}" } else null
        render(chosen, keepScroll = false)
    }

    /** Back from a mod's page: the list, with the focus on the row that opened it. */
    private fun closePage() {
        val mod = page ?: return
        page = null
        render(if (opensPage(mod)) mod.id else "${mod.id}.page", keepScroll = false)
    }

    // ---- The confirmation for a risky mod ---------------------------------------------------------

    /** Asks before [mod] turns on ([Mods.Mod.risk]): "Keep it off" (focused; also Back) or "Turn on". */
    private fun confirm(mod: Mods.Mod) {
        closeDialog()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(DIALOG, 16, 1, DIALOG_BORDER)
            setPadding(dp(if (tv) 32 else 22), dp(if (tv) 28 else 22), dp(if (tv) 32 else 22), dp(if (tv) 24 else 18))
            isClickable = true // touches on it don't reach the scrim
        }
        box.addView(text(mod.riskTitle ?: mod.title, if (tv) 24f else 20f, TEXT, bold = true))
        box.addView(text(mod.risk ?: "", if (tv) 18f else 15f, DIALOG_TEXT).apply { setLineSpacing(0f, 1.3f) }, params(top = 10))
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        dialogButtons.clear()
        val keep = dialogButton("Keep it off", PRIMARY, Color.WHITE) { closeDialog() }
        val turnOn = dialogButton("Turn on", WARN_BG, AMBER) {
            closeDialog()
            Mods.set(this, service, mod, true)
            render(mod.id)
        }
        for ((i, button) in listOf(keep, turnOn).withIndex()) {
            dialogButtons += button
            buttons.addView(button, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(if (tv) 48 else 44)).apply { if (i > 0) marginStart = dp(10) })
        }
        box.addView(buttons, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(20) })
        val scrim = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(0x99, 0, 0, 0)) // 60 %
            isClickable = true
            setOnClickListener { closeDialog() }
            addView(box, FrameLayout.LayoutParams(dp(if (tv) 560 else 312), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }
        dialog = scrim
        dialogFor = mod.id
        root.addView(scrim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        if (tv) keep.requestFocus()
    }

    private fun dialogButton(label: String, fill: Int, colour: Int, onClick: () -> Unit) = text(label, if (tv) 17f else 16f, colour, bold = true).apply {
        gravity = Gravity.CENTER
        setPadding(dp(if (tv) 22 else 16), 0, dp(if (tv) 22 else 16), 0)
        isFocusable = tv
        isClickable = true
        background = rounded(fill, if (tv) 24 else 22, 3, Color.TRANSPARENT)
        setOnFocusChangeListener { v, focused -> v.background = rounded(fill, if (tv) 24 else 22, 3, if (focused) Color.WHITE else Color.TRANSPARENT) }
        setOnClickListener { onClick() }
    }

    /** Closes the confirmation (as "Keep it off"), the focus back on the row it was for. */
    private fun closeDialog() {
        val shown = dialog ?: return
        dialog = null
        dialogButtons.clear()
        root.removeView(shown)
        if (tv) rows.firstOrNull { it.tag == dialogFor }?.requestFocus()
    }

    // ---- Views ----------------------------------------------------------------------------------

    /** A row: [main] for a mod (a card), otherwise a lighter, indented one. Focusable on a TV. */
    private fun row(tag: String, main: Boolean): LinearLayout = LinearLayout(this).apply {
        this.tag = tag
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        if (tv) {
            isFocusable = true
            minimumHeight = dp(if (main) 62 else 44)
            setPadding(dp(if (main) 16 else 16 + 32), dp(if (main) 6 else 2), dp(16), dp(if (main) 6 else 2))
            styleRow(this, main, false)
            setOnFocusChangeListener { v, focused -> styleRow(v, main, focused) }
            rows += this
        } else {
            minimumHeight = dp(if (main) 72 else 52)
            setPadding(dp(if (main) 16 else 32), dp(10), dp(16), dp(10))
            background = touchFeedback()
        }
    }

    /** A row of a mod's own page: a card on a TV (44 dp), a plain line on a phone (60 dp). */
    private fun pageRow(tag: String): LinearLayout = LinearLayout(this).apply {
        this.tag = tag
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        if (tv) {
            isFocusable = true
            minimumHeight = dp(44)
            setPadding(dp(16), dp(2), dp(16), dp(2))
            styleRow(this, true, false)
            setOnFocusChangeListener { v, focused -> styleRow(v, true, focused) }
            rows += this
        } else {
            minimumHeight = dp(60)
            setPadding(dp(16), dp(6), dp(16), dp(6))
            background = touchFeedback()
        }
    }

    /** Focused: a white border, a lighter card and a little larger (150 ms). */
    private fun styleRow(v: View, main: Boolean, focused: Boolean) {
        v.background = rounded(if (focused) ROW_FOCUSED else if (main) ROW else Color.TRANSPARENT, 12, 3, if (focused) Color.WHITE else Color.TRANSPARENT)
        val scale = if (focused) 1.02f else 1f
        v.animate().cancel()
        if (restoring || !focused) {
            v.scaleX = scale
            v.scaleY = scale
        } else {
            v.animate().scaleX(scale).scaleY(scale).setDuration(150).start()
        }
        if (focused) reveal(v)
    }

    /** Keeps the focused row in view; the last one brings the credit line with it. */
    private fun reveal(v: View) {
        val scroll = scroll ?: return
        if (v == rows.lastOrNull()) scroll.post { scroll.smoothScrollTo(0, (scroll.getChildAt(0)?.height ?: 0)) }
    }

    private fun texts(title: String, line: String, lineColour: Int, main: Boolean) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(text(title, if (tv) 20f else 17f, TEXT, bold = true))
        addView(text(line, if (tv) 15f else 14f, lineColour).apply {
            if (tv) singleLine() else setLineSpacing(0f, 1.2f)
        }, params(top = if (main) 3 else 2))
    }

    private fun header(title: String, badge: Boolean, size: Float) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        if (badge) addView(Look.badge(context), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(12) })
        addView(text(title, size, TEXT, bold = true).apply { includeFontPadding = false })
    }

    /** A phone's top bar: ← (Back), the badge and the title. */
    private fun phoneBar(title: String, badge: Boolean) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), 0, dp(12), 0)
        addView(text("←", 24f, TEXT).apply {
            gravity = Gravity.CENTER
            isClickable = true
            contentDescription = "Back"
            background = touchFeedback()
            setOnClickListener { back() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(4) })
        if (badge) addView(Look.badge(context), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(12) })
        addView(text(title, 20f, TEXT, bold = true).apply { singleLine() })
    }

    /** A phone's choice of a few values side by side ("Pause" | "Close the app"). */
    private fun segmented(values: List<Pair<String, String>>, chosen: String, pick: (String) -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        values.forEachIndexed { i, (value, label) ->
            val on = value == chosen
            val r = dp(20).toFloat()
            addView(text(label, 14f, if (on) ON_TEXT else DIM, bold = true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(12), 0, dp(12), 0)
                isClickable = true
                background = GradientDrawable().apply {
                    setColor(if (on) ON else SEGMENT)
                    setStroke(dp(1), if (on) ON else SEGMENT_BORDER)
                    cornerRadii = when (i) {
                        0 -> floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
                        values.size - 1 -> floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
                        else -> FloatArray(8)
                    }
                }
                setOnClickListener { pick(value) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)).apply { if (i > 0) marginStart = -dp(1) })
        }
    }

    private fun chevron() = text("›", 24f, DIM).apply {
        includeFontPadding = false
        setPadding(dp(10), 0, 0, dp(3))
    }

    private fun divider() = View(this).apply { setBackgroundColor(DIVIDER) }.also {
        it.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
    }

    private fun switchParams() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(14) }

    private fun rowParams(main: Boolean) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        if (tv) bottomMargin = dp(if (main) 6 else 4)
    }

    private fun pageRowParams() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        if (tv) bottomMargin = dp(2)
    }

    private fun params(top: Int = 0) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }

    private fun text(label: CharSequence, size: Float, colour: Int, bold: Boolean = false, medium: Boolean = false) = TextView(this).apply {
        text = label
        setTextColor(colour)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        typeface = when {
            bold -> Typeface.DEFAULT_BOLD
            medium -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            else -> Typeface.DEFAULT
        }
    }

    private fun TextView.singleLine() {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun rounded(colour: Int, radius: Int, stroke: Int = 0, strokeColour: Int = Color.TRANSPARENT) = GradientDrawable().apply {
        setColor(colour)
        cornerRadius = dp(radius).toFloat()
        if (stroke > 0) setStroke(dp(stroke), strokeColour)
    }

    /** A phone row's touch feedback (the system's ripple). */
    private fun touchFeedback() = TypedValue().let { value ->
        theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
        getDrawable(value.resourceId)
    }

    /** A switch as the design draws it: green with "On" or grey with "Off" (the word on TVs only). */
    private class SwitchView(context: Context, private val tv: Boolean, private val on: Boolean) : View(context) {
        private val density = resources.displayMetrics.density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 15f, resources.displayMetrics)
        }

        init {
            isFocusable = false
            isClickable = false
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
            setMeasuredDimension(((if (tv) 72 else 48) * density).toInt(), ((if (tv) 34 else 28) * density).toInt())

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            paint.color = if (on) ON else OFF
            canvas.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, paint)
            val knob = (if (tv) 26 else 22) * density
            val inset = (h - knob) / 2
            paint.color = Color.WHITE
            canvas.drawCircle(if (on) w - inset - knob / 2 else inset + knob / 2, h / 2, knob / 2, paint)
            if (tv) {
                paint.color = if (on) ON_TEXT else Color.WHITE
                val baseline = h / 2 - (paint.ascent() + paint.descent()) / 2
                canvas.drawText(if (on) "On" else "Off", (if (on) 12 else 36) * density, baseline, paint)
            }
        }
    }

    // ---- Keys -----------------------------------------------------------------------------------

    /** Back: the confirmation (as "Keep it off"), a mod's page, or the screen. */
    private fun back() {
        when {
            dialog != null -> closeDialog()
            page != null -> closePage()
            else -> finish()
        }
    }

    @Deprecated("Back is taken as a key (see dispatchKeyEvent); this is for a Back that comes otherwise.")
    override fun onBackPressed() = back()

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
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) back()
            return true
        }
        if (!tv) return super.dispatchKeyEvent(event)
        if (!replaying && hints?.onKey(event) == true) return true
        gamepad.translate(event)?.let { return replay(it) }
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (event.action == KeyEvent.ACTION_DOWN) move(event.keyCode)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /** Up and Down through the rows (staying at either end); in the confirmation, Left and Right. */
    private fun move(key: Int) {
        if (dialog != null) {
            val at = dialogButtons.indexOfFirst { it.isFocused }
            val next = when (key) {
                KeyEvent.KEYCODE_DPAD_LEFT -> at - 1
                KeyEvent.KEYCODE_DPAD_RIGHT -> at + 1
                else -> return
            }
            dialogButtons.getOrNull(next.coerceIn(0, dialogButtons.size - 1))?.requestFocus()
            return
        }
        val at = rows.indexOfFirst { it.isFocused }
        val next = when (key) {
            KeyEvent.KEYCODE_DPAD_UP -> at - 1
            KeyEvent.KEYCODE_DPAD_DOWN -> at + 1
            else -> return // Left and Right do nothing
        }
        rows.getOrNull(next.coerceIn(0, rows.size - 1))?.requestFocus()
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (!tv) return super.dispatchGenericMotionEvent(event)
        if (hints?.onMotion(event) == true) return true
        return gamepad.onMotion(event) || super.dispatchGenericMotionEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus && ::gamepad.isInitialized) gamepad.release()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        /** A line at the top of a service's phone list, where the TV's switches don't apply. */
        private val PHONE_NOTES = mapOf(
            "paramount" to "Movies and shows play in the app's own player (the website can't play them on a phone). " +
                "Live TV plays on the website, with its ads: they are part of the broadcast.",
        )

        /** The service whose settings to show (an id, see [Service]); also in the intent's data, see [intent]. */
        const val SERVICE = "service"

        /**
         * The intent that opens [service]'s Settings screen. Its data, cb2://settings/<id>, names the
         * service as well as the extra: Android tells launches apart by intent filter (action, data,
         * component, ...) but not extras, so with the extra alone, opening one service's Settings
         * while another's was open (a launch with FLAG_ACTIVITY_NEW_TASK and no CLEAR_TASK) only
         * brought the old screen to the front. The phone shortcuts (res/xml/shortcuts_*.xml) carry
         * the same data.
         */
        fun intent(context: android.content.Context, service: String): Intent =
            Intent(context, ModsActivity::class.java).setData(uri(service)).putExtra(SERVICE, service)

        fun uri(service: String): android.net.Uri = android.net.Uri.parse("$SCHEME://$HOST/$service")

        /** The service an intent names: its data's (cb2://settings/<id>), else its extra. */
        fun serviceOf(intent: Intent): String? =
            intent.data?.takeIf { it.scheme == SCHEME && it.host == HOST }?.lastPathSegment
                ?: intent.getStringExtra(SERVICE)

        private const val SCHEME = "cb2"
        private const val HOST = "settings"
        /** Optionally, a mod to start on. */
        const val FOCUS = "focus"
        private const val RESET = "reset"
        private const val CARD_DUE = "It shows the next time you use the controller in the picker or while browsing."
        private const val HEALTH ="Hasn't removed anything in a week. It may not be working."
        private val BACKGROUND = Look.BACKGROUND
        private val TEXT = Look.TEXT
        private val DIM = Look.DIM
        private val CHILD = Color.rgb(0xCF, 0xD3, 0xDA)
        private val CREDIT = Color.rgb(0x7D, 0x82, 0x8B)
        private val ROW = Color.rgb(0x17, 0x19, 0x1E)
        private val ROW_FOCUSED = Color.rgb(0x23, 0x27, 0x36)
        private val ON = Color.rgb(0x35, 0xC4, 0x6A)
        private val ON_TEXT = Color.rgb(0x08, 0x22, 0x0F)
        private val OFF = Color.rgb(0x4A, 0x4C, 0x55)
        private val AMBER = Color.rgb(0xF0, 0xB4, 0x29)
        private val DIVIDER = Color.rgb(0x1E, 0x20, 0x26)
        private val DIALOG = Color.rgb(0x23, 0x26, 0x2D)
        private val DIALOG_BORDER = Color.rgb(0x4A, 0x4D, 0x55)
        private val DIALOG_TEXT = Color.rgb(0xD4, 0xD7, 0xDD)
        private val PRIMARY = Look.PRIMARY
        private val WARN_BG = Color.rgb(0x3A, 0x2F, 0x12)
        private val SEGMENT = Color.rgb(0x1D, 0x1F, 0x25)
        private val SEGMENT_BORDER = Color.rgb(0x3A, 0x3D, 0x45)
    }
}
