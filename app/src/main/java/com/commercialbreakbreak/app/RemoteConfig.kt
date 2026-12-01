package com.commercialbreakbreak.app

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * The app's remote config: a small signed JSON file the project publishes, read with the daily update
 * check ([Updates.fetch]), so a service's change can be answered without a release. It is data only and
 * can do three things:
 * - force settings off ([offReason]): a mod (`pluto.nativePlayer`), one service's (`pluto|pluto.nativePlayer`)
 *   or one option (`youtube.sponsorblock.intro`), with a message for the Settings row;
 * - ask older versions to update ([mustUpdate]);
 * - replace a few named strings ([value], the names in [VALUES]): user agents, endpoints, and the
 *   identity strings and app keys Paramount+'s and Pluto's apps API need.
 * It never carries code, and nothing in it is run.
 *
 * The file is `{"format":"cb2-config-1","key":<id>,"payload":<base64>,"signature":<base64>}`: the
 * payload's exact bytes, signed with ECDSA P-256 / SHA-256 (DER) by the key whose public half is in
 * [KEYS] (the private one stays on the owner's PC; see tools/config.ps1). A file whose signature
 * doesn't check out, of another app, or older ([Config.serial]) than the one the app has, is ignored.
 * Unknown names are ignored, and a value that doesn't look like its kind is dropped.
 *
 * The last good file is kept ([CACHE]) and checked again as the app starts, so it applies offline.
 */
object RemoteConfig {

    /** On the `config` branch of the app's repo (nothing else is on that branch). */
    const val URL = "https://raw.githubusercontent.com/sirkuttin/commercial-break-break/config/cb2-config.json"
    private const val FORMAT = "cb2-config-1"
    private const val APP = "commercial-break-break"
    private const val TAG = "CB2config"
    private const val CACHE = "remote-config.json"
    private const val MAX_BYTES = 64 * 1024

    /** Public keys that may sign the config, by id (tools/config.ps1 new-key prints the line). */
    val KEYS = mapOf(
        "779551af" to "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE3OR2KowJrtEdowzvtF/6T2g55LvcjvGNpzs4lbSqmb/chVF6k+aTYP1u6rXjGDUuAW0sVj4SShdc7mrGnK6LUw==",
    )

    private val UA = Regex("[\\x20-\\x7E]{1,512}")

    /** The data values the config may set, and what each must look like (tools/config.ps1 has the same list). */
    val VALUES: Map<String, Regex> = mapOf(
        "ua.youtube" to UA,
        "ua.pluto" to UA,
        "ua.paramount" to UA,
        "paramount.appUserAgent" to UA,
        "paramount.api" to Regex("https://([a-z0-9-]+\\.)*paramountplus\\.com(/[\\x21-\\x7E]*)?"),
        "paramount.platform" to Regex("[a-z0-9_-]{1,32}"),
        "paramount.salt" to Regex("[0-9a-fA-F]{64}"),
        "paramount.prefix" to Regex("[\\x20-\\x7E]{1,64}"),
        "paramount.secret" to Regex("[\\x20-\\x7E]{1,64}"),
        "pluto.appName" to Regex("[a-z0-9_-]{1,32}"),
        "pluto.stitcher" to Regex("https://([a-z0-9-]+\\.)*pluto\\.tv(/[\\x21-\\x7E]*)?"),
        // Report a problem's relay (tools/report-relay); empty or missing: off.
        REPORT_RELAY to Regex("(https://[\\x21-\\x7E]{1,500})?"),
    )

    const val REPORT_RELAY = "reportRelay"

    /** Paramount+'s app keys (the app token's AES key, prefix and secret): only ever from the config. */
    val PARAMOUNT_KEYS = listOf("paramount.salt", "paramount.prefix", "paramount.secret")

    /**
     * Settings that can't work without some values, which only the config gives: off until it has
     * them. Paramount+'s players need its app keys; without them TVs play in the page's own player,
     * and phones' movies and episodes don't play (the website's can't on Android).
     */
    private val NEEDS = mapOf(
        ParamountNative.MOD to PARAMOUNT_KEYS,
        ParamountNative.TV_MOD to PARAMOUNT_KEYS,
    )

    /** The Settings row's line for a setting that waits for the config's values. */
    const val WAITING = "Not available yet: the app is still getting what it needs from the internet. Try again later."

    /** A checked config. */
    class Config(
        /** Raised by each publish; an older one never replaces a newer. */
        val serial: Long,
        val minVersion: String?,
        val minVersionMessage: String?,
        /** Setting ids forced off, each with its message (maybe empty). */
        val off: Map<String, String>,
        val values: Map<String, String>,
    ) {
        /**
         * Why the setting [id] of [service] is off whatever the user chose, or null if it isn't: the
         * config's message (or a plain one), or [WAITING] when it needs values the config doesn't have.
         */
        fun offReason(service: String, id: String): String? {
            (off["$service|$id"] ?: off[id])?.let { return it.ifBlank { "Turned off for now: the service changed something." } }
            NEEDS[id]?.let { needed -> if (needed.any { values[it].isNullOrEmpty() }) return WAITING }
            return null
        }

        /** True if the option [key] of setting [id] is forced off. */
        fun optionOff(service: String, id: String, key: String) = "$service|$id.$key" in off || "$id.$key" in off
    }

    /** No config yet: nothing forced off, nothing replaced (and what needs the config's values waits). */
    val NONE = Config(0, null, null, emptyMap(), emptyMap())

    // ---- Checking a file (no device needed) ----

    /** The config in a signed file, or null if it isn't one, isn't signed by [keys] or isn't this app's. */
    fun verify(text: String, keys: Map<String, String> = KEYS): Config? = runCatching {
        val envelope = JSONObject(text)
        if (envelope.optString("format") != FORMAT) return null
        val key = keys[envelope.optString("key")] ?: return null
        val payload = Base64.getDecoder().decode(envelope.getString("payload"))
        val signature = Base64.getDecoder().decode(envelope.getString("signature"))
        val publicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(key)))
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(publicKey)
        verifier.update(payload)
        if (!verifier.verify(signature)) return null
        parse(payload.decodeToString())
    }.getOrNull()

    /** A signed payload's contents: unknown names ignored, values that don't look right dropped. */
    fun parse(payload: String): Config? {
        val json = JSONObject(payload)
        if (json.optString("app") != APP) return null
        val min = json.optJSONObject("minVersion")
        val minVersion = min?.optString("version")?.takeIf { Regex("\\d+(\\.\\d+)*").matches(it) }
        val off = linkedMapOf<String, String>()
        json.optJSONObject("off")?.let { o ->
            for (id in o.keys()) if (Regex("[A-Za-z0-9_.|-]{1,100}").matches(id)) off[id] = o.optString(id).take(300)
        }
        val values = linkedMapOf<String, String>()
        json.optJSONObject("values")?.let { v ->
            for (name in v.keys()) {
                val pattern = VALUES[name] ?: continue
                val value = v.opt(name) as? String ?: continue
                if (pattern.matches(value)) values[name] = value
            }
        }
        return Config(json.optLong("serial", 0), minVersion, min?.optString("message")?.take(300)?.ifEmpty { null }, off, values)
    }

    /** True if [next] may replace [current]: not older. */
    fun replaces(next: Config, current: Config?) = current == null || next.serial >= current.serial

    // ---- On the device ----

    @Volatile private var loaded: Config? = null
    @Volatile private var appContext: Context? = null
    private val logged = mutableSetOf<String>()

    /** The config in effect: the last good one fetched (read from storage once), or [NONE]. */
    fun get(context: Context): Config {
        loaded?.let { return it }
        synchronized(this) {
            loaded?.let { return it }
            appContext = context.applicationContext
            val file = File(context.filesDir, CACHE)
            val config = if (file.exists()) runCatching { verify(file.readText()) }.getOrNull() else null
            if (file.exists() && config == null) Cb2Log.w(TAG, "the stored config doesn't check out; ignored")
            Cb2Log.i(TAG, if (config != null) "config ${config.serial} applied (${config.off.size} off, ${config.values.size} values)" else "no config yet")
            return (config ?: NONE).also { loaded = it }
        }
    }

    /** The config in effect where no context is at hand ([NONE] before anything read it). */
    fun current(): Config = loaded ?: appContext?.let { get(it) } ?: NONE

    /** A data value from the config, or null to use the built-in one. */
    fun value(context: Context, name: String): String? = get(context).values[name]?.ifEmpty { null }

    /** As [value], where no context is at hand. */
    fun value(name: String): String? = current().values[name]?.ifEmpty { null }

    /** The bug-report relay's address (Report a problem), or null while the config sets none. */
    fun reportRelay(context: Context): String? = value(context, REPORT_RELAY)

    /** Why a setting is off whatever the user chose, or null (see [Config.offReason]); logged once. */
    fun offReason(context: Context, service: String, id: String): String? {
        val reason = get(context).offReason(service, id) ?: return null
        val note = "$service|$id"
        if (synchronized(logged) { logged.add(note) }) {
            Cb2Log.i(TAG, if (reason == WAITING) "$id is off: the config hasn't given ${NEEDS[id]} yet (the page's own player plays)" else "$note is forced off by the config")
        }
        return reason
    }

    /** The minimum version's message ("" if it has none) when this version is older, else null. */
    fun mustUpdate(context: Context): String? {
        val config = get(context)
        val min = config.minVersion ?: return null
        return if (Updates.isNewer(min, Updates.installed(context))) config.minVersionMessage.orEmpty() else null
    }

    /** The TV page's user agent for [service]: the config's, else the built-in one (null for none). */
    fun userAgent(context: Context, service: Service): String? =
        service.userAgent?.let { value(context, "ua.${service.id}") ?: it }

    /**
     * Fetches the config and keeps it if it checks out and isn't older than the one in effect. Blocks:
     * call it off the main thread (with the update check). Returns true if a config was taken.
     */
    fun fetch(context: Context): Boolean {
        val text = runCatching {
            val connection = URL(URL).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.useCaches = false
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    Cb2Log.i(TAG, "fetch: HTTP ${connection.responseCode}")
                    return false
                }
                val out = java.io.ByteArrayOutputStream()
                connection.inputStream.use { input ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        if (out.size() > MAX_BYTES) error("too large")
                    }
                }
                out.toByteArray().decodeToString()
            } finally {
                connection.disconnect()
            }
        }.getOrElse {
            Cb2Log.i(TAG, "fetch failed: ${it.message}")
            return false
        }
        val config = verify(text)
        if (config == null) {
            Cb2Log.w(TAG, "fetched config doesn't check out (signature, format or app); ignored")
            return false
        }
        val current = get(context)
        if (!replaces(config, current.takeIf { it !== NONE })) {
            Cb2Log.w(TAG, "fetched config ${config.serial} is older than ${current.serial}; ignored")
            return false
        }
        val temp = File(context.filesDir, "$CACHE.new")
        temp.writeText(text)
        if (!temp.renameTo(File(context.filesDir, CACHE))) {
            temp.delete()
            Cb2Log.w(TAG, "couldn't store the config")
        }
        Cb2Log.i(TAG, "config ${config.serial} taken (${config.off.size} off, ${config.values.size} values)")
        take(config)
        return true
    }

    /**
     * Screens to tell when a fetched config is taken (on the fetching thread): an open service
     * re-reads its settings, so one that waited for the config's values (Paramount+'s players) turns
     * on in the page already open. Up to 0.9.0 it didn't: on the first run after an update, the
     * service opened before the config came, and its movies and episodes stayed on the website
     * (3304 on phones) until it was opened again.
     */
    val taken = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()

    /** Puts [config] in effect and tells [taken]. */
    internal fun take(config: Config) {
        loaded = config
        synchronized(logged) { logged.clear() }
        for (listener in taken) runCatching { listener() }.onFailure { Cb2Log.w(TAG, "config listener failed", it) }
    }
}
