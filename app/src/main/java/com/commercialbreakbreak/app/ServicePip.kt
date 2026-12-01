package com.commercialbreakbreak.app


/**
 * Picture-in-picture for a TV service's page (YouTube, Tubi, Pluto TV, Paramount+, Prime Video in the WebView), as
 * the app's own player has it ([NativePlayerActivity]): Home (or another app opened over it) while a
 * video plays shrinks the service's screen into a small window in a corner, where it plays on with
 * its sound and shows the video alone (picture-only.js). Expanding the window, or opening the service
 * again (its tile, the launcher's Now playing card), brings it back full screen as it was; closing
 * the window stops the video and ends its media session.
 *
 * The rules (unit-tested in ServicePipTest) are here; [ServiceActivity] carries them out.
 *
 * One CB² video at a time: a service's screen in the small window closes when another service's
 * screen comes to the front, another service's page starts playing, or the app's own player starts a
 * title ([meet]); the app's own player closes for a service's page in the same way
 * ([NativePlayer.meeting]).
 */
object ServicePip {

    private const val TAG = "CB2pip"

    /**
     * The setting "Picture-in-picture when you press Home" (TVs, each TV service, on by default; see
     * [Mods]). Also read by the app's own player for the service's titles.
     */
    const val MOD = "tv.pictureInPicture"

    /** The TV services with a page that plays video: those the setting is shown for. */
    val SERVICES = setOf("tubi", "youtube", "pluto", "paramount", "primevideo")

    /** Android refuses a window shape wider than 2.39:1 or taller than 1:2.39. */
    private const val MAX_RATIO = 2.39

    /**
     * Whether leaving the service's screen (Home, another app) takes it into picture-in-picture: on a
     * [tv] that [supported] it, with the setting [settingOn], while the page's media session says a
     * [report]ed video plays (or is starting), the app's own player doesn't have the service's title
     * ([playerHasIt]: its own window is the one), and the screen isn't closing ([finishing]). A
     * paused video, sound alone, or nothing playing leaves without a window, and the session ends.
     */
    fun shouldEnter(
        tv: Boolean,
        supported: Boolean,
        settingOn: Boolean,
        report: NowPlaying.Report?,
        playerHasIt: Boolean,
        finishing: Boolean,
    ): Boolean = whyNot(tv, supported, settingOn, report, playerHasIt, finishing) == null

    /**
     * Why leaving now would not take the screen into picture-in-picture, for the log line every Home
     * gets (see [ServiceActivity.onUserLeaveHint]); null when it would ([shouldEnter]).
     */
    fun whyNot(
        tv: Boolean,
        supported: Boolean,
        settingOn: Boolean,
        report: NowPlaying.Report?,
        playerHasIt: Boolean,
        finishing: Boolean,
    ): String? = when {
        !tv -> "not a TV"
        !supported -> "this device has no picture-in-picture"
        !settingOn -> "turned off in Settings"
        playerHasIt -> "the app's player has the title"
        finishing -> "closing"
        report == null || !report.video -> "no video"
        report.state != NowPlaying.Report.PLAYING && report.state != NowPlaying.Report.BUFFERING -> "the video is ${report.state}"
        else -> null
    }

    /**
     * The small window's shape for a video of [width] x [height] px: its own, within what Android
     * allows (2.39:1 to 1:2.39); 16:9 while the size isn't known. As (width, height).
     */
    fun ratio(width: Int, height: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 16 to 9
        val ratio = width.toDouble() / height
        return when {
            ratio > MAX_RATIO -> 239 to 100
            ratio < 1 / MAX_RATIO -> 100 to 239
            else -> width to height
        }
    }

    /**
     * How long the small window stays with nothing playing in it (the video ended and nothing
     * followed, the page's player closed) before it closes, as the app's player's does when its title
     * ends. Long enough for a service's next episode or autoplay to start.
     */
    const val NOTHING_PLAYS_MS = 15_000L

    /** What a service's screen, playback or the app's player does to the small window (see [meeting]). */
    enum class Meeting {
        NOTHING,
        /** The small window closes, its video and media session with it. */
        CLOSE,
    }

    /**
     * The rule for one CB² video at a time: the small window has [windowService]'s page (null: there
     * is none); [other] is the service whose screen came to the front or whose page started playing,
     * or null for the app's own player starting a title. Another service's screen or page, or the
     * app's player, closes it; its own service's screen coming to the front is the window coming
     * back full screen, and its own page playing is the window itself.
     */
    fun meeting(windowService: String?, other: String?): Meeting = when {
        windowService == null -> Meeting.NOTHING
        other == windowService -> Meeting.NOTHING
        else -> Meeting.CLOSE
    }

    /** The service screen in the small window now, and what closes it (set by it while it is small). */
    private var window: Pair<String, () -> Unit>? = null

    /** [service]'s screen went into the small window; [close] closes it. */
    fun opened(service: String, close: () -> Unit) {
        window = service to close
    }

    /** The small window with [close] is gone (back full screen, or closed): taken back only by its own screen. */
    fun closed(close: () -> Unit) {
        if (window?.second === close) window = null
    }

    /** A service's screen came to the front ([service] is its id). */
    fun pageShown(service: String) = meet(service, "came to the front")

    /** A service's page started playing something. */
    fun playbackStarted(service: String) = meet(service, "plays something")

    /** The app's own player is starting a title of [service]'s, or came to the front with one. */
    fun playerShown(service: String) = meet(null, "the app's player shows a $service title")

    private fun meet(other: String?, what: String) {
        val (windowService, close) = window ?: return
        if (meeting(windowService, other) != Meeting.CLOSE) return
        Cb2Log.i(TAG, "closing $windowService's small window: ${other ?: ""} $what".replace("  ", " "))
        window = null
        close()
    }
}
