package com.commercialbreakbreak.app

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

/**
 * Game controller support. The TV apps only know the remote's keys: web engines keep controller
 * buttons and D-pad/stick movement for the page's Gamepad API (which these TV apps don't use) or
 * ignore them. Translate them into the keys the TV remote sends; [send] then handles them like the
 * remote's.
 */
class Gamepad(private val menuKey: Int?, private val send: (KeyEvent) -> Unit) {

    /** The remote key a controller button stands for, or null to leave the event alone. */
    private fun remoteKey(button: Int): Int? = when (button) {
        KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_DPAD_CENTER
        KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BACK
        // X and Start (the Shield controller's play/pause button) both play/pause.
        KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_START -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        KeyEvent.KEYCODE_BUTTON_L1 -> KeyEvent.KEYCODE_MEDIA_REWIND
        KeyEvent.KEYCODE_BUTTON_R1 -> KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
        KeyEvent.KEYCODE_BUTTON_Y -> menuKey // the TV app's menu (none in the picker)
        else -> null
    }

    /** The remote's version of a controller button event, or null if it isn't one we translate. */
    fun translate(event: KeyEvent): KeyEvent? = remoteKey(event.keyCode)?.let {
        // Keeps timing, repeat count and flags, so holding B is a long-press Back like the remote's.
        KeyEvent(
            event.downTime, event.eventTime, event.action, it, event.repeatCount, event.metaState,
            KeyCharacterMap.VIRTUAL_KEYBOARD, 0, event.flags, InputDevice.SOURCE_KEYBOARD,
        )
    }

    private val handler = Handler(Looper.getMainLooper())
    private var held: Int? = null // D-pad key currently held down by the stick or the controller's D-pad
    private var sent = false // the press for [held] was sent (not left to the system's own key for it, see duplicate)
    private var downTime = 0L
    private var repeats = 0
    private var made: Int? = null // the last press made from the hat or stick, and when (uptime ms)
    private var madeAt = 0L
    private var systemKey: Int? = null // a D-pad key from a device, just pressed (see duplicate)
    private var systemKeyAt = 0L
    private var swallowing: Int? = null // the system's key for a push already made from the hat: its rest goes nowhere

    /** Turns controller D-pad and left-stick movement into D-pad key presses; true if handled. */
    fun onMotion(event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.actionMasked != MotionEvent.ACTION_MOVE) return false
        hold(direction(event), event.eventTime)
        return true
    }

    /**
     * Takes each D-pad key that comes from a device (not those made here); true if it duplicates a
     * push already made from the hat and is to be dropped. Some systems (the Shield's) also turn a
     * controller's D-pad into D-pad keys of their own: the two for one push are paired, so the focus
     * moves once whichever comes first.
     */
    fun duplicate(event: KeyEvent): Boolean {
        val key = event.keyCode
        if (key !in DPAD || event === own) return false
        if (key == swallowing) {
            if (event.action == KeyEvent.ACTION_UP) swallowing = null
            return true
        }
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return false
        if (made == key && abs(event.eventTime - madeAt) < PAIR_MS) {
            made = null
            swallowing = key
            return true
        }
        systemKey = key
        systemKeyAt = event.eventTime
        return false
    }

    /** Lets go of a held direction, e.g. when the app loses focus mid-press. */
    fun release() = hold(null, SystemClock.uptimeMillis())

    private fun direction(event: MotionEvent): Int? {
        // The controller's D-pad arrives as the hat axes (-1, 0 or 1); otherwise use the left stick.
        var x = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        var y = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        if (x == 0f && y == 0f) {
            x = event.getAxisValue(MotionEvent.AXIS_X)
            y = event.getAxisValue(MotionEvent.AXIS_Y)
        }
        // Outside the dead zone the axis pushed furthest wins, so a diagonal moves one way only.
        // A held direction lasts until the stick is nearly centred, so it can't flicker at the edge.
        val threshold = if (held == null) PRESS_THRESHOLD else RELEASE_THRESHOLD
        return when {
            abs(x) < threshold && abs(y) < threshold -> null
            abs(x) >= abs(y) -> if (x > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
            else -> if (y > 0) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP
        }
    }

    // Like holding a D-pad key: one press at once, then repeats after the system's key-repeat delay.
    // Not sent when the system's own key for this push came just before (see duplicate): its
    // repeats then do the holding.
    private fun hold(key: Int?, at: Long) {
        if (key == held) return
        handler.removeCallbacks(repeat)
        held?.let { if (sent) send(dpadEvent(KeyEvent.ACTION_UP, it, 0)) }
        held = key
        sent = false
        if (key == null) return
        if (systemKey == key && abs(at - systemKeyAt) < PAIR_MS) {
            systemKey = null
            return
        }
        sent = true
        made = key
        madeAt = at
        downTime = SystemClock.uptimeMillis()
        repeats = 0
        send(dpadEvent(KeyEvent.ACTION_DOWN, key, 0))
        handler.postDelayed(repeat, ViewConfiguration.getKeyRepeatTimeout().toLong())
    }

    private val repeat = object : Runnable {
        override fun run() {
            val key = held?.takeIf { sent } ?: return
            send(dpadEvent(KeyEvent.ACTION_DOWN, key, ++repeats))
            handler.postDelayed(this, ViewConfiguration.getKeyRepeatDelay().toLong())
        }
    }

    private fun dpadEvent(action: Int, key: Int, repeat: Int) = KeyEvent(
        downTime, SystemClock.uptimeMillis(), action, key, repeat, 0,
        KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_DPAD,
    ).also { own = it }

    /** The last key made here, which [duplicate] leaves alone as it comes through the activity. */
    private var own: KeyEvent? = null

    companion object {
        private const val PRESS_THRESHOLD = 0.5f
        private const val RELEASE_THRESHOLD = 0.3f
        /** A hat push and the system's own key for it come within this of each other (ms). */
        private const val PAIR_MS = 150L
        private val DPAD = setOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)

        /**
         * Moves the focus for a D-pad arrow made here, in a screen of ordinary views (the picker, the
         * update screen); true if [event] is one. Such a key is handed to the activity directly, not
         * through the window's input queue, and Android moves the focus between views only in that
         * queue, after the activity has left a key unhandled: without this the controller's D-pad and
         * stick did nothing there. With nothing focused (or in touch mode), the screen's first
         * focusable view takes the focus.
         */
        fun moveFocus(activity: Activity, event: KeyEvent): Boolean {
            val direction = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT
                KeyEvent.KEYCODE_DPAD_RIGHT -> View.FOCUS_RIGHT
                KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP
                KeyEvent.KEYCODE_DPAD_DOWN -> View.FOCUS_DOWN
                else -> return false
            }
            if (event.action != KeyEvent.ACTION_DOWN) return true
            val root = activity.window.decorView
            val focused = root.findFocus()
            if (root.isInTouchMode) {
                // Leaves touch mode, where views like the picker's tiles can't take the focus.
                (focused ?: firstFocusable(root))?.requestFocusFromTouch()
                return true
            }
            if (focused == null) {
                root.restoreDefaultFocus()
                return true
            }
            val next = focused.focusSearch(direction)
            if (next != null && next !== focused) next.requestFocus(direction)
            return true
        }

        private fun firstFocusable(root: View): View? =
            ArrayList<View>().also { root.addFocusables(it, View.FOCUS_FORWARD, View.FOCUSABLES_ALL) }.firstOrNull()
    }
}
