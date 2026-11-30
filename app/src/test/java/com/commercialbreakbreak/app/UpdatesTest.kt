package com.commercialbreakbreak.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Comparing a release's tag with the installed versionName (Updates.isNewer). */
class UpdatesTest {

    @Test
    fun aLaterReleaseIsNewer() {
        assertTrue(Updates.isNewer("v0.9.0", "0.8.1"))
        assertTrue(Updates.isNewer("v0.8.2", "0.8.1"))
        assertTrue(Updates.isNewer("v1.0.0", "0.99"))
        // Numbers, not text: 10 is after 9.
        assertTrue(Updates.isNewer("v0.10.0", "0.9"))
    }

    @Test
    fun theSameOrAnEarlierReleaseIsNot() {
        assertFalse(Updates.isNewer("v0.8.1", "0.8.1"))
        assertFalse(Updates.isNewer("v0.8.0", "0.8.1"))
        assertFalse(Updates.isNewer("v0.7.9", "0.8"))
        assertFalse(Updates.isNewer("v0.9.0", "0.10"))
    }

    @Test
    fun missingNumbersAreZero() {
        // versionName "0.5" is tag v0.5.0 (see docs, Releasing).
        assertFalse(Updates.isNewer("v0.5.0", "0.5"))
        assertFalse(Updates.isNewer("0.5", "v0.5.0"))
        assertTrue(Updates.isNewer("v0.5.1", "0.5"))
        assertFalse(Updates.isNewer("v0.5", "0.5.0.0"))
    }

    @Test
    fun theVPrefixIsOptional() {
        assertTrue(Updates.isNewer("0.9.0", "v0.8.1"))
        assertTrue(Updates.isNewer("v0.9.0", "v0.8.1"))
    }

    @Test
    fun aTagThatIsntAVersionIsNeverNewer() {
        assertFalse(Updates.isNewer("latest", "0.8.1"))
        assertFalse(Updates.isNewer("v0.9.0-beta", "0.8.1"))
        assertFalse(Updates.isNewer("v0.9.x", "0.8.1"))
        assertFalse(Updates.isNewer("", "0.8.1"))
    }

    @Test
    fun anInstalledVersionThatIsntOneTakesAnyRelease() {
        assertTrue(Updates.isNewer("v0.9.0", "0.9.0-debug"))
        assertTrue(Updates.isNewer("v0.1.0", "unknown"))
    }
}
