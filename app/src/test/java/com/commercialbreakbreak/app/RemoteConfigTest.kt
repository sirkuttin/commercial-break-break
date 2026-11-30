package com.commercialbreakbreak.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/** The remote config's checks: signature, parsing, the kill switch (no device needed). */
class RemoteConfigTest {

    /**
     * Made by tools/config.ps1 with a throwaway test key (its private half was never kept): the app's
     * check must accept what the tool signs.
     */
    private val toolKeys = mapOf(
        "d55be8eb" to "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEilQ/FJ4iDzmP9hXqlt44Zu/sMUcmtbckRj8UirJgE0Zb8AOIDOj66+XTsKMt+dCOnrQlW2X8iQdQmiEoUcC8og==",
    )
    private val toolSigned = """{"format":"cb2-config-1","key":"d55be8eb","payload":"eyJhcHAiOiJjb21tZXJjaWFsLWJyZWFrLWJyZWFrIiwic2VyaWFsIjoxLCJpc3N1ZWQiOiIyMDI2LTExLTMwVDA0OjA1OjQ2WiIsIm1pblZlcnNpb24iOnsidmVyc2lvbiI6IjAuOS4wIiwibWVzc2FnZSI6IlBsdXRvIG5lZWRzIDAuOS4ifSwib2ZmIjp7InBsdXRvLm5hdGl2ZVBsYXllciI6IlBsdXRvIGNoYW5nZWQgc29tZXRoaW5nLiIsInR1Yml8dHViaS5hZHMiOiIiLCJ5b3V0dWJlLnNwb25zb3JibG9jay5pbnRybyI6IiJ9LCJ2YWx1ZXMiOnsidWEueW91dHViZSI6IlRlc3QgVUEvMS4wIiwicGFyYW1vdW50LnNhbHQiOiIwMDAxMDIwMzA0MDUwNjA3MDgwOTBhMGIwYzBkMGUwZjEwMTExMjEzMTQxNTE2MTcxODE5MWExYjFjMWQxZTFmIiwicGFyYW1vdW50LnByZWZpeCI6IjF8IiwicGFyYW1vdW50LnNlY3JldCI6InMzY3JldCIsInJlcG9ydFJlbGF5IjoiaHR0cHM6Ly9yZWxheS5leGFtcGxlLndvcmtlcnMuZGV2L3JlcG9ydCJ9fQ==","signature":"MEYCIQCoVHDhA4BlAcCoIvYHqU5QwbIaj61r4sF6Iomlfxu7NAIhAKXv886zguHoDZgFQKDqepLus9MSSoygfszuKj/PAVbp"}"""

    private val pair: KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val keys = mapOf("t" to Base64.getEncoder().encodeToString(pair.public.encoded))

    /** A file as the tool makes it, signed with [pair]. */
    private fun signed(payload: String, keyId: String = "t", tamper: Boolean = false): String {
        val bytes = payload.toByteArray()
        val signature = Signature.getInstance("SHA256withECDSA").apply { initSign(pair.private); update(bytes) }.sign()
        val sent = if (tamper) payload.replace("\"serial\":1", "\"serial\":9").toByteArray() else bytes
        return JSONObject().put("format", "cb2-config-1").put("key", keyId)
            .put("payload", Base64.getEncoder().encodeToString(sent))
            .put("signature", Base64.getEncoder().encodeToString(signature)).toString()
    }

    private val payload = """{"app":"commercial-break-break","serial":1,"off":{"pluto.nativePlayer":"Back soon."},"values":{"ua.pluto":"UA/1"}}"""

    @Test
    fun whatTheToolSignsIsAccepted() {
        val config = RemoteConfig.verify(toolSigned, toolKeys)!!
        assertEquals(1L, config.serial)
        assertEquals("0.9.0", config.minVersion)
        assertEquals("Pluto needs 0.9.", config.minVersionMessage)
        assertEquals("Pluto changed something.", config.offReason("pluto", "pluto.nativePlayer"))
        assertEquals("Test UA/1.0", config.values["ua.youtube"])
        assertEquals("https://relay.example.workers.dev/report", config.values[RemoteConfig.REPORT_RELAY])
        // Not by the app's own key.
        assertNull(RemoteConfig.verify(toolSigned))
    }

    @Test
    fun aBadSignatureIsIgnored() {
        assertNotNull(RemoteConfig.verify(signed(payload), keys))
        assertNull(RemoteConfig.verify(signed(payload, tamper = true), keys))
        assertNull(RemoteConfig.verify(signed(payload, keyId = "other"), keys))
        val otherKey = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        assertNull(RemoteConfig.verify(signed(payload), mapOf("t" to Base64.getEncoder().encodeToString(otherKey.public.encoded))))
        val broken = JSONObject(signed(payload)).put("signature", "AAAA").toString()
        assertNull(RemoteConfig.verify(broken, keys))
        assertNull(RemoteConfig.verify("not json", keys))
        assertNull(RemoteConfig.verify(JSONObject(signed(payload)).put("format", "cb2-config-2").toString(), keys))
    }

    @Test
    fun anotherAppsConfigIsIgnored() {
        assertNull(RemoteConfig.verify(signed(payload.replace("commercial-break-break", "something-else")), keys))
    }

    @Test
    fun unknownNamesAreIgnoredAndBadValuesDropped() {
        val config = RemoteConfig.parse(
            """{"app":"commercial-break-break","serial":3,"script":"alert(1)","values":{
                "ua.youtube":"Good/1","unknown":"x","paramount.api":"http://evil.example/","pluto.stitcher":"https://ipv4.pluto.tv/x",
                "paramount.salt":"zz","paramount.platform":"androidtv","ua.pluto":"bad\nline","reportRelay":"","paramount.prefix":7}}""",
        )!!
        assertEquals(
            mapOf("ua.youtube" to "Good/1", "pluto.stitcher" to "https://ipv4.pluto.tv/x", "paramount.platform" to "androidtv", "reportRelay" to ""),
            config.values,
        )
        // An endpoint on another domain is not one of the service's.
        assertNull(RemoteConfig.parse("""{"app":"commercial-break-break","values":{"paramount.api":"https://paramountplus.com.evil.example/"}}""")!!.values["paramount.api"])
        assertEquals("https://www.paramountplus.com/apps-api",
            RemoteConfig.parse("""{"app":"commercial-break-break","values":{"paramount.api":"https://www.paramountplus.com/apps-api"}}""")!!.values["paramount.api"])
        // A minimum version that isn't one is ignored.
        assertNull(RemoteConfig.parse("""{"app":"commercial-break-break","minVersion":{"version":"soon"}}""")!!.minVersion)
    }

    @Test
    fun theKillSwitch() {
        val config = RemoteConfig.parse(
            """{"app":"commercial-break-break","off":{"pluto.nativePlayer":"Back soon.","tubi|tubi.ads":"","youtube.sponsorblock.intro":"","bad id!":"x"}}""",
        )!!
        assertEquals("Back soon.", config.offReason("pluto", "pluto.nativePlayer"))
        // One service's only.
        assertNotNull(config.offReason("tubi", "tubi.ads"))
        assertNull(config.offReason("other", "tubi.ads"))
        assertNull(config.offReason("youtube", "youtube.ads"))
        // One option of a mod, not the mod.
        assertTrue(config.optionOff("youtube", "youtube.sponsorblock", "intro"))
        assertFalse(config.optionOff("youtube", "youtube.sponsorblock", "sponsor"))
        assertNull(config.offReason("youtube", "youtube.sponsorblock"))
        assertFalse("bad id!" in config.off)
        // Nothing is off without a config.
        assertNull(RemoteConfig.NONE.offReason("pluto", "pluto.nativePlayer"))
    }

    @Test
    fun anOlderConfigNeverReplacesANewer() {
        val one = RemoteConfig.parse("""{"app":"commercial-break-break","serial":1}""")!!
        val two = RemoteConfig.parse("""{"app":"commercial-break-break","serial":2}""")!!
        assertTrue(RemoteConfig.replaces(two, one))
        assertTrue(RemoteConfig.replaces(one, one))
        assertFalse(RemoteConfig.replaces(one, two))
        assertTrue(RemoteConfig.replaces(one, null))
    }

    /**
     * The 0.9.0 regression (ZenFone 8, Paramount+ "error code: 3304"): on the first run after an
     * update there is no stored config, so the open service read paramount.nativePlayer as "Not
     * available yet" and never added the hand-over script; the config fetched moments later wasn't
     * passed on, and Resume played in the website. A config taken must tell the open screens, and
     * turn on what waited for its values.
     */
    @Test
    fun takenConfigTellsOpenScreensAndTurnsOnWhatWaited() {
        val before = RemoteConfig.NONE
        assertEquals(RemoteConfig.WAITING, before.offReason("paramount", ParamountNative.MOD))
        val keys = mapOf("paramount.salt" to "0".repeat(64), "paramount.prefix" to "1|", "paramount.secret" to "s")
        val config = RemoteConfig.Config(5, null, null, emptyMap(), keys)
        var told = 0
        val listener: () -> Unit = {
            told++
            assertNull(RemoteConfig.current().offReason("paramount", ParamountNative.MOD))
        }
        RemoteConfig.taken.add(listener)
        try {
            RemoteConfig.take(config)
        } finally {
            RemoteConfig.taken.remove(listener)
        }
        assertEquals(1, told)
        assertNull(RemoteConfig.current().offReason("paramount", ParamountNative.TV_MOD))
    }
}
