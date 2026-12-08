package com.commercialbreakbreak.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Settings screen's rules that live in the registry (no device needed). */
class ModsTest {

    private val sponsorBlock = Mods.byId("youtube.sponsorblock")!!

    @Test
    fun askBecomesOn() {
        // "Ask" is gone: a stored "ask" still skips the segment, and the highlight is jumped to.
        val intro = sponsorBlock.choices.first { it.key == "intro" }
        assertEquals("skip", intro.read("ask"))
        assertEquals("off", intro.read("off"))
        assertNull(intro.read(null))
        assertNull(intro.read("nonsense"))
        assertEquals("on", sponsorBlock.choices.first { it.key == "highlight" }.read("ask"))
    }

    @Test
    fun skipsAreSwitches() {
        for (choice in sponsorBlock.choices) assertTrue(choice.key, choice.isSwitch)
        assertEquals(listOf("sponsor", "selfpromo", "interaction"),
            sponsorBlock.choices.filter { it.defaultFor("youtube") != Mods.OFF }.map { it.key })
        // Off-topic music only on YouTube Music.
        assertFalse(sponsorBlock.choicesFor("youtube").any { it.key == "music_offtopic" })
        assertEquals("Jump to the best part", sponsorBlock.choicesFor("youtube").last().title)
    }

    @Test
    fun plutoWelcomeSkipOnTvs() {
        val skip = Mods.byId("pluto.skipWelcome")!!
        assertTrue(skip.appliesTo("pluto", tv = true))
        assertFalse(skip.appliesTo("pluto", tv = false))
        assertTrue(skip.default(tv = true))
        assertEquals(listOf("pluto-welcome.js"), skip.tvAssets)
    }

    @Test
    fun nextEpisodeIsAChildSwitch() {
        val skipIntro = Mods.byId("tubi.skipIntro")!!
        assertNull(skipIntro.choicesPage)
        assertTrue(skipIntro.choices.single().isSwitch)
        assertEquals("on", skipIntro.choices.single().onValue)
    }

    @Test
    fun sleepTimerLast() {
        for (tv in listOf(true, false)) {
            val ids = Mods.of("youtube", tv).map { it.id }
            assertEquals(SleepTimer.ID, ids.last())
            assertEquals("youtube.ads", ids.first())
        }
        assertEquals(listOf("15 minutes", "30 minutes", "45 minutes", "1 hour", "1½ hours", "2 hours"),
            SleepTimer.LENGTHS.map { SleepTimer.lengthLabel(it) })
    }

    @Test
    fun creditLines() {
        assertEquals("Skips use SponsorBlock (sponsor.ajay.app). Ad removal is based on youtube-webos and TizenTube.",
            Mods.creditLine(Mods.of("youtube", true)))
        assertEquals("Ad removal follows uBlock Origin's and EasyList's rules.", Mods.creditLine(Mods.of("x", false)))
        assertNull(Mods.creditLine(Mods.of("tubi", true)))
    }

    @Test
    fun appPromptsOnPhonesOnly() {
        val prompts = Mods.byId("youtube.appPrompts")!!
        for (service in listOf("youtube", "ytmusic")) {
            assertTrue(prompts.appliesTo(service, tv = false))
            assertFalse(prompts.appliesTo(service, tv = true))
        }
        assertFalse(prompts.appliesTo("tubi", tv = false))
        assertTrue(prompts.default(tv = false))
        // Its data part lives in youtube-ads.js, so that script comes with it even with ads kept.
        assertEquals(listOf("youtube-ads.js", "youtube-prompts.js", "youtube-prompts.css"), prompts.phoneAssets)
    }

    @Test
    fun spotifyAppPromptsOnPhonesOnly() {
        val prompts = Mods.byId("spotify.appPrompts")!!
        assertTrue(prompts.appliesTo("spotify", tv = false))
        assertFalse(prompts.appliesTo("spotify", tv = true))
        assertFalse(prompts.appliesTo("soundcloud", tv = false))
        assertTrue(prompts.default(tv = false))
        assertEquals(listOf("spotify-prompts.js", "spotify-prompts.css"), prompts.phoneAssets)
    }

    @Test
    fun xAndSoundCloudAppPromptsOnPhonesOnly() {
        for (service in listOf("x", "soundcloud")) {
            val prompts = Mods.byId("$service.appPrompts")!!
            assertTrue(prompts.appliesTo(service, tv = false))
            assertFalse(prompts.appliesTo(service, tv = true))
            assertTrue(prompts.default(tv = false))
            assertEquals(listOf("app-prompts.js"), prompts.phoneAssets)
        }
        assertFalse(Mods.byId("x.appPrompts")!!.appliesTo("soundcloud", tv = false))
    }

    @Test
    fun spotifyAsksFirst() {
        val spotify = Mods.byId("spotify.ads")!!
        assertFalse(spotify.default(tv = false))
        assertEquals("Remove ads on Spotify?", spotify.riskTitle)
        assertEquals("Spotify may close accounts that block ads.", spotify.riskLine)
    }

    @Test
    fun backgroundPlaySettingMatchesServices() {
        // The setting is what turns background play on: a service with backgroundPlay but without
        // the setting never gets it (Pluto TV once had no notification for that reason). It covers
        // the app's own player too, for the services whose titles play there on phones
        // (NativePlayerSession): Paramount+'s. Offered nowhere else.
        val mod = Mods.byId(NativePlayerSession.BACKGROUND_PLAY)!!
        assertFalse(mod.tv)
        assertTrue(mod.default(tv = false))
        val player = NativePlayer.MODS.map { Mods.byId(it)!! }.filter { it.phone }.flatMap { it.services.orEmpty() }.toSet()
        assertTrue("paramount" in player)
        for (id in Mods.all.flatMap { it.services.orEmpty() }.toSet() - Mods.SCREENS) {
            val service = Service.byId(id)!!
            assertEquals(id, service.phone?.backgroundPlay == true || id in player, mod.appliesTo(id, tv = false))
        }
        assertTrue(Service.byId("pluto")!!.forPhone().backgroundPlay)
    }

    @Test
    fun controllerScreen() {
        // The Controller screen lists its own settings in order, TV only, and none of a service's
        // (the sleep timer, for every service, stays off it); no service lists them.
        assertEquals(listOf(ControllerSettings.HINTS, ControllerSettings.CARD, ControllerSettings.STYLE),
            Mods.of(ControllerSettings.SCREEN, tv = true).map { it.id })
        assertTrue(Mods.of(ControllerSettings.SCREEN, tv = false).isEmpty())
        for (service in listOf("youtube", "tubi", "pluto", "paramount")) {
            assertFalse(Mods.of(service, tv = true).any { it.group == Mods.Group.CONTROLLER })
            assertEquals(SleepTimer.ID, Mods.of(service, tv = true).last().id)
        }
        val hints = Mods.byId(ControllerSettings.HINTS)!!
        assertTrue(hints.default(tv = true))
        assertTrue(hints.choices.isEmpty())
        val style = Mods.byId(ControllerSettings.STYLE)!!.choices.single()
        assertEquals(ControllerSettings.AUTO, style.default)
        assertFalse(style.isSwitch)
        assertEquals(listOf("Automatic", "Xbox / Shield", "PlayStation", "Nintendo"), style.values.map { it.second })
    }
}
