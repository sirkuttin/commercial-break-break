package com.commercialbreakbreak.launcher

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Version comparison and reading GitHub's release answer, for both updates. */
class ReleasesTest {
    private val cb2 = "commercial-break-break-v"
    private val launcher = "commercial-break-launcher-v"
    private val downloads = "https://github.com/sirkuttin/commercial-break-break/releases/download/"

    private fun json(
        tag: String = "v0.9.1", name: String = "${cb2}0.9.1.apk", url: String = "${downloads}v0.9.1/$name",
        draft: Boolean = false, prerelease: Boolean = false,
    ) = JSONObject().put("tag_name", tag).put("draft", draft).put("prerelease", prerelease)
        .put("assets", JSONArray().put(JSONObject().put("name", name).put("browser_download_url", url)))

    private fun read(json: JSONObject, prefix: String = cb2) = Cb2Updates.release(json, downloads, prefix)

    @Test fun laterVersionsAreNewer() {
        assertTrue(Cb2Updates.isNewer("0.9.1", "0.9.0"))
        assertTrue(Cb2Updates.isNewer("0.10", "0.9.9"))
        assertTrue(Cb2Updates.isNewer("v1.0", "0.9"))
        assertTrue(Cb2Updates.isNewer("0.9.0.1", "0.9"))
    }

    @Test fun sameOrOlderVersionsAreNot() {
        assertFalse(Cb2Updates.isNewer("0.9", "0.9.0"))
        assertFalse(Cb2Updates.isNewer("v0.9.0", "0.9.0"))
        assertFalse(Cb2Updates.isNewer("0.9.0", "0.9.1"))
    }

    @Test fun unreadableVersions() {
        assertFalse(Cb2Updates.isNewer("1.0-beta", "0.9"))
        assertFalse(Cb2Updates.isNewer("", "0.9"))
        // Nothing to compare with: offered.
        assertTrue(Cb2Updates.isNewer("0.9", null))
        assertTrue(Cb2Updates.isNewer("0.9", "dev"))
    }

    @Test fun readsARelease() {
        val release = read(json())!!
        assertEquals("0.9.1", release.version)
        assertEquals("${downloads}v0.9.1/${cb2}0.9.1.apk", release.apkUrl)
    }

    @Test fun readsALauncherRelease() {
        assertEquals("0.9.1", read(json(name = "${launcher}0.9.1.apk"), launcher)!!.version)
    }

    @Test fun refusesPrereleaseAndDraft() {
        assertNull(read(json(prerelease = true)))
        assertNull(read(json(draft = true)))
    }

    @Test fun refusesWrongAssetName() {
        assertNull(read(json(name = "${cb2}0.9.0.apk")))
        assertNull(read(json(name = "other.apk")))
        assertNull(read(json(name = "${launcher}0.9.1.apk"), cb2))
        assertNull(read(json(), launcher))
    }

    @Test fun refusesWrongDownloadAddress() {
        assertNull(read(json(url = "https://example.com/${cb2}0.9.1.apk")))
        assertNull(read(json(url = "http://github.com/sirkuttin/commercial-break-break/releases/download/v0.9.1/a.apk")))
        assertNull(read(json(url = "https://github.com/someone/else/releases/download/v0.9.1/${cb2}0.9.1.apk")))
    }

    @Test fun refusesAnswersThatAreNotReleases() {
        assertNull(read(json(tag = "latest")))
        assertNull(read(JSONObject()))
        assertNull(read(JSONObject().put("tag_name", "v1.0")))
        assertNull(read(JSONObject().put("tag_name", "v1.0").put("assets", JSONArray())))
    }

    @Test fun findsTheApkAmongOtherAssets() {
        val json = json()
        val apk = json.getJSONArray("assets").getJSONObject(0)
        json.put("assets", JSONArray().put("junk").put(JSONObject().put("name", "mapping.txt")).put(apk))
        assertEquals("0.9.1", read(json)!!.version)
    }
}
