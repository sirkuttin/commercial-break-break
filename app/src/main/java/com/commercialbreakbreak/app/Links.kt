package com.commercialbreakbreak.app

import java.net.URLDecoder

/**
 * Phones: where a link in a service's website goes. The service's own pages and sign-ins stay in
 * the app; links that leave the service open in the default browser; links into other apps and app
 * stores are ignored (see [PhoneScreen.overrideLoading] and [SignInPopup]). Plain functions of the
 * addresses, so they can be tested without a device.
 */
object Links {

    /** What an address is, to a service. */
    enum class Kind {
        /** about:, data: and blob: pages, which are the page's own. */
        PAGE,
        /** The service's own site (its host and [Service.Phone.domains]). */
        OWN,
        /** A sign-in provider's pages (Google, Apple, Facebook): sign-ins go through them. */
        SIGN_IN,
        /** A link shortener of the service's ([Service.Phone.redirectors], X's t.co): where it redirects to decides. */
        REDIRECTOR,
        /** Any other website. */
        OUTSIDE,
        /** Another app (intent:, market: and the like) or an app store: ignored. */
        APP,
    }

    /** An address and what it is; [url] is a redirect wrapper's target (YouTube's youtube.com/redirect) where it has one. */
    data class Link(val kind: Kind, val url: String)

    enum class Go { STAY, BROWSER, IGNORE }

    /** What to do with a navigation: load it in place ([Go.STAY]), open [url] in the browser, or ignore it. */
    data class Decision(val go: Go, val url: String)

    /** App stores, and the link services that send a phone on to an app or its store page. */
    val APP_STORES = listOf(
        "play.google.com", "market.android.com", "apps.apple.com", "itunes.apple.com",
        "app.link", "onelink.me", "page.link", "app.adjust.com", "adj.st", "smart.link",
    )

    /**
     * Sign-in pages, beyond the popups' providers ([SignInPopup.SIGN_IN_HOSTS]): Google's own steps
     * and consent page, which a sign-in in the page itself (not a popup) passes through.
     */
    private val SIGN_IN_PAGES = SignInPopup.SIGN_IN_HOSTS + listOf("consent.google.com", "myaccount.google.com", "accounts.youtube.com")

    /** Facebook's sign-in pages (its other pages, an artist's, are links out): login, OAuth dialogs. */
    private val FACEBOOK_SIGN_IN = Regex("""^/(v[\d.]+/)?(dialog|login|oauth|connect|checkpoint|recover)([/.?]|$)""")

    /** True if [path] on a sign-in provider's [host] is a sign-in's page: Google's and Apple's all are, Facebook's only its sign-in. */
    private fun signInPath(host: String, path: String) = !within(host, listOf("facebook.com")) || FACEBOOK_SIGN_IN.containsMatchIn(path)

    private fun path(url: String) = "/" + url.substringAfter("://").substringAfter("/", "").substringBefore("?").substringBefore("#")

    /** Redirect wrappers in front of links out of a site: the host (and subdomains), path, and the parameter with the target. */
    private val WRAPPERS = listOf(
        Triple("youtube.com", "/redirect", "q"),
        Triple("gate.sc", "/", "url"),
        Triple("go.bsky.app", "/redirect", "u"),
        Triple("l.facebook.com", "/l.php", "u"),
        Triple("google.com", "/url", "q"),
    )

    fun classify(url: String, own: List<String>, redirectors: List<String>): Link {
        val scheme = url.substringBefore(":", "").lowercase()
        if (scheme == "about" || scheme == "data" || scheme == "blob") return Link(Kind.PAGE, url)
        if (scheme != "http" && scheme != "https") return Link(Kind.APP, url)
        val host = host(url)
        unwrap(url, host)?.let { target -> return classify(target, own, redirectors) }
        return Link(
            when {
                host.isEmpty() -> Kind.APP
                within(host, APP_STORES) -> Kind.APP
                // Before the service's own: Bluesky's go.bsky.app is on its own domain.
                within(host, redirectors) -> Kind.REDIRECTOR
                within(host, own) -> Kind.OWN
                within(host, SIGN_IN_PAGES) && signInPath(host, path(url)) -> Kind.SIGN_IN
                else -> Kind.OUTSIDE
            },
            url,
        )
    }

    /**
     * A navigation of the page itself to [url], from the page at [from] (null before the first
     * page). The service's own pages, sign-ins and its shortener's links load in place; a link
     * from the service's page (or its shortener's redirect) to anywhere else opens in the browser.
     * Only navigations the user started (a tap, or a redirect on the way) leave: a page sending
     * itself elsewhere without a tap stays, as do the pages a sign-in goes through (once off the
     * service's site, the next steps stay too). Frames inside the page always stay, unless they
     * go to an app.
     */
    fun decide(
        url: String,
        from: String?,
        own: List<String>,
        redirectors: List<String>,
        mainFrame: Boolean = true,
        gesture: Boolean = true,
        redirect: Boolean = false,
    ): Decision {
        val link = classify(url, own, redirectors)
        if (link.kind == Kind.APP) return Decision(Go.IGNORE, url)
        if (!mainFrame || link.kind != Kind.OUTSIDE) return Decision(Go.STAY, url)
        val source = from?.let { classify(it, own, redirectors).kind }
        return when {
            source == Kind.REDIRECTOR -> Decision(Go.BROWSER, link.url)
            source == Kind.OWN && (gesture || redirect) -> Decision(Go.BROWSER, link.url)
            else -> Decision(Go.STAY, url)
        }
    }

    /** The host of a web address, lower case, without user info or port. */
    fun host(url: String): String =
        url.substringAfter("://", "").substringBefore("/").substringBefore("?").substringBefore("#")
            .substringAfterLast("@").substringBefore(":").lowercase()

    private fun within(host: String, domains: List<String>) = domains.any { host == it || host.endsWith(".$it") }

    /** The target of a redirect wrapper's link, if [url] is one and its target is a web address. */
    private fun unwrap(url: String, host: String): String? {
        val path = path(url)
        val (_, _, param) = WRAPPERS.firstOrNull { (domain, wrapperPath, _) -> within(host, listOf(domain)) && path == wrapperPath }
            ?: return null
        val query = url.substringAfter("?", "").substringBefore("#")
        val value = query.split("&").firstOrNull { it.substringBefore("=") == param }?.substringAfter("=", "") ?: return null
        val target = try {
            URLDecoder.decode(value, "UTF-8")
        } catch (_: IllegalArgumentException) {
            return null
        }
        return target.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
    }
}
