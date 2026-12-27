package com.commercialbreakbreak.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.util.Log
import org.json.JSONObject
import java.net.URL

/**
 * The launcher's own releases on GitHub (home-screen spec 7.3, "the launcher updates itself"), the
 * counterpart of [Cb2Updates]: the latest release of `sirkuttin/commercial-break-launcher` is tagged
 * v<version> and has the APK as an asset named commercial-break-launcher-v<version>.apk. GitHub's
 * "latest" skips pre-releases and drafts, so a pre-release is the beta channel: nobody is offered it.
 * Versions compare by their numbers ([Cb2Updates.isNewer]).
 *
 * The home screen asks GitHub at most once a day ([checkDaily]); what it found is kept, and
 * [available] offers it while it's newer than the installed launcher. "Later" ([later]) hides the
 * offer for a day. Downloading and installing is [Cb2Installer]'s (purpose `SELF`).
 *
 * Debug builds only, for testing without a real release (docs/development.md): extras to the home
 * screen ([debugExtras]) point the check at another address, pretend the launcher is another
 * version, or ask again now.
 */
object LauncherUpdates {

    private const val REPO = "sirkuttin/commercial-break-launcher"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"
    /** Where the release APKs may come from (GitHub then redirects to its file storage). */
    private const val DOWNLOADS = "https://github.com/$REPO/releases/download/"
    private const val DAY = 24 * 60 * 60 * 1000L
    private const val TAG = "LauncherUpdates"

    // Preferences ("launcher-updates").
    private const val CHECKED = "checked" // when GitHub was last asked (ms)
    private const val VERSION = "version" // the latest release's version then
    private const val APK = "apk" // and its APK's address
    private const val SNOOZED = "snoozed" // "Later": not offered again until then (ms)
    private const val DEBUG_API = "debug-api"
    private const val DEBUG_VERSION = "debug-version"

    private fun prefs(context: Context) = context.getSharedPreferences("launcher-updates", Context.MODE_PRIVATE)

    fun debuggable(context: Context) = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    private fun api(context: Context): String =
        prefs(context).getString(DEBUG_API, null)?.takeIf { it.isNotEmpty() && debuggable(context) } ?: API

    /** Where the APK may be downloaded from: the repo's release downloads (or, in a debug build pointed at a test server, that server). */
    fun downloads(context: Context): String {
        val api = api(context)
        if (api == API) return DOWNLOADS
        return URL(api).let { "${it.protocol}://${it.authority}/" }
    }

    /** The installed launcher's versionName (debug builds can pretend another, see [debugExtras]). */
    fun installed(context: Context): String? =
        prefs(context).getString(DEBUG_VERSION, null)?.takeIf { it.isNotEmpty() && debuggable(context) }
            ?: try {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            } catch (e: Exception) {
                null
            }

    /**
     * Asks GitHub for the latest release and remembers it. Throws [Cb2Updates.NoRelease] when offline,
     * refused (GitHub allows 60 requests an hour per address) or the release has no APK from the
     * expected place. Blocks: call it off the main thread.
     */
    fun fetch(context: Context): Cb2Updates.Release {
        prefs(context).edit().putLong(CHECKED, System.currentTimeMillis()).apply()
        val text = Cb2Updates.get(api(context))
        val release = try {
            Cb2Updates.release(JSONObject(text), downloads(context), "commercial-break-launcher-v")
        } catch (e: Exception) {
            Log.w(TAG, "GitHub's answer isn't a release", e)
            null
        } ?: throw Cb2Updates.NoRelease(reached = true)
        prefs(context).edit().putString(VERSION, release.version).putString(APK, release.apkUrl).apply()
        return release
    }

    /** The release found last, whatever the installed version. */
    private fun latest(context: Context): Cb2Updates.Release? {
        val prefs = prefs(context)
        val version = prefs.getString(VERSION, null) ?: return null
        val apk = prefs.getString(APK, null)?.takeIf { it.startsWith(downloads(context)) } ?: return null
        return Cb2Updates.Release(version, apk)
    }

    /** The release found last, if it is newer than the installed launcher and not put off with Later. */
    fun available(context: Context): Cb2Updates.Release? {
        if (System.currentTimeMillis() < prefs(context).getLong(SNOOZED, 0)) return null
        return latest(context)?.takeIf { Cb2Updates.isNewer(it.version, installed(context)) }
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
     * builds); returns whether there were any. An empty value turns one off:
     * - `launcher_api`: another releases address (a test server's "latest" JSON).
     * - `launcher_version`: pretend the installed launcher is this version.
     * - `launcher_check` (true): forget the last check and Later, so GitHub is asked again now.
     * A failed download or verification is forced with `cb2_fail` ([Cb2Updates.debugExtras]), which
     * the launcher's own update shares with CB²'s.
     */
    fun debugExtras(context: Context, intent: Intent): Boolean {
        if (!debuggable(context)) return false
        var any = false
        val edit = prefs(context).edit()
        for ((extra, pref) in listOf("launcher_api" to DEBUG_API, "launcher_version" to DEBUG_VERSION)) {
            if (!intent.hasExtra(extra)) continue
            any = true
            val value = intent.getStringExtra(extra).orEmpty()
            if (value.isEmpty()) edit.remove(pref) else edit.putString(pref, value)
        }
        if (intent.hasExtra("launcher_api") || intent.getStringExtra("launcher_check") == "true") {
            any = true
            edit.remove(CHECKED).remove(VERSION).remove(APK).remove(SNOOZED)
        }
        edit.apply()
        if (any) Log.i(TAG, "debug overrides: " + prefs(context).all.filterKeys { it.startsWith("debug-") })
        return any
    }
}
