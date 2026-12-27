# The agreement between Commercial Break² and the launcher (contract 1)

What Commercial Break² (CB², package `com.commercialbreakbreak.app`, repo `C:\REPOS\braveTV`) offers the launcher (`com.commercialbreakbreak.launcher`), and how the launcher uses it. Changing any of it means changing both apps and raising the contract number. Backlog card: "A written agreement between the two apps".

## 1. Which CB² this is

- Application meta-data `com.commercialbreakbreak.contract` = `1` (an integer). Missing: an older CB²; the launcher falls back to its guess (exported activities with a `service` meta-data and a TV banner) and offers an update.

## 2. TV services

- Every TV service activity (`TubiCB2`, `YouTubeCB2`, `PlutoCB2`, `ParamountCB2`, and future ones) keeps its `service` meta-data (the id: `tubi`, `youtube`, `pluto`, `paramount`) and gains meta-data `tv` = `true`. Phone-only services don't get it.

## 3. The services list (read-only content provider)

- Authority `com.commercialbreakbreak.app.launcher`, exported, no permission (the data isn't sensitive; the launcher is signed with a different key, so a signature permission can't work), read-only (insert/update/delete throw `UnsupportedOperationException`).
- `content://com.commercialbreakbreak.app.launcher/services`: one row per TV service, in CB²'s order, columns:
  - `id` (String: `tubi`, …)
  - `component` (String: flattened component name of the service's activity, e.g. `com.commercialbreakbreak.app/.TubiCB2`)
  - `label` (String: "Tubi CB²")
  - `chosen` (Int 1/0: ticked in CB²'s "Which services do you use?")
  - `set_up` (Int 1/0: CB²'s first-run service choice has been completed; same value on every row)
- CB² calls `contentResolver.notifyChange(uri, null)` whenever the choice changes (`ServiceChoice.setTvChosen` and first-run completion), so the launcher can register a `ContentObserver`.
- The launcher declares `<provider android:authorities="com.commercialbreakbreak.app.launcher" />` in its `<queries>`.

## 4. Setup, then come back

- Exported activity answering action `com.commercialbreakbreak.app.action.SETUP` (category DEFAULT), started by the launcher with `setPackage("com.commercialbreakbreak.app")` and `startActivityForResult`.
- It shows CB²'s own welcome and "Which services do you use?" steps (`TvSetup`), **without** the third step ("Add them to your home screen?"), then finishes with `RESULT_OK` and a String array extra `services` (the chosen ids). Back before the end: `RESULT_CANCELED`.
- If CB² is already set up, it opens straight on the choice step (as "Choose services" does), so the launcher can also use it to change the choice.
- It never shows CB²'s picker.

## 5. Settings (exists since CB² 0.9.1)

- Action `com.commercialbreakbreak.app.action.SETTINGS` with `setPackage`, optional String extra `service` (`tubi`, `youtube`, `pluto`, `paramount`, `controller`). Unchanged.

## 6. Now playing

- While a service's web page (or CB²'s own player) plays audio or video, CB² keeps an active media session for it: PlaybackState (state, position, speed, update time; actions PLAY, PAUSE, PLAY_PAUSE, SEEK_TO, and SKIP_TO_NEXT only when there is a next item), MediaMetadata (TITLE, ARTIST = channel/show/service name, DURATION unless live, ART or ART_URI), and a `sessionActivity` that brings that service back as it was. Released or inactive when playback ends or the service closes. The launcher finds it with `MediaSessionManager.getActiveSessions` (notification access).

- **Video only while it's on screen** (2026-11-30): a CB² video's session is active only while the video is visible, full screen or in its picture-in-picture window. Home moves a playing video into the window (unless the user turned that off), so the session stays and keeps playing; when the window closes, or the video was left without one, the session ends and the launcher's card goes. A stopped video is Continue watching's, later. One CB² video at a time: opening another service or video closes the old window.

- Closing the picture-in-picture window from the launcher's card (Stop from the session) is contract 3: section 8.

## 7. Continue watching (contract 2, since CB² 0.9.4)

- Application meta-data `com.commercialbreakbreak.contract` = `2` (CB² then also keeps everything in sections 1 to 6). With contract 1 or less the launcher shows no Continue watching row.
- **Who may read it** (from the CB² release that ships contract 3): only CB² itself and the package `com.commercialbreakbreak.launcher` signed with the launcher's release certificate (SHA-256 `LAUNCHER_CERT` in `Cb2Installer.kt`, anywhere in its signing history on Android 9+). A debuggable CB² also answers that package signed with CB²'s own certificate, and adb's shell. Anyone else gets the columns and **no rows**, with no error, so a developer launcher (debug key) reading a release CB² shows no Continue watching. CB²'s setting "Share what I watch with the launcher" (on by default) off gives everyone an empty list; CB² calls `notifyChange` when it changes. An empty list for either reason is like nothing watched; `/services` stays open to any app.
- `content://com.commercialbreakbreak.app.launcher/continue` (same provider: exported, no permission, read-only): what the user was watching in CB²'s services, newest first, one row per title or video, at most about 20 (the launcher shows 10). Columns:
  - `id` (String: stable and unique per title or video; the launcher remembers removals by it)
  - `service` (String: `tubi`, …)
  - `title` (String: the show or video; for an episode, the show's name and the episode, as CB² would say it)
  - `picture` (String, may be null: an `https://` address or a `content://` URI the launcher can open; the launcher scales it)
  - `position_ms` (Long: where the user left off) and `duration_ms` (Long: 0 when live or unknown)
  - `live` (Int 1/0: a live channel; no progress bar, "Live")
  - `last_watched` (Long: epoch ms)
  - `intent` (String: an intent URI, `Intent.toUri(Intent.URI_INTENT_SCHEME)`, that opens CB² on this item where it was left). The launcher only starts it if its component is in CB²'s package.
- CB² leaves out what was finished (say, the last minute of a title) and what it can't resume.
- CB² calls `contentResolver.notifyChange(uri, null)` on `/continue` whenever the list changes (a video starts, stops, finishes or progresses; once a minute while playing is enough).
- **Removal is the launcher's**, since the provider is read-only: Hold Select, "Remove from Continue watching", remembers the item's `id` and its `last_watched`. The item stays away until CB² reports a later `last_watched` (it was watched again). The launcher forgets removals for ids that are no longer listed.
- A resumed item opens full screen like any CB² service; the launcher's Now playing card follows from section 6 as usual.

## 8. Close from the launcher (contract 3; built in CB², ships with its next release)

Owner, 2026-12-07. The launcher's Now playing card is the picture-in-picture window's remote; on the Shield, double-pressing Home (Google TV's way to the window's Close) is NVIDIA's own shortcut, which the owner keeps.

- Application meta-data `com.commercialbreakbreak.contract` = `3`, raised by CB² in the release that ships this (CB² then also keeps everything in sections 1 to 7).
- While a service's video is in its picture-in-picture window (the web page's session in `ServiceActivity`/`NowPlaying.kt`, or CB²'s own player's, `NativePlayerActivity`/`NativePlayerSession`), its session also advertises `ACTION_STOP`, and `onStop` (`transportControls.stop()`) closes the window and ends the session, exactly as when the user closes the window from the TV's picture-in-picture menu (logged as "its small window closed"); nothing is opened.
- Out of the window (full screen) the session doesn't advertise STOP, and a Stop sent anyway does nothing; never a bare stop of the player that leaves it open.
- The remote's media keys are unchanged: on CB²'s screen they still go to the page as pressed.
- **The launcher:** a Close square on the card only with contract 3 or later **and** a CB² session that advertises STOP. With contract 2 or older, no Close, even if a session advertises STOP: before contract 3, CB²'s own player's Media3 session advertises it (full screen too), and there Stop only stops the player, leaving a frozen window.
- Asked of CB² in [cb2-close-pip-task.md](cb2-close-pip-task.md).

## How the launcher uses it

- With contract ≥ 1: the services and choice come from the provider. Favorites gets the **chosen** services (home-screen spec 5.3: first time at the front in CB²'s order; a service chosen later at the end; one the user removed from Favorites stays removed). Unchosen services aren't added and aren't marked seen, so choosing them later in CB² adds them.
- Without it: today's guess, every TV service, and a message-bar offer to update CB².
- Installing CB², the first-time setup and updates: home-screen spec section 7.
