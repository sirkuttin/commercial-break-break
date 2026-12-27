package com.commercialbreakbreak.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Commercial Break²'s releases on GitHub (home-screen spec 7.1 and 7.3), the same ones CB²'s own
 * updater reads (copied from its Updates.kt, not shared): the latest release is tagged v<version>
 * and has the APK as an asset named commercial-break-break-v<version>.apk, downloaded from the
 * repo's release downloads. Versions compare by their numbers ([isNewer]), so "0.9" is "0.9.0".
 *
 * The home screen asks GitHub at most once a day ([checkDaily]); what it found is kept, and
 * [available] offers it while it's newer than the installed CB². "Later" ([later]) hides the offer
 * for a day. The launcher's only network calls of its own are this check and the download
 * ([Cb2Installer]); nothing is sent but the requests themselves.
 *
 * Debug builds only, for testing on a TV without uninstalling CB² (docs/development.md): the
 * home screen takes extras ([debugExtras]) that point the check at another address, pretend the
 * installed CB² is an older version or missing, make the next download fail, or ask GitHub again now.
 */
object Cb2Updates {

    /** A release: its version (without the "v") and its APK's download address. */
    class Release(val version: String, val apkUrl: String)

    private const val REPO = "sirkuttin/commercial-break-break"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"
    /** Where the release APKs may come from (GitHub then redirects to its file storage). */
    private const val DOWNLOADS = "https://github.com/$REPO/releases/download/"
    private const val DAY = 24 * 60 * 60 * 1000L
    private const val TAG = "Cb2Updates"

    // Preferences ("cb2-updates").
    private const val CHECKED = "checked" // when GitHub was last asked (ms)
    private const val VERSION = "version" // the latest release's version then
    private const val APK = "apk" // and its APK's address
    private const val SNOOZED = "snoozed" // "Later": not offered again until then (ms)
    // Debug builds only (see debugExtras).
    private const val DEBUG_API = "debug-api"
    private const val DEBUG_VERSION = "debug-version"
    private const val DEBUG_MISSING = "debug-missing"
    private const val DEBUG_FAIL = "debug-fail"
    private const val DEBUG_CONTINUE = "debug-continue"

    private fun prefs(context: Context) = context.getSharedPreferences("cb2-updates", Context.MODE_PRIVATE)

    private fun debuggable(context: Context) = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    private fun api(context: Context): String =
        prefs(context).getString(DEBUG_API, null)?.takeIf { it.isNotEmpty() && debuggable(context) } ?: API

    /**
     * Where an APK may be downloaded from: the repo's release downloads on GitHub (or, in a debug
     * build pointed at a test server, that server).
     */
    fun downloads(context: Context): String {
        val api = api(context)
        if (api == API) return DOWNLOADS
        return URL(api).let { "${it.protocol}://${it.authority}/" }
    }

    /** A version's numbers ("0.9.1" or "v0.9.1"), or null if it isn't one. */
    private fun numbers(version: String): List<Int>? =
        version.trim().removePrefix("v").split('.').map { it.toIntOrNull() ?: return null }

    /** True if [version] is later than [than]: compared number by number, missing numbers being 0. */
    fun isNewer(version: String, than: String?): Boolean {
        val a = numbers(version) ?: return false
        val b = than?.let { numbers(it) } ?: return true
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Why [fetch] found nothing: GitHub couldn't be reached, or it has no usable release. */
    class NoRelease(val reached: Boolean) : Exception()

    /**
     * Asks GitHub for the latest release and remembers it. Throws [NoRelease] when offline, refused
     * (GitHub allows 60 requests an hour per address) or the release has no APK from the expected
     * place. Blocks: call it off the main thread.
     */
    fun fetch(context: Context): Release {
        prefs(context).edit().putLong(CHECKED, System.currentTimeMillis()).apply()
        if (debugFail(context, "network")) throw NoRelease(reached = false)
        val text = get(api(context))
        val release = try {
            release(JSONObject(text), downloads(context), "commercial-break-break-v")
        } catch (e: Exception) {
            Log.w(TAG, "GitHub's answer isn't a release", e)
            null
        } ?: throw NoRelease(reached = true)
        prefs(context).edit().putString(VERSION, release.version).putString(APK, release.apkUrl).apply()
        return release
    }

    /**
     * The text GitHub answers [url] with (also used by [LauncherUpdates]). Throws [NoRelease]: reached
     * (404) or not (offline, refused, anything but 200). Blocks.
     */
    fun get(url: String): String {
        try {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                val code = connection.responseCode
                // 404: the repo has no release (reached, nothing to get); anything else: not reached.
                if (code == HttpURLConnection.HTTP_NOT_FOUND) throw NoRelease(reached = true)
                if (code != HttpURLConnection.HTTP_OK) throw NoRelease(reached = false)
                return connection.inputStream.use { it.readBytes().decodeToString() }
            } finally {
                connection.disconnect()
            }
        } catch (e: NoRelease) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "GitHub can't be reached", e)
            throw NoRelease(reached = false)
        }
    }

    /**
     * One release of GitHub's answer, if its tag is a version and it has the APK
     * `<assetPrefix><version>.apk` from [downloads].
     */
    fun release(json: JSONObject, downloads: String, assetPrefix: String): Release? {
        if (json.optBoolean("draft") || json.optBoolean("prerelease")) return null
        val version = json.optString("tag_name").removePrefix("v")
        if (numbers(version) == null) return null
        val assets = json.optJSONArray("assets") ?: return null
        val name = "$assetPrefix$version.apk"
        val url = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
            .firstOrNull { it.optString("name") == name }?.optString("browser_download_url")
        return url?.takeIf { it.startsWith(downloads) }?.let { Release(version, it) }
    }

    /** The release found last, whatever the installed version. */
    fun latest(context: Context): Release? {
        val prefs = prefs(context)
        val version = prefs.getString(VERSION, null) ?: return null
        val apk = prefs.getString(APK, null)?.takeIf { it.startsWith(downloads(context)) } ?: return null
        return Release(version, apk)
    }

    /** The release found last, if it is newer than [installed] (CB²'s versionName) and not put off with Later. */
    fun available(context: Context, installed: String?): Release? {
        if (System.currentTimeMillis() < prefs(context).getLong(SNOOZED, 0)) return null
        return latest(context)?.takeIf { isNewer(it.version, installed) }
    }

    /** "Later", or an update cancelled at Android's question: not offered again for a day. */
    fun later(context: Context) {
        prefs(context).edit().putLong(SNOOZED, System.currentTimeMillis() + DAY).apply()
    }

    /**
     * Asks GitHub on a background thread if it wasn't asked in the last day, then calls [done] on
     * the main thread (through [post]); nothing happens when it was asked already.
     */
    fun checkDaily(context: Context, post: (Runnable) -> Unit, done: () -> Unit) {
        val since = System.currentTimeMillis() - prefs(context).getLong(CHECKED, 0)
        if (since in 0 until DAY) return
        val app = context.applicationContext
        Thread {
            runCatching { fetch(app) }
            post(Runnable { done() })
        }.start()
    }

    // ---- Debug builds only -------------------------------------------------------------------

    /**
     * Takes the test extras a debug build's home screen was started with (ignored in release
     * builds); returns whether there were any. All are optional; an empty value turns one off:
     * - `cb2_api`: another releases address (a test server's "latest" JSON).
     * - `cb2_version`: pretend the installed CB² is this version (e.g. 0.9.0, to be offered the
     *   release that is installed; installing it replaces CB² with the same version, keeping its
     *   data). Turned off after an install or update.
     * - `cb2_missing` (true): pretend CB² isn't installed, so the Get Commercial Break² tile shows;
     *   installing then replaces the real one, keeping its data. Turned off after an install.
     * - `cb2_fail`: make the next GitHub request or download fail: `network` or `verify`.
     * - `cb2_check` (true): forget the last check and Later, so GitHub is asked again now.
     * - `cb2_continue` (`demo` or `empty`): show Continue watching from this build's own made-up
     *   list (DebugContinueProvider) instead of CB²'s, which doesn't offer one yet.
     */
    fun debugExtras(context: Context, intent: Intent): Boolean {
        if (!debuggable(context)) return false
        val keys = listOf("cb2_api" to DEBUG_API, "cb2_version" to DEBUG_VERSION, "cb2_missing" to DEBUG_MISSING, "cb2_fail" to DEBUG_FAIL,
            "cb2_continue" to DEBUG_CONTINUE)
        var any = false
        val edit = prefs(context).edit()
        for ((extra, pref) in keys) {
            if (!intent.hasExtra(extra)) continue
            any = true
            val value = intent.getStringExtra(extra).orEmpty()
            if (value.isEmpty()) edit.remove(pref) else edit.putString(pref, value)
        }
        if (intent.hasExtra("cb2_api") || intent.getStringExtra("cb2_check") == "true") {
            any = true
            edit.remove(CHECKED).remove(VERSION).remove(APK).remove(SNOOZED)
        }
        edit.apply()
        if (any) Log.i(TAG, "debug overrides: " + prefs(context).all.filterKeys { it.startsWith("debug-") })
        return any
    }

    /** Debug builds: the version to pretend CB² has, or null. */
    fun debugVersion(context: Context): String? =
        prefs(context).getString(DEBUG_VERSION, null)?.takeIf { debuggable(context) }

    /** Debug builds: the made-up Continue watching list to show (`demo` or `empty`), or null. */
    fun debugContinue(context: Context): Uri? {
        val mode = prefs(context).getString(DEBUG_CONTINUE, null)?.takeIf { it.isNotEmpty() && debuggable(context) } ?: return null
        return Uri.parse("content://com.commercialbreakbreak.launcher.debug/continue/$mode")
    }

    /** Debug builds: pretend CB² isn't installed. */
    fun debugMissing(context: Context): Boolean =
        debuggable(context) && prefs(context).getString(DEBUG_MISSING, null) == "true"

    /** Debug builds: an install or update replaced CB², so stop pretending it's missing or another version. */
    fun debugInstalled(context: Context) {
        prefs(context).edit().remove(DEBUG_MISSING).remove(DEBUG_VERSION).apply()
    }

    /** Debug builds: true (once) if the next request should fail with [kind] (`network` or `verify`). */
    fun debugFail(context: Context, kind: String): Boolean {
        if (!debuggable(context) || prefs(context).getString(DEBUG_FAIL, null) != kind) return false
        prefs(context).edit().remove(DEBUG_FAIL).apply()
        Log.i(TAG, "debug: failing with $kind")
        return true
    }
}
