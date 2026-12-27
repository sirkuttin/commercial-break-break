# Commercial Break²

**Streaming apps for Android TV / Google TV that skip the ads and take up a lot less device space while doing it.**

On a TV, Commercial Break² runs each streaming service's own smart-TV web interface (the one it makes for LG, Samsung and Fire TV) full-screen, so the remote works just like in the official app. On a phone or tablet it shows each service's website instead. Either way, it removes the ads where it can and makes a few things better. Every change can be turned off, and the app updates itself.

### [📖 Read the guide, with screenshots →](docs/guide.md)

![The Commercial Break² picker on a TV: Tubi, YouTube, Pluto TV and Paramount+](docs/screenshots/picker.png)

| <img src="docs/screenshots/tv-choose-services.png" alt="Choosing services on a TV" width="300"> | <img src="docs/screenshots/tv-guide-xbox.png" alt="The controller guide over a paused video" width="220"> | <img src="docs/screenshots/tv-settings.png" alt="The Settings screen on a TV" width="300"> | <img src="docs/screenshots/phone-choose-services.png" alt="Choosing services on a phone" width="140"> |
|:---:|:---:|:---:|:---:|
| [Choose your services](docs/guide.md#first-run-choosing-your-services) | [Controller guide](docs/guide.md#with-a-game-controller) | [Settings](docs/guide.md#settings) | [On a phone](docs/guide.md#on-a-phone-or-tablet) |

## Highlights

- **The real TV apps, with your remote.** No re-skins: YouTube, Tubi, Pluto TV and Paramount+ as they look on a smart TV.
- **Fewer ads.** Ad breaks are skipped on Tubi and cut from Pluto TV and Paramount+ movies and episodes; YouTube's video ads and "Sponsored" tiles are removed.
- **Better pictures where the box allows.** On TV boxes with hardware copy protection, Pluto TV's and Paramount+'s movies and episodes play in the app's own player: Pluto's in HD instead of 576p, Paramount+'s with HDR on HDR TVs, both with picture-in-picture.
- **YouTube, better.** [SponsorBlock](https://sponsor.ajay.app) skips sponsor segments, chapters open in one press, and quality never goes above what your screen can show.
- **Game controllers welcome.** A small prompt and a full guide show what each button does, drawn as your controller (Xbox, PlayStation or Nintendo). A Controller settings screen turns the prompt off or picks the button style.
- **Only the services you use.** Pick them on first run; add a home-screen tile for each.
- **Phones too.** The same services plus SoundCloud, Spotify, YouTube Music, X and Bluesky, with background play for video and music.
- **You're in charge.** Every change is a [setting](docs/guide.md#settings) you can switch off.
- **Small and self-updating.** About 1.6 MB, one APK for every device. New versions install from inside the app.
- **Report a problem in two presses.** A report of what went wrong, with nothing personal in it, that you read in full before anything is sent (see [Reporting problems](#reporting-problems)).

## Services

| Service | TV | Phone / tablet | What you get |
|---|:---:|:---:|---|
| **YouTube** | ✓ | ✓ | No video ads or "Sponsored" items, SponsorBlock, chapters in one press, background play on phones |
| **Tubi** | ✓ | ✓ | No ad breaks; starts as a guest on TV; intros and recaps skipped |
| **Pluto TV** | ✓ | ✓ | No ad breaks in movies and episodes (live channels keep theirs); on TVs with hardware copy protection, movies and episodes in up to 1080p in the app's own player, with picture-in-picture; background play on phones |
| **Paramount+** | ✓ | ✓ | No ad breaks in movies and episodes on ad-supported plans; intros and recaps skipped on TV; on TVs with hardware copy protection, movies and episodes in the app's own player, with picture-in-picture and HDR and 4K where the TV and your plan allow; on phones, movies and episodes play in the app's own player (the website can't play them there), linked to your account once like a TV, with picture-in-picture, background play and a media notification |
| **Prime Video** | ✓ | ✓ | No ad breaks and no pause ads; up to 1080p on TV; buttons that cost money ask for a second OK on TV. Amazon has no TV web app for browsers, so TVs show the desktop website, moved around with the remote |
| **SoundCloud** | | ✓ | No audio ads, background play |
| **Spotify** | | ✓ | Background play; ad blocking is an opt-in mod (Spotify may close accounts that block ads) |
| **YouTube Music** | | ✓ | No ads, background play |
| **X** | | ✓ | No promoted posts, accounts or trends |
| **Bluesky** | | ✓ | Full screen with its own icon (Bluesky has no ads) |

Each service in detail: [on a TV](docs/guide.md#what-changes-in-each-service) and [on a phone](docs/guide.md#what-each-website-gets).

## Install

Commercial Break² is sideload-only (Google Play doesn't allow ad-blocking apps).

1. Download `commercial-break-break-<version>.apk` from the [latest release](https://github.com/sirkuttin/commercial-break-break/releases/latest).
2. Install it with ADB:

   ```
   adb install -r commercial-break-break-<version>.apk
   ```

   or copy it to the TV or phone and open it with a file manager (allow installing from unknown sources). Installing over an earlier version keeps your sign-ins and settings.
3. **From then on it updates itself.** When a new version is out you'll see an "Update available" bar; the first time, Android asks you once to allow **Install unknown apps** for Commercial Break². Versions before 0.5 can't update themselves, so install 0.5 or later by hand once. More in [Updates](docs/guide.md#updates).

On a TV the app then asks which services you use; on a phone, the first service you open (or the **Commercial Break²** icon, home of every service's Settings) does.

Tested on an NVIDIA Shield TV (2017, Android 11), an onn 4K Pro (Google TV, Android 14), a vivo V2509A (Android 17), an ASUS ZenFone 8 (Android 13) and an ASUS ZenFone 10 (Android 15).

## Limitations

- **Pluto TV** plays at up to 576p in its own player, and **Paramount+** at up to 1080p with no 4K or HDR: an app's web view only gets the software level of their copy protection. On TV boxes with hardware copy protection (Widevine L1, e.g. the Shield and the onn 4K Pro), their movies and episodes play in the app's own player instead: Pluto's in up to 1080p, Paramount+'s in up to 1080p on the test TVs and with HDR10 or Dolby Vision, and 4K where the TV, the box and your Paramount+ plan allow (not seen: the test TVs are 1080p SDR, and the test account's Essential plan got no 4K key). Both tell the service where you stopped, as its own player does, so its "Continue watching" stays up to date. Paramount+'s needs the TV's HDMI copy protection (HDCP) to be on, and either service could stop it working at any time; the service's own player then plays the title as before.
- **Paramount+ on phones:** the website can't play movies and episodes on Android, so the app plays them in its own player, as Paramount+'s Android TV app. That needs the app linked to your account once with a TV code (it counts as one more TV device on your account), and Paramount+ could stop it working at any time. Live TV stays on the website.
- **Live TV ads stay** on Pluto TV and Paramount+: they're part of the broadcast.
- **HDR is untested** (no HDR TV on the test boxes).
- **Phones get no push notifications** from these sites. **"Sign in with Google"** works, but Google may refuse some sign-ins inside apps; the app then says so, and email and password always work.
- Some launchers (e.g. Projectivy) keep showing an old tile picture after an update.
- Blocking ads may be against these services' terms of use. Personal use, at your own risk.

The technical details are in [Limitations in detail](docs/development.md#limitations-in-detail).

## Reporting problems

**Report a problem** (below the TV picker's services, in the controller guide, or in the phone's Commercial Break² hub) sends the developer a report as a GitHub issue. After a crash the app offers it once on the next launch.

**Privacy:** GitHub issues are public, so a report holds nothing personal. It has what you type; the app's version, the device model, Android and WebView versions, copy protection and screen; which services and settings are on; and the app's own log of the last 30 minutes, kept on the device only. Names, e-mail addresses, the titles you watch, sign-ins, tokens, cookies, ids and web addresses' details are taken out of each line before it is even written. You see the exact text before sending, and nothing is ever sent without your **Send**. More in the guide's [Reporting a problem](docs/guide.md#reporting-a-problem).

## For developers

This repo holds two separate Android apps, each its own Gradle project: Commercial Break² (the root) and [Commercial Break Launcher](launcher/README.md), a home screen for Android TV (`launcher/`; run its `gradlew` and tools from that folder).

How it works, adding a mod or a service, building, signing and releasing: see **[docs/development.md](docs/development.md)**.

## Credits

- [SponsorBlock](https://sponsor.ajay.app) for its community database of sponsor segments.
- [youtube-webos](https://github.com/webosbrew/youtube-webos) and [TizenTube](https://github.com/reisxd/TizenTube), whose approach to removing ads from YouTube's TV interface this follows (no code copied).

## License

Public domain, under [The Unlicense](LICENSE).
