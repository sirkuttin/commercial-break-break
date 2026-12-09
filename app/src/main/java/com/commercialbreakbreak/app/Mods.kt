package com.commercialbreakbreak.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Mods: the app's changes to a service that the user can turn on and off (on its Settings screen,
 * [ModsActivity]), such as ad removal, SponsorBlock or background play. Everything else the app does
 * to make a service work at all (Widevine set-up, layout, keys, video quality) is the service's core
 * and not a mod. ("Mods" is the code's name; users see "Settings".)
 *
 * Adding a mod: give it an entry in [all] with a permanent id ("<service>.<name>", or "app.<name>"
 * for one that isn't a service's), the services and form factors it applies to, and how it works:
 * - page scripts or style sheets (in assets/page) added only while it is on: [Mod.tvAssets],
 *   [Mod.phoneAssets];
 * - or a flag that a shared page script reads from `cb2Mods` (every page script gets it:
 *   `cb2Mods["youtube.sponsorblock"]` is `{ sponsor: "skip", ... }` while that mod is on and missing
 *   while it is off), or that app code reads from [State.on] and [State.choice].
 * A page script tells the app it acted with `cb2Acted("<mod id>")`, which feeds the health signal
 * (see [Mod.healthDays]). Nothing is stored until the user changes a mod: untouched mods follow
 * their current default, so a new default reaches everyone who never touched it.
 */
object Mods {

    enum class Group(val title: String) {
        ADS("Ads"), SKIPS("Skips"), FEED("Feed"), PLAYBACK("Playback"), PRIVACY("Privacy"), LOOK("Look"), NATIVE("Tools"),
        /** The app-wide controller settings (see [ControllerSettings]), on a screen of their own. */
        CONTROLLER("Controller"),
    }

    /** What changing a mod takes in a service that is open. */
    enum class Apply {
        /** Nothing: the app reads it as it goes (the sleep timer). */
        NOW,
        /** The page reloads at the same address, with the new page scripts and flags. */
        RELOAD,
        /** The service's screen is rebuilt (the mod decides how the WebView is set up). */
        RESTART,
    }

    /**
     * One of a mod's options: [values] are (stored value, label), the first being the default unless
     * [default] says. An option of two values, one of them "off", is a switch on the Settings screen
     * (see [isSwitch]).
     */
    class Choice(
        val key: String,
        val title: String,
        val values: List<Pair<String, String>>,
        val default: String = values.first().first,
        /** Another default on some services (SponsorBlock's off-topic music: skipped on YouTube Music). */
        val serviceDefaults: Map<String, String> = emptyMap(),
        /** The services that show it; null for every service the mod has. */
        val services: Set<String>? = null,
        /** One line under a switch option's name on the Settings screen. */
        val summary: String? = null,
        /** Values stored by older versions, and what they stand for now ("ask" became "skip"). */
        val migrate: Map<String, String> = emptyMap(),
    ) {
        fun defaultFor(service: String) = serviceDefaults[service] ?: default
        fun label(value: String) = values.firstOrNull { it.first == value }?.second ?: value
        fun shownOn(service: String) = services == null || service in services

        /** True for an on/off option: two values, one of them "off". */
        val isSwitch get() = values.size == 2 && values.any { it.first == OFF }

        /** A switch option's "on" value. */
        val onValue get() = values.first { it.first != OFF }.first

        /** What a stored value means now: itself, its migrated value, or null for one not known. */
        fun read(stored: String?): String? {
            val value = stored?.let { migrate[it] ?: it } ?: return null
            return value.takeIf { v -> values.any { it.first == v } }
        }
    }

    class Mod(
        val id: String,
        /**
         * Service ids; null for every service (an app feature). App-wide settings with a screen of
         * their own name that screen instead ([ControllerSettings.SCREEN]), which gets no service's.
         */
        val services: Set<String>?,
        val tv: Boolean = true,
        val phone: Boolean = true,
        val group: Group,
        val title: String,
        /** One line: what you will notice. */
        val summary: String,
        val defaultTv: Boolean = true,
        val defaultPhone: Boolean = true,
        val choices: List<Choice> = emptyList(),
        /**
         * The title of a page of its own for [choices] ("Choose what to skip"), and its help line;
         * null for switch options, shown under the mod while it is on.
         */
        val choicesPage: String? = null,
        val choicesHelp: String? = null,
        val tvAssets: List<String> = emptyList(),
        val phoneAssets: List<String> = emptyList(),
        val apply: Apply = Apply.RELOAD,
        /**
         * What turning it on may cost: [riskLine] is shown in the mod's row in a warning colour, and
         * turning it on asks first ([riskTitle], [risk], "Keep it off" / "Turn on").
         */
        val riskLine: String? = null,
        val riskTitle: String? = null,
        val risk: String? = null,
        /**
         * Whose work or data it uses (code under a permissive licence, or a public API), as a short
         * sentence: the screen joins a service's into one line at the end of its list.
         */
        val credit: String? = null,
        /**
         * Mods that act on nearly every visit (ad removal) say they may not be working when they have
         * been on for this many days without acting once; null for those that act rarely.
         */
        val healthDays: Int? = null,
    ) {
        fun appliesTo(service: String, tv: Boolean) =
            (if (services == null) service !in SCREENS else service in services) && (if (tv) this.tv else phone)

        fun default(tv: Boolean) = if (tv) defaultTv else defaultPhone

        /** Its options as the given service shows them. */
        fun choicesFor(service: String) = choices.filter { it.shownOn(service) }
    }

    const val OFF = "off"

    /** Settings screens that aren't a service's: the sleep timer and other app features skip them. */
    val SCREENS = setOf(ControllerSettings.SCREEN)

    /** The skip-intro mods' option: on to also go to the next episode as the credits start. */
    private val NEXT_EPISODE = Choice(
        "next", "Also go to the next episode", listOf("off" to "Off", "on" to "On"),
        summary = "When the credits start.",
    )

    private const val NO_AD_BREAKS = "No ad breaks in movies and shows. Live channels keep theirs."
    private const val STILL_WATCHING = "No \"Are you still watching?\" pauses."
    private const val ADS_CREDIT = "Ad removal is based on youtube-webos and TizenTube."

    /** Every mod, in the order the Settings screen lists them within a group. */
    val all: List<Mod> = listOf(
        // Ads.
        Mod(
            id = "youtube.ads", services = setOf("youtube"), group = Group.ADS,
            title = "Remove ads",
            summary = "No video ads or sponsored tiles.",
            tvAssets = listOf("youtube-ads.js"), phoneAssets = listOf("youtube-ads.js"),
            // The approach of youtube-webos and TizenTube (no code copied).
            credit = ADS_CREDIT,
            healthDays = 7,
        ),
        Mod(
            id = "tubi.ads", services = setOf("tubi"), group = Group.ADS,
            title = "Remove ads",
            summary = "Movies and shows play with no ad breaks.",
            healthDays = 7,
        ),
        Mod(
            id = "pluto.ads", services = setOf("pluto"), group = Group.ADS,
            title = "Remove ads",
            summary = NO_AD_BREAKS,
            healthDays = 7,
        ),
        Mod(
            // TVs: paramount-ads.js cuts the breaks out of the TV app's stream, and the app's player
            // (paramount.tvPlayer) is used only while this is on (its stream has none). Phones: read by
            // the app's player (ParamountSource), which then plays the title's own stream, which has no ads.
            id = ParamountNative.ADS, services = setOf("paramount"), group = Group.ADS,
            title = "Remove ads",
            summary = NO_AD_BREAKS,
            tvAssets = listOf("paramount-ads.js"),
        ),
        Mod(
            // primevideo-ads.js takes the ad breaks and pause ads out of the playlist the web player
            // gets (the ads are the player's own, between pieces of the title), on TVs and phones.
            id = "primevideo.ads", services = setOf("primevideo"), group = Group.ADS,
            title = "Remove ads",
            summary = "Movies and shows play with no ad breaks and no pause ads.",
            tvAssets = listOf("primevideo-ads.js"), phoneAssets = listOf("primevideo-ads.js"),
            healthDays = 7,
        ),
        Mod(
            id = "x.ads", services = setOf("x"), tv = false, group = Group.ADS,
            title = "Remove promoted posts",
            summary = "No ads in your timeline.",
            phoneAssets = listOf("x-ads.js", "x-ads.css"),
            // uBlock Origin's and EasyList's x.com rules (no code copied).
            credit = "Ad removal follows uBlock Origin's and EasyList's rules.",
            healthDays = 7,
        ),
        Mod(
            id = "soundcloud.ads", services = setOf("soundcloud"), tv = false, group = Group.ADS,
            title = "Remove ads",
            summary = "Tracks play without an ad first.",
            // The empty banner ad slot, which upset the search page's layout.
            phoneAssets = listOf("soundcloud-ads.css"),
        ),
        Mod(
            id = "ytmusic.ads", services = setOf("ytmusic"), tv = false, group = Group.ADS,
            title = "Remove ads",
            summary = "Songs play without ads.",
            phoneAssets = listOf("youtube-ads.js"),
            credit = ADS_CREDIT,
        ),
        // The mobile sites' "Open App" buttons and Premium trial offers: removed from YouTube's data
        // (youtube-ads.js, also added for this), turned off in its settings (youtube-prompts.js), and
        // hidden if still drawn (youtube-prompts.css).
        Mod(
            id = "youtube.appPrompts", services = setOf("youtube", "ytmusic"), tv = false, group = Group.ADS,
            title = "Hide app and Premium prompts",
            summary = "No \"Open App\" button or Premium trial offers.",
            phoneAssets = listOf("youtube-ads.js", "youtube-prompts.js", "youtube-prompts.css"),
        ),
        // The web player's "Open App" button (top bar) and "Get App" tab (bottom bar) are hidden
        // (spotify-prompts.css), and Your Library, which only offers the app there, opens Liked Songs
        // (spotify-prompts.js). Unlike ad blocking, it is not something Spotify forbids: on by default.
        Mod(
            id = "spotify.appPrompts", services = setOf("spotify"), tv = false, group = Group.ADS,
            title = "Hide app prompts",
            summary = "No \"Open App\" or \"Get App\" buttons. Your Library opens your Liked Songs.",
            phoneAssets = listOf("spotify-prompts.js", "spotify-prompts.css"),
        ),
        // X's and SoundCloud's buttons and links that only lead to their apps ("Get the app", "Listen
        // in app", store badges, SoundCloud's Download tab), hidden (app-prompts.js): CB² opens no app
        // stores, so a tap on one did nothing.
        Mod(
            id = "x.appPrompts", services = setOf("x"), tv = false, group = Group.ADS,
            title = "Hide app prompts",
            summary = "No \"Get the app\" buttons.",
            phoneAssets = listOf("app-prompts.js"),
        ),
        Mod(
            id = "soundcloud.appPrompts", services = setOf("soundcloud"), tv = false, group = Group.ADS,
            title = "Hide app prompts",
            summary = "No \"Listen in app\" button or Download tab.",
            phoneAssets = listOf("app-prompts.js"),
        ),
        // Spotify's terms forbid blocking its ads and it closes accounts that do, so this stays off
        // until the user chooses it (Requests.kt's Spotify rules apply only while it is on).
        Mod(
            id = "spotify.ads", services = setOf("spotify"), tv = false, group = Group.ADS,
            title = "Remove ads",
            summary = "Spotify's ad audio, pictures and ad decisions are blocked.",
            defaultTv = false, defaultPhone = false,
            riskLine = "Spotify may close accounts that block ads.",
            riskTitle = "Remove ads on Spotify?",
            risk = "Spotify's rules forbid blocking ads. It can suspend or close your account, even a paid one. " +
                "Only do this with an account you can afford to lose.",
        ),

        // Skips.
        Mod(
            id = "youtube.sponsorblock", services = setOf("youtube"), group = Group.SKIPS,
            title = "Skip sponsors",
            summary = "Jumps past sponsor messages inside videos.",
            // Each category is skipped or played ("ask", from before, now skips). Skipped by default:
            // sponsors, self-promotion and subscribe reminders. Off-topic parts of music videos are
            // for music services (YouTube Music gets it once SponsorBlock runs there).
            choices = listOf(
                "sponsor" to "Sponsors", "selfpromo" to "Self-promotion", "interaction" to "Subscribe reminders",
                "intro" to "Intros", "outro" to "End cards and credits", "preview" to "Previews and recaps",
                "filler" to "Filler and tangents", "music_offtopic" to "Non-music parts of music videos",
            ).map { (key, title) ->
                Choice(
                    key, title, listOf("skip" to "On", "off" to "Off"),
                    default = if (key in setOf("sponsor", "selfpromo", "interaction")) "skip" else "off",
                    serviceDefaults = if (key == "music_offtopic") mapOf("ytmusic" to "skip") else emptyMap(),
                    services = if (key == "music_offtopic") setOf("ytmusic") else null,
                    migrate = mapOf("ask" to "skip"),
                )
            } + Choice(
                // On: the video jumps to its highlight as it starts (a controller's R3 does any time).
                "highlight", "Jump to the best part", listOf("on" to "On", "off" to "Off"),
                default = "off", migrate = mapOf("ask" to "on"),
            ),
            choicesPage = "Choose what to skip",
            choicesHelp = "On: jumps past it. Off: plays it.",
            tvAssets = listOf("youtube.js"), phoneAssets = listOf("youtube.js"),
            // Segments from SponsorBlock, a community database.
            credit = "Skips use SponsorBlock (sponsor.ajay.app).",
        ),
        Mod(
            id = "tubi.skipIntro", services = setOf("tubi"), phone = false, group = Group.SKIPS,
            title = "Skip intros and recaps",
            summary = "Presses Skip Intro for you.",
            choices = listOf(NEXT_EPISODE),
            tvAssets = listOf("skip-intro.js"),
        ),
        Mod(
            id = "paramount.skipIntro", services = setOf("paramount"), phone = false, group = Group.SKIPS,
            title = "Skip intros and recaps",
            summary = "Presses Skip Intro for you.",
            choices = listOf(NEXT_EPISODE),
            tvAssets = listOf("skip-intro.js"),
        ),
        Mod(
            id = "tubi.guestSkip", services = setOf("tubi"), phone = false, group = Group.SKIPS,
            title = "Skip the welcome screen",
            summary = "Opens Tubi as a guest. Sign in any time from its menu.",
            tvAssets = listOf("tubi.js"),
        ),
        // YouTube's TV app shows a signed-out device its account screen at the first launch and after
        // Back from Home, with "Watch as guest" four presses down. Never on the signed-in profile picker.
        Mod(
            id = "youtube.guestSkip", services = setOf("youtube"), phone = false, group = Group.SKIPS,
            title = "Skip the account screen when not signed in",
            summary = "Picks Watch as guest for you. Sign in any time from its menu; a signed-in profile list is left to you.",
            tvAssets = listOf("youtube-guest.js"),
        ),
        // Pluto's TV app opens on its sign-up slides at each launch; the website (phones) doesn't.
        Mod(
            id = "pluto.skipWelcome", services = setOf("pluto"), phone = false, group = Group.SKIPS,
            title = "Skip the welcome screen",
            summary = "Opens Pluto TV on its home screen. Sign in any time from its menu.",
            tvAssets = listOf("pluto-welcome.js"),
        ),
        // pluto-categories.js: Up and Down in the live guide's category list move our own ring at
        // once; Pluto loads only the category the presses stop on (each step costs it 1 to 2 s).
        Mod(
            id = "pluto.fastCategories", services = setOf("pluto"), phone = false, group = Group.LOOK,
            title = "Faster category browsing",
            summary = "In the live guide, the categories move at once; the channels load where you stop.",
            tvAssets = listOf("pluto-categories.js"),
        ),
        // pluto-guide.js: Pluto's idle timer no longer hides the live guide, and Back in
        // full-screen live TV brings the guide back on the category you left.
        Mod(
            id = "pluto.keepGuide", services = setOf("pluto"), phone = false, group = Group.LOOK,
            title = "Keep the live guide open",
            summary = "The live guide stays until you leave it; Back from full-screen live TV opens it again.",
            tvAssets = listOf("pluto-guide.js"),
        ),
        // pluto-favorites.js: Left and Right in the live guide pass over the favourite heart on
        // each channel's logo, so OK can't favourite a channel by accident; holding Left reaches it.
        Mod(
            id = "pluto.favoriteGuard", services = setOf("pluto"), phone = false, group = Group.LOOK,
            title = "Skip the favourite heart",
            summary = "Left and Right in the live guide pass over the heart beside each channel. Hold Left to reach it.",
            tvAssets = listOf("pluto-favorites.js"),
        ),

        // Playback.
        Mod(
            id = "youtube.stillWatching", services = setOf("youtube"), group = Group.PLAYBACK,
            title = "Keep playing",
            summary = STILL_WATCHING,
            defaultPhone = false,
            tvAssets = listOf("still-watching.js"), phoneAssets = listOf("still-watching.js"),
        ),
        Mod(
            id = "tubi.stillWatching", services = setOf("tubi"), phone = false, group = Group.PLAYBACK,
            title = "Keep playing",
            summary = STILL_WATCHING,
            tvAssets = listOf("still-watching.js"),
        ),
        Mod(
            id = "paramount.stillWatching", services = setOf("paramount"), phone = false, group = Group.PLAYBACK,
            title = "Keep playing",
            summary = STILL_WATCHING,
            tvAssets = listOf("still-watching.js"),
        ),
        // Read by the app (ServiceActivity, PlutoNative): pluto-native.js is added to Pluto's pages
        // only while it is on and the device has hardware Widevine (L1); elsewhere it does nothing.
        // TVs: read by the app (ServiceActivity, PrimeNative): primevideo-native.js is added to Prime
        // Video's pages only while it is on and the device has hardware Widevine (L1). Off by default
        // while it is tried out.
        Mod(
            id = PrimeNative.MOD, services = setOf("primevideo"), phone = false, group = Group.PLAYBACK,
            defaultTv = false,
            title = "Play in our own player (test)",
            summary = "Movies and shows play in the app's player: the same remote keys as the other services, no ad breaks, picture-in-picture. No X-Ray there.",
            riskLine = "Being tried out. Prime Video could stop it working at any time.",
        ),
        Mod(
            id = PlutoNative.MOD, services = setOf("pluto"), phone = false, group = Group.PLAYBACK,
            title = "Play in HD (our own player)",
            summary = "Movies and shows in up to 1080p, with picture-in-picture. Live channels stay in Pluto's player.",
            riskLine = "Pluto could stop it working at any time.",
        ),
        // Phones: paramount-native.js hands the website's movies and episodes to the app's player
        // (ParamountNative, ServiceActivity); off, they stay on the website, which can't play them.
        Mod(
            id = ParamountNative.MOD, services = setOf("paramount"), tv = false, group = Group.PLAYBACK,
            title = "Play movies and shows in the app's player",
            summary = "Movies and shows play here (the website can't). Links to your account once, like a TV.",
            phoneAssets = listOf("paramount-native.js"),
            riskLine = "Paramount+ could stop it working at any time.",
        ),
        // TVs: read by the app (ServiceActivity, ParamountNative): paramount-tv-native.js is added to
        // Paramount+'s pages only while it and Remove ads are on and the device has hardware
        // Widevine (L1); elsewhere the TV app's own player plays everything, as before.
        Mod(
            id = ParamountNative.TV_MOD, services = setOf("paramount"), phone = false, group = Group.PLAYBACK,
            title = "Play movies and shows in the app's player",
            summary = "No ad breaks, up to 4K and HDR where your TV allows, with picture-in-picture. Live TV stays in Paramount+'s player.",
            riskLine = "Paramount+ could stop it working at any time.",
        ),
        Mod(
            id = "youtube.tvChapters", services = setOf("youtube"), phone = false, group = Group.PLAYBACK,
            title = "Chapters in one press",
            summary = "Hold OK (or press Y on a controller) during a video to see its chapters.",
            tvAssets = listOf("youtube-tv-chapters.js"),
        ),
        Mod(
            id = "youtube.chaptersButton", services = setOf("youtube"), tv = false, group = Group.PLAYBACK,
            title = "Chapters button",
            summary = "A button under the video lists its chapters.",
            phoneAssets = listOf("youtube-chapters.js"),
        ),
        // TVs: read by the app (ServicePip, ServiceActivity for the page's videos, NativePlayerActivity
        // for the app's own player). Off: Home stops the video, as another app does.
        Mod(
            id = ServicePip.MOD, services = ServicePip.SERVICES, phone = false, group = Group.PLAYBACK,
            title = "Picture-in-picture when you press Home",
            summary = "A playing video shrinks into a corner and keeps playing. Open the service again to see it full screen.",
            apply = Apply.NOW,
        ),
        Mod(
            // Set per service, like every mod (see key()). Read by ServiceActivity (the websites with
            // Service.Phone.backgroundPlay) and NativePlayerSession (the app's own player, for every
            // service in NativePlayer.MODS that plays there on phones: Paramount+'s titles).
            id = NativePlayerSession.BACKGROUND_PLAY, services = setOf("youtube", "pluto", "paramount", "soundcloud", "spotify", "ytmusic"), tv = false,
            group = Group.PLAYBACK,
            title = "Play in the background",
            summary = "Keeps playing when you leave the app or lock the screen.",
            apply = Apply.RESTART,
        ),
    ) + listOf("youtube", "ytmusic", "x", "spotify", "soundcloud").map { service ->
        // Privacy: one per service with share links that carry tracking (Bluesky's don't). YouTube's
        // links out also skip its redirect.
        Mod(
            id = "$service.cleanLinks", services = setOf(service), tv = false, group = Group.PRIVACY,
            title = "Clean links",
            summary = "Links you share or copy leave out tracking codes.",
            phoneAssets = listOf("clean-links.js"),
        )
    } + listOf(
        // Tools: always last.
        Mod(
            id = SleepTimer.ID, services = null, group = Group.NATIVE,
            title = "Sleep timer",
            summary = "Pause after a set time.",
            defaultTv = false, defaultPhone = false,
            choices = listOf(
                Choice(SleepTimer.MINUTES, "After", SleepTimer.LENGTHS.map { "$it" to SleepTimer.lengthLabel(it) }, default = "30"),
                Choice(SleepTimer.ACTION, "When time is up", listOf(SleepTimer.PAUSE to "Pause", SleepTimer.CLOSE to "Close the app")),
            ),
            choicesPage = "Sleep timer",
            choicesHelp = "Works in every service.",
            apply = Apply.NOW,
        ),

        // The TV's Controller screen (see ControllerSettings): read by ButtonHints and Controllers.
        Mod(
            id = ControllerSettings.HINTS, services = setOf(ControllerSettings.SCREEN), phone = false, group = Group.CONTROLLER,
            title = "Button hints",
            summary = "A small reminder of useful buttons in the top-right corner.",
            apply = Apply.NOW,
        ),
        // Not a switch: its row shows the one-time card again (see ModsActivity).
        Mod(
            id = ControllerSettings.CARD, services = setOf(ControllerSettings.SCREEN), phone = false, group = Group.CONTROLLER,
            title = "Controller card",
            summary = "Show the controller basics card again.",
            apply = Apply.NOW,
        ),
        // A page of choices, one ticked (see ModsActivity.picksOne).
        Mod(
            id = ControllerSettings.STYLE, services = setOf(ControllerSettings.SCREEN), phone = false, group = Group.CONTROLLER,
            title = "Button style",
            summary = "How buttons are drawn. Automatic follows the controller in use.",
            choices = listOf(Choice(ControllerSettings.STYLE_CHOICE, "Button style", ControllerSettings.STYLES)),
            choicesPage = "Button style",
            choicesHelp = "Pick your controller's if its buttons are drawn wrong.",
            apply = Apply.NOW,
        ),
    )

    private val byId = all.associateBy { it.id }

    fun byId(id: String): Mod? = byId[id]

    /** The mods of a service on this form factor, in the screen's order: by group, then as listed. */
    fun of(service: String, tv: Boolean): List<Mod> =
        all.filter { it.appliesTo(service, tv) }.sortedBy { it.group.ordinal }

    /**
     * The service's credits as one line for the end of its Settings screen (SponsorBlock's first),
     * or null if its mods use no one's work.
     */
    fun creditLine(mods: List<Mod>): String? =
        mods.sortedBy { if (it.group == Group.SKIPS) 0 else 1 }.mapNotNull { it.credit }.distinct()
            .takeIf { it.isNotEmpty() }?.joinToString(" ")

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences("mods", Context.MODE_PRIVATE)

    // Stored per service, so a mod shared by services (background play) is chosen for each.
    private fun key(service: String, mod: Mod) = "$service|${mod.id}"
    private fun choiceKey(service: String, mod: Mod, choice: Choice) = "$service|${mod.id}.${choice.key}"

    // The sleep timer is on while it runs (see SleepTimer), rather than by a stored setting. The remote
    // config can force a mod off (RemoteConfig.offReason) whatever is stored; the user's choice is kept.
    fun isOn(context: Context, service: String, tv: Boolean, mod: Mod): Boolean =
        if (mod.id == SleepTimer.ID) SleepTimer.endAt(context) != null
        else RemoteConfig.offReason(context, service, mod.id) == null && prefs(context).getBoolean(key(service, mod), mod.default(tv))

    fun choice(context: Context, service: String, mod: Mod, choice: Choice): String {
        if (choice.isSwitch && RemoteConfig.get(context).optionOff(service, mod.id, choice.key)) return OFF
        return choice.read(prefs(context).getString(choiceKey(service, mod, choice), null)) ?: choice.defaultFor(service)
    }

    fun set(context: Context, service: String, mod: Mod, on: Boolean) {
        if (mod.id == SleepTimer.ID) return if (on) startSleepTimer(context, service, mod) else SleepTimer.cancel(context)
        prefs(context).edit().putBoolean(key(service, mod), on).apply()
        Cb2Log.i("CB2mods", "$service: ${mod.id} ${if (on) "on" else "off"}")
        // Turning the app's player off or on tries it afresh (see PlayerFailures).
        if (mod.id in PlayerFailures.MODS) PlayerFailures.reset(context, service)
    }

    fun setChoice(context: Context, service: String, mod: Mod, choice: Choice, value: String) {
        prefs(context).edit().putString(choiceKey(service, mod, choice), value).apply()
        // A running sleep timer starts over with its new length.
        if (mod.id == SleepTimer.ID && choice.key == SleepTimer.MINUTES && SleepTimer.endAt(context) != null) {
            startSleepTimer(context, service, mod)
        }
    }

    private fun startSleepTimer(context: Context, service: String, mod: Mod) {
        val minutes = mod.choices.first { it.key == SleepTimer.MINUTES }
        SleepTimer.start(context, choice(context, service, mod, minutes).toInt())
    }

    /**
     * True if any of the service's settings differ from the defaults (the screen then offers "Use
     * recommended settings"). The sleep timer is a tool, not a setting: it doesn't count.
     */
    fun differsFromDefaults(context: Context, service: String, tv: Boolean): Boolean =
        // A mod forced off by the remote config isn't the user's difference.
        of(service, tv).filter { it.id != SleepTimer.ID && RemoteConfig.offReason(context, service, it.id) == null }.any { mod ->
            isOn(context, service, tv, mod) != mod.default(tv) ||
                mod.choicesFor(service).any { choice(context, service, mod, it) != it.defaultFor(service) }
        }

    /**
     * "Use recommended settings": forgets every choice made for the service, so its mods follow the
     * defaults again. The sleep timer, a tool rather than a setting, is left as it is.
     */
    fun reset(context: Context, service: String) {
        val prefs = prefs(context)
        val edit = prefs.edit()
        for (name in prefs.all.keys) {
            if (name.startsWith("$service|") && !name.startsWith("$service|${SleepTimer.ID}")) edit.remove(name)
        }
        edit.apply()
        PlayerFailures.reset(context, service)
    }

    /**
     * A service's mods as they are set: which are on, and their choices. Equal states mean nothing
     * to apply (a service compares the one it was built with against the current one as it returns
     * to the screen).
     */
    data class State(val service: String, val tv: Boolean, val choices: Map<String, Map<String, String>>) {
        fun on(id: String) = id in choices

        fun choice(id: String, key: String): String? = choices[id]?.get(key)

        /** The page scripts and style sheets of the mods that are on, in the registry's order. */
        val assets: List<String>
            get() = all.filter { it.id in choices }.flatMap { if (tv) it.tvAssets else it.phoneAssets }.distinct()

        /** `cb2Mods` for the page scripts: { "<id>": { <choice>: <value>, ... } } for each mod that is on. */
        fun json(): String = JSONObject().apply {
            for ((id, values) in choices) put(id, JSONObject(values))
        }.toString()

        /** How much applying [next] takes in an open service (see [Apply]), or null for nothing. */
        fun change(next: State): Apply? {
            val changed = all.filter { choices[it.id] != next.choices[it.id] }.map { it.apply }
            return changed.maxOrNull()?.takeIf { it != Apply.NOW }
        }
    }

    fun state(context: Context, service: String, tv: Boolean): State = State(
        service, tv,
        of(service, tv).filter { isOn(context, service, tv, it) }.associate { mod ->
            mod.id to mod.choices.associate { it.key to choice(context, service, mod, it) }
        },
    )

    // Health: when each mod last acted, and since when it has been on (preferences "mods-health").

    private fun health(context: Context) = context.getSharedPreferences("mods-health", Context.MODE_PRIVATE)
    private val lastWrite = mutableMapOf<String, Long>()

    /** A mod did its work (removed an ad, skipped a segment). Written at most once an hour per mod. */
    fun acted(context: Context, service: String, id: String) {
        val now = System.currentTimeMillis()
        val name = "$service|$id"
        synchronized(lastWrite) {
            if (now - (lastWrite[name] ?: 0) < HOUR) return
            lastWrite[name] = now
        }
        health(context).edit().putLong("$name.acted", now).apply()
    }

    /** Notes since when each of the service's mods has been on (for [mayNotWork]). */
    fun noteOn(context: Context, state: State) {
        val health = health(context)
        val edit = health.edit()
        val now = System.currentTimeMillis()
        for (mod in of(state.service, state.tv)) {
            val name = "${state.service}|${mod.id}.since"
            if (state.on(mod.id)) {
                if (!health.contains(name)) edit.putLong(name, now)
            } else {
                edit.remove(name)
            }
        }
        edit.apply()
    }

    /** When the service's mod [id] last acted (ms), or 0 if never (for a report). */
    fun lastActed(context: Context, service: String, id: String): Long = health(context).getLong("$service|$id.acted", 0)

    /** True for a mod that has been on for its [Mod.healthDays] without acting once in that time. */
    fun mayNotWork(context: Context, service: String, mod: Mod): Boolean {
        val days = mod.healthDays ?: return false
        val health = health(context)
        val since = health.getLong("$service|${mod.id}.since", 0)
        if (since == 0L || System.currentTimeMillis() - since < days * DAY) return false
        return health.getLong("$service|${mod.id}.acted", 0) < System.currentTimeMillis() - days * DAY
    }

    private const val HOUR = 60 * 60 * 1000L
    private const val DAY = 24 * HOUR
}
