package com.commercialbreakbreak.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which popups phones show (sign-ins only), and Google's refusals. */
class SignInPopupTest {

    private val tubi = listOf("tubitv.com", "tubitv.com", "tubi.io", "tubi.video")

    @Test
    fun signInPopupsAreShown() {
        assertTrue(SignInPopup.opensSignIn("accounts.google.com", tubi))
        assertTrue(SignInPopup.opensSignIn("appleid.apple.com", tubi))
        assertTrue(SignInPopup.opensSignIn("www.facebook.com", tubi))
        assertTrue(SignInPopup.opensSignIn("m.facebook.com", tubi))
        // The service's own pages (its own sign-in hand-over, say).
        assertTrue(SignInPopup.opensSignIn("tubitv.com", tubi))
        assertTrue(SignInPopup.opensSignIn("account.tubitv.com", tubi))
    }

    @Test
    fun otherPopupsAreNot() {
        assertFalse(SignInPopup.opensSignIn("ads.example.com", tubi))
        assertFalse(SignInPopup.opensSignIn("www.google.com", tubi))
        assertFalse(SignInPopup.opensSignIn("apple.com", tubi))
        assertFalse(SignInPopup.opensSignIn("eviltubitv.com", tubi))
        assertFalse(SignInPopup.opensSignIn("accounts.google.com.evil.com", tubi))
        assertFalse(SignInPopup.opensSignIn("", tubi))
    }

    @Test
    fun googleRefusals() {
        assertTrue(SignInPopup.googleRefused("https://accounts.google.com/v3/signin/rejected?continue=x", ""))
        assertTrue(SignInPopup.googleRefused("https://accounts.google.com/o/oauth2/auth?x=1", "Error 403: disallowed_useragent"))
        assertTrue(SignInPopup.googleRefused("https://accounts.google.com/signin", "Couldn't sign you in\nThis browser or app may not be secure."))
        assertFalse(SignInPopup.googleRefused("https://accounts.google.com/v3/signin/identifier", "Sign in\nEmail or phone"))
        assertFalse(SignInPopup.googleRefused("https://tubitv.com/disallowed_useragent", "disallowed_useragent"))
    }
}
