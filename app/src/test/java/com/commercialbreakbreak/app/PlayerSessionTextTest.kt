package com.commercialbreakbreak.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * What the app's player's media session names and shows for a title (a launcher's "Now playing"
 * card): its title, artist and picture, and where the picture comes from for Paramount+ and Pluto TV.
 */
class PlayerSessionTextTest {

    private val still = "https://thumbnails.cbsig.net/CBS_Production_Entertainment_VMS/2025/09/01/JLO_S1_E1_1920x1080.jpg"

    @Test
    fun anEpisodeIsItsOwnTitleByItsSeries() {
        val episode = PlayerTitle("kIDlVhoF0qb18G4ugh0_holK_mxEhBY5", "Stick or Twist", "MobLand", "1", "1", "955369957", still)
        assertEquals(SessionText("Stick or Twist", "MobLand", "S1 E1 · Stick or Twist", still), SessionText.of("Paramount+", episode, episode.artwork))
        // Without its own title: its number, else its series.
        assertEquals("S1 E1", SessionText.of("Paramount+", episode.copy(name = ""), null).title)
        assertEquals("MobLand", SessionText.of("Paramount+", episode.copy(name = "", season = null, episode = null), null).title)
    }

    @Test
    fun aFilmIsItsTitleByTheService() {
        val film = PlayerTitle("ALVE01KZYT03JWE92VR0HVJ0PPJM5J", "Scary Movie")
        assertEquals(SessionText("Scary Movie", "Paramount+", null, null), SessionText.of("Paramount+", film, null))
        // Nothing known: the service's name, never empty.
        assertEquals("Pluto TV", SessionText.of("Pluto TV", PlayerTitle("60f5f9fe0bb675001324c3ee", ""), null).title)
    }

    @Test
    fun onlyAnHttpsPictureIsKept() {
        assertEquals(still, SessionText.of("Paramount+", PlayerTitle("x", "y"), still).artwork)
        assertNull(SessionText.of("Paramount+", PlayerTitle("x", "y"), "http://example.com/a.jpg").artwork)
        assertNull(SessionText.of("Paramount+", PlayerTitle("x", "y"), "javascript:alert(1)").artwork)
        assertNull(SessionText.of("Paramount+", PlayerTitle("x", "y"), "https://example.com/a b.jpg").artwork)
    }

    @Test
    fun aParamountTvHandOverCarriesThePictureThePageRead() {
        val request = ParamountNative.parseTv("""{"type":"title","contentId":"kIDlVhoF0qb18G4ugh0_holK_mxEhBY5","start":150,
            "title":{"name":"Stick or Twist","series":"MobLand","season":"1","episode":"1","showId":"955369957","fullEpisode":true,"artwork":"$still"}}""")!!
        assertEquals(still, request.title.artwork)
        // An address that isn't https is dropped.
        val plain = ParamountNative.parseTv("""{"type":"title","contentId":"kIDlVhoF0qb18G4ugh0_holK_mxEhBY5","title":{"name":"A","artwork":"http://x/a.jpg"}}""")!!
        assertNull(plain.title.artwork)
    }

    @Test
    fun theAppsApiVideoItemNamesTheThumbnail() {
        // video/cid/<id>.json, as the Android TV app reads a title (the shape yt-dlp reads too).
        val answer = """{"success":true,"itemList":[
            {"contentId":"other000000","thumbnail":"https://example.com/other.jpg"},
            {"contentId":"kIDlVhoF0qb18G4ugh0_holK_mxEhBY5","label":"Stick or Twist","thumbnail":"$still"}]}"""
        assertEquals(still, ParamountSession.parsePicture(answer, "kIDlVhoF0qb18G4ugh0_holK_mxEhBY5"))
        // An item list that doesn't name the id: its first picture.
        assertEquals("https://example.com/other.jpg", ParamountSession.parsePicture(answer, "notThere0000"))
        assertNull(ParamountSession.parsePicture("""{"success":false}""", "kIDlVhoF0qb18G4ugh0_holK_mxEhBY5"))
    }

    @Test
    fun picturesInTheTvAppsItemShapes() {
        assertEquals(still, PlayerTitle.pictureOf(JSONObject().put("thumbnail", still)))
        // Pluto's older catalogue: an object with a path.
        assertEquals("https://images.pluto.tv/episodes/x/featuredImage.jpg",
            PlayerTitle.pictureOf(JSONObject("""{"featuredImage":{"path":"https://images.pluto.tv/episodes/x/featuredImage.jpg"}}""")))
        assertNull(PlayerTitle.pictureOf(JSONObject("""{"thumbnail":"","image":"/relative.jpg"}""")))
        assertNull(PlayerTitle.pictureOf(null))
    }

    @Test
    fun plutosPictureIsTheHandOversElseItsStill() {
        val page = PlutoSession.PageStart("https://app-lgwebos.pluto.tv/apps-api/v3.1/lg/platform/start.json?at=AB&locale=en-US", "{}")
        val message = JSONObject().put("type", "play").put("contentId", "60f5f9fe0bb675001324c3ee")
            .put("title", JSONObject().put("name", "The New Housekeeper").put("series", "The Andy Griffith Show")
                .put("artwork", "https://images.pluto.tv/episodes/60f5f9fe0bb675001324c3ee/featuredImage.jpg"))
            .put("startUrl", page.url).put("startBody", page.body)
        val named = PlutoNative.parse(message.toString())!!
        assertEquals("https://images.pluto.tv/episodes/60f5f9fe0bb675001324c3ee/featuredImage.jpg", named.title.artwork)
        val source = PlutoSource(android.content.ContextWrapper(null), named, "ua")
        assertEquals(named.title.artwork, source.artwork(named.title))
        // None named: the 16:9 still on Pluto's image server.
        val plain = named.title.copy(artwork = null)
        assertEquals("https://images.pluto.tv/episodes/60f5f9fe0bb675001324c3ee/screenshot16_9.jpg?w=640", source.artwork(plain))
        // An episode as the session shows it: its title, by its series, with the picture.
        assertEquals(SessionText("The New Housekeeper", "The Andy Griffith Show", "The New Housekeeper", named.title.artwork),
            SessionText.of(source.serviceName, named.title, source.artwork(named.title)))
    }

    @Test
    fun theNextEpisodeAnswerNamesItsPicture() {
        val answer = """{"recommendations":[{"contentType":"SHOW","title":"Manhunt","contentId":"60e636fbab3ca3001364bf95",""" +
            """"showId":1550011,"thumbnail":"https://example.com/manhunt.jpg","contentCANDetails":{"seasonNum":"1","episodeNum":"2","seriesTitle":"The Andy Griffith Show"}}]}"""
        assertEquals("https://example.com/manhunt.jpg", PlutoSession.parseNext(answer, "1550011")!!.artwork)
    }
}
