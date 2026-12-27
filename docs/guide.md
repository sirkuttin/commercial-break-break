# Using Commercial Break²

The full guide, with screenshots. For what the app is, the list of services and how to install it, see the [README](../README.md).

**Contents**

- [On a TV](#on-a-tv)
  - [First run: choosing your services](#first-run-choosing-your-services)
  - [The picker](#the-picker)
  - [With the remote](#with-the-remote)
  - [With a game controller](#with-a-game-controller)
  - [Controller settings](#controller-settings)
  - [What changes in each service](#what-changes-in-each-service)
  - [Pluto TV's HD player](#pluto-tvs-hd-player)
  - [Paramount+ in the app's player](#paramount-in-the-apps-player)
- [On a phone or tablet](#on-a-phone-or-tablet)
  - [The settings hub](#the-settings-hub)
  - [Choosing your services](#choosing-your-services)
  - [Using a service](#using-a-service)
  - [Paramount+ on a phone](#paramount-on-a-phone)
  - [Background play](#background-play)
  - [Music and social](#music-and-social)
- [Settings](#settings)
  - [All settings](#all-settings)
- [Updates](#updates)
- [Reporting a problem](#reporting-a-problem)

## On a TV

On a TV, Commercial Break² runs each streaming service's own smart-TV interface (the web app it ships to LG, Samsung and Fire TV) full-screen, so the remote works as in the official apps. It has one tile on the home screen, which opens a picker; each service can also have a tile of its own.

### First run: choosing your services

A fresh install starts with three short steps. **Back** goes a step back, and from the welcome leaves the app (it asks again next time).

| | |
|---|---|
| ![Welcome: "Your streaming services, without the ads." with a Get started button](screenshots/tv-welcome.png) | ![Step 2: "Which services do you use?" with Tubi, YouTube and Pluto TV ticked and Paramount+ not](screenshots/tv-choose-services.png) |
| **1. Welcome.** Press **Get started**. | **2. Which services do you use?** Each service's tile, with its name on top and a tick at the right; **OK** ticks or unticks it. **Select all** ticks every one; at least one has to stay ticked. |
| ![Step 3: "Add them to your home screen?" showing the three chosen tiles](screenshots/tv-add-tiles.png) | |
| **3. Add them to your home screen?** **Add N tiles and finish** asks the launcher for a tile per service (Projectivy adds them straight away; a launcher that doesn't take shortcuts says so), or **Skip, just finish**. | |

The picker then shows only those services. Change the choice any time with **Choose services** below the picker (or **Y** on a controller). Updating from an earlier version keeps every service and doesn't ask.

X, Bluesky and the music services have no TV interface, so a TV doesn't offer them (the checklist says they are on phones).

### The picker

![The picker: Tubi, YouTube, Pluto TV and Paramount+ tiles, with Choose services, Check for updates and Controller below](screenshots/picker.png)

- A short press of **OK** opens a service. **Each service keeps its own window**, so you can switch from YouTube to Pluto and back without losing your place.
- Hold **OK** (or **A** on a controller) on a service for a small menu beside it: its **Settings**, **Add tile to home screen** (its own tile), or **Cancel**.
- **Choose services** changes which services the picker shows; **Check for updates** looks for a new version now (see [Updates](#updates)); **Controller** opens the [controller settings](#controller-settings); **Report a problem** sends the developer what went wrong (see [Reporting a problem](#reporting-a-problem)).
- **Down** from a service goes to the button nearest below it, and **Up** from a button goes back to the service you came from. When an update is waiting, its bar sits above the services (**Up** from a service).
- The line under the tiles shows what the buttons do: with the remote "**OK** open · Hold **OK** for Settings and home-screen tile", with a controller "**A** Open · Hold **A** Settings and home-screen tile · **Y** Choose services", drawn as your controller's buttons. It follows your last input: press a remote key and it shows the remote's again.

![Holding OK on YouTube opens a menu: Settings, Add tile to home screen, Cancel](screenshots/tv-hold-ok.png)

### With the remote

- D-pad, select, Back and media keys behave as in the official apps.
- Media keys go to the service just as you press them, so each service answers them as it does itself (play/pause, rewind and fast-forward, next and previous where it has them; a key it has no use for does nothing). The app adds nothing to them. **Volume** is always the TV's, never the service's.
- Hold **Back** to return to the picker.
- Hold **Menu** (on remotes that have one) for the service's Settings screen.
- In a YouTube video with chapters, hold **OK** to open the chapter list (on the video or its controls; a short press works as usual).

### With a game controller

The services only show the remote's controls, so the app teaches the controller's (e.g. the Shield controller). The old button bar along the bottom of the screen is gone: there's a one-time card, a small prompt in the corner now and then, and a guide whenever you ask for it.

| Button | Action |
|---|---|
| D-pad / left stick | Move |
| A | Select |
| B | Back (hold: back to the picker) |
| X, Start (tap) | Play / pause |
| Y | Menu (YouTube: search, or the chapter list during a video with chapters; in the picker: choose services; in the app's own player, [Pluto TV's](#pluto-tvs-hd-player) and [Paramount+'s](#paramount-in-the-apps-player): subtitles & audio) |
| L1 / R1 | Rewind / fast-forward |
| Hold Start, or Select | The controller guide for this screen (in a service, A there presses its **CB² settings** button) |
| R3 (press the right stick) | YouTube: jump to the video's SponsorBlock highlight |

**Once**, the first time a controller is used in the picker or while browsing (never over a video), a card lists the main buttons. **A** or **B** closes it.

![The one-time "Using a controller" card listing A, B, X, Y, the D-pad and L1/R1](screenshots/tv-controller-card.png)

**Any time**, hold **Start** (half a second; a tap still plays or pauses) or press **Select** (View, Create/Share or − on other controllers) for the guide: a panel on the right listing every button and what it does on the current screen ("YouTube · video paused"), with the ones that do nothing there dimmed (R3 when the video has no highlight). It ends with buttons: in a service **CB² settings** (the service's [Settings](#settings) screen), then everywhere **Controller settings** (the [controller settings](#controller-settings)) and **Report a problem** (see [Reporting a problem](#reporting-a-problem)). **Up** and **Down** choose between them (the chosen one is blue, ringed in white), **A** opens it. Any other button closes the guide.

| Xbox, Shield and other controllers | PlayStation controllers |
|---|---|
| ![The controller guide over a paused YouTube video, with Xbox-style X, L1 R1, Y, B, A and R3, ending with the CB² settings and Controller settings buttons](screenshots/tv-guide-xbox.png) | ![The same guide drawn for a PlayStation controller: square, triangle, circle and cross](screenshots/tv-guide-playstation.png) |

**Now and then**, a small prompt in the top-right corner names one or two buttons the remote doesn't teach, never A or B: in a player **X** Pause (or Play) and **L1 R1** Seek, or **Y** Chapters during a YouTube video with chapters; over live TV and while browsing **Y** Menu (YouTube: Search). In the app's own player (Pluto TV's HD player, Paramount+'s), a pause shows **X** Play and **L1 R1** Seek. Where a service has its logo in that corner, the prompt moves aside: beside the YouTube logo while browsing YouTube, under the Tubi logo in Tubi.

![A paused YouTube video with the corner prompt "Y Chapters | L1 R1 Seek" at the top right](screenshots/tv-corner-prompt.png)

The prompt stays out of the way:

- It shows for 3 seconds on entering a service (also coming back to one still open, from the picker, its home-screen tile or a settings screen), on every pause, when browsing and a player take turns for over a second, and on the first controller input in a player after 30 seconds without. Entering, it waits for the service's screen to be drawn, not its splash or intro.
- It never shows in a video's first 6 seconds, at most once a minute per kind of screen in each service (a pause always shows it), not while the card or the guide is up, and only while a controller was the last input (the remote hides it at once). The app remembers that across restarts while the controller stays connected, so a service opened from the home screen with the controller shows the prompt on entering; if the app couldn't tell yet (the controller was asleep), the prompt shows at your first controller press in the service instead.
- It keeps showing under these rules for as long as you use the app. To stop it, turn off **Button hints** in the [controller settings](#controller-settings).

**Drawn as your controller.** Buttons are drawn as on the controller in use, told by its USB/Bluetooth ids (or name):

- Xbox, the Shield controller and anything unknown: Xbox-style coloured A B X Y.
- PlayStation: ✕ ○ □ △ in their colours, with Options and Create (Share on a DualShock 4).
- Nintendo: the letters as printed, with + and −. Android names face buttons by position, so on a Switch controller the button it calls A is the one printed **B** (and X and Y are swapped likewise). The app shows the letter printed on the button to press.

If your controller's buttons are drawn wrong (some controllers give no useful ids), choose its style in the [controller settings](#controller-settings).

**Every hint follows your last input.** The app's own lines that name keys show the remote's keys after a remote key and the controller's buttons after a controller press: the picker's line, "Press **OK** (or **A**) to tick or untick" when choosing services, the settings pages' "**OK** turns a row on or off", and the app's own player's keys line and its Subtitles & audio panel.

### Controller settings

![Controller settings: Button hints (on), Controller card (Show again) and Button style (Automatic)](screenshots/tv-controller-settings.png)

One screen for the controller guidance in every service, titled "Controller settings" with the CB² badge. Open it with **Controller** at the bottom of the picker, or with **Controller settings** at the bottom of the controller guide. **Up** and **Down** move, **OK** changes, **Back** leaves.

- **Button hints** (on): the small reminder of useful buttons in the top-right corner. Off, the corner prompt never shows, in any service.
- **Controller card:** **OK** (*Show again*) brings back the one-time card: it shows the next time you use the controller in the picker or while browsing. The row then says so, with a tick.
- **Button style:** **Automatic** (follows the controller in use), **Xbox / Shield**, **PlayStation** or **Nintendo**, on a page of its own, the chosen one ticked. Each choice shows its buttons as it draws them (A B X Y, the shoulders and Start; Automatic as the controller you last used), so you can pick the one that looks like yours if your controller is taken for another kind. The change shows at once, everywhere.
- The guide (hold **Start** or press **Select**) always works; it isn't a setting.
- **Use recommended settings** appears once anything differs from the defaults (hints on, Automatic).

### What changes in each service

**YouTube** runs its real TV interface (not a re-skin).

- Ad data, the home page's "Sponsored" banner and tiles, and the "View products" shopping pop-up over videos (it leads to QR codes for buying the products tagged in the video) are removed. The shopping bag button in the player's controls stays, for when you want it.
- **Back on Home** (in the left menu) goes back to the app's picker, as holding Back does, instead of YouTube's account screen. Switch profiles from your picture at the top of the menu.
- **Not signed in:** YouTube's account screen ("Get started", "Welcome back") chooses "Watch as guest" for you (Settings: "Skip the account screen when not signed in", on). A list of signed-in profiles is always left to you. Moving up onto **Sign in** in the menu only highlights it; press **OK** to open the sign-in code.
- Sponsor segments, self-promotion and subscribe reminders are skipped with [SponsorBlock](https://sponsor.ajay.app). Intros, end cards, previews and filler can be skipped too, and a video can jump to its best part as it starts: choose in [Settings](#settings) ("Choose what to skip"). **R3** on a controller jumps to a video's highlight any time.
- **Chapters in one press:** during a video with chapters, hold **OK** on the remote (or press **Y** on a controller) to open YouTube's chapter list on the current chapter. It used to take 11 presses through the description.
- **Never above your screen:** it offers the qualities the box's hardware decoders handle (up to 2160p60 on the Shield), but never more than the box's output resolution and refresh rate. A box sending 1080p to the TV gets up to 1080p60, a 4K one up to 2160p60. HDR formats turned off in the TV box's settings aren't offered.
- No "Are you still watching?" stop.

| | |
|---|---|
| ![Choose what to skip: Sponsors, Self-promotion, Subscribe reminders and Intros on; End cards, Previews, Filler and Jump to the best part off](screenshots/tv-settings-skips.png) | ![YouTube's chapter list, opened by holding OK during a video](screenshots/tv-chapters.png) |
| Choose what SponsorBlock skips. | Hold **OK** (or **Y**) for the chapter list. |

**Tubi** runs its TV interface. Ad breaks are skipped (its ad server is blocked), a paused title shows no ad, and the welcome screen goes straight to "Watch as Guest" (sign in any time from Tubi's menu via tubi.tv/activate). Intros and recaps are skipped with Tubi's own button, and "Are you still watching?" is answered for you. One **Back** leaves the player; from a live channel it lands on the guide row you opened it from, even when the channel is listed under several categories.

![Tubi's TV interface in Commercial Break²](screenshots/tubi.png)

**Pluto TV** runs its TV interface. Its "Stream now. Pay never." sign-up screen at launch is answered with "Not Now", so Pluto opens on its live guide (sign in any time from its menu). In the guide, **Left** and **Right** pass over the heart on each channel's logo, so OK can't add a channel to your favourites by accident; to reach the heart on purpose, hold **Left** on a channel's programmes (Settings: "Skip the favourite heart", on). Ad breaks are removed from movies and episodes. Ads on live channels are part of the broadcast and stay. On a TV box with hardware copy protection (the Shield, for one), movies and episodes play in **up to 1080p in the app's own player** ([below](#pluto-tvs-hd-player)); elsewhere, and for live channels, Pluto's own player plays them at up to 576p (see the README's Limitations).

**Paramount+** runs its TV interface (sign in with a code at paramountplus.com; its SIGN IN screen says "paramountplus.com/lg", because the app runs Paramount+'s LG TV build: use the address it shows). Back on its signed-out welcome screen goes back to the app's picker, and so does Back with its menu open on the left (signed in, Back from the rows first goes up the screen and opens the menu; one more Back leaves). On ad-supported plans, ad breaks are removed from movies and episodes; ads on live channels stay. Intros and recaps are skipped, and "Are you still watching?" is answered for you. On a TV box with hardware copy protection, movies and episodes play **in the app's own player** ([below](#paramount-in-the-apps-player)): no ad breaks at all, picture-in-picture, and HDR on a TV that shows it; Paramount+'s own player plays live TV, trailers, and anything the app's player can't play as well.

**Prime Video** has no TV interface the app can open (Amazon only gives its TV app to devices it has registered), so the tile shows Amazon's **desktop website** (primevideo.com), moved around with the remote: the arrows move a white focus ring to the nearest link, button or field, **OK** selects, **Back** closes a menu or the player, or goes back a page (once you are signed in, never back to Amazon's sign-in and code pages: from the first page after signing in it returns to the picker), and **holding Back** returns to the picker. To sign in, open the round account button at the top right (Up to the top row, then Right), then **Sign In**: Amazon's sign-in page, its one-time and 2-step codes and any captcha all stay in the app. **OK** on a field opens the on-screen keyboard (the Google TV or Google Home app on your phone can type into it too). The sign-in is kept. There is no code sign-in: Amazon's primevideo.com/mytv codes are for devices that show a code of their own, which the website doesn't.

- **Ads:** the **Remove ads** setting (on) takes the ad breaks and the pause ads out before the player sees them: titles start without the ads before them, play straight through where a break was, and show no ad when paused. Resume points and Continue watching stay right.
- **Quality:** up to **1080p** (Amazon gives HD to the website on Windows, so the app says it is Chrome on Windows; it played 1080p without dropped frames on the onn 4K Pro). No 4K, HDR or 5.1.
- **Remote:** a title page starts with the focus on **Play** or **Resume** (while the page is still loading that button shows a spinner and does nothing; give it a few seconds). In the player, **OK** and **play/pause** pause and resume, **Left** and **Right** go back and forward 10 seconds (press several times to go further: three presses are 30 seconds, made as one jump once you stop, with the target time shown; hold to go faster), and **Back** closes the player and returns to where you pressed Play: the title page, or the home page or search results with the focus on the card or button you started it from (while you are still choosing a jump, Back cancels it). The menu bar at the top is reached with **Up** from the top row of a page, or from the home page's banner. In search, **Down** from the search field goes to the first result; the results page starts on the search button (OK to change the search), and **Down** goes to the results.
- **Nothing is bought by accident:** OK on a button that costs money (Buy, Rent, Subscribe, free trials, Upgrade or "Go ad free", anything showing a price, such as the one-click **Buy** in the home page's rotating banner) only shows **Press OK again to buy**; a second OK on the same button within 3 seconds goes through. Holding OK never confirms.

### Pluto TV's HD player

Pluto TV's web app only gets 576p, so on a TV box whose copy protection is hardware-backed (Widevine L1, such as the Shield) the app plays Pluto's **movies and episodes** in a player of its own, in up to **1080p**. You browse and choose in Pluto as always; when you press Play (or Resume, or Start over), the title opens in the HD player, without ad breaks. **Back** closes it and you're on the title's page again. After a long session Pluto itself sometimes gives up waiting and shows "Something went wrong"; the app then reloads Pluto, which opens on its start screen. Live channels stay in Pluto's player.

![The HD player's overlay: the show, "S1 E1 · The New Housekeeper", an HD 1080p badge, the progress bar with times, and the keys](screenshots/tv-pluto-player.png)

(Screenshots of protected video come out black; on the TV the picture is there.)

| Remote | Controller | Action |
|---|---|---|
| OK, Play/Pause | X, Start (tap), A | Play / pause (shows the overlay) |
| Left / right | L1 / R1, D-pad | 10 seconds back / forward. **Hold** to scan: the position runs on, faster the longer you hold, and the video jumps there when you let go |
| Rewind / fast-forward keys | | The same as left / right |
| Down, Menu | Y | Subtitles & audio |
| Up | | Shows the overlay |
| Back | B | Closes the player, back to Pluto |
| Home (or a PiP key) | | Picture-in-picture (below) |

The overlay shows the title (for an episode the show, season, episode and name), the quality on screen at the moment (**HD 1080p**, **HD 720p**, or the height, such as **576p**), a progress bar with the time played and left, and the keys (the remote's, or with a controller its buttons: **X** Pause, **L1 R1** Back / forward, **Y** Subtitles & audio, **B** Close). It goes after 4 seconds while playing and stays while paused. With a controller, a pause shows the corner prompt (**X** Play, **L1 R1** Seek), and holding **Start** or pressing **Select** opens the controller guide of the player.

**Subtitles & audio:** Pluto's subtitles (most titles have English) and, where a title has more than one, its audio languages. Your choice is kept for the next titles.

![The Subtitles & audio panel on the right: Subtitles Off or English, Audio: English](screenshots/tv-pluto-subtitles.png)

**Where it starts:** where you left it. The app remembers your place in each title on the TV; if Pluto's own place has moved since (you watched on another device or in Pluto's own player), that one wins. A small move doesn't count, nor one that stays short of where you got in the HD player. **Start over** on the title's page starts from the beginning.

**Next episode:** at the end of an episode, a card offers the next one (Pluto's own "up next") and starts it after 10 seconds; **Back to Pluto** (or Back) closes the player instead.

![The Up next card: "S1 E2 · Manhunt", Starts in 7, Play now and Back to Pluto](screenshots/tv-pluto-up-next.png)

**Picture-in-picture:** press **Home** while a title plays and it shrinks into a corner of the screen and plays on while you do something else. **Open Pluto TV CB² again** (its tile, or from the picker) and the player comes back full screen. On remotes with a picture-in-picture (window) key, that key opens the small window's own menu: **Full screen**, **×** (close) and pause. With **Picture-in-picture when you press Home** turned off in Pluto TV's [Settings](#settings), on a TV box without picture-in-picture, or with the title paused, Home closes the player instead; the title starts where you left it next time.

**If it doesn't work:** the HD player first asks Pluto for 1080p, then for 720p; if neither plays, Pluto's own player plays the title as before (a note says so), from where the HD player was. It never plays worse than Pluto's own player: if the best it could play on your box is no better than Pluto's 576p, Pluto's player takes over at once, from the same place ("HD isn't available on this TV"). To turn the HD player off, use **Play in HD (our own player)** in Pluto TV's [Settings](#settings). Pluto could stop it working at any time.

**Continue Watching:** the HD player tells Pluto where you are, as Pluto's own player does (about once a minute, and at once when you pause, stop or press Back), so Pluto's **Continue Watching** on this TV and on your other devices picks up from there. It goes to the account Pluto's page uses on this TV (your sign-in, or the guest account Pluto gives the TV), only for titles you played, and only the place you reached.

**If it keeps failing:** when the HD player hands 3 titles in a row back to Pluto's own player on this TV, the next titles go straight to Pluto's player for a day, and a small note says so once. A title that plays in HD, an app update, or turning **Play in HD** off and on in Pluto's settings tries the HD player again at once.

Not (yet) in the HD player: live channels, and phones and tablets.

### Paramount+ in the app's player

Paramount+'s TV web app plays at up to 1080p, without HDR, with its ad breaks stitched into the video (the app cuts them out). On a TV box whose copy protection is hardware-backed (Widevine L1: the Shield, the onn 4K Pro), the app plays Paramount+'s **movies and episodes** in its own player instead (the same player as Pluto TV's HD player). It plays the stream Paramount+ gives its Android TV app: **no ad breaks at all**, picture-in-picture, and the best version your TV and box can show, up to 4K with HDR10 or Dolby Vision where the TV reports them (see the limits below). You browse and choose in Paramount+ as always and sign in there as before: nothing to link. When you press **Watch Now**, **Resume**, the start-over arrow or an episode, the title opens in the app's player; **Back** closes it and you're on the title's page again (or the row you chose it from). Live TV and trailers stay in Paramount+'s own player.

![The player's overlay: MobLand, "S1 E1 · Stick or Twist", an HD 1080p badge, the progress bar with times, and the keys](screenshots/tv-paramount-player.png)

The keys, the overlay, **Subtitles & audio** (Paramount+'s subtitles, usually English, and its audio tracks, with audio description where a title has it), **next episode** (Paramount+'s own "up next", with a 10-second card and **Back to Paramount+**) and **picture-in-picture** (Home while it plays; open **Paramount+ CB²** again to bring it back full screen) are as in [Pluto TV's HD player](#pluto-tvs-hd-player). With a controller, the keys line and the Subtitles & audio panel show its buttons after any controller press, and the remote's keys after a remote key.

**Where it starts:** where you left it in the app; if Paramount+'s own "continue watching" place has moved since (you watched on another device, or in Paramount+'s own player), that one wins. A small move doesn't count, nor one short of where you got in the app's player. The start-over arrow starts from the beginning.

**Quality:** the badge says what is on screen (**HD 1080p** on both test boxes, whose TVs are 1080p). On an SDR TV the player plays SDR versions only, as an SDR TV can't show HDR. On a TV that reports HDR10 or Dolby Vision (in its current mode, and not turned off in the box's display settings), the player also offers those versions; on a 4K TV, up to 2160p. If the bigger versions don't play (Paramount+ didn't hand the 4K key to the test account, an Essential plan), it tries again up to 1080p, then in SDR, before giving up.

**If it doesn't work:** Paramount+'s own player plays the title as before (a note says so), from where the app's player was, with its ad breaks cut out. It never plays worse than Paramount+'s own player: if your box can only play the title below 1080p, Paramount+'s player takes over at once from the same place ("This TV box can't play it better here"). That is also what happens when the TV's link to the box has no HDMI copy protection (HDCP) at that moment, as with a TV in standby or on another input: Paramount+ only allows its HD versions out over a protected link. To use Paramount+'s own player for everything, turn off **Play movies and shows in the app's player** in Paramount+'s [Settings](#settings); with **Remove ads** off, movies and episodes play there too, with their ads, as you chose. Paramount+ could stop it working at any time.

**Keep Watching:** the player tells Paramount+ where you are every 10 seconds, and at once when you pause, stop or press Back, as Paramount+'s own player does, so **Keep Watching** on every device picks up from there (for the main profile; another profile is untested). Only for titles you played, and only the place you reached.

**If it keeps failing:** when the player hands 3 titles in a row back to Paramount+'s own player on this TV (for example with the TV off, so no HDCP), the next titles go straight to Paramount+'s player for a day, with a small note once. A title that plays in the app's player, an app update, or turning **Play movies and shows in the app's player** off and on tries again at once.

Not in the app's player: live TV and trailers. 4K and HDR haven't been seen on screen: both test boxes are on 1080p SDR TVs.

## On a phone or tablet

The same app notices it isn't on a TV and shows each service's website instead, driven by touch (the TV interfaces only respond to a remote). There is no picker: each service has its own launcher icon (Tubi CB², YouTube CB², Pluto TV CB², Paramount+ CB², X CB², Bluesky CB², SoundCloud CB², Spotify CB², YT Music CB²), and the **Commercial Break²** icon is where its settings live. TVs hide these icons and keep their one tile.

### The settings hub

The **Commercial Break²** icon (the white CB² badge on a dark tile) is in the app list on every phone, whatever services you chose. It opens the app's hub:

- **Your services:** a row per service you chose, with its picture and name. Tap the row to open the service; tap **Settings** on its right for that service's [Settings](#settings). A service an update added shows **New**.
- **Services:** turn services on or off and put them on your home screen (see [Choosing your services](#choosing-your-services)).
- **Check for updates:** looks for a new version now (see [Updates](#updates)). When there is one, the "Update available" bar also shows at the top of the hub.
- **Report a problem:** tell the developer what went wrong; you see exactly what is sent first (see [Reporting a problem](#reporting-a-problem)).
- At the foot: the version, and a link to this guide (it opens in your browser).

Long-press the Commercial Break² icon for **Commercial Break² settings** (shown as "CB² settings" on some home screens), which opens the hub too.

The icons "Add to home screen" puts on the home screen are shortcuts: many home screens (the Pixel's and Nova, for two) show no Settings menu when you long-press one. The Commercial Break² icon is then the way to a service's Settings.

<img src="screenshots/phone-hub.png" alt="The Commercial Break² hub: Your services, each with its picture, name and a Settings button" width="270">

### Choosing your services

The first time a fresh install opens a service or the Commercial Break² icon, it first asks **Which services do you use?**: all nine as a list to tap, in two groups (Video; Music and social, phone only). A service just opened is already ticked.

- **Add N to home screen** keeps the app-list icons of the ticked services only (the others are hidden) and asks the home screen for a shortcut to each, one after another (Android asks "Add to home screen?" for each). If you cancel one, a message then says which weren't added.
- **Not now** changes nothing.

Either way the service (or the hub) then opens. Installs that already opened a service aren't asked.

Afterwards, **Services** (in the Commercial Break² icon's hub, or on a service icon's long-press menu) shows every service with where it is now:

- **Tap a row** to turn a service on or off. On: it has an icon in your app list and a row in the hub, and you're asked straight away whether to add it to your home screen. Off: its icon goes from the app list and, on most home screens, from the home screen too.
- Under each service you use: **On your home screen** with **Open**, or **Not on your home screen** with **Add to home screen**. That's how you add a service you skipped, or put back one you removed from the home screen. If you cancel, it says so and the button stays.
- To take an icon off the home screen, remove it there (touch and hold it); Services notices within a few seconds.
- A service an update added is turned on for you and shows **New** until you leave the screen; tap **Add to home screen** to put it there.

Some home screens don't take icons from apps: Services then says so, and your services open from the app list or the hub.

Long-press a service's icon in the app list for its menu: **Settings**, **Services** and **Check for updates**. (A shortcut on the home screen has no such menu on most home screens: use the Commercial Break² icon.)

| | | | |
|---|---|---|---|
| ![The phone's "Which services do you use?" list, with YouTube, Tubi and SoundCloud ticked](screenshots/phone-choose-services.png) | ![Services: YouTube and Pluto TV on the home screen with Open, Tubi not on it with Add to home screen, Paramount+, Prime Video and Spotify off](screenshots/phone-services.png) | ![A long-pressed Tubi CB² icon with its menu (the picture shows Services under its old name, Choose services)](screenshots/phone-long-press.png) | ![YouTube settings on a phone: Remove ads, Skip sponsors, Keep playing, Chapters button, Play in the background, Clean links and Sleep timer](screenshots/phone-settings.png) |
| Choosing services (first run) | Services | The long-press menu | Settings on a phone |

### Using a service

- Full-screen, with no browser bars. The Back gesture goes back through the site, then closes the service. Sign-in windows ("Continue with Google", Apple, Facebook) open over the site; other popups (ads) are not shown. A video's full-screen button fills the screen in landscape.
- Sign-ins are kept per service. They stay on this device: Android's backup and its transfer to a new phone leave the app out (since 0.9), so on a new phone you sign in again.
- Links within the service stay in the app (on X, links to other posts and profiles, also those through t.co; on SoundCloud and Spotify, artists and tracks). Links that leave the service (a post's link to a news site, a YouTube description's link, an artist's Instagram) open in your default browser, straight to the site: YouTube's and SoundCloud's "you're leaving" redirect pages are skipped. Sign-ins stay in the app, including "Continue with Google", Apple and Facebook.
- Links to app stores and to other apps are ignored, so a service never hands you over to its official app or to Google Play.
- On YouTube and YouTube Music, the "Open App" buttons (a signed-out watch page shows **Sign in** there again) and the Premium trial offers that slide up from the bottom are hidden.
- On YouTube, video ads and the feed's "Sponsored" items are removed and SponsorBlock skips sponsor segments (choose which in [Settings](#settings)). Videos with chapters get a **Chapters** button under the player, naming the chapter playing, that opens YouTube's chapter list in one tap.

![YouTube on a phone: the "Chapters · The Pro Paradox" button under the video](screenshots/phone-youtube.png)

### What each website gets

| Service | Website | What changes |
|---|---|---|
| **YouTube** | m.youtube.com | Video ads and the feed's "Sponsored" items are removed; no "Open App" button or Premium offers; SponsorBlock; a **Chapters** button; [background play](#background-play). |
| **Tubi** | tubitv.com (desktop version, its margins narrowed to fit a phone: the mobile site only offers "Play in the App") | Tubi's ad server is blocked as on TV, so movies start without a pre-roll and play on with no breaks, and show no ad when paused. |
| **Pluto TV** | pluto.tv (desktop version: the mobile site covers the page with "Download App") | Ad breaks are removed from movies and episodes, and the ad picture shown over a paused movie is blocked. Live channels keep their ads. [Background play](#background-play). |
| **Paramount+** | paramountplus.com (desktop version: the mobile site sends phones to Google Play) | Sign-in, browsing and live TV on the website (1080p; live channels keep their ads). Movies and episodes play in the app's own player, without ad breaks ([below](#paramount-on-a-phone)): the website's own player can't play them on Android ("error code: 3304"). |
| **Prime Video** | primevideo.com (desktop version: the mobile site sends phones to the app) | Sign-in (Amazon's pages, codes and captcha stay in the app), browsing and playing on the website, with no ad breaks or pause ads. Picture quality on phones hasn't been checked (TVs get up to 1080p). |
| **SoundCloud** | m.soundcloud.com, no account needed | The player's "play an ad first?" request and SoundCloud's ad servers are blocked, so every track starts straight away. |
| **Spotify** | open.spotify.com | Signed out it only plays 30-second previews; sign in (free or Premium) to play whole songs. Ad blocking is a mod that is **off** unless you turn it on. |
| **YouTube Music** | music.youtube.com, no account needed | Ads are removed from each song's player data; no "Open App" button or Premium trial offers. |
| **X** | x.com, the full web app | Promoted posts, promoted accounts in "Who to follow" and promoted trends are removed. |
| **Bluesky** | bsky.app, the full web app | Shown as it is (no ads), full screen with its own icon. |

### Paramount+ on a phone

Paramount+'s website can't play movies and episodes on Android: its license server refuses the website's licenses to every Android device ("error code: 3304"). It does grant them to its Android TV app, so on a phone the app plays them in a player of its own, as that app. You browse and choose on the website as always; when a title's page opens (tap an episode or a film), it plays in the app's player, without ad breaks.

**Linking, once.** The first time, the app has to be linked to your account the way a TV is: a screen **Link this app to Paramount+ (once)** shows a code above Paramount+'s own activation page for Android TV, with the code already filled in. Tap **Activate**; a few seconds later the title starts. It's needed once (it counts as one more TV device on your account, like a smart TV, and shows up wherever Paramount+ lists your devices). **Not now** (or Back) leaves the title. If Paramount+ ever stops accepting the link, the player says so, and opening a title again links it once more.

| | |
|---|---|
| ![The link screen: "Link this app to Paramount+ (once)", the code HDB9U, and Paramount+'s activation page with the code filled in](screenshots/phone-paramount-link.png) | ![The player's controls in landscape: close, Subtitles & audio, 10 s back, pause, 10 s forward, "Everybody Loves Raymond", "S1 E1 · Pilot", HD 1080p and the seek bar](screenshots/phone-paramount-player.png) |
| Linking the app, once | The player (screenshots of protected video come out black) |

**The player** fills the screen in landscape. Tap for the controls: **✕** (close, back to the website), **Subtitles & audio**, 10 seconds back, play/pause, 10 seconds forward, and a seek bar you can drag. They go after 4 seconds while playing. The title (show, season, episode and name), its quality (up to **HD 1080p**) and the time played and left are shown above the bar. Back closes it too.

- **Where it starts:** where you left it in the app, or where Paramount+'s "Continue watching" says if you watched it elsewhere since.
- **Next episode:** at the end of an episode, a card offers the next one and starts it after 10 seconds.
- **Picture-in-picture:** go Home while it plays and it shrinks into a corner and plays on. Open **Paramount+ CB²** again (or tap its notification) and it comes back full screen. Closing the small window stops it.
- **Background play:** a media notification shows what plays, also on the lock screen, and the sound goes on with the screen off (see [Background play](#background-play)).
- **Subtitles & audio:** Paramount+'s subtitles (most titles have English) and its audio languages; your choice is kept.
- **If it doesn't play,** the player says so instead of an error code, and **Close** takes you back to the website.

To keep movies and episodes on the website instead (they won't play there), turn off **Play movies and shows in the app's player** in Paramount+'s [Settings](#settings). With **Remove ads** off, the player plays the stream Paramount+'s Android TV app is given instead of the title's own.

**Continue watching:** the player tells Paramount+ where you are every 10 seconds and when you pause or leave, so Paramount+'s "Continue watching" on the website and your other devices picks up from there.

Not in the app's player: 4K and HDR (untested; it plays up to the screen's size, 1080p on the ZenFone 8), and live TV, which stays on the website.

### Background play

For YouTube, Pluto TV and the music services, and for the app's own player (below): go Home, switch apps or turn the screen off while a video plays, and its sound goes on.

- A media notification (also on the lock screen) shows the video's title, channel and picture, with previous, play/pause, next (where YouTube has a next video), a seek bar and close.
- Headset and Bluetooth buttons work too, and the video pauses when headphones are unplugged.
- Tap the notification to return to the video where it is.
- The notification goes when the video has been paused for 10 minutes, when it's closed, or when you leave the service with Back or swipe it away in the recent apps.
- Android 13 and later ask once whether the app may show notifications, the first time something plays with background play; background play also works without (see [If the notification doesn't show](#if-the-notification-doesnt-show)).
- A muted video doesn't play on in the background. Pluto TV starts its live channels muted: tap the speaker on the player to hear it, and it plays on. A movie or episode started after that muted preview plays with sound (the app lifts the preview's mute), unless you muted it yourself with Pluto's speaker button.
- **Pluto TV's player** on a phone shows no controls over a playing movie: a tap pauses or plays it, and **Back** returns to the title's page, where the small player has Pluto's speaker and other buttons.
- **Pluto TV:** movies and episodes show their title (an episode with its show, season and episode) and picture, with previous (back to the start) and a seek bar. A live channel shows the programme and channel, with play/pause and close only: live TV can't seek or go back. The programme name is the one on when you tuned in; once that programme has ended, the notification shows just the channel. Live channels keep their ads, in the background too.

![The media notification of a YouTube video playing in the background](screenshots/phone-background-play.png)

**In the app's own player** (Paramount+'s movies and episodes on a phone):

- While a title plays, a media notification (also on the lock screen) shows the show, the episode line ("S1 E1 · Pilot"; a film shows its name and Paramount+) and the title's picture, with 10 seconds back, play/pause, 10 seconds forward, a seek bar and close (✕). Headset and Bluetooth buttons play and pause, and unplugging headphones pauses.
- **Home** still shrinks the player into a corner (picture-in-picture), playing on. Turn the screen off, in the small window or full screen, and the sound goes on; turn it back on and the picture is there again.
- **Closing the small window** (its ✕, or dragging it away) stops the title, as before, and the notification goes. For sound only, without the small window, turn picture-in-picture off for the app (Android's **Settings › Apps › Special app access › Picture-in-picture › Commercial Break²**): Home then leaves the title playing as sound, with the notification.
- Tap the notification to return to the player, full screen, where it is. Its ✕ closes the player.
- Paused, the notification stays (Android lets it be swiped away after 10 minutes), so play from the lock screen or a headset goes on from there.
- With **Play in the background** off for Paramount+, there is no notification, and leaving the player or turning the screen off pauses it (headset buttons still work while it's on screen).

#### If the notification doesn't show

- **Allow notifications:** if you refused when Android asked (or turned them off later), the Commercial Break² icon's hub shows **Allow notifications**; tap it, and turn on notifications for the app. Or: **Settings › Apps › Commercial Break² › Notifications**.
- **Battery settings** (vivo, Xiaomi, OPPO, Huawei and other makers stop apps in the background more than Android does): if the sound stops a while after the screen goes off, allow the app to run in the background. On a vivo: **Settings › Battery › Background power consumption management › Commercial Break² › Allow background activity** (some versions: **Settings › Apps › Commercial Break² › Battery › Allow background activity**). Elsewhere, set the app's battery use to **Unrestricted** (or "No restrictions").

### Music and social

These are phone-only (they have no TV interface).

- **SoundCloud CB²** (m.soundcloud.com, no account needed): the player's audio-ad requests are blocked, so every track starts straight away.
- **YT Music CB²** (music.youtube.com, no account needed): ads are removed from each song's player data, and its "Open App" buttons and Premium trial offers are hidden.
- **Spotify CB²** (open.spotify.com): signed out it only plays 30-second previews; sign in (free or Premium) to play whole songs. Blocking its ads is a setting that is **off** unless you turn it on (it asks first), because Spotify's terms forbid ad blocking and it may close accounts that use one.
- All three have background play.
- **X CB²** (x.com): promoted posts, promoted accounts in "Who to follow" and promoted trends are removed.
- **Bluesky CB²** (bsky.app): Bluesky has no ads, so it is shown as it is, full screen with its own icon.

"Continue with Google" (and with Apple or Facebook) opens Google's sign-in page full screen over the service; when you have signed in, it closes and you're back on the service, signed in. Back closes it without signing in. Should Google ever refuse to sign in inside the app ("This browser or app may not be secure"), the app says so: sign in with your email and password instead. The sites can't send push notifications (see the README's Limitations).

## Settings

What the app changes in a service (removing ads, skipping sponsors, background play, ...) is a setting you can turn off. Each service has a Settings screen, titled "*Service* settings" with the CB² badge:

- **On a TV:** hold **OK** on a service in the picker and choose **Settings**. While watching, hold **Menu** on a remote that has one, or open the controller guide (hold **Start** or press **Select**) and press **A** for its **CB² settings** button. It is one list: **Up** and **Down** move, **OK** turns the highlighted setting on or off, **Back** leaves.
- **On a phone:** open the **Commercial Break²** icon and tap **Settings** beside the service (or long-press the service's icon in the app list and choose **Settings**): the same list; tap a row to turn it on or off. Leave with **Back** or the **←** arrow.
- **From a launcher or another app:** a home screen with a settings button for apps can open **Commercial Break² settings** directly. On a TV that is one list: each of your services' Settings, Controller settings, Choose services, Share what I watch with the launcher, Check for updates, Report a problem and the version (**Up** and **Down** move, **OK** opens, **Back** returns to the launcher); on a phone it is the Commercial Break² icon's hub. (For launcher makers: [For launchers](development.md#for-launchers).)
- **Share what I watch with the launcher** (on that TV list, on by default): lets the Commercial Break launcher show your YouTube, Tubi and Prime Video titles in its Continue watching row. Only that launcher can read them, not other apps. Off, the row gets nothing; the app keeps its own list, so turning it on again brings the row back. The launcher's Now playing card isn't affected.
- **Closing the small window from the launcher:** while a video plays in its corner window, the Commercial Break launcher's Now playing card can close it (**Close**, in a launcher version that has it).

An on/off extra sits as a small switch under its setting while that is on (Tubi's "Also go to the next episode"). A row with **›** opens a page of its own ("Choose what to skip", "Sleep timer"); **Back** returns from it.

| | |
|---|---|
| ![YouTube settings on a TV: Remove ads, Skip sponsors with Choose what to skip under it, Keep playing, Chapters in one press, Sleep timer, and the credit line](screenshots/tv-settings.png) | ![YouTube settings on a phone: the same list with Play in the background, Chapters button and Clean links](screenshots/phone-settings.png) |
| On a TV | On a phone |

Changes apply as you return to the service. If its page had to reload for them, "Settings applied" shows bottom left for 2 seconds; if nothing changed, nothing shows.

![The "Settings applied" note in the bottom-left corner of YouTube](screenshots/tv-settings-applied.png)

- **Use recommended settings** appears at the end of the list once anything differs from the defaults, and puts the service back to them (the sleep timer is left alone). Settings you never touched follow the app's defaults, so a better default reaches you with an update; ones you changed stay as you set them.
- Spotify's ad blocking warns in its row and asks before it turns on. "Keep it off" is the default, and Back keeps it off. Pluto TV's **Play in HD** and Paramount+'s **Play movies and shows in the app's player** (on TVs and phones) warn in their rows too (the service could stop them working at any time) but are on by default.
- A setting that should act on nearly every visit (ad removal) but hasn't in 7 days says so in its row: "Hasn't removed anything in a week. It may not be working."
- Whose work the settings use is one line at the end of the list.

What makes a service work at all (Widevine for Paramount+, layout fixes, keys, video quality) isn't a setting.

On a TV the controller guidance has one Settings screen for every service, [Controller settings](#controller-settings), opened with **Controller** in the picker or **Controller settings** in the controller guide.

### All settings

| Setting | Services | Default | What it does |
|---|---|---|---|
| Remove ads | YouTube | On | Removes video ads and "Sponsored" items from YouTube's data, and on TVs the "View products" shopping pop-up over videos. |
| Remove ads | Tubi | On | Blocks Tubi's ad servers: no ad breaks, and no ads over a paused title. |
| Remove ads | Pluto TV, Paramount+ | On | Cuts the ads out of on-demand titles (live channels keep theirs). Paramount+'s titles in the app's player have none: on phones it plays the title's own stream, on TVs the Android TV app's; with it off, a TV plays Paramount+'s movies and episodes in Paramount+'s own player, with their ads. |
| Play in HD (our own player) | Pluto TV (TV) | On | Movies and episodes play in the app's own player in up to 1080p, with picture-in-picture (see [Pluto TV's HD player](#pluto-tvs-hd-player)). Only on TV boxes with hardware copy protection (Widevine L1); elsewhere it does nothing. Off: Pluto's own player, up to 576p. Its row warns that Pluto could stop it working at any time. |
| Skip the favourite heart | Pluto TV (TV) | On | In the live guide, Left and Right pass over the heart beside each channel, so OK can't favourite a channel by accident. Hold Left to reach it. |
| Play movies and shows in the app's player | Paramount+ (phones) | On | Movies and episodes play in the app's own player ([Paramount+ on a phone](#paramount-on-a-phone)), as the website can't play them on Android. Links the app to your account once, like a TV. Its row warns that Paramount+ could stop it working at any time. |
| Play movies and shows in the app's player | Paramount+ (TV) | On | Movies and episodes play in the app's own player ([Paramount+ in the app's player](#paramount-in-the-apps-player)): no ad breaks, picture-in-picture, and HDR or 4K where the TV and box allow. Only on TV boxes with hardware copy protection (Widevine L1), and while **Remove ads** is on; elsewhere it does nothing. Off: Paramount+'s own player, up to 1080p. Its row warns that Paramount+ could stop it working at any time. |
| Remove ads | Prime Video | On | Takes the ad breaks and pause ads out of what the website's player is told to play, so titles play straight through. |
| Remove promoted posts | X | On | Removes promoted posts, accounts and trends. |
| Remove ads | SoundCloud | On | Blocks SoundCloud's ad requests, and hides its banner ad slot (left empty in the app, it pushed the search box over the search page's tabs). |
| Remove ads | YouTube Music | On | Removes ads from YouTube Music's data. |
| Hide app and Premium prompts | YouTube, YouTube Music (phones) | On | No "Open App" button in the top bar or side menu (signed out, YouTube's watch pages show **Sign in** there again), and no Premium or app offers: the bars that slide up from the bottom ("Try 1 month of Premium for $0"), "Continue in the app" sheets, and home-page banners that sell Premium or the app. Menus, search, the account and sign-in buttons and the player's controls stay. |
| Hide app prompts | Spotify (phones) | On | No "Open App" button in the top bar and no "Get App" tab in the bottom bar. **Your Library** opens your Liked Songs (the one library page Spotify's web player has) instead of a pop-up that sends you to the app; signed out, it goes back to Home. Playlists, albums and artists you saved are still only in the Spotify app. |
| Remove ads | Spotify | **Off** | Blocks Spotify's ad audio, pictures and ad decisions. Spotify's terms forbid ad blocking and it can suspend or close accounts that do it, so it is never on unless you turn it on, and it asks first. |
| Skip sponsors | YouTube | On | Uses SponsorBlock. **Choose what to skip** turns each category on (skipped) or off (played): sponsors, self-promotion and subscribe reminders are on; intros, end cards and credits, previews and recaps, and filler are off. **Jump to the best part** (off) jumps to a video's highlight as it starts; **R3** (the right stick) on a controller jumps to it any time. Before version 0.6 a category could also be set to "Ask"; such a category is now skipped. |
| Clean links | YouTube, YouTube Music, X, Spotify, SoundCloud (phones) | On | Links you copy or share lose their tracking parameters (`si=`, `utm_…`, `fbclid`, `gclid`, `igsh`, X's `s=`/`t=`, ...), YouTube's share panel shows them clean, and links out of YouTube skip its `youtube.com/redirect` wrapper. Bluesky's links carry none. |
| Skip intros and recaps | Tubi, Paramount+ (TV) | On | Presses the app's own Skip Intro / Skip Recap button as it shows. Under it: **Also go to the next episode** (off) also presses Skip Credits / Next Episode. |
| Skip the account screen when not signed in | YouTube (TV) | On | Chooses "Watch as guest" on YouTube's signed-out account screen (at the first launch and after Back reaches it). Never on a list of signed-in profiles. Sign in any time from YouTube's menu. |
| Skip the welcome screen | Tubi, Pluto TV (TV) | On | Tubi: chooses "Watch as Guest". Pluto TV: chooses "Not Now" on its "Stream now. Pay never." sign-up screen at launch, so Pluto opens on its live guide (sign in any time from its menu). Only the screen at launch is skipped, not one you open yourself later. |
| Keep playing | YouTube; Tubi and Paramount+ (TV) | On on TV, off on phones | No "Are you still watching?" stop: YouTube's timer for it is removed from its data; on Tubi and Paramount+ the question is answered with Continue when it shows (only if the remote's focus is on a continue button). |
| Picture-in-picture when you press Home | YouTube, Tubi, Pluto TV, Paramount+ (TV) | On | Press **Home** while a video plays and it shrinks into a corner of the screen, picture only, and keeps playing with its sound while you do something else; the remote's play/pause key and the Commercial Break launcher's Now playing card control it. Open the service again (or select the Now playing card) to see it full screen, as it was. Closing the small window stops the video. Opening another service, or playing something in another, closes it: one video at a time. Covers the app's own player too. Off: Home stops the video. |
| Chapters in one press | YouTube (TV) | On | Hold OK in a video (Y on a controller) for its chapters. |
| Chapters button | YouTube (phone) | On | A Chapters button under the video. |
| Play in the background | YouTube, Pluto TV, Paramount+, SoundCloud, Spotify, YouTube Music (phones) | On | Plays on with the app in the background or the screen off, with a media notification. For Paramount+ it is the app's own player's (the website's live TV doesn't play on in the background); off, the player pauses when you leave it and shows no notification. |
| Sleep timer | Every service | Off | A tool, always last: its page offers Off or 15 minutes to 2 hours (choosing one starts it), and **When time is up**: Pause or Close the app (a TV then shows its home screen). It acts in every open service, also one playing in the background, and in the app's own player, then turns itself off. The row says when it goes off. |
| Button hints | Controller settings (TV) | On | The controller's corner prompt (see [With a game controller](#with-a-game-controller)), in every service. |
| Controller card | Controller settings (TV) | | Not a switch: **Show again** brings back the one-time controller card. |
| Button style | Controller settings (TV) | Automatic | How controller buttons are drawn: Automatic, Xbox / Shield, PlayStation or Nintendo. |

## Updates

Once a day, as it opens, the app asks GitHub for the [latest release](https://github.com/sirkuttin/commercial-break-break/releases/latest), and for its settings file from the same project (see below). Nothing is sent but the requests. (The app's only other requests of its own are its players', for the title you chose: Pluto TV's HD player's, to Pluto, and Paramount+'s player's, to Paramount+.)

**The settings file** lets the project react when a service changes something, without waiting for a new version. It can only turn one of the app's settings off for a while (the setting then says why in Settings and can't be turned on until it is lifted; your own choice comes back afterwards), ask you to update ("Please update", at most once an hour, and you can close it), and replace a few addresses and device names the app uses. It never contains anything the app runs, and the app ignores it unless it is signed with the project's key.

- If there's a newer version, a small bar says "Update available: v… — Update / Later". On a TV it's at the top of the picker (press **Up** to reach it); on a phone, at the top of the Commercial Break² icon's hub, or at the bottom of a service's screen. A TV service opened from its own tile says once that an update is waiting in the picker.
- **Update** downloads the APK (with progress), checks that it comes from this project's releases and is signed with the app's key, and installs it. Sign-ins and settings are kept. **Later** asks again the next day.
- To check any time: **Check for updates** in the TV picker, or on a phone in the Commercial Break² icon's hub (or the long-press menu of a service's icon in the app list).
- **Get beta versions** (in the same window, under its buttons; off by default): also offers beta versions, which come out before everyone gets them and may have problems. Turning it off again keeps the beta you have until the next regular version is newer.

The first update asks you once to allow Commercial Break² to install apps ("Install unknown apps"); the app opens that setting for you (on a phone its switch, on a TV a list of apps), and you press **Back** after turning it on. On Android 12 and later the update then installs without a further question from Android; earlier versions ask Android's usual "Do you want to update this app?". The app closes as it updates; open it again from the home screen.

On a phone with Google Play, **Google Play Protect** may then step in once with "App scan recommended": tap **Scan app**, wait for "This app looks safe" (about 15 seconds), then tap **Install**. ("Don't install app" stops the update; "Install without scanning", under More details, asks for your PIN or fingerprint.)

Versions before 0.5 can't update themselves, so 0.5 has to be installed by hand once (see the README's [Install](../README.md#install)).

## Reporting a problem

Something not working? **Report a problem** sends the developer a short report, and nothing leaves the device until you press **Send**.

- **Where:** on a TV, **Report a problem** below the picker's services, or the last button of the [controller guide](#with-a-game-controller); on a phone, **Report a problem** in the [settings hub](#the-settings-hub). After the app has closed unexpectedly, the next screen asks once: "Commercial Break² closed unexpectedly. Report it?" (**Report** or **Not now**).
- **The screen:** type what went wrong (optional on a TV), then **Show what's included** to read exactly what will be sent, line by line. **Send** sends it; **Cancel** sends nothing. On a phone, **Copy** puts the report on the clipboard instead.
- **Sending:** the report opens as a new issue on the project's GitHub page. On a phone it opens in your browser, filled in; check it and press **Submit** (you need a GitHub account). If the log was too long for the link, **Share the full log** saves or sends it as a file to attach. On a TV a QR code appears: scan it with your phone's camera to open the same issue there. (When the project's report service is running, **Send** files the issue directly and shows its number, and on a TV a QR code to follow it.)

**What a report contains, and privacy.** GitHub issues are **public**: anyone can read a report. So it contains nothing personal:

- what you typed;
- the app's version, the device's make and model, its Android and WebView versions, its copy protection (Widevine level and HDCP) and screen;
- which services and settings are on, how the app's player has done lately, and when each ad blocker last did its work;
- the app's own log of the last 30 minutes (what it did: services opened, settings changed, the player's quality and fallbacks, blocked ad requests, errors), and the last crash's error, if there was one.

The log is kept on this device only, in the app's private storage, and is cut to the last 30 minutes as it goes. Before a line is even written, the app takes out e-mail addresses, sign-ins, tokens and cookies, account, device and title ids, web addresses' details, and the names of the titles you watch in the app's player (they become "<pluto episode>", "<paramount film>" and so on). It has no other apps' logs, and no messages from the services' pages except the app's own. Nothing is sent automatically.
