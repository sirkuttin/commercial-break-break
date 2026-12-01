package com.commercialbreakbreak.app

import android.app.Activity
import android.content.ComponentName
import android.graphics.Color
import android.graphics.drawable.Icon
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import android.widget.Toast

/**
 * Choosing services on a TV, shown in the picker's [content]. On a fresh install it is three steps:
 * a welcome, "Which services do you use?" and "Add them to your home screen?"; from the picker's
 * "Choose services" it is the checklist alone. The choice is saved as it finishes ([finished] then
 * shows the picker); Back goes a step back (from the welcome it leaves the app, to be asked again).
 *
 * [forLauncher]: the steps a launcher asks for ([LauncherSetupActivity], contract 1): the welcome
 * and the checklist only, never the home-screen step (the launcher puts the services on its own
 * home screen), so the checklist's button saves and finishes. Back from the checklist alone calls
 * [cancelled] (by default [finished], which is what the picker and the settings list want: nothing
 * saved, their own screen again), so the launcher can tell a choice from a Back.
 */
class TvSetup(
    private val activity: Activity,
    private val content: FrameLayout,
    private val hints: ButtonHints,
    private val firstRun: Boolean,
    private val forLauncher: Boolean = false,
    private val cancelled: (() -> Unit)? = null,
    private val finished: () -> Unit,
) {
    /** "Step n of 3", or of 2 for a launcher, which leaves out the home-screen step. */
    private val stepCount = if (forLauncher) 2 else 3

    /** dp: five services (and their gaps) fit the 864 dp between the safe area's sides only smaller. */
    private val cardWidth = if (tiles.size >= 5) 160 else CARD_WIDTH

    /** Services added since the user last chose: their cards show "New". */
    private val newTiles = ServiceChoice.tvNew(activity)

    // First run starts with every service ticked: one OK goes on with all of them.
    private val picked = ServiceChoice.tvChosen(activity).map { it.id }.toMutableSet()
    private var onBack: () -> Unit = {}

    fun start() = if (firstRun) welcome() else choose()

    /** Back (or B): the previous step. */
    fun back() = onBack()

    private fun dp(value: Int) = Look.dp(activity, value)

    /** A screen inside the TV safe area. */
    private fun screen(): FrameLayout {
        content.removeAllViews()
        return FrameLayout(activity).apply {
            setPadding(dp(Look.SAFE_SIDE), dp(Look.SAFE_TOP), dp(Look.SAFE_SIDE), dp(Look.SAFE_TOP))
            clipChildren = false
            clipToPadding = false
            content.addView(this, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
    }

    private fun column() = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        clipToPadding = false
    }

    private fun row() = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        clipChildren = false
        clipToPadding = false
    }

    private fun wrap(top: Int = 0, start: Int = 0) =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(top); marginStart = dp(start) }

    private fun filler() = Space(activity).apply { layoutParams = LinearLayout.LayoutParams(0, 0, 1f) }

    private fun bottom() = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)

    /** Step 1: what the app is, and one button. */
    private fun welcome() {
        val screen = screen()
        screen.addView(column().apply {
            addView(Look.brand(activity), wrap(top = 6))
            addView(Look.text(activity, "Your streaming services, without the ads.", 40f, bold = true).apply {
                maxWidth = dp(640)
                setLineSpacing(0f, 1.1f)
            }, wrap(top = 44))
            addView(Look.text(activity, "Each service opens its own TV app, with the remote working properly. Ads are removed where they can be.",
                22f, Color.rgb(0xC9, 0xCD, 0xD4)).apply {
                maxWidth = dp(600)
                setLineSpacing(0f, 1.25f)
            }, wrap(top = 14))
        })
        val start = Look.button(activity, "Get started", primary = true) { choose() }
        screen.addView(row().apply {
            addView(start)
            addView(Look.text(activity, "Takes about 30 seconds. You can change everything later.", 16f, Look.DIM), wrap(start = 24))
            addView(filler())
            addView(Look.steps(activity, 1, stepCount))
        }, bottom())
        hints.setScreen(ButtonHints.setupScreen(firstRun))
        onBack = { activity.finish() }
        start.requestFocus()
    }

    /** Step 2 (or, from the picker, the whole thing): tick the services to show. */
    private fun choose() {
        val screen = screen()
        val top = column()
        if (firstRun) top.addView(Look.steps(activity, 2, stepCount), wrap(top = 2))
        top.addView(Look.text(activity, "Which services do you use?", 34f, bold = true), wrap(top = if (firstRun) 6 else 2))
        // For a launcher the picker isn't where the services show: the launcher's home screen is.
        val tickLine = if (forLauncher) "Press [OK|A] to tick or untick." else "Press [OK|A] to tick or untick. The picker will show only these."
        top.addView(ButtonHints.KeyHint(activity, tickLine, 18f, Look.DIM), wrap(top = 4))

        val primary = Look.button(activity, "", primary = true) {}.apply { id = View.generateViewId(); minWidth = dp(300) }
        val all = Look.button(activity, "Select all", primary = false) {}.apply { id = View.generateViewId() }
        val note = Look.text(activity, "", 15f).apply { setPadding(dp(16), 0, 0, 0) }

        val cards = row()
        val marks = mutableListOf<() -> Unit>()
        fun refresh() {
            marks.forEach { it() }
            val n = picked.size
            primary.text = when {
                n == 0 -> "Choose at least one service"
                forLauncher -> "Use $n service${if (n == 1) "" else "s"}"
                firstRun -> "Continue with $n service${if (n == 1) "" else "s"}"
                else -> "Show $n service${if (n == 1) "" else "s"}"
            }
            primary.alpha = if (n == 0) 0.4f else 1f
            when {
                n == 0 -> { note.text = "Tick one or more to continue."; note.setTextColor(Look.WARN_TEXT) }
                firstRun -> { note.text = "Updating from an older version? Nothing changes."; note.setTextColor(Look.DIM) }
                else -> note.text = ""
            }
        }
        val first = tiles.mapIndexed { i, tile ->
            val tick = Look.tick(activity, TICK)
            val card = card(tile, tick)
            card.id = View.generateViewId()
            card.nextFocusDownId = primary.id
            marks += {
                val on = tile.id in picked
                Look.setTicked(tick, on)
                card.tag = on
                card.background = cardBackground(on, card.isFocused)
            }
            card.setOnClickListener {
                if (!picked.remove(tile.id)) picked.add(tile.id)
                refresh()
            }
            card.setOnFocusChangeListener { v, focused ->
                v.background = cardBackground(v.tag == true, focused)
                v.animate().scaleX(if (focused) 1.06f else 1f).scaleY(if (focused) 1.06f else 1f).setDuration(150).start()
                v.translationZ = if (focused) dp(8).toFloat() else 0f
                // Up from the buttons returns to the card focused last.
                if (focused) { primary.nextFocusUpId = v.id; all.nextFocusUpId = v.id }
            }
            cards.addView(card, LinearLayout.LayoutParams(dp(cardWidth), LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { if (i > 0) marginStart = dp(16) })
            card
        }.first()
        top.addView(cards, wrap(top = 22).apply { marginStart = dp(2) })
        screen.addView(top)

        primary.setOnClickListener {
            if (picked.isEmpty()) {
                // Disabled: it says why, and the line beside it says what to do.
                note.animate().alpha(0.2f).setDuration(120).withEndAction { note.animate().alpha(1f).setDuration(120).start() }.start()
                return@setOnClickListener
            }
            if (firstRun && !forLauncher) {
                tilesStep()
            } else {
                ServiceChoice.setTvChosen(activity, picked.toSet())
                finished()
            }
        }
        all.setOnClickListener {
            picked.addAll(tiles.map { it.id })
            refresh()
        }
        screen.addView(column().apply {
            addView(Look.text(activity, "Also on your phone: X, Bluesky, SoundCloud, Spotify, YouTube Music (install this app on your phone).", 15f, Look.DIM))
            addView(row().apply {
                addView(primary)
                addView(all, wrap(start = 16))
                addView(filler())
                addView(note)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(18) })
        }, bottom())
        refresh()
        hints.setScreen(ButtonHints.setupScreen(firstRun))
        onBack = if (firstRun) ({ welcome() }) else cancelled ?: finished
        first.requestFocus()
    }

    /** Step 3: a home-screen tile per chosen service, or not. Either way the choice is saved. */
    private fun tilesStep() {
        val chosen = tiles.filter { it.id in picked }
        val n = chosen.size
        val screen = screen()
        val footer = ButtonHints.KeyHint(activity, "Change services or add tiles later: Choose services in the picker, or hold [OK|A] on a service.", 16f, Look.DIM)
        lateinit var add: TextView
        fun finish() {
            ServiceChoice.setTvChosen(activity, picked.toSet())
            finished()
        }
        add = Look.button(activity, "Add $n tile${if (n == 1) "" else "s"} and finish", primary = true) {
            if (add.tag == true) return@button finish()
            if (pinTiles(activity, chosen).isNotEmpty()) return@button finish()
            // The launcher took none: say so, and the button just finishes.
            footer.template = "Your launcher can't add tiles. Hold [OK|A] on a service in the picker to try again."
            footer.setTextColor(Look.WARN_TEXT)
            add.text = "Finish"
            add.tag = true
        }
        val skip = Look.button(activity, "Skip, just finish", primary = false) { finish() }

        val top = column()
        top.addView(Look.steps(activity, 3), wrap(top = 2))
        top.addView(Look.text(activity, "Add them to your home screen?", 34f, bold = true), wrap(top = 6))
        top.addView(Look.text(activity, "Each service gets its own tile, so you can start it straight from the home screen.", 20f, Look.DIM).apply {
            maxWidth = dp(720)
            setLineSpacing(0f, 1.25f)
        }, wrap(top = 6))
        val width = if (n <= 3) 170 else 150
        top.addView(row().apply {
            chosen.forEachIndexed { i, tile ->
                addView(ImageView(activity).apply {
                    setImageResource(tile.picture)
                    scaleType = ImageView.ScaleType.FIT_XY
                    Look.roundCorners(this, Look.dpf(activity, 8f))
                }, LinearLayout.LayoutParams(dp(width), dp(width * 9 / 16)).apply { if (i > 0) marginStart = dp(16) })
            }
            addView(Look.text(activity, "$n tile${if (n == 1) "" else "s"} will be added", 18f, Look.DIM), wrap(start = 24))
        }, wrap(top = 30))
        screen.addView(top)
        screen.addView(column().apply {
            addView(row().apply {
                addView(add)
                addView(skip, wrap(start = 16))
            })
            addView(footer, wrap(top = 14))
        }, bottom())
        hints.setScreen(ButtonHints.setupScreen(firstRun))
        onBack = { choose() }
        add.requestFocus()
    }

    /**
     * A checklist card: a strip with the service's name and its tick at the right end, above its
     * tile picture, which is left as it is (nothing drawn over the logo or the CB² badge).
     */
    private fun card(tile: Tile, tick: View) = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        isFocusable = true
        isClickable = true
        contentDescription = tile.name
        val border = dp(BORDER)
        setPadding(border, border, border, border)
        addView(LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10) - border, 0, dp(12) - border, 0)
            // One line; smaller on the narrower cards of five services ("Paramount+" wrapped at 20).
            addView(Look.text(activity, tile.name, if (cardWidth < CARD_WIDTH) 16f else 20f, bold = true).apply { maxLines = 1 },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(tick, LinearLayout.LayoutParams(dp(TICK), dp(TICK)))
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(STRIP)))
        val inner = cardWidth - 2 * BORDER
        addView(FrameLayout(activity).apply {
            addView(ImageView(activity).apply {
                setImageResource(tile.picture)
                scaleType = ImageView.ScaleType.FIT_XY
                Look.roundCorners(this, Look.dpf(activity, 9f), top = false)
            }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            // A service added since the user last chose (see ServiceChoice.tvNew).
            if (tile.id in newTiles) addView(Look.newBadge(activity), Look.newBadgeParams(activity))
        }, LinearLayout.LayoutParams(dp(inner), dp(inner * 9 / 16)))
    }

    private fun cardBackground(on: Boolean, focused: Boolean) = Look.rounded(
        if (on) Look.CARD_ON else Look.CARD, Look.dpf(activity, 12f), dp(BORDER), if (focused) Color.WHITE else Color.TRANSPARENT,
    )

    companion object {
        /** dp: four cards and their gaps fit the 864 dp between the safe area's sides. */
        private const val CARD_WIDTH = 200
        private const val BORDER = 3
        /** dp: the tick in the name strip, and the strip's height. */
        private const val TICK = 28
        private const val STRIP = 44

        /**
         * Asks the launcher for a home-screen tile (shortcut) per service, and says which it took.
         * Projectivy adds them to its "Shortcuts" row without asking (other launchers may ask first,
         * or ignore the request); the app keeps its one tile, so this is how someone gets a tile per
         * service they use. Returns the ones the launcher took.
         */
        fun pinTiles(activity: Activity, services: List<Tile>): List<Tile> {
            fun label(tile: Tile): CharSequence =
                activity.packageManager.getActivityInfo(ComponentName(activity, tile.activity), 0).loadLabel(activity.packageManager)
            val added = services.filter { tile ->
                ServiceChoice.pin(activity, tile.id, label(tile), Icon.createWithResource(activity, tile.picture), tile.activity)
            }
            Toast.makeText(
                activity,
                if (added.isNotEmpty()) "Added ${added.joinToString { label(it) }} to the home screen" else "Your launcher can't add tiles",
                Toast.LENGTH_LONG,
            ).show()
            return added
        }
    }
}

