package com.commercialbreaksquared.app

import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension

/**
 * Shows one service's TV web app full-screen. The TV app does its own D-pad navigation;
 * this activity only translates the remote's Back button into the key the TV app expects.
 */
class ServiceActivity : Activity() {

    private lateinit var service: Service
    private lateinit var view: GeckoView
    private lateinit var session: GeckoSession

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Launched through a per-service activity-alias whose meta-data names the service.
        val info = packageManager.getActivityInfo(componentName, PackageManager.GET_META_DATA)
        service = Service.byId(info.metaData?.getString("service"))

        session = GeckoSession(
            GeckoSessionSettings.Builder()
                .apply { service.userAgent?.let { userAgentOverride(it) } }
                .build()
        )
        session.open(runtime())

        view = GeckoView(this)
        view.setSession(session)
        setContentView(view)
        view.requestFocus()

        // Load only once the built-in extension (ad blocking, per-site fixes) is active,
        // so the first page's ad requests are blocked too.
        extensionReady().accept({ session.loadUri(service.url) }, { session.loadUri(service.url) })
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        // Long-press Back leaves the app (the TV app's own "exit" needs its native shell).
        if (event.action == KeyEvent.ACTION_DOWN && event.isLongPress) {
            finish()
            return true
        }
        if (event.repeatCount == 0) {
            view.dispatchKeyEvent(KeyEvent(event.action, service.backKey))
        }
        return true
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

    private fun extensionReady(): GeckoResult<WebExtension> =
        extension ?: runtime().webExtensionController
            .ensureBuiltIn("resource://android/assets/extensions/tv/", "tv@commercialbreaksquared.app")
            .also { extension = it }

    companion object {
        // GeckoRuntime is per-process and must only be created once.
        private var sharedRuntime: GeckoRuntime? = null
        private var extension: GeckoResult<WebExtension>? = null
    }
}
