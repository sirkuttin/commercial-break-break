package com.commercialbreakbreak.app

import android.media.MediaCodecInfo
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaCodecList
import android.os.Build
import android.view.Display
import org.json.JSONArray
import org.json.JSONObject

/**
 * What the device's hardware video decoders and its display can really play, for page scripts that
 * answer a TV app's capability queries (youtube-media.js): WebView's own answers ignore the size,
 * frame rate and HDR a query asks about.
 */
object VideoDecoders {
    /** Video sizes (landscape) a query is matched against: YouTube's qualities, 144p to 4320p. */
    private val SIZES = listOf(
        256 to 144, 426 to 240, 640 to 360, 854 to 480, 1280 to 720,
        1920 to 1080, 2560 to 1440, 3840 to 2160, 7680 to 4320,
    )
    private val FRAME_RATES = listOf(24, 30, 48, 60, 120)

    /** Codec families as the page script names them: Android MIME type and 10-bit profiles. */
    private val CODECS = mapOf(
        "avc" to ("video/avc" to setOf(CodecProfileLevel.AVCProfileHigh10)),
        "hevc" to ("video/hevc" to setOf(
            CodecProfileLevel.HEVCProfileMain10, CodecProfileLevel.HEVCProfileMain10HDR10,
            CodecProfileLevel.HEVCProfileMain10HDR10Plus,
        )),
        "vp9" to ("video/x-vnd.on2.vp9" to setOf(
            CodecProfileLevel.VP9Profile2, CodecProfileLevel.VP9Profile2HDR, CodecProfileLevel.VP9Profile2HDR10Plus,
            CodecProfileLevel.VP9Profile3, CodecProfileLevel.VP9Profile3HDR, CodecProfileLevel.VP9Profile3HDR10Plus,
        )),
        "av1" to ("video/av01" to setOf(
            CodecProfileLevel.AV1ProfileMain10, CodecProfileLevel.AV1ProfileMain10HDR10,
            CodecProfileLevel.AV1ProfileMain10HDR10Plus,
        )),
    )

    /**
     * For each codec family with a hardware decoder: the highest frame rate it decodes at each of
     * [SIZES] (0 if none), its highest bitrate and whether it decodes 10-bit video; and the transfer
     * functions (SDR, HDR10, HLG) the display shows. Software decoders are left out: a 4K stream
     * one can't keep up with stalls instead of failing, so pages are never told they can play it.
     */
    fun json(display: Display?): String {
        val decoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { !it.isEncoder && isHardware(it) }
        val result = JSONObject()
        for ((family, codec) in CODECS) {
            val (mime, tenBitProfiles) = codec
            val caps = decoders.filter { info -> info.supportedTypes.any { it.equals(mime, ignoreCase = true) } }
                .map { it.getCapabilitiesForType(mime) }
            val video = caps.mapNotNull { it.videoCapabilities }
            if (video.isEmpty()) continue
            result.put(family, JSONObject().apply {
                put("sizes", JSONArray(SIZES.map { (w, h) -> JSONArray(listOf(w, h, video.maxOf { maxFrameRate(it, w, h) })) }))
                put("maxBitrate", video.maxOf { it.bitrateRange.upper })
                put("tenBit", caps.any { c -> c.profileLevels.any { it.profile in tenBitProfiles } })
            })
        }
        val hdrTypes = display?.let { hdrTypes(it) } ?: intArrayOf()
        result.put("eotf", JSONArray(listOfNotNull(
            "bt709",
            "smpte2084".takeIf {
                Display.HdrCapabilities.HDR_TYPE_HDR10 in hdrTypes || Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS in hdrTypes
            },
            "arib-std-b67".takeIf { Display.HdrCapabilities.HDR_TYPE_HLG in hdrTypes },
        )))
        display?.let { screen(it) }?.let { result.put("display", it) }
        return result.toString()
    }

    /**
     * The picture the display is sent, as the most a video needs: the current mode's size (landscape)
     * and refresh rate. On a TV box that is the HDMI output mode the user (or the box's automatic
     * choice) set, so a box sending 1080p to the TV gets nothing sharper than 1080p even where its
     * decoder plays 4K, and 60 fps only at 60 Hz: anything more is scaled or dropped by the box
     * anyway, for more data and decoding work. The other modes the TV supports aren't used: WebView
     * never switches modes. A refresh rate the mode can switch to seamlessly (API 31) counts as its own.
     */
    private fun screen(display: Display): JSONObject? {
        val mode = display.mode ?: return null
        val (width, height) = mode.physicalWidth to mode.physicalHeight
        if (width <= 0 || height <= 0) return null
        val rates = listOf(mode.refreshRate) + if (Build.VERSION.SDK_INT >= 31) mode.alternativeRefreshRates.toList() else emptyList()
        return JSONObject()
            .put("width", maxOf(width, height))
            .put("height", minOf(width, height))
            .put("fps", rates.max().toDouble())
    }

    private fun isHardware(info: MediaCodecInfo): Boolean =
        if (Build.VERSION.SDK_INT >= 29) info.isHardwareAccelerated && !info.isAlias
        else !info.name.startsWith("OMX.google.") && !info.name.startsWith("c2.android.")

    /** The highest of [FRAME_RATES] the decoder manages at w x h (or h x w: portrait video), or 0. */
    private fun maxFrameRate(caps: MediaCodecInfo.VideoCapabilities, width: Int, height: Int): Int {
        val w = align(width, caps.widthAlignment)
        val h = align(height, caps.heightAlignment)
        return FRAME_RATES.lastOrNull { fps -> decodes(caps, w, h, fps) || decodes(caps, h, w, fps) } ?: 0
    }

    private fun decodes(caps: MediaCodecInfo.VideoCapabilities, w: Int, h: Int, fps: Int): Boolean {
        if (!caps.areSizeAndRateSupported(w, h, fps.toDouble())) return false
        // Where the vendor lists performance points (the Shield does), they are the real limit: the
        // size and rate ranges alone can promise more than the decoder sustains.
        if (Build.VERSION.SDK_INT >= 29) {
            val points = caps.supportedPerformancePoints
            if (!points.isNullOrEmpty()) {
                val wanted = MediaCodecInfo.VideoCapabilities.PerformancePoint(w, h, fps)
                return points.any { it.covers(wanted) }
            }
        }
        return true
    }

    private fun align(value: Int, alignment: Int) = (value + alignment - 1) / alignment * alignment

    /**
     * The HDR types the display shows in its current mode, less any the user turned off (Google TV's
     * HDR format settings). Display.getHdrCapabilities leaves those out; the API 34 replacement for
     * reading its types, Display.Mode.getSupportedHdrTypes, lists them anyway.
     */
    @Suppress("DEPRECATION") // Display.HdrCapabilities.getSupportedHdrTypes from API 34
    private fun hdrTypes(display: Display): IntArray = display.hdrCapabilities?.supportedHdrTypes ?: intArrayOf()
}
