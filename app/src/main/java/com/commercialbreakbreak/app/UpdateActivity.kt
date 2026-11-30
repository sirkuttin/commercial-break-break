package com.commercialbreakbreak.app

import android.app.Activity
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks for, downloads and installs an update (see [Updates]), in a small window over whatever is
 * showing. Opened by the update bar's "Update" (straight to the download), or to check now by the
 * picker's "Check for updates" and the phone icons' "Check for updates" shortcut.
 *
 * The APK must come from the release downloads of this app's repo, be this app, and be signed with
 * this app's key (Android refuses any other key anyway); it is installed with PackageInstaller,
 * which first needs the user to allow this app to install apps ("install unknown apps").
 *
 * Debug builds can be pointed at a test server instead of GitHub:
 * `adb shell am start -n com.commercialbreakbreak.app/.UpdateActivity --es api http://localhost:8765/latest`
 * (an empty value goes back to GitHub).
 */
class UpdateActivity : Activity() {

    private lateinit var message: TextView
    private lateinit var progress: ProgressBar
    private lateinit var buttons: LinearLayout
    /** "Get beta versions" (see [showBeta]): only while checking, not while downloading. */
    private lateinit var betaRow: LinearLayout
    private lateinit var gamepad: Gamepad
    /** The controller guide (TVs only; see ButtonHints). */
    private var hints: ButtonHints? = null
    private var replaying = false // a key made from controller input is being handled (see replay)
    private var tv = true
    private var release: Updates.Release? = null
    /** Waiting for the user to come back from the "install unknown apps" setting. */
    private var askedPermission = false
    @Volatile private var cancelled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tv = Device.isTv(this)
        // Arrows made from the controller's D-pad or stick move the focus here (see Gamepad.moveFocus).
        gamepad = Gamepad(null) { replay(it) }
        setFinishOnTouchOutside(false)
        val density = resources.displayMetrics.density
        message = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (tv) 20f else 16f)
        }
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }
        buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        betaRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (28 * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.rgb(0x1C, 0x1C, 0x24))
                cornerRadius = 16 * density
            }
            addView(message)
            addView(progress, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = (16 * density).toInt() })
            addView(buttons, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = (24 * density).toInt() })
            addView(betaRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = (24 * density).toInt() })
        }
        val width = (minOf(560, (resources.configuration.screenWidthDp * 0.9).toInt()) * density).toInt()
        if (tv) {
            // A TV: the window fills the screen (still dimming what is behind), the box in its middle,
            // so the controller guide can show at the side (see ButtonHints).
            val hints = ButtonHints(this) { dispatchKeyEvent(it) }.apply {
                controllerSettings = { startActivity(ControllerSettings.intent(this@UpdateActivity)) }
                setScreen(ButtonHints.updateScreen())
            }
            this.hints = hints
            setContentView(FrameLayout(this).apply {
                addView(box, FrameLayout.LayoutParams(width, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
                addView(hints, ButtonHints.overlayParams())
            })
            window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        } else {
            setContentView(box)
            window.setLayout(width, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        window.setBackgroundDrawable(GradientDrawable().apply { setColor(Color.TRANSPARENT) })

        if (intent.action == INSTALLED) return installed(intent)
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 && intent.hasExtra(Updates.API_OVERRIDE)) {
            Updates.prefs(this).edit().putString(Updates.API_OVERRIDE, intent.getStringExtra(Updates.API_OVERRIDE)).apply()
            Updates.forget(this)
        }
        val version = intent.getStringExtra(VERSION)
        val url = intent.getStringExtra(URL_EXTRA)
        if (version != null && url != null) {
            release = Updates.Release(version, url)
            update()
        } else {
            check()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == INSTALLED) installed(intent)
    }

    override fun onResume() {
        super.onResume()
        // Back from the "install unknown apps" setting.
        if (askedPermission) {
            askedPermission = false
            update()
        }
    }

    /**
     * "Get beta versions: Off/On" under the window's buttons (D-pad Down reaches it): pre-releases
     * are offered too while it is on (see [Updates.beta]); changing it checks again at once.
     */
    private fun showBeta() {
        betaRow.removeAllViews()
        val on = Updates.beta(this)
        betaRow.addView(Updates.button(this, "Get beta versions: " + if (on) "On" else "Off", tv) {
            Updates.setBeta(this, !on)
            check()
            betaRow.getChildAt(0)?.requestFocus()
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        betaRow.addView(TextView(this).apply {
            text = "Beta versions come out before everyone gets them, to try new things first. They may have problems."
            setTextColor(Color.rgb(0x9A, 0x9A, 0xA8))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (tv) 14f else 13f)
            setPadding(0, (8 * resources.displayMetrics.density).toInt(), 0, 0)
        })
        betaRow.visibility = View.VISIBLE
    }

    /** Asks GitHub now, whatever the daily check last found. */
    private fun check() {
        show("Checking for updates…")
        showBeta()
        Thread {
            val found = Updates.fetch(applicationContext)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val installed = Updates.installed(this)
                // The remote config's minimum version (see RemoteConfig.mustUpdate): said first.
                val required = RemoteConfig.mustUpdate(this)?.let { note ->
                    Updates.asked(this) // not asked again by itself for an hour
                    "Please update: this version of Commercial Break² is too old to work properly." +
                        (if (note.isNotBlank()) " $note" else "") + "\n\n"
                }.orEmpty()
                when {
                    found == null -> show(required + "Couldn't check for updates. Check the connection and try again later.", "OK" to ::finish)
                    !Updates.isNewer(found.version, installed) -> show(
                        if (required.isNotEmpty()) required + "The new version isn't out yet. Try again later." else "Commercial Break² is up to date (v$installed).",
                        "OK" to ::finish,
                    )
                    else -> {
                        release = found
                        val beta = if (found.beta) " (beta)" else ""
                        show(required + "Update available: v${found.version}$beta (installed: v$installed).", "Update" to ::update, (if (required.isNotEmpty()) "Not now" else "Later") to {
                            Updates.later(this)
                            finish()
                        })
                    }
                }
            }
        }.start()
    }

    /** Downloads and installs [release], once the user allows this app to install apps. */
    private fun update() {
        val release = release ?: return finish()
        betaRow.visibility = View.GONE
        if (!packageManager.canRequestPackageInstalls()) {
            // TVs show the list of apps rather than this app's own switch, and some Android versions close
            // the app when the switch is turned on, so the message says what to do either way.
            show("To update, allow Commercial Break² to install apps (\"Install unknown apps\") on the next screen, then press Back. " +
                "If the app closes, open it again and choose Update once more.",
                "Open settings" to ::openPermission, "Cancel" to ::finish)
            return
        }
        cancelled = false
        show("Downloading v${release.version}…", "Cancel" to {
            cancelled = true
            finish()
        })
        progress.isIndeterminate = true
        progress.visibility = View.VISIBLE
        Thread {
            val result = runCatching { download(release) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess { install(it) }.onFailure {
                    Log.w(TAG, "update failed", it)
                    show(it.message ?: "The update couldn't be downloaded.", "OK" to ::finish)
                }
            }
        }.start()
    }

    private fun openPermission() {
        askedPermission = true
        val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
        try {
            startActivity(settings)
        } catch (e: ActivityNotFoundException) {
            // Some TVs have no such screen of their own: the security settings list it instead.
            try {
                startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            } catch (e: ActivityNotFoundException) {
                askedPermission = false
                show("Allow Commercial Break² to install unknown apps in the system settings (Apps, or Security), then try again.", "OK" to ::finish)
            }
        }
    }

    /** Downloads the APK into the cache and checks it is a newer build of this app, signed with its key. */
    private fun download(release: Updates.Release): File {
        if (!release.apkUrl.startsWith(Updates.downloads(this))) error("The update isn't from Commercial Break²'s releases.")
        val file = File(cacheDir, "update.apk")
        val connection = URL(release.apkUrl).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            if (connection.responseCode != HttpURLConnection.HTTP_OK) error("The update couldn't be downloaded (${connection.responseCode}).")
            val total = connection.contentLengthLong
            var done = 0L
            var shown = -1
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (cancelled) error("Cancelled")
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        val percent = if (total > 0) (done * 100 / total).toInt() else -1
                        if (percent != shown) {
                            shown = percent
                            runOnUiThread {
                                progress.isIndeterminate = percent < 0
                                if (percent >= 0) progress.progress = percent
                                message.text = "Downloading v${release.version}…" + if (percent >= 0) " $percent%" else ""
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            file.delete()
            throw if (e is IllegalStateException) e else IllegalStateException("The update couldn't be downloaded. Check the connection and try again.", e)
        } finally {
            connection.disconnect()
        }
        val archive = packageManager.getPackageArchiveInfo(file.path, signingFlag())
        val ours = packageManager.getPackageInfo(packageName, signingFlag())
        val problem = when {
            archive == null || archive.packageName != packageName -> "The download isn't Commercial Break²."
            archive.longVersion() < ours.longVersion() -> "The download is an older version."
            signers(archive).let { it.isNotEmpty() && it != signers(ours) } -> "The download isn't signed with Commercial Break²'s key."
            else -> return file
        }
        file.delete()
        error(problem)
    }

    /** Hands the APK to PackageInstaller; the result comes back to [installed]. */
    private fun install(file: File) {
        show("Installing…")
        try {
            val installer = packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(packageName)
                setSize(file.length())
                // Android 12+ lets an app update itself without asking again (the user chose Update).
                if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { output ->
                    file.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                val status = Intent(this, UpdateActivity::class.java).setAction(INSTALLED)
                val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                session.commit(PendingIntent.getActivity(this, 0, status, PendingIntent.FLAG_UPDATE_CURRENT or mutable).intentSender)
            }
        } catch (e: Exception) {
            Log.w(TAG, "install failed", e)
            show("The update couldn't be installed.", "OK" to ::finish)
        } finally {
            file.delete()
        }
    }

    /** PackageInstaller's answer. On success Android replaces the app, closing it. */
    private fun installed(result: Intent) {
        when (val status = result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // The system's "update this app?" confirmation.
                @Suppress("DEPRECATION") // the typed getParcelableExtra is API 33
                val confirm = result.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                // Only PackageInstaller can send this (the activity isn't exported in release builds); even so,
                // open nothing but the installer's confirmation.
                if (confirm?.action == CONFIRM_INSTALL && confirm.component?.packageName != packageName) {
                    confirm.removeFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
                    startActivity(confirm)
                } else {
                    show("The update couldn't be installed.", "OK" to ::finish)
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                show("Updated.", "OK" to ::finish)
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                show("The update was cancelled.", "OK" to ::finish)
            }
            else -> {
                Log.w(TAG, "install status $status: ${result.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                show("The update couldn't be installed.", "OK" to ::finish)
            }
        }
    }

    @Suppress("DEPRECATION") // GET_SIGNATURES before API 28
    private fun signingFlag() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    /** The package's signing certificates (empty if Android didn't say: it checks them when installing). */
    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
        } else {
            info.signatures
        }
        return signatures.orEmpty().map { it.toCharsString() }.toSet()
    }

    @Suppress("DEPRECATION") // versionCode before API 28
    private fun PackageInfo.longVersion(): Long = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()

    /** Shows [text] and the given buttons (label to action); the first button gets the focus. */
    private fun show(text: String, vararg actions: Pair<String, () -> Unit>) {
        message.text = text
        progress.visibility = View.GONE
        buttons.removeAllViews()
        val density = resources.displayMetrics.density
        actions.forEachIndexed { i, (label, action) ->
            buttons.addView(Updates.button(this, label, tv) { action() },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { if (i > 0) marginStart = (12 * density).toInt() })
        }
        buttons.getChildAt(0)?.requestFocus()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // The system's own key for a D-pad push the hat already made (see Gamepad.duplicate).
        if (!replaying && gamepad.duplicate(event)) return true
        // The controller guide first (a TV); keys made from the controller's are not the remote's.
        if (!replaying && hints?.onKey(event) == true) return true
        gamepad.translate(event)?.let { return replay(it) }
        return super.dispatchKeyEvent(event)
    }

    /**
     * Handles a key made from controller input (a button, or the D-pad or stick, see Gamepad): not
     * taken for the remote's by the guide; arrows nothing took move the focus.
     */
    private fun replay(event: KeyEvent): Boolean {
        replaying = true
        try {
            return dispatchKeyEvent(event) || Gamepad.moveFocus(this, event)
        } finally {
            replaying = false
        }
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        hints?.onMotion(event) == true || gamepad.onMotion(event) || super.dispatchGenericMotionEvent(event)

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) gamepad.release()
    }

    override fun onDestroy() {
        cancelled = true
        super.onDestroy()
    }

    companion object {
        private const val TAG = "CB2Update"
        private const val VERSION = "version"
        private const val URL_EXTRA = "url"
        private const val INSTALLED = "com.commercialbreakbreak.app.UPDATE_INSTALLED"
        /** PackageInstaller.ACTION_CONFIRM_INSTALL (a system API). */
        private const val CONFIRM_INSTALL = "android.content.pm.action.CONFIRM_INSTALL"

        /** Opens the activity to download and install [release] straight away. */
        fun install(context: Context, release: Updates.Release): Intent =
            Intent(context, UpdateActivity::class.java).putExtra(VERSION, release.version).putExtra(URL_EXTRA, release.apkUrl)
    }
}
