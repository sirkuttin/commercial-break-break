# Commercial Break²: development

How the app works, how to add a mod or a service, and how to build, sign and release it. For using the app, see the [guide](guide.md); for what it is and how to install it, the [README](../README.md).

**Contents**

- [How it works](#how-it-works)
  - [The app's own player](#the-apps-own-player)
  - [Pluto's native player](#plutos-native-player)
  - [Paramount+ on phones](#paramount-on-phones)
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
- **[`Requests.kt`](../app/src/main/java/com/commercialbreakbreak/app/Requests.kt)** blocks ad requests (e.g. Tubi's ad server, which makes Tubi skip the break). **[`PlutoAds.kt`](../app/src/main/java/com/commercialbreakbreak/app/PlutoAds.kt)** rewrites Pluto's on-demand video playlists to keep only the programme itself. Pluto's TV player also asks for a "playout session" (`v3/session.json`) that lists the ad clips at their old places; it is answered with an empty session (`{}`) so the player shows the real running time (blocking it made the player ask again up to 20 times a second).
- **The app's own player** (see [The app's own player](#the-apps-own-player) below): **[`NativePlayer.kt`](../app/src/main/java/com/commercialbreakbreak/app/NativePlayer.kt)** is the hand-over between a service's page and the player, and the `PlayerSource` a service implements; **[`NativePlayerActivity.kt`](../app/src/main/java/com/commercialbreakbreak/app/NativePlayerActivity.kt)** is the player (Media3), its overlay, keys (TV) and touch controls (phones), subtitles and audio, next episode and picture-in-picture; **[`PlayerResume.kt`](../app/src/main/java/com/commercialbreakbreak/app/PlayerResume.kt)** keeps each title's place, per service.
  - **Pluto TV's HD player** (TVs with hardware Widevine, the `pluto.nativePlayer` setting): **[`assets/page/pluto-native.js`](../app/src/main/assets/page/pluto-native.js)** hands the page's movies and episodes over, **[`PlutoNative.kt`](../app/src/main/java/com/commercialbreakbreak/app/PlutoNative.kt)** reads the hand-over and is `PlutoSource`, and **[`PlutoSession.kt`](../app/src/main/java/com/commercialbreakbreak/app/PlutoSession.kt)** starts the app's own Pluto session and asks for the stream and the next episode.
  - **Paramount+ on phones** (the `paramount.nativePlayer` setting): **[`assets/page/paramount-native.js`](../app/src/main/assets/page/paramount-native.js)** tells the app which title's page the website opened, **[`ParamountNative.kt`](../app/src/main/java/com/commercialbreakbreak/app/ParamountNative.kt)** reads it and is `ParamountSource`, **[`ParamountSession.kt`](../app/src/main/java/com/commercialbreakbreak/app/ParamountSession.kt)** is the app's own sign-in as Paramount+'s Android TV app and its requests (session token, next episode, the title's page), and **[`ParamountLinkActivity.kt`](../app/src/main/java/com/commercialbreakbreak/app/ParamountLinkActivity.kt)** links the app to the account once.
- **[`assets/page/`](../app/src/main/assets/page)** holds scripts added to each service's pages: Tubi's guest skip, YouTube ad-data removal and its mobile sites' app and Premium prompt removal (`youtube-prompts.js`, `.css`), SponsorBlock, the phone's chapters button and the TV's chapters shortcut, and video quality support (answered from [`VideoDecoders.kt`](../app/src/main/java/com/commercialbreakbreak/app/VideoDecoders.kt)), Paramount+'s Widevine setup and ad removal, X's promoted-post removal, the mods' "keep playing" (`still-watching.js`), intro skip (`skip-intro.js`) and link cleaning (`clean-links.js`), and layout fixes.
- **[`Gamepad.kt`](../app/src/main/java/com/commercialbreakbreak/app/Gamepad.kt)** turns controller buttons and sticks into remote keys, and **[`ButtonHints.kt`](../app/src/main/java/com/commercialbreakbreak/app/ButtonHints.kt)** draws the controller guidance: corner prompt, one-time card and guide (`assets/page/playback.js` tells it when a video starts and whether the player is open, playing or paused); **[`ControllerGlyphs.kt`](../app/src/main/java/com/commercialbreakbreak/app/ControllerGlyphs.kt)** tells which controller is in use and draws its buttons.
- **[`PickerActivity.kt`](../app/src/main/java/com/commercialbreakbreak/app/PickerActivity.kt)** is the TV service picker (its line under the tiles for the remote is [`PickerHintLine.kt`](../app/src/main/java/com/commercialbreakbreak/app/PickerHintLine.kt)); **[`TvSetup.kt`](../app/src/main/java/com/commercialbreakbreak/app/TvSetup.kt)** its first-run steps and "Which services do you use?" checklist, and **[`PhoneSetupActivity.kt`](../app/src/main/java/com/commercialbreakbreak/app/PhoneSetupActivity.kt)** the phone's. **[`PhoneHomeActivity.kt`](../app/src/main/java/com/commercialbreakbreak/app/PhoneHomeActivity.kt)** is the phone hub behind the Commercial Break² launcher icon (the `HubPhone` alias, hidden on TVs with the service icons): the chosen services with their Settings, Choose services, Add icons to home screen, Check for updates, the update bar, and a link to the guide (opened in the default browser, the app's one link out). It exists because launchers like Nova show no menu on a pinned shortcut, so the service icons' long-press menus (`shortcuts_<id>.xml`) aren't reachable from the home screen; its own long-press menu (`shortcuts_hub.xml`) has "Commercial Break² settings". **[`PinQueue.kt`](../app/src/main/java/com/commercialbreakbreak/app/PinQueue.kt)** asks the launcher for the services' home-screen shortcuts one at a time, for both screens. **[`ServiceChoice.kt`](../app/src/main/java/com/commercialbreakbreak/app/ServiceChoice.kt)** keeps the choice (the picker's services on a TV; which phone icons are shown) and asks launchers for shortcuts; **[`Look.kt`](../app/src/main/java/com/commercialbreakbreak/app/Look.kt)** has these screens' colours and shared pieces.
- **[`Updates.kt`](../app/src/main/java/com/commercialbreakbreak/app/Updates.kt)** asks GitHub for the latest release once a day and shows the "Update available" bar; **[`UpdateActivity.kt`](../app/src/main/java/com/commercialbreakbreak/app/UpdateActivity.kt)** checks on request, downloads the APK, checks it and installs it with Android's PackageInstaller.
- **[`BackgroundPlay.kt`](../app/src/main/java/com/commercialbreakbreak/app/BackgroundPlay.kt)** and **[`PlaybackService.kt`](../app/src/main/java/com/commercialbreakbreak/app/PlaybackService.kt)** are phone background play, for services with `backgroundPlay` set (YouTube and the music services): the WebView is kept shown to the page while a video plays (WebView itself pauses media in a hidden page), `assets/page/background-play.js` also tells the page it is visible, gives it a Media Session (WebView has none) and reports what plays; the foreground service holds the media session and notification and passes its buttons back to the page.
- **[`Mods.kt`](../app/src/main/java/com/commercialbreakbreak/app/Mods.kt)** is the list of mods and their settings, and **[`ModsActivity.kt`](../app/src/main/java/com/commercialbreakbreak/app/ModsActivity.kt)** the Settings screen (users never see the word "mods"; D-pad on a TV, touch on a phone). [`SettingsApplied.kt`](../app/src/main/java/com/commercialbreakbreak/app/SettingsApplied.kt) is the "Settings applied" note a service shows after reloading for a change.

### The app's own player

One player plays every service's titles that the service's own web player can't play well (`NativePlayerActivity`, Media3 with Widevine). A service plugs in with a `PlayerSource` (in `NativePlayer.kt`):

- `stream(title, way)`: its session, the title's DASH manifest, the Widevine licence server and its headers, and a manifest rewrite that cuts the ad breaks (or none). `way` counts the fallbacks to try (Pluto: 1080p, then 720p); `failed(way)` forgets a session that didn't work.
- `next(title)`: the next episode (the service's own "up next"), offered with a 10-second countdown.
- `prepare()`: anything to read before the first title (Paramount+ reads the title's page).
- `pageStart`: the service's own resume point, which wins over the app's saved place when it moved since (watched elsewhere; see `PlayerResume`).
- `pageCanPlay`, and its `Words`: whether the page plays the title when the player can't (Pluto), or the player says why on a card (Paramount+); and the player's words ("Starting in HD…", "Back to Pluto").

The service's page script hands a title over over a WebView message listener (`cb2Pluto`, `cb2Paramount`); `ServiceActivity` calls `NativePlayer.begin`, and the page hears how the player ended (`done`, `page` with the position, or `released` during picture-in-picture) as it shows again (`NativePlayer.pageShown`).

The player is a task of its own (`taskAffinity`, started with `NEW_TASK | CLEAR_TASK`), so picture-in-picture (entered on Home, `onUserLeaveHint`) leaves the service's task alone. Opening the service while the player is small (or stopped) brings the player's task to the front (`AppTask.moveToFront`), back to full screen; closing it starts the service's activity again, so Back always lands on the service's page. On a TV it is built for the remote and a controller (unchanged from Pluto's player); on a phone or tablet it fills the screen in landscape with touch controls (a tap shows close, subtitles and audio, 10 s back, play/pause, 10 s forward and a draggable seek bar). Subtitle and audio choices and saved places are kept per service (`<service>-player`, `<service>-resume`).

Adding a service to it: a `PlayerSource`, a page script that hands its titles over, a listener in `ServiceActivity` and a mod. Two are next:

- **Pluto TV on phones:** the player's touch controls are ready; what's needed is the hand-over from the phone site (pluto.tv, desktop version). Its requests haven't been looked at: if it starts a session and asks for streams as the TV app does (`start.json`, `streaming-url.json`), `pluto-native.js` needs its addresses and catalogue answers and `PlutoNative.enabled` its `tv &&` dropped, and `PlutoSource` can repeat its session start as Android TV at L1. Phones with L1 (the ZenFone 8 and 10) could then get 1080p instead of the website's 576p.
- **Paramount+ on TVs:** `ParamountSource` should work on a TV with one change: no linking is needed there, as the TV page's own sign-in (WebView's cookies on www.paramountplus.com) already gets the Android TV token (`paramount.js`), so `ParamountSession.token` would send those instead of the linked ones. What's missing is the hand-over: a TV page script that holds the TV app's `session-token.json` request for a movie or episode and posts its `contentId`, the title's details from the TV app's own `videos/item.json` answer (no website page to read on a TV), and a bit of `ParamountSource` that takes those instead of `prepare()`. A native L1 player might then get 4K and HDR on TVs (untested).

### Pluto's native player

Pluto's TV web app plays at 576p because of how its session is set up, not because of the stream:

- As the page opens it starts a **session** (`platform/start.json`), saying which app it is (`ptvAppName`) and which Widevine level the device has (`drmCapabilities`). WebView only has the software level (L3), and the session's token carries what was declared.
- When a title plays, the page asks for its stream (`streaming-url.json`) with that token. Pluto lists the versions the token allows: 576p at most for L3. A session declaring the hardware level (L1) gets 720p listed; one that also names Pluto's Android TV app (`androidtv`) gets 1080p. The license server then hands out keys for those versions only to a device that really is L1, which WebView can't be, but Android's own Widevine on the Shield is.

So on a TV whose Widevine is L1 (`MediaDrm` reports it; anything else is left exactly as before):

1. `pluto-native.js` (added to Pluto's pages only while `pluto.nativePlayer` is on and the device is L1) watches the page's own requests: the session start request (its address and body), the `playability.json` answer that comes just before a title plays (Pluto's "keep watching" time), the `next-item.json` request (the show an episode belongs to) and the catalogue answers (titles, seasons, episode numbers). When the page then asks `streaming-url.json` for a movie or episode (`contentType=vod`; live channels are left alone), the script holds that request and posts the title to the app over `cb2Pluto`. The page keeps its loading screen meanwhile. "Start over" is noticed as OK on the page's restart button.
2. The player (`PlutoSource`) repeats the page's start request with the two fields changed (L1, `androidtv`), takes the session token, asks `streaming-url.json` at `drmLevel=L1`, removes the ad breaks from the DASH manifest with `PlutoAds.strip` (while `pluto.ads` is on), and plays it with Media3 and a `DefaultDrmSessionManager` for Widevine (license requests carry the token). Nothing is stored: the token lives in memory for the session's life (8 hours, renewed 10 minutes early).
3. If the session, the stream, the license or the first picture fails, it tries the page's own app name at L1 (720p), then gives up: the app answers the page `page` (with the position, if it had got that far) and the held request goes ahead, so Pluto's player plays the title as before. A failure later in playback does the same from the current position.
4. When the player closes, the app answers `done`, the page closes its loading screen with Back (sent from the script: a key sent to the WebView as it shows again doesn't reach the page; it is repeated, a second apart, only while the loading screen is still there), and then the held request is cancelled (left pending, the page waited on it the next time the same title was played).
5. Picture-in-picture and bringing the player back are the shared player's (above). Should bringing it back fail, the page is answered `released` and let go.

**Resume** is the app's own (`PlayerResume`, per title, on the device): it starts from the place saved by the native player unless Pluto's keep-watching time changed since then (watched elsewhere), in which case Pluto's wins. **Next episode** uses Pluto's own `next-item.json` (same request as the page, `contentType=show`), offered with a 10-second countdown at the end of an episode.

**Pluto's progress reporting isn't kept:** the session the player uses is a second, anonymous device session, and Pluto's keep-watching time didn't move during native playback in testing (the page's own player reports it through its playout session and analytics, which the native player doesn't replicate). Rebuilding that would mean imitating Pluto's tracking calls under the page's signed-in session, which is fragile and sends more about the user, so it is left out.

### Paramount+ on phones

Paramount+'s website plays live TV on a phone, but its movies and episodes fail with "error code: 3304": Shaka Player's licence request comes back `403 {"code":190120,"message":"No keys were added to the license response. The clients' platform status (noVerification) is restricted, …"}` from Irdeto (`cbsi.live.ott.irdeto.com/widevine/getlicense`). The website's token (`player.drm` in the title's page, an entitlement JWT) is refused to every Android Widevine client: WebView's software level, and the phone's own hardware level through `MediaDrm` (tested on the ZenFone 8 at L1 and L3, same answer: Irdeto counts any Android client as "noVerification", which its policy for website tokens refuses). The Android TV app's token (`apps-api/v3.1/androidtv/irdeto-control/session-token.json`, which the TV build already uses, see `paramount.js`) is granted, at L1 too.

The apps API doesn't take the website's sign-in ("User is not logged in" with the website's cookies), so the app signs in as a TV, once (`ParamountLinkActivity`): it asks `ott/auth/code.json` for a code (with an app token `at`, made as the LG build makes it, and a device id of its own), shows Paramount+'s `/activate/androidtv/` page with the code typed into its boxes (as key presses: the page's fields read keydown), and asks `ott/auth/status.json` every 5 seconds; once the user taps Activate, the answer sets the TV sign-in's cookies (`CBS_COM`, …). Those are kept in the app's own storage (`paramount-app`), never in WebView's cookie jar, so the website's own sign-in on the same domain is untouched. The pending code survives a restart (30 minutes).

Then, when the website opens a title's page (`/shows/video/<id>/`, `/movies/video/<id>/`; `paramount-native.js` sees it at load and on the site's own `pushState` navigation, and mutes and pauses the page's player meanwhile):

1. `ParamountSource.prepare` reads that page with the website's sign-in: `player.apiMetadata` gives the title (series, season, episode, name, show id) and its own stream (`streamingUrl`: a single-Period DASH without ads, up to 1440p; the player keeps to the screen's size), and `medTime` the website's "continue watching" point.
2. `stream` asks the Android TV session token for the title (`ls_session`, the licence server, whose PlayReady path is swapped for Widevine's, and a stream of its own). With `paramount.ads` on it plays the title's own stream (no ads to cut: Google DAI only adds them to the website's and the TV app's streams); with it off, the token's.
3. The licence comes from Irdeto with `Authorization: Bearer <ls_session>`.
4. When the player closes, the page goes back from the title's page (`history.back()`, or the home page if it was opened directly).

Measured on the ZenFone 8 (Android 13, L1): Everybody Loves Raymond S1E1, 1920x1080 on `c2.qti.avc.decoder.secure`, 0 of 1,111 frames dropped; its running time 21:29, against 27:45 for the website's ad-inserted stream. **Next episode** uses `video/autoplay/next-item.json` (the TV builds' own, no sign-in needed). If the token is refused because the link was dropped, the app forgets it and says so; opening a title again links again. Anything else that stops a title from starting shows "Paramount+ didn't play this title here" with Close instead of an error code.

Not done: watch progress isn't reported to Paramount+ (as with Pluto), and live TV stays on the website.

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

The APK is written to `app/build/outputs/apk/release/`. Release builds are shrunk with R8 (code and resources; about 1.2 MB, 4.1 MB without): the app uses no reflection and no `@JavascriptInterface` (pages talk to it over WebView message listeners), Media3 and AndroidX bring their own keep rules, and [`app/proguard-rules.pro`](../app/proguard-rules.pro) has the rest. A crash's stack trace from a release build is obfuscated: `app/build/outputs/mapping/release/mapping.txt` from the same build maps it back (keep it with the release). Debug builds aren't shrunk.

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

- **Paramount+** plays in Widevine's software-secure mode in WebView (1080p on the Shield; no 4K or HDR). On phones, its website's movies and episodes don't play ("error code: 3304"): Paramount+'s license server refuses the website's licenses to every Android Widevine client, hardware-backed or not, which can't prove a verified platform. The app plays them in its own player instead, as Paramount+'s Android TV app (see [Paramount+ on phones](#paramount-on-phones)): that needs the app linked to the account once with a TV code (one more TV device on the account), relies on Paramount+ keeping its apps API and TV activation as they are, and may stop working at any time. It doesn't report watch progress to Paramount+; 4K and HDR are untested there. Sign-in, browsing and live TV stay on the website.
- **YouTube quality:** it offers the qualities the box's hardware decoders handle (up to 2160p60 on the Shield), capped at the box's current output mode (its resolution and refresh rate, as set in its display settings; 60 fps needs a 60 Hz mode). Both test boxes are on 1080p TVs, so they offer up to 1080p60; 4K output hasn't been tried since the cap. WebView draws video itself, and on a weak GPU it can't show every stream the decoder can: on the onn 4K Pro 2160p60 dropped half its frames. When a video drops more than 5% of its frames, qualities that fast are no longer offered from the next video on (for 30 days); the onn settles at 1080p60 and 2160p up to 24 fps.
- **Pluto TV** plays at up to 576p (1024x576) in its own (web) player. Pluto keeps its 720p and 1080p versions for devices with hardware-secure Widevine (L1), and WebView only offers the software level (L3); claiming L1 gets the HD versions listed, but encrypted with keys only L1 is licensed for. On TVs that do have L1, movies and episodes go to the app's own player instead (see [Pluto's native player](#plutos-native-player)): 1920x1080 on the Shield on its secure H.264 decoder, no frames dropped in 3 minutes of playback. That relies on Pluto keeping its session and stream requests as they are and accepting the Android TV app's name from this app; it may stop working at any time, and then Pluto's own player takes over again. Live channels stay in Pluto's player (576p everywhere). The native player doesn't send watch progress to Pluto, and the onn 4K Pro (and phones) haven't been tried with it.
- **HDR** hasn't been tested: both test boxes are on 1080p SDR screens. YouTube is offered HDR only when the display reports HDR10 or HLG in its current mode (less any HDR formats turned off in the TV box's settings) and a hardware decoder plays 10-bit video in that codec. The Shield can't play YouTube's HDR at all: its VP9 decoder is 8-bit only (Profile 0) and it has no AV1 decoder; its HEVC decoder does HDR10, but YouTube doesn't stream HEVC. The onn 4K Pro has 10-bit HDR VP9 and AV1. What needs an HDR TV to check: whether YouTube then lists HDR qualities (it may also ask the page whether the screen is HDR, which WebView answers itself), whether WebView, which draws video itself, sends the picture out as HDR or tone-maps it to SDR, and whether the box switches the TV to HDR. A box set to 1080p output may report no HDR even on an HDR TV. Paramount+ has no HDR in WebView (software Widevine), and Pluto TV has none.
- **Phones' DRM:** the websites' players are made to accept WebView's software Widevine (DRM) level, which they don't ask for by themselves, so streams top out at what that level is licensed for. YouTube's website picks its own qualities there (the TV-side decoder answers above are TV only).
- **Untested against real ads:** YouTube served the test devices no ads at all during testing. X's promoted-post removal follows the data X's web app receives (and the ad-blocking lists' page rules as a backup); it was checked against sample timeline data, not yet against a signed-in feed with real ads. Spotify's ad blocking needs a signed-in free account to check.
- **No notifications:** Android's WebView has no web push, so X and Bluesky only show new posts and messages while open.
- **Sign in with Google** works on phones as far as it could be tested without an account (Tubi, X and SoundCloud: Google's popup opens and takes an email; the popup's `window.opener`/`postMessage` hand-over and `window.close()` were checked end to end). Google's policy is not to allow its sign-in in apps' web views, and WebView still names itself in the user agent's client hints (`Sec-CH-UA`: "Android WebView"), so Google may refuse some accounts or later; the app then shows a message suggesting email and password (`SignInPopup.googleRefused`). Up to 0.5 the popup loaded in place of the site, with `window.opener` pointing at itself, so Google's last page handed the sign-in to nobody and stayed blank.
- Some launchers (e.g. Projectivy) cache an app's tile picture from an earlier install.

## History

The first versions ran on GeckoView (Firefox's engine) with uBlock Origin built in. That build (about 200 MB per CPU type) is kept on the [`geckoview`](https://github.com/sirkuttin/commercial-break-break/tree/geckoview) branch.
