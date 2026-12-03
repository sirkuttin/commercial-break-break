package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Prime Video's Back after signing in: never to Amazon's sign-in pages, and out of the service from the first page after them. */
class SignInHistoryTest {

    private val home = "https://www.primevideo.com/"
    private val signIn = "https://www.amazon.com/ap/signin?openid.return_to=https%3A%2F%2Fna.primevideo.com%2Fauth%2Freturn"
    private val code = "https://www.amazon.com/ap/cvf/request?arb=abc"
    private val landing = "https://www.primevideo.com/region/na/storefront"
    private val title = "https://www.primevideo.com/detail/0ABC/"

    @Test
    fun signInPagesAreRecognised() {
        assertTrue(SignInHistory.isSignIn(signIn))
        assertTrue(SignInHistory.isSignIn(code))
        assertTrue(SignInHistory.isSignIn("https://www.amazon.co.uk/ap/mfa?x=1"))
        assertTrue(SignInHistory.isSignIn("https://www.amazon.com/errors/validateCaptcha"))
        assertTrue(SignInHistory.isSignIn("https://na.primevideo.com/auth/return?_t=x"))
        assertTrue(SignInHistory.isSignIn("https://www.primevideo.com/auth-redirect?signin=1"))
    }

    @Test
    fun otherPagesAreNot() {
        assertFalse(SignInHistory.isSignIn(home))
        assertFalse(SignInHistory.isSignIn(landing))
        assertFalse(SignInHistory.isSignIn(title))
        assertFalse(SignInHistory.isSignIn("https://www.amazon.com/gp/help"))
        assertFalse(SignInHistory.isSignIn("https://notamazon.com/ap/signin"))
        assertFalse(SignInHistory.isSignIn("https://example.com/ap/signin"))
        assertFalse(SignInHistory.isSignIn("about:blank"))
    }

    @Test
    fun backSkipsTheSignInPagesAndStopsAtTheFirstPageAfterThem() {
        val urls = listOf(home, signIn, code, landing, title)
        assertEquals(-1, SignInHistory.step(urls, 4))
        // The first page after signing in is the top: Back leaves.
        assertNull(SignInHistory.step(urls, 3))
        assertNull(SignInHistory.step(listOf(home, signIn, code, landing), 3))
    }

    @Test
    fun backSkipsEveryPageBeforeTheLastSignInPage() {
        // Pages visited before signing in aren't reached either: they show the signed-out site.
        val urls = listOf(home, title, signIn, code, landing)
        assertNull(SignInHistory.step(urls, 4))
    }

    @Test
    fun onASignInPageBackGoesBackAsAlways() {
        assertEquals(-1, SignInHistory.step(listOf(home, signIn), 1))
        assertEquals(-1, SignInHistory.step(listOf(home, signIn, code), 2))
        assertNull(SignInHistory.step(listOf(signIn), 0))
    }

    @Test
    fun otherServicesGoBackOnePageAsAlways() {
        // Phones use it for every service's Back (PhoneScreen.back): only Amazon's pages are special.
        val urls = listOf("https://m.youtube.com/", "https://accounts.google.com/o/oauth2/auth", "https://m.youtube.com/watch?v=x")
        assertEquals(-1, SignInHistory.step(urls, 2))
        assertEquals(-1, SignInHistory.step(urls, 1))
        assertNull(SignInHistory.step(urls, 0))
    }

    @Test
    fun backSkipsEntriesOfTheSamePageOnPrimeVideo() {
        // The Explore & Shop tab is a frame: each page it opens is a history entry with the title's own address.
        val urls = listOf(home, title, title, title)
        assertEquals(-3, SignInHistory.step(urls, 3))
        assertEquals(-1, SignInHistory.step(urls, 1))
        assertEquals(-2, SignInHistory.step(urls, 2))
        assertNull(SignInHistory.step(listOf(title, title), 1))
        assertEquals(-2, SignInHistory.step(listOf(home, "$title#a", "$title#b"), 2))
        // Past the sign-in pages as before.
        assertNull(SignInHistory.step(listOf(home, signIn, landing, landing, landing), 4))
    }

    @Test
    fun otherServicesStillGoBackOneEntryOfTheSameAddress() {
        val watch = "https://m.youtube.com/watch?v=x"
        assertEquals(-1, SignInHistory.step(listOf("https://m.youtube.com/", watch, watch), 2))
    }

    @Test
    fun withoutSigningInBackGoesBackAsAlways() {
        assertEquals(-1, SignInHistory.step(listOf(home, title), 1))
        assertEquals(-1, SignInHistory.step(listOf(home, landing, title), 2))
        assertNull(SignInHistory.step(listOf(home), 0))
    }
}
