# Home screen spec: design D (for the developers)

Everything the home screen shows and does, as approved by the owner on 2026-11-30, precise enough to build without guessing. Written by the designer; the owner reviewed every feature in the clickable prototype.

- **Try it:** the prototype (published as "Prototype: the home screen", built from `outputs/design/prototype-src.html`, local only). Keyboard: arrows = D-pad, Enter = Select (hold = menu), Esc = Back (hold = the TV's Settings), H = Home, P = music on/off, I = a TV set with HDMI inputs, N = many apps. It opens on design D. When this spec and the prototype disagree, **this spec wins**; tell the designer.
- **Pictures:** `outputs/design/mockups/v3-*.jpg` (design D) and the published "Mockups" page.
- **Background:** [`docs/design/research.md`](research.md).
- **How we work still applies** (`CLAUDE.md`): each feature becomes a backlog card, built in order, solid on the Shield before the next. Section 11 suggests the cards.

Sizes are in dp. On the Shield at 1080p, 1 dp = 2 px (screen 960 × 540 dp); the prototype is drawn in px, so halve its numbers.

---

## 1. The owner's decisions (2026-11-30)

| Decision | Owner's words |
|---|---|
| Design D: a page of rows, top to bottom: Now playing, Favorites, Continue watching, Apps, Inputs, TV shortcuts | "design d is great" |
| **No Commercial Break² row.** Its services go into Favorites automatically | "get rid of the commercial break row and just auto add them to favorites" |
| The Apps row of design A (your apps first, then the TV's own apps, games, phone apps, then All apps) | "option A is nice" |
| Now playing card | "now playing is sweet" |
| TV shortcuts row | "tv shortcuts are nice" |
| Rows start lower on the screen | "rows lower please" |
| App menu as a side panel, and everything else in the prototype | "i like the menu options and everything else i didn't mention" |
| Hidden apps stay findable in All apps, with "Show on home screen" | Found while testing: "i hid pandora … i wanted to go to all apps to find it and unhide it" |

Reversed earlier decisions: the Commercial Break² row (it existed "always"); the All apps grid stays, as before. Section 9 lists what changes in today's code.

---

## 2. The screen at a glance

```
 [mic] [all apps]                                  [bell] [wifi] [gear]  12:13
 [ message bar, only when there's something to say: update, failure, offline ]
                         (space)
 Now playing                                    ← only while something plays
 [ Pandora art | Golden Hour / The Lanterns ][Pause][Next]
 Favorites
 [Tubi CB²][YouTube CB²][Pluto TV CB²][Paramount+ CB²][Pandora] …
 Continue watching                              ← from Commercial Break² only
 [The Long Road Home · 42 min left] [ … ] …
 Apps
 [Pandora][Plex][Plex Media Server][Projectivy][Play Movies][Play Store] … [Brave][Files] … [All apps]
 Inputs                                         ← only on TV sets with HDMI
 [HDMI 1 · PlayStation][HDMI 2 · Cable box] …
 TV shortcuts
 [Sleep now][Wi-Fi][Bluetooth][Picture][Sound][All TV settings]
```

A row appears only when it has something in it; no row ever shows an empty message. Rows are always in this order. The page scrolls up and down (section 4); each row scrolls sideways on its own when it's longer than the screen.

---

## 3. Sizes and spacing

| Thing | dp |
|---|---|
| Left and right margin | 46 |
| Banner tile (apps, favorites, Continue watching) | 164 × 92, corners 8 |
| Square tile (phone apps, Inputs, TV shortcuts, Now playing buttons) | 92 × 92, corners 8 |
| Now playing card | 340 × 92 (two banners and the gap) |
| Gap between tiles in a row | 12 |
| Row title | 18 sp bold, white; its top is 30 above the tiles |
| Space under each row's tiles | 24 (empty), so rows are **146** apart (30 + 92 + 24) |
| Focused tile's name | 17 sp, **above** the tile, on the row title's line: its left edge is the tile's, but at least 16 after the end of the title, and moved left so it ends inside the right margin; it follows the tile as the row slides; cut with "…" if it can't fit. No name for the Now playing row or the Get Commercial Break² tile |
| First row title, page at the top | **100 from the top of the screen** with nothing in the message bar, **135** while it shows a message (the bar needs the room). With 100, Favorites, Continue watching and Apps all show whole on a 540 high screen (the Apps tiles end at 514) |
| Top bar | round buttons 44 at 12 from the top; clock 32 sp |
| Focused tile | grows to 110%, elevation 8; outline 3 white (#FFFFFF), with a dark ring 2 (#141416, corners 5 against the outer 8) directly inside it so it shows on near-white banners; while moving: the outer ring yellow (#FFD400), same dark ring. Drawn over the banner's outer 5 (UX review section 3) |
| Phone app icon inside its square | 48, centred |
| Square tile icon (shortcuts, inputs, buttons) | 32, label 12 sp under it, up to 2 lines (UX review P8, was 11) |
| Below the last row | 32 (was 20): a TV that crops its edge still leaves the last row clear (UX review P12) |

Five banners make the full width exactly: 46 + 5 × 164 + 4 × 12 + 46 = 960. The focused tile's 10% growth must never touch the row title or the focused name above it (that is why titles sit 30 above). At 720p the dp sizes are the same, so the layout is the same; check it.

---

## 4. Moving around (applies everywhere on the home screen)

- **Left / Right:** along the row. No wrapping at either end. Left from the first tile and Right from the last tile do nothing (the same fix the top bar just got: never jump into another row).
- **Up / Down:** to the row above or below, onto the tile whose centre is nearest horizontally. Up from the first row goes to the top bar (nearest button); Down from the top bar goes to the first row.
- **Rows slide sideways** only as far as needed for the focused tile to show whole (as today).
- **The page scrolls up and down:** at the top, the first row title is 100 dp down (135 while the message bar shows a message). While the focused row's grown tile fits on the screen with the page at the top, the page stays at the top. Otherwise the page moves so the focused row's tiles sit **246 dp** from the top of the screen (one row visible above, about one below), never past the end of the page. Smooth, about 200 ms.
- **Video in the corner:** while a Commercial Break² video plays in its picture-in-picture window (Now playing has a CB² session, playing or paused), a row level with the window slides further left, so the focused tile ends left of it, and a name level with it ends left of it too. Other rows are unaffected. Android doesn't say where the window is, so the launcher keeps 266 × 140 free, 24 from the right and 24 from the bottom (`CornerWindow` in `HomeLayout.kt`): measured on the onn 4K Pro with its frame (2026-12-27), **still to measure on the Shield**. Without Notification access, or for a video that publishes no media session, the launcher can't know and nothing moves.
- **Home:** page to the top, focus on the **first favorite** (with no favorites: the first tile of the first row under Now playing). The focus never lands on the message bar or Now playing by itself. Same after the TV wakes from sleep (today's rule, with "first CB² service" replaced by "first favorite").
- **Back on the home screen:** if the focus isn't on the first favorite, go there and scroll to the top. If it already is, nothing. **Hold Back:** the TV's Settings panel (unchanged).
- **Back from an app:** focus on the tile that opened it, page scrolled so it shows.
- **When a tile disappears** (hidden, uninstalled, removed from favorites, Continue watching item removed, Now playing ends): focus goes to the tile that took its place, or the one before it if it was the last; if the whole row went, to the same position in the row below (or above if it was the last row).
- **When a row appears above the focus** (Now playing starts while you're in Favorites): the focus stays on the same tile and the page adjusts so it doesn't jump under the remote.

---

## 5. The rows

### 5.1 Top bar (unchanged)

Left: Search (mic; shown only where the TV resolves the Assistant or its search screen, so a TV with neither has no dead button: UX review P9), All apps (grid). Right: notifications bell (no count: Android keeps the number to the TV's own apps), network symbol (red and crossed out when there's no network), gear, clock. Built as today (`TopBar.kt`), including the new rule that Left from the first button and Right from the last go nowhere.

### 5.2 Now playing

**What you see:** while any app plays music or video in the background (Pandora, Spotify, a YouTube video in the background), a row titled "Now playing" at the very top: one wide card (the track's artwork, or the app's banner if there is none; the title in 18 sp bold; artist and app name in 12 sp grey; a 4 dp progress bar along the bottom in #FFD54A when the app reports position and length), then a **Pause** (or **Play**) square and a **Next** square. The card goes away when playback stops; it stays while paused. **No name above** the card or its squares: the card already says the title and the app, and each square carries its own label (UX review P4).

**What it does:**
- Select on the card: opens the playing app (its launch intent, or the session's `sessionActivity` if it has one).
- Pause/Play: toggles playback; the square changes between Pause and Play at once.
- Next: skips to the next track. Shown only if the app supports skipping (`PlaybackState.ACTION_SKIP_TO_NEXT`).
- Close (owner, 2026-12-07): a square with an ✕ after Next, shown only for a Commercial Break² video whose session says it can be stopped (`PlaybackState.ACTION_STOP`), from a CB² with contract 3 or later (which says so only while the video is in its corner, picture-in-picture, window). Select calls `transportControls.stop()`: CB² closes the window and ends its session, as when the window is closed from the TV's own picture-in-picture menu, and the card goes by itself. It doesn't open CB²'s screen. If the focus was on Close, it moves to the next row as for any row that goes. An older CB² (contract 2 or less) gets no Close, even where its own player's session says it can be stopped (there Stop would only stop the player and freeze the window), and other apps never do (their Stop may only stop the music, which Pause already does). **Why:** the card is the corner window's remote. Google TV offers the window's Full screen, Close and Pause by double-pressing Home, but on the Shield double-press Home is NVIDIA's own shortcut, which the owner keeps; Full screen (the card) and Pause were already here, Close was missing. What CB² does: [the agreement](../cb2-contract.md), section 8.
- No menu on these tiles.
- If two apps have sessions, show the one that is playing; if none is playing, the most recently paused one.

**How (Android):** `MediaSessionManager.getActiveSessions(ComponentName(this, NowPlayingListener::class.java))` with `addOnActiveSessionsChangedListener`, plus a `MediaController.Callback` per session for metadata and state. This requires the launcher to have **Notification access**: declare an empty `NotificationListenerService` (`NowPlayingListener`) in the manifest with `BIND_NOTIFICATION_LISTENER_SERVICE`.

**Turning it on (the permission):** without notification access the row simply never appears. Settings (gear) then shows an item **"Show what's playing"** ("Lets the home screen show music and videos playing in the background"), which opens `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`. Some TVs hide that screen (Projectivy users on Android 11 couldn't find it). If the intent doesn't resolve, the item instead shows one sentence: "This TV hides that switch. It can be turned on from a computer:" and the command `adb shell cmd notification allow_listener com.commercialbreakbreak.launcher/.NowPlayingListener`. When access is granted, the item disappears. *(The owner saw the card, not this setup step; show the owner the wording when it's built.)*

### 5.3 Favorites (with the Commercial Break² services in it)

**What you see:** the row titled "Favorites": the Commercial Break² services first (their banners, with the CB² mark already on them), then the apps the owner added (Pandora on the owner's Shield). Tiles are the 164 × 92 banners.

**Commercial Break² services are added by themselves:**
- The launcher remembers which services it has already seen (a set of component names, like favorites).
- When it finds a service it hasn't seen (on first start, or when CB² adds a new one later), it adds it to Favorites and marks it seen. On the **first** start they go at the **front**, in Commercial Break²'s order (Tubi, YouTube, Pluto TV, Paramount+). A service that appears **later** goes at the **end** of Favorites.
- Once in Favorites, a service is an ordinary favorite: it can be moved and removed like Pandora.
- A service the owner removed stays "seen" and is **never re-added by itself**. It can be added back from Settings (5.8) or from All apps (5.9).
- This holds **before Commercial Break²'s first-time choice** too, when nothing is added yet and the chosen services show at the front without being in Favorites: the launcher remembers every service the owner removes (separately from "seen"), and a removed one doesn't show there, doesn't come back when the choice is done, and Settings lists it as "not in Favorites". So a Remove, and the messages after it ("removed", "added … at the end of the row"), are true in every state.
- If Commercial Break² is uninstalled, its services disappear from the row but stay in the favorites list, so they come back in the same places if CB² is reinstalled.
- **Existing setups:** today's favorites keep their order; services not yet in Favorites are added at the front, in CB²'s order, before the existing ones. (On the owner's Shield: Tubi, Pluto TV, Paramount+, then YouTube CB² and Pandora where they were. The owner can move them.)
- When the two apps' written agreement exists (milestone-2 card "A written agreement between the two apps"), "services" means the services the user **chose** in Commercial Break², not every TV service CB² has. Until then, every TV service (today's rule in `Apps.kt`).

**Moving a favorite:** as today (menu, Move, Left/Right, Select or Back to put it down, yellow outline meanwhile).

**When Commercial Break² isn't installed:** Favorites starts with a **Get Commercial Break²** tile (164 × 92): dark grey (#1D1D22 to #3A3A42), a yellow download arrow, "Get Commercial Break²" in 13.5 sp bold, "Ad-free streaming" in 10.5 sp under it, and the white CB² pill in the top-right corner. It has no menu and can't be moved or removed; it goes away when CB² is installed. Select starts the install (section 7.1).

**A service Commercial Break² no longer has** (still in Favorites, but CB² dropped it in an update): the tile stays where it is, its banner greyed (grayscale, 30% opacity) with a black pill across the bottom: "Not in Commercial Break² any more". Select opens a side panel: title = the service's name; text "Commercial Break² doesn't have this service any more. It may have been removed in an update."; items **Remove from favorites** and **Keep it for now**. (Different from CB² being uninstalled: then the services simply aren't shown, see above.)

### 5.4 Continue watching (from Commercial Break² only)

**What you see:** a row of 164 × 92 tiles, newest first, at most 10: a picture of the show or video filling the tile (or a dark gradient if there's none), the service's banner small in the top-left corner (48 × 27), the title (14 sp bold, up to 2 lines, white with a shadow) over a dark gradient behind the text (clear at the tile's middle to black at 85% at the bottom, 52 high), the time left in 10.5 sp ("42 min left", or "Live" for a live channel), and a 4 dp progress bar along the bottom in #FFD54A (none for live).

**What it does:**
- Select: opens that service in Commercial Break² at that item, where it was left.
- Hold Select: a menu with **Resume**, **Remove from Continue watching** and **Hide this row** (back on in Settings, Home screen). Removed items don't come back unless they are watched again.

**Where the data comes from:** only Commercial Break² can provide it (Android doesn't let a launcher read other apps' Continue watching; see section 10). Commercial Break² needs to share, per item: an id, the service, the title, a picture (a content URI or URL), position and length (or "live"), the time it was last watched, and an intent that resumes it. Proposed as part of the milestone-2 "written agreement" (a read-only content provider in CB², with change notifications). **Until CB² provides it, the row doesn't appear.** This needs work in the Commercial Break² repo too; agree the fields with it first.

### 5.5 Apps

**What you see:** one row titled "Apps", in this order:
1. TV apps **you installed** (not part of the system, not games), A to Z.
2. TV apps that **came with the TV** (system apps: `FLAG_SYSTEM`, including updated system apps), A to Z.
3. **Games** (`ApplicationInfo.CATEGORY_GAME` or the old `FLAG_IS_GAME`, as All apps decides now), A to Z.
4. **Phone apps** (only a phone launcher entry, no TV banner) as 92 × 92 squares with the icon, A to Z.
5. An **All apps** tile (164 × 92, dark, dashed outline, grid icon and "All apps") that opens All apps.

No titles between the groups inside the row. Left out, as today: hidden apps, the launcher itself, the TV's Settings app. **Commercial Break² itself is in this row**, as an ordinary app (the owner looks for it among the apps, 2026-11-30); it's also reached from Settings. CB² services are never in this row (they're in Favorites). An app can be both a favorite and in Apps.

**Moving an app** (the owner asked for it on 2026-12-07: "the apps row has tiles that don't have an option to re-order"): every app tile in this row, banner or phone-app square, has **Move** in its menu, and it works as in Favorites (Left/Right, Select or Back to put it down, yellow outline meanwhile). The All apps tile has no menu: it stays last. Until something is moved, the row keeps the order above. After a move the whole row's order is saved; an app it doesn't list yet (newly installed, or shown again after Hide) goes at the end, before All apps. Settings then has **Apps row order** (5.11) to go back to the order above. An app that is also a favorite moves only in the row it's moved in, and only that tile is outlined.

On the Shield the order above starts: Pandora, Plex, Plex Media Server, Projectivy Launcher, Google Play Movies & TV, Google Play Store, Live Channels, Photos & Videos, GeForce NOW, Google Play Games, Brave, Files, Input Viewer, All apps. On Fire TV, check that Amazon's own apps land in group 2.

### 5.6 Inputs (TV sets only)

**What you see:** on TVs with HDMI inputs (Google TV and Fire TV televisions; **not** the Shield or the onn), a row titled "Inputs" of 92 × 92 squares: the input icon and the input's name ("HDMI 1 · PlayStation" when the TV knows a name, else "HDMI 1").

**What it does:** Select switches the TV to that input. No menu.

**How:** `TvInputManager.getTvInputList()`, keeping `TvInputInfo.TYPE_HDMI` inputs that aren't hidden (`isHidden(context)`), labelled with `loadCustomLabel` or `loadLabel`, ordered by HDMI number. Select: `Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(inputId))`. **Untested: needs a TV set.** This is the existing backlog card "Inputs (HDMI) as tiles"; build it only when there's a TV set to test on. If the list is empty, there's no row.

### 5.7 TV shortcuts

**What you see:** the last row, "TV shortcuts", of 92 × 92 squares with an icon and a label: **Sleep now, Wi-Fi, Bluetooth, Picture, Sound, All TV settings**, plus **Inputs** on TVs with HDMI inputs. A shortcut appears only if its screen exists on that TV (the intent resolves).

| Tile | Opens |
|---|---|
| Sleep now | See below |
| Wi-Fi | `Settings.ACTION_WIFI_SETTINGS` |
| Bluetooth | `Settings.ACTION_BLUETOOTH_SETTINGS` |
| Picture | `Settings.ACTION_DISPLAY_SETTINGS` (on TV sets, the TV's picture settings if they answer it) |
| Sound | `Settings.ACTION_SOUND_SETTINGS` |
| Inputs | The TV's own input picker, if the TV has one that another app can open (check on a TV set; otherwise leave the tile out) |
| All TV settings | `Settings.ACTION_SETTINGS` (on the Shield, the side panel with Sleep now first, as hold Back) |

**Sleep now:** a launcher can't put the TV to sleep by itself without a system permission. Until the accessibility service from the "Home button on Google TV and Fire TV" card exists, Sleep now opens the same panel as hold Back (Sleep now is its first item, so it's Select, Select). Once that service exists, try `AccessibilityService.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)` (Android 9+) on the Shield; if it really puts the TV to sleep, use it for one-press sleep. Report to the owner what Sleep now does before shipping it: the label promises one press.

No menu on these tiles.

### 5.8 The menu (hold Select, or the Menu button)

A **side panel on the right** (like Settings: 380 dp wide, the home screen dimmed behind it), with the tile's banner (64 high, or its 64 × 64 icon) at the top with the name beside it, then the items as 18 sp rows, 44 high (more with a grey second line), 8 apart; the focused item has a white outline. An app's six items fit on the screen with the last one's outline whole. The picture and name stay pinned; if a menu ever has more items than fit, only the items scroll (UX review P5). Back closes it. Items depend on the tile:

| Tile | Items, in order |
|---|---|
| An app, on the home screen | Open · Add to favorites / Remove from favorites · Move (in Favorites and Apps) · App info · Uninstall (not for system apps) · **Hide from home screen** ("It stays in All apps") |
| A Commercial Break² service in Favorites | Open · Remove from favorites · Move |
| An app in All apps | Open · **Show on home screen** (hidden apps only, right after Open) · Add to favorites / Remove from favorites (not for hidden apps) · App info · Uninstall · Hide from home screen (apps that aren't hidden) |
| Continue watching | Resume · Remove from Continue watching |
| Now playing, Inputs, TV shortcuts, All apps tile | No menu |

Short messages after an action (a toast at the bottom, about 3 s):
- Add to favorites: "Pandora added to Favorites, at the end of the row."
- Remove a service from favorites: "Tubi CB² removed. Add it back in Settings." (shorter, UX review P11; Settings, Commercial Break² services, is where it comes back)
- Hide: "Pandora is hidden from the home screen. It's still in All apps."
- Show on home screen: "Pandora is back on the home screen."

### 5.9 Hiding and getting an app back

- **Hide from home screen** takes the app out of Favorites and Apps on the home screen (Favorites remembers its place, so it comes back there; in an Apps row the owner arranged, it comes back at the end).
- **All apps still lists it**, in its normal place, its picture at 35% opacity with a "Hidden" pill (11 sp, white on black, bottom-right corner); its focused name reads "Pandora (hidden from the home screen)".
- Its menu in All apps has **Show on home screen** right after Open.
- Settings keeps "Hidden apps" as a second way back (as today).

### 5.10 All apps

As today (`AllAppsActivity`: a grid, five banners across, sections, phone apps as squares eight across), with two changes:
- The **Apps** section is split like the Apps row: apps you installed, then a small grey sub-title **"Came with the TV"** (13 sp, #9A9AA2) and the system apps. Then Games, then Phone apps.
- **Hidden apps are included** (5.9).

Back returns to the home screen, focus on whatever opened All apps (the top-bar button or the All apps tile).

### 5.11 Settings (the gear)

The side panel, items in this order; they stay put:
1. **Finish setting up** ("2 things left"), only while something on the first start page (7.0) is left to do. Making this the home screen stops counting once it's done, once the user has tried it, or where the TV has no way to choose.
2. **Home screen**: **Continue watching**, **Now playing** and **TV shortcuts** (each On or Off), **Hidden apps and services** (apps to show again, and CB² services to add back to Favorites), and **Put it back to how it started** (asks first; resets favorites, order, hidden apps and the row switches; removes no app).
3. **Commercial Break²** (CB²'s own settings screen on 0.9.1 and newer; dimmed with "Needs Commercial Break² 0.9.1 or newer" on older; "Get Commercial Break²" when it isn't installed).
4. **TV settings**.
5. **Help**: the remote's buttons, and how to go back to the old home screen.
6. The launcher's version, and under it in grey (#9A9AA2, 14 sp) the line "Hold Select for options."

**Hidden apps and services** counts only services the user removed while CB²'s first-time setup is pending (the chosen ones then show at the front of Favorites without being added, 5.3); once it's set up, every chosen service that isn't a favorite counts. When the last item gets the focus the panel scrolls to its end, so the version and the hint show in full.

**The hint toast** (UX review P10): the first time a tile in Favorites, Continue watching or Apps keeps the focus for about 8 s with nothing else going on, a toast says "Hold Select for options." It isn't shown during Move, with a menu or panel open, with the message bar showing, or if a key was pressed meanwhile (then it asks again 8 s later), and it is shown once, ever.

### 5.12 The message bar

One place for everything the launcher needs to tell you: a bar in the space between the top bar and the first row (the space between them), 868 dp wide (margin to margin), 50 dp high, at 68 dp from the top, corners 8. Left: a 22 dp icon; then the message in 15 sp; right: at most two pill buttons (118 × 32 dp, 14 sp), the focused one white with dark text.

- **Normal** (blue-grey #26303F, blue icon): updates.
- **Trouble** (brown #3B2B1D, orange icon): failures, no internet.
- Only one message at a time; the newer one replaces the older.
- The focus never moves to the bar by itself; Up from the first row reaches its buttons; Down from them goes to the first row. The rows start 100 dp down with no message and 135 dp down while one shows, because the bar sits at 68 and is 50 high. So **a message appearing moves the rows down 35 dp, and going moves them back up** (the page is placed again each time, so the focus stays right). While a message shows, the Apps row no longer fits whole, and moving onto it scrolls the page.
- A bar with a progress bar (a download) has no buttons.
- Each message, its buttons and when it goes away are in section 7.

---

## 6. Flows, step by step

1. **First start (CB² installed):** home screen, rows lower; Favorites holds the four services (Tubi first, focused); Apps below; TV shortcuts at the bottom; no Now playing (nothing plays, or no permission); no Continue watching until CB² provides it.
2. **Open and come back:** Select on a tile → the app opens → Back (or the app closes) → home, focus on the same tile, page scrolled to it.
3. **Add a favorite:** in Apps, hold Select → Add to favorites → toast; the tile appears at the end of Favorites; focus stays in Apps on the same app.
4. **Move a favorite:** hold Select → Move → Left/Right → Select (or Back) to put it down.
5. **Remove a service and get it back:** hold Select on Tubi CB² → Remove from favorites → toast → gear → Commercial Break² services → Tubi CB² → it's back at the end of Favorites.
6. **Hide and unhide:** hold Select on Pandora → Hide from home screen → toast → All apps (top-bar button or the tile at the end of Apps) → Pandora is dimmed with "Hidden" → hold Select → Show on home screen → Back → Pandora is back in Favorites (same place) and Apps.
7. **Resume a show:** Down to Continue watching → Select on "The Long Road Home" → Tubi CB² opens at 42 minutes left.
8. **Control music:** Pandora playing → Home → the Now playing card is at the top → Pause → (Play) → Next → Select on the card opens Pandora.
9. **Switch input (TV set):** Down to Inputs → Select on "HDMI 1 · PlayStation" → the TV shows HDMI 1.
10. **Sleep:** hold Back → Select (Sleep now) → the TV sleeps → any key → home, focus on the first favorite. Or TV shortcuts → Sleep now (5.7).
11. **Commercial Break² adds a service:** CB² updates with a new TV service → the launcher notices (package update broadcast, as it already listens) → the service appears at the end of Favorites.
12. **App installed or removed while the home screen shows:** Apps updates in place (new app in its group, A to Z; at the end if the owner arranged the row); the focus doesn't jump.
13. **New TV: install Commercial Break², choose services, back home** (7.1), **a failed download** (7.2), **an update** (7.3), **a too-old Commercial Break²** (7.4), **no internet** (7.5), **switching on Now playing** (7.6), **a dropped service** (5.3), **no favorites** (7.7): see section 7.

---

## 7. Other situations

Designed 2026-11-30 at the owner's request ("draw all the things"); pictures `outputs/design/mockups/w01…w17`, playable in the prototype with the S key. The owner asked for them but hasn't commented on each yet; show them the built versions. They cover the approved milestone-2 cards "Install Commercial Break² from the home screen", "First-time service choice, then straight back home", "Commercial Break² updates on the home screen" and "Every failure says what happened and what to do". **Where those cards say "the Commercial Break² row", read Favorites.**

### 7.0 The first start page

Once, on a fresh install only (never after an update): **Make this your home screen**, **Get Commercial Break²**, **Show what's playing** (each says Done once it is), and **Start watching**. Nothing on it is required; Back is Start watching. Settings' "Finish setting up" opens it again while something is left.

### 7.1 A new TV: installing Commercial Break²

1. **First start without CB²** (w01): Favorites holds only the Get Commercial Break² tile, focused, with a one-sentence caption after the row title, in grey (#9A9AA2, 13 sp, one line): "Commercial Break² gives you ad-free YouTube, Tubi, Pluto TV, Paramount+ and Prime Video here." No other promotion, ever. The rows don't move; the caption goes with the tile. No Continue watching. Apps and TV shortcuts as usual.
2. **Select it, the first time** (w02), if the TV doesn't yet let the launcher install apps (`PackageManager.canRequestPackageInstalls()` is false): a side panel, title "Install Commercial Break²", text: "This TV only installs apps from the Play Store unless you allow others. Next: in the list that opens, switch on **Commercial Break Launcher**, then press Back. The download starts by itself." Items: **Open the setting** (`Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` for our package; on Fire TV the switch is under Developer options, so there the text names that place) and **Not now**. When the user comes back and it's allowed, the download starts by itself; if it still isn't allowed, nothing happens (the tile stays).
3. **Downloading** (w03): the tile's small line becomes "Downloading… 60%" with a 4 dp yellow progress bar along its bottom. The user can move around and use other apps meanwhile; Select on the tile does nothing while it downloads.
4. **Android's question** (w04): the system's own "Do you want to install this app?" (we don't draw it). Cancel → toast "Install cancelled. Select Get Commercial Break² to try again." and the tile is back to normal.
5. **Commercial Break²'s own setup** (w05): CB² opens on its welcome and "Which services do you use?" screens; its third step ("Add them to your home screen?") is skipped (the CB² side of the card).
6. **Back home** (w06): the services ticked are at the front of Favorites in CB²'s order, the first one focused; toast "Done. Your Commercial Break² services are in Favorites." Services not ticked aren't added (and aren't marked seen, so ticking them later in CB² adds them). Continue watching appears once there's something in it.

### 7.2 The download fails

(w07) The tile goes back to normal and the message bar (trouble) says what happened, with one button:

| What went wrong | Message | Button |
|---|---|---|
| No network or GitHub unreachable | "Couldn't reach GitHub to download Commercial Break². Check the TV's internet connection." | Try again |
| Download broken or not really CB² | "The download didn't check out, so it wasn't installed." | Try again |
| The TV refused the install | "The TV didn't allow the install." | Open settings |
| Installed from a different copy (signature clash) | "Your Commercial Break² was installed from a different copy; uninstall it first." | Uninstall |
| Android older than 8 | "Commercial Break² needs Android 8 or newer." | (none; the bar has a Close button) |

The bar goes away when the button's action succeeds, or with Close / after the next successful install.

### 7.3 A Commercial Break² update is out

1. (w08) Message bar (normal), download icon: "Commercial Break² 0.9.2 is available." Buttons **Update** and **Later**. Checked against GitHub at most once a day. Later: toast "OK. It'll ask again tomorrow." and the bar goes for a day.
2. (w09) Update: the bar shows "Downloading Commercial Break² 0.9.2…" with a progress bar (260 × 4 dp) and no buttons.
3. Android asks once ("Do you want to install an update to this existing app?"). Update → toast "Commercial Break² is up to date." and the bar goes. Cancel → toast "Update cancelled. It'll ask again tomorrow."
4. Failures use the same messages as 7.2.
5. If CB² updates itself first, the bar goes away (the launcher sees the new version).

### 7.3b The launcher updates itself

Milestone 3. The same bar, the same two buttons, the launcher's own releases (`sirkuttin/commercial-break-launcher` on GitHub; a pre-release is never offered).

1. Message bar (normal), download icon: "Commercial Break Launcher 0.9.1 is available." Buttons **Update** and **Later**. Checked against GitHub at most once a day, whether or not CB² is installed (Android 8+). Later: toast "OK. It'll ask again tomorrow." and the bar goes for a day.
2. Update: the bar shows "Downloading Commercial Break Launcher 0.9.1…" with the progress bar and no buttons, then "Installing…". The first time, the TV's "install unknown apps" panel of 7.1 step 2 comes first (title "Update Commercial Break Launcher"), and the download starts when the user comes back.
3. Android asks once ("Do you want to update this app?"). Update: Android ends the running launcher and the new version starts (the bar is gone: it is the version on offer; a toast "Commercial Break Launcher is up to date." if the old one hears the answer). Cancel: toast "Update cancelled. It'll ask again tomorrow."
4. Failures use the messages of 7.2 with "Commercial Break Launcher" in place of Commercial Break², and Try again. One more: a launcher not signed with the release key (a developer's build) says "This copy of Commercial Break Launcher didn't come from a release, so it can't update itself." (Close only), before anything is downloaded.
5. Both updates on offer: one message at a time; the one that came first stays, the other shows once it is dealt with. The launcher's offer never replaces a failure or No internet.

### 7.4 Commercial Break² too old

(w10) The installed CB² is older than the written agreement needs: the services still work (today's guess), Continue watching is missing, and the message bar (normal), info icon, says "This Commercial Break² (0.8.4) is too old for Continue watching." with **Update** (the same flow as 7.3).

### 7.5 No internet

(w11) The network symbol in the top bar turns red (#FF8A7A) and crossed out; the message bar (trouble), crossed-out symbol: "No internet. Streaming services won't load until the TV is back online." Button **Network settings** (`Settings.ACTION_WIFI_SETTINGS`, or the TV's network settings). The bar goes by itself when the network returns. Everything else works (Continue watching shows what CB² last shared; Now playing may continue).

### 7.6 Switching on Now playing

1. (w15) While the launcher has no notification access, **Show what's playing** is the first item in the gear's Settings ("Lets the home screen show music and videos playing in the background").
2. (w16) Select: a side panel, title "Show what's playing", text: "To show the music or video playing in the background, the TV needs to let the launcher see which app is playing. Next: in the list that opens, switch on **Commercial Break Launcher**, then press Back." Items **Open the setting** (`Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`) and **Not now**. Coming back with access granted: toast "Now playing is on. It shows whenever something plays."; the item leaves Settings.
3. (w17) On a TV where that settings screen doesn't exist (the intent doesn't resolve): the same panel says "This TV hides the switch that allows it. It can be turned on once from a computer, with this command:" and shows `adb shell cmd notification allow_listener com.commercialbreakbreak.launcher/.NowPlayingListener` in a dark box; one item, **OK**.

### 7.7 No favorites

(w14) All favorites removed (and CB² services removed too): no Favorites row. Home, Back and waking up go to the first tile of the first row under Now playing (Continue watching if it has something, else Apps).

---

## 8. Looks

- **For a screen reader,** every tile and top-bar button has a spoken name (banner tiles are only a picture): the tile's name, plus its state where it matters (hidden, not in Commercial Break² any more, downloading). What's drawn inside a tile isn't read a second time.

- Background as today (#141416), no wallpaper yet (separate proposed card).
- Row titles 18 sp bold white; the "Came with the TV" sub-title in All apps 13 sp #9A9AA2.
- Focus ring on tiles: white 3 outside, #141416 2 inside (see section 3); no glow, no colour.
- Panels (menu, Settings): #202024, items #2A2A30 44 high with corners 10, focused item white outline 3, dimmed home screen behind at 62% black.
- Yellow (#FFD54A) only for progress bars; yellow (#FFD400) outline only while moving a favorite.
- No ads, no promoted content, ever.

---

## 9. What changes in today's code

- `HomeActivity`: remove the Commercial Break² row; add the auto-add rule to Favorites; new rows (Now playing, Continue watching, Inputs, TV shortcuts) behind their own cards; Apps row order (section 5.5) and its All apps tile; rows start 100 dp down (135 with a message in the bar); vertical page scrolling rule (section 4); Home/Back/after-sleep focus to the first favorite; Back to the top.
- `AppMenu`: side panel instead of the centred dialog; "Hide" becomes "Hide from home screen"; All apps menu gains "Show on home screen".
- `AllAppsActivity`: "Came with the TV" split; hidden apps shown dimmed.
- `SettingsActivity`: "Commercial Break² services" and "Show what's playing" items.
- `Apps`: a "seen services" set; the auto-add; groups for the Apps row; `FLAG_SYSTEM` check.
- Manifest: `NowPlayingListener` (notification listener service) for Now playing.
- `TopBar`: the network symbol's red crossed-out state (7.5).
- A message bar view (5.12) under the top bar, used by updates, failures and no internet.

---

## 10. What Android allows (so nobody promises more)

- **Continue watching from other apps (Netflix, Plex …): not possible.** Android's Watch Next list is for the system launcher; reading it needs system-level permissions a normal app can't get ([TvProvider manifest](https://android.googlesource.com/platform/packages/providers/TvProvider/+/93b0278/AndroidManifest.xml), [Watch Next docs](https://developer.android.com/training/tv/discovery/watch-next-add-programs)). Only Commercial Break²'s own history is ours.
- **Now playing** needs notification access, a switch some TVs hide ([Projectivy users, 2025](https://redlib.ssps.io/r/Projectivy_Launcher/comments/1knerxm/exact_adb_commant_to_grant_notification_access)).
- **One-press Sleep** needs a system permission or the accessibility service (5.7).
- **Inputs** only exist on TV sets; untested until we have one.

---

## 11. Suggested backlog cards, in order

1. **Home screen layout D** (milestone 1): CB² row out, services auto-added to Favorites, Apps row order with the All apps tile, rows lower, page scrolling, focus rules, side-panel menu, hide/unhide via All apps, "Came with the TV" in All apps, Settings "Commercial Break² services". *Medium.*
2. **TV shortcuts** (milestone 1): the row, with Sleep now as the panel for now. *Small.*
3. **Now playing** (milestone 1 or later): the card, the permission item in Settings. *Small to medium.*
4. **Continue watching from Commercial Break²** (milestone 2, after "A written agreement between the two apps"): the row and its menu; the CB² side in its own repo. *Medium.*
5. **Inputs** (later; needs a TV set): the row and the Inputs shortcut. *Medium.*
6. The situations in section 7 go with the cards they belong to: 7.1 to 7.4 with the milestone-2 Commercial Break² cards (already approved), 7.5 and the message bar with card 1, 7.6 with Now playing, 7.7 with card 1.

---

## 12. Checks before calling a card done

On the Shield, at 1080p and 720p, with screenshots for the owner:

1. First screen: top bar, space, the first rows; nothing clipped; the focused tile never touches a title.
2. Down through every row to the last TV shortcut: the page moves as in section 4; the focused tile and its name always fully visible; Up all the way back works.
3. Home from anywhere and after sleep: top of the page, first favorite. Back from the bottom: the same.
4. Fresh install with CB²: the four services in Favorites, in CB²'s order. Existing setup (YouTube CB² and Pandora as favorites): the others added at the front. A service removed stays removed after a restart, a reboot and a CB² update; Settings brings it back.
5. Apps row order matches 5.5; a newly installed app appears in its group; an uninstalled one leaves without the focus jumping.
6. Hide from the home screen, find it dimmed in All apps, Show on home screen: back in its old Favorites place.
7. Now playing: Pandora playing → card appears; Pause, Play, Next work; stop → card goes; without notification access → no row, and the Settings item works (or explains the adb command on this TV).
8. TV shortcuts: each tile opens its screen; tiles whose screen doesn't exist aren't shown; Sleep now does what the owner was told.
9. Menus: right items per tile kind (5.8); Back closes; the toasts read as written.
10. 40+ apps (or temporary fake ones): scrolling stays smooth.
