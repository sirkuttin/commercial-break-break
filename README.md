# Commercial Break²

**Streaming apps for Android TV / Google TV that work properly with the remote, and skip the ads. The same app also runs on Android phones and tablets.**

On a TV, Commercial Break² runs each streaming service's own smart-TV interface (the web app it ships to LG, Samsung and Fire TV) full-screen. Those interfaces are built for a D-pad, so navigation feels like the official app. On a phone or tablet it shows each service's website instead, driven by touch. Either way it then removes the ads where it can, and each change it makes is a mod you can turn off. It updates itself from this repository's releases.

### [Using Commercial Break²: the full guide with screenshots →](docs/guide.md)

![The Commercial Break² picker on a TV: Tubi, YouTube, Pluto TV and Paramount+](docs/screenshots/picker.png)

| <img src="docs/screenshots/tv-choose-services.png" alt="Choosing services on a TV" width="300"> | <img src="docs/screenshots/tv-guide-xbox.png" alt="The controller guide over a paused video" width="220"> | <img src="docs/screenshots/tv-mods.png" alt="The Mods screen on a TV" width="300"> | <img src="docs/screenshots/phone-choose-services.png" alt="Choosing services on a phone" width="140"> |
|:---:|:---:|:---:|:---:|
| [Choose your services](docs/guide.md#first-run-choosing-your-services) | [Controller guide](docs/guide.md#with-a-game-controller) | [Mods](docs/guide.md#mods) | [On a phone](docs/guide.md#on-a-phone-or-tablet) |

## Services

| Service | On a TV | On a phone or tablet |
|---|---|---|
| **Tubi** | Tubi's TV interface. Ad breaks are skipped, and the welcome screen goes straight to "Watch as Guest" (sign in any time from Tubi's menu via tubi.tv/activate). | tubitv.com (desktop version, its margins narrowed to fit a phone: the mobile site only offers "Play in the App"). Tubi's ad server is blocked as on TV, so movies start without a pre-roll and play on with no breaks. |
| **YouTube** | YouTube's real TV interface (not a re-skin), offering the qualities the device's hardware decoders handle (up to 2160p60 on the Shield) and the screen shows: never more than the box's output resolution and refresh rate, so a box sending 1080p to the TV gets up to 1080p60, a 4K one up to 2160p60. Ad data and the home page's "Sponsored" banner and tiles are removed, and sponsor segments are skipped with [SponsorBlock](https://sponsor.ajay.app). During a video with chapters, hold **OK** on the remote (or press **Y** on a controller) to open YouTube's chapter list in one go, instead of going through the description. | m.youtube.com. Video ads and the feed's "Sponsored" items are removed from YouTube's data; SponsorBlock skips sponsor segments. Videos with chapters get a "Chapters" button under the player, naming the chapter playing, that opens YouTube's chapter list in one tap. **Background play:** a video keeps playing (as sound) with the app in the background or the screen off, controlled from its media notification, the lock screen or a headset. |
| **Pluto TV** | Pluto's TV interface. Ad breaks are removed from movies and episodes. Ads on live channels are part of the broadcast and stay. | pluto.tv (desktop version: the mobile site covers the page with "Download App"). Ad breaks are removed from movies and episodes, as on TV, and the ad picture shown over a paused movie is blocked. Live channels keep their ads. |
| **Paramount+** | Paramount+'s TV interface (sign in with a code at paramountplus.com). On ad-supported plans, ad breaks are removed from movies and episodes; ads on live channels stay. | paramountplus.com (desktop version: the mobile site sends phones to Google Play). **Live channels only:** sign-in, browsing and live TV work (1080p). Movies and episodes don't play ("error code: 3304"): Paramount+'s license server refuses its website's licenses to Android's Widevine, which can't prove a verified platform. Live channels keep their ads. |
| **X** | Not on TVs (phones and tablets only). | x.com, the full web app: feed, posting, video, messages. Promoted posts, promoted accounts in "Who to follow" and promoted trends are removed from X's timeline data, and hidden on the page should any get through. Sign in with your username, email or phone number and password (see [Limitations](#limitations)). |
| **Bluesky** | Not on TVs (phones and tablets only). | bsky.app, the full web app. Bluesky has no ads, so it is shown as it is. Sign in with your handle or email and password. |

### Music (phones and tablets only)

These have no TV interface, so they have phone icons only, not TV tiles. All three have **background play** like YouTube: the music goes on with the app in the background or the screen off, with a media notification.

| Service | On a phone or tablet |
|---|---|
| **SoundCloud** | m.soundcloud.com, no account needed. The player's "play an ad first?" request (`/audio-ads`) is blocked, so every track starts straight away, and SoundCloud's ad servers (promoted.soundcloud.com, Pandora's ad server, Google's ad tags) are blocked too. |
| **Spotify** | open.spotify.com (Spotify's mobile web player). Signed out it only plays 30-second previews; **sign in** (free or Premium) in the app to play whole songs. Blocking its ad decisions (`/ad-logic/`), ad audio and ad counters is a mod that is **off** unless you turn it on (Spotify's terms forbid ad blocking; see [Mods](docs/guide.md#mods)). **Not yet tested against a real ad:** it needs a signed-in free account. |
| **YouTube Music** | music.youtube.com, no account needed. Ads are removed from each song's player data, as on YouTube. |

## Install

Commercial Break² is sideload-only (Google Play doesn't allow ad-blocking apps). It is about 1 MB: it uses the Android System WebView already on the device, and one APK runs on both 64-bit and 32-bit ARM devices, TVs and phones alike.

1. Download the APK from the [latest release](https://github.com/sirkuttin/commercial-break-break/releases/latest).
2. Install it with ADB:

   ```
   adb install -r commercial-break-break-<version>.apk
   ```

   or copy it to the TV or phone and open it with a file manager (allow installing from unknown sources). Installing over an earlier version keeps your sign-ins and settings.
3. **After that, it updates itself.** Once a day the app checks this repository's releases and offers new versions with a small "Update available" bar (**Check for updates** checks now). The first update asks you once to allow **Install unknown apps** for Commercial Break²; the app opens that setting for you. Versions before 0.5 can't update themselves, so 0.5 has to be installed by hand once. See [Updates](docs/guide.md#updates) in the guide.

On a TV, the app then asks which services you use; on a phone, the first service you open does. See the [guide](docs/guide.md) for the rest.

Tested on an NVIDIA Shield TV (2017, Android 11), an onn 4K Pro (Google TV, Android 14), a vivo V2509A (Android 17), an ASUS ZenFone 8 (Android 13) and an ASUS ZenFone 10 (Android 15).

## How it works

- **[`Service.kt`](app/src/main/java/com/commercialbreakbreak/app/Service.kt)** lists the services: the address of each one's TV web app, the user agent it needs, which key it treats as Back, and per-service key and script settings, plus each one's website for phones. **[`Social.kt`](app/src/main/java/com/commercialbreakbreak/app/Social.kt)** adds the phone-only social networks (X, Bluesky).
- **[`Device.kt`](app/src/main/java/com/commercialbreakbreak/app/Device.kt)** tells a TV from a phone or tablet (the system's TV mode or the TV "leanback" feature). **[`PhoneScreen.kt`](app/src/main/java/com/commercialbreakbreak/app/PhoneScreen.kt)** is the phone side of a service: the site's user agent, the system bars, Back, and full-screen video. Phone icons are drawn with `tools/icon.ps1`.
- **[`ServiceActivity.kt`](app/src/main/java/com/commercialbreakbreak/app/ServiceActivity.kt)** shows a service full-screen in a WebView, translates the remote's Back button and other keys into what that TV app expects, and grants only Widevine (DRM) to pages.
- **[`Requests.kt`](app/src/main/java/com/commercialbreakbreak/app/Requests.kt)** blocks ad requests (e.g. Tubi's ad server, which makes Tubi skip the break). **[`PlutoAds.kt`](app/src/main/java/com/commercialbreakbreak/app/PlutoAds.kt)** rewrites Pluto's on-demand video playlists to keep only the programme itself.
- **[`assets/page/`](app/src/main/assets/page)** holds scripts added to each service's pages: Tubi's guest skip, YouTube ad-data removal, SponsorBlock, the phone's chapters button and the TV's chapters shortcut, and video quality support (answered from [`VideoDecoders.kt`](app/src/main/java/com/commercialbreakbreak/app/VideoDecoders.kt)), Paramount+'s Widevine setup and ad removal, X's promoted-post removal, the mods' "keep playing" (`still-watching.js`), intro skip (`skip-intro.js`) and link cleaning (`clean-links.js`), and layout fixes.
- **[`Gamepad.kt`](app/src/main/java/com/commercialbreakbreak/app/Gamepad.kt)** turns controller buttons and sticks into remote keys, and **[`ButtonHints.kt`](app/src/main/java/com/commercialbreakbreak/app/ButtonHints.kt)** draws the controller guidance: corner prompt, one-time card and guide (`assets/page/playback.js` tells it when a video starts and whether the player is open, playing or paused); **[`ControllerGlyphs.kt`](app/src/main/java/com/commercialbreakbreak/app/ControllerGlyphs.kt)** tells which controller is in use and draws its buttons. **[`PickerActivity.kt`](app/src/main/java/com/commercialbreakbreak/app/PickerActivity.kt)** is the TV service picker (its line under the tiles for the remote is [`PickerHintLine.kt`](app/src/main/java/com/commercialbreakbreak/app/PickerHintLine.kt)); **[`TvSetup.kt`](app/src/main/java/com/commercialbreakbreak/app/TvSetup.kt)** its first-run steps and "Which services do you use?" checklist, and **[`PhoneSetupActivity.kt`](app/src/main/java/com/commercialbreakbreak/app/PhoneSetupActivity.kt)** the phone's. **[`ServiceChoice.kt`](app/src/main/java/com/commercialbreakbreak/app/ServiceChoice.kt)** keeps the choice (the picker's services on a TV; which phone icons are shown) and asks launchers for shortcuts; **[`Look.kt`](app/src/main/java/com/commercialbreakbreak/app/Look.kt)** has these screens' colours and shared pieces.
- **[`Updates.kt`](app/src/main/java/com/commercialbreakbreak/app/Updates.kt)** asks GitHub for the latest release once a day and shows the "Update available" bar; **[`UpdateActivity.kt`](app/src/main/java/com/commercialbreakbreak/app/UpdateActivity.kt)** checks on request, downloads the APK, checks it and installs it with Android's PackageInstaller.
- **[`BackgroundPlay.kt`](app/src/main/java/com/commercialbreakbreak/app/BackgroundPlay.kt)** and **[`PlaybackService.kt`](app/src/main/java/com/commercialbreakbreak/app/PlaybackService.kt)** are phone background play, for services with `backgroundPlay` set (YouTube and the music services): the WebView is kept shown to the page while a video plays (WebView itself pauses media in a hidden page), `assets/page/background-play.js` also tells the page it is visible, gives it a Media Session (WebView has none) and reports what plays; the foreground service holds the media session and notification and passes its buttons back to the page.

- **[`Mods.kt`](app/src/main/java/com/commercialbreakbreak/app/Mods.kt)** is the list of mods and their settings, and **[`ModsActivity.kt`](app/src/main/java/com/commercialbreakbreak/app/ModsActivity.kt)** the Mods screen (D-pad on a TV, touch on a phone).

### Adding a mod

Add an entry to `Mods.all` in `Mods.kt`: a permanent id (`<service>.<name>`, or `app.<name>`), the services and form factors (TV, phone) it applies to, its group, title, one-line summary, default (per form factor), any options (`Choice`), and how it works:

- page scripts or style sheets in `assets/page` that are added to the service's pages only while it is on (`tvAssets`, `phoneAssets`);
- or a flag read by a shared script, which sees `cb2Mods["<id>"]` (the mod's options, or nothing while it is off), or by the app's own code (`Mods.State.on(id)`).

Say whether a change takes a page reload (the default) or a rebuilt screen (`apply`), and add `risk` text for anything that could cost the user (shown in a warning colour), and a `credit` line for code under a permissive licence (keep its notice in the copied file) or a public API used. GPL code (uBlock Origin, the SponsorBlock extension and the like) is inspiration only. A page script calls `cb2Acted("<id>")` when it acts, which feeds the "may not be working" signal for mods with `healthDays`. Nothing else needs registering: the Mods screens list the mods from `Mods.all`.

### Adding a service

Find the service's hosted TV web app (often an `ott-…`, `tv.…` or `<platform>.…` address that serves a TV interface to a TV user agent), add it to `Service.kt`, add a tile activity in `Tiles.kt` and `AndroidManifest.xml`, and draw its tile with `tools/banner.ps1`. Then work out how its ads are delivered: separate ad requests can be blocked, while ads stitched into the video stream need playlist rewriting (like Pluto's) or can't be removed. Make the ad removal (and any other change a user might not want) a mod, as above: a service's ad rules in `Requests.kt` apply while its `<id>.ads` mod is on. A service with only a website (like the music services) is added with `phoneOnly` in `Service.kt`: an activity in `Tiles.kt` and the manifest, a phone icon alias with the service in its meta-data (and a "Mods" shortcut in its `shortcuts_<id>.xml`), and an icon drawn with `tools/icon.ps1`, but no TV tile.

## Build

Requirements: JDK 17 or newer and the Android SDK (platform 37).

```
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`.

### Signing

Android only installs an update signed with the same key as the installed app, so every release must be signed with the project's one release key. The keystore and its passwords are never in the repo: the build reads them from `local.properties` (not committed)

```
cb2.storeFile=C:/Users/<you>/.android/commercial-break-break-release.jks
cb2.storePassword=...
cb2.keyAlias=...
cb2.keyPassword=...
```

or from the environment variables `CB2_STORE_FILE`, `CB2_STORE_PASSWORD`, `CB2_KEY_ALIAS` and `CB2_KEY_PASSWORD`. Without them the release build is signed with the local debug keystore instead and Gradle prints a warning; such an APK installs on a fresh device but can't update an installed release.

The release key is the development key releases up to 0.4 were signed with (it was promoted, not replaced, so installed copies update without an uninstall). Its certificate's SHA-256 is `8b:f1:b4:09:5e:4f:a9:8f:19:30:c6:78:6a:15:59:b1:92:73:7b:87:84:a5:57:6d:8b:d0:f0:84:92:9e:a9:a3` (check an APK with `apksigner verify --print-certs`). **Back up the keystore file** (and its passwords) somewhere safe outside this PC: if it is lost, no later release can update the installed apps, and everyone would have to uninstall (losing their sign-ins) and install again.

### Releasing

1. Raise `versionCode` (by one) and `versionName` in `app/build.gradle.kts`.
2. Build with `./gradlew assembleRelease` and check the signature as above.
3. Publish a GitHub release tagged `v<versionName>` as three numbers (versionName `0.5` → tag `v0.5.0`), with the APK attached as `commercial-break-break-v<version>.apk` (`commercial-break-break-v0.5.0.apk`). The app compares the tag's numbers with its own versionName (`0.5` and `v0.5.0` are the same version) and only downloads that asset name from this repo's release downloads.

Debug builds can point the update check at a test server instead of GitHub (see `UpdateActivity.kt`).

## Limitations

- Paramount+ plays in Widevine's software-secure mode in WebView (1080p on the Shield; no 4K or HDR).
- YouTube offers the qualities the box's hardware decoders handle (up to 2160p60 on the Shield), capped at the box's current output mode (its resolution and refresh rate, as set in its display settings; 60 fps needs a 60 Hz mode). Both test boxes are on 1080p TVs, so they offer up to 1080p60; 4K output hasn't been tried since the cap. WebView draws video itself, and on a weak GPU it can't show every stream the decoder can: on the onn 4K Pro 2160p60 dropped half its frames. When a video drops more than 5% of its frames, qualities that fast are no longer offered from the next video on (for 30 days); the onn settles at 1080p60 and 2160p up to 24 fps.
- Pluto TV plays at up to 576p (1024x576), from the first second. Pluto keeps its 720p and 1080p versions for devices with hardware-secure Widevine (L1), and WebView only offers the software level (L3); claiming L1 gets the HD versions listed, but encrypted with keys only L1 is licensed for. Its live channels are 576p everywhere.
- HDR hasn't been tested: both test boxes are on 1080p SDR screens. YouTube is offered HDR only when the display reports HDR10 or HLG in its current mode (less any HDR formats turned off in the TV box's settings) and a hardware decoder plays 10-bit video in that codec. The Shield can't play YouTube's HDR at all: its VP9 decoder is 8-bit only (Profile 0) and it has no AV1 decoder; its HEVC decoder does HDR10, but YouTube doesn't stream HEVC. The onn 4K Pro has 10-bit HDR VP9 and AV1. What needs an HDR TV to check: whether YouTube then lists HDR qualities (it may also ask the page whether the screen is HDR, which WebView answers itself), whether WebView, which draws video itself, sends the picture out as HDR or tone-maps it to SDR, and whether the box switches the TV to HDR. A box set to 1080p output may report no HDR even on an HDR TV. Paramount+ has no HDR in WebView (software Widevine), and Pluto TV has none.
- On phones the websites' players are made to accept WebView's software Widevine (DRM) level, which they don't ask for by themselves, so streams top out at what that level is licensed for. YouTube's website picks its own qualities there (the TV-side decoder answers above are TV only).
- YouTube's ad removal hasn't yet been seen against a real ad: YouTube served the test devices no ads at all during testing.
- X's promoted-post removal follows the data X's web app receives (and the ad-blocking lists' page rules as a backup); it was checked against sample timeline data, not yet against a signed-in feed with real ads.
- The websites can't send notifications: Android's WebView has no web push, so X and Bluesky only show new posts and messages while open.
- "Sign in with Google" (and with Apple) may be refused inside the app, as Google doesn't allow its sign-in in apps' web views; sign in to X and Bluesky with a username or email and password instead.
- Some launchers (e.g. Projectivy) cache an app's tile picture from an earlier install.
- Blocking ads may be against these services' terms of use. Personal use, at your own risk.

## History

The first versions ran on GeckoView (Firefox's engine) with uBlock Origin built in. That build (about 200 MB per CPU type) is kept on the [`geckoview`](https://github.com/sirkuttin/commercial-break-break/tree/geckoview) branch.

## Credits

- [SponsorBlock](https://sponsor.ajay.app) for its community database of sponsor segments.
- [youtube-webos](https://github.com/webosbrew/youtube-webos) and [TizenTube](https://github.com/reisxd/TizenTube), whose approach to removing ads from YouTube's TV interface this follows (no code copied).

## License

Public domain, under [The Unlicense](LICENSE).
