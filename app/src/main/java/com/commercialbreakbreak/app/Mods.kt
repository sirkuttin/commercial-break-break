package com.commercialbreakbreak.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Mods: the app's changes to a service that the user can turn on and off (in [ModsActivity]), such
 * as ad removal, SponsorBlock or background play. Everything else the app does to make a service
 * work at all (Widevine set-up, layout, keys, video quality) is the service's core and not a mod.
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

    /** One of a mod's options: [values] are (stored value, label), the first being the default unless [default] says. */
    class Choice(
        val key: String,
        val title: String,
        val values: List<Pair<String, String>>,
        val default: String = values.first().first,
        /** Another default on some services (SponsorBlock's off-topic music: skipped on YouTube Music). */
        val serviceDefaults: Map<String, String> = emptyMap(),
    ) {
        fun defaultFor(service: String) = serviceDefaults[service] ?: default
        fun label(value: String) = values.firstOrNull { it.first == value }?.second ?: value
    }

    class Mod(
        val id: String,
        /** Service ids; null for every service (an app feature). */
        val services: Set<String>?,
        val tv: Boolean = true,
        val phone: Boolean = true,
        val group: Group,
        val title: String,
        /** One line: what it does. */
        val summary: String,
        val defaultTv: Boolean = true,
        val defaultPhone: Boolean = true,
        val choices: List<Choice> = emptyList(),
        val tvAssets: List<String> = emptyList(),
        val phoneAssets: List<String> = emptyList(),
        val apply: Apply = Apply.RELOAD,
        /** Shown with the mod, in a warning colour: what turning it on may cost. */
        val risk: String? = null,
        /** Whose work or data it uses (code under a permissive licence, or a public API). */
        val credit: String? = null,
        /**
         * Mods that act on nearly every visit (ad removal) say they may not be working when they have
         * been on for this many days without acting once; null for those that act rarely.
         */
        val healthDays: Int? = null,
    ) {
        fun appliesTo(service: String, tv: Boolean) =
            (services == null || service in services) && (if (tv) this.tv else phone)

        fun default(tv: Boolean) = if (tv) defaultTv else defaultPhone
    }

    /** The skip-intro mods' option: on to also go to the next episode as the credits start. */
    private val NEXT_EPISODE = Choice("next", "Next episode at the credits", listOf("off" to "Off", "on" to "On"))

    /** Every mod, in the order the Mods screen lists them within a group. */
    val all: List<Mod> = listOf(
        // Ads.
        Mod(
            id = "youtube.ads", services = setOf("youtube"), group = Group.ADS,
            title = "Remove ads",
            summary = "Video ads and \"Sponsored\" banners and tiles are taken out of YouTube's data.",
            tvAssets = listOf("youtube-ads.js"), phoneAssets = listOf("youtube-ads.js"),
            credit = "Approach from youtube-webos and TizenTube (no code copied).",
            healthDays = 7,
        ),
        Mod(
            id = "tubi.ads", services = setOf("tubi"), group = Group.ADS,
            title = "Skip ad breaks",
            summary = "Tubi's ad server is blocked, so movies start at once and play with no breaks.",
            healthDays = 7,
        ),
        Mod(
            id = "pluto.ads", services = setOf("pluto"), group = Group.ADS,
            title = "Remove ad breaks",
            summary = "Ads are cut out of movies and episodes (live channels keep theirs).",
            healthDays = 7,
        ),
        Mod(
            id = "paramount.ads", services = setOf("paramount"), phone = false, group = Group.ADS,
            title = "Remove ad breaks",
            summary = "On ad-supported plans, ads are cut out of movies and episodes (live channels keep theirs).",
            tvAssets = listOf("paramount-ads.js"),
        ),
        Mod(
            id = "x.ads", services = setOf("x"), tv = false, group = Group.ADS,
            title = "Remove promoted posts",
            summary = "Promoted posts, accounts and trends are taken out of the timelines.",
            phoneAssets = listOf("x-ads.js", "x-ads.css"),
            credit = "Follows uBlock Origin's and EasyList's x.com rules (no code copied).",
            healthDays = 7,
        ),
        Mod(
            id = "soundcloud.ads", services = setOf("soundcloud"), tv = false, group = Group.ADS,
            title = "Block audio ads",
            summary = "SoundCloud's ad requests are blocked, so tracks play without an ad first.",
        ),
        Mod(
            id = "ytmusic.ads", services = setOf("ytmusic"), tv = false, group = Group.ADS,
            title = "Remove ads",
            summary = "Ads are taken out of YouTube Music's data before they play.",
            phoneAssets = listOf("youtube-ads.js"),
            credit = "Approach from youtube-webos and TizenTube (no code copied).",
        ),
        // Spotify's terms forbid blocking its ads and it closes accounts that do, so this stays off
        // until the user chooses it (Requests.kt's Spotify rules apply only while it is on).
        Mod(
            id = "spotify.ads", services = setOf("spotify"), tv = false, group = Group.ADS,
            title = "Block ads",
            summary = "Spotify's ad audio, pictures and ad decisions are blocked.",
            defaultTv = false, defaultPhone = false,
            risk = "Spotify's terms forbid ad blocking, and it can suspend or close accounts it catches. " +
                "Use it at your own risk; an account you can afford to lose is safest.",
        ),

        // Skips.
        Mod(
            id = "youtube.sponsorblock", services = setOf("youtube"), group = Group.SKIPS,
            title = "SponsorBlock",
            summary = "Skips, or offers to skip, the parts of videos that viewers have marked.",
            // Skipped as before: sponsors, self-promotion and subscribe reminders. Asked ("Skip
            // intro?"): parts some viewers want to see. Off-topic parts of music videos are for music
            // services (YouTube Music gets it on once SponsorBlock runs there).
            choices = listOf(
                "sponsor" to "Sponsors", "selfpromo" to "Self-promotion", "interaction" to "Subscribe reminders",
                "intro" to "Intros", "outro" to "End cards and credits", "preview" to "Previews and recaps",
                "filler" to "Filler and tangents", "music_offtopic" to "Non-music parts of music videos",
            ).map { (key, title) ->
                Choice(
                    key, title, listOf("skip" to "Skip", "ask" to "Ask", "off" to "Off"),
                    default = when (key) {
                        "sponsor", "selfpromo", "interaction" -> "skip"
                        "music_offtopic" -> "off"
                        else -> "ask"
                    },
                    serviceDefaults = if (key == "music_offtopic") mapOf("ytmusic" to "skip") else emptyMap(),
                )
            } + Choice("highlight", "Jump to the highlight", listOf("ask" to "Ask", "off" to "Off")),
            tvAssets = listOf("youtube.js"), phoneAssets = listOf("youtube.js"),
            credit = "Segments from SponsorBlock (sponsor.ajay.app), a community database.",
        ),
        Mod(
            id = "tubi.skipIntro", services = setOf("tubi"), phone = false, group = Group.SKIPS,
            title = "Skip intros and recaps",
            summary = "Presses Tubi's own Skip Intro / Skip Recap button as it shows.",
            choices = listOf(NEXT_EPISODE),
            tvAssets = listOf("skip-intro.js"),
        ),
        Mod(
            id = "paramount.skipIntro", services = setOf("paramount"), phone = false, group = Group.SKIPS,
            title = "Skip intros and recaps",
            summary = "Presses Paramount+'s own Skip Intro / Skip Recap button as it shows.",
            choices = listOf(NEXT_EPISODE),
            tvAssets = listOf("skip-intro.js"),
        ),
        Mod(
            id = "tubi.guestSkip", services = setOf("tubi"), phone = false, group = Group.SKIPS,
            title = "Skip the welcome screen",
            summary = "Chooses \"Watch as Guest\" (sign in any time from Tubi's menu).",
            tvAssets = listOf("tubi.js"),
        ),

        // Playback.
        Mod(
            id = "youtube.stillWatching", services = setOf("youtube"), group = Group.PLAYBACK,
            title = "Keep playing",
            summary = "No \"Video paused. Continue watching?\": YouTube's timer for it is taken out of its data.",
            defaultPhone = false,
            tvAssets = listOf("still-watching.js"), phoneAssets = listOf("still-watching.js"),
        ),
        Mod(
            id = "tubi.stillWatching", services = setOf("tubi"), phone = false, group = Group.PLAYBACK,
            title = "Keep playing",
            summary = "Answers \"Are you still watching?\" with Continue Watching.",
            tvAssets = listOf("still-watching.js"),
        ),
        Mod(
            id = "paramount.stillWatching", services = setOf("paramount"), phone = false, group = Group.PLAYBACK,
            title = "Keep playing",
            summary = "Answers \"Are you still watching?\" (live TV asks after 3 hours) by continuing.",
            tvAssets = listOf("still-watching.js"),
        ),
        Mod(
            id = "youtube.tvChapters", services = setOf("youtube"), phone = false, group = Group.PLAYBACK,
            title = "Chapters in one press",
            summary = "Hold OK in a video (or press Y on a controller) to open its chapter list.",
            tvAssets = listOf("youtube-tv-chapters.js"),
        ),
        Mod(
            id = "youtube.chaptersButton", services = setOf("youtube"), tv = false, group = Group.PLAYBACK,
            title = "Chapters button",
            summary = "A button under the video names the chapter playing and opens the chapter list.",
            phoneAssets = listOf("youtube-chapters.js"),
        ),
        Mod(
            // Set per service, like every mod (see key()).
            id = "phone.backgroundPlay", services = setOf("youtube", "soundcloud", "spotify", "ytmusic"), tv = false,
            group = Group.PLAYBACK,
            title = "Background play",
            summary = "Playback goes on with the app in the background or the screen off.",
            apply = Apply.RESTART,
        ),

        // Tools.
        Mod(
            id = SleepTimer.ID, services = null, group = Group.NATIVE,
            title = "Sleep timer",
            summary = "Turn it on to pause playback (or close the service) after a while. It turns itself off.",
            defaultTv = false, defaultPhone = false,
            choices = listOf(
                Choice(SleepTimer.MINUTES, "After", listOf(15, 30, 45, 60, 90, 120).map { "$it" to "$it minutes" }, default = "30"),
                Choice(SleepTimer.ACTION, "Then", listOf(SleepTimer.PAUSE to "Pause", SleepTimer.CLOSE to "Close the service")),
            ),
            apply = Apply.NOW,
        ),
    ) + listOf("youtube", "ytmusic", "x", "spotify", "soundcloud").map { service ->
        // Privacy: one per service with share links that carry tracking (Bluesky's don't).
        Mod(
            id = "$service.cleanLinks", services = setOf(service), tv = false, group = Group.PRIVACY,
            title = "Clean links",
            summary = "Links you copy or share lose their tracking (si=, utm_…, fbclid, …)" +
                if (service == "youtube") ", and links out skip YouTube's redirect." else ".",
            phoneAssets = listOf("clean-links.js"),
        )
    }

    private val byId = all.associateBy { it.id }

    fun byId(id: String): Mod? = byId[id]

    /** The mods of a service on this form factor, in the screen's order: by group, then as listed. */
    fun of(service: String, tv: Boolean): List<Mod> =
        all.filter { it.appliesTo(service, tv) }.sortedBy { it.group.ordinal }

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences("mods", Context.MODE_PRIVATE)

    // Stored per service, so a mod shared by services (background play) is chosen for each.
    private fun key(service: String, mod: Mod) = "$service|${mod.id}"
    private fun choiceKey(service: String, mod: Mod, choice: Choice) = "$service|${mod.id}.${choice.key}"

    // The sleep timer is on while it runs (see SleepTimer), rather than by a stored setting.
    fun isOn(context: Context, service: String, tv: Boolean, mod: Mod): Boolean =
        if (mod.id == SleepTimer.ID) SleepTimer.endAt(context) != null
        else prefs(context).getBoolean(key(service, mod), mod.default(tv))

    fun choice(context: Context, service: String, mod: Mod, choice: Choice): String =
        prefs(context).getString(choiceKey(service, mod, choice), null)?.takeIf { v -> choice.values.any { it.first == v } }
            ?: choice.defaultFor(service)

    fun set(context: Context, service: String, mod: Mod, on: Boolean) {
        if (mod.id == SleepTimer.ID) return if (on) startSleepTimer(context, service, mod) else SleepTimer.cancel(context)
        prefs(context).edit().putBoolean(key(service, mod), on).apply()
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

    /** "Turn all mods off for this service". */
    fun allOff(context: Context, service: String, tv: Boolean) {
        val edit = prefs(context).edit()
        for (mod in of(service, tv)) edit.putBoolean(key(service, mod), false)
        edit.apply()
        SleepTimer.cancel(context)
    }

    /** "Reset to defaults": forgets every choice made for the service, so its mods follow the defaults again. */
    fun reset(context: Context, service: String) {
        val prefs = prefs(context)
        val edit = prefs.edit()
        for (name in prefs.all.keys) if (name.startsWith("$service|")) edit.remove(name)
        edit.apply()
        SleepTimer.cancel(context)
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
