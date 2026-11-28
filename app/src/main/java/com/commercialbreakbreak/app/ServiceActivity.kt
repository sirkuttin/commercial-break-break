package com.commercialbreakbreak.app

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension

/**
 * Shows one service's TV web app full-screen. The TV app does its own D-pad navigation;
 * this activity only translates the remote's Back button into the key the TV app expects, and a
 * game controller's buttons and sticks into the remote's keys (see [Gamepad]).
 */
abstract class ServiceActivity : Activity() {

    private lateinit var service: Service
    private lateinit var view: GeckoView
    private lateinit var session: GeckoSession
    private lateinit var gamepad: Gamepad

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Each service's activity (see Tiles.kt) names its service in the manifest's meta-data.
        val info = packageManager.getActivityInfo(componentName, PackageManager.GET_META_DATA)
        service = Service.byId(info.metaData?.getString("service"))
        gamepad = Gamepad(service.menuKey) { dispatchKeyEvent(it) }

        session = GeckoSession(
            GeckoSessionSettings.Builder()
                .apply { service.userAgent?.let { userAgentOverride(it) } }
                .build()
        )
        session.permissionDelegate = object : PermissionDelegate {
            override fun onContentPermissionRequest(session: GeckoSession, perm: ContentPermission): GeckoResult<Int> =
                GeckoResult.fromValue(
                    if (perm.permission in allowedPermissions || (service.autoplay && perm.permission in autoplayPermissions)) {
                        ContentPermission.VALUE_ALLOW
                    } else {
                        ContentPermission.VALUE_DENY
                    }
                )
        }
        // A TV app's own "exit" (Pluto's "exit Pluto TV?" dialog) closes the window, which would
        // otherwise leave a blank page: return to the picker instead.
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCloseRequest(session: GeckoSession) = leave()
        }
        session.open(runtime())

        view = GeckoView(this)
        view.setSession(session)
        setContentView(view)
        view.requestFocus()

        // Load only once the built-in extensions (ad blocking, per-site fixes) are active,
        // so the first page's ad requests are blocked too.
        // A launch can name a page within the service (e.g. a YouTube video); anything else opens its home.
        val start = intent.dataString?.takeIf { it.startsWith(service.url) } ?: service.url
        extensionsReady().accept({ session.loadUri(start) }, { session.loadUri(start) })
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        return gamepad.onMotion(event) || super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // A game controller's buttons act as the remote's keys, then go through the same handling.
        // Always consumed: if the page ignored the key, Android would otherwise send the button's
        // fallback key (Start falls back to select, for instance).
        gamepad.translate(event)?.let {
            dispatchKeyEvent(it)
            return true
        }
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        // Long-press Back closes the service and returns to the picker: not every TV app has an
        // exit of its own (Tubi's Back only goes between its menu and its rows).
        if (event.action == KeyEvent.ACTION_DOWN && event.isLongPress) {
            leave()
            return true
        }
        if (event.repeatCount == 0) {
            view.dispatchKeyEvent(KeyEvent(event.action, service.backKey))
        }
        return true
    }

    /** Closes the service (stopping playback; Home leaves it running instead) and shows the picker. */
    private fun leave() {
        startActivity(Intent(this, PickerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) gamepad.release()
    }

    override fun onDestroy() {
        session.close()
        super.onDestroy()
    }

    private fun runtime(): GeckoRuntime =
        sharedRuntime ?: GeckoRuntime.create(
            applicationContext,
            // Page and extension console messages go to logcat (tag GeckoConsole) for diagnosis.
            GeckoRuntimeSettings.Builder().consoleOutput(true).build(),
        ).also { sharedRuntime = it }

    /**
     * Installs the two built-in extensions: ours (per-service ad rules and fixes, in
     * assets/extensions/tv) and uBlock Origin (general ad blocking, unpacked into
     * assets/extensions/ublock at build time).
     */
    private fun extensionsReady(): GeckoResult<WebExtension> =
        extensions ?: runtime().webExtensionController.let { controller ->
            controller.ensureBuiltIn("resource://android/assets/extensions/tv/", "tv@commercialbreakbreak.app")
                .then { controller.ensureBuiltIn("resource://android/assets/extensions/ublock/", "uBlock0@raymondhill.net") }
        }.also { extensions = it }

    companion object {
        // Page permissions GeckoView denies unless granted here. YouTube's TV app requires Widevine
        // (EME) and otherwise reports "This video format is not supported". Autoplay is only granted
        // to services that ask for it (see Service.autoplay): granting it makes Tubi start a movie on
        // launch, and YouTube plays fine after a key press.
        private val allowedPermissions = setOf(
            PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS,
        )
        private val autoplayPermissions = setOf(
            PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
            PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE,
        )

        // GeckoRuntime is per-process and must only be created once.
        private var sharedRuntime: GeckoRuntime? = null
        private var extensions: GeckoResult<WebExtension>? = null
    }
}
