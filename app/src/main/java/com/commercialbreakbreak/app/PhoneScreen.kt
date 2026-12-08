package com.commercialbreakbreak.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Message
import android.provider.Browser
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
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
    /** The service's own hosts: their links stay in the app, and their popups are shown like a sign-in's (see [SignInPopup]). */
    private val serviceDomains: List<String>,
    /** The service's link shorteners (see [Service.Phone.redirectors]). */
    private val redirectors: List<String>,
    /** The service's start page. */
    private val home: String,
    /** The service's name, for messages. */
    serviceName: String,
) {

    /** The activity's content: the page, and a full-screen video or sign-in window on top of it while one is shown. */
    val root = FrameLayout(activity).apply { setBackgroundColor(Color.BLACK) }

    private var video: View? = null
    private var videoDone: WebChromeClient.CustomViewCallback? = null

    /** "Continue with Google" and the like: their popup windows, over the page (see [SignInPopup]). */
    private val popup = SignInPopup(this, root, serviceName)

    init {
        setUpBrowser(view)
        // Popups (window.open) become windows of their own over the page (see openWindow), which
        // sign-ins need. Only those the user starts: popups without a tap are refused by WebView.
        view.settings.setSupportMultipleWindows(true)
        view.settings.javaScriptCanOpenWindowsAutomatically = false

        // The theme hides the status bar (as a TV wants); a phone keeps it, with the page between
        // the system bars. Pages are laid out below the status bar and above the navigation bar
        // (or above the keyboard while it is open).
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        if (Build.VERSION.SDK_INT >= 30) {
            activity.window.setDecorFitsSystemWindows(false)
            root.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val keyboard = insets.getInsets(WindowInsets.Type.ime())
                if (video == null) v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, keyboard.bottom)) else v.setPadding(0, 0, 0, 0)
                // The padding already keeps the page clear of the bars: the insets must not reach the
                // WebView too, which (newer WebViews, e.g. 157) hands them to the page as CSS
                // env(safe-area-inset-*), and sites add that as padding of their own (YouTube's
                // bottom bar had the gesture bar's height again, empty, below its buttons).
                WindowInsets.CONSUMED
            }
        }
        root.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    /**
     * Makes [web] look like the device's Chrome (desktop Chrome for [desktopSite]): the site's page,
     * and its sign-in windows, which must look like the same browser.
     */
    fun setUpBrowser(web: WebView) = asChrome(web, desktopSite)

    companion object {
        /**
         * Makes [web] look like the device's Chrome, or desktop Chrome for [desktop]. Also used by TV
         * services that show a website (see [Service.desktopSite]).
         */
        fun asChrome(web: WebView, desktop: Boolean, windows: Boolean = false) {
            // The services' sites are tested in Chrome: WebView's own user agent marks it as an app's web
            // view ("; wv", "Version/4.0"), which makes Google refuse to sign in and sites offer their
            // app instead. Without those marks it is the device's Chrome user agent.
            val chrome = web.settings.userAgentString
                .replace("; wv)", ")").replace(Regex("""Version/[\d.]+ """), "")
            web.settings.userAgentString = if (desktop) {
                // Desktop Chrome's user agent (on Linux, like a Chromebook's, or on Windows for
                // [windows]), of the same Chrome version.
                val version = Regex("""Chrome/(\d+)""").find(chrome)?.groupValues?.get(1) ?: "120"
                val platform = if (windows) "Windows NT 10.0; Win64; x64" else "X11; Linux x86_64"
                "Mozilla/5.0 ($platform) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version.0.0.0 Safari/537.36"
            } else {
                chrome
            }
            // Sites also read the user agent's client hints (Sec-CH-UA-Mobile and the like), which
            // would still say phone.
            // Both are optional: some WebViews (Amazon's on Fire TV) report a feature as supported and
            // then throw UnsupportedOperationException when it is used, which must not stop the service.
            if (desktop && WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
                runCatching {
                    val metadata = WebSettingsCompat.getUserAgentMetadata(web.settings)
                    WebSettingsCompat.setUserAgentMetadata(
                        web.settings,
                        UserAgentMetadata.Builder(metadata).setMobile(false).setModel("").apply {
                            if (windows) setPlatform("Windows").setPlatformVersion("15.0.0").setArchitecture("x86").setBitness(64)
                            else setPlatform("Linux")
                        }.build(),
                    )
                }.onFailure { Cb2Log.w("CB2", "user agent client hints not set: $it") }
            }
            // Nor does it tell sites which app is showing them (an X-Requested-With header).
            if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                runCatching { WebSettingsCompat.setRequestedWithHeaderOriginAllowList(web.settings, emptySet()) }
                    .onFailure { Cb2Log.w("CB2", "X-Requested-With not turned off: $it") }
            }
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
                Cb2Log.i("CB2", "Google refused to sign in: ${url.take(80)}")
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
            view.canGoBack() -> SignInHistory.step(view)?.let { view.goBackOrForward(it) } ?: activity.finish()
            else -> activity.finish()
        }
    }

    /**
     * Where a navigation of the site's page goes (see [Links.decide]): the service's own pages,
     * sign-ins and its link shortener's pages load in place; a link from the service to another
     * site opens in the default browser; links into other apps (intent:, market: and the like, e.g.
     * "open in the app" banners) and to app stores or the app-install redirectors in front of them
     * are ignored, so a service never sends the user to its official app or to Google Play
     * (Paramount+'s mobile site does).
     */
    fun overrideLoading(request: WebResourceRequest): Boolean {
        val url = request.url.toString()
        val from = view.url
        val decision = Links.decide(url, from, serviceDomains, redirectors, request.isForMainFrame, request.hasGesture(), request.isRedirect)
        when (decision.go) {
            Links.Go.STAY -> return false
            Links.Go.IGNORE -> Cb2Log.i("CB2", "ignored link to ${url.take(80)}")
            Links.Go.BROWSER -> {
                openInBrowser(decision.url)
                // A shortener's page (t.co) the link went through stays behind: back to the page the link was on.
                if (from != null && classify(from).kind == Links.Kind.REDIRECTOR) {
                    if (view.canGoBack()) view.goBack() else view.loadUrl(home)
                }
            }
        }
        return true
    }

    /** A sign-in window's navigation to [url]: everything stays in it but links into other apps and app stores. */
    fun ignoresApp(url: String): Boolean {
        if (classify(url).kind != Links.Kind.APP) return false
        Cb2Log.i("CB2", "ignored link to ${url.take(80)}")
        return true
    }

    /** What the page at [url] is to this service (see [Links.classify]). */
    fun classify(url: String) = Links.classify(url, serviceDomains, redirectors)

    /** Loads [url] (the service's own, from a popup) in the site's page itself. */
    fun loadInPage(url: String) = view.loadUrl(url)

    /**
     * Opens [url] in the default browser, not in an app that takes the site's links (X's link to a
     * YouTube video opens in the browser). With no default browser set, Android asks which.
     */
    fun openInBrowser(url: String) {
        Cb2Log.i("CB2", "opened in the browser: ${url.take(80)}")
        val uri = Uri.parse(url)
        val intent = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
            // Chrome reuses one tab for this app's links rather than opening a tab for each.
            .putExtra(Browser.EXTRA_APPLICATION_ID, activity.packageName)
        // The default browser is whatever opens a web address of no particular site.
        val browser = activity.packageManager.resolveActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://")).addCategory(Intent.CATEGORY_BROWSABLE),
            PackageManager.MATCH_DEFAULT_ONLY,
        )?.activityInfo?.packageName
        if (browser != null && browser != "android") intent.setPackage(browser)
        try {
            activity.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            try {
                activity.startActivity(intent.setPackage(null))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(activity, "No browser to open ${uri.host}", Toast.LENGTH_LONG).show()
            }
        }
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
}
