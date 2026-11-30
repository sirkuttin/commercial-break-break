package com.commercialbreakbreak.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Google's refusals to sign in (which popups are shown: see [LinksTest]). */
class SignInPopupTest {

    @Test
    fun googleRefusals() {
        assertTrue(SignInPopup.googleRefused("https://accounts.google.com/v3/signin/rejected?continue=x", ""))
        assertTrue(SignInPopup.googleRefused("https://accounts.google.com/o/oauth2/auth?x=1", "Error 403: disallowed_useragent"))
        assertTrue(SignInPopup.googleRefused("https://accounts.google.com/signin", "Couldn't sign you in\nThis browser or app may not be secure."))
        assertFalse(SignInPopup.googleRefused("https://accounts.google.com/v3/signin/identifier", "Sign in\nEmail or phone"))
        assertFalse(SignInPopup.googleRefused("https://tubitv.com/disallowed_useragent", "disallowed_useragent"))
    }
}
