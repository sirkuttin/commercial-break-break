package com.commercialbreakbreak.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import java.io.File

/** Something the launcher shows as a tile: a Commercial Break² service or an installed app. */
class Tile(
    val component: ComponentName,
    val label: String,
    /** The 16:9 TV banner, if the activity or its app has one. */
    val banner: Drawable?,
    val icon: Drawable,
    /** How it's opened: a service's activity directly, an app through its launcher entry. */
    val intent: Intent,
    /** Not part of the system image, so it can be uninstalled. */
    val removable: Boolean,
    /** Has a TV launcher entry (LEANBACK_LAUNCHER); false for apps with only a phone one. */
    val tv: Boolean = true,
    /** Says it's a game (All apps shows games apart). */
    val game: Boolean = false,
    /** One of Commercial Break²'s services. */
    val service: Boolean = false,
) {
    val packageName: String get() = component.packageName

    /** What favorites and focus remember a tile by. */
    val key: String get() = component.flattenToString()

    /** Came with the TV (part of the system image, updated or not): All apps' "Came with the TV". */
    val system: Boolean get() = !removable
}

/**
 * Finds the tiles (Commercial Break²'s services and the apps installed on the TV) and remembers
 * what the user chose: favorites, in their order, and hidden apps.
 */
object Apps {
    const val CB2 = "com.commercialbreakbreak.app"
    const val CB2_RELEASES = "github.com/sirkuttin/commercial-break-break/releases"
    private const val CB2_SETTINGS = "com.commercialbreakbreak.app.action.SETTINGS"
    private const val CB2_SETUP = "com.commercialbreakbreak.app.action.SETUP"
    /** CB²'s application meta-data: the agreement's number (docs/cb2-contract.md). */
    private const val CONTRACT = "com.commercialbreakbreak.contract"
    /** CB²'s services list (docs/cb2-contract.md, section 3); CB² notifies it when the choice changes. */
    val SERVICES: Uri = Uri.parse("content://com.commercialbreakbreak.app.launcher/services")

    /**
     * What the launcher knows of Commercial Break² (docs/cb2-contract.md).
     * - [installed]: CB² is on the TV (a debug build can pretend it isn't, see [Cb2Updates.debugExtras]).
     * - [version]: its versionName (a debug build can pretend another).
     * - [contract]: the agreement's number from its meta-data, 0 for a CB² from before it.
     * - [services]: every TV service, in CB²'s order (Tubi, YouTube, Pluto TV, Paramount+).
     * - [chosen]: the ones the user chose in CB² (with no agreement, all of them).
     * - [setUp]: CB²'s first-time service choice is done (with no agreement, taken as done).
     * - [debuggable]: a developer's build, not a release (the update bar leaves it alone).
     */
    class Cb2(
        val installed: Boolean,
        val version: String?,
        val contract: Int,
        val services: List<Tile>,
        val chosen: List<Tile>,
        val setUp: Boolean,
        val debuggable: Boolean,
    ) {
        /** Has the agreement (contract 1 or later): the services list, the user's choice and SETUP. */
        val agreed: Boolean get() = contract >= 1
    }

    /**
     * Commercial Break²'s state. With the agreement (meta-data `com.commercialbreakbreak.contract`
     * ≥ 1) the services and the user's choice come from its services list (a content provider,
     * [SERVICES]); without it, or if the list can't be read, the guess: its exported activities
     * marked with a "service" meta-data that have a TV banner (with the agreement, the "tv" mark
     * instead of the banner), every one counted as chosen. A TV service CB² adds later shows up
     * without a launcher update. Reads CB²'s provider: a quick call to another app.
     */
    fun cb2(context: Context): Cb2 {
        val pm = context.packageManager
        val info = try {
            if (Cb2Updates.debugMissing(context)) throw PackageManager.NameNotFoundException()
            pm.getPackageInfo(CB2, PackageManager.GET_ACTIVITIES or PackageManager.GET_META_DATA)
        } catch (e: PackageManager.NameNotFoundException) {
            return Cb2(false, null, 0, emptyList(), emptyList(), setUp = true, debuggable = false)
        }
        val app = info.applicationInfo
        val contract = app?.metaData?.getInt(CONTRACT, 0) ?: 0
        val version = Cb2Updates.debugVersion(context) ?: info.versionName
        val debuggable = app != null && app.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (contract >= 1) {
            val listed = listed(context, pm)
            if (listed != null) {
                return Cb2(true, version, contract, listed.services, listed.chosen, listed.setUp, debuggable)
            }
            Log.w(TAG, "Commercial Break² has contract $contract but its services list can't be read: guessing")
        }
        val guessed = info.activities.orEmpty()
            .filter { it.exported && it.enabled && it.metaData?.getString("service") != null }
            .filter { if (contract >= 1) it.metaData?.getBoolean("tv", false) == true || it.banner != 0 else it.banner != 0 }
            .map { serviceTile(pm, it) }
        return Cb2(true, version, contract, guessed, guessed, setUp = true, debuggable = debuggable)
    }

    /**
     * Commercial Break²'s agreement number alone (its meta-data, as in [cb2]), 0 if it isn't
     * installed or is from before the agreement. One question to Android, without [cb2]'s look at
     * CB²'s activities and its services list: cheap enough for Now playing to ask when sessions
     * come and go.
     */
    fun cb2Contract(context: Context): Int = try {
        if (Cb2Updates.debugMissing(context)) 0
        else context.packageManager.getApplicationInfo(CB2, PackageManager.GET_META_DATA).metaData?.getInt(CONTRACT, 0) ?: 0
    } catch (e: PackageManager.NameNotFoundException) {
        0
    }

    /** Commercial Break²'s TV services, in its own order; empty if it isn't installed (see [cb2]). */
    fun services(context: Context): List<Tile> = cb2(context).services

    private class Listed(val services: List<Tile>, val chosen: List<Tile>, val setUp: Boolean)

    /**
     * CB²'s services list (docs/cb2-contract.md, section 3): one row per TV service, in its order,
     * with the columns component, chosen and set_up. Null if it can't be read.
     */
    private fun listed(context: Context, pm: PackageManager): Listed? {
        val cursor = try {
            context.contentResolver.query(SERVICES, null, null, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "Can't read Commercial Break²'s services list", e)
            null
        } ?: return null
        cursor.use {
            val component = it.getColumnIndex("component")
            val chosen = it.getColumnIndex("chosen")
            val setUp = it.getColumnIndex("set_up")
            if (component < 0 || chosen < 0) return null
            val services = mutableListOf<Tile>()
            val picked = mutableListOf<Tile>()
            var done = true
            while (it.moveToNext()) {
                val name = ComponentName.unflattenFromString(it.getString(component) ?: continue) ?: continue
                if (name.packageName != CB2) continue
                val activity = try {
                    pm.getActivityInfo(name, PackageManager.GET_META_DATA)
                } catch (e: PackageManager.NameNotFoundException) {
                    continue
                }
                val tile = serviceTile(pm, activity)
                services += tile
                if (it.getInt(chosen) == 1) picked += tile
                if (setUp >= 0 && it.getInt(setUp) != 1) done = false
            }
            return Listed(services, picked, done)
        }
    }

    private fun serviceTile(pm: PackageManager, activity: ActivityInfo): Tile {
        val component = ComponentName(activity.packageName, activity.name)
        return tile(pm, activity, Intent().setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), tv = true, service = true)
    }

    /**
     * Commercial Break²'s setup (docs/cb2-contract.md, section 4): its welcome and "Which services
     * do you use?" steps, then back with RESULT_OK (or RESULT_CANCELED on Back). Started with
     * startActivityForResult. Null if this CB² has none (before the agreement) or is missing.
     */
    fun cb2Setup(context: Context): Intent? {
        val intent = Intent(CB2_SETUP).setPackage(CB2)
        return intent.takeIf { context.packageManager.resolveActivity(it, 0) != null }
    }

    /** Commercial Break²'s own start screen (its picker), for a CB² without [cb2Setup]. Null if missing. */
    fun cb2Picker(context: Context): Intent? {
        val pm = context.packageManager
        return (pm.getLeanbackLaunchIntentForPackage(CB2) ?: pm.getLaunchIntentForPackage(CB2))
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /**
     * Every app with a launcher entry, by name, one tile per app. An app's TV-style entry
     * (LEANBACK_LAUNCHER) is used if it has one; apps with only a phone-style one (LAUNCHER, as
     * many have on Fire TV) are included too, marked as such. Left out: this launcher and the TV's
     * Settings app (Settings links to it). Commercial Break² itself (its picker) is in: its services
     * are in Favorites, but its own screen is where "Check for updates" and the rest live, and the
     * owner looks for it among the apps (2026-11-30). Debug builds pretending CB² is missing
     * ([Cb2Updates.debugMissing]) leave it out too, or the real one would still show.
     */
    fun installed(context: Context): List<Tile> {
        val pm = context.packageManager
        val tiles = LinkedHashMap<String, Tile>()
        val settings = pm.resolveActivity(Intent(Settings.ACTION_SETTINGS), 0)?.activityInfo?.packageName
        val leftOut = setOfNotNull(context.packageName, settings, CB2.takeIf { Cb2Updates.debugMissing(context) })
        for (category in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val query = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (resolved in pm.queryIntentActivities(query, 0)) {
                val activity = resolved.activityInfo
                if (activity.packageName in leftOut || activity.packageName in tiles) continue
                val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
                    .setComponent(ComponentName(activity.packageName, activity.name))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                tiles[activity.packageName] = tile(pm, activity, intent, tv = category == Intent.CATEGORY_LEANBACK_LAUNCHER)
            }
        }
        return tiles.values.sortedBy { it.label.lowercase() }
    }

    /**
     * Commercial Break²'s public settings screen (CB² 0.9.1 and later), for Settings' "Commercial
     * Break² settings": its settings list, or straight to one [service]'s settings (on TV: tubi,
     * youtube, pluto, paramount or controller; CB² ignores any other id). Always aimed at CB² by
     * package, since a "CB² test" build may answer the same action. Not a new task: Back from it
     * returns here, not to whatever CB² screen was last open. Null if CB² is missing or older.
     */
    fun cb2Settings(context: Context, service: String? = null): Intent? {
        val intent = Intent(CB2_SETTINGS).setPackage(CB2)
        if (service != null) intent.putExtra("service", service)
        return intent.takeIf { context.packageManager.resolveActivity(it, 0) != null }
    }

    /**
     * Commercial Break² is installed (any version). A debug build may pretend it isn't (see
     * [Cb2Updates.debugExtras]), unless [real].
     */
    fun cb2Installed(context: Context, real: Boolean = false): Boolean = try {
        if (!real && Cb2Updates.debugMissing(context)) throw PackageManager.NameNotFoundException()
        context.packageManager.getPackageInfo(CB2, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** The packages hidden from the launcher (see the app menu's Hide). */
    fun hidden(context: Context): Set<String> =
        prefs(context).getStringSet(HIDDEN, null).orEmpty()

    /**
     * Hides an app from the home screen, or shows it again. Hiding also takes it out of the Apps
     * row's saved order ([moveApp]), so when it's shown again it comes back at the row's end, as a
     * new app does (favorites keep its place, see [AppMenu]).
     */
    fun setHidden(context: Context, packageName: String, hide: Boolean) {
        val now = hidden(context).toMutableSet().apply { if (hide) add(packageName) else remove(packageName) }
        val edit = prefs(context).edit().putStringSet(HIDDEN, now)
        val order = appsOrder(context)
        if (hide && order.isNotEmpty()) {
            edit.putString(APPS_ORDER, AppRules.without(order, packageName).joinToString("\n"))
        }
        edit.apply()
    }

    /**
     * The Apps row's order (home-screen spec 5.5): TV apps the user installed, then TV apps that
     * came with the TV, then games, then phone apps; A to Z within each.
     */
    fun appsRowOrder(apps: List<Tile>): List<Tile> =
        AppRules.sortedRow(apps, { AppRules.rowGroup(it.tv, it.game, it.system) }, { it.label })

    /**
     * The Apps row as the user arranged it: until an app is moved, [appsRowOrder]; after that,
     * the saved order, with apps it doesn't list yet (newly installed, or shown again) at the
     * end, in [appsRowOrder]'s order among themselves (as Favorites adds at the end).
     */
    fun appsRowOrder(context: Context, apps: List<Tile>): List<Tile> {
        return AppRules.arranged(appsOrder(context), appsRowOrder(apps)) { it.key }
    }

    /**
     * Moves an app in the Apps row [by] places (negative: towards the start), [shown] being the
     * row's keys as it is on screen; saves the whole row's order. Returns whether it moved.
     */
    fun moveApp(context: Context, key: String, by: Int, shown: List<String>): Boolean {
        val list = AppRules.moved(shown, key, by) ?: return false
        prefs(context).edit().putString(APPS_ORDER, list.joinToString("\n")).apply()
        return true
    }

    /** Whether the user has arranged the Apps row ([moveApp]); [resetAppsOrder] undoes it. */
    fun appsArranged(context: Context): Boolean = appsOrder(context).isNotEmpty()

    /** Back to the Apps row's own order ([appsRowOrder]). */
    fun resetAppsOrder(context: Context) = prefs(context).edit().remove(APPS_ORDER).apply()

    private fun appsOrder(context: Context): List<String> =
        prefs(context).getString(APPS_ORDER, null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()

    /**
     * Adds Commercial Break²'s services the launcher hasn't seen before to favorites (home-screen
     * spec 5.3): the first time, all of them at the front in CB²'s order (before any existing
     * favorites); a service CB² adds later, at the end. A service once seen is never added again
     * by itself, so one the user removed stays removed (Settings can add it back, see
     * [servicesNotInFavorites]). With the agreement, [services] are only the ones the user chose
     * in CB² ([Cb2.chosen], once it's set up): the others aren't marked seen, so choosing one later
     * adds it. Returns whether favorites changed.
     */
    fun addNewServices(context: Context, services: List<Tile>): Boolean {
        val seen = prefs(context).getStringSet(SEEN_SERVICES, null).orEmpty()
        val declined = declinedServices(context)
        val added = AppRules.withNewServices(services.map { it.key }, seen, declined, favorites(context)) ?: return false
        saveFavorites(context, added.favorites)
        prefs(context).edit().putStringSet(SEEN_SERVICES, added.seen).apply()
        return added.changed
    }

    /**
     * Settings' "Put it back to how it started": forgets favorites, the Apps row's order, hidden
     * apps and which services were seen or removed, so the chosen services join again as on the
     * first start. The services' remembered names and banners stay.
     */
    fun reset(context: Context) = prefs(context).edit()
        .remove(FAVORITES).remove(APPS_ORDER).remove(HIDDEN).remove(SEEN_SERVICES).remove(DECLINED_SERVICES).apply()

    /** Commercial Break²'s services that aren't favorites (Settings offers to add them back). */
    fun servicesNotInFavorites(context: Context, services: List<Tile>): List<Tile> {
        val favorites = favorites(context)
        return services.filter { it.key !in favorites }
    }

    /** [key] (a [Tile.key]) is one of Commercial Break²'s services, whether CB² still has it or not. */
    fun isService(key: String): Boolean = AppRules.packageOf(key) == CB2

    /**
     * Keeps each of [services]' name and banner, for when Commercial Break² drops one that's in
     * Favorites (home-screen spec 5.3): its tile stays, greyed, and Android can no longer say what
     * it was called or show its banner. The name is kept in the preferences, the banner as a
     * picture in the app's files; both are only written when new or changed.
     */
    fun rememberServices(context: Context, services: List<Tile>) {
        val prefs = prefs(context)
        val labels = services.filter { prefs.getString(LABEL + it.key, null) != it.label }
        if (labels.isNotEmpty()) prefs.edit().apply { labels.forEach { putString(LABEL + it.key, it.label) } }.apply()
        for (service in services) {
            val banner = service.banner ?: continue
            val file = bannerFile(context, service.key)
            if (file.exists()) continue
            try {
                file.parentFile?.mkdirs()
                val width = banner.intrinsicWidth.takeIf { it in 1..640 } ?: 320
                val height = banner.intrinsicHeight.takeIf { it in 1..360 } ?: 180
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val copy = banner.constantState?.newDrawable(context.resources)?.mutate() ?: banner
                copy.setBounds(0, 0, width, height)
                copy.draw(Canvas(bitmap))
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } catch (e: Exception) {
                Log.w(TAG, "Can't keep ${service.label}'s banner", e)
                file.delete()
            }
        }
    }

    /** The name a service had when last seen ([rememberServices]), or null if it never was. */
    fun lastLabel(context: Context, key: String): String? = prefs(context).getString(LABEL + key, null)

    /** The banner a service had when last seen ([rememberServices]), or null. */
    fun lastBanner(context: Context, key: String): Drawable? {
        val file = bannerFile(context, key)
        if (!file.exists()) return null
        val bitmap = BitmapFactory.decodeFile(file.path) ?: return null
        return BitmapDrawable(context.resources, bitmap)
    }

    private fun bannerFile(context: Context, key: String) =
        File(File(context.filesDir, "banners"), key.replace(Regex("[^A-Za-z0-9]"), "_") + ".png")

    /** The favorites' keys ([Tile.key]), in the user's order. */
    fun favorites(context: Context): List<String> =
        prefs(context).getString(FAVORITES, null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()

    /**
     * Commercial Break² services the user removed from Favorites ([setFavorite]). A service never
     * seen by [addNewServices] (CB²'s first-time choice isn't done yet, so none is added by then)
     * would otherwise look new and be put back, so removing one has to be remembered here too: it
     * stays removed, before and after that choice (home-screen spec 5.3).
     */
    fun declinedServices(context: Context): Set<String> =
        prefs(context).getStringSet(DECLINED_SERVICES, null).orEmpty()

    fun setFavorite(context: Context, key: String, favorite: Boolean) {
        if (!favorite && isService(key)) {
            prefs(context).edit().putStringSet(DECLINED_SERVICES, declinedServices(context) + key).apply()
        }
        saveFavorites(context, AppRules.withFavorite(favorites(context), key, favorite))
    }

    /**
     * Moves a favorite [by] places as seen on screen (negative: towards the start), [shown] being
     * the favorites' keys in the row; returns whether it moved.
     */
    fun moveFavorite(context: Context, key: String, by: Int, shown: List<String>): Boolean {
        val list = AppRules.movedShown(favorites(context), key, by, shown) ?: return false
        saveFavorites(context, list)
        return true
    }

    private fun saveFavorites(context: Context, keys: List<String>) =
        prefs(context).edit().putString(FAVORITES, keys.joinToString("\n")).apply()

    private const val HIDDEN = "hidden"
    private const val FAVORITES = "favorites"
    private const val APPS_ORDER = "appsOrder" // the Apps row, once the user moved an app in it
    private const val SEEN_SERVICES = "seenServices"
    private const val DECLINED_SERVICES = "declinedServices" // services the user removed from Favorites
    private const val LABEL = "label|" // + a service's key: its name when last seen
    private const val TAG = "Apps"

    private fun prefs(context: Context) = context.getSharedPreferences("home", Context.MODE_PRIVATE)

    private fun tile(pm: PackageManager, activity: ActivityInfo, intent: Intent, tv: Boolean, service: Boolean = false): Tile {
        val app = activity.applicationInfo
        @Suppress("DEPRECATION")
        val game = (Build.VERSION.SDK_INT >= 26 && app.category == ApplicationInfo.CATEGORY_GAME) ||
            app.flags and ApplicationInfo.FLAG_IS_GAME != 0
        return Tile(
            component = intent.component!!,
            label = activity.loadLabel(pm).toString(),
            banner = activity.loadBanner(pm) ?: app.loadBanner(pm),
            icon = activity.loadIcon(pm),
            intent = intent,
            removable = app.flags and ApplicationInfo.FLAG_SYSTEM == 0,
            tv = tv,
            game = game,
            service = service,
        )
    }
}

/** The rules behind [Apps], with no Android in them, so they are unit tested off a device. */
internal object AppRules {
    /** The package in a [Tile.key] ("package/class"), or null if it isn't one. */
    fun packageOf(key: String): String? {
        val slash = key.indexOf('/')
        return if (slash < 0 || slash + 1 >= key.length) null else key.substring(0, slash)
    }

    /** The Apps row's group: TV apps you installed (0), the TV's own (1), games (2), phone apps (3). */
    fun rowGroup(tv: Boolean, game: Boolean, system: Boolean): Int = when {
        !tv -> 3
        game -> 2
        system -> 1
        else -> 0
    }

    /** By group, then A to Z. */
    fun <T> sortedRow(items: List<T>, group: (T) -> Int, label: (T) -> String): List<T> =
        items.sortedWith(compareBy<T>({ group(it) }, { label(it).lowercase() }))

    /** [sorted] in the [saved] order of keys; what that doesn't list follows, still sorted. */
    fun <T> arranged(saved: List<String>, sorted: List<T>, key: (T) -> String): List<T> {
        if (saved.isEmpty()) return sorted
        val byKey = sorted.associateBy(key)
        return saved.mapNotNull { byKey[it] } + sorted.filter { key(it) !in saved }
    }

    /** [keys] with [key] moved [by] places, or null if it isn't there or can't go that far. */
    fun moved(keys: List<String>, key: String, by: Int): List<String>? {
        val from = keys.indexOf(key)
        val to = from + by
        if (from < 0 || to !in keys.indices) return null
        return keys.toMutableList().apply { add(to, removeAt(from)) }
    }

    /**
     * [saved] with [key] moved [by] places among the keys on screen ([shown]), or null if it isn't
     * on screen or can't go that far. Keys not on screen (hidden or uninstalled apps) keep their
     * slots in the list; only the shown ones change places around them.
     */
    fun movedShown(saved: List<String>, key: String, by: Int, shown: List<String>): List<String>? {
        val onScreen = shown.toSet()
        val reordered = moved(saved.filter { it in onScreen }, key, by)?.iterator() ?: return null
        return saved.map { if (it in onScreen) reordered.next() else it }
    }

    /** [order] without [packageName]'s apps. */
    fun without(order: List<String>, packageName: String): List<String> =
        order.filter { AppRules.packageOf(it) != packageName }

    /** [favorites] with [key] added (at the end) or taken out. */
    fun withFavorite(favorites: List<String>, key: String, favorite: Boolean): List<String> =
        favorites.filter { it != key } + listOfNotNull(key.takeIf { favorite })

    class Added(val favorites: List<String>, val seen: Set<String>, val changed: Boolean)

    /** [Apps.addNewServices]' rule; null if there's no service it hasn't dealt with. */
    fun withNewServices(
        services: List<String>, seen: Set<String>, declined: Set<String>, favorites: List<String>,
    ): Added? {
        val fresh = services.filter { it !in seen && it !in declined }
        if (fresh.isEmpty()) return null
        val adding = fresh.filter { it !in favorites }
        val now = if (seen.isEmpty()) adding + favorites else favorites + adding
        return Added(now, seen + fresh, adding.isNotEmpty())
    }
}
