package com.commercialbreakbreak.launcher

import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileOutputStream

/**
 * Debug builds only: a made-up Continue watching list in the shape of docs/cb2-contract.md
 * section 7, so the home screen's row can be tried on a TV before Commercial Break² offers one.
 * Turned on with `--es cb2_continue demo` (or `empty`) on the home screen's start (see
 * [Cb2Updates.debugExtras]).
 *
 * `content://com.commercialbreakbreak.launcher.debug/continue/demo` is the list; its resume
 * intents open Commercial Break²'s services. Items can be changed from a computer, which also
 * tells the home screen, as CB² would:
 * `adb shell content update --uri content://com.commercialbreakbreak.launcher.debug/continue/demo --bind position_ms:l:6000000 --where "id=tubi1"`
 * (`last_watched` and `position_ms` can be bound; an update without `last_watched` sets it to now).
 */
class DebugContinueProvider : ContentProvider() {

    private class Row(
        val id: String, val service: String, val title: String, val picture: String?,
        var positionMs: Long, val durationMs: Long, val live: Boolean, var lastWatched: Long,
    )

    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor {
        val cursor = MatrixCursor(COLUMNS)
        if (uri.lastPathSegment == "empty") return cursor
        synchronized(rows) {
            rows.forEach { row ->
                val component = ComponentName(Apps.CB2, "com.commercialbreakbreak.app." + CLASSES.getValue(row.service))
                cursor.addRow(arrayOf(
                    row.id, row.service, row.title, row.picture, row.positionMs, row.durationMs,
                    if (row.live) 1 else 0, row.lastWatched,
                    Intent().setComponent(component).toUri(Intent.URI_INTENT_SCHEME),
                ))
            }
        }
        return cursor
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int {
        val id = selectionArgs?.firstOrNull() ?: selection?.substringAfter("=")?.trim('\'', '"', ' ') ?: return 0
        var count = 0
        synchronized(rows) {
            rows.filter { it.id == id }.forEach { row ->
                values?.getAsLong("position_ms")?.let { row.positionMs = it }
                row.lastWatched = values?.getAsLong("last_watched") ?: System.currentTimeMillis()
                count++
            }
        }
        if (count > 0) context?.contentResolver?.notifyChange(Uri.parse("content://$AUTHORITY/continue/demo"), null)
        return count
    }

    /** `/picture/<n>`: a picture drawn on the spot, as CB² could serve its own from a content URI. */
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val n = uri.lastPathSegment?.toIntOrNull() ?: return null
        val file = File(context!!.cacheDir, "debug-picture-$n.png")
        if (!file.exists()) {
            val bitmap = Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val hue = (n * 67) % 360
            paint.shader = LinearGradient(0f, 0f, 480f, 270f, Color.HSVToColor(floatArrayOf(hue.toFloat(), 0.7f, 0.9f)),
                Color.HSVToColor(floatArrayOf(((hue + 60) % 360).toFloat(), 0.8f, 0.4f)), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, 480f, 270f, paint)
            paint.shader = null
            paint.color = Color.WHITE
            paint.textSize = 120f
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("#$n", 240f, 160f, paint)
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = throw UnsupportedOperationException()

    private companion object {
        const val AUTHORITY = "com.commercialbreakbreak.launcher.debug"
        val COLUMNS = arrayOf("id", "service", "title", "picture", "position_ms", "duration_ms", "live", "last_watched", "intent")
        val CLASSES = mapOf("tubi" to "TubiCB2", "youtube" to "YouTubeCB2", "pluto" to "PlutoCB2", "paramount" to "ParamountCB2")
        const val MIN = 60_000L
        const val HOUR = 60 * MIN

        // Fixed, so a restart (this runs inside the launcher's process) doesn't make everything
        // look freshly watched, which would bring removed items back.
        const val BASE = 1_780_000_000_000L

        val rows: MutableList<Row> = run {
            val now = BASE
            mutableListOf(
                Row("tubi1", "tubi", "The Long Road Home", "content://$AUTHORITY/picture/1", 78 * MIN, 120 * MIN, false, now - 1 * HOUR),
                Row("yt1", "youtube", "How Bridges Are Built: the full documentary, with all the engineering explained in plain words",
                    "https://www.gstatic.com/webp/gallery/1.jpg", 12 * MIN, 48 * MIN, false, now - 2 * HOUR),
                Row("pluto1", "pluto", "Pluto TV News", null, 0, 0, true, now - 3 * HOUR),
                Row("para1", "paramount", "Season 2 · The Return of the Episode With a Very Long Title", "content://$AUTHORITY/picture/2",
                    30 * MIN, 95 * MIN, false, now - 4 * HOUR),
                Row("yt2", "youtube", "Quick clip", null, 110_000, 2 * MIN, false, now - 5 * HOUR),
                Row("tubi2", "tubi", "Almost finished", null, 7190_000, 120 * MIN, false, now - 6 * HOUR),
                Row("tubi3", "tubi", "No length known", "content://$AUTHORITY/picture/3", 5 * MIN, 0, false, now - 7 * HOUR),
            ) + (4..8).map { Row("more$it", "tubi", "More title $it", null, it * MIN, 100 * MIN, false, now - (4 + it) * HOUR) }
        }.toMutableList()
    }
}
