package com.commercialbreakbreak.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ad-blocking rules (Requests.isAd) and which Pluto manifests are cut (Requests.isPlutoTitle). */
class RequestsTest {

    private fun tv(host: String, path: String = "/") = Requests.isAd("tubi", false, host, path)
    private fun phone(service: String, host: String, path: String? = "/") = Requests.isAd(service, true, host, path)

    @Test
    fun tubisAdServerAndAdVideosAreBlocked() {
        assertTrue(tv("rainmaker.production-public.tubi.io"))
        assertTrue(tv("rainmaker2.production-public.tubi.io"))
        assertTrue(tv("ark.tubi.video"))
    }

    @Test
    fun tubisOwnServersOnTheSameDomainAreAllowed() {
        // Only rainmaker* is the ad server; the rest of production-public.tubi.io is the app.
        assertFalse(tv("uapi.production-public.tubi.io"))
        assertFalse(tv("account.production-public.tubi.io"))
        assertFalse(tv("production-public.tubi.io"))
        assertFalse(tv("tubitv.com"))
        assertFalse(tv("ott-firetv-hyb.production-public.tubi.io"))
    }

    @Test
    fun wildcardsMatchTheDomainAndItsSubdomainsOnly() {
        assertTrue(tv("doubleclick.net"))
        assertTrue(tv("securepubads.g.doubleclick.net"))
        assertTrue(tv("aax.amazon-adsystem.com"))
        assertTrue(tv("imasdk.googleapis.com"))
        // Not a subdomain, only a name ending the same way.
        assertFalse(tv("notdoubleclick.net"))
        assertFalse(tv("doubleclick.net.example.com"))
        // Google's other APIs stay.
        assertFalse(tv("www.googleapis.com"))
        assertFalse(tv("www.youtube.com"))
    }

    @Test
    fun phonesUseEachWebsitesOwnRules() {
        assertTrue(phone("tubi", "rainmaker.production-public.tubi.io"))
        assertTrue(phone("pluto", "service-ad-image.prd.pluto.tv"))
        assertFalse(phone("pluto", "service-stitcher-ipv4.clusters.pluto.tv"))
        assertTrue(phone("soundcloud", "promoted.soundcloud.com"))
        assertTrue(phone("spotify", "adeventtracker.spotify.com"))
        // YouTube's ads are removed from its data, not blocked (blocking can set off its checks).
        assertFalse(phone("youtube", "securepubads.g.doubleclick.net"))
        assertFalse(phone("youtube", "www.youtube.com", "/pagead/"))
        // A service without rules blocks nothing.
        assertFalse(phone("bluesky", "ads.example.com"))
    }

    @Test
    fun adPathsOnTheServicesOwnHostsAreBlockedAndTheRestAllowed() {
        assertTrue(phone("soundcloud", "api-mobi.soundcloud.com", "/audio-ads"))
        assertTrue(phone("soundcloud", "api-mobi.soundcloud.com", "/audio-ads/track"))
        assertFalse(phone("soundcloud", "api-mobi.soundcloud.com", "/tracks/123"))
        assertFalse(phone("soundcloud", "soundcloud.com.example.com", "/audio-ads"))
        assertTrue(phone("spotify", "spclient.wg.spotify.com", "/ad-logic/state"))
        assertFalse(phone("spotify", "spclient.wg.spotify.com", "/metadata/4/track"))
        // A path rule needs a path.
        assertFalse(phone("spotify", "spclient.wg.spotify.com", null))
        // The TV rules have no path rules.
        assertFalse(Requests.isAd("soundcloud", false, "api-mobi.soundcloud.com", "/audio-ads"))
    }

    @Test
    fun onlyPlutosOnDemandManifestsAreCut() {
        assertTrue(Requests.isPlutoTitle(false, "service-stitcher-ipv4.clusters.pluto.tv",
            "/apps-api/playout/abc123/stitch/dash/episode/6924978653126d02e28ccead/main.mpd"))
        // Live channels keep their manifests.
        assertFalse(Requests.isPlutoTitle(false, "service-stitcher-ipv4.clusters.pluto.tv",
            "/apps-api/playout/abc123/stitch/dash/channel/5f88accd377682001a58c3ca/main.mpd"))
        // The website's path, on a phone only.
        val web = "/api/tn/video/playout/abc123/stitch/dash/episode/6924978653126d02e28ccead/main.mpd"
        assertTrue(Requests.isPlutoTitle(true, "cfd-v4-service-stitcher-dash-use1-1.prd.pluto.tv", web))
        assertFalse(Requests.isPlutoTitle(false, "cfd-v4-service-stitcher-dash-use1-1.prd.pluto.tv", web))
        // Another host with the same path.
        assertFalse(Requests.isPlutoTitle(false, "example.com", "/apps-api/playout/abc123/stitch/dash/episode/x/main.mpd"))
        assertFalse(Requests.isPlutoTitle(false, "pluto.tv.example.com", "/apps-api/playout/abc123/stitch/dash/episode/x/main.mpd"))
    }
}
