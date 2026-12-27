package com.commercialbreakbreak.launcher

import android.app.Activity
import android.os.Bundle
import android.widget.Toast

/**
 * Debug builds only, for the Home button trial (docs/research/home-button-trial.md):
 *
 * `adb shell am start -n com.commercialbreakbreak.launcher/.HomeButtonDebugActivity`
 *
 * opens the setup panel; `--es key off|on` and `--es window off|on` switch one of the service's
 * two methods instead.
 */
class HomeButtonDebugActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val key = intent.getStringExtra("key")?.let { it == "on" }
        val window = intent.getStringExtra("window")?.let { it == "on" }
        if (key == null && window == null) {
            if (savedInstanceState == null) HomeButton.setup(this) { finish() }
            return
        }
        HomeButton.debugMethods(this, key, window)
        fun word(on: Boolean) = if (on) "on" else "off"
        Toast.makeText(this, "Key filter ${word(HomeButton.keyMethodOn(this))}, window watching " +
            word(HomeButton.windowMethodOn(this)), Toast.LENGTH_LONG).show()
        finish()
    }
}
