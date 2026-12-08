package com.commercialbreakbreak.app

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.Icon
import java.io.File

/**
 * Which services someone uses. On a TV that is the services the picker shows (all until chosen);
 * on a phone, the services whose launcher icons are shown (the activity-aliases in the manifest).
 * Either can also ask the launcher for a home-screen shortcut per service ([pin]).
 */
object ServiceChoice {

    // TV: the picker's preferences ("picker").
    /** The service opened last. Installs from before the first-run question have one. */
    const val LAST = "last"
    /** The services to show (a set of ids); absent means all. */
    const val SERVICES = "services"
    /** The first-launch question was answered (or a service was opened). */
    const val SET_UP = "set_up"

    fun tvPrefs(context: Context) = context.getSharedPreferences("picker", Context.MODE_PRIVATE)

    /**
     * Asked once, on a fresh install. Installs from before this question existed have a service
     * opened last and keep showing every service, as they did.
     */
    fun tvFirstRun(context: Context): Boolean {
        val prefs = tvPrefs(context)
        return !prefs.getBoolean(SET_UP, false) && !prefs.contains(SERVICES) && !prefs.contains(LAST)
    }

    /** The services the picker shows (all of them until chosen). */
    fun tvChosen(context: Context): List<Tile> {
        val ids = tvPrefs(context).getStringSet(SERVICES, null) ?: return tiles
        return tiles.filter { it.id in ids }.ifEmpty { tiles }
    }

    /**
     * Saves the TV choice, which also completes the first-run setup (every way through it ends
     * here). A launcher watching the services list ([LauncherProvider], contract 1) is told: the
     * preferences in memory change at once (apply only delays the write to disk), so a query it
     * makes on the change already reads the new choice.
     */
    fun setTvChosen(context: Context, ids: Set<String>) {
        tvPrefs(context).edit().putStringSet(SERVICES, ids).putBoolean(SET_UP, true).apply()
        LauncherProvider.changed(context)
    }

    // New services: an install that chose its services before a service was added gets it added to
    // its choice once, shown with a "New" badge until the picker has been left; one the user unticks
    // afterwards stays unticked, as it is then known.

    /** The service ids this install has seen (a set): any other is new to it. */
    const val KNOWN = "known_services"
    /** Services added by [noteNewServices] still shown "New": the TV's tiles; a phone's hub and Services rows. */
    const val NEW = "new_services"

    /** The TV services of every install before [KNOWN] was kept (0.9.1): only those count as known there. */
    val KNOWN_BEFORE_TV = setOf("tubi", "youtube", "pluto", "paramount")
    /** The phone services of every install before [KNOWN] was kept (0.9.1). */
    val KNOWN_BEFORE_PHONE = setOf("youtube", "tubi", "pluto", "paramount", "spotify", "soundcloud", "ytmusic", "x", "bluesky")

    /** The services in [all] new to an install that knew [known] (null: one from before it was kept, which knew [before]). */
    fun newServices(all: Collection<String>, known: Set<String>?, before: Set<String>): Set<String> = all.toSet() - (known ?: before)

    /** A choice with [new] added; null (every service, never chosen) stays null. */
    fun withNew(chosen: Set<String>?, new: Set<String>): Set<String>? = chosen?.let { it + new }

    /**
     * Adds services new since the last run to the user's choice: the TV picker's list, and on a
     * phone their launcher icons. Called as the app's process starts ([App]). A fresh install only
     * notes them all as known (its first run asks).
     */
    fun noteNewServices(context: Context) {
        val tv = tvPrefs(context)
        val tvAll = tiles.map { it.id }.toSet()
        val tvKnown = tv.getStringSet(KNOWN, null)
        if (tvKnown != tvAll) {
            val edit = tv.edit().putStringSet(KNOWN, tvAll)
            val new = if (tvFirstRun(context)) emptySet() else newServices(tvAll, tvKnown, KNOWN_BEFORE_TV)
            if (new.isNotEmpty()) {
                withNew(tv.getStringSet(SERVICES, null), new)?.let { edit.putStringSet(SERVICES, it) }
                edit.putStringSet(NEW, tv.getStringSet(NEW, emptySet()).orEmpty() + new)
            }
            edit.apply()
            if (new.isNotEmpty()) LauncherProvider.changed(context)
        }
        if (Device.isTv(context)) return
        val prefs = phonePrefs(context)
        val phoneAll = phone.map { it.id }.toSet()
        val phoneKnown = prefs.getStringSet(KNOWN, null)
        if (phoneKnown == phoneAll) return
        // Before the question was answered every icon shows anyway (the manifest's default).
        val edit = prefs.edit().putStringSet(KNOWN, phoneAll)
        if (prefs.getBoolean(PHONE_ASKED, false)) {
            val new = newServices(phoneAll, phoneKnown, KNOWN_BEFORE_PHONE)
            for (service in phone.filter { it.id in new }) {
                context.packageManager.setComponentEnabledSetting(
                    alias(context, service), PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP,
                )
            }
            // On now, but with no home-screen shortcut: the hub and Services show it "New" (Services
            // with its "Add to home screen").
            if (new.isNotEmpty()) edit.putStringSet(NEW, prefs.getStringSet(NEW, emptySet()).orEmpty() + new)
        }
        edit.apply()
    }

    /** Phone: the services the hub and Services show "New" for (added by [noteNewServices]). */
    fun phoneNew(context: Context): Set<String> = phonePrefs(context).getStringSet(NEW, emptySet()).orEmpty()

    /** Phone: the hub or Services has shown the "New" badges: they go. */
    fun phoneNewSeen(context: Context) {
        if (phonePrefs(context).contains(NEW)) phonePrefs(context).edit().remove(NEW).apply()
    }

    /** TV: the services whose tiles show "New". */
    fun tvNew(context: Context): Set<String> = tvPrefs(context).getStringSet(NEW, emptySet()).orEmpty()

    /** TV: the picker has shown the "New" badges: they go. */
    fun tvNewSeen(context: Context) {
        if (tvPrefs(context).contains(NEW)) tvPrefs(context).edit().remove(NEW).apply()
    }

    /** A service on a phone: its launcher icon (an activity-alias) and how the choice lists it. */
    class PhoneService(
        val id: String,
        val name: String,
        /** The home-screen label, as on its launcher icon. */
        val label: String,
        val alias: String,
        val activity: Class<out Activity>,
        /** Its TV tile, for the services that have one; else its phone icon is drawn. */
        val tile: Int?,
        val icon: Int,
        val iconForeground: Int,
        val iconColor: Int,
        val description: String,
        /** Video services come first; the rest are under "Music and social (phone only)". */
        val video: Boolean,
    )

    val phone = listOf(
        PhoneService("youtube", "YouTube", "YouTube CB²", "YouTubePhone", YouTubeCB2::class.java, R.drawable.tile_youtube,
            R.mipmap.ic_youtube, R.drawable.icon_youtube, R.color.icon_youtube, "Ads removed, SponsorBlock, background play", true),
        PhoneService("tubi", "Tubi", "Tubi CB²", "TubiPhone", TubiCB2::class.java, R.drawable.tile_tubi,
            R.mipmap.ic_tubi, R.drawable.icon_tubi, R.color.icon_tubi, "Ad breaks skipped, free", true),
        PhoneService("pluto", "Pluto TV", "Pluto TV CB²", "PlutoPhone", PlutoCB2::class.java, R.drawable.tile_pluto,
            R.mipmap.ic_pluto, R.drawable.icon_pluto, R.color.icon_pluto, "No ad breaks in movies and shows, background play", true),
        PhoneService("paramount", "Paramount+", "Paramount+ CB²", "ParamountPhone", ParamountCB2::class.java, R.drawable.tile_paramount,
            R.mipmap.ic_paramount, R.drawable.icon_paramount, R.color.icon_paramount, "Movies and shows without ad breaks", true),
        PhoneService("primevideo", "Prime Video", "Prime Video CB²", "PrimeVideoPhone", PrimeVideoCB2::class.java, R.drawable.tile_primevideo,
            R.mipmap.ic_primevideo, R.drawable.icon_primevideo, R.color.icon_primevideo, "Sign in, browse and play", true),
        PhoneService("spotify", "Spotify", "Spotify CB²", "SpotifyPhone", SpotifyCB2::class.java, null,
            R.mipmap.ic_spotify, R.drawable.icon_spotify, R.color.icon_spotify, "Background play; sign in for full songs", false),
        PhoneService("soundcloud", "SoundCloud", "SoundCloud CB²", "SoundCloudPhone", SoundCloudCB2::class.java, null,
            R.mipmap.ic_soundcloud, R.drawable.icon_soundcloud, R.color.icon_soundcloud, "Tracks start without ads, background play", false),
        PhoneService("ytmusic", "YouTube Music", "YT Music CB²", "YouTubeMusicPhone", YouTubeMusicCB2::class.java, null,
            R.mipmap.ic_ytmusic, R.drawable.icon_ytmusic, R.color.icon_ytmusic, "Ads removed, background play", false),
        PhoneService("x", "X", "X CB²", "XPhone", XCB2::class.java, null,
            R.mipmap.ic_x, R.drawable.icon_x, R.color.icon_x, "Promoted posts removed", false),
        PhoneService("bluesky", "Bluesky", "Bluesky CB²", "BlueskyPhone", BlueskyCB2::class.java, null,
            R.mipmap.ic_bluesky, R.drawable.icon_bluesky, R.color.icon_bluesky, "No ads to remove", false),
    )

    // Phone: its own preferences ("choice").
    private const val PHONE_ASKED = "phone_asked"

    private fun phonePrefs(context: Context) = context.getSharedPreferences("choice", Context.MODE_PRIVATE)

    /**
     * True the first time a service is opened on a fresh install: the phone then asks which services
     * to show first. An install that already opened a service (it has WebView data) keeps its icons
     * and isn't asked. Call it before the service makes its WebView.
     */
    fun askOnPhone(context: Context): Boolean {
        val prefs = phonePrefs(context)
        if (prefs.getBoolean(PHONE_ASKED, false)) return false
        if (File(context.applicationInfo.dataDir, "app_webview").exists()) {
            prefs.edit().putBoolean(PHONE_ASKED, true).apply()
            return false
        }
        return true
    }

    /** The question was answered or put off ("Not now"): it isn't asked again by itself. */
    fun phoneAsked(context: Context) {
        phonePrefs(context).edit().putBoolean(PHONE_ASKED, true).apply()
    }

    /** The launcher icon (activity alias) of [service]. */
    fun alias(context: Context, service: PhoneService) = Device.component(context, service.alias)

    /** The services whose launcher icons are shown. */
    fun phoneShown(context: Context): Set<String> = phone.filter {
        context.packageManager.getComponentEnabledSetting(alias(context, it)) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }.map { it.id }.toSet()

    /** Shows the launcher icons of [ids] and hides the others (see [setPhoneOn]). */
    fun setPhoneShown(context: Context, ids: Set<String>) {
        for (service in phone) setPhoneOn(context, service, service.id in ids)
        phoneAsked(context)
    }

    /**
     * Turns [service] on (its launcher icon shows, the hub lists it) or off. Off also disables its
     * home-screen shortcut: the launcher keeps it, greyed out, saying [OFF_MESSAGE] when tapped; on
     * enables it again (nothing happens when there is none).
     */
    fun setPhoneOn(context: Context, service: PhoneService, on: Boolean) {
        val packages = context.packageManager
        val state = if (on) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        val shortcuts = context.getSystemService(ShortcutManager::class.java)
        runCatching { if (on) shortcuts.enableShortcuts(listOf(service.id)) else shortcuts.disableShortcuts(listOf(service.id), OFF_MESSAGE) }
        if (packages.getComponentEnabledSetting(alias(context, service)) != state) {
            packages.setComponentEnabledSetting(alias(context, service), state, PackageManager.DONT_KILL_APP)
        }
    }

    /** What a launcher that keeps a turned-off service's shortcut says when it is tapped. */
    const val OFF_MESSAGE = "Turned off. Turn it on again in Commercial Break², Services."

    fun pinSupported(context: Context) = context.getSystemService(ShortcutManager::class.java).isRequestPinShortcutSupported

    /**
     * The ids of this app's shortcuts on the home screen, as the launcher reports them: one the user
     * removes there drops out (on the Pixel's launcher a few seconds later, after its "Undo"). A
     * service's app-list icon dragged to the home screen is the launcher's own, not a shortcut: it
     * isn't counted.
     */
    fun pinned(context: Context): Set<String> =
        context.getSystemService(ShortcutManager::class.java).pinnedShortcuts.filter { it.isEnabled }.map { it.id }.toSet()

    /** A phone service's row on Services ([PhoneServicesActivity]). */
    enum class PhoneState {
        /** Turned off: no app-list icon, not on the hub. */
        OFF,
        /** On, with its shortcut on the home screen: "Open". */
        ON_HOME_SCREEN,
        /** On, with no shortcut on the home screen: "Add to home screen". */
        NOT_ON_HOME_SCREEN,
        /** On, and the launcher takes no shortcuts from apps: its app-list icon is the way in. */
        APP_LIST_ONLY,
    }

    fun phoneState(on: Boolean, pinned: Boolean, pinSupported: Boolean) = when {
        !on -> PhoneState.OFF
        pinned -> PhoneState.ON_HOME_SCREEN
        pinSupported -> PhoneState.NOT_ON_HOME_SCREEN
        else -> PhoneState.APP_LIST_ONLY
    }

    /**
     * Asks the launcher for a home-screen shortcut straight to a service ([activity]). Projectivy adds
     * it to its "Shortcuts" row without asking; phone launchers ask first; some ignore the request.
     * [done] is told when the launcher has added it. False if the launcher doesn't take shortcuts.
     * [owner] is the launcher icon the shortcut belongs to: launchers badge a shortcut with its owner's
     * icon, which is otherwise the app's first launcher icon.
     */
    fun pin(context: Context, id: String, label: CharSequence, icon: Icon, activity: Class<out Activity>, done: IntentSender? = null, owner: ComponentName? = null): Boolean {
        val shortcuts = context.getSystemService(ShortcutManager::class.java)
        if (!shortcuts.isRequestPinShortcutSupported) return false
        // A shortcut the app disabled can't be pinned again until it is re-enabled.
        shortcuts.enableShortcuts(listOf(id))
        return runCatching {
            shortcuts.requestPinShortcut(shortcut(context, id, label, icon, activity, owner), done)
        }.getOrDefault(false)
    }

    /**
     * [pin] for a phone service: the shortcut's icon is [shortcutIcon] and it belongs to the hub's
     * launcher icon (Commercial Break²), so launchers that badge shortcuts (the Pixel's, Nova) add the
     * CB² badge to the service's name. Up to 0.9.6 it belonged to the service's own icon, whose badge
     * repeated the name and the CB² badge already in the shortcut's icon.
     */
    fun pin(context: Context, service: PhoneService, done: IntentSender? = null) =
        pin(context, service.id, service.label, shortcutIcon(context, service), service.activity, done, hub(context))

    private fun shortcut(context: Context, id: String, label: CharSequence, icon: Icon, activity: Class<out Activity>, owner: ComponentName?) =
        ShortcutInfo.Builder(context, id)
            .setShortLabel(label)
            .setIcon(icon)
            .setIntent(Intent(Intent.ACTION_MAIN).setClass(context, activity))
            .apply { owner?.let { setActivity(it) } }
            .build()

    /** The hub's launcher icon (Commercial Break²), which owns the phone services' shortcuts. */
    private fun hub(context: Context) = Device.component(context, "HubPhone")

    /**
     * A phone service's shortcut icon: its launcher icon (tools/icon.ps1) with the name alone, without
     * the CB² badge below it (the launcher's badge supplies that, [pin]). The foreground is 432 px: the
     * name's band is 140-260 px, the badge 270-312. The name moves up 10 px: the launcher's badge
     * covers the icon's lower right, and Prime Video's second line ("video") reached under it.
     */
    fun shortcutIcon(context: Context, service: PhoneService): Icon {
        val foreground = BitmapFactory.decodeResource(context.resources, service.iconForeground, BitmapFactory.Options().apply { inScaled = false })
        val size = foreground.width
        val scale = size / 432f
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(context.getColor(service.iconColor))
        canvas.clipRect(0f, 0f, size.toFloat(), 258 * scale) // above the badge, once moved
        canvas.drawBitmap(foreground, 0f, -10 * scale, null)
        return Icon.createWithAdaptiveBitmap(out)
    }

    // The look of the phone shortcuts already on the home screen ("shortcut_look" in the "choice"
    // preferences): 0 is 0.9.6's, 1 [pin]'s current one.
    private const val SHORTCUT_LOOK = "shortcut_look"
    private const val SHORTCUT_LOOK_NOW = 1

    /**
     * Gives the phone services' shortcuts on the home screen [pin]'s current icon and owner, once per
     * change of [SHORTCUT_LOOK_NOW] (called as the process starts, [App]). Launchers redraw them.
     */
    fun refreshShortcuts(context: Context) {
        if (Device.isTv(context)) return
        val prefs = phonePrefs(context)
        if (prefs.getInt(SHORTCUT_LOOK, 0) >= SHORTCUT_LOOK_NOW) return
        val shortcuts = context.getSystemService(ShortcutManager::class.java)
        val pinned = shortcuts.pinnedShortcuts.map { it.id }.toSet()
        val updates = phone.filter { it.id in pinned }.map {
            shortcut(context, it.id, it.label, shortcutIcon(context, it), it.activity, hub(context))
        }
        if (updates.isEmpty() || shortcuts.updateShortcuts(updates)) prefs.edit().putInt(SHORTCUT_LOOK, SHORTCUT_LOOK_NOW).apply()
    }
}
