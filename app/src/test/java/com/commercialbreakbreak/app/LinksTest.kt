package com.commercialbreakbreak.app

import com.commercialbreakbreak.app.Links.Go
import com.commercialbreakbreak.app.Links.Kind
import org.junit.Assert.assertEquals
import org.junit.Test

/** Where phones send a service's links: in the app, to the browser, or nowhere. */
class LinksTest {

    private val tubi = listOf("tubitv.com", "tubitv.com", "tubi.io", "tubi.video")
    private val x = listOf("x.com", "x.com", "twitter.com", "twimg.com")
    private val xShort = listOf("t.co")
    private val youtube = listOf("m.youtube.com", "youtube.com")
    private val ytShort = listOf("youtu.be")

    private fun kind(url: String, own: List<String> = tubi, redirectors: List<String> = emptyList()) =
        Links.classify(url, own, redirectors).kind

    private fun xDecide(url: String, from: String?, gesture: Boolean = true, redirect: Boolean = false, mainFrame: Boolean = true) =
        Links.decide(url, from, x, xShort, mainFrame, gesture, redirect)

    @Test
    fun signInPagesAreSignIns() {
        assertEquals(Kind.SIGN_IN, kind("https://accounts.google.com/o/oauth2/auth?x=1"))
        assertEquals(Kind.SIGN_IN, kind("https://appleid.apple.com/auth/authorize"))
        assertEquals(Kind.SIGN_IN, kind("https://www.facebook.com/v18.0/dialog/oauth"))
        assertEquals(Kind.SIGN_IN, kind("https://m.facebook.com/login"))
        assertEquals(Kind.SIGN_IN, kind("https://consent.google.com/ml"))
        // The service's own pages (its own sign-in hand-over, say).
        assertEquals(Kind.OWN, kind("https://tubitv.com/login"))
        assertEquals(Kind.OWN, kind("https://account.tubitv.com/"))
    }

    @Test
    fun primeVideosAmazonSignInStaysInTheApp() {
        val prime = listOf("www.primevideo.com") + Service.byId("primevideo")!!.phone!!.domains
        val from = "https://www.primevideo.com/"
        for (url in listOf(
            "https://www.primevideo.com/auth-redirect?signin=1",
            "https://www.amazon.com/ap/signin?openid.return_to=https%3A%2F%2Fna.primevideo.com%2Fauth%2Freturn",
            "https://www.amazon.com/ap/mfa?arb=x", "https://www.amazon.com/ap/cvf/request?arb=x",
            "https://www.amazon.com/errors/validateCaptcha", "https://na.primevideo.com/auth/return?_t=x",
        )) {
            assertEquals(url, Go.STAY, Links.decide(url, from, prime, emptyList()).go)
        }
        assertEquals(Go.BROWSER, Links.decide("https://www.imdb.com/title/tt1", from, prime, emptyList()).go)
    }

    @Test
    fun otherSitesAreOutside() {
        assertEquals(Kind.OUTSIDE, kind("https://ads.example.com/"))
        assertEquals(Kind.OUTSIDE, kind("https://www.google.com/search?q=x"))
        assertEquals(Kind.OUTSIDE, kind("https://apple.com/"))
        assertEquals(Kind.OUTSIDE, kind("https://eviltubitv.com/"))
        assertEquals(Kind.OUTSIDE, kind("https://accounts.google.com.evil.com/"))
        assertEquals(Kind.OUTSIDE, kind("https://user@evil.com:8080/tubitv.com"))
        // Facebook's pages other than its sign-in's (an artist's page) are links out.
        assertEquals(Kind.OUTSIDE, kind("https://facebook.com/kendricklamar/"))
        assertEquals(Kind.OUTSIDE, kind("https://www.facebook.com/dialogue-band"))
        assertEquals(Kind.SIGN_IN, kind("https://www.facebook.com/login.php?next=x"))
        assertEquals(Kind.SIGN_IN, kind("https://m.facebook.com/dialog/oauth?client_id=1"))
    }

    @Test
    fun appsAndStoresAreApps() {
        assertEquals(Kind.APP, kind("intent://x.com/home#Intent;scheme=https;package=com.twitter.android;end"))
        assertEquals(Kind.APP, kind("market://details?id=com.tubitv"))
        assertEquals(Kind.APP, kind("https://play.google.com/store/apps/details?id=com.tubitv"))
        assertEquals(Kind.APP, kind("https://tubitv.app.link/abc"))
        assertEquals(Kind.APP, kind("javascript:void(0)"))
        assertEquals(Kind.APP, kind("https:///nohost"))
        assertEquals(Kind.PAGE, kind("about:blank"))
        assertEquals(Kind.PAGE, kind("blob:https://tubitv.com/123"))
    }

    @Test
    fun xLinksToXStay() {
        assertEquals(Go.STAY, xDecide("https://x.com/NASA", "https://x.com/home").go)
        assertEquals(Go.STAY, xDecide("https://twitter.com/NASA/status/1", "https://x.com/home").go)
        assertEquals(Go.STAY, xDecide("https://pbs.twimg.com/media/a.jpg", "https://x.com/home").go)
        // A t.co link loads in place, and where it redirects decides.
        assertEquals(Go.STAY, xDecide("https://t.co/abc", "https://x.com/home").go)
        assertEquals(Go.STAY, xDecide("https://x.com/NASA/status/1", "https://t.co/abc", gesture = false).go)
    }

    @Test
    fun xLinksOutOpenInTheBrowser() {
        assertEquals(Go.BROWSER, xDecide("https://www.nasa.gov/", "https://x.com/home").go)
        // t.co's redirect to another site (a page's script, so no tap of its own).
        assertEquals(Go.BROWSER, xDecide("https://www.nasa.gov/", "https://t.co/abc", gesture = false).go)
        // A server redirect on the way out of a tap.
        assertEquals(Go.BROWSER, xDecide("https://www.nasa.gov/", "https://x.com/home", gesture = false, redirect = true).go)
        assertEquals(Go.BROWSER, xDecide("https://youtube.com/watch?v=1", "https://x.com/home").go)
    }

    @Test
    fun appLinksStayIgnored() {
        assertEquals(Go.IGNORE, xDecide("intent://x.com/#Intent;package=com.twitter.android;end", "https://x.com/home").go)
        assertEquals(Go.IGNORE, xDecide("https://play.google.com/store/apps/details?id=com.twitter.android", "https://x.com/home").go)
        // Also from a frame, or redirected to by t.co.
        assertEquals(Go.IGNORE, xDecide("market://details?id=x", "https://x.com/home", mainFrame = false).go)
        assertEquals(Go.IGNORE, xDecide("https://apps.apple.com/app/id1", "https://t.co/abc", gesture = false).go)
    }

    @Test
    fun framesAndUntappedNavigationsStay() {
        assertEquals(Go.STAY, xDecide("https://www.nasa.gov/embed", "https://x.com/home", mainFrame = false).go)
        assertEquals(Go.STAY, xDecide("https://www.nasa.gov/", "https://x.com/home", gesture = false).go)
        assertEquals(Go.STAY, xDecide("https://www.nasa.gov/", null).go)
    }

    @Test
    fun signInsStayInTheApp() {
        assertEquals(Go.STAY, xDecide("https://accounts.google.com/o/oauth2/auth", "https://x.com/i/flow/login").go)
        assertEquals(Go.STAY, xDecide("https://appleid.apple.com/auth/authorize", "https://x.com/i/flow/login").go)
        // Once off the service's site (on a sign-in's page), its next steps stay too.
        assertEquals(Go.STAY, xDecide("https://www.google.com/accounts/x", "https://accounts.google.com/signin").go)
        // YouTube Music's sign-in comes back through accounts.youtube.com.
        val music = listOf("music.youtube.com", "music.youtube.com")
        assertEquals(Go.STAY, Links.decide("https://accounts.youtube.com/accounts/SetSID", "https://accounts.google.com/x", music, emptyList()).go)
        assertEquals(Go.STAY, Links.decide("https://music.youtube.com/", "https://accounts.youtube.com/x", music, emptyList()).go)
    }

    @Test
    fun youtubeRedirectsAreUnwrapped() {
        val wrapped = "https://www.youtube.com/redirect?event=video_description&redir_token=t&q=https%3A%2F%2Fwww.nasa.gov%2Fa%3Fb%3D1&v=1"
        assertEquals(Links.Link(Kind.OUTSIDE, "https://www.nasa.gov/a?b=1"), Links.classify(wrapped, youtube, ytShort))
        assertEquals(
            Links.Decision(Go.BROWSER, "https://www.nasa.gov/a?b=1"),
            Links.decide(wrapped, "https://m.youtube.com/watch?v=1", youtube, ytShort),
        )
        // To YouTube itself, or without a target: stays.
        assertEquals(Go.STAY, Links.decide("https://www.youtube.com/redirect?q=https%3A%2F%2Fm.youtube.com%2F", "https://m.youtube.com/", youtube, ytShort).go)
        assertEquals(Go.STAY, Links.decide("https://www.youtube.com/redirect?q=javascript%3Aalert(1)", "https://m.youtube.com/", youtube, ytShort).go)
        // youtu.be links redirect to YouTube.
        assertEquals(Go.STAY, Links.decide("https://youtu.be/abc", "https://m.youtube.com/", youtube, ytShort).go)
    }

    @Test
    fun soundcloudGateIsUnwrapped() {
        val sc = listOf("m.soundcloud.com", "soundcloud.com", "sndcdn.com")
        val out = "https://gate.sc/?url=https%3A%2F%2Fwww.instagram.com%2Fartist&token=abc"
        assertEquals(Links.Decision(Go.BROWSER, "https://www.instagram.com/artist"), Links.decide(out, "https://m.soundcloud.com/artist", sc, emptyList()))
        val home = "https://gate.sc/?url=https%3A%2F%2Fsoundcloud.com%2Fother&token=abc"
        assertEquals(Go.STAY, Links.decide(home, "https://m.soundcloud.com/artist", sc, emptyList()).go)
    }

    @Test
    fun blueskyRedirectsAreUnwrappedOrFollowed() {
        val own = listOf("bsky.app", "bsky.app")
        val short = listOf("go.bsky.app")
        assertEquals(
            Links.Link(Kind.OUTSIDE, "https://buff.ly/abc"),
            Links.classify("https://go.bsky.app/redirect?u=https%3A%2F%2Fbuff.ly%2Fabc&src=x", own, short),
        )
        // Its shortener's other links wait for the redirect, though it is on Bluesky's own domain.
        assertEquals(Kind.REDIRECTOR, Links.classify("https://go.bsky.app/other", own, short).kind)
        assertEquals(Kind.OWN, Links.classify("https://bsky.app/profile/bsky.app", own, short).kind)
    }

    @Test
    fun hosts() {
        assertEquals("x.com", Links.host("https://X.com/home"))
        assertEquals("t.co", Links.host("https://t.co?x=1"))
        assertEquals("evil.com", Links.host("https://a@evil.com:443/"))
        assertEquals("", Links.host("mailto:a@b.c"))
    }
}
