package com.commercialbreakbreak.app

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
    /** Lets pages start video without a key press, for TV apps that play as soon as a screen opens. */
    val autoplay: Boolean = false,
    /** Android key a game controller's Y button is translated to, to open the TV app's menu. */
    val menuKey: Int? = null,
) {
    companion object {
        private val all = listOf(
            // Tubi's Fire TV build plays video in the page; its Android TV build hands playback
            // to the official app's native player and shows a black screen without it.
            // Its key map treats Escape (DOM keyCode 27) as Back.
            Service(
                id = "tubi",
                url = "https://ott-firetv-hyb.tubitv.com/",
                backKey = KeyEvent.KEYCODE_ESCAPE,
                // No menu key: Back steps out (player, then row, then the top chips) to the side menu.
                // Sent straight as Escape, so holding Y never leaves the app the way holding Back does.
                menuKey = KeyEvent.KEYCODE_ESCAPE,
            ),
            // youtube.com/tv serves YouTube's TV interface only to browsers that identify as a TV
            // (otherwise it redirects to the desktop site); this is a YouTube-on-TV (Cobalt) user agent.
            // Tested alternatives fail: webOS, PS4 and Xbox agents get "Sign in to confirm you're not
            // a bot" before every video, and a Chromecast agent gets the bare Cast player with no menus.
            Service(
                id = "youtube",
                url = "https://www.youtube.com/tv",
                userAgent = "Mozilla/5.0 (Linux; Android 11) Cobalt/25.lts.30.1034943-gold (unlike Gecko) " +
                    "v8/8.8.278.17-jit gles Starboard/15, NVIDIA_SHIELD_Android_TV_2017/11 (NVIDIA, SHIELD Android TV, Wired)",
                backKey = KeyEvent.KEYCODE_ESCAPE,
                // Opens search with the sidebar menu (tv-keys.js turns it into YouTube's search key;
                // GeckoView drops Android's own search key).
                menuKey = KeyEvent.KEYCODE_MEDIA_TOP_MENU,
            ),
            // Pluto's current TV app (the LG webOS build) is served to a Fire TV user agent; desktop
            // agents get an outdated build that asks to update. With a webOS agent the page's video
            // player waits forever for webOS system services. The app treats Escape as Back, and it
            // starts the live channel on launch and on every channel change, so it needs autoplay.
            Service(
                id = "pluto",
                url = "https://app-lgwebos.pluto.tv/",
                userAgent = "Mozilla/5.0 (Linux; Android 9; AFTKA) AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "Chrome/108.0.5359.160 Safari/537.36",
                backKey = KeyEvent.KEYCODE_ESCAPE,
                autoplay = true,
                // No menu key either (any key just shows the channel overlay); Back steps out to the menu.
                menuKey = KeyEvent.KEYCODE_ESCAPE,
            ),
        ).associateBy { it.id }

        fun byId(id: String?): Service = all[id] ?: error("Unknown service: $id")
    }
}
