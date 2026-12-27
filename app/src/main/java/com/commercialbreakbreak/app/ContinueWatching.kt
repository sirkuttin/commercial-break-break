package com.commercialbreakbreak.app

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * What the user was watching in CB²'s TV services, kept in CB²'s own storage and offered to the
 * Commercial Break launcher as "Continue watching" (contract 2, see docs/development.md, For
 * launchers): `content://com.commercialbreakbreak.app.launcher/continue` ([LauncherProvider]).
 *
 * The data comes from the media session reporting ([NowPlaying]: what the page's video does, from
 * now-playing.js, which also says which title it is and how to open it again). One row per title:
 * watching the same title again updates its row. A title is listed once it was watched for [MIN_MS]
 * (a muted preview or a mis-press isn't), dropped as it finishes ([finished]), and left out if CB²
 * can't open it again (a service whose pages have no address of their own: Pluto TV, Paramount+;
 * their pages report no title id, see now-playing.js).
 *
 * The list is private ([mayRead]): only CB² itself and the Commercial Break launcher get rows, and
 * nobody does while "Share what I watch with the launcher" is off ([shared]). It still only holds
 * what is fine to show on a home screen: a title, its picture, how far the user got, and the address
 * that opens it in CB². Nothing about the account.
 */
object ContinueWatching {

    private const val TAG = "CB2continue"

    /** The preferences with the list and the sharing setting. */
    private const val PREFS = "continue-watching"

    /** The most rows the provider offers (the launcher shows 10). */
    const val MAX_ROWS = 20

    /** The most titles kept: finished and removed ones go, the oldest first. */
    private const val KEEP = 40

    /** A title counts as watched after this long (its place, or the time spent on a live channel), as in the app's player (PlayerResume.MIN_MS). */
    const val MIN_MS = 30_000L

    /** While playing, the list is written, and the launcher told, at most this often. */
    const val EVERY_MS = 60_000L

    /** Within this of the end a title counts as finished whatever its length (credits, a short's last seconds). */
    private const val END_MS = 10_000L

    /** Past this share of its length a title counts as finished ("past about 95%": the last minute of a 20-minute title and longer). */
    private const val FINISHED = 0.95

    /** What the launcher is given for one title. */
    data class Item(
        /** "service:item", stable and unique per title or video. */
        val id: String,
        val service: String,
        val title: String,
        /** An https address, or null. */
        val picture: String?,
        val positionMs: Long,
        /** 0 when live or unknown. */
        val durationMs: Long,
        val live: Boolean,
        /** Epoch ms. */
        val lastWatched: Long,
        /** The service's page for it (on the service's own origin), which opens it. */
        val link: String,
    ) {
        /** The service's own id for the title (without the service). */
        val item: String get() = id.substringAfter(':')
    }

    /** True once [positionMs] is within the last moments of a title [durationMs] long (0: unknown, never). */
    fun finished(positionMs: Long, durationMs: Long): Boolean =
        durationMs > 0 && (positionMs >= durationMs * FINISHED || positionMs >= durationMs - END_MS)

    /** What the provider lists: not finished, newest first, at most [MAX_ROWS]. */
    fun listed(items: List<Item>): List<Item> =
        items.filter { it.live || !finished(it.positionMs, it.durationMs) }.sortedByDescending { it.lastWatched }.take(MAX_ROWS)

    /** [items] with [item] in the place of the one with its id, the list kept to [KEEP], newest first. */
    fun with(items: List<Item>, item: Item): List<Item> =
        (items.filter { it.id != item.id } + item).sortedByDescending { it.lastWatched }.take(KEEP)

    /** The services whose titles can be opened again, and the address each one's pages have. */
    fun resumable(service: String) = service == "youtube" || service == "tubi" || service == "primevideo"

    // ---- Storage ----

    /** Where the list lives; the app's own preferences in [Store], a list in memory in tests. */
    interface Storage {
        fun load(): List<Item>
        fun save(items: List<Item>)
    }

    /** The list in the app's preferences ("continue-watching"), read once and then from memory. */
    class Store(context: Context) : Storage {
        private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        private var cache: List<Item>? = null

        @Synchronized
        override fun load(): List<Item> = cache ?: decode(prefs.getString("items", null)).also { cache = it }

        @Synchronized
        override fun save(items: List<Item>) {
            cache = items
            prefs.edit().putString("items", encode(items)).apply()
        }
    }

    @Volatile private var store: Store? = null

    /** The app's one list (the media session writes it, the provider reads it). */
    fun store(context: Context): Store =
        store ?: synchronized(this) { store ?: Store(context).also { store = it } }

    fun encode(items: List<Item>): String = JSONArray().apply {
        for (item in items) {
            put(JSONObject()
                .put("id", item.id).put("service", item.service).put("title", item.title)
                .put("picture", item.picture ?: JSONObject.NULL)
                .put("position", item.positionMs).put("duration", item.durationMs).put("live", item.live)
                .put("last", item.lastWatched).put("link", item.link))
        }
    }.toString()

    fun decode(text: String?): List<Item> = runCatching {
        val array = JSONArray(text ?: return emptyList())
        (0 until array.length()).mapNotNull { i ->
            runCatching {
                val json = array.getJSONObject(i)
                Item(
                    id = json.getString("id"), service = json.getString("service"), title = json.getString("title"),
                    picture = if (json.isNull("picture")) null else json.getString("picture"),
                    positionMs = json.getLong("position"), durationMs = json.getLong("duration"), live = json.getBoolean("live"),
                    lastWatched = json.getLong("last"), link = json.getString("link"),
                )
            }.getOrNull()
        }
    }.getOrDefault(emptyList())

    // ---- Who may read it ----

    /** The Commercial Break launcher, and the SHA-256 of its release signing certificate (as in its Cb2Installer). */
    const val LAUNCHER_PACKAGE = "com.commercialbreakbreak.launcher"
    const val LAUNCHER_CERT = "d07d7b1d52688bbb540a3a8d1a572f6f7f084340947529f28660641bd8571dd9"

    /** adb's shell (Process.SHELL_UID). */
    const val SHELL_UID = 2000

    /**
     * Whether the caller with [callerUid] may read the list. Nobody may while sharing is off
     * ([shared]). Otherwise: CB² itself ([ownUid]), and the launcher signed with its release
     * certificate. A [debuggable] CB² also lets in adb's shell and a launcher signed with CB²'s own
     * certificate. [packages] are the packages of [callerUid] as Android says, never a name the
     * caller gives; [certificates] and [ownCertificates] are SHA-256s in lower-case hex.
     */
    fun mayRead(
        shared: Boolean,
        callerUid: Int,
        ownUid: Int,
        debuggable: Boolean,
        packages: List<String>,
        certificates: (String) -> Set<String>,
        ownCertificates: () -> Set<String>,
    ): Boolean {
        if (!shared) return false
        if (callerUid == ownUid) return true
        if (debuggable && callerUid == SHELL_UID) return true
        if (LAUNCHER_PACKAGE !in packages) return false
        val signed = certificates(LAUNCHER_PACKAGE)
        return LAUNCHER_CERT in signed || debuggable && signed.any { it in ownCertificates() }
    }

    /** [mayRead] for this app, with the caller as Android knows it. */
    fun mayRead(context: Context, callerUid: Int): Boolean = mayRead(
        shared(context),
        callerUid,
        Process.myUid(),
        context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
        context.packageManager.getPackagesForUid(callerUid)?.toList().orEmpty(),
        { certificates(context, it) },
        { certificates(context, context.packageName) },
    )

    /**
     * The SHA-256s of a package's signing certificates, with the signing history on Android 9 and
     * later (as the launcher's Cb2Installer reads them); empty if Android won't say.
     */
    @Suppress("DEPRECATION") // GET_SIGNATURES before API 28
    private fun certificates(context: Context, packageName: String): Set<String> = try {
        val flag = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val info = context.packageManager.getPackageInfo(packageName, flag)
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
        } else {
            info.signatures
        }
        signatures.orEmpty().map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    } catch (e: PackageManager.NameNotFoundException) {
        emptySet()
    }

    // ---- "Share what I watch with the launcher" ----

    private const val SHARE = "share"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** On unless the user turned it off (Commercial Break² settings). */
    fun shared(context: Context): Boolean = prefs(context).getBoolean(SHARE, true)

    /** Turns sharing on or off; observers of the list are told. CB²'s own list stays as it is. */
    fun setShared(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(SHARE, on).apply()
        Cb2Log.i(TAG, "sharing what is watched with the launcher: ${if (on) "on" else "off"}")
        changed(context)
    }

    // ---- What the launcher opens ----

    const val EXTRA_RESUME_MS = "com.commercialbreakbreak.app.extra.RESUME_MS"
    const val EXTRA_ITEM = "com.commercialbreakbreak.app.extra.ITEM"

    /**
     * The intent that opens CB² on [item], where it was left: the service's screen with the title's
     * address and the place to seek to (ServiceActivity), as an intent URI. Null if the service has
     * no screen to open (or the address isn't the service's own).
     */
    fun intentUri(context: Context, item: Item): String? {
        val tile = tiles.firstOrNull { it.id == item.service } ?: return null
        val service = Service.byId(item.service) ?: return null
        if (!item.link.startsWith(service.url)) return null
        return Intent(Intent.ACTION_VIEW, android.net.Uri.parse(item.link))
            .setComponent(android.content.ComponentName(context, tile.activity))
            .putExtra(EXTRA_ITEM, item.item)
            .putExtra(EXTRA_RESUME_MS, if (item.live) 0L else item.positionMs)
            .toUri(Intent.URI_INTENT_SCHEME)
    }

    // ---- Telling the launcher ----

    /** The list changed: a launcher observing it reads it again. */
    fun changed(context: Context) {
        context.contentResolver.notifyChange(LauncherProvider.continueUri(context), null)
    }

    // ---- Keeping up with a service's page ----

    /** A title's name and picture from the service itself, for a page that doesn't say (see [Tracker.lookUp]). */
    class Found(val title: String, val picture: String?)

    /**
     * Follows what one service screen's page plays and keeps the list: a [NowPlaying] reports to it as
     * the page does. Rules: [MIN_MS] before a title is listed; its row written (and [changed] called)
     * when it is first listed, when its name or picture comes, when it pauses or resumes, when it
     * stops or finishes, and once a minute while it plays; a finished title is dropped. Main thread.
     */
    class Tracker(
        private val storage: Storage,
        private val serviceId: String,
        private val serviceName: String,
        private val changed: () -> Unit,
        /** Asks the service for a title's name and picture ([Found], any thread); null for the page's own. */
        private val lookUp: ((String) -> Found?)? = null,
        private val background: (() -> Unit) -> Unit = { it() },
        private val post: (() -> Unit) -> Unit = { it() },
    ) {
        private class Watching(val item: String, val link: String, val startedAt: Long) {
            var title = ""
            var picture: String? = null
            var position = 0L
            var duration = 0L
            var live = false
            var playing = false
            var seenAt = startedAt
            /** What the row was last written with; null before it was. */
            var written: Item? = null
            var writtenAt = 0L
            var writtenPlaying = false
            var looked = false
        }

        private var now: Watching? = null

        /** The page's report: what plays (or [NowPlaying.Report.NONE]), at [time] (epoch ms). */
        fun onReport(report: NowPlaying.Report, time: Long) {
            val item = report.item
            if (!report.active || item == null || !report.video || report.link == null || !resumable(serviceId)) {
                stop()
                return
            }
            var watching = now
            if (watching == null || watching.item != item) {
                stop()
                watching = Watching(item, report.link, time).also { now = it }
            }
            watching.playing = report.state == NowPlaying.Report.PLAYING
            watching.live = report.live
            watching.position = if (report.live) 0 else (report.position * 1000).toLong().coerceAtLeast(0)
            watching.duration = if (report.live || report.duration <= 0) 0 else (report.duration * 1000).toLong()
            watching.seenAt = time
            val title = report.title.trim()
            if (named(title)) watching.title = title
            report.artwork?.let { watching.picture = it }
            val ask = lookUp
            if (watching.title.isEmpty() && ask != null && !watching.looked) {
                watching.looked = true
                background {
                    val found = runCatching { ask(item) }.getOrNull()
                    if (found != null) post { found(watching, found) }
                }
            }
            update(watching, time, stopped = false)
        }

        /** What a looked-up title gives a title the page didn't name. */
        private fun found(watching: Watching, found: Found) {
            if (watching.title.isEmpty() && named(found.title)) watching.title = found.title
            if (found.picture != null && (watching.picture == null || serviceId == "tubi")) watching.picture = found.picture
            if (now === watching) update(watching, watching.seenAt, stopped = false)
        }

        /** The service screen is gone, or nothing plays any more: the last place is kept. */
        fun stop() {
            val watching = now ?: return
            now = null
            update(watching, watching.seenAt, stopped = true)
        }

        /** A title the page named: not the service's own name, nor its page's. */
        private fun named(title: String) =
            title.isNotEmpty() && !title.equals(serviceName, ignoreCase = true) && !title.equals("$serviceName on TV", ignoreCase = true)

        private fun update(watching: Watching, time: Long, stopped: Boolean) {
            if (watching.title.isEmpty()) return
            val id = "$serviceId:${watching.item}"
            if (!watching.live && finished(watching.position, watching.duration)) {
                // Watched to the end: it leaves the list.
                val items = storage.load()
                if (items.any { it.id == id }) {
                    storage.save(items.filter { it.id != id })
                    watching.written = null
                    changed()
                }
                return
            }
            val watched = if (watching.live) time - watching.startedAt else watching.position
            if (watched < MIN_MS && watching.written == null) return
            val row = Item(
                id, serviceId, watching.title, watching.picture, watching.position, watching.duration,
                watching.live, time, watching.link,
            )
            val before = watching.written
            val due = before == null || stopped || watching.title != before.title || watching.picture != before.picture ||
                watching.playing != watching.writtenPlaying || time - watching.writtenAt >= EVERY_MS
            if (!due) return
            watching.written = row
            watching.writtenAt = time
            watching.writtenPlaying = watching.playing
            storage.save(with(storage.load(), row))
            changed()
        }
    }

    // ---- Tubi ----

    /**
     * Tubi's page doesn't name what plays (no media session, an empty title), and its own content
     * answers need its sign-in; the public CMS answers for a title id without one: the title (an
     * episode's own name; its series' name comes with it as `series_title` where Tubi sends it) and
     * its pictures (a 16:9 thumbnail first).
     */
    fun lookUpTubi(item: String): Found? {
        if (!item.all { it.isDigit() }) return null
        val connection = URL("https://uapi.adrise.tv/cms/content?platform=web&content_id=$item" +
            "&deviceId=00000000-0000-0000-0000-000000000000").openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            if (connection.responseCode != 200) return null
            parseTubi(connection.inputStream.use { it.readBytes().decodeToString() })
        } finally {
            connection.disconnect()
        }
    }

    /** [Found] from a Tubi CMS answer, or null without a title. */
    fun parseTubi(answer: String): Found? = runCatching {
        val json = JSONObject(answer)
        val name = json.optString("title").trim().ifEmpty { return null }
        val series = json.optString("series_title").trim()
        val title = if (series.isNotEmpty() && !series.equals(name, ignoreCase = true)) "$series: $name" else name
        fun first(key: String): String? {
            val value = json.opt(key)
            val url = when (value) {
                is JSONArray -> if (value.length() > 0) value.optString(0) else null
                is String -> value
                else -> null
            }
            return PlayerTitle.picture(url)
        }
        Found(title, first("thumbnails") ?: first("landscape_images") ?: first("posterarts"))
    }.getOrNull()

    private val network = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /** A [Tracker] for a service's screen, writing the app's list and telling launchers. */
    fun tracker(context: Context, serviceId: String, serviceName: String): Tracker {
        val app = context.applicationContext
        return Tracker(
            store(app), serviceId, serviceName,
            {
                // The titles' names never reach the log (see Redact): their number does.
                Cb2Log.i(TAG, "$serviceId: the list changed (${store(app).load().size} titles), launchers told")
                changed(app)
            },
            lookUp = if (serviceId == "tubi") this::lookUpTubi else null,
            background = { work -> network.execute(work) },
            post = { work -> main.post(work) },
        )
    }
}
