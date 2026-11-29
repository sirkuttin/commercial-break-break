package com.commercialbreakbreak.app

import android.app.Activity
import android.graphics.Color
import android.media.MediaDrm
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.util.EventLogger
import androidx.media3.ui.PlayerView
import java.io.File
import java.util.UUID

/**
 * DEBUG BUILDS ONLY (src/debug): a feasibility test of playing Pluto TV's on-demand streams in a
 * native Media3 player with the device's own (hardware, L1) Widevine instead of WebView's L3.
 *
 * Not reachable from the app's UI. Started over adb with the stream details in a file pushed to
 * the app's external files folder (so no tokens go on a command line or into the repo):
 *
 *   adb push spike.txt /sdcard/Android/data/com.commercialbreakbreak.app/files/spike.txt
 *   adb shell am start -n com.commercialbreakbreak.app/.NativePlayerSpike
 *
 * spike.txt lines: manifest=<url>, license=<url>, header.<Name>=<value> (license request headers),
 * manifestHeader.<Name>=<value>, ua=<user agent>, strip=true (PlutoAds.strip on the manifest),
 * highest=true (force the highest rendition), level=L3 (ask for software Widevine instead),
 * start=<seconds> (start position).
 * Logs go to logcat under the tag CB2spike.
 */
@OptIn(UnstableApi::class)
class NativePlayerSpike : Activity() {

    private var player: ExoPlayer? = null
    private lateinit var infoText: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var drmLine = ""
    private var videoLine = "video: -"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val config = readConfig()
        val playerView = PlayerView(this)
        infoText = TextView(this).apply {
            setTextColor(Color.YELLOW)
            setBackgroundColor(0x99000000.toInt())
            textSize = 14f
            setPadding(16, 8, 16, 8)
        }
        setContentView(FrameLayout(this).apply {
            addView(playerView)
            addView(infoText, FrameLayout.LayoutParams(-2, -2).apply { gravity = Gravity.TOP or Gravity.START })
        })

        drmLine = describeDrm(config["level"])
        log(drmLine)

        val manifest = config["manifest"] ?: return fail("no manifest= in ${configFile()}")
        val license = config["license"] ?: return fail("no license= in ${configFile()}")
        val ua = config["ua"] ?: DEFAULT_UA
        val licenseHeaders = config.filterKeys { it.startsWith("header.") }.mapKeys { it.key.removePrefix("header.") }
        val manifestHeaders = config.filterKeys { it.startsWith("manifestHeader.") }.mapKeys { it.key.removePrefix("manifestHeader.") }

        val http = DefaultHttpDataSource.Factory().setUserAgent(ua).setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(manifestHeaders)
        val drmCallback = HttpMediaDrmCallback(license, true, DefaultHttpDataSource.Factory().setUserAgent(ua))
        licenseHeaders.forEach { (k, v) -> drmCallback.setKeyRequestProperty(k, v) }
        val level = config["level"]
        val drm = DefaultDrmSessionManager.Builder()
            .setUuidAndExoMediaDrmProvider(C.WIDEVINE_UUID) { uuid ->
                FrameworkMediaDrm.newInstance(uuid).also { if (level != null) it.setPropertyString("securityLevel", level) }
            }
            // Pluto's stitched manifests mix clear ad periods with encrypted title periods.
            .setMultiSession(true)
            .setPlayClearSamplesWithoutKeys(true)
            .setUseDrmSessionsForClearContent(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)
            .build(drmCallback)

        val strip = config["strip"] == "true"
        val dataSources = DataSource.Factory { ManifestStripping(http.createDataSource(), manifest, strip) }
        val sources = DefaultMediaSourceFactory(dataSources).setDrmSessionManagerProvider { drm }

        val p = ExoPlayer.Builder(this).setMediaSourceFactory(sources).build()
        player = p
        if (config["highest"] == "true") {
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setForceHighestSupportedBitrate(true).build()
        }
        playerView.player = p
        p.addAnalyticsListener(EventLogger("CB2spike-ev"))
        p.addAnalyticsListener(Listener())
        val mime = if (manifest.contains(".m3u8")) MimeTypes.APPLICATION_M3U8 else MimeTypes.APPLICATION_MPD
        p.setMediaItem(MediaItem.Builder().setUri(manifest).setMimeType(mime)
            .setDrmConfiguration(MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID).setLicenseUri(license).build())
            .build())
        config["start"]?.toLongOrNull()?.let { p.seekTo(it * 1000) }
        p.prepare()
        p.playWhenReady = true
        handler.post(object : Runnable {
            override fun run() {
                refresh()
                handler.postDelayed(this, 1000)
            }
        })
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        super.onDestroy()
    }

    private fun refresh() {
        val p = player ?: return
        val c = p.videoDecoderCounters
        val frames = if (c == null) "" else "  frames rendered ${c.renderedOutputBufferCount} dropped ${c.droppedBufferCount}"
        val line = "pos ${p.currentPosition / 1000}s / ${p.duration / 1000}s  state ${p.playbackState}$frames"
        infoText.text = "NATIVE SPIKE  $drmLine\n$videoLine\n$line"
        if (p.currentPosition / 1000 % 10 == 0L) log(line)
    }

    private inner class Listener : AnalyticsListener {
        override fun onVideoInputFormatChanged(eventTime: AnalyticsListener.EventTime, format: Format, decoderReuseEvaluation: DecoderReuseEvaluation?) {
            videoLine = "video: ${format.width}x${format.height} ${format.bitrate / 1000} kbps ${format.codecs} drm=${format.drmInitData != null}"
            log("video format $videoLine id=${format.id}")
        }

        override fun onAudioInputFormatChanged(eventTime: AnalyticsListener.EventTime, format: Format, decoderReuseEvaluation: DecoderReuseEvaluation?) {
            log("audio format ${format.codecs} ${format.bitrate / 1000} kbps ${format.channelCount}ch lang=${format.language}")
        }

        override fun onVideoDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
            log("video decoder $decoderName")
            videoLine += "  [$decoderName]"
        }

        override fun onTracksChanged(eventTime: AnalyticsListener.EventTime, tracks: Tracks) {
            for (group in tracks.groups) {
                for (i in 0 until group.length) {
                    val f = group.getTrackFormat(i)
                    log("track ${group.type} ${f.sampleMimeType} ${f.width}x${f.height} ${f.bitrate / 1000}kbps lang=${f.language} " +
                        "supported=${group.isTrackSupported(i)} selected=${group.isTrackSelected(i)} label=${f.label}")
                }
            }
        }

        override fun onDrmKeysLoaded(eventTime: AnalyticsListener.EventTime) = log("DRM keys loaded")
        override fun onDrmSessionAcquired(eventTime: AnalyticsListener.EventTime, state: Int) = log("DRM session acquired state=$state")
        override fun onDrmSessionManagerError(eventTime: AnalyticsListener.EventTime, error: Exception) = log("DRM error $error cause=${error.cause}")
        override fun onPlayerError(eventTime: AnalyticsListener.EventTime, error: PlaybackException) {
            log("player error ${error.errorCodeName} $error cause=${error.cause}")
            videoLine = "ERROR ${error.errorCodeName}: ${error.cause}"
        }

        override fun onLoadError(eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo, mediaLoadData: MediaLoadData, error: java.io.IOException, wasCanceled: Boolean) =
            log("load error ${loadEventInfo.uri.toString().take(100)} $error")
    }

    /** Widevine's properties on this device, at the level the player will ask for. */
    private fun describeDrm(level: String?): String = try {
        val drm = MediaDrm(WIDEVINE)
        if (level != null) drm.setPropertyString("securityLevel", level)
        val systemId = runCatching { drm.getPropertyString("systemId") }.getOrDefault("?")
        val line = "Widevine ${drm.getPropertyString("securityLevel")} maxHdcp=${drm.getPropertyString("maxHdcpLevel")} " +
            "hdcp=${drm.getPropertyString("hdcpLevel")} systemId=$systemId version=${drm.getPropertyString("version")}"
        drm.close()
        line
    } catch (e: Exception) {
        "Widevine unavailable: $e"
    }

    private fun configFile() = File(getExternalFilesDir(null), "spike.txt")

    private fun readConfig(): Map<String, String> = runCatching {
        configFile().readLines().map { it.trim() }.filter { it.contains('=') && !it.startsWith("#") }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
    }.getOrDefault(emptyMap())

    private fun fail(message: String) {
        log(message)
        infoText.text = message
    }

    private fun log(message: String) {
        Log.i(TAG, message)
    }

    /** Hands every request through, but serves [manifest] with Pluto's ad periods removed when [strip]. */
    private class ManifestStripping(private val upstream: DataSource, manifest: String, private val strip: Boolean) : DataSource {
        private val manifestPath = Uri.parse(manifest).path
        private var buffered: ByteArrayDataSource? = null
        private var uri: Uri? = null

        override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

        override fun open(dataSpec: DataSpec): Long {
            uri = dataSpec.uri
            if (!strip || dataSpec.uri.path != manifestPath) return upstream.open(dataSpec)
            upstream.open(dataSpec)
            val body = upstream.use { readAll(it) }
            val stripped = runCatching { PlutoAds.strip(body) }.onFailure { Log.w(TAG, "strip failed: $it") }.getOrNull()
            Log.i(TAG, "manifest ${body.size} bytes, stripped=${stripped != null} (${stripped?.size})")
            val source = ByteArrayDataSource(stripped ?: body)
            buffered = source
            return source.open(DataSpec(dataSpec.uri))
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            buffered?.read(buffer, offset, length) ?: upstream.read(buffer, offset, length)

        override fun getUri(): Uri? = uri
        override fun getResponseHeaders(): Map<String, List<String>> = if (buffered != null) emptyMap() else upstream.responseHeaders

        override fun close() {
            val b = buffered
            buffered = null
            if (b != null) b.close() else upstream.close()
        }

        private fun readAll(source: DataSource): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(65536)
            while (true) {
                val n = source.read(chunk, 0, chunk.size)
                if (n == C.RESULT_END_OF_INPUT) break
                out.write(chunk, 0, n)
            }
            return out.toByteArray()
        }

        private inline fun <T> DataSource.use(block: (DataSource) -> T): T = try { block(this) } finally { close() }
    }

    companion object {
        private const val TAG = "CB2spike"
        private val WIDEVINE = UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)
        private const val DEFAULT_UA = "Mozilla/5.0 (Linux; Android 9; AFTKA) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/108.0.5359.160 Safari/537.36"
    }
}
