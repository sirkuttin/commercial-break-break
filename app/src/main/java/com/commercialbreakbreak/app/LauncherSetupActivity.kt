package com.commercialbreakbreak.app

import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.FrameLayout

/**
 * "Which services do you use?" for the Commercial Break launcher (contract 1, see
 * docs/development.md, For launchers): the action [ACTION_SETUP], which the launcher starts with
 * startActivityForResult and its package set.
 *
 * It shows the picker's own steps ([TvSetup], forLauncher): on a fresh install the welcome and the
 * checklist, once set up the checklist alone (as Choose services does), so the launcher can use it
 * to change the choice too. Never the home-screen step (the launcher has the services on its own
 * home screen) and never the picker. The choice is saved as usual ([ServiceChoice.setTvChosen],
 * which tells the launcher's observer), then it finishes with RESULT_OK and [EXTRA_SERVICES], the
 * chosen ids in the picker's order. Back before that: RESULT_CANCELED, nothing saved.
 *
 * Not singleTask and no task of its own: started for a result, it opens in the launcher's task, so
 * the result reaches the launcher and Back returns there. It reads nothing from the intent (a debug
 * build's `first_run` aside, as the picker's).
 */
class LauncherSetupActivity : Activity() {

    private lateinit var gamepad: Gamepad
    private lateinit var hints: ButtonHints
    private lateinit var setup: TvSetup
    private var replaying = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Until the choice is made, anything that closes this screen is a cancel.
        setResult(RESULT_CANCELED)
        // Opened before the picker ever was: the TV keeps its one tile.
        if (Device.isTv(this)) Device.hidePhoneIcons(this)
        gamepad = Gamepad(null) { replay(it) }
        val content = FrameLayout(this).apply { clipChildren = false }
        hints = ButtonHints(this) { dispatchKeyEvent(it) }.apply {
            controllerSettings = { startActivity(ControllerSettings.intent(this@LauncherSetupActivity)) }
            report = { ReportActivity.open(this@LauncherSetupActivity) }
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Look.BACKGROUND)
            addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(hints, ButtonHints.overlayParams())
        })
        val firstRun = ServiceChoice.tvFirstRun(this) || previewFirstRun()
        setup = TvSetup(this, content, hints, firstRun, forLauncher = true, cancelled = { finish() }) { chosen() }
        setup.start()
    }

    /**
     * Debug builds only, as the picker's: `--ez first_run true` shows the welcome on an install that
     * is already set up.
     */
    private fun previewFirstRun() =
        applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 && intent.getBooleanExtra("first_run", false)

    /** The choice is saved (TvSetup did it): hand the launcher the chosen ids and close. */
    private fun chosen() {
        val ids = ServiceChoice.tvChosen(this).map { it.id }.toTypedArray()
        setResult(RESULT_OK, Intent().putExtra(EXTRA_SERVICES, ids))
        finish()
    }

    // ---- Keys, as in the settings list's checklist (SettingsActivity) ----------------------------

    @Deprecated("Back is taken as a key (see dispatchKeyEvent); this is for a Back that comes otherwise.")
    override fun onBackPressed() = setup.back()

    /** Sends a key made from controller input through the usual handling, as the remote's. */
    private fun replay(event: KeyEvent): Boolean {
        replaying = true
        try {
            if (dispatchKeyEvent(event)) return true
            return Gamepad.moveFocus(this, event)
        } finally {
            replaying = false
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!::setup.isInitialized) return super.dispatchKeyEvent(event)
        if (!replaying && gamepad.duplicate(event)) return true
        if (!replaying && hints.onKey(event)) return true
        gamepad.translate(event)?.let { return replay(it) }
        // Back (or B): the previous step; from the first, cancel.
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) setup.back()
            return true
        }
        // Y or Menu opens Choose services in the picker; here that is already the screen.
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_Y || event.keyCode == KeyEvent.KEYCODE_MENU) return true
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (!::setup.isInitialized) return super.dispatchGenericMotionEvent(event)
        if (hints.onMotion(event)) return true
        return gamepad.onMotion(event) || super.dispatchGenericMotionEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus && ::setup.isInitialized) gamepad.release()
    }

    companion object {
        /** The documented action a launcher starts this screen with (contract 1). */
        const val ACTION_SETUP = "com.commercialbreakbreak.app.action.SETUP"
        /** In the RESULT_OK result: the chosen services' ids (a String array), in the picker's order. */
        const val EXTRA_SERVICES = "services"
    }
}
