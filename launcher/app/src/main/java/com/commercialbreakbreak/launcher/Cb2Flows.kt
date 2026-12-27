package com.commercialbreakbreak.launcher

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.Log
import android.widget.Toast

/**
 * The home screen's Commercial Break² flows (home-screen spec section 7): installing it from the
 * Get Commercial Break² tile (7.1), its first-time setup and back home (7.1 steps 5 and 6; a
 * service tile before CB² is set up), updates in the message bar (7.3), CB² too old for the
 * agreement (7.4), and what each failure says (7.2); also the launcher's own update, offered in the
 * same bar (7.3, `Purpose.SELF`, GitHub is [LauncherUpdates]'). The downloading and installing itself is
 * [Cb2Installer]'s; GitHub is [Cb2Updates]'.
 *
 * [refresh] rebuilds the home screen, focusing the tile with the given key (if any).
 */
class Cb2Flows(
    private val activity: Activity,
    private val views: TileViews,
    private val bar: MessageBar,
    private val tiles: Cb2Tiles,
    private val refresh: (focus: String?) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private var resumed = false
    private var confirmShown = false // Android's install question was opened from here
    private var setupOpens: String? = null // the service to open once CB²'s setup is done
    private var setupAfterInstall = false // CB²'s setup runs because it was just installed
    private var release: Cb2Updates.Release? = null // the update being installed, for Try again
    private var troublePurpose: Cb2Installer.Purpose? = null // what the failure in the message bar is about

    /** Commercial Break²'s services list changed (the user's choice, or set_up): rebuild. */
    private val observer = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = refresh(null)
    }

    private val listener: () -> Unit = { changed() }

    init {
        Cb2Installer.listener = listener
    }

    /** The home screen is gone (a new one takes the installer's news). */
    fun destroy() {
        if (Cb2Installer.listener === listener) Cb2Installer.listener = null
    }

    /** The home screen shows: CB²'s services list is watched while it does. */
    fun start() {
        try {
            activity.contentResolver.registerContentObserver(Apps.SERVICES, true, observer)
        } catch (e: Exception) {
            Log.w(TAG, "Can't watch Commercial Break²'s services list", e)
        }
    }

    fun stop() {
        activity.contentResolver.unregisterContentObserver(observer)
    }

    /**
     * The home screen is back in front: carries on after the "install unknown apps" setting (if
     * it's now allowed), shows what the installer has to say, and asks GitHub if it's been a day.
     */
    fun resume() {
        resumed = true
        if (confirmShown) {
            confirmShown = false
            // Some Android versions say nothing when Back closes their question: don't wait forever.
            main.postDelayed({ Cb2Installer.giveUpWaiting() }, GIVE_UP)
        }
        resumeAfterPermission()
        changed()
        // Only for an installed CB² (the Get tile asks GitHub when it's pressed), on Android 8+.
        if (Build.VERSION.SDK_INT >= 26 && Apps.cb2Installed(activity)) {
            Cb2Updates.checkDaily(activity, { main.post(it) }) { if (resumed) refresh(null) }
        }
        // The launcher's own releases, whether or not CB² is installed.
        if (Build.VERSION.SDK_INT >= 26) {
            LauncherUpdates.checkDaily(activity, { main.post(it) }) { if (resumed) refresh(null) }
        }
    }

    fun pause() {
        resumed = false
    }

    // ---- The Get Commercial Break² tile (7.1) ------------------------------------------------

    /** The Get tile's small line and progress bar now (see [Cb2Tiles.get]). */
    fun getStatus(): Pair<String, Int?> {
        val state = Cb2Installer.state
        return when {
            Build.VERSION.SDK_INT < 26 -> "Needs Android 8 or newer" to null
            state is Cb2Installer.State.Downloading && state.purpose == Cb2Installer.Purpose.INSTALL ->
                ("Downloading…" + if (state.percent >= 0) " ${state.percent}%" else "") to state.percent
            state is Cb2Installer.State.Installing && state.purpose == Cb2Installer.Purpose.INSTALL -> "Installing…" to 100
            else -> "Ad-free streaming" to null
        }
    }

    /** Select on Get Commercial Break² (or Settings' Get Commercial Break²): starts the install. Nothing while one runs. */
    fun getSelected() {
        if (Build.VERSION.SDK_INT < 26) return failed(Cb2Installer.Purpose.INSTALL, Cb2Installer.Failure.OLD_ANDROID)
        if (Cb2Installer.busy) return
        begin(Cb2Installer.Purpose.INSTALL, null)
    }

    /**
     * Downloads and installs: first, if the TV doesn't let the launcher install apps yet, the panel
     * that says how (7.1 step 2), and the download starts by itself when the user comes back with
     * it allowed.
     */
    private fun begin(purpose: Cb2Installer.Purpose, release: Cb2Updates.Release?) {
        bar.hide(TROUBLE)
        this.release = release
        if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
            return permissionPanel(purpose, release)
        }
        Cb2Installer.start(activity, purpose, release)
    }

    /**
     * "Install Commercial Break²" (7.1 step 2): the TV only installs from its store unless the
     * launcher is allowed to; which switch to turn on, and where (Fire TV: under Developer options).
     */
    private fun permissionPanel(purpose: Cb2Installer.Purpose, release: Cb2Updates.Release?) {
        val name = activity.getString(R.string.app_name)
        val text = SpannableStringBuilder()
        if (fireTv()) {
            text.append("This TV only installs apps from the Amazon Appstore unless you allow others. Next: in Settings, " +
                "My Fire TV, Developer options, Install unknown apps, switch on ")
            text.append(name, StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.append(", then press Back. (No Developer options? In My Fire TV, About, press Select on the TV's name " +
                "seven times.) The download starts by itself.")
        } else {
            text.append("This TV only installs apps from the Play Store unless you allow others. Next: in the list that " +
                "opens, switch on ")
            text.append(name, StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.append(", then press Back. The download starts by itself.")
        }
        val title = when (purpose) {
            Cb2Installer.Purpose.UPDATE -> "Update Commercial Break²"
            Cb2Installer.Purpose.SELF -> "Update Commercial Break Launcher"
            Cb2Installer.Purpose.INSTALL -> "Install Commercial Break²"
        }
        SidePanel(activity).show(title, null, false, listOf(
            SidePanel.Item("Open the setting") { askPermission(purpose, release) },
            SidePanel.Item("Not now") {},
        ), text = text)
    }

    /**
     * Opens the TV's "install unknown apps" switch for the launcher, remembering to carry on when
     * the user comes back (kept in the preferences: some Android versions restart the app when the
     * switch is turned on). Where the TV has no such screen: Developer options (Fire TV), else its
     * security settings, else its settings.
     */
    private fun askPermission(purpose: Cb2Installer.Purpose, release: Cb2Updates.Release?) {
        prefs().edit()
            .putLong(ASKED_AT, System.currentTimeMillis())
            .putString(ASKED_FOR, purpose.name)
            .putString(ASKED_VERSION, release?.version)
            .putString(ASKED_APK, release?.apkUrl)
            .apply()
        val own = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
        val candidates = listOfNotNull(
            own.takeIf { !fireTv() },
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).takeIf { fireTv() },
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES),
            own,
            Intent(Settings.ACTION_SECURITY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (intent in candidates) {
            try {
                activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: ActivityNotFoundException) {
                Log.i(TAG, "No screen for $intent")
            } catch (e: SecurityException) {
                Log.i(TAG, "Not allowed to open $intent")
            }
        }
        prefs().edit().remove(ASKED_AT).apply()
        Toast.makeText(activity, "Can't open the TV's settings", Toast.LENGTH_LONG).show()
    }

    /** Back from the setting (within half an hour): the download starts if it's allowed now; if not, nothing. */
    private fun resumeAfterPermission() {
        val prefs = prefs()
        val at = prefs.getLong(ASKED_AT, 0)
        if (at == 0L) return
        prefs.edit().remove(ASKED_AT).apply()
        if (System.currentTimeMillis() - at !in 0 until HALF_HOUR) return
        if (Build.VERSION.SDK_INT < 26 || !activity.packageManager.canRequestPackageInstalls()) return
        val purpose = prefs.getString(ASKED_FOR, null)?.let { runCatching { Cb2Installer.Purpose.valueOf(it) }.getOrNull() }
            ?: Cb2Installer.Purpose.INSTALL
        val version = prefs.getString(ASKED_VERSION, null)
        val apk = prefs.getString(ASKED_APK, null)
        val release = if (version != null && apk != null) Cb2Updates.Release(version, apk) else null
        if (purpose == Cb2Installer.Purpose.INSTALL && Apps.cb2Installed(activity)) return
        this.release = release
        Cb2Installer.start(activity, purpose, release)
    }

    // ---- What the installer says ---------------------------------------------------------------

    /** The installer's state changed or it has news: the tile and bar follow; news only while in front. */
    private fun changed() {
        val (status, progress) = getStatus()
        tiles.status(status, progress)
        showUpdateProgress()
        if (resumed) Cb2Installer.takeOutcome()?.let { outcome(it) }
    }

    /** An update downloading (7.3 step 2): the bar says so with a progress bar and no buttons. */
    private fun showUpdateProgress() {
        val state = Cb2Installer.state
        val (text, percent) = when {
            state is Cb2Installer.State.Downloading && state.purpose != Cb2Installer.Purpose.INSTALL ->
                "Downloading ${appName(state.purpose)} ${state.version ?: ""}…".replace(" …", "…") to state.percent
            state is Cb2Installer.State.Installing && state.purpose != Cb2Installer.Purpose.INSTALL ->
                "Installing ${appName(state.purpose)} ${state.version ?: ""}…".replace(" …", "…") to 100
            else -> {
                bar.hide(PROGRESS)
                return
            }
        }
        val current = bar.current
        if (current?.key == PROGRESS && current.text == text) {
            bar.progress(percent.coerceAtLeast(0))
        } else {
            bar.show(MessageBar.Message(MessageBar.Kind.NORMAL, R.drawable.ic_download, text, progress = percent.coerceAtLeast(0), key = PROGRESS))
        }
    }

    private fun outcome(outcome: Cb2Installer.Outcome) {
        val install = outcome.purpose == Cb2Installer.Purpose.INSTALL
        when (outcome) {
            is Cb2Installer.Outcome.Confirm -> {
                val confirm = Cb2Installer.confirmIntent(activity, outcome)
                if (confirm == null) {
                    Cb2Installer.giveUpWaiting()
                    return failed(outcome.purpose, Cb2Installer.Failure.REFUSED)
                }
                try {
                    activity.startActivity(confirm)
                    confirmShown = true
                } catch (e: Exception) {
                    Log.w(TAG, "Can't show Android's install question", e)
                    Cb2Installer.giveUpWaiting()
                    failed(outcome.purpose, Cb2Installer.Failure.REFUSED)
                }
            }
            is Cb2Installer.Outcome.Done -> {
                bar.hide(TROUBLE)
                if (outcome.purpose == Cb2Installer.Purpose.SELF) {
                    // Usually never seen: installing the launcher ends this very app.
                    bar.hide(LAUNCHER_UPDATE)
                    refresh(null)
                    return toast("Commercial Break Launcher is up to date.")
                }
                Cb2Updates.debugInstalled(activity)
                if (install) {
                    refresh(null)
                    setupAfterInstall()
                } else {
                    bar.hide(UPDATE)
                    refresh(null)
                    toast("Commercial Break² is up to date.")
                }
            }
            is Cb2Installer.Outcome.Cancelled -> {
                if (install) {
                    toast("Install cancelled. Select Get Commercial Break² to try again.")
                } else if (outcome.purpose == Cb2Installer.Purpose.SELF) {
                    LauncherUpdates.later(activity)
                    bar.hide(LAUNCHER_UPDATE)
                    toast("Update cancelled. It'll ask again tomorrow.")
                } else {
                    Cb2Updates.later(activity)
                    bar.hide(UPDATE)
                    toast("Update cancelled. It'll ask again tomorrow.")
                }
            }
            is Cb2Installer.Outcome.Failed -> failed(outcome.purpose, outcome.failure)
        }
    }

    /**
     * A failure in the message bar (trouble, 7.2), with its one button: Try again, Open settings
     * (the "install unknown apps" switch), Uninstall (Android's own prompt; Commercial Break²'s
     * sign-ins go with it, so only ever on the user's say), or Close.
     */
    private fun failed(purpose: Cb2Installer.Purpose, failure: Cb2Installer.Failure) {
        troublePurpose = purpose
        val retry = release.takeIf { purpose != Cb2Installer.Purpose.INSTALL }
        val button: Pair<String, () -> Unit> = when (failure.button) {
            "Try again" -> "Try again" to { begin(purpose, retry) }
            "Open settings" -> "Open settings" to {
                bar.hide(TROUBLE)
                askPermission(purpose, retry)
            }
            "Uninstall" -> "Uninstall" to {
                bar.hide(TROUBLE)
                views.launch(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", Apps.CB2, null)), "Uninstall")
            }
            else -> "Close" to { bar.hide(TROUBLE) }
        }
        bar.show(MessageBar.Message(MessageBar.Kind.TROUBLE, R.drawable.ic_error, failure.text(purpose), buttons = listOf(button), key = TROUBLE))
    }

    // ---- Commercial Break²'s setup (7.1 steps 5 and 6) -------------------------------------

    /** Just installed: CB²'s welcome and service choice, then back here; a CB² without it opens its picker. */
    private fun setupAfterInstall() {
        if (startSetup(open = null)) {
            setupAfterInstall = true
            return
        }
        Apps.cb2Picker(activity)?.let { views.launch(it, "Commercial Break²") }
    }

    /**
     * Select on a Commercial Break² service ([tile]). Before CB² is set up (it has the agreement
     * and says set_up = 0), its setup runs first and the service opens after it if it was chosen;
     * a CB² that can't set up this way opens its picker instead. Otherwise the service opens.
     * CB²'s state is read now, not when the tile was made (the tiles aren't rebuilt when only
     * set_up changes).
     */
    fun serviceSelected(tile: Tile) {
        val cb2 = Apps.cb2(activity)
        if (!cb2.installed || !cb2.agreed || cb2.setUp) return views.launch(tile.intent, tile.label)
        if (startSetup(open = tile.key)) return
        views.launch(Apps.cb2Picker(activity) ?: tile.intent, tile.label)
    }

    private fun startSetup(open: String?): Boolean {
        val setup = Apps.cb2Setup(activity) ?: return false
        return try {
            @Suppress("DEPRECATION") // Activity Result APIs are AndroidX; plain views here
            activity.startActivityForResult(setup, REQUEST_SETUP)
            setupOpens = open
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to start Commercial Break²'s setup", e)
            false
        }
    }

    /**
     * CB²'s setup ended (from [HomeActivity.onActivityResult]); true if it was this. Done: the
     * chosen services are in Favorites (the home screen adds them), the first one focused, and
     * the toast of 7.1 step 6; the service that was selected opens if it was chosen. Back: after an
     * install, says how to come back to it.
     */
    fun setupResult(request: Int, result: Int): Boolean {
        if (request != REQUEST_SETUP) return false
        val open = setupOpens
        val afterInstall = setupAfterInstall
        setupOpens = null
        setupAfterInstall = false
        val cb2 = Apps.cb2(activity)
        if (result == Activity.RESULT_OK) {
            val chosen = cb2.chosen.map { it.key }
            refresh(if (open != null && open in chosen) open else chosen.firstOrNull())
            toast("Done. Your Commercial Break² services are in Favorites.")
            cb2.chosen.firstOrNull { it.key == open }?.let { views.launch(it.intent, it.label) }
        } else {
            refresh(null)
            if (afterInstall) toast("Commercial Break² is installed. Select one of its services to choose the ones you use.")
        }
        return true
    }

    // ---- Updates (7.3) and too old (7.4) ----------------------------------------------------

    /**
     * The update bar, after each rebuild: "Commercial Break² 0.9.2 is available." (or, for a CB²
     * from before the agreement, "This Commercial Break² (0.9.0) is older than the launcher
     * needs.") with Update and Later, while GitHub's latest release is newer than the installed
     * CB² and Later wasn't pressed in the last day. It goes when CB² is updated (by itself or
     * here). It never replaces another message (a failure, No internet), and leaves a developer's
     * own build of CB² alone.
     */
    fun updateBar(cb2: Apps.Cb2) {
        dropStaleTrouble(cb2)
        if (updating()) return
        cb2UpdateBar(cb2)
        launcherUpdateBar()
    }

    private fun cb2UpdateBar(cb2: Apps.Cb2) {
        val release = Cb2Updates.available(activity, cb2.version)
        val developers = cb2.debuggable && Cb2Updates.debugVersion(activity) == null
        if (!cb2.installed || Build.VERSION.SDK_INT < 26 || developers || release == null) {
            bar.hide(UPDATE)
            return
        }
        val current = bar.current
        if (current != null && current.key != UPDATE) return
        val text = if (cb2.agreed) "Commercial Break² ${release.version} is available."
            else "This Commercial Break² (${cb2.version}) is older than the launcher needs."
        if (current?.text == text) return
        bar.show(MessageBar.Message(MessageBar.Kind.NORMAL, if (cb2.agreed) R.drawable.ic_download else R.drawable.ic_info, text,
            buttons = listOf(
                "Update" to { begin(Cb2Installer.Purpose.UPDATE, release) },
                "Later" to {
                    Cb2Updates.later(activity)
                    bar.hide(UPDATE)
                    toast("OK. It'll ask again tomorrow.")
                    refresh(null) // the launcher's own update may be next
                },
            ), key = UPDATE))
    }

    /**
     * The launcher's own update (7.3): "Commercial Break Launcher 0.9.1 is available." with Update
     * and Later, while GitHub's latest release is newer than this launcher and Later wasn't
     * pressed in the last day. Like CB²'s it never replaces another message (CB²'s update goes
     * first; this one shows once that one is dealt with).
     */
    private fun launcherUpdateBar() {
        val release = LauncherUpdates.available(activity)
        if (Build.VERSION.SDK_INT < 26 || release == null) {
            bar.hide(LAUNCHER_UPDATE)
            return
        }
        val current = bar.current
        if (current != null && current.key != LAUNCHER_UPDATE) return
        val text = "Commercial Break Launcher ${release.version} is available."
        if (current?.text == text) return
        bar.show(MessageBar.Message(MessageBar.Kind.NORMAL, R.drawable.ic_download, text,
            buttons = listOf(
                "Update" to { begin(Cb2Installer.Purpose.SELF, release) },
                "Later" to {
                    LauncherUpdates.later(activity)
                    bar.hide(LAUNCHER_UPDATE)
                    toast("OK. It'll ask again tomorrow.")
                },
            ), key = LAUNCHER_UPDATE))
    }

    /**
     * Takes a failure off the message bar once what it was about is over, so it doesn't sit there
     * until the launcher restarts: a failed install after Commercial Break² got installed some other
     * way (the Play Store, or a developer turning the test extras off), a failed update after the
     * update is no longer on offer. The ones that still apply keep their button.
     */
    private fun dropStaleTrouble(cb2: Apps.Cb2) {
        if (bar.current?.key != TROUBLE) return
        val over = when (troublePurpose) {
            Cb2Installer.Purpose.INSTALL -> cb2.installed
            Cb2Installer.Purpose.UPDATE -> !cb2.installed || Cb2Updates.available(activity, cb2.version) == null
            Cb2Installer.Purpose.SELF -> LauncherUpdates.available(activity) == null
            null -> false
        }
        if (over) bar.hide(TROUBLE)
    }

    // ---- Helpers --------------------------------------------------------------------------------

    /** An update (CB²'s or the launcher's) is downloading or installing: its progress owns the bar. */
    private fun updating(): Boolean = when (val state = Cb2Installer.state) {
        is Cb2Installer.State.Downloading -> state.purpose != Cb2Installer.Purpose.INSTALL
        is Cb2Installer.State.Installing -> state.purpose != Cb2Installer.Purpose.INSTALL
        else -> false
    }

    private fun appName(purpose: Cb2Installer.Purpose) =
        if (purpose == Cb2Installer.Purpose.SELF) "Commercial Break Launcher" else "Commercial Break²"

    private fun fireTv() = Build.MANUFACTURER.equals("Amazon", ignoreCase = true)

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()

    private fun prefs() = activity.getSharedPreferences("cb2-flows", Context.MODE_PRIVATE)

    companion object {
        /** Settings' Get Commercial Break²: the home screen starts the install (see HomeActivity.onNewIntent). */
        const val ACTION_GET_CB2 = "com.commercialbreakbreak.launcher.action.GET_CB2"
        const val REQUEST_SETUP = 21

        private const val TAG = "Cb2Flows"
        // The message bar's keys.
        private const val UPDATE = "cb2-update"
        private const val LAUNCHER_UPDATE = "launcher-update"
        private const val PROGRESS = "cb2-progress"
        private const val TROUBLE = "cb2-trouble"
        // Preferences: the "install unknown apps" setting was opened, to carry on after it.
        private const val ASKED_AT = "asked-at"
        private const val ASKED_FOR = "asked-for"
        private const val ASKED_VERSION = "asked-version"
        private const val ASKED_APK = "asked-apk"
        private const val HALF_HOUR = 30 * 60 * 1000L
        private const val GIVE_UP = 15_000L
    }
}
