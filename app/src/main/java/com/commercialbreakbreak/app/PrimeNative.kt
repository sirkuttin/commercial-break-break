package com.commercialbreakbreak.app

import android.webkit.CookieManager
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Prime Video's movies and episodes in the app's own player ([NativePlayerActivity]), for the
 * primevideo.nativePlayer mod (TVs with hardware Widevine; off by default while it is tried out):
 * the page's hand-over (primevideo-native.js) and [PrimeSource].
 *
 * What the website's player is given for a title (GetVodPlaybackResources, read by the page script):
 * its pieces, each a plain DASH manifest on Amazon's CDN (the ad breaks are the "Remote" items
 * between them, left out), and a session token; the page's request carries the title's playback
 * envelope. The licence is Amazon's JSON request (GetWidevineLicense) with the page's cookies:
 * `{includeHdcpTestKey, playbackEnvelope, sessionHandoffToken, licenseChallenge}` (the challenge in
 * base64), answered with `{widevineLicense: {license}}`. Checked on the onn, 2026-12-07: the
 * manifests and their segments load without a token.
 */
object PrimeNative {

    const val MOD = "primevideo.nativePlayer"
    const val SCRIPT = "primevideo-native.js"
    const val CHANNEL = "cb2Prime"

    /** True if Prime Video's titles go to the app's player here (the mod is on, a TV with L1). */
    fun enabled(service: Service, mods: Mods.State, tv: Boolean) =
        tv && service.id == "primevideo" && mods.on(MOD) && NativePlayer.hardwareL1()

    /** A piece of the title: its manifest and where it starts and ends in the title (ms). */
    data class Piece(val manifest: String, val startMs: Long, val endMs: Long)

    /** The page's hand-over (see primevideo-native.js). */
    data class Request(
        val title: PlayerTitle,
        /** Where the page had started it (s): Amazon's resume point. */
        val position: Double,
        val license: String,
        val envelope: String,
        val handoff: String,
        val pieces: List<Piece>,
    )

    /** The page's message, or null if it isn't a usable hand-over. Only Amazon's own addresses are taken. */
    fun parse(message: String): Request? = runCatching {
        val json = JSONObject(message)
        if (json.optString("type") != "play") return null
        val id = json.optString("titleId").ifEmpty { return null }
        val license = json.optString("license").takeIf { amazon(it, "atv-ps.primevideo.com") } ?: return null
        val array = json.optJSONArray("mains") ?: return null
        val pieces = (0 until array.length()).mapNotNull { i ->
            val p = array.optJSONObject(i) ?: return@mapNotNull null
            val url = p.optString("url").takeIf { amazon(it, null) } ?: return@mapNotNull null
            Piece(url, p.optLong("startMs"), p.optLong("endMs"))
        }.filter { it.endMs > it.startMs }.sortedBy { it.startMs }
        if (pieces.isEmpty()) return null
        val t = json.optJSONObject("title") ?: JSONObject()
        fun text(key: String) = t.optString(key).ifEmpty { null }?.takeIf { it != "null" }
        Request(
            PlayerTitle(id, text("name").orEmpty(), text("series"), text("season"), text("episode")),
            json.optDouble("position", 0.0).takeIf { it.isFinite() && it >= 0 } ?: 0.0,
            license,
            json.optString("envelope").ifEmpty { return null },
            json.optString("handoff").ifEmpty { return null },
            pieces,
        )
    }.getOrNull()

    /** An https address on Amazon's own hosts ([host], or any of Amazon's video CDNs when null). */
    private fun amazon(url: String, host: String?): Boolean {
        val h = runCatching { URL(url) }.getOrNull()?.takeIf { it.protocol == "https" }?.host?.lowercase() ?: return false
        return if (host != null) h == host else h.endsWith(".pv-cdn.net") || h.endsWith(".akamaized.net") || h.endsWith(".cloudfront.net")
    }

    /** The licence request's body: the challenge (base64) with the title's envelope and session token. */
    fun licenseBody(request: Request, challenge: ByteArray): String = JSONObject()
        .put("includeHdcpTestKey", true)
        .put("playbackEnvelope", request.envelope)
        .put("sessionHandoffToken", request.handoff)
        .put("licenseChallenge", java.util.Base64.getEncoder().encodeToString(challenge))
        .toString()

    /** The licence in Amazon's answer; throws with its error if there is none. */
    fun license(answer: String): ByteArray {
        val json = runCatching { JSONObject(answer) }.getOrNull() ?: throw IOException("licence: not JSON")
        val license = json.optJSONObject("widevineLicense")?.optString("license").orEmpty()
        if (license.isEmpty()) throw IOException("licence refused: ${answer.take(200)}")
        return java.util.Base64.getDecoder().decode(license)
    }
}

/** Prime Video's title handed over by its page (see [PrimeNative]). */
class PrimeSource(
    private val request: PrimeNative.Request,
    private val userAgent: String,
) : PlayerSource {
    override val service = "primevideo"
    override val serviceName = "Prime Video"
    override val page = PrimeVideoCB2::class.java
    override val first get() = request.title
    override val pageStart get() = request.position.toLong()
    override val restart = false
    override val pageCanPlay = true
    override val words = PlayerSource.Words(
        starting = "Starting…",
        retrying = "Trying again…",
        playerName = "Player",
        back = "Back to Prime Video",
        pagePlays = "Our player didn't start. Playing in Prime Video's own player.",
        pageGoesOn = "Playback stopped. Continuing in Prime Video's own player.",
    )

    override fun stream(title: PlayerTitle, way: Int): PlayerStream? {
        if (way > 0 || title.id != request.title.id) return null
        Cb2Log.i("CB2player", "Prime Video pieces (s): " + request.pieces.joinToString(", ") { "${it.startMs / 1000}-${it.endMs / 1000}" })
        val headers = mapOf("Origin" to ORIGIN, "Referer" to "$ORIGIN/")
        return PlayerStream(
            manifest = request.pieces.first().manifest,
            license = request.license,
            licenseHeaders = emptyMap(),
            headers = headers,
            userAgent = userAgent,
            describe = "Prime Video, ${request.pieces.size} piece(s)",
            pieces = request.pieces.map { PlayerPiece(it.manifest, it.endMs - it.startMs) },
            licenseRequest = { challenge -> requestLicense(challenge) },
        )
    }

    /** Asks Amazon for the licence as the website does (its cookies, its JSON); loader thread. */
    private fun requestLicense(challenge: ByteArray): ByteArray {
        val connection = URL(request.license).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "text/plain;charset=UTF-8")
            connection.setRequestProperty("User-Agent", userAgent)
            connection.setRequestProperty("Origin", ORIGIN)
            connection.setRequestProperty("Referer", "$ORIGIN/")
            CookieManager.getInstance().getCookie(request.license)?.let { connection.setRequestProperty("Cookie", it) }
            connection.outputStream.use { it.write(PrimeNative.licenseBody(request, challenge).toByteArray()) }
            val status = connection.responseCode
            val answer = (if (status < 400) connection.inputStream else connection.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            if (status >= 400) throw IOException("licence HTTP $status: ${answer.take(200)}")
            return PrimeNative.license(answer)
        } finally {
            connection.disconnect()
        }
    }

    override fun next(title: PlayerTitle): PlayerTitle? = null

    private companion object {
        const val ORIGIN = "https://www.primevideo.com"
    }
}
