package com.commercialbreaksquared.app

import android.view.KeyEvent

/** A streaming service shown as its own home-screen tile. */
data class Service(
    val id: String,
    /** The service's TV web app (its smart-TV interface, already built for a D-pad). */
    val url: String,
    /** Sent instead of GeckoView's default when the site only serves its TV interface to TVs. */
    val userAgent: String? = null,
    /** Android key the remote's Back button is translated to, i.e. the key the TV app treats as Back. */
    val backKey: Int,
) {
    companion object {
        private val all = listOf(
            // Tubi's Fire TV build plays video in the page; its Android TV build hands playback
            // to the official app's native player and shows a black screen without it.
            // Its key map treats Escape (DOM keyCode 27) as Back.
            Service(id = "tubi", url = "https://ott-firetv-hyb.tubitv.com/", backKey = KeyEvent.KEYCODE_ESCAPE),
        ).associateBy { it.id }

        fun byId(id: String?): Service = all[id] ?: error("Unknown service: $id")
    }
}
