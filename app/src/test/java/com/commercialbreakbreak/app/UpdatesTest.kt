package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which release the update check offers, and comparing a release's tag with the installed versionName (no network needed). */
class UpdatesTest {

    private val downloads = "https://github.com/sirkuttin/commercial-break-break/releases/download/"

    private fun release(tag: String, prerelease: Boolean = false, draft: Boolean = false, asset: String? = null) =
        """{"tag_name":"$tag","prerelease":$prerelease,"draft":$draft,"assets":[{"name":"${asset ?: "commercial-break-break-$tag.apk"}",
            "browser_download_url":"$downloads$tag/${asset ?: "commercial-break-break-$tag.apk"}"}]}"""

    private val list = "[" + listOf(
        release("v0.10.0", prerelease = true),
        release("v0.11.0", draft = true),
        release("v0.9.1"),
        release("v0.9.2", asset = "other.apk"),
        release("v0.9.0"),
        """{"tag_name":"config","prerelease":false,"assets":[]}""",
    ).joinToString(",") + "]"

    @Test
    fun stableUsersNeverGetAPreRelease() {
        val found = Updates.newest(list, downloads, beta = false)!!
        assertEquals("0.9.1", found.version)
        assertFalse(found.beta)
    }

    @Test
    fun betaUsersGetTheNewestOfEither() {
        val found = Updates.newest(list, downloads, beta = true)!!
        assertEquals("0.10.0", found.version)
        assertTrue(found.beta)
        // A stable release newer than the beta wins.
        val later = "[" + release("v0.10.0", prerelease = true) + "," + release("v0.10.1") + "]"
        assertEquals("0.10.1", Updates.newest(later, downloads, beta = true)!!.version)
    }

    @Test
    fun theLatestReleaseAnswerIsOneRelease() {
        assertEquals("0.9.1", Updates.newest(release("v0.9.1"), downloads, beta = false)!!.version)
        // An APK from anywhere else isn't taken.
        assertNull(Updates.newest(release("v0.9.1").replace(downloads, "https://example.com/"), downloads, beta = false))
        assertNull(Updates.newest("[]", downloads, beta = true))
    }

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
