# Commercial Break²

**Streaming apps for Android TV / Google TV that work properly with the remote, and skip the ads.**

Commercial Break² runs each streaming service's own smart-TV interface (the web app it ships to LG, Samsung and Fire TV) full-screen on Android TV. Those interfaces are built for a D-pad, so navigation feels like the official app. The app then removes their ads where it can.

![The Commercial Break² service picker](docs/screenshots/picker.png)

## Services

| Service | What you get |
|---|---|
| **Tubi** | Tubi's TV interface. Ad breaks are skipped, and the welcome screen goes straight to "Watch as Guest" (sign in any time from Tubi's menu via tubi.tv/activate). |
| **YouTube** | YouTube's real TV interface (not a re-skin). Ad data and the home page's "Sponsored" banner and tiles are removed, and sponsor segments are skipped with [SponsorBlock](https://sponsor.ajay.app). |
| **Pluto TV** | Pluto's TV interface. Ad breaks are removed from movies and episodes. Ads on live channels are part of the broadcast and stay. |
| **Paramount+** | Paramount+'s TV interface (sign in with a code at paramountplus.com). On ad-supported plans, ad breaks are removed from movies and episodes; ads on live channels stay. |

![Tubi's TV interface in Commercial Break²](docs/screenshots/tubi.png)

## Features

- **One app, one tile.** It opens a service picker. Hold **OK** (or **A** on a controller) on a service to add its own tile to the home screen.
- **Each service keeps its own window**, so you can switch from YouTube to Pluto and back without losing your place.
- **Remote:** D-pad, select, Back and media keys behave as in the official apps. Hold **Back** to return to the picker.
- **Game controllers** (e.g. the Shield controller):

  | Button | Action |
  |---|---|
  | D-pad / left stick | Move |
  | A | Select |
  | B | Back (hold: back to the picker) |
  | X, Start | Play / pause |
  | Y | Menu |
  | L1 / R1 | Rewind / fast-forward |

- **Tiny:** about 1 MB. It uses the Android System WebView already on the device, and one APK runs on both 64-bit and 32-bit ARM boxes.

## Phones and tablets

The same APK also runs on Android phones and tablets. It notices it isn't on a TV and shows each service's **website**, driven by touch, instead of its TV interface (which only responds to a remote):

- **One launcher icon per service** (Tubi CB², YouTube CB², Pluto TV CB², Paramount+ CB²); there is no picker. TVs hide these icons and keep their one tile.
- Full-screen, with no browser bars. The Back gesture goes back through the site, then closes the service. A video's full-screen button fills the screen in landscape.
- Sign-ins are kept per service.

| Service | Site | Ads |
|---|---|---|
| **YouTube** | m.youtube.com | Video ads and the feed's "Sponsored" items are removed from YouTube's data; SponsorBlock skips sponsor segments. |
| **Tubi** | tubitv.com (desktop version, its margins narrowed to fit a phone: the mobile site only offers "Play in the App") | Tubi's ad server is blocked, as on TV: movies start without a pre-roll and play on with no breaks. |
| **Pluto TV** | pluto.tv (desktop version: the mobile site covers the page with "Download App") | Ad breaks are removed from movies and episodes, as on TV, which then show their real running time. The ad picture shown over a paused movie is blocked. Live channels keep their ads. |
| **Paramount+** | paramountplus.com (desktop version: the mobile site sends phones to Google Play) | **Live channels only.** Sign-in, browsing and live TV work (full-screen, 1080p). Movies and episodes don't play ("error code: 3304"): Paramount+'s license server refuses its website's licenses to Android's Widevine, which can't prove a verified platform. On-demand ads therefore not worked out; live channels keep their ads. |

Links to app stores and to other apps are ignored, so a service never hands you over to its official app or to Google Play.

Tested on a vivo phone (Android 17): YouTube, Tubi, Pluto TV's live channels and movies, and Paramount+'s live channels play. The sites' players are made to accept WebView's software Widevine (DRM) level, which they don't ask for by themselves (Pluto TV failed with "Error Code: 3304" before), so streams top out at what that level is licensed for.

## Install

Commercial Break² is sideload-only (Google Play doesn't allow ad-blocking apps).

1. Download the APK from the [latest release](https://github.com/sirkuttin/commercial-break-break/releases/latest).
2. Install it with ADB:

   ```
   adb install -r commercial-break-break-<version>.apk
   ```

   or copy it to the TV and open it with a file manager (allow installing from unknown sources).

Tested on an NVIDIA Shield TV (2017, Android 11) and an onn 4K Pro (Google TV, Android 14).

## How it works

- **[`Service.kt`](app/src/main/java/com/commercialbreakbreak/app/Service.kt)** lists the services: the address of each one's TV web app, the user agent it needs, which key it treats as Back, and per-service key and script settings, plus each one's website for phones.
- **[`Device.kt`](app/src/main/java/com/commercialbreakbreak/app/Device.kt)** tells a TV from a phone or tablet (the system's TV mode or the TV "leanback" feature). **[`PhoneScreen.kt`](app/src/main/java/com/commercialbreakbreak/app/PhoneScreen.kt)** is the phone side of a service: the site's user agent, the system bars, Back, and full-screen video. Phone icons are drawn with `tools/icon.ps1`.
- **[`ServiceActivity.kt`](app/src/main/java/com/commercialbreakbreak/app/ServiceActivity.kt)** shows a service full-screen in a WebView, translates the remote's Back button and other keys into what that TV app expects, and grants only Widevine (DRM) to pages.
- **[`Requests.kt`](app/src/main/java/com/commercialbreakbreak/app/Requests.kt)** blocks ad requests (e.g. Tubi's ad server, which makes Tubi skip the break). **[`PlutoAds.kt`](app/src/main/java/com/commercialbreakbreak/app/PlutoAds.kt)** rewrites Pluto's on-demand video playlists to keep only the programme itself.
- **[`assets/page/`](app/src/main/assets/page)** holds scripts added to each service's pages: Tubi's guest skip, YouTube ad-data removal and SponsorBlock, Paramount+'s Widevine setup and ad removal, and layout fixes.
- **[`Gamepad.kt`](app/src/main/java/com/commercialbreakbreak/app/Gamepad.kt)** turns controller buttons and sticks into remote keys. **[`PickerActivity.kt`](app/src/main/java/com/commercialbreakbreak/app/PickerActivity.kt)** is the service picker.

### Adding a service

Find the service's hosted TV web app (often an `ott-…`, `tv.…` or `<platform>.…` address that serves a TV interface to a TV user agent), add it to `Service.kt`, add a tile activity in `Tiles.kt` and `AndroidManifest.xml`, and draw its tile with `tools/banner.ps1`. Then work out how its ads are delivered: separate ad requests can be blocked, while ads stitched into the video stream need playlist rewriting (like Pluto's) or can't be removed.

## Build

Requirements: JDK 17 or newer and the Android SDK (platform 37).

```
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`.

## Limitations

- Paramount+ plays in Widevine's software-secure mode in WebView (1080p on the Shield; no 4K or HDR).
- YouTube's ad removal hasn't yet been seen against a real ad: YouTube served the test devices no ads at all during testing.
- Some launchers (e.g. Projectivy) cache an app's tile picture from an earlier install.
- Release APKs are currently signed with a development key; a future release may need an uninstall first.
- Blocking ads may be against these services' terms of use. Personal use, at your own risk.

## History

The first versions ran on GeckoView (Firefox's engine) with uBlock Origin built in. That build (about 200 MB per CPU type) is kept on the [`geckoview`](https://github.com/sirkuttin/commercial-break-break/tree/geckoview) branch.

## Credits

- [SponsorBlock](https://sponsor.ajay.app) for its community database of sponsor segments.
- [youtube-webos](https://github.com/webosbrew/youtube-webos) and [TizenTube](https://github.com/reisxd/TizenTube), whose approach to removing ads from YouTube's TV interface this follows (no code copied).

## License

Public domain, under [The Unlicense](LICENSE).
