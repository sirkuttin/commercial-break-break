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
    /**
     * Page scripts and style sheets (in assets/page) added to the service's pages as they start: the
     * ones it needs to work at all. Those of its mods (see [Mods]) are added while each mod is on.
     */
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
    /**
     * During a video with chapters, a controller's Y or holding OK opens the TV app's chapter list
     * (see youtube-tv-chapters.js, the youtube.tvChapters mod, while it is on).
     */
    val chapters: Boolean = false,
    /** What phones and tablets get instead of the TV app: the service's mobile website. */
    val phone: Phone? = null,
    /** True for the phone version of a service (see [forPhone]): its own ad rules apply. */
    val onPhone: Boolean = false,
    /**
     * False for services with no TV app (see [phoneOnly]): only phones and tablets get them, and they
     * have no tile in the TV picker.
     */
    val tv: Boolean = true,
    /**
     * TV: the service has no TV web app, so its desktop website is shown (desktop Chrome's user agent,
     * see [PhoneScreen.asChrome]), moved around with the D-pad by a page script.
     */
    val desktopSite: Boolean = false,
    /**
     * TV, with [desktopSite]: the site is told it is Chrome on Windows rather than on Linux (user
     * agent and client hints), for sites that give Linux browsers lower video quality.
     */
    val desktopWindows: Boolean = false,
    /** TV: further origins whose pages get [pageAssets] (the service's sign-in pages on another domain). */
    val otherOrigins: List<String> = emptyList(),
    /**
     * TV: false keeps the service as it was before 0.9.4's two rules for every TV service: the screen
     * stays on for the whole visit rather than only while a video plays, and an "error cache missed"
     * page is left alone rather than replaced by the service's home. (Not about keys: no service has
     * rules of its own for the remote's, see [MediaKeys].)
     */
    val sharedTvRules: Boolean = true,
) {
    /** The scheme and host of [url]: the pages [pageAssets] apply to. */
    val origin: String get() = url.substringBefore("://") + "://" + url.substringAfter("://").substringBefore("/")

    /**
     * A service's mobile website, for touch screens: TV web apps only respond to a remote's keys.
     * Mobile sites fetch their ads differently, so they have their own page scripts and request rules
     * (see [Requests]).
     */
    data class Phone(
        val url: String,
        /** Further hosts whose pages get [pageAssets] (the site may move between www. and m., say). */
        val otherOrigins: List<String> = emptyList(),
        val pageAssets: List<String> = emptyList(),
        val autoplay: Boolean = false,
        /**
         * Asks for the site as a computer would (a desktop Chrome user agent), for services whose
         * mobile site won't play video in the browser and sends phones to their app instead. Their
         * desktop sites are responsive, so they still fit a phone's screen and work by touch.
         */
        val desktopSite: Boolean = false,
        /**
         * The service's own domains. The websites run service workers, whose requests WebView reports
         * apart from the page's, without saying which page they're for: those to these domains get
         * this service's rules (see [Requests.watchServiceWorkers]).
         */
        val domains: List<String> = emptyList(),
        /**
         * The service's link shorteners (X's t.co): their links load in the app, and where they
         * redirect to decides whether it stays there (the service's own page) or opens in the
         * browser (another site; see [Links.decide]).
         */
        val redirectors: List<String> = emptyList(),
        /**
         * Keeps a playing video going (as sound) when the app goes to the background or the screen
         * turns off, with a media notification to control it (see [BackgroundPlay]).
         */
        val backgroundPlay: Boolean = false,
    )

    /** The phone version of a service with background play (see [Phone.backgroundPlay]). */
    val backgroundPlay: Boolean get() = onPhone && phone?.backgroundPlay == true

    /** The service as phones and tablets show it: its mobile website, touch only (no keys translated). */
    fun forPhone(): Service {
        val phone = phone ?: return this
        return copy(
            url = phone.url, userAgent = null, autoplay = phone.autoplay, menuKey = null, keyMap = emptyMap(),
            pageAssets = phone.pageAssets, layoutWidth = null, videoDecoders = false, chapters = false, onPhone = true,
        )
    }

    companion object {
        /**
         * A service that only has a website (the music services): [url] is the website too, and
         * there are no TV keys to translate.
         */
        private fun phoneOnly(id: String, phone: Phone) =
            Service(id = id, url = phone.url, backKey = KeyEvent.KEYCODE_BACK, phone = phone, tv = false)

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
                // One Back leaves its player (tubi-tv.js); Back at the top leaves to the picker rather than
                // asking to exit (exit-dialog.js). Its welcome screen skip (tubi.js) is a mod (tubi.guestSkip).
                pageAssets = listOf("tubi-tv.js", "exit-dialog.js"),
                // Tubi's mobile site only offers "Play in the App"; its desktop site plays in the page,
                // and tubi-phone.css narrows its margins to fit a phone.
                phone = Phone(url = "https://tubitv.com/", pageAssets = listOf("widevine-web.js", "tubi-phone.css"), desktopSite = true, domains = listOf("tubitv.com", "tubi.io", "tubi.video")),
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
                // As on TVs. The page keeps one player from the moment it loads, and WebView locks a player
                // made without this until a key is pressed while it starts: a video opened from the
                // launcher's Continue watching in a page already open stayed black (onn, 2026-12-27).
                autoplay = true,
                // Opens search with the sidebar menu (youtube-keys.js gives it the keyCode YouTube expects).
                menuKey = KeyEvent.KEYCODE_SEARCH,
                // Ad removal, SponsorBlock and the chapters shortcut are mods (see Mods).
                pageAssets = listOf("youtube-media.js", "youtube-keys.js", "viewport.js"),
                // Keeps its own key, screen and error-page handling rather than the other services' shared rules.
                sharedTvRules = false,
                // youtube-media.js answers the TV app's Cobalt-style video capability queries from these.
                videoDecoders = true,
                // Its chapter list is otherwise eleven presses away, through the video's description.
                chapters = true,
                // The mobile site asks about video support the way browsers do, which WebView answers
                // itself, so youtube-media.js and the decoder list stay TV-only.
                phone = Phone(
                    url = "https://m.youtube.com/",
                    otherOrigins = listOf("https://www.youtube.com"),
                    pageAssets = listOf("widevine-web.js"),
                    domains = listOf("youtube.com"),
                    redirectors = listOf("youtu.be"),
                    // The website keeps background play for YouTube Premium.
                    backgroundPlay = true,
                ),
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
                // Back at the top leaves to the picker rather than asking "exit Pluto TV?" (exit-dialog.js).
                pageAssets = listOf("exit-dialog.js"),
                // Pluto's mobile site covers the page with a "Download App" screen and its strings
                // speak of a free preview ending in a download wall; the desktop site has neither.
                phone = Phone(url = "https://pluto.tv/", pageAssets = listOf("widevine-web.js", "pluto-phone.js"), desktopSite = true, domains = listOf("pluto.tv", "plutotv.net"), backgroundPlay = true),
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
                // Makes playback use Widevine (the TV builds only set up PlayReady). Removing the ads from
                // on-demand titles is a mod (paramount.ads, paramount-ads.js). On Pluto's platform, Back
                // at the top leaves to the picker rather than asking to exit (exit-dialog.js).
                pageAssets = listOf("paramount.js", "exit-dialog.js"),
                // The website's live channels play (no DRM); its movies and episodes don't, as
                // Paramount+'s license server refuses the website's licenses to Android (see
                // widevine-web.js). Its mobile site sends phones to Google Play instead of playing.
                // /home/: the front page shows its sign-in offer even to signed-in visitors; /home/ sends signed-out ones there.
                phone = Phone(url = "https://www.paramountplus.com/home/", pageAssets = listOf("widevine-web.js"), desktopSite = true, domains = listOf("paramountplus.com")),
            ),
            // Prime Video has no TV web app that serves a browser: its living-room HTML5 app
            // (atv-ext.amazon.com/blast-app-hosting/html5/) is only handed out to registered device
            // types and refuses other requests (HTTP 400, errorCode 22). TVs get the desktop website
            // as desktop Chrome, with primevideo-tv.js for D-pad focus and Back. Signing in goes
            // through www.amazon.com/ap/signin and back by na.primevideo.com, so those get it too.
            Service(
                id = "primevideo",
                url = "https://www.primevideo.com/",
                desktopSite = true,
                // As Chrome on Linux it gets SD (576p) only; as Chrome on Windows, HD up to 1080p
                // (its playback answer's resolution HD_1080P; its licences are granted all the same).
                desktopWindows = true,
                otherOrigins = listOf("https://www.amazon.com", "https://na.primevideo.com"),
                // primevideo-tv.js takes Escape as Back: it closes the player or a dialog, else goes back a page.
                backKey = KeyEvent.KEYCODE_ESCAPE,
                // Laid out as a 1280-wide window, scaled to the screen: the desktop site's text is small.
                layoutWidth = 1280,
                pageAssets = listOf("widevine-web.js", "primevideo-tv.js"),
                // The mobile site sends phones to the app; the desktop site plays in the page.
                phone = Phone(
                    url = "https://www.primevideo.com/",
                    otherOrigins = listOf("https://www.amazon.com", "https://na.primevideo.com"),
                    pageAssets = listOf("widevine-web.js"),
                    desktopSite = true,
                    domains = listOf("primevideo.com", "amazon.com", "a2z.com", "amazonvideo.com", "media-amazon.com"),
                ),
            ),

            // Music, phones and tablets only, all with background play: the music goes on with the app
            // in the background or the screen off.

            // SoundCloud's mobile site plays without an account. Its audio ads are asked for at
            // api-mobi.soundcloud.com/audio-ads and counted at promoted.soundcloud.com (see Requests).
            phoneOnly(
                "soundcloud",
                Phone(
                    url = "https://m.soundcloud.com/",
                    otherOrigins = listOf("https://soundcloud.com"),
                    domains = listOf("soundcloud.com", "sndcdn.com"),
                    backgroundPlay = true,
                ),
            ),
            // Spotify's web player (open.spotify.com) plays whole songs with an account, free or Premium
            // (30-second previews without); its songs are Widevine-encrypted. Ads are decided at
            // spclient.../ad-logic/ (see Requests).
            phoneOnly(
                "spotify",
                Phone(
                    url = "https://open.spotify.com/",
                    pageAssets = listOf("widevine-web.js"),
                    domains = listOf("spotify.com", "scdn.co", "spotifycdn.com"),
                    redirectors = listOf("spotify.link"),
                    backgroundPlay = true,
                ),
            ),
            // YouTube Music plays without an account. Its ads come in the player data like YouTube's,
            // so youtube-ads.js removes them the same way (the ytmusic.ads mod).
            phoneOnly(
                "ytmusic",
                Phone(
                    url = "https://music.youtube.com/",
                    domains = listOf("music.youtube.com"),
                    // The website keeps background play for Premium, like YouTube's.
                    backgroundPlay = true,
                ),
            ),
        ).associateBy { it.id }

        fun byId(id: String?): Service? = all[id] ?: socialServices[id]
    }
}
