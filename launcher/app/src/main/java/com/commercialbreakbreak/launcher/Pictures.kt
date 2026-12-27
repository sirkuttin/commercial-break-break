package com.commercialbreakbreak.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.util.LruCache
import android.widget.ImageView
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Pictures Commercial Break² points at (Continue watching, docs/cb2-contract.md section 7): an
 * `https://` address or a `content://` URI of its own (or this build's test provider). Fetched off
 * the main thread, scaled down to the tile, and kept in memory while the launcher runs. A picture
 * that can't be had leaves the tile as it is (its dark gradient).
 */
object Pictures {
    private const val TAG = "Pictures"
    private const val MAX_BYTES = 6 * 1024 * 1024

    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val pool = Executors.newFixedThreadPool(2)

    /** An image that knows which picture it was asked for, so a late answer for another is ignored. */
    class PictureView(context: Context) : ImageView(context) {
        var wanted: String? = null
    }

    /** Shows [source] in [view], scaled to about [width] px across, when it's there. */
    fun load(view: PictureView, source: String, width: Int) {
        view.wanted = source
        cache.get(source)?.let {
            view.setImageBitmap(it)
            return
        }
        pool.execute {
            val bitmap = try {
                decode(view.context, source, width)
            } catch (e: Exception) {
                Log.w(TAG, "Can't get the picture $source", e)
                null
            } ?: return@execute
            cache.put(source, bitmap)
            view.post { if (view.wanted == source) view.setImageBitmap(bitmap) }
        }
    }

    private fun decode(context: Context, source: String, width: Int): Bitmap? {
        val bytes = read(context, Uri.parse(source)) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= width) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /**
     * The picture's bytes, up to a few MB. Only https, and content URIs of Commercial Break²'s own
     * providers (a content URI could otherwise be any provider this app is allowed to read).
     */
    private fun read(context: Context, uri: Uri): ByteArray? = when {
        uri.scheme == "https" -> {
            val connection = URL(uri.toString()).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 8_000
                connection.readTimeout = 15_000
                if (connection.responseCode != HttpURLConnection.HTTP_OK) null else connection.inputStream.use { bounded(it) }
            } finally {
                connection.disconnect()
            }
        }
        uri.scheme == "content" && uri.authority?.startsWith("com.commercialbreakbreak.") == true ->
            context.contentResolver.openInputStream(uri)?.use { bounded(it) }
        else -> null
    }

    private fun bounded(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_BYTES) return null
        }
        return out.toByteArray()
    }
}
