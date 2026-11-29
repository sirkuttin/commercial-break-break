package com.commercialbreakbreak.app

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Build
import android.os.Message
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature

/**
 * The phone and tablet side of [ServiceActivity]: the service's mobile website full-screen (no
 * browser bars, but the status and navigation bars stay), the system Back gesture going back
 * through the site, and the site's video full-screen button working, in landscape.
 */
class PhoneScreen(
    private val activity: Activity,
    private val view: WebView,
    private val desktopSite: Boolean,
    /** The service's own hosts, whose popups are shown like a sign-in's (see [SignInPopup]). */
    serviceDomains: List<String>,
    /** The service's name, for messages. */
    serviceName: String,
) {

    /** The activity's content: the page, and a full-screen video or sign-in window on top of it while one is shown. */
    val root = FrameLayout(activity).apply { setBackgroundColor(Color.BLACK) }

    private var video: View? = null
    private var videoDone: WebChromeClient.CustomViewCallback? = null

    /** "Continue with Google" and the like: their popup windows, over the page (see [SignInPopup]). */
    private val popup = SignInPopup(this, root, serviceDomains, serviceName)

    init {
        setUpBrowser(view)
        // Popups (window.open) become windows of their own over the page (see openWindow), which
        // sign-ins need. Only those the user starts: popups without a tap are refused by WebView.
        view.settings.setSupportMultipleWindows(true)
        view.settings.javaScriptCanOpenWindowsAutomatically = false

        // The theme hides the status bar (as a TV wants); a phone keeps it, with the page between
        // the system bars. Pages are laid out below the status bar and above the navigation bar.
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        if (Build.VERSION.SDK_INT >= 30) {
            activity.window.setDecorFitsSystemWindows(false)
            root.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                if (video == null) v.setPadding(bars.left, bars.top, bars.right, bars.bottom) else v.setPadding(0, 0, 0, 0)
                insets
            }
        }
        root.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    /**
     * Makes [web] look like the device's Chrome (desktop Chrome for [desktopSite]): the site's page,
     * and its sign-in windows, which must look like the same browser.
     */
    fun setUpBrowser(web: WebView) {
        // The services' sites are tested in Chrome: WebView's own user agent marks it as an app's web
        // view ("; wv", "Version/4.0"), which makes Google refuse to sign in and sites offer their
        // app instead. Without those marks it is the device's Chrome user agent.
        val chrome = web.settings.userAgentString
            .replace("; wv)", ")").replace(Regex("""Version/[\d.]+ """), "")
        web.settings.userAgentString = if (desktopSite) {
            // Desktop Chrome's user agent (on Linux, like a Chromebook's), of the same Chrome version.
            val version = Regex("""Chrome/(\d+)""").find(chrome)?.groupValues?.get(1) ?: "120"
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version.0.0.0 Safari/537.36"
        } else {
            chrome
        }
        // Sites also read the user agent's client hints (Sec-CH-UA-Mobile and the like), which
        // would still say phone.
        if (desktopSite && WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            val metadata = WebSettingsCompat.getUserAgentMetadata(web.settings)
            WebSettingsCompat.setUserAgentMetadata(
                web.settings,
                UserAgentMetadata.Builder(metadata).setMobile(false).setPlatform("Linux").setModel("").build(),
            )
        }
        // Nor does it tell sites which app is showing them (an X-Requested-With header).
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            WebSettingsCompat.setRequestedWithHeaderOriginAllowList(web.settings, emptySet())
        }
    }

    /** The page opened a window (WebChromeClient.onCreateWindow): a sign-in's is shown over it. */
    fun openWindow(userGesture: Boolean, result: Message) = popup.open(view, userGesture, result)

    /** The page closed its own sign-in window. */
    fun closeWindow() = popup.close()

    /** The site's page has the focus again (a sign-in window closed). */
    fun focusPage() {
        view.requestFocus()
    }

    /**
     * A page finished loading ([web]: the site's or a sign-in window's): if it is Google refusing to
     * sign in in this browser, says so instead of leaving the user on it, then calls [leave].
     */
    fun checkRefused(web: WebView, url: String, leave: () -> Unit) {
        if (!url.startsWith("https://accounts.google.com/")) return
        if (SignInPopup.googleRefused(url, "")) return popup.refused(leave)
        web.evaluateJavascript("document.body ? document.body.innerText.slice(0, 4000) : ''") { text ->
            if (SignInPopup.googleRefused(url, text.orEmpty())) {
                Log.i("CB2", "Google refused to sign in: ${url.take(80)}")
                popup.refused(leave)
            }
        }
    }

    /** The site's page finished loading [url] (in the page itself, not a sign-in window). */
    fun pageFinished(url: String) = checkRefused(view, url) { if (view.canGoBack()) view.goBack() }

    /**
     * Back (the gesture or the button, which arrive as the Back key; ServiceActivity passes it here):
     * out of a full-screen video, then out of a sign-in window, then back through the site, then
     * closes the service.
     */
    fun back() {
        when {
            video != null -> hideVideo()
            popup.isOpen -> popup.close()
            view.canGoBack() -> view.goBack()
            else -> activity.finish()
        }
    }

    /**
     * The site's own links stay in the app (sign-ins go through other sites). Nothing is handed to
     * other apps: links into them (intent:, market: and the like, e.g. "open in the app" banners)
     * and to app stores or the app-install redirectors in front of them are ignored, so a service
     * never sends the user to its official app or to Google Play (Paramount+'s mobile site does).
     */
    fun overrideLoading(request: WebResourceRequest): Boolean {
        val scheme = request.url.scheme
        val host = request.url.host.orEmpty()
        val web = scheme == "http" || scheme == "https"
        if (web && APP_STORES.none { host == it || host.endsWith(".$it") }) return false
        if (!web && (scheme == "about" || scheme == "data" || scheme == "blob")) return false
        Log.i("CB2", "ignored link to ${request.url.toString().take(80)}")
        return true
    }

    /** The site's video full-screen button: the video fills the screen in landscape, without system bars. */
    fun showVideo(custom: View, done: WebChromeClient.CustomViewCallback) {
        if (video != null) {
            done.onCustomViewHidden()
            return
        }
        video = custom
        videoDone = done
        root.addView(custom, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.setPadding(0, 0, 0, 0)
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        if (Build.VERSION.SDK_INT >= 30) {
            activity.window.insetsController?.apply {
                hide(WindowInsets.Type.systemBars())
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
    }

    /** Leaves full-screen video, whether the page or Back asked for it. */
    fun hideVideo() {
        val custom = video ?: return
        video = null
        root.removeView(custom)
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (Build.VERSION.SDK_INT >= 30) {
            activity.window.insetsController?.show(WindowInsets.Type.systemBars())
            root.requestApplyInsets()
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
        videoDone?.onCustomViewHidden()
        videoDone = null
    }

    private companion object {
        /** App stores, and the link services that send a phone on to an app or its store page. */
        val APP_STORES = listOf(
            "play.google.com", "market.android.com", "apps.apple.com", "itunes.apple.com",
            "app.link", "onelink.me", "page.link", "app.adjust.com", "adj.st", "smart.link",
        )
    }
}
