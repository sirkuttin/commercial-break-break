package com.commercialbreakbreak.app

import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Message
import android.util.Log
import android.net.Uri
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
 * started (a tap) are shown, and only if their first page is a sign-in provider's or the
 * service's own; anything else (an ad's popup) is closed unseen. The popup goes when its page
 * closes itself (`window.close()`, at the end of a sign-in) or with Back.
 */
class SignInPopup(
    private val screen: PhoneScreen,
    private val parent: FrameLayout,
    /** The service's own hosts (its site and [Service.Phone.domains]): its own popups are shown too. */
    private val serviceDomains: List<String>,
    /** The service's name, for the message when Google refuses the sign-in. */
    private val serviceName: String,
) {
    private var popup: WebView? = null
    /** False until the popup's first page is known to be a sign-in's: until then it isn't shown. */
    private var shown = false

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
                if (!shown && !checkFirst(view, request.url.host.orEmpty())) return true
                return screen.overrideLoading(request)
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                // The first page of a window.open(url) needn't pass shouldOverrideUrlLoading.
                if (!shown && !url.startsWith("about:")) checkFirst(view, Uri.parse(url).host.orEmpty())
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
        parent.addView(child, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // Hidden until its first page shows it is a sign-in (see checkFirst).
        child.visibility = View.INVISIBLE
        (result.obj as WebView.WebViewTransport).webView = child
        result.sendToTarget()
        return true
    }

    /** The popup's first page: shown if it is a sign-in's or the service's own, else closed. True if shown. */
    private fun checkFirst(view: WebView, host: String): Boolean {
        if (view != popup) return false
        if (!opensSignIn(host, serviceDomains)) {
            Log.i(TAG, "closed a popup to $host")
            // Not from inside the popup's own callback.
            parent.post { if (popup == view) close() }
            return false
        }
        Log.i(TAG, "sign-in window: $host")
        shown = true
        view.visibility = View.VISIBLE
        view.requestFocus()
        return true
    }

    /** Back, or the end of the sign-in: the popup goes, and the site's page is back on screen. */
    fun close() {
        val child = popup ?: return
        popup = null
        shown = false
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

        /** True if a popup whose first page is on [host] is a sign-in: a provider's, or the service's own. */
        fun opensSignIn(host: String, serviceDomains: List<String>): Boolean {
            val h = host.lowercase()
            return (SIGN_IN_HOSTS + serviceDomains).any { h == it || h.endsWith(".$it") }
        }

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
