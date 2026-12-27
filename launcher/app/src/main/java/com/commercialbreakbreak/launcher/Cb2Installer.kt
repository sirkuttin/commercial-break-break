package com.commercialbreakbreak.launcher

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Downloads Commercial Break² from its GitHub releases ([Cb2Updates]) and installs it, for the
 * Get Commercial Break² tile (home-screen spec 7.1) and the update bar (7.3). The approach is
 * CB²'s own updater's (its UpdateActivity.kt), copied:
 * - the APK must come from the repo's release downloads ([Cb2Updates.downloads]), over HTTPS;
 * - once downloaded it must be Commercial Break² (package `com.commercialbreakbreak.app`), signed
 *   with CB²'s release key ([CB2_CERT]), and not older than the installed one;
 * - it's installed with PackageInstaller, which needs the user to let the launcher install apps
 *   ("install unknown apps", `REQUEST_INSTALL_PACKAGES`); Android then asks its own question
 *   ("Do you want to install this app?", or "...an update to this existing app?").
 *
 * The same machinery updates the launcher itself ([Purpose.SELF], from [LauncherUpdates]): the APK
 * must be `com.commercialbreakbreak.launcher` signed with the launcher's release key
 * ([LAUNCHER_CERT]; a debug build also accepts its own key, so a test server can serve it).
 * Installing replaces the running app, so Android ends it and the new version starts fresh.
 *
 * One download at a time, on a background thread. It lives here, not in the home screen, so it
 * carries on while the user opens other apps. The home screen listens ([listener]) and reads
 * [state] (for the tile's or the bar's progress) and [takeOutcome] (what happened: done,
 * cancelled, failed, or Android's question to show). Results from PackageInstaller come to
 * [StatusReceiver].
 */
object Cb2Installer {

    /** Why the download runs: the Get Commercial Break² tile, CB²'s update bar, or the launcher's own update. */
    enum class Purpose { INSTALL, UPDATE, SELF }

    /**
     * What went wrong, and the message bar's words and button (spec 7.2). [button] null: the bar
     * has only Close.
     */
    enum class Failure(val text: String, val button: String?) {
        OFFLINE("Couldn't reach GitHub to download Commercial Break². Check the TV's internet connection.", "Try again"),
        NO_RELEASE("GitHub has no Commercial Break² to download right now. Try again later.", "Try again"),
        BAD_DOWNLOAD("The download didn't check out, so it wasn't installed.", "Try again"),
        REFUSED("The TV didn't allow the install.", "Open settings"),
        NO_SPACE("The TV is out of space for Commercial Break². Free some space, then try again.", "Try again"),
        OTHER_COPY("Your Commercial Break² was installed from a different copy; uninstall it first.", "Uninstall"),
        OLD_ANDROID("Commercial Break² needs Android 8 or newer.", null),
        /** The launcher's own update, from a copy that isn't signed with the release key: Android would refuse it. */
        LAUNCHER_COPY("This copy of Commercial Break Launcher didn't come from a release, so it can't update itself.", null);

        /** The message for [purpose]: the launcher's own update says Commercial Break Launcher where the others say CB². */
        fun text(purpose: Purpose) = if (purpose == Purpose.SELF) text.replace("Commercial Break²", "Commercial Break Launcher") else text
    }

    /** What the installer is doing. */
    sealed class State {
        object Idle : State()
        /** [percent] is -1 until the size is known. [version] is null until GitHub said which. */
        class Downloading(val purpose: Purpose, val version: String?, val percent: Int) : State()
        /** Handed to Android; waiting for its question to be answered and the install to finish. */
        class Installing(val purpose: Purpose, val version: String?) : State()
    }

    /** What happened, for the home screen to show (once: see [takeOutcome]). */
    sealed class Outcome(val purpose: Purpose) {
        class Done(purpose: Purpose) : Outcome(purpose)
        /** Cancelled at Android's question. */
        class Cancelled(purpose: Purpose) : Outcome(purpose)
        class Failed(purpose: Purpose, val failure: Failure) : Outcome(purpose)
        /** Android's question, an activity the home screen starts (see [confirmIntent]). */
        class Confirm(purpose: Purpose, val intent: Intent) : Outcome(purpose)
    }

    /**
     * SHA-256 of Commercial Break²'s release signing certificate (CB²'s docs/development.md,
     * "Signing"): 8b:f1:b4:09:…:a9:a3.
     */
    private const val CB2_CERT = "8bf1b4095e4fa98f1930c6786a1559b192737b8784a5576d8bd0f084929ea9a3"
    /**
     * SHA-256 of the launcher's release signing certificate (docs/development.md, "Signing"):
     * d0:7d:7b:1d:...:57:1d:d9.
     */
    private const val LAUNCHER_CERT = "d07d7b1d52688bbb540a3a8d1a572f6f7f084340947529f28660641bd8571dd9"
    private const val TAG = "Cb2Installer"
    private const val EXTRA_PURPOSE = "purpose"
    /** PackageInstaller.ACTION_CONFIRM_INSTALL (a system API). */
    private const val CONFIRM_INSTALL = "android.content.pm.action.CONFIRM_INSTALL"

    private val main = Handler(Looper.getMainLooper())

    /** What it's doing now; changes are told to [listener], on the main thread. */
    @Volatile var state: State = State.Idle
        private set

    private var outcome: Outcome? = null

    /** Told (on the main thread) whenever [state] changes or there's an outcome to take. */
    var listener: (() -> Unit)? = null

    val busy: Boolean get() = state !is State.Idle

    /** What happened last, taken (so it's shown once), or null. */
    fun takeOutcome(): Outcome? = outcome.also { outcome = null }

    /** What is being installed: its package, the certificates it may be signed with, where it comes from, the cache file. */
    private class Target(val pkg: String, val certs: Set<String>, val downloads: String, val file: String)

    private fun target(context: Context, purpose: Purpose): Target =
        if (purpose == Purpose.SELF) {
            // A debug build also accepts its own key (a test server serves a build signed with the same debug key).
            val own = if (LauncherUpdates.debuggable(context)) ownCertificates(context) else emptySet()
            Target(context.packageName, setOf(LAUNCHER_CERT) + own, LauncherUpdates.downloads(context), "launcher.apk")
        } else {
            Target(Apps.CB2, setOf(CB2_CERT), Cb2Updates.downloads(context), "cb2.apk")
        }

    private fun ownCertificates(context: Context): Set<String> = try {
        certificates(context.packageManager.getPackageInfo(context.packageName, signingFlag()))
    } catch (e: PackageManager.NameNotFoundException) {
        emptySet()
    }

    /**
     * Downloads and installs [release] ([Cb2Updates.Release]; null: CB²'s latest, asked from GitHub
     * first; the launcher's own update always has one). Does nothing while a download runs. The caller checks first that the TV lets the
     * launcher install apps (Android 8+).
     */
    fun start(context: Context, purpose: Purpose, release: Cb2Updates.Release?) {
        if (busy) return
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT < 26) return finish(Outcome.Failed(purpose, Failure.OLD_ANDROID))
        if (purpose == Purpose.SELF && release == null) return finish(Outcome.Failed(purpose, Failure.NO_RELEASE))
        val target = target(app, purpose)
        set(State.Downloading(purpose, release?.version, -1))
        Thread {
            try {
                otherCopy(app, purpose, target)?.let { throw Problem(it) }
                val found = release ?: try {
                    Cb2Updates.fetch(app)
                } catch (e: Cb2Updates.NoRelease) {
                    throw Problem(if (e.reached) Failure.NO_RELEASE else Failure.OFFLINE)
                }
                set(State.Downloading(purpose, found.version, -1))
                val file = download(app, found, target) { percent -> set(State.Downloading(purpose, found.version, percent)) }
                verify(app, file, target)
                set(State.Installing(purpose, found.version))
                commit(app, file, purpose, target)
            } catch (e: Problem) {
                Log.w(TAG, "${purpose.name.lowercase()} failed: ${e.failure}", e.cause)
                finish(Outcome.Failed(purpose, e.failure))
            } catch (e: Exception) {
                Log.w(TAG, "${purpose.name.lowercase()} failed", e)
                finish(Outcome.Failed(purpose, Failure.BAD_DOWNLOAD))
            }
        }.start()
    }

    /**
     * The home screen came back after Android's question and nothing was heard from Android for a
     * while (some Android versions say nothing when Back closes the question): the tile or bar goes
     * back to normal. A late answer is still taken.
     */
    fun giveUpWaiting() {
        if (state is State.Installing) set(State.Idle)
    }

    /**
     * Android's question from [outcome], if it really is the system installer's (only
     * PackageInstaller sends it, to a receiver that isn't exported; checked all the same, as CB²
     * does), without any permissions to URIs; else null.
     */
    fun confirmIntent(context: Context, outcome: Outcome.Confirm): Intent? {
        val confirm = outcome.intent
        if (confirm.action != CONFIRM_INSTALL || confirm.component?.packageName == context.packageName) return null
        confirm.removeFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
        return confirm
    }

    private class Problem(val failure: Failure, cause: Throwable? = null) : Exception(failure.name, cause)

    private fun set(now: State) {
        state = now
        main.post { listener?.invoke() }
    }

    /** Ends the download or install with [result]; runs on any thread. */
    private fun finish(result: Outcome) {
        main.post {
            if (result !is Outcome.Confirm) state = State.Idle
            outcome = result
            listener?.invoke()
        }
    }

    /**
     * A Commercial Break² is installed that isn't signed with CB²'s release key (a copy built
     * elsewhere): Android won't replace it with the release, so say so before downloading.
     */
    private fun otherCopy(context: Context, purpose: Purpose, target: Target): Failure? {
        val installed = try {
            context.packageManager.getPackageInfo(target.pkg, signingFlag())
        } catch (e: PackageManager.NameNotFoundException) {
            return null
        }
        val certs = certificates(installed)
        if (certs.isEmpty() || certs.any { it in target.certs }) return null
        return if (purpose == Purpose.SELF) Failure.LAUNCHER_COPY else Failure.OTHER_COPY
    }

    /** Downloads [release]'s APK into the cache, telling [progress] each new percent. */
    private fun download(context: Context, release: Cb2Updates.Release, target: Target, progress: (Int) -> Unit): File {
        if (Cb2Updates.debugFail(context, "network")) throw Problem(Failure.OFFLINE)
        if (!release.apkUrl.startsWith(target.downloads)) throw Problem(Failure.BAD_DOWNLOAD)
        val file = File(context.cacheDir, target.file)
        try {
            val connection = URL(release.apkUrl).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                if (connection.responseCode != HttpURLConnection.HTTP_OK) throw Problem(Failure.OFFLINE)
                val total = connection.contentLengthLong
                var done = 0L
                var shown = -1
                connection.inputStream.use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            done += read
                            val percent = if (total > 0) (done * 100 / total).toInt().coerceAtMost(100) else -1
                            if (percent != shown) {
                                shown = percent
                                progress(percent)
                            }
                        }
                    }
                }
                if (total > 0 && done != total) throw Problem(Failure.OFFLINE)
            } finally {
                connection.disconnect()
            }
        } catch (e: Problem) {
            file.delete()
            throw e
        } catch (e: Exception) {
            file.delete()
            throw Problem(Failure.OFFLINE, e)
        }
        return file
    }

    /**
     * Checks the download is the app that was asked for (Commercial Break² or the launcher), signed
     * with its release key, and not older than the one installed. Android 8 and 9 may not say who signed a file that isn't installed: then
     * the address (CB²'s GitHub releases, over HTTPS) and the package name have to do, and Android
     * itself refuses an update signed differently.
     */
    private fun verify(context: Context, file: File, target: Target) {
        val pm = context.packageManager
        val archive = pm.getPackageArchiveInfo(file.path, signingFlag())
        val installed = try { pm.getPackageInfo(target.pkg, 0) } catch (e: PackageManager.NameNotFoundException) { null }
        val certs = archive?.let { certificates(it) }.orEmpty()
        val problem = when {
            Cb2Updates.debugFail(context, "verify") -> "debug: told to fail"
            archive == null -> "not an APK"
            archive.packageName != target.pkg -> "not ${target.pkg} but ${archive.packageName}"
            certs.isEmpty() && Build.VERSION.SDK_INT >= 28 -> "no signing certificate"
            certs.isNotEmpty() && certs.none { it in target.certs } -> "signed with another key: $certs"
            installed != null && archive.longVersion() < installed.longVersion() -> "older than the installed one"
            else -> null
        }
        if (problem != null) {
            Log.w(TAG, "the download didn't check out: $problem")
            file.delete()
            throw Problem(Failure.BAD_DOWNLOAD)
        }
        if (certs.isEmpty()) Log.i(TAG, "Android didn't say who signed the download; going by its address and name")
    }

    /** Hands the APK to PackageInstaller; its answers come to [StatusReceiver]. */
    private fun commit(context: Context, file: File, purpose: Purpose, target: Target) {
        try {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(target.pkg)
                setSize(file.length())
                // Android 12+ may update an app the launcher installed without asking again (the user chose Update).
                if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { output ->
                    file.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                val status = Intent(context, StatusReceiver::class.java).putExtra(EXTRA_PURPOSE, purpose.name)
                val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                session.commit(PendingIntent.getBroadcast(context, 0, status, PendingIntent.FLAG_UPDATE_CURRENT or mutable).intentSender)
            }
        } catch (e: SecurityException) {
            throw Problem(Failure.REFUSED, e)
        } catch (e: java.io.IOException) {
            throw Problem(if (context.cacheDir.usableSpace < file.length() * 2) Failure.NO_SPACE else Failure.REFUSED, e)
        } finally {
            file.delete()
        }
    }

    /** PackageInstaller's answers: its question to show, or how the install ended. */
    class StatusReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val purpose = intent.getStringExtra(EXTRA_PURPOSE)?.let { runCatching { Purpose.valueOf(it) }.getOrNull() } ?: Purpose.INSTALL
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            Log.i(TAG, "install status $status: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
            val result = when (status) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    @Suppress("DEPRECATION") // the typed getParcelableExtra is API 33
                    val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                    if (confirm != null) Outcome.Confirm(purpose, confirm) else Outcome.Failed(purpose, Failure.REFUSED)
                }
                PackageInstaller.STATUS_SUCCESS -> Outcome.Done(purpose)
                PackageInstaller.STATUS_FAILURE_ABORTED -> Outcome.Cancelled(purpose)
                PackageInstaller.STATUS_FAILURE_CONFLICT ->
                    Outcome.Failed(purpose, when {
                        purpose == Purpose.SELF -> Failure.LAUNCHER_COPY
                        Apps.cb2Installed(context, real = true) -> Failure.OTHER_COPY
                        else -> Failure.REFUSED
                    })
                PackageInstaller.STATUS_FAILURE_STORAGE -> Outcome.Failed(purpose, Failure.NO_SPACE)
                PackageInstaller.STATUS_FAILURE_INVALID -> Outcome.Failed(purpose, Failure.BAD_DOWNLOAD)
                else -> Outcome.Failed(purpose, Failure.REFUSED)
            }
            finish(result)
        }
    }

    @Suppress("DEPRECATION") // GET_SIGNATURES before API 28
    private fun signingFlag() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    /** The SHA-256s (lower-case hex) of a package's signing certificates; empty if Android didn't say. */
    @Suppress("DEPRECATION")
    private fun certificates(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
        } else {
            info.signatures
        }
        return signatures.orEmpty().map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    @Suppress("DEPRECATION") // versionCode before API 28
    private fun PackageInfo.longVersion(): Long = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()
}
