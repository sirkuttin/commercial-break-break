package com.commercialbreakbreak.app

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.util.Log
import android.view.Display
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/**
 * A DASH manifest's video versions by dynamic range (SDR, HDR10, HLG, Dolby Vision), for the app's
 * own player: a stream that offers HDR next to SDR (Paramount+'s Android TV stream) must only play
 * HDR on a screen that shows it. Media3 picks by codec and size, not by what the screen shows, and
 * would play Dolby Vision or HDR10 on an SDR TV (washed-out or wrong colours, or the box's own
 * tone mapping at best).
 */
object VideoRange {

    private const val TAG = "CB2player"

    enum class Kind(val label: String) { SDR("SDR"), HDR10("HDR10"), HLG("HLG"), DOLBY_VISION("Dolby Vision") }

    /** A video version's range: Dolby Vision by its codec, HDR10 (PQ) and HLG by the transfer function the manifest gives. */
    fun kind(codecs: String, transfer: String?): Kind = when {
        DOLBY_VISION.any { codecs.startsWith(it) } -> Kind.DOLBY_VISION
        transfer == PQ -> Kind.HDR10
        transfer == HLG -> Kind.HLG
        else -> Kind.SDR
    }

    private val DOLBY_VISION = listOf("dvhe", "dvh1", "dvav", "dva1", "dav1")
    // ISO/IEC 23001-8 transfer characteristics: 16 is SMPTE ST 2084 (PQ), 18 is ARIB STD-B67 (HLG).
    private const val PQ = "16"
    private const val HLG = "18"
    private const val TRANSFER = "urn:mpeg:mpegB:cicp:TransferCharacteristics"
    private const val SWITCHING = "urn:mpeg:dash:adaptation-set-switching:2016"

    /** One video version of a manifest, for the logs. */
    data class Version(val kind: Kind, val width: Int, val height: Int, val codecs: String)

    /** The video versions of [manifest]. */
    fun versions(manifest: ByteArray): List<Version> {
        val doc = parse(manifest)
        return videoRepresentations(doc).map { (rep, set) ->
            fun attr(name: String) = rep.getAttribute(name).ifEmpty { set.getAttribute(name) }
            Version(kindOf(rep, set), attr("width").toIntOrNull() ?: 0, attr("height").toIntOrNull() ?: 0, attr("codecs"))
        }
    }

    /** "Dolby Vision up to 3840x2160 (dvhe.05.06), HDR10 up to 3840x2160 (hvc1.2.4.L150.90), ..." */
    fun describe(versions: List<Version>): String = Kind.values().mapNotNull { kind ->
        val best = versions.filter { it.kind == kind }.maxByOrNull { it.height } ?: return@mapNotNull null
        "${kind.label} up to ${best.width}x${best.height} (${best.codecs})"
    }.joinToString(", ").ifEmpty { "no video" }

    /**
     * [manifest] with only the video versions of the [allowed] ranges and no taller than
     * [maxHeight], or null to play it as it is (nothing to remove, or nothing would be left).
     * Adaptation sets left empty go, and the switching groups that named them are trimmed to the
     * sets that remain.
     */
    fun keep(manifest: ByteArray, allowed: Set<Kind>, maxHeight: Int = Int.MAX_VALUE): ByteArray? {
        val doc = parse(manifest)
        val reps = videoRepresentations(doc)
        val dropped = reps.filter { (rep, set) -> kindOf(rep, set) !in allowed || heightOf(rep, set) > maxHeight }
        if (dropped.isEmpty() || dropped.size == reps.size) return null
        val emptied = mutableSetOf<Element>()
        for ((rep, set) in dropped) {
            set.removeChild(rep)
            if (children(set, "Representation").isEmpty()) emptied += set
        }
        val goneIds = emptied.map { it.getAttribute("id") }.toSet()
        for (set in emptied) set.parentNode.removeChild(set)
        if (goneIds.isNotEmpty()) {
            val sets = doc.getElementsByTagNameNS("*", "AdaptationSet")
            for (i in 0 until sets.length) {
                val set = sets.item(i) as Element
                for (property in children(set, "SupplementalProperty") + children(set, "EssentialProperty")) {
                    if (property.getAttribute("schemeIdUri") != SWITCHING) continue
                    val left = property.getAttribute("value").split(',').map { it.trim() }.filter { it.isNotEmpty() && it !in goneIds }
                    if (left.isEmpty()) set.removeChild(property) else property.setAttribute("value", left.joinToString(","))
                }
            }
        }
        return serialize(doc)
    }

    /**
     * The ranges the screen shows in its current mode: SDR, and the HDR formats it reports (less
     * any turned off in the box's settings, see [VideoDecoders.hdrTypes]).
     */
    fun screen(context: Context): Set<Kind> {
        val display = runCatching { context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY) }.getOrNull()
        val types = display?.let { VideoDecoders.hdrTypes(it) } ?: intArrayOf()
        val kinds = linkedSetOf(Kind.SDR)
        if (Display.HdrCapabilities.HDR_TYPE_HDR10 in types || Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS in types) kinds += Kind.HDR10
        if (Display.HdrCapabilities.HDR_TYPE_HLG in types) kinds += Kind.HLG
        if (Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION in types) kinds += Kind.DOLBY_VISION
        Log.i(TAG, "screen shows ${kinds.joinToString("+") { it.label }} (HDR types ${types.joinToString(",")}); " +
            "on an HDR screen this box could decode: ${decodable()}")
        return kinds
    }

    /**
     * What this box's secure (DRM) decoders can play, by range, for the logs: what a 4K HDR TV
     * would get, on a box tested on a 1080p SDR one.
     */
    private fun decodable(): String = runCatching {
        val infos = MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.filter { !it.isEncoder }
        fun secure(mime: String, profiles: Set<Int>?): String? {
            val found = infos.mapNotNull { info ->
                val type = info.supportedTypes.firstOrNull { it.equals(mime, ignoreCase = true) } ?: return@mapNotNull null
                val caps = info.getCapabilitiesForType(type)
                if (!caps.isFeatureSupported(MediaCodecInfo.CodecCapabilities.FEATURE_SecurePlayback)) return@mapNotNull null
                if (profiles != null && caps.profileLevels.none { it.profile in profiles }) return@mapNotNull null
                val video = caps.videoCapabilities ?: return@mapNotNull null
                val size = when {
                    video.isSizeSupported(3840, 2160) -> "2160p"
                    video.isSizeSupported(1920, 1080) -> "1080p"
                    else -> "below 1080p"
                }
                "$size (${info.name})"
            }
            return found.firstOrNull()
        }
        val hevc10 = setOf(MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10, MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10,
            MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus)
        val dolby = setOf(MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheStn) // profile 5, as Paramount+ streams it
        listOf(
            "Dolby Vision 5" to secure("video/dolby-vision", dolby),
            "HDR10 (HEVC Main10)" to secure("video/hevc", hevc10),
            "SDR H.264" to secure("video/avc", null),
        ).joinToString(", ") { (name, found) -> "$name ${found ?: "none"}" }
    }.getOrElse { "? ($it)" }

    // ---- XML ----

    private fun parse(manifest: ByteArray) = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        .newDocumentBuilder().parse(ByteArrayInputStream(manifest))

    private fun serialize(doc: org.w3c.dom.Document): ByteArray {
        val out = ByteArrayOutputStream()
        TransformerFactory.newInstance().newTransformer().apply { setOutputProperty(OutputKeys.ENCODING, "UTF-8") }
            .transform(DOMSource(doc), StreamResult(out))
        return out.toByteArray()
    }

    private fun children(parent: Element, name: String): List<Element> {
        val list = mutableListOf<Element>()
        var node = parent.firstChild
        while (node != null) {
            if (node is Element && (node.localName ?: node.nodeName) == name) list += node
            node = node.nextSibling
        }
        return list
    }

    /** The video Representations, with their AdaptationSets. */
    private fun videoRepresentations(doc: org.w3c.dom.Document): List<Pair<Element, Element>> {
        val found = mutableListOf<Pair<Element, Element>>()
        val sets = doc.getElementsByTagNameNS("*", "AdaptationSet")
        for (i in 0 until sets.length) {
            val set = sets.item(i) as Element
            for (rep in children(set, "Representation")) {
                val mime = rep.getAttribute("mimeType").ifEmpty { set.getAttribute("mimeType") }
                val video = mime.startsWith("video/") || set.getAttribute("contentType") == "video"
                if (video) found += rep to set
            }
        }
        return found
    }

    private fun heightOf(rep: Element, set: Element) = rep.getAttribute("height").ifEmpty { set.getAttribute("height") }.toIntOrNull() ?: 0

    /** A Representation's range: its codecs, and the transfer function it or its set gives. */
    private fun kindOf(rep: Element, set: Element): Kind {
        val codecs = rep.getAttribute("codecs").ifEmpty { set.getAttribute("codecs") }
        fun transfer(element: Element) = (children(element, "SupplementalProperty") + children(element, "EssentialProperty"))
            .firstOrNull { it.getAttribute("schemeIdUri") == TRANSFER }?.getAttribute("value")
        return kind(codecs, transfer(rep) ?: transfer(set))
    }
}
