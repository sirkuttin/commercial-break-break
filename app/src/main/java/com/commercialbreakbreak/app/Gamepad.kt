package com.commercialbreakbreak.app

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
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
    private var downTime = 0L
    private var repeats = 0

    /** Turns controller D-pad and left-stick movement into D-pad key presses; true if handled. */
    fun onMotion(event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.actionMasked != MotionEvent.ACTION_MOVE) return false
        hold(direction(event))
        return true
    }

    /** Lets go of a held direction, e.g. when the app loses focus mid-press. */
    fun release() = hold(null)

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
    private fun hold(key: Int?) {
        if (key == held) return
        handler.removeCallbacks(repeat)
        held?.let { send(dpadEvent(KeyEvent.ACTION_UP, it, 0)) }
        held = key
        if (key == null) return
        downTime = SystemClock.uptimeMillis()
        repeats = 0
        send(dpadEvent(KeyEvent.ACTION_DOWN, key, 0))
        handler.postDelayed(repeat, ViewConfiguration.getKeyRepeatTimeout().toLong())
    }

    private val repeat = object : Runnable {
        override fun run() {
            val key = held ?: return
            send(dpadEvent(KeyEvent.ACTION_DOWN, key, ++repeats))
            handler.postDelayed(this, ViewConfiguration.getKeyRepeatDelay().toLong())
        }
    }

    private fun dpadEvent(action: Int, key: Int, repeat: Int) = KeyEvent(
        downTime, SystemClock.uptimeMillis(), action, key, repeat, 0,
        KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_DPAD,
    )

    private companion object {
        const val PRESS_THRESHOLD = 0.5f
        const val RELEASE_THRESHOLD = 0.3f
    }
}
