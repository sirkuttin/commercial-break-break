package com.commercialbreakbreak.app

import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder

/**
 * The TV services and the user's choice of them, for the Commercial Break launcher (contract 1, see
 * docs/development.md, For launchers): `content://com.commercialbreakbreak.app.launcher/services`,
 * one row per TV service in the picker's order ([tiles]), with the columns [COLUMNS]. Since
 * contract 2 also `.../continue`: what was watched, newest first ([ContinueWatching]), with the
 * columns [CONTINUE_COLUMNS].
 *
 * Exported without a permission: the launcher is signed with another key, so a signature permission
 * can't let it in. Nothing in /services is private (which services exist, which are ticked, whether
 * the first-run question was answered), so any app may read it. /continue says what was watched, so
 * only the launcher and CB² get its rows ([ContinueWatching.mayRead]; anyone else gets none, and
 * no error). Read-only: inserting, updating and deleting throw, so no other app
 * can change the choice. Each query reads the picker's preferences (in memory after the first read)
 * and the activities' labels, nothing more, so it is cheap, and safe on a phone too, where it lists
 * the same TV services with the TV choice (no phone screen sets it, so there they are all ticked and
 * set_up is 0, unless [LauncherSetupActivity] was used on the phone).
 *
 * [changed] tells a launcher's ContentObserver whenever the choice changes ([ServiceChoice.setTvChosen],
 * which also ends the first-run setup).
 */
class LauncherProvider : ContentProvider() {

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val context = context ?: return null
        return when (matcher(context).match(uri)) {
            SERVICES -> services(context)
            // Binder.getCallingUid: who is asking, as Android knows it (this is the binder thread).
            CONTINUE -> continueWatching(context, ContinueWatching.mayRead(context, Binder.getCallingUid()))
            else -> null
        }
    }

    private fun services(context: Context): Cursor {
        val chosen = ServiceChoice.tvChosen(context).map { it.id }.toSet()
        val setUp = if (ServiceChoice.tvFirstRun(context)) 0 else 1
        // Every column, whatever projection was asked for: the contract has five, and a launcher
        // reads them by name (getColumnIndexOrThrow).
        val cursor = MatrixCursor(COLUMNS, tiles.size)
        for (tile in tiles) {
            val component = ComponentName(context, tile.activity)
            cursor.addRow(arrayOf<Any>(
                tile.id,
                component.flattenToShortString(),
                label(context, component, tile),
                if (tile.id in chosen) 1 else 0,
                setUp,
            ))
        }
        // The launcher's own observer on this cursor hears of a change too.
        cursor.setNotificationUri(context.contentResolver, servicesUri(context))
        return cursor
    }

    /**
     * What was watched, newest first ([ContinueWatching.listed]), with the columns [CONTINUE_COLUMNS]
     * (contract 2). A title with no screen to open it (a service CB² has no tile for) is left out.
     * A caller that may not read it ([mayRead] false) gets the columns and no rows.
     */
    private fun continueWatching(context: Context, mayRead: Boolean): Cursor {
        val rows = if (mayRead) ContinueWatching.listed(ContinueWatching.store(context).load()) else emptyList()
        val cursor = MatrixCursor(CONTINUE_COLUMNS, rows.size)
        for (item in rows) {
            val intent = ContinueWatching.intentUri(context, item) ?: continue
            cursor.addRow(arrayOf<Any?>(
                item.id, item.service, item.title, item.picture, item.positionMs, item.durationMs,
                if (item.live) 1 else 0, item.lastWatched, intent,
            ))
        }
        cursor.setNotificationUri(context.contentResolver, continueUri(context))
        return cursor
    }

    /** The activity's label as the launcher shows it ("Tubi CB²"); its name if that can't be read. */
    private fun label(context: Context, component: ComponentName, tile: Tile): String =
        try {
            context.packageManager.getActivityInfo(component, 0).loadLabel(context.packageManager).toString()
        } catch (e: Exception) {
            Cb2Log.w(TAG, "no label for ${tile.id}: ${e.javaClass.simpleName}")
            "${tile.name} CB²"
        }

    override fun getType(uri: Uri): String? {
        val context = context ?: return null
        return when (matcher(context).match(uri)) {
            SERVICES -> "vnd.android.cursor.dir/vnd.${context.packageName}.service"
            CONTINUE -> "vnd.android.cursor.dir/vnd.${context.packageName}.continue"
            else -> null
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException(READ_ONLY)

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException(READ_ONLY)

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException(READ_ONLY)

    companion object {
        private const val TAG = "CB2launcher"
        private const val READ_ONLY = "Commercial Break²'s lists for the launcher are read-only"
        private const val SERVICES = 1
        private const val CONTINUE = 2

        /** The rows' columns, in this order (contract 1). */
        val COLUMNS = arrayOf("id", "component", "label", "chosen", "set_up")

        /** The Continue watching rows' columns, in this order (contract 2). */
        val CONTINUE_COLUMNS = arrayOf("id", "service", "title", "picture", "position_ms", "duration_ms", "live", "last_watched", "intent")

        /**
         * This build's authority: `com.commercialbreakbreak.app.launcher` (the manifest's
         * `${applicationId}.launcher`). The newUser test build is `com.commercialbreakbreak.app.test`,
         * so its own is `com.commercialbreakbreak.app.test.launcher`, as two apps can't share one.
         */
        fun authority(context: Context) = "${context.packageName}.launcher"

        fun servicesUri(context: Context): Uri = Uri.parse("content://${authority(context)}/services")

        fun continueUri(context: Context): Uri = Uri.parse("content://${authority(context)}/continue")

        private fun matcher(context: Context) = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(authority(context), "services", SERVICES)
            addURI(authority(context), "continue", CONTINUE)
        }

        /** The choice changed: a launcher observing the services list reads it again. */
        fun changed(context: Context) {
            context.contentResolver.notifyChange(servicesUri(context), null)
        }
    }
}
