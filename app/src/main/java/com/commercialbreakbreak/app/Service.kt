package com.commercialbreakbreak.app

import android.view.KeyEvent

/** A streaming service shown as its own home-screen tile. */
data class Service(
    val id: String,
    /** The service's TV web app (its smart-TV interface, already built for a D-pad). */
    val url: String,
    /** Sent instead of WebView's default when the site only serves its TV interface to TVs. */
    val userAgent: String? = null,
    /** Android key the remote's Back button is translated to, i.e. the key the TV app treats as Back. */
    val backKey: Int,
    /** Lets pages start video without a key press, for TV apps that play as soon as a screen opens. */
    val autoplay: Boolean = false,
    /** Android key a game controller's Y button is translated to, to open the TV app's menu. */
    val menuKey: Int? = null,
    /** Remote keys sent to the page as other keys, for TV apps that expect different ones. */
    val keyMap: Map<Int, Int> = emptyMap(),
    /** Page scripts and style sheets (in assets/page) added to the service's pages as they start. */
    val pageAssets: List<String> = emptyList(),
    /**
     * Width in CSS pixels to lay the pages out at, scaled to fit the screen, for TV apps designed for
     * one screen size; null lays them out at the screen's own width (960 on a 1080p TV).
     */
    val layoutWidth: Int? = null,
    /**
     * Gives the page scripts `videoDecoders`: what the device's hardware decoders and display really
     * play (see [VideoDecoders]), for answering a TV app's capability queries truthfully.
     */
    val videoDecoders: Boolean = false,
) {
    /** The scheme and host of [url]: the pages [pageAssets] apply to. */
    val origin: String get() = url.substringBefore("://") + "://" + url.substringAfter("://").substringBefore("/")

    companion object {
        private val all = listOf(
            // Tubi's Fire TV build plays video in the page; its Android TV build hands playback
            // to the official app's native player and shows a black screen without it.
            // Its key map treats Escape (DOM keyCode 27) as Back. WebView already sends the media
            // keys with the keyCodes the Fire TV build expects (179, 228, 227).
            Service(
                id = "tubi",
                url = "https://ott-firetv-hyb.tubitv.com/",
                backKey = KeyEvent.KEYCODE_ESCAPE,
                // No menu key: Back steps out (player, then row, then the top chips) to the side menu.
                // Sent straight as Escape, so holding Y never leaves the app the way holding Back does.
                menuKey = KeyEvent.KEYCODE_ESCAPE,
                pageAssets = listOf("tubi.js"),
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
                // Opens search with the sidebar menu (youtube-keys.js gives it the keyCode YouTube expects).
                menuKey = KeyEvent.KEYCODE_SEARCH,
                pageAssets = listOf("youtube-media.js", "youtube-ads.js", "youtube-keys.js", "youtube.js", "viewport.js"),
                // youtube-media.js answers the TV app's Cobalt-style video capability queries from these.
                videoDecoders = true,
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
                // On a device it doesn't recognize, the app plays/pauses, fast-forwards and rewinds on
                // the keyboard keys D, F and S rather than the media keys.
                keyMap = mapOf(
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE to KeyEvent.KEYCODE_D,
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD to KeyEvent.KEYCODE_F,
                    KeyEvent.KEYCODE_MEDIA_REWIND to KeyEvent.KEYCODE_S,
                ),
                // Sized for a 1280x720 window like Paramount+ (below): at 960x540 the guide, side menu,
                // rows and title pages ran off the bottom and right of the screen.
                layoutWidth = 1280,
            ),
            // Paramount+ runs on the same TV platform as Pluto (same code, version 7.8). Its builds
            // are on www.paramountplus.com under /smart-console-apps/<platform>/; the platform is
            // detected in the page (window.PalmSystem for webOS), and in WebView it runs as an
            // unknown device with the same keys as Pluto: Escape is Back, D, F and S play/pause,
            // fast-forward and rewind.
            Service(
                id = "paramount",
                url = "https://www.paramountplus.com/smart-console-apps/lg-webos/",
                userAgent = "Mozilla/5.0 (Linux; Android 9; AFTKA) AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "Chrome/108.0.5359.160 Safari/537.36",
                backKey = KeyEvent.KEYCODE_ESCAPE,
                // No menu key; one Back step from a row opens the side menu (search, Live TV, ...).
                menuKey = KeyEvent.KEYCODE_ESCAPE,
                keyMap = mapOf(
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE to KeyEvent.KEYCODE_D,
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD to KeyEvent.KEYCODE_F,
                    KeyEvent.KEYCODE_MEDIA_REWIND to KeyEvent.KEYCODE_S,
                ),
                // Its style sheet is sized for a 1280x720 window (the root font size is fixed from
                // 700 to 1599 px wide); at 960x540 every screen ran a quarter past the bottom.
                layoutWidth = 1280,
                // Makes playback use Widevine (the TV builds only set up PlayReady) and removes the
                // ads from on-demand titles.
                pageAssets = listOf("paramount.js"),
            ),
        ).associateBy { it.id }

        fun byId(id: String?): Service = all[id] ?: error("Unknown service: $id")
    }
}
