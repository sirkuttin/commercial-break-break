package com.commercialbreakbreak.app

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecList
import android.media.MediaDrm
import android.os.Build
import android.util.Log
import android.view.Display
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.util.UUID
import javax.xml.parsers.DocumentBuilderFactory

/**
 * What the app's own player logs about a device and a stream, so a title that plays below what it
 * should (the onn 4K Pro's 480p, say) can be explained from the log: the manifest's video versions,
 * Widevine's level and HDCP, the display, and the secure decoders' limits.
 */
object PlayerDiagnostics {

    private const val TAG = "CB2player"
    private val WIDEVINE = UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)

    /** One video version listed in a DASH manifest. */
    data class Rendition(val width: Int, val height: Int, val bandwidth: Long, val codecs: String) {
        override fun toString() = "${width}x$height ${bandwidth / 1000} kbps $codecs"
    }

    /**
     * The distinct video versions in a DASH [manifest], best (tallest, then highest bitrate) first.
     * Width, height and codecs may be on the Representation or its AdaptationSet.
     */
    fun videoRenditions(manifest: ByteArray): List<Rendition> {
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(ByteArrayInputStream(manifest))
        val found = linkedSetOf<Rendition>()
        val reps = doc.getElementsByTagNameNS("*", "Representation")
        for (i in 0 until reps.length) {
            val rep = reps.item(i) as? Element ?: continue
            val set = rep.parentNode as? Element
            fun attr(name: String) = rep.getAttribute(name).ifEmpty { set?.getAttribute(name).orEmpty() }
            val mime = attr("mimeType")
            val type = set?.getAttribute("contentType").orEmpty()
            val height = attr("height").toIntOrNull() ?: 0
            val video = mime.startsWith("video/") || type == "video" || (mime.isEmpty() && height > 0)
            if (!video) continue
            found += Rendition(attr("width").toIntOrNull() ?: 0, height, rep.getAttribute("bandwidth").toLongOrNull() ?: 0, attr("codecs"))
        }
        return found.sortedWith(compareByDescending<Rendition> { it.height }.thenByDescending { it.bandwidth })
    }

    private var deviceLogged = false

    /** Widevine's level and HDCP in a few words ("L1, HDCP 1.x of 2.2"), for a report; "?" if unknown. */
    fun widevineSummary(): String = runCatching {
        MediaDrm(WIDEVINE).run {
            try {
                fun prop(name: String) = runCatching { getPropertyString(name) }.getOrDefault("?")
                val hdcp = if (Build.VERSION.SDK_INT >= 28) {
                    "HDCP ${hdcp(runCatching { connectedHdcpLevel }.getOrDefault(-1))} of ${hdcp(runCatching { maxHdcpLevel }.getOrDefault(-1))}"
                } else {
                    "HDCP ${prop("hdcpLevel")} of ${prop("maxHdcpLevel")}"
                }
                "${prop("securityLevel")}, $hdcp"
            } finally {
                close()
            }
        }
    }.getOrDefault("?")

    /** Logs (once per process) Widevine's level and HDCP, the display, and the secure video decoders. */
    fun logDevice(context: Context) {
        if (deviceLogged) return
        deviceLogged = true
        runCatching {
            MediaDrm(WIDEVINE).run {
                try {
                    fun prop(name: String) = runCatching { getPropertyString(name) }.getOrDefault("?")
                    val levels = if (Build.VERSION.SDK_INT >= 28) {
                        " connectedHdcp=${hdcp(runCatching { connectedHdcpLevel }.getOrDefault(-1))}" +
                            " maxHdcp=${hdcp(runCatching { maxHdcpLevel }.getOrDefault(-1))}"
                    } else ""
                    Log.i(TAG, "widevine: securityLevel=${prop("securityLevel")} systemId=${prop("systemId")}" +
                        " hdcpLevel=${prop("hdcpLevel")} maxHdcpLevel=${prop("maxHdcpLevel")}$levels" +
                        " version=${prop("version")}")
                } finally {
                    close()
                }
            }
        }.onFailure { Log.w(TAG, "widevine: $it") }
        runCatching {
            val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
            val mode = display.mode
            val flags = display.flags
            val secure = flags and Display.FLAG_SECURE != 0
            val protected = flags and Display.FLAG_SUPPORTS_PROTECTED_BUFFERS != 0
            val hdr = display.hdrCapabilities?.supportedHdrTypes?.joinToString(",").orEmpty()
            Log.i(TAG, "display: ${mode.physicalWidth}x${mode.physicalHeight}@${mode.refreshRate} secure=$secure protectedBuffers=$protected hdr=[$hdr]")
        }.onFailure { Log.w(TAG, "display: $it") }
        runCatching {
            for (info in MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos) {
                if (info.isEncoder) continue
                for (type in info.supportedTypes) {
                    if (type != "video/avc" && type != "video/hevc" && type != "video/dolby-vision") continue
                    val caps = info.getCapabilitiesForType(type)
                    val video = caps.videoCapabilities ?: continue
                    val secure = caps.isFeatureSupported(android.media.MediaCodecInfo.CodecCapabilities.FEATURE_SecurePlayback)
                    val top = caps.profileLevels.maxByOrNull { it.level }
                    Log.i(TAG, "decoder ${info.name} $type secure=$secure widths=${video.supportedWidths} heights=${video.supportedHeights}" +
                        " 1080p=${video.isSizeSupported(1920, 1080)} 720p=${video.isSizeSupported(1280, 720)}" +
                        " maxLevel=${top?.let { "profile ${it.profile} level ${it.level}" }}")
                }
            }
        }.onFailure { Log.w(TAG, "decoders: $it") }
    }

    private fun hdcp(level: Int) = when (level) {
        MediaDrm.HDCP_LEVEL_UNKNOWN -> "unknown"
        MediaDrm.HDCP_NONE -> "none"
        MediaDrm.HDCP_V1 -> "1.x"
        MediaDrm.HDCP_V2 -> "2.0"
        MediaDrm.HDCP_V2_1 -> "2.1"
        MediaDrm.HDCP_V2_2 -> "2.2"
        MediaDrm.HDCP_V2_3 -> "2.3"
        MediaDrm.HDCP_NO_DIGITAL_OUTPUT -> "no digital output"
        else -> level.toString()
    }
}
