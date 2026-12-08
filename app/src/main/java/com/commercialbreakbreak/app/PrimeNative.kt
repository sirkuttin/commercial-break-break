package com.commercialbreakbreak.app

import android.webkit.CookieManager
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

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
        /** The title's subtitle files (TTML, one per language). */
        val subtitles: List<PlayerSubtitle> = emptyList(),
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
            json.optJSONArray("subtitles")?.let { list ->
                (0 until list.length()).mapNotNull { i ->
                    val s = list.optJSONObject(i) ?: return@mapNotNull null
                    val url = s.optString("url").takeIf { u -> amazon(u, null) } ?: return@mapNotNull null
                    val language = s.optString("language").takeIf { l -> l.isNotEmpty() && l.length <= 20 } ?: return@mapNotNull null
                    PlayerSubtitle(url, language, s.optString("name").ifEmpty { language }.take(60))
                }
            }.orEmpty(),
        )
    }.getOrNull()

    /** An https address on Amazon's own hosts ([host], or any of Amazon's video CDNs when null). */
    private fun amazon(url: String, host: String?): Boolean {
        val h = runCatching { URL(url) }.getOrNull()?.takeIf { it.protocol == "https" }?.host?.lowercase() ?: return false
        return if (host != null) h == host else h.endsWith(".pv-cdn.net") || h.endsWith(".akamaized.net") || h.endsWith(".cloudfront.net")
    }

    /**
     * The title's pieces as one manifest: one Period for the whole title, each Representation's
     * segments those of all pieces in turn. The pieces are byte ranges of the same files, whose
     * samples carry the title's time (piece 2 begins at 522 s inside), so played as separate
     * manifests (each starting at 0) nothing after the first piece reached the screen. Each piece
     * gives its segments' durations (Amazon's own SegmentDurations, per AdaptationSet), which become
     * a SegmentTimeline starting each piece at its place in the title. [manifests] are the pieces'
     * manifests in order; the Representations keep the first piece's addresses (relative to its
     * manifest, whose address serves the other pieces' ranges too). Throws if the pieces differ in
     * a way this doesn't know.
     */
    fun merge(pieces: List<Piece>, manifests: List<String>): String {
        require(pieces.size == manifests.size && pieces.isNotEmpty())
        val sets = manifests.map { blocks(it, "<AdaptationSet", "</AdaptationSet>") }
        if (sets.any { it.size != sets[0].size } || sets[0].isEmpty()) throw IOException("pieces differ in their AdaptationSets")
        val base = manifests[0]
        val keep = bestAudio(base, sets[0])
        val out = StringBuilder(manifests.sumOf { it.length } / 2)
        var at = 0
        for ((a, first) in sets[0].withIndex()) {
            out.append(base.substring(at, first.first))
            if (a in keep) mergeSet(out, pieces, sets.mapIndexed { k, list -> manifests[k].substring(list[a].first, list[a].last + 1) })
            at = first.last + 1
        }
        out.append(base.substring(at))
        val total = "PT%d.%03dS".format(pieces.last().endMs / 1000, pieces.last().endMs % 1000)
        val period = tag(out, "<Period") ?: throw IOException("no Period")
        out.replace(period.first, period.last + 1, "<Period duration=\"$total\"" + attributes(out.substring(period.first + 7, period.last), "duration") + ">")
        tag(out, "<MPD")?.let { mpd ->
            out.replace(mpd.first, mpd.last + 1, "<MPD" + attributes(out.substring(mpd.first + 4, mpd.last), "mediaPresentationDuration") + " mediaPresentationDuration=\"$total\">")
        }
        return out.toString()
    }

    /**
     * The AdaptationSets kept: every one but audio, and of the audio only the best of each track
     * (Amazon offers each language three times: AAC at 128k, HE-AAC at 64k and at 20-32k). Two
     * thirds of a manifest are those audio sets, which the merged manifest (five pieces' segments)
     * would otherwise carry five times over, slow to load and read.
     */
    private fun bestAudio(text: String, sets: List<IntRange>): Set<Int> {
        val best = HashMap<String, Pair<Int, Long>>()
        val keep = HashSet<Int>()
        for ((i, set) in sets.withIndex()) {
            val head = text.substring(set.first, text.indexOf('>', set.first) + 1)
            if (!head.contains("contentType=\"audio\"")) {
                keep += i
                continue
            }
            val track = attribute(head, "audioTrackId") ?: attribute(head, "lang").orEmpty()
            var bandwidth = 0L
            var r = text.indexOf("<Representation ", set.first)
            while (r in 0..set.last) {
                val rep = text.substring(r, text.indexOf('>', r) + 1)
                bandwidth = maxOf(bandwidth, attribute(rep, "bandwidth")?.toLongOrNull() ?: 0)
                r = text.indexOf("<Representation ", r + 1)
            }
            val was = best[track]
            if (was == null || bandwidth > was.second) best[track] = i to bandwidth
        }
        return keep + best.values.map { it.first }
    }

    /** One AdaptationSet, merged from its copies in each piece (see [merge]), onto [out]. */
    private fun mergeSet(out: StringBuilder, pieces: List<Piece>, copies: List<String>) {
        val timeline = StringBuilder()
        var timescale = 0L
        var durationsInFirst = IntRange.EMPTY
        for ((k, copy) in copies.withIndex()) {
            val open = tag(copy, "<SegmentDurations") ?: throw IOException("no SegmentDurations")
            val close = copy.indexOf("</SegmentDurations>", open.last)
            if (close < 0) throw IOException("unclosed SegmentDurations")
            if (k == 0) durationsInFirst = open.first until close + "</SegmentDurations>".length
            val ts = attribute(copy.substring(open.first, open.last + 1), "timescale")?.toLongOrNull() ?: throw IOException("no timescale")
            if (k == 0) timescale = ts else if (ts != timescale) throw IOException("pieces differ in timescale")
            val s = copy.substring(open.last + 1, close).trim()
            if (!s.startsWith("<S ")) throw IOException("unexpected SegmentDurations")
            // Each piece's first segment at the piece's place in the title.
            timeline.append("<S t=\"").append(pieces[k].startMs * ts / 1000).append("\" ").append(s.substring(3))
        }
        val reps = copies.map { blocks(it, "<Representation", "</Representation>") }
        if (reps.any { it.size != reps[0].size } || reps[0].isEmpty()) throw IOException("pieces differ in their Representations")
        val first = copies[0]
        var at = 0
        for ((r, range) in reps[0].withIndex()) {
            out.append(first.substring(at, range.first))
            if (r == 0) out.append("<SegmentList timescale=\"$timescale\"><SegmentTimeline>").append(timeline).append("</SegmentTimeline></SegmentList>")
            mergeRepresentation(out, reps.mapIndexed { k, list -> copies[k].substring(list[r].first, list[r].last + 1) }, timescale)
            at = range.last + 1
        }
        // The rest, but for Amazon's SegmentDurations (now the timeline).
        if (durationsInFirst.first >= at) {
            out.append(first.substring(at, durationsInFirst.first)).append(first.substring(durationsInFirst.last + 1))
        } else {
            out.append(first.substring(at))
        }
    }

    /** One Representation onto [out]: the first piece's, with every piece's segments, its times from the AdaptationSet. */
    // Text is copied with substring: appending a range of a String goes char by char on Android.
    private fun mergeRepresentation(out: StringBuilder, copies: List<String>, timescale: Long) {
        val file = baseUrl(copies[0])
        if (copies.any { baseUrl(it) != file }) throw IOException("pieces differ in their files")
        val list = tag(copies[0], "<SegmentList") ?: throw IOException("no SegmentList")
        val opening = copies[0].substring(list.first, list.last + 1)
        if (attribute(opening, "timescale")?.toLongOrNull() != timescale) throw IOException("Representation in another timescale")
        val end = copies[0].indexOf("</SegmentList>", list.last)
        if (end < 0) throw IOException("no SegmentList end")
        out.append(copies[0].substring(0, list.first))
            .append("<SegmentList").append(attributes(opening.substring(12, opening.length - 1), "duration", "timescale")).append('>')
            .append(copies[0].substring(list.last + 1, end))
        for (copy in copies.drop(1)) {
            val from = copy.indexOf("<SegmentURL ")
            val to = copy.indexOf("</SegmentList>")
            if (from < 0 || to < from) throw IOException("no segments")
            out.append(copy.substring(from, to))
        }
        out.append(copies[0].substring(end))
    }

    private fun baseUrl(rep: String): String? {
        val start = rep.indexOf("<BaseURL>").takeIf { it >= 0 } ?: return null
        return rep.substring(start + 9, rep.indexOf("</BaseURL>", start).takeIf { it >= 0 } ?: return null)
    }

    /** Where the first start tag [open] ("<Period") is in [text], to its ">". */
    private fun tag(text: CharSequence, open: String): IntRange? {
        var start = text.indexOf(open)
        while (start >= 0 && text.getOrNull(start + open.length)?.let { it == ' ' || it == '>' || it == '\n' || it == '\t' || it == '\r' } != true) {
            start = text.indexOf(open, start + 1)
        }
        if (start < 0) return null
        val end = text.indexOf('>', start)
        return if (end < 0) null else start..end
    }

    /** The value of [name] in one tag. */
    private fun attribute(tag: String, name: String): String? =
        Regex("\\s$name=\"([^\"]*)\"").find(tag)?.groupValues?.get(1)

    /** A tag's attributes (the text between its name and ">"), without [names]. */
    private fun attributes(inside: String, vararg names: String): String =
        names.fold(inside) { text, name -> text.replace(Regex("\\s$name=\"[^\"]*\""), "") }

    /** Where each element from [open] to its [close] is in [text] (not nested). */
    private fun blocks(text: String, open: String, close: String): List<IntRange> {
        val found = ArrayList<IntRange>()
        var from = 0
        while (true) {
            var start = text.indexOf(open, from)
            // "<Representation" must not match a longer name.
            while (start >= 0 && text.getOrNull(start + open.length)?.let { it == ' ' || it == '>' || it == '\n' || it == '\t' || it == '\r' } != true) {
                start = text.indexOf(open, start + 1)
            }
            if (start < 0) return found
            val end = text.indexOf(close, start)
            if (end < 0) throw IOException("unclosed $open")
            found += start until end + close.length
            from = end + close.length
        }
    }

    /** The licence request's body: the challenge (base64) with the title's envelope and session token. */
    fun licenseBody(request: Request, challenge: ByteArray): String = JSONObject()
        .put("includeHdcpTestKey", true)
        .put("playbackEnvelope", request.envelope)
        .put("sessionHandoffToken", request.handoff)
        .put("licenseChallenge", java.util.Base64.getEncoder().encodeToString(challenge))
        .toString()

    /** Posts [body] to Amazon as the website does (its cookies, text/plain JSON): the status and the answer. Network thread. */
    fun post(url: String, body: String, userAgent: String): Pair<Int, String> {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "text/plain;charset=UTF-8")
            connection.setRequestProperty("User-Agent", userAgent)
            connection.setRequestProperty("Origin", ORIGIN)
            connection.setRequestProperty("Referer", "$ORIGIN/")
            CookieManager.getInstance().getCookie(url)?.let { connection.setRequestProperty("Cookie", it) }
            connection.outputStream.use { it.write(body.toByteArray()) }
            val status = connection.responseCode
            val answer = (if (status < 400) connection.inputStream else connection.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            return status to answer
        } finally {
            connection.disconnect()
        }
    }

    const val ORIGIN = "https://www.primevideo.com"

    /**
     * The address of Amazon's playback session call [operation] (StartSession, UpdateSession,
     * StopSession): the licence's host and device query (the page's own), without the title.
     */
    fun sessionUrl(license: String, operation: String): String {
        val url = URL(license)
        val query = url.query.orEmpty().split('&').filter { it.isNotEmpty() && !it.startsWith("titleId=") && !it.startsWith("nerid=") }
        return "https://${url.host}/cdp/playback/pes/$operation?" + (query + "version=1").joinToString("&")
    }

    /** The session call's `streamInfo`: what playback does ([event]: START, PLAY, PAUSE, STOP) at [seconds], sent at [now]. */
    fun streamInfo(event: String, seconds: Long, now: Long): JSONObject = JSONObject()
        .put("eventType", event)
        .put("streamUpdateTime", java.time.Instant.ofEpochMilli(now).toString())
        .put("vodProgressInfo", JSONObject().put("currentProgressTime", "PT${seconds}S").put("timeFormat", "ISO8601DURATION"))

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
        val merged = if (request.pieces.size > 1) {
            val started = System.currentTimeMillis()
            val pool = Executors.newFixedThreadPool(request.pieces.size)
            val manifests = try {
                request.pieces.map { piece -> pool.submit<String> { download(piece.manifest, headers) } }.map {
                    try {
                        it.get()
                    } catch (e: ExecutionException) {
                        throw e.cause as? IOException ?: IOException(e.cause)
                    }
                }
            } finally {
                pool.shutdownNow()
            }
            val loaded = System.currentTimeMillis()
            PrimeNative.merge(request.pieces, manifests).toByteArray().also {
                Cb2Log.i("CB2player", "Prime Video manifest: ${it.size / 1024} KB from the pieces' " +
                    "${manifests.sumOf { m -> m.length } / 1024} KB, loaded in ${loaded - started} ms, merged in ${System.currentTimeMillis() - loaded} ms")
            }
        } else null
        return PlayerStream(
            manifest = request.pieces.first().manifest,
            license = request.license,
            licenseHeaders = emptyMap(),
            headers = headers,
            userAgent = userAgent,
            // The first piece's manifest is served as the whole title's (see PrimeNative.merge).
            rewrite = merged?.let { bytes -> { bytes } },
            describe = "Prime Video, ${request.pieces.size} piece(s)",
            licenseRequest = { challenge -> requestLicense(challenge) },
            subtitles = request.subtitles,
        )
    }

    /** A piece's manifest (background thread). */
    private fun download(url: String, headers: Map<String, String>): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("User-Agent", userAgent)
            headers.forEach { (k, v) -> connection.setRequestProperty(k, v) }
            if (connection.responseCode != 200) throw IOException("manifest HTTP ${connection.responseCode}")
            return connection.inputStream.use { it.readBytes().decodeToString() }
        } finally {
            connection.disconnect()
        }
    }

    /** Asks Amazon for the licence as the website does (its cookies, its JSON); loader thread. */
    private fun requestLicense(challenge: ByteArray): ByteArray {
        val (status, answer) = PrimeNative.post(request.license, PrimeNative.licenseBody(request, challenge), userAgent)
        if (status >= 400) throw IOException("licence HTTP $status: ${answer.take(200)}")
        return PrimeNative.license(answer)
    }

    override val progress by lazy { PrimeProgress(request, userAgent) }

    /**
     * The next episode isn't the player's to find: its playlist and licence need the page's own
     * request for it (the envelope is signed per title). The title ending tells the page instead
     * ([watchedToEnd]), which goes on to the next episode itself and hands it over again.
     */
    override fun next(title: PlayerTitle): PlayerTitle? = null

    /** True once the title played to its end. */
    @Volatile var watchedToEnd = false
        private set

    override fun ended(title: PlayerTitle) {
        watchedToEnd = true
    }

    private companion object {
        const val ORIGIN = PrimeNative.ORIGIN
    }
}

/**
 * Amazon's watch progress for a title the app's player plays: a playback session of its own, as
 * the website's player keeps (seen over DevTools on the onn, 2026-12-07). `pes/StartSession` with
 * the page's session token and the title's envelope and a watch session id, answered with a
 * `sessionToken` (valid 5 minutes); `pes/UpdateSession` with that token and the place (PLAY,
 * PAUSE), each answer a new token; `pes/StopSession` (STOP) as the player closes. Amazon's resume
 * point and Continue watching follow the place last reported. The page's token starts another
 * session (checked from the PC: a second StartSession is answered, and its StopSession too).
 */
class PrimeProgress(private val request: PrimeNative.Request, private val userAgent: String) : ProgressReporter {
    private val schedule = WatchProgress.Schedule(INTERVAL_MS)
    private val network = Executors.newSingleThreadExecutor()
    private val watchSessionId = java.util.UUID.randomUUID().toString()
    // Network thread only.
    private var token: String? = null
    private var tokenAt = 0L
    private var stopped = false

    override fun report(contentId: String, seconds: Long, force: Boolean, state: PlayState) {
        if (contentId != request.title.id) return
        val now = System.currentTimeMillis()
        // The stop is always sent (after a pause at the same place, too): it ends the session.
        if (!schedule.due(contentId, seconds, now, force) && state != PlayState.STOPPED) return
        network.execute { runCatching { send(state, seconds, now) }.onFailure { Cb2Log.w(TAG, "Prime Video: progress not reported: $it") } }
    }

    private fun send(state: PlayState, seconds: Long, now: Long) {
        if (stopped) return
        // A token is good for 5 minutes (a long pause outlasts it): a new session then.
        if (token != null && System.currentTimeMillis() - tokenAt > TOKEN_MS) token = null
        if (token == null) {
            if (state == PlayState.STOPPED && seconds < 1) return
            val body = JSONObject()
                .put("sessionHandoff", request.handoff)
                .put("playbackEnvelope", request.envelope)
                .put("streamInfo", PrimeNative.streamInfo("START", seconds, now))
                .put("userWatchSessionId", watchSessionId)
            if (!call("StartSession", body) || token == null) return
            if (state == PlayState.PLAYING) {
                Cb2Log.i(TAG, "Prime Video: reported ${seconds}s (START)")
                return
            }
        }
        val event = when (state) {
            PlayState.PLAYING -> "PLAY"
            PlayState.PAUSED -> "PAUSE"
            PlayState.STOPPED -> "STOP"
        }
        val body = JSONObject().put("sessionToken", token).put("streamInfo", PrimeNative.streamInfo(event, seconds, now))
        if (state == PlayState.STOPPED) {
            call("StopSession", body)
            stopped = true
        } else {
            call("UpdateSession", body)
        }
        Cb2Log.i(TAG, "Prime Video: reported ${seconds}s ($event)")
    }

    /** One session call; takes the answer's new token. False if it was refused. */
    private fun call(operation: String, body: JSONObject): Boolean {
        val (status, answer) = PrimeNative.post(PrimeNative.sessionUrl(request.license, operation), body.toString(), userAgent)
        if (status >= 400) {
            Cb2Log.w(TAG, "Prime Video: $operation HTTP $status: ${answer.take(160)}")
            token = null
            return false
        }
        runCatching { JSONObject(answer).optString("sessionToken") }.getOrNull()?.takeIf { it.isNotEmpty() }?.let {
            token = it
            tokenAt = System.currentTimeMillis()
        }
        return true
    }

    override fun close() = network.shutdown()

    private companion object {
        const val TAG = "CB2sync"
        /** A new place at most this often while playing (the website reports about every 10 s, and on every pause). */
        const val INTERVAL_MS = 30_000L
        const val TOKEN_MS = 4 * 60_000L
    }
}
