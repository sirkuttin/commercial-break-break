package com.commercialbreakbreak.app

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * The app's one home-screen tile: a row of services to open. Each service opens in its own task
 * (see Tiles.kt), so switching back to one returns to it as it was left.
 */
class PickerActivity : Activity() {

    private lateinit var gamepad: Gamepad
    private val cards = mutableMapOf<String, View>()
    private val prefs by lazy { getSharedPreferences("picker", MODE_PRIVATE) }
    private var held = false // select is held down past a long press

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The picker is the TV's way in: TVs show only it, not the phone icons.
        if (Device.isTv(this)) Device.hidePhoneIcons(this)
        // A controller's A/B and stick act as the remote's select/Back and D-pad here too, the same
        // way as in the services (the virtual controller adb uses has no fallback keys of its own).
        gamepad = Gamepad(null) { dispatchKeyEvent(it) }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            clipChildren = false // the focused card grows past its slot
        }
        for (tile in tiles) {
            val card = card(tile)
            cards[tile.id] = card
            row.addView(card, LinearLayout.LayoutParams(dp(TILE_WIDTH + 2 * OUTLINE), LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { setMargins(dp(16), 0, dp(16), 0) })
        }

        val title = TextView(this).apply {
            text = applicationInfo.loadLabel(packageManager)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 40f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val hint = TextView(this).apply {
            text = "Hold OK on a service to add its own tile to the home screen"
            setTextColor(DIM_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(BACKGROUND)
            clipChildren = false
            addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(56) })
            addView(row)
            addView(hint, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(56) })
        })
    }

    override fun onResume() {
        super.onResume()
        // Start on the service opened last (also when coming back from one).
        (cards[prefs.getString(LAST, null)] ?: cards.values.first()).requestFocus()
    }

    private fun card(tile: Tile): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        isFocusable = true
        isClickable = true
        contentDescription = tile.name
        val picture = ImageView(context).apply {
            setImageResource(tile.picture)
            scaleType = ImageView.ScaleType.FIT_XY
            setPadding(dp(OUTLINE), dp(OUTLINE), dp(OUTLINE), dp(OUTLINE))
        }
        val name = TextView(context).apply {
            text = tile.name
            setTextColor(DIM_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            gravity = Gravity.CENTER
        }
        addView(picture, LinearLayout.LayoutParams(dp(TILE_WIDTH + 2 * OUTLINE), dp(TILE_WIDTH * 9 / 16 + 2 * OUTLINE)))
        addView(name, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(16) })

        // Focus: the card grows and its picture gets a white outline, readable from the couch.
        val outline = GradientDrawable().apply {
            setStroke(dp(OUTLINE), Color.WHITE)
            cornerRadius = dp(6).toFloat()
        }
        setOnFocusChangeListener { _, focused ->
            picture.background = if (focused) outline else null
            name.setTextColor(if (focused) Color.WHITE else DIM_TEXT)
            animate().scaleX(if (focused) 1.12f else 1f).scaleY(if (focused) 1.12f else 1f).setDuration(150).start()
        }
        setOnClickListener { open(tile) }
    }

    /**
     * Asks the launcher for a home-screen shortcut straight to one service. Projectivy adds it to its
     * "Shortcuts" row without asking (other launchers may ask first); the app keeps its one
     * tile, so this is how someone gets a tile per service they use.
     */
    private fun pin(tile: Tile) {
        val shortcuts = getSystemService(ShortcutManager::class.java)
        val label = packageManager.getActivityInfo(ComponentName(this, tile.activity), 0).loadLabel(packageManager)
        // A shortcut the app disabled can't be pinned again until it is re-enabled.
        shortcuts.enableShortcuts(listOf(tile.id))
        val pinned = shortcuts.isRequestPinShortcutSupported && shortcuts.requestPinShortcut(
            ShortcutInfo.Builder(this, tile.id)
                .setShortLabel(label)
                .setIcon(Icon.createWithResource(this, tile.picture))
                .setIntent(Intent(Intent.ACTION_MAIN).setClass(this, tile.activity))
                .build(),
            null,
        )
        Toast.makeText(
            this,
            if (pinned) "Added $label to the home screen" else "This home screen can't add shortcuts",
            Toast.LENGTH_LONG,
        ).show()
    }

    private fun open(tile: Tile) {
        prefs.edit().putString(LAST, tile.id).apply()
        startActivity(Intent(this, tile.activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        gamepad.translate(event)?.let { return dispatchKeyEvent(it) }
        // Holding select (or A) adds the focused service's shortcut. Taken from the key's long-press
        // event rather than a long-click listener so a held key is handled the same way however it
        // arrives; its release then reaches the card as cancelled, so it doesn't also open the service.
        if (event.keyCode in selectKeys) {
            if (event.action == KeyEvent.ACTION_DOWN && event.isLongPress) {
                held = true
                tiles.firstOrNull { cards[it.id]?.isFocused == true }?.let { pin(it) }
                return true
            }
            if (held) {
                if (event.action == KeyEvent.ACTION_UP) {
                    held = false
                    super.dispatchKeyEvent(KeyEvent.changeFlags(event, event.flags or KeyEvent.FLAG_CANCELED))
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        gamepad.onMotion(event) || super.dispatchGenericMotionEvent(event)

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) gamepad.release()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val LAST = "last"
        val selectKeys = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)
        // dp; the pictures are 16:9. Sized so four cards and their gaps fit a 960 dp wide TV screen.
        const val TILE_WIDTH = 192
        const val OUTLINE = 4 // dp
        val BACKGROUND = Color.rgb(0x10, 0x10, 0x16)
        val DIM_TEXT = Color.rgb(0xB0, 0xB0, 0xB8)
    }
}
