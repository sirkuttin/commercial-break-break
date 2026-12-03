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

    private fun samePage(a: String, b: String) = a.substringBefore('#') == b.substringBefore('#')

    private fun isPrimePage(url: String): Boolean {
        val host = host(url).lowercase()
        return AMAZON_HOST.containsMatchIn(host) || host == "primevideo.com" || host.endsWith(".primevideo.com")
    }

    /**
     * The entry Back goes to from [current]: the one before it, but on Prime Video's own pages not
     * one of the same page (its Explore & Shop tab is a frame whose own pages are history entries of
     * the same address, which Back went through without anything changing on screen).
     */
    private fun previousPage(urls: List<String>, current: Int): Int? {
        val here = urls[current]
        if (!isPrimePage(here)) return current - 1
        return (current - 1 downTo 0).firstOrNull { !samePage(urls[it], here) }
    }

    /**
     * How many entries back Back goes, from the page at [current] in a history of [urls]: one, except
     * past sign-in pages and entries of the same page (see above). Null at the top of the history:
     * nowhere to go back to.
     */
    fun step(urls: List<String>, current: Int): Int? {
        if (current <= 0) return null
        if (current >= urls.size) return -1
        val previous = previousPage(urls, current) ?: return null
        if (isSignIn(urls[current])) return previous - current
        val lastSignIn = (previous downTo 0).firstOrNull { isSignIn(urls[it]) } ?: return previous - current
        val top = lastSignIn + 1
        return if (top >= current || (isPrimePage(urls[current]) && samePage(urls[top], urls[current]))) null else top - current
    }

    /** [step] for [web]'s history (on the main thread). */
    fun step(web: WebView): Int? {
        val list = web.copyBackForwardList()
        return step(List(list.size) { list.getItemAtIndex(it).url.orEmpty() }, list.currentIndex)
    }
}
