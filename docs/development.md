# Commercial Break²: development

How the app works, how to add a mod or a service, and how to build, sign and release it. For using the app, see the [guide](guide.md); for what it is and how to install it, the [README](../README.md).

**Contents**

- [How it works](#how-it-works)
  - [Adding a mod](#adding-a-mod)
  - [Adding a service](#adding-a-service)
- [Build](#build)
  - [Signing](#signing)
  - [Releasing](#releasing)
- [Limitations in detail](#limitations-in-detail)
- [History](#history)

## How it works

- **[`Service.kt`](../app/src/main/java/com/commercialbreakbreak/app/Service.kt)** lists the services: the address of each one's TV web app, the user agent it needs, which key it treats as Back, and per-service key and script settings, plus each one's website for phones. **[`Social.kt`](../app/src/main/java/com/commercialbreakbreak/app/Social.kt)** adds the phone-only social networks (X, Bluesky).
- **[`Device.kt`](../app/src/main/java/com/commercialbreakbreak/app/Device.kt)** tells a TV from a phone or tablet (the system's TV mode or the TV "leanback" feature). **[`PhoneScreen.kt`](../app/src/main/java/com/commercialbreakbreak/app/PhoneScreen.kt)** is the phone side of a service: the site's user agent, the system bars, Back, and full-screen video. **[`SignInPopup.kt`](../app/src/main/java/com/commercialbreakbreak/app/SignInPopup.kt)** shows the popup windows of "Continue with Google", Apple and Facebook: a second WebView over the site, opened by the site's page (`onCreateWindow`), so `window.opener`, `postMessage` and `window.close()` work; only popups started by a tap whose first page is a sign-in provider's or the service's own are shown. Phone icons are drawn with `tools/icon.ps1` (`-Brand` draws the hub's, the CB² badge alone).
- **[`ServiceActivity.kt`](../app/src/main/java/com/commercialbreakbreak/app/ServiceActivity.kt)** shows a service full-screen in a WebView, translates the remote's Back button and other keys into what that TV app expects, and grants only Widevine (DRM) to pages.
- **[`Requests.kt`](../app/src/main/java/com/commercialbreakbreak/app/Requests.kt)** blocks ad requests (e.g. Tubi's ad server, which makes Tubi skip the break). **[`PlutoAds.kt`](../app/src/main/java/com/commercialbreakbreak/app/PlutoAds.kt)** rewrites Pluto's on-demand video playlists to keep only the programme itself.
- **[`assets/page/`](../app/src/main/assets/page)** holds scripts added to each service's pages: Tubi's guest skip, YouTube ad-data removal and its mobile sites' app and Premium prompt removal (`youtube-prompts.js`, `.css`), SponsorBlock, the phone's chapters button and the TV's chapters shortcut, and video quality support (answered from [`VideoDecoders.kt`](../app/src/main/java/com/commercialbreakbreak/app/VideoDecoders.kt)), Paramount+'s Widevine setup and ad removal, X's promoted-post removal, the mods' "keep playing" (`still-watching.js`), intro skip (`skip-intro.js`) and link cleaning (`clean-links.js`), and layout fixes.
- **[`Gamepad.kt`](../app/src/main/java/com/commercialbreakbreak/app/Gamepad.kt)** turns controller buttons and sticks into remote keys, and **[`ButtonHints.kt`](../app/src/main/java/com/commercialbreakbreak/app/ButtonHints.kt)** draws the controller guidance: corner prompt, one-time card and guide (`assets/page/playback.js` tells it when a video starts and whether the player is open, playing or paused); **[`ControllerGlyphs.kt`](../app/src/main/java/com/commercialbreakbreak/app/ControllerGlyphs.kt)** tells which controller is in use and draws its buttons.
- **[`PickerActivity.kt`](../app/src/main/java/com/commercialbreakbreak/app/PickerActivity.kt)** is the TV service picker (its line under the tiles for the remote is [`PickerHintLine.kt`](../app/src/main/java/com/commercialbreakbreak/app/PickerHintLine.kt)); **[`TvSetup.kt`](../app/src/main/java/com/commercialbreakbreak/app/TvSetup.kt)** its first-run steps and "Which services do you use?" checklist, and **[`PhoneSetupActivity.kt`](../app/src/main/java/com/commercialbreakbreak/app/PhoneSetupActivity.kt)** the phone's. **[`PhoneHomeActivity.kt`](../app/src/main/java/com/commercialbreakbreak/app/PhoneHomeActivity.kt)** is the phone hub behind the Commercial Break² launcher icon (the `HubPhone` alias, hidden on TVs with the service icons): the chosen services with their Settings, Choose services, Add icons to home screen, Check for updates, the update bar, and a link to the guide (opened in the default browser, the app's one link out). It exists because launchers like Nova show no menu on a pinned shortcut, so the service icons' long-press menus (`shortcuts_<id>.xml`) aren't reachable from the home screen; its own long-press menu (`shortcuts_hub.xml`) has "Commercial Break² settings". **[`PinQueue.kt`](../app/src/main/java/com/commercialbreakbreak/app/PinQueue.kt)** asks the launcher for the services' home-screen shortcuts one at a time, for both screens. **[`ServiceChoice.kt`](../app/src/main/java/com/commercialbreakbreak/app/ServiceChoice.kt)** keeps the choice (the picker's services on a TV; which phone icons are shown) and asks launchers for shortcuts; **[`Look.kt`](../app/src/main/java/com/commercialbreakbreak/app/Look.kt)** has these screens' colours and shared pieces.
- **[`Updates.kt`](../app/src/main/java/com/commercialbreakbreak/app/Updates.kt)** asks GitHub for the latest release once a day and shows the "Update available" bar; **[`UpdateActivity.kt`](../app/src/main/java/com/commercialbreakbreak/app/UpdateActivity.kt)** checks on request, downloads the APK, checks it and installs it with Android's PackageInstaller.
- **[`BackgroundPlay.kt`](../app/src/main/java/com/commercialbreakbreak/app/BackgroundPlay.kt)** and **[`PlaybackService.kt`](../app/src/main/java/com/commercialbreakbreak/app/PlaybackService.kt)** are phone background play, for services with `backgroundPlay` set (YouTube and the music services): the WebView is kept shown to the page while a video plays (WebView itself pauses media in a hidden page), `assets/page/background-play.js` also tells the page it is visible, gives it a Media Session (WebView has none) and reports what plays; the foreground service holds the media session and notification and passes its buttons back to the page.
- **[`Mods.kt`](../app/src/main/java/com/commercialbreakbreak/app/Mods.kt)** is the list of mods and their settings, and **[`ModsActivity.kt`](../app/src/main/java/com/commercialbreakbreak/app/ModsActivity.kt)** the Settings screen (users never see the word "mods"; D-pad on a TV, touch on a phone). [`SettingsApplied.kt`](../app/src/main/java/com/commercialbreakbreak/app/SettingsApplied.kt) is the "Settings applied" note a service shows after reloading for a change.

### Adding a mod

Add an entry to `Mods.all` in `Mods.kt`: a permanent id (`<service>.<name>`, or `app.<name>`), the services and form factors (TV, phone) it applies to, its group, title, one-line summary (what the user will notice), default (per form factor), any options (`Choice`: two values with "off" show as a switch under the mod while it is on; more go on a page of their own, `choicesPage`), and how it works:

- page scripts or style sheets in `assets/page` that are added to the service's pages only while it is on (`tvAssets`, `phoneAssets`);
- or a flag read by a shared script, which sees `cb2Mods["<id>"]` (the mod's options, or nothing while it is off), or by the app's own code (`Mods.State.on(id)`).

Say whether a change takes a page reload (the default) or a rebuilt screen (`apply`), and add `riskLine`, `riskTitle` and `risk` for anything that could cost the user (a warning line in its row, and a confirmation before it turns on), and a short `credit` sentence (the screen joins a service's into one line at the end of its list) for code under a permissive licence (keep its notice in the copied file) or a public API used. GPL code (uBlock Origin, the SponsorBlock extension and the like) is inspiration only. A page script calls `cb2Acted("<id>")` when it acts, which feeds the "may not be working" signal for mods with `healthDays`. Nothing else needs registering: the Settings screens list the mods from `Mods.all`. A stored option value that is renamed or dropped can be mapped to its new one with `Choice.migrate` (SponsorBlock's old "ask" became "skip").

### Adding a service

Find the service's hosted TV web app (often an `ott-…`, `tv.…` or `<platform>.…` address that serves a TV interface to a TV user agent), add it to `Service.kt`, add a tile activity in `Tiles.kt` and `AndroidManifest.xml`, and draw its tile with `tools/banner.ps1`. Then work out how its ads are delivered: separate ad requests can be blocked, while ads stitched into the video stream need playlist rewriting (like Pluto's) or can't be removed. Make the ad removal (and any other change a user might not want) a mod, as above: a service's ad rules in `Requests.kt` apply while its `<id>.ads` mod is on.

A service with only a website (like the music services) is added with `phoneOnly` in `Service.kt`: an activity in `Tiles.kt` and the manifest, a phone icon alias with the service in its meta-data (and a "Settings" shortcut in its `shortcuts_<id>.xml`), and an icon drawn with `tools/icon.ps1`, but no TV tile. Every phone service also needs its entry in `ServiceChoice.phone` (the choice list and the hub's list) and its alias in `Device.PHONE_ICONS` (hidden on TVs).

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

## Limitations in detail

- **Paramount+** plays in Widevine's software-secure mode in WebView (1080p on the Shield; no 4K or HDR). On phones, movies and episodes don't play ("error code: 3304"): Paramount+'s license server refuses its website's licenses to Android's Widevine, which can't prove a verified platform. Sign-in, browsing and live TV work.
- **YouTube quality:** it offers the qualities the box's hardware decoders handle (up to 2160p60 on the Shield), capped at the box's current output mode (its resolution and refresh rate, as set in its display settings; 60 fps needs a 60 Hz mode). Both test boxes are on 1080p TVs, so they offer up to 1080p60; 4K output hasn't been tried since the cap. WebView draws video itself, and on a weak GPU it can't show every stream the decoder can: on the onn 4K Pro 2160p60 dropped half its frames. When a video drops more than 5% of its frames, qualities that fast are no longer offered from the next video on (for 30 days); the onn settles at 1080p60 and 2160p up to 24 fps.
- **Pluto TV** plays at up to 576p (1024x576), from the first second. Pluto keeps its 720p and 1080p versions for devices with hardware-secure Widevine (L1), and WebView only offers the software level (L3); claiming L1 gets the HD versions listed, but encrypted with keys only L1 is licensed for. Its live channels are 576p everywhere.
- **HDR** hasn't been tested: both test boxes are on 1080p SDR screens. YouTube is offered HDR only when the display reports HDR10 or HLG in its current mode (less any HDR formats turned off in the TV box's settings) and a hardware decoder plays 10-bit video in that codec. The Shield can't play YouTube's HDR at all: its VP9 decoder is 8-bit only (Profile 0) and it has no AV1 decoder; its HEVC decoder does HDR10, but YouTube doesn't stream HEVC. The onn 4K Pro has 10-bit HDR VP9 and AV1. What needs an HDR TV to check: whether YouTube then lists HDR qualities (it may also ask the page whether the screen is HDR, which WebView answers itself), whether WebView, which draws video itself, sends the picture out as HDR or tone-maps it to SDR, and whether the box switches the TV to HDR. A box set to 1080p output may report no HDR even on an HDR TV. Paramount+ has no HDR in WebView (software Widevine), and Pluto TV has none.
- **Phones' DRM:** the websites' players are made to accept WebView's software Widevine (DRM) level, which they don't ask for by themselves, so streams top out at what that level is licensed for. YouTube's website picks its own qualities there (the TV-side decoder answers above are TV only).
- **Untested against real ads:** YouTube served the test devices no ads at all during testing. X's promoted-post removal follows the data X's web app receives (and the ad-blocking lists' page rules as a backup); it was checked against sample timeline data, not yet against a signed-in feed with real ads. Spotify's ad blocking needs a signed-in free account to check.
- **No notifications:** Android's WebView has no web push, so X and Bluesky only show new posts and messages while open.
- **Sign in with Google** works on phones as far as it could be tested without an account (Tubi, X and SoundCloud: Google's popup opens and takes an email; the popup's `window.opener`/`postMessage` hand-over and `window.close()` were checked end to end). Google's policy is not to allow its sign-in in apps' web views, and WebView still names itself in the user agent's client hints (`Sec-CH-UA`: "Android WebView"), so Google may refuse some accounts or later; the app then shows a message suggesting email and password (`SignInPopup.googleRefused`). Up to 0.5 the popup loaded in place of the site, with `window.opener` pointing at itself, so Google's last page handed the sign-in to nobody and stayed blank.
- Some launchers (e.g. Projectivy) cache an app's tile picture from an earlier install.

## History

The first versions ran on GeckoView (Firefox's engine) with uBlock Origin built in. That build (about 200 MB per CPU type) is kept on the [`geckoview`](https://github.com/sirkuttin/commercial-break-break/tree/geckoview) branch.
