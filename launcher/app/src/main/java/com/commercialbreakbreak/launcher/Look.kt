package com.commercialbreakbreak.launcher

import android.graphics.Color

/** The launcher's colours and its panels' sizes, shared by its screens (home-screen spec 8). */
object Look {
    val BACKGROUND = Color.rgb(0x12, 0x12, 0x14)
    val CARD = Color.rgb(0x2a, 0x2a, 0x30)
    /** Side panels over a screen (a tile's menu, Settings). */
    val PANEL = Color.rgb(0x20, 0x20, 0x24)
    /** A panel's items. */
    val ITEM = Color.rgb(0x2a, 0x2a, 0x30)
    /** What dims the screen behind a panel: 62% black. */
    val DIM = Color.argb(158, 0, 0, 0)
    /** Small grey sub-titles (All apps' "Came with the TV"). */
    val SUBTITLE = Color.rgb(0x9a, 0x9a, 0xa2)

    /** A side panel's width, in dp. */
    const val PANEL_WIDTH = 380
    /** A panel item's corners, in dp. */
    const val ITEM_CORNER = 10
    /** A panel item's height, in dp (it was 52; 44 fits an app's six items with the outline whole). */
    const val ITEM_HEIGHT = 44
    /** The focused item's white outline, in dp. */
    const val OUTLINE = 3
}
