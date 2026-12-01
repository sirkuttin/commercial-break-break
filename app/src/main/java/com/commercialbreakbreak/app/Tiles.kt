package com.commercialbreakbreak.app

import android.app.Activity

// One activity per service. Each is its own activity (not an activity-alias) because Android
// ignores taskAffinity on aliases: alias tiles shared one task, so opening one service brought
// back whichever other service was already open. The service id is in the manifest's meta-data
// for each. Only the picker ([PickerActivity]) is on the home screen: launchers such as Projectivy
// show one tile per app, which merged the service tiles into one. The service activities stay
// exported so a launcher shortcut (or adb) can still open one directly.

class TubiCB2 : ServiceActivity()

class YouTubeCB2 : ServiceActivity()

class PlutoCB2 : ServiceActivity()

class ParamountCB2 : ServiceActivity()

class PrimeVideoCB2 : ServiceActivity()

// Phone-only services (see Service.tv): their own activities and phone icons, but no TV tile.

class SoundCloudCB2 : ServiceActivity()

class SpotifyCB2 : ServiceActivity()

class YouTubeMusicCB2 : ServiceActivity()

/** A service as the picker shows it. */
class Tile(val id: String, val name: String, val picture: Int, val activity: Class<out Activity>)

val tiles = listOf(
    Tile("tubi", "Tubi", R.drawable.tile_tubi, TubiCB2::class.java),
    Tile("youtube", "YouTube", R.drawable.tile_youtube, YouTubeCB2::class.java),
    Tile("pluto", "Pluto TV", R.drawable.tile_pluto, PlutoCB2::class.java),
    Tile("paramount", "Paramount+", R.drawable.tile_paramount, ParamountCB2::class.java),
    Tile("primevideo", "Prime Video", R.drawable.tile_primevideo, PrimeVideoCB2::class.java),
)
