package com.commercialbreakbreak.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Updates from the project's GitHub releases. As the app opens it asks GitHub, at most once a day,
 * for the latest release ([checkDaily]); a newer one is offered in a small bar ([prompt]) that
 * doesn't get in the way, and [UpdateActivity] downloads and installs it. With it the app fetches its
 * remote config ([RemoteConfig], from the same repo). Those two requests are the app's only network
 * calls of its own; nothing is sent but the requests themselves.
 *
 * A release is tagged v<version> (v0.5.0) and has the APK as an asset named
 * commercial-break-break-v<version>.apk. Versions compare by their numbers, so the tag v0.4.0 is the
 * same version as versionName "0.4".
 *
 * Beta versions are GitHub pre-releases. GitHub's "latest release" never is one, so only those who
 * turn on "Get beta versions" ([beta], in the update window) are offered them: their check reads the
 * list of releases and takes the newest version, pre-release or not ([newest]).
 */
object Updates {

    /** A release: its version (without the "v") and its APK's download address; [beta] for a pre-release. */
    class Release(val version: String, val apkUrl: String, val beta: Boolean = false)

    private const val REPO = "sirkuttin/commercial-break-break"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"
    /** Every release, newest first, pre-releases too (for [beta]). */
    private const val LIST = "https://api.github.com/repos/$REPO/releases?per_page=20"
    /** Where the release APKs are downloaded from (GitHub then redirects to its file storage). */
    private const val DOWNLOADS = "https://github.com/$REPO/releases/download/"
    private const val DAY = 24 * 60 * 60 * 1000L

    // Preferences ("updates").
    private const val CHECKED = "checked" // when GitHub was last asked (ms)
    private const val VERSION = "version" // the latest release's version then
    private const val APK = "apk" // and its APK's address
    private const val SNOOZED = "snoozed" // "Later": not offered again until then (ms)
    private const val TOLD = "told" // the version a TV service last mentioned (see onOpen)
    private const val CONFIG_CHECKED = "config-checked" // when the remote config was last asked for (ms)
    private const val ASKED = "asked" // when "Please update" (the config's minimum version) last showed (ms)
    private const val ASKED_FOR = "asked-for" // and the minimum version it was for
    private const val HOUR = 60 * 60 * 1000L
    private const val BETA = "beta" // "Get beta versions" (off by default)
    private const val FOUND_BETA = "found-beta" // the release found last is a pre-release
    /** Debug builds only: another releases API address, for testing (see UpdateActivity). */
    const val API_OVERRIDE = "api"

    private const val PROMPT = "update-prompt"

    fun prefs(context: Context) = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

    private fun debuggable(context: Context) = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    private fun api(context: Context): String =
        prefs(context).getString(API_OVERRIDE, null)?.takeIf { it.isNotEmpty() && debuggable(context) } ?: API

    /** What the check asks: the latest release, or with [beta] the list (a test server is asked as it is). */
    private fun checkUrl(context: Context): String = api(context).let { if (it == API && beta(context)) LIST else it }

    /** "Get beta versions": also offer pre-releases. */
    fun beta(context: Context) = prefs(context).getBoolean(BETA, false)

    /** Turns beta versions on or off; what the last check found is forgotten, so the next one asks again. */
    fun setBeta(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(BETA, on).remove(CHECKED).remove(VERSION).remove(APK).remove(FOUND_BETA).remove(SNOOZED).apply()
    }

    /**
     * Where an APK may be downloaded from: this repo's release downloads on GitHub (or, in a debug
     * build pointed at a test server, that server).
     */
    fun downloads(context: Context): String {
        val api = api(context)
        if (api == API) return DOWNLOADS
        return URL(api).let { "${it.protocol}://${it.authority}/" }
    }

    /** The installed version (versionName). */
    fun installed(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"

    /** A version's numbers ("0.4.1" or "v0.4.1"), or null if it isn't one. */
    private fun numbers(version: String): List<Int>? =
        version.removePrefix("v").split('.').map { it.toIntOrNull() ?: return null }

    /** True if [version] is later than [than]: compared number by number, missing numbers being 0. */
    fun isNewer(version: String, than: String): Boolean {
        val a = numbers(version) ?: return false
        val b = numbers(than) ?: return true
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /**
     * Asks GitHub for the latest release and remembers it. Null when offline, refused (GitHub allows
     * 60 requests an hour per address) or the release has no APK from the expected place. Blocks:
     * call it off the main thread.
     */
    fun fetch(context: Context): Release? {
        prefs(context).edit().putLong(CHECKED, System.currentTimeMillis()).apply()
        fetchConfig(context)
        val beta = beta(context)
        val release = runCatching {
            val connection = URL(checkUrl(context)).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
                newest(connection.inputStream.use { it.readBytes().decodeToString() }, downloads(context), beta)
            } finally {
                connection.disconnect()
            }
        }.getOrNull() ?: return null
        prefs(context).edit().putString(VERSION, release.version).putString(APK, release.apkUrl).putBoolean(FOUND_BETA, release.beta).apply()
        return release
    }

    /**
     * The newest release in GitHub's answer ([text]: one release, or a list of them) with an APK from
     * [downloads]; pre-releases only with [beta], drafts never. Null if there is none.
     */
    fun newest(text: String, downloads: String, beta: Boolean): Release? {
        val all = if (text.trimStart().startsWith("[")) {
            JSONArray(text).let { list -> (0 until list.length()).mapNotNull { list.optJSONObject(it) } }
        } else {
            listOf(JSONObject(text))
        }
        return all.filter { !it.optBoolean("draft") && (beta || !it.optBoolean("prerelease")) }
            .mapNotNull { release(it, downloads) }
            .fold(null as Release?) { best, next -> if (best == null || isNewer(next.version, best.version)) next else best }
    }

    /** One release of GitHub's answer, if its tag is a version and it has the APK from [downloads]. */
    private fun release(json: JSONObject, downloads: String): Release? {
        val version = json.optString("tag_name").removePrefix("v")
        if (numbers(version) == null) return null
        val assets = json.optJSONArray("assets") ?: return null
        val name = "commercial-break-break-v$version.apk"
        val url = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
            .firstOrNull { it.optString("name") == name }?.optString("browser_download_url")
        return url?.takeIf { it.startsWith(downloads) }?.let { Release(version, it, json.optBoolean("prerelease")) }
    }

    /** Asks for the remote config ([RemoteConfig]), with the update check. Blocks. */
    private fun fetchConfig(context: Context) {
        prefs(context).edit().putLong(CONFIG_CHECKED, System.currentTimeMillis()).apply()
        RemoteConfig.fetch(context)
    }

    /**
     * True if the remote config is due: a day since it was asked for, or an hour while the app has
     * none yet (what needs its values waits for it).
     */
    private fun configDue(context: Context): Boolean {
        val since = System.currentTimeMillis() - prefs(context).getLong(CONFIG_CHECKED, 0)
        val wait = if (RemoteConfig.get(context) === RemoteConfig.NONE) HOUR else DAY
        return since !in 0 until wait
    }

    /**
     * The config's minimum version: when this one is older, the update window opens with "Please
     * update" (at most once an hour; it can be closed, so the app is never locked out).
     */
    private fun askToUpdate(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed || RemoteConfig.mustUpdate(activity) == null) return
        val prefs = prefs(activity)
        val min = RemoteConfig.get(activity).minVersion
        // A new minimum asks again at once.
        if (System.currentTimeMillis() - prefs.getLong(ASKED, 0) in 0 until HOUR && prefs.getString(ASKED_FOR, null) == min) return
        Log.i("CB2Update", "below the remote config's minimum version $min: asking to update")
        asked(activity)
        checkNow(activity)
    }

    /** "Please update" has just been shown (by [askToUpdate], or in a check the user asked for). */
    fun asked(context: Context) {
        prefs(context).edit().putLong(ASKED, System.currentTimeMillis()).putString(ASKED_FOR, RemoteConfig.get(context).minVersion).apply()
    }

    /** The release found last, if it is newer than the installed version. */
    fun available(context: Context): Release? {
        val prefs = prefs(context)
        val version = prefs.getString(VERSION, null) ?: return null
        val apk = prefs.getString(APK, null) ?: return null
        return Release(version, apk, prefs.getBoolean(FOUND_BETA, false))
            .takeIf { isNewer(version, installed(context)) && apk.startsWith(downloads(context)) }
    }

    /** "Later": the update isn't offered again for a day (it can still be had from "Check for updates"). */
    fun later(context: Context) {
        prefs(context).edit().putLong(SNOOZED, System.currentTimeMillis() + DAY).apply()
    }

    /** Forgets the last check, so the next opening asks GitHub again (after the test server is changed). */
    fun forget(context: Context) {
        prefs(context).edit().remove(CHECKED).remove(VERSION).remove(APK).remove(SNOOZED).remove(TOLD).remove(FOUND_BETA).apply()
    }

    /**
     * As the app opens (the picker, or a service): offers a newer release, checking GitHub first if
     * it wasn't asked in the last day. The picker ([place] puts the bar in its layout) and phones
     * show the [prompt]; a TV service, where the remote drives the page, says once per version where
     * to update instead.
     */
    fun onOpen(activity: Activity, place: ((View) -> Unit)? = null) {
        val tv = Device.isTv(activity)
        askToUpdate(activity)
        checkDaily(activity) { release ->
            if (!tv || place != null) {
                prompt(activity, release, place)
            } else if (prefs(activity).getString(TOLD, null) != release.version) {
                prefs(activity).edit().putString(TOLD, release.version).apply()
                Toast.makeText(activity, "Commercial Break² v${release.version} is available. Hold Back to go to the picker and update.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun checkDaily(activity: Activity, offer: (Release) -> Unit) {
        val prefs = prefs(activity)
        fun offerIfAny() {
            if (activity.isFinishing || activity.isDestroyed) return
            if (System.currentTimeMillis() < prefs.getLong(SNOOZED, 0)) return
            val release = available(activity)
            if (release == null) {
                // Nothing to offer now (installed meanwhile, or beta versions turned off): a bar shown before goes.
                activity.findViewById<View>(android.R.id.content)?.findViewWithTag<View>(PROMPT)?.let { (it.parent as? ViewGroup)?.removeView(it) }
                return
            }
            offer(release)
        }
        val since = System.currentTimeMillis() - prefs.getLong(CHECKED, 0)
        val context = activity.applicationContext
        if (since in 0 until DAY) {
            offerIfAny()
            // The config on its own (none yet: it is asked for hourly until there is one).
            if (configDue(context)) Thread {
                fetchConfig(context)
                activity.runOnUiThread { askToUpdate(activity) }
            }.start()
            return
        }
        Thread {
            fetch(context)
            activity.runOnUiThread {
                offerIfAny()
                askToUpdate(activity)
            }
        }.start()
    }

    /**
     * "Update available: v0.5.0  [Update] [Later]": put in the activity's layout by [place] (the TV
     * picker, where D-pad Up from the cards reaches it; it doesn't take the focus), else over the
     * bottom of the screen (phones).
     */
    fun prompt(activity: Activity, release: Release, place: ((View) -> Unit)? = null) {
        val content = activity.findViewById<FrameLayout>(android.R.id.content) ?: return
        if (content.findViewWithTag<View>(PROMPT) != null) return
        val tv = Device.isTv(activity)
        fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()
        // In the picker ([place]) it is a flat bar across the screen above the tiles, in the picker's look.
        val placed = place != null
        val bar = LinearLayout(activity).apply {
            tag = PROMPT
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            if (placed) {
                setPadding(dp(14), 0, dp(6), 0)
                background = Look.rounded(Look.UPDATE_BAR, dp(8).toFloat())
            } else {
                setPadding(dp(20), dp(8), dp(8), dp(8))
                background = GradientDrawable().apply {
                    setColor(Color.argb(0xF0, 0x24, 0x24, 0x2E))
                    cornerRadius = dp(28).toFloat()
                }
                elevation = dp(6).toFloat()
            }
        }
        val text = TextView(activity).apply {
            text = "Update available: v${release.version}" + if (release.beta) " (beta)" else ""
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (placed) 16f else if (tv) 18f else 15f)
        }
        bar.addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(12) })
        fun close() = (bar.parent as? ViewGroup)?.removeView(bar)
        val update = {
            close()
            activity.startActivity(UpdateActivity.install(activity, release))
        }
        val snooze = {
            close()
            later(activity)
        }
        val gap = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) }
        if (place != null) {
            bar.addView(Look.button(activity, "Update", primary = true, height = 32, size = 16f, onClick = update))
            bar.addView(Look.button(activity, "Later", primary = false, height = 32, size = 16f, onClick = snooze), gap)
            return place(bar)
        }
        bar.addView(button(activity, "Update", tv, update))
        bar.addView(button(activity, "Later", tv, snooze), gap)
        val params = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM)
        params.setMargins(dp(16), dp(24), dp(16), dp(24))
        if (Build.VERSION.SDK_INT >= 30) {
            // Phones draw under the system bars (see PhoneScreen): keep above the navigation bar.
            bar.setOnApplyWindowInsetsListener { v, insets ->
                val bottom = insets.getInsets(WindowInsets.Type.systemBars()).bottom
                (v.layoutParams as FrameLayout.LayoutParams).bottomMargin = dp(24) + bottom
                v.requestLayout()
                insets
            }
        }
        content.addView(bar, params)
        bar.requestApplyInsets()
    }

    /** A pill button, white when focused (TV) or pressed. */
    fun button(context: Context, label: String, tv: Boolean, onClick: () -> Unit) = TextView(context).apply {
        val density = context.resources.displayMetrics.density
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (tv) 18f else 15f)
        gravity = Gravity.CENTER
        isFocusable = true
        isClickable = true
        setPadding((22 * density).toInt(), (10 * density).toInt(), (22 * density).toInt(), (10 * density).toInt())
        val idle = GradientDrawable().apply { setColor(Color.rgb(0x3A, 0x3A, 0x48)); cornerRadius = 24 * density }
        val lit = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = 24 * density }
        fun style(on: Boolean) {
            background = if (on) lit else idle
            setTextColor(if (on) Color.rgb(0x10, 0x10, 0x16) else Color.WHITE)
        }
        style(false)
        setOnFocusChangeListener { _, on -> style(on) }
        setOnClickListener { onClick() }
    }

    /** Opens [UpdateActivity] to check now (the picker's "Check for updates"). */
    fun checkNow(activity: Activity) {
        activity.startActivity(Intent(activity, UpdateActivity::class.java))
    }
}
