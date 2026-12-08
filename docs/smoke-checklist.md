# Smoke checklist before a release

**First, the scripted check:** `tools/qa/precheck.ps1` (which `tools/release.ps1` runs first) does the tests, the release build and its signature, and opens every service on the onn, the Pixel and the ZenFone 10 at once, in about 10 minutes (see [`tools/qa`](../tools/qa/README.md#the-pre-release-check-precheckps1)). This checklist is the **manual fallback** for when the script can't run, and the list of what it doesn't cover: playback and ads, the controller, Back gestures, background play and the sleep timer, and the update itself. Before a release, do by hand (or write as targeted steps, `-Targeted`) the parts of it that the release's changes touch, not all of it.

About 15 minutes per device, on the release candidate (`tools/release.ps1` builds and checks it), before it is published. Run it on the **Shield** (arm64, Android 11), the **onn 4K Pro** (32-bit, Google TV 14) and **one Android 16 or later phone** (the Pixel 6a); the ZenFone 8 (Android 13) when there is time. It is the P1 cases of the full QA test plan, plus the places earlier releases broke: Back on Android 16+, the picker freezing after a real controller's D-pad, the 480p cap on the onn, the sleep timer missing a detached player, and the update itself.

Rules for every run: never sign out, never pick "Watch as guest" on YouTube, never clear data or uninstall the release app on a device someone is signed in on; keep signed-in playback under a minute; prefer Pluto TV and Tubi for playing. Install the release candidate over the release (`adb install -r`), which keeps the sign-ins: it is signed with the same key. A debug build is the same app signed with another key, so it can't be installed over a signed-in release without uninstalling it first: don't use one on such a device.

Take each device's lock first (`C:\Users\sirku\device-locks\<device>.lock`, see [`tools/qa`](../tools/qa/README.md)), skip a device someone else holds, and delete only your own lock afterwards.

Tools: [`tools/qa`](../tools/qa/README.md) (screenshots, the texts on screen, the virtual controller). Keep a screenshot of anything that fails, and the log: `adb logcat -s CB2:* CB2Console:* CB2hints:* CB2picker:* CB2player:* CB2Update:*`.

Before the devices: `./gradlew testDebugUnitTest` and `node tools/test-pages.mjs` pass (the release script runs both).

## Update (1 min)

- [ ] With the previous release installed, open the app: the **Update available** bar shows (picker top on a TV, the hub on a phone). **Update** downloads with progress, checks and installs; the app opens again with its sign-ins and settings. (First time on a device: "Install unknown apps", then **Update** again.)
- [ ] Open a service: still signed in.

The release app only updates from the published release, so until the candidate is published install it with `adb install -r` and do this step on one device right after publishing. The update screens themselves can be tried earlier with a debug build pointed at a local server (`UpdateActivity.kt`), on a spare device.

## TV: Shield and onn (about 15 min each)

**Picker and switching (4 min)**

- [ ] The CB² tile opens the picker on the service opened last, showing only the chosen services.
- [ ] OK opens a service; hold **Back** returns to the picker; open another. Do it through YouTube, Pluto TV, Tubi and Paramount+ and back to YouTube: each keeps its place, no reload.
- [ ] **The picker answers at once on return** (the 0.8 freeze): in YouTube press Home, choose the CB² tile, and press Right, Left, Right within half a second, with the remote and then with a controller's D-pad. Five times. With no real controller, the virtual one (`tools/qa/device/fz.sh` for the remote, `pk.sh` for the controller).
- [ ] Down from a tile goes to the button under it; Up comes back to the same tile (`tools/qa/picker-test.ps1`).
- [ ] Hold **OK** on a tile: the sheet (Settings, Add tile, Cancel) opens and releasing doesn't pick its first item; Back closes it.

**Each service (6 min)**

- [ ] **YouTube:** opens signed in on the user's own profile (the profile picker, never guest); play a video 30 s: no ad before it; Back goes back in YouTube.
- [ ] **Pluto TV:** opens without the welcome screen ("Not Now" is pressed for you); play a movie 30 s: on the Shield and onn it opens in the **HD player**, badge **HD 1080p** (on the onn: not 480p; check the badge and `CB2player` log), no ad break at its first break; Back closes it to the title's page.
- [ ] **Tubi:** play a movie 30 s: starts without an ad; Back.
- [ ] **Paramount+:** play an episode under a minute: opens in the app's player (TV boxes with hardware Widevine), no ad break; **Home** puts it in picture-in-picture; open Paramount+ CB² again: full screen; Back closes it to the title's page.
- [ ] Live TV in Pluto plays in Pluto's own player.
- [ ] **Remote, each service as itself:** the same remote button means the same intent in every service, and the service answers it as it does itself: in a playing Tubi video Left and Right seek as Tubi does, Up shows the controls, Volume only changes the system volume; Back at the top of Tubi, Pluto TV and Paramount+ leaves to the picker in one press (no 'exit?' question). Each of Stop, Next, Previous and Play/pause pressed once leaves the TV's CPU normal (no key loop; `adb logcat` shows at most two `MediaSessionService ... Sending KeyEvent` lines per press). In the HD player Back hides the controls first, then closes.

**Controller (3 min)**

- [ ] A selects, B goes back (hold B: the picker), X play/pause, L1 R1 seek, Y menu, in a service and in the HD player.
- [ ] Hold **Start** (or press **Select**): the guide opens; **A** on **CB² settings** opens the service's Settings.
- [ ] The D-pad never moves two steps at once in the picker and in Settings (the HAT and key together).
- [ ] On the Shield, once with another pad's ids (`tools/qa/dev.sh pad "Xbox Wireless Controller" 0x045e 0x0b13`): the guide shows that pad's buttons.

**Settings (2 min)**

- [ ] A service's Settings opens (hold OK in the picker, hold Menu, the guide); Up and Down move, OK toggles, Back leaves; changing one shows "Settings applied" back in the service.
- [ ] **Check for updates** in the picker says the app is up to date (or offers the update).

## Phone: Android 16+ (Pixel 6a), and the ZenFone 8 (about 15 min)

**Hub, icons and shortcuts (4 min)**

- [ ] The **Commercial Break²** icon opens the hub: your services, Settings, Services, Check for updates, the version.
- [ ] Long-press the CB² icon: **Commercial Break² settings** opens the hub. Long-press a service icon in the app list: **Settings**, **Services** and **Check for updates** each open.
- [ ] **Services:** each service says whether it is on your home screen. Tap a service that is off: its icon comes back and "Add to home screen?" is asked; cancel it: a message says it wasn't added and its row keeps **Add to home screen**.
- [ ] Remove a service's shortcut from the home screen, open **Services** again: within a few seconds it says **Not on your home screen**; **Add to home screen** puts it back. Turn a service off: its icon goes from the app list (and the home screen, on most launchers).

**Each service (6 min)**

- [ ] **YouTube:** signed in, no "Open App" or Premium offer, a video plays without an ad; full screen goes landscape.
- [ ] **Back** (gesture and button) goes back in the site, then closes the service (on Android 16+ too: the predictive Back fix).
- [ ] **Pluto TV, Tubi:** a title plays 30 s, no ad break.
- [ ] **Paramount+:** a title opens in the app's player (linked as a TV, don't link again), plays under a minute, Back to the website.
- [ ] One music service (SoundCloud or YouTube Music) plays a track with no audio ad. X: no "Ad" posts in the timeline.
- [ ] Each service opened again from its icon is where you left it, still signed in.

**Background play and sleep timer (4 min)**

- [ ] YouTube: Home while a video plays: the sound goes on, with a media notification (title, channel, picture, play/pause, next, seek). Screen off: it plays on. Tap the notification: back to the video. (`tools/qa/device/bg.sh`)
- [ ] SoundCloud: the same with a track.
- [ ] **Sleep timer** at its shortest in a music service with a track playing and the app in the background: it stops the sound when it goes off, and nothing starts by itself afterwards.

**Settings (1 min)**

- [ ] A service's Settings (hub, or the icon's long-press): toggling a setting and returning to the service applies it.

## After the run

- [ ] Every box ticked on the Shield, the onn and the Android 16+ phone. Anything that failed is a reason not to publish; anything left out (a device not available, a case not run) goes in the release notes' testing line.
- [ ] The devices are left with the release (the candidate, or the release they had): no debug build, nothing uninstalled or cleared.
