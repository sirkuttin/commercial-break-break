package com.commercialbreakbreak.app

import android.webkit.WebView

/**
 * Prime Video: Back after signing in. Amazon's sign-in pages (its password, one-time code and
 * captcha steps) come from forms that were posted, so Back to one showed the code page again, or
 * Chrome's "error cache missed" (ERR_CACHE_MISS) page, which a page can't leave. Once the page is
 * past the sign-in, Back skips every page up to and including the last sign-in page: the first
 * page after signing in is the top of the history, where Back leaves the service. Plain functions
 * of the addresses, so they can be tested without a device.
 */
object SignInHistory {

    private val AMAZON_HOST = Regex("""(^|\.)amazon\.[a-z.]+$""")

    /** Amazon's own pages that are part of signing in: sign-in and code steps, and the captcha. */
    private val AMAZON = Regex("""^/(ap/|errors/validateCaptcha)""")

    /** Prime Video's hand-over pages after the sign-in (auth-redirect, auth/return). */
    private val PRIME = Regex("""^/auth([/-]|$)""")

    private fun host(url: String) = url.substringAfter("://", "").substringBefore("/").substringBefore("?").substringBefore(":")

    private fun path(url: String) = "/" + url.substringAfter("://", "").substringAfter("/", "").substringBefore("?").substringBefore("#")

    /** True if [url] is a page of signing in to Amazon or Prime Video. */
    fun isSignIn(url: String): Boolean {
        val host = host(url).lowercase()
        return when {
            AMAZON_HOST.containsMatchIn(host) -> AMAZON.containsMatchIn(path(url))
            host == "primevideo.com" || host.endsWith(".primevideo.com") -> PRIME.containsMatchIn(path(url))
            else -> false
        }
    }

    /**
     * How many entries back Back goes, from the page at [current] in a history of [urls]: one, except
     * past sign-in pages (see above). Null at the top of the history: nowhere to go back to.
     */
    fun step(urls: List<String>, current: Int): Int? {
        if (current <= 0) return null
        if (current >= urls.size || isSignIn(urls[current])) return -1
        val lastSignIn = (current - 1 downTo 0).firstOrNull { isSignIn(urls[it]) } ?: return -1
        return (lastSignIn + 1 - current).takeIf { it < 0 }
    }

    /** [step] for [web]'s history (on the main thread). */
    fun step(web: WebView): Int? {
        val list = web.copyBackForwardList()
        return step(List(list.size) { list.getItemAtIndex(it).url.orEmpty() }, list.currentIndex)
    }
}
