package com.commercialbreakbreak.app

import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Message
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

/**
 * Phones: the sign-in windows a service's site opens ("Continue with Google", Apple, Facebook).
 * Those sign-ins open a popup (window.open) that sends its answer back to the site's page with
 * `window.opener.postMessage` and then closes itself. WebView has no windows of its own: without
 * this the popup's pages loaded in place of the site's, and the sign-in ended on the provider's
 * blank hand-over page, with no page left to hand over to.
 *
 * A popup is a second WebView full-screen over the site, made by the site's own page (so
 * `window.opener` and postMessage work between them) and sharing its cookies. Only popups the user
 * started (a tap) are made, and only shown if their first page is a sign-in provider's or the
 * service's own. A link that opens a new tab (X's and Bluesky's links out) opens in the browser
 * instead ([place]); anything else is closed unseen. The popup goes when its page closes itself
 * (`window.close()`, at the end of a sign-in) or with Back.
 */
class SignInPopup(
    private val screen: PhoneScreen,
    private val parent: FrameLayout,
    /** The service's name, for the message when Google refuses the sign-in. */
    private val serviceName: String,
) {
    private var popup: WebView? = null
    /** False until the popup's first page is known to be a sign-in's: until then it isn't shown. */
    private var shown = false
    /** True while the popup's page is the service's link shortener's, until it redirects (see [place]). */
    private var waiting = false
    /** True once the popup is to close (its link went to the browser, say): its pages are no longer looked at. */
    private var closing = false

    val isOpen: Boolean get() = popup != null

    /**
     * The page asked for a window (WebChromeClient.onCreateWindow): true if one was made. [opener]
     * is the page's WebView, [result] the message to hand the new window back in.
     */
    fun open(opener: WebView, userGesture: Boolean, result: Message): Boolean {
        if (!userGesture) {
            Log.i(TAG, "ignored a popup the user didn't start")
            return false
        }
        close()
        val child = WebView(opener.context)
        child.setBackgroundColor(Color.WHITE)
        child.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            // A window the popup opens in turn loads in the popup itself.
            setSupportMultipleWindows(false)
        }
        // The same browser as the site's page, as far as Google can tell, with the same cookies.
        screen.setUpBrowser(child)
        CookieManager.getInstance().setAcceptThirdPartyCookies(child, true)
        child.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                if (!shown) return !place(view, request.url.toString())
                return screen.ignoresApp(request.url.toString())
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                // The first page of a window.open(url) needn't pass shouldOverrideUrlLoading.
                if (!shown && !url.startsWith("about:")) place(view, url)
            }

            override fun onPageFinished(view: WebView, url: String) {
                screen.checkRefused(view, url) { close() }
            }
        }
        child.webChromeClient = object : WebChromeClient() {
            // The provider's page closes itself once it has handed the sign-in to the site.
            override fun onCloseWindow(window: WebView) {
                Log.i(TAG, "sign-in window closed itself")
                close()
            }
        }
        popup = child
        shown = false
        waiting = false
        closing = false
        parent.addView(child, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // Hidden until its first page shows it is a sign-in (see checkFirst).
        child.visibility = View.INVISIBLE
        (result.obj as WebView.WebViewTransport).webView = child
        result.sendToTarget()
        return true
    }

    /**
     * A page of the popup before it is shown ([url]: its first, or where the service's link
     * shortener sends it): true if it loads in the popup. A sign-in's or the service's own first
     * page is shown; a link out of the service (a post's link that opens a new tab) opens in the
     * browser instead, and the popup closes; a shortener's page (t.co) loads unseen until it
     * redirects, to the site's page itself for the service's own pages. Anything else (an app, an
     * app store) is closed unseen.
     */
    private fun place(view: WebView, url: String): Boolean {
        if (view != popup || closing) return false
        val link = screen.classify(url)
        val host = Links.host(link.url)
        when {
            link.kind == Links.Kind.REDIRECTOR -> {
                if (!waiting) {
                    waiting = true
                    // A shortener that doesn't redirect (a warning page, say) is shown after all.
                    parent.postDelayed({ if (popup == view && !shown) show(view, host) }, WAIT_MS)
                }
                return true
            }
            link.kind == Links.Kind.OWN && waiting -> {
                Log.i(TAG, "popup link to the service's own page: ${url.take(80)}")
                screen.loadInPage(link.url)
            }
            link.kind == Links.Kind.OWN || link.kind == Links.Kind.SIGN_IN -> {
                show(view, host)
                return true
            }
            link.kind == Links.Kind.OUTSIDE -> screen.openInBrowser(link.url)
            else -> Log.i(TAG, "closed a popup to $host")
        }
        // Not from inside the popup's own callback.
        closing = true
        parent.post { if (popup == view) close() }
        return false
    }

    private fun show(view: WebView, host: String) {
        Log.i(TAG, "sign-in window: $host")
        shown = true
        view.visibility = View.VISIBLE
        view.requestFocus()
    }

    /** Back, or the end of the sign-in: the popup goes, and the site's page is back on screen. */
    fun close() {
        val child = popup ?: return
        popup = null
        shown = false
        waiting = false
        parent.removeView(child)
        child.stopLoading()
        child.destroy()
        // A finished sign-in's cookies go to disk now, not whenever WebView next writes them out.
        CookieManager.getInstance().flush()
        screen.focusPage()
    }

    /** Google refused to sign in here: says so, and suggests the service's own sign-in instead. */
    fun refused(then: () -> Unit) {
        AlertDialog.Builder(parent.context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Google won't sign in here")
            .setMessage(
                "Google doesn't allow its sign-in inside apps like this one. Sign in to $serviceName with " +
                    "your email and password instead (if you only ever used Google, $serviceName's " +
                    "\"Forgot password\" can set one up for the same email).",
            )
            .setPositiveButton("OK", null)
            .setOnDismissListener { then() }
            .show()
    }

    companion object {
        private const val TAG = "CB2"

        /** The sign-in providers whose popups are shown (and their subdomains). */
        val SIGN_IN_HOSTS = listOf(
            "accounts.google.com", "appleid.apple.com", "facebook.com", "m.facebook.com", "www.facebook.com",
        )

        /** How long a popup on the service's link shortener's page waits for its redirect before it is shown. */
        private const val WAIT_MS = 8000L

        /**
         * True if a Google page refuses to sign in in this browser: "This browser or app may not be
         * secure" (its sign-in's rejected page) or OAuth's "Error 403: disallowed_useragent".
         */
        fun googleRefused(url: String, text: String): Boolean {
            val host = url.substringAfter("://").substringBefore("/").substringBefore(":").lowercase()
            if (host != "accounts.google.com") return false
            if (url.contains("disallowed_useragent") || url.contains("/signin/rejected")) return true
            return text.contains("disallowed_useragent") || text.contains("browser or app may not be secure")
        }
    }
}
