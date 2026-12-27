package com.commercialbreakbreak.launcher

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

/**
 * The menu a held Select (or Menu) opens on a tile, and the hidden apps' list, the same on every
 * screen: a [SidePanel] on the right (home-screen spec 5.8). [changed] rebuilds the caller's
 * screen after a change, focusing the tile with the given key if there is one.
 */
class AppMenu(private val activity: Activity, private val views: TileViews, private val changed: (focus: String?) -> Unit) {

    /**
     * Dims the screen behind the panel. Settings turns it off: it's a dimmed panel itself, and
     * its lists cover it rather than dim the home screen a second time.
     */
    var dimBehind = true

    /**
     * [tile]'s menu on the home screen: Open; Add to or Remove from favorites; Move, when the
     * caller gives [move] (the rows that can be arranged: Favorites and Apps; the caller knows
     * which row the tile is in, and an app can be in both); and for apps (not Commercial Break²'s
     * services) App info, Uninstall (apps that aren't part of the system) and Hide from home
     * screen. [around] is the tiles next to it, where the focus goes when it's hidden.
     */
    fun show(tile: Tile, around: List<Tile>, move: (() -> Unit)? = null) {
        val favorite = tile.key in Apps.favorites(activity)
        val items = listOfNotNull(
            open(tile),
            favoriteItem(tile, favorite),
            move?.let { SidePanel.Item("Move", action = it) },
            appInfo(tile).takeIf { !tile.service },
            uninstall(tile).takeIf { tile.removable && !tile.service },
            hideItem(tile, neighbour(tile, around)).takeIf { !tile.service },
        )
        panel(tile, items)
    }

    /**
     * [tile]'s menu in All apps, where hidden apps are listed too ([hidden]): Open; for a hidden
     * app Show on home screen, otherwise Add to or Remove from favorites; App info; Uninstall
     * (apps that aren't part of the system); and Hide from home screen for apps that aren't
     * hidden. The tile stays in All apps whatever is chosen, so the focus stays on it.
     */
    fun showInAllApps(tile: Tile, hidden: Boolean) {
        val items = listOfNotNull(
            open(tile),
            showItem(tile).takeIf { hidden },
            favoriteItem(tile, tile.key in Apps.favorites(activity)).takeIf { !hidden },
            appInfo(tile),
            uninstall(tile).takeIf { tile.removable },
            hideItem(tile, tile.key).takeIf { !hidden },
        )
        panel(tile, items)
    }

    /** The hidden apps (Settings' Hidden apps), to open one or show it on the home screen again. */
    fun showHidden(hidden: List<Tile>) {
        SidePanel(activity, dimBehind).show("Hidden apps", null, false, hidden.map { tile ->
            SidePanel.Item(tile.label) {
                // Back from the app's menu returns to this list.
                panel(tile, listOf(open(tile), showItem(tile))) { showHidden(hidden) }
            }
        })
    }

    private fun panel(tile: Tile, items: List<SidePanel.Item>, onBack: (() -> Unit)? = null) =
        SidePanel(activity, dimBehind).show(tile.label, tile.banner ?: tile.icon, tile.banner != null, items, onBack)

    private fun open(tile: Tile) = SidePanel.Item("Open") { views.launch(tile.intent, tile.label) }

    private fun favoriteItem(tile: Tile, favorite: Boolean) =
        if (favorite) SidePanel.Item("Remove from favorites") { setFavorite(tile, false) }
        else SidePanel.Item("Add to favorites") { setFavorite(tile, true) }

    private fun appInfo(tile: Tile) = SidePanel.Item("App info") { views.launch(appInfo(tile.packageName), "App info") }

    /** Android's own uninstall prompt; the screens update when the app is gone. */
    private fun uninstall(tile: Tile) = SidePanel.Item("Uninstall") {
        views.launch(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", tile.packageName, null)), "Uninstall")
    }

    /** Hide from home screen; the focus then goes to [focus]. */
    private fun hideItem(tile: Tile, focus: String?) =
        SidePanel.Item("Hide from home screen", "It stays in All apps") { hide(tile, focus) }

    /** Where the focus goes when [tile] leaves [around]: the tile after it (or before it, at the end). */
    private fun neighbour(tile: Tile, around: List<Tile>): String? {
        val at = around.indexOf(tile)
        return (around.getOrNull(at + 1) ?: around.getOrNull(at - 1))?.key
    }

    private fun showItem(tile: Tile) = SidePanel.Item("Show on home screen") {
        Apps.setHidden(activity, tile.packageName, false)
        changed(tile.key)
        toast("${tile.label} is back on the home screen.")
    }

    private fun setFavorite(tile: Tile, favorite: Boolean) {
        Apps.setFavorite(activity, tile.key, favorite)
        changed(tile.key)
        toast(when {
            favorite -> "${tile.label} added to Favorites, at the end of the row."
            tile.service -> "${tile.label} removed. Add it back in Settings."
            else -> "${tile.label} removed from Favorites."
        })
    }

    /**
     * Hides an app from the home screen. It keeps its place in favorites, for when it's shown
     * again, and stays in All apps.
     */
    private fun hide(tile: Tile, focus: String?) {
        Apps.setHidden(activity, tile.packageName, true)
        changed(focus)
        toast("${tile.label} is hidden from the home screen. It's still in All apps.")
    }

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()

    private fun appInfo(packageName: String) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
