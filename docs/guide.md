# Using Commercial Break²

The full guide, with screenshots. For what the app is, the list of services and how to install it, see the [README](../README.md).

**Contents**

- [On a TV](#on-a-tv)
  - [First run: choosing your services](#first-run-choosing-your-services)
  - [The picker](#the-picker)
  - [With the remote](#with-the-remote)
  - [With a game controller](#with-a-game-controller)
  - [What changes in each service](#what-changes-in-each-service)
- [On a phone or tablet](#on-a-phone-or-tablet)
  - [Choosing your services](#choosing-your-services)
  - [Using a service](#using-a-service)
  - [Background play](#background-play)
  - [Music and social](#music-and-social)
- [Mods](#mods)
  - [All mods](#all-mods)
- [Updates](#updates)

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

![The picker: Tubi, YouTube, Pluto TV and Paramount+ tiles, with Choose services and Check for updates below](screenshots/picker.png)

- A short press of **OK** opens a service. **Each service keeps its own window**, so you can switch from YouTube to Pluto and back without losing your place.
- Hold **OK** (or **A** on a controller) on a service for a small menu beside it: its **Mods**, **Add tile to home screen** (its own tile), or **Cancel**.
- **Choose services** changes which services the picker shows; **Check for updates** looks for a new version now (see [Updates](#updates)).
- The line under the tiles shows what the buttons do: with the remote "**OK** open · Hold **OK** for Mods and home-screen tile", with a controller "**A** Open · Hold **A** More (Mods, add tile) · **Y** Choose services".

![Holding OK on YouTube opens a menu: Mods, Add tile to home screen, Cancel](screenshots/tv-hold-ok.png)

### With the remote

- D-pad, select, Back and media keys behave as in the official apps.
- Hold **Back** to return to the picker.
- Hold **Menu** (on remotes that have one) for the service's Mods screen.
- In a YouTube video with chapters, hold **OK** to open the chapter list (on the video or its controls; a short press works as usual).

### With a game controller

The services only show the remote's controls, so the app teaches the controller's (e.g. the Shield controller). The old button bar along the bottom of the screen is gone: there's a one-time card, a small prompt in the corner now and then, and a guide whenever you ask for it.

| Button | Action |
|---|---|
| D-pad / left stick | Move |
| A | Select |
| B | Back (hold: back to the picker) |
| X, Start (tap) | Play / pause |
| Y | Menu (YouTube: search, or the chapter list during a video with chapters; in the picker: choose services) |
| L1 / R1 | Rewind / fast-forward |
| Hold Start, or Select | The controller guide for this screen (in a service, A there opens its Mods screen) |
| L3 (press the left stick) | The service's Mods screen |
| R3 (press the right stick) | YouTube: jump to the video's SponsorBlock highlight |

**Once**, the first time a controller is used in the picker or while browsing (never over a video), a card lists the main buttons. **A** or **B** closes it.

![The one-time "Using a controller" card listing A, B, X, Y, the D-pad and L1/R1](screenshots/tv-controller-card.png)

**Any time**, hold **Start** (half a second; a tap still plays or pauses) or press **Select** (View, Create/Share or − on other controllers) for the guide: a panel on the right listing every button and what it does on the current screen ("YouTube · video paused"), with the ones that do nothing there dimmed (R3 when the video has no highlight). In a service its last row is **L3** Mods: **A** in the guide opens the Mods screen. Any other button closes it.

| Xbox, Shield and other controllers | PlayStation controllers |
|---|---|
| ![The controller guide over a paused YouTube video, with Xbox-style X, L1 R1, Y, B and L3 buttons](screenshots/tv-guide-xbox.png) | ![The same guide drawn for a PlayStation controller: square, triangle, circle and cross](screenshots/tv-guide-playstation.png) |

**Now and then**, a small prompt in the top-right corner names one or two buttons the remote doesn't teach, never A or B: in a player **X** Pause (or Play) and **L1 R1** Seek, or **Y** Chapters during a YouTube video with chapters; over live TV and while browsing **Y** Menu (YouTube: Search).

![A paused YouTube video with the corner prompt "Y Chapters | L1 R1 Seek" at the top right](screenshots/tv-corner-prompt.png)

The prompt stays out of the way:

- It shows for 3 seconds on entering a service, on a pause, when browsing and a player take turns for over a second, and on the first controller input in a player after 30 seconds without.
- It never shows in a video's first 6 seconds, at most once a minute per kind of screen, and only while a controller was the last input (the remote hides it at once).
- It never shows while a page's own prompt, such as "Skip intro? Press OK", is on screen.
- Each hint stops after it has shown 5 times or its button was used 3 times there.

**Drawn as your controller.** Buttons are drawn as on the controller in use, told by its USB/Bluetooth ids (or name):

- Xbox, the Shield controller and anything unknown: Xbox-style coloured A B X Y.
- PlayStation: ✕ ○ □ △ in their colours, with Options and Create (Share on a DualShock 4).
- Nintendo: the letters as printed, with + and −. Android names face buttons by position, so on a Switch controller the button it calls A is the one printed **B** (and X and Y are swapped likewise). The app shows the letter printed on the button to press.

### What changes in each service

**YouTube** runs its real TV interface (not a re-skin).

- Ad data and the home page's "Sponsored" banner and tiles are removed.
- Sponsor segments are skipped with [SponsorBlock](https://sponsor.ajay.app). Intros, end cards, previews and filler are offered instead: "Skip intro? Press OK" shows for up to 8 seconds. A video's highlight is offered as it starts, and **R3** on a controller jumps to it any time. Each category can be set to Skip, Ask or Off in [Mods](#mods).
- **Chapters in one press:** during a video with chapters, hold **OK** on the remote (or press **Y** on a controller) to open YouTube's chapter list on the current chapter. It used to take 11 presses through the description.
- **Never above your screen:** it offers the qualities the box's hardware decoders handle (up to 2160p60 on the Shield), but never more than the box's output resolution and refresh rate. A box sending 1080p to the TV gets up to 1080p60, a 4K one up to 2160p60. HDR formats turned off in the TV box's settings aren't offered.
- No "Are you still watching?" stop.

| | |
|---|---|
| ![SponsorBlock's "Skip intro? Press OK" prompt over the start of a video](screenshots/tv-sponsorblock-prompt.png) | ![YouTube's chapter list, opened by holding OK during a video](screenshots/tv-chapters.png) |
| SponsorBlock asks before skipping an intro. | Hold **OK** (or **Y**) for the chapter list. |

**Tubi** runs its TV interface. Ad breaks are skipped (its ad server is blocked), and the welcome screen goes straight to "Watch as Guest" (sign in any time from Tubi's menu via tubi.tv/activate). Intros and recaps are skipped with Tubi's own button, and "Are you still watching?" is answered for you.

![Tubi's TV interface in Commercial Break²](screenshots/tubi.png)

**Pluto TV** runs its TV interface. Ad breaks are removed from movies and episodes. Ads on live channels are part of the broadcast and stay. It plays at up to 576p (see the README's Limitations).

**Paramount+** runs its TV interface (sign in with a code at paramountplus.com). On ad-supported plans, ad breaks are removed from movies and episodes; ads on live channels stay. Intros and recaps are skipped, and "Are you still watching?" is answered for you.

## On a phone or tablet

The same app notices it isn't on a TV and shows each service's website instead, driven by touch (the TV interfaces only respond to a remote). There is no picker: each service has its own launcher icon (Tubi CB², YouTube CB², Pluto TV CB², Paramount+ CB², X CB², Bluesky CB², SoundCloud CB², Spotify CB², YT Music CB²). TVs hide these icons and keep their one tile.

### Choosing your services

The first time a fresh install opens a service, it first asks **Which services do you use?**: all nine as a list to tap, in two groups (Video; Music and social, phone only), the one just opened already ticked.

- **Add N to home screen** keeps the launcher icons of the ticked services only (the others are hidden) and asks the launcher for a home-screen shortcut to each, one after another.
- **Not now** changes nothing.

Either way the service then opens. Installs that already opened a service aren't asked.

Long-press any service's icon for its menu: **Mods**, **Choose services** (to change the choice: icons already shown stay as they are, newly ticked ones are offered a home-screen shortcut) and **Check for updates**.

| | | |
|---|---|---|
| ![The phone's "Which services do you use?" list, with YouTube, Tubi and SoundCloud ticked](screenshots/phone-choose-services.png) | ![A long-pressed Tubi CB² icon with Check for updates, Choose services and Mods](screenshots/phone-long-press.png) | ![The phone's Mods screen for YouTube: Remove ads, SponsorBlock and its categories](screenshots/phone-mods.png) |
| Choosing services | The long-press menu | Mods on a phone |

### Using a service

- Full-screen, with no browser bars. The Back gesture goes back through the site, then closes the service. A video's full-screen button fills the screen in landscape.
- Sign-ins are kept per service.
- Links to app stores and to other apps are ignored, so a service never hands you over to its official app or to Google Play.
- On YouTube, video ads and the feed's "Sponsored" items are removed and SponsorBlock skips sponsor segments, offering others with a tappable "Skip intro? ›". Videos with chapters get a **Chapters** button under the player, naming the chapter playing, that opens YouTube's chapter list in one tap.

![YouTube on a phone: the "Skip intro? ›" prompt at the top and the "Chapters · The Pro Paradox" button under the video](screenshots/phone-youtube.png)

### What each website gets

| Service | Website | What changes |
|---|---|---|
| **YouTube** | m.youtube.com | Video ads and the feed's "Sponsored" items are removed; SponsorBlock; a **Chapters** button; [background play](#background-play). |
| **Tubi** | tubitv.com (desktop version, its margins narrowed to fit a phone: the mobile site only offers "Play in the App") | Tubi's ad server is blocked as on TV, so movies start without a pre-roll and play on with no breaks. |
| **Pluto TV** | pluto.tv (desktop version: the mobile site covers the page with "Download App") | Ad breaks are removed from movies and episodes, and the ad picture shown over a paused movie is blocked. Live channels keep their ads. |
| **Paramount+** | paramountplus.com (desktop version: the mobile site sends phones to Google Play) | **Live channels only:** sign-in, browsing and live TV work (1080p). Movies and episodes don't play ("error code: 3304"), because Paramount+'s license server refuses its website's licenses to Android's web view. Live channels keep their ads. |
| **SoundCloud** | m.soundcloud.com, no account needed | The player's "play an ad first?" request and SoundCloud's ad servers are blocked, so every track starts straight away. |
| **Spotify** | open.spotify.com | Signed out it only plays 30-second previews; sign in (free or Premium) to play whole songs. Ad blocking is a mod that is **off** unless you turn it on. |
| **YouTube Music** | music.youtube.com, no account needed | Ads are removed from each song's player data. |
| **X** | x.com, the full web app | Promoted posts, promoted accounts in "Who to follow" and promoted trends are removed. |
| **Bluesky** | bsky.app, the full web app | Shown as it is (no ads), full screen with its own icon. |

### Background play

For YouTube and the music services: go Home, switch apps or turn the screen off while a video plays, and its sound goes on.

- A media notification (also on the lock screen) shows the video's title, channel and picture, with previous, play/pause, next (where YouTube has a next video), a seek bar and close.
- Headset and Bluetooth buttons work too, and the video pauses when headphones are unplugged.
- Tap the notification to return to the video where it is.
- The notification goes when the video has been paused for 10 minutes, when it's closed, or when you leave YouTube with Back or swipe it away in the recent apps.
- Android 13 and later ask once whether the app may show notifications; background play also works without.

![The media notification of a YouTube video playing in the background](screenshots/phone-background-play.png)

### Music and social

These are phone-only (they have no TV interface).

- **SoundCloud CB²** (m.soundcloud.com, no account needed): the player's audio-ad requests are blocked, so every track starts straight away.
- **YT Music CB²** (music.youtube.com, no account needed): ads are removed from each song's player data.
- **Spotify CB²** (open.spotify.com): signed out it only plays 30-second previews; sign in (free or Premium) to play whole songs. Blocking its ads is a mod that is **off** unless you turn it on, because Spotify's terms forbid ad blocking and it may close accounts that use one.
- All three have background play.
- **X CB²** (x.com): promoted posts, promoted accounts in "Who to follow" and promoted trends are removed.
- **Bluesky CB²** (bsky.app): Bluesky has no ads, so it is shown as it is, full screen with its own icon.

Sign in with a username or email and password: "Sign in with Google" doesn't work inside the app, and the sites can't send push notifications (see the README's Limitations).

## Mods

What the app changes in a service (removing ads, SponsorBlock, background play, ...) is a **mod** you can turn off, and some mods have options. Each service has a Mods screen:

- **On a TV:** hold **OK** on a service in the picker and choose **Mods**. From inside a service, press **L3** (the left stick) on a controller, or **Select** for the controller guide, then **A**. On a remote that has a Menu button, hold **Menu**. Groups (Ads, Skips, Playback, Tools) are on the left, their mods on the right: **OK** turns the focused mod on or off, **Right** shows its options (**OK** changes one, **Left** or **Back** returns).
- **On a phone:** long-press the service's icon and choose **Mods**: a list of switches, with each mod's options, any risk it carries and whose work it uses.

| | |
|---|---|
| ![The TV Mods screen for YouTube, Skips group: SponsorBlock on, with its categories listed](screenshots/tv-mods.png) | ![SponsorBlock's options on a TV: Sponsors Skip, Self-promotion Skip, Subscribe reminders Skip, Intros Ask](screenshots/tv-mods-sponsorblock.png) |
| A service's mods, by group | **Right** on a mod shows its options |

Changes apply as you return to the service, which reloads at the same page. **Turn all off** and **Reset to defaults** work per service, for when a site changes and something stops working. Mods you never touched follow the app's defaults (so a better default reaches you with an update); ones you changed stay as you set them. A mod that should act on nearly every visit (ad removal) but hasn't in 7 days says it may not be working.

What makes a service work at all (Widevine for Paramount+, layout fixes, keys, video quality) isn't a mod.

### All mods

| Mod | Services | Default | What it does |
|---|---|---|---|
| Remove ads | YouTube | On | Removes video ads and "Sponsored" items from YouTube's data. |
| Skip ad breaks | Tubi | On | Blocks Tubi's ad server. |
| Remove ad breaks | Pluto TV, Paramount+ (TV) | On | Cuts the ads out of on-demand titles. |
| Remove promoted posts | X | On | Removes promoted posts, accounts and trends. |
| Block audio ads | SoundCloud | On | Blocks SoundCloud's ad requests. |
| Remove ads | YouTube Music | On | Removes ads from YouTube Music's data. |
| Block ads | Spotify | **Off** | Blocks Spotify's ad audio, pictures and ad decisions. Spotify's terms forbid ad blocking and it can suspend or close accounts that do it, so it is never on unless you turn it on (the Mods screen says so). |
| SponsorBlock | YouTube | On | Per category, **Skip**, **Ask** or **Off**: sponsors, self-promotion and subscribe reminders are skipped; intros, end cards, previews/recaps and filler are asked about ("Skip intro? Press OK" on a TV for up to 8 seconds, a tappable "Skip intro? ›" on a phone; asked again if you play back into it); non-music parts of music videos are off (for YouTube Music). A video's highlight is offered as it starts ("Jump to highlight?"), and **R3** (the right stick) on a controller jumps to it any time. |
| Clean links | YouTube, YouTube Music, X, Spotify, SoundCloud (phones) | On | Links you copy or share lose their tracking parameters (`si=`, `utm_…`, `fbclid`, `gclid`, `igsh`, X's `s=`/`t=`, ...), YouTube's share panel shows them clean, and links out of YouTube skip its `youtube.com/redirect` wrapper. Bluesky's links carry none. |
| Skip intros and recaps | Tubi, Paramount+ (TV) | On | Presses the app's own Skip Intro / Skip Recap button as it shows. Option: **Next episode at the credits** (off) also presses Skip Credits / Next Episode. |
| Skip the welcome screen | Tubi (TV) | On | Chooses "Watch as Guest". |
| Keep playing | YouTube; Tubi and Paramount+ (TV) | On on TV, off on phones | No "Are you still watching?" stop: YouTube's timer for it is removed from its data; on Tubi and Paramount+ the question is answered with Continue when it shows (only if the remote's focus is on a continue button). |
| Chapters in one press | YouTube (TV) | On | Hold OK in a video (Y on a controller) for its chapters. |
| Chapters button | YouTube (phone) | On | A Chapters button under the video. |
| Background play | YouTube, SoundCloud, Spotify, YouTube Music (phones) | On | Plays on with the app in the background or the screen off. |
| Sleep timer | Every service | Off | A tool: turning it on starts it. After 15 to 120 minutes (30 by default) playback pauses, or the service closes (a TV then shows its home screen), in every open service, also one playing in the background; then it turns itself off. The Mods screen says when it goes off. |

## Updates

Once a day, as it opens, the app asks GitHub for the [latest release](https://github.com/sirkuttin/commercial-break-break/releases/latest). This is its only network request of its own, and nothing is sent but the request.

- If there's a newer version, a small bar says "Update available: v… — Update / Later". On a TV it's at the top of the picker (press **Up** to reach it); on a phone, at the bottom of the screen. A TV service opened from its own tile says once that an update is waiting in the picker.
- **Update** downloads the APK (with progress), checks that it comes from this project's releases and is signed with the app's key, and installs it. Sign-ins and settings are kept. **Later** asks again the next day.
- To check any time: **Check for updates** in the TV picker, or in the long-press menu of any service's icon on a phone.

The first update asks you once to allow Commercial Break² to install apps ("Install unknown apps"); the app opens that setting for you. On Android 12 and later the update then installs without a further question; earlier versions ask Android's usual "Do you want to update this app?". The app closes as it updates; open it again from the home screen.

Versions before 0.5 can't update themselves, so 0.5 has to be installed by hand once (see the README's [Install](../README.md#install)).
