# QA tools

Scripts for testing the app on real devices over adb: the ones the QA runs used, plus a virtual game controller. Use them with the [smoke checklist](../../docs/smoke-checklist.md). Nothing here is part of the app or its build, and no binaries are committed: build the controller as below.

Requirements: adb (from the Android SDK's platform-tools), Git Bash for the `.sh` scripts on Windows, PowerShell 7 for the `.ps1` ones, and Go 1.23 or later for the controller. The scripts find adb on `PATH`, else in the Android SDK (`%LOCALAPPDATA%\Android\Sdk\platform-tools`); set `ADB` to use another.

The test devices have short names (`shield`, `onn`, `zen8`, `pixel`, set in `dev.sh` and `adb.ps1`); any adb serial works instead. The scripts work on the app's package, `com.commercialbreakbreak.app` (release and debug builds share it; another one can be set with `P=` or `PKG=` for the `.sh` scripts, `-Package` for the `.ps1` ones). Never clear or uninstall the app on a device someone is signed in on: test a build there by installing a release-signed APK over it (`adb install -r`). `choose.ps1` and `webview-js.ps1` need a debuggable build (`run-as` and WebView DevTools only work in one), so use them on a spare device or one without sign-ins to lose.

**Device locks.** Several sessions share the test devices. Before using one, look in the shared lock folder, `C:\Users\sirku\device-locks\` (`~/device-locks`, or `QA_LOCKS`), for its lock file: `shield.lock`, `onn.lock`, `zen8.lock`, `zen10.lock` or `pixel.lock`. If it is there, someone else has the device. Take it with `QA_LOCK_OWNER="<you>" D=onn tools/qa/dev.sh lock "<you> (<what you test>)"`, which writes the file, and give it back with `unlock`, which deletes it only if it is yours. `dev.sh` and the `.ps1` scripts refuse a named device whose lock isn't yours (`QA_LOCK_OWNER` is the text your lock file starts with); a raw adb serial isn't checked.

## Which build to test

- **Over the installed app** (most testing): a debug or release build installed with `adb install -r`. It is the same app (`com.commercialbreakbreak.app`) and keeps the sign-ins, when signed with the same key. The scripts' default package.
- **As a new user**: the `newUser` build (`./gradlew assembleNewUser`), a separate app, `com.commercialbreakbreak.app.test` ("CB² test"), installed next to the real one with nothing signed in: for the first run, choosing services, linking and permissions. Set `P=com.commercialbreakbreak.app.test` (device scripts), `PKG=` (`dev.sh`) or `-Package com.commercialbreakbreak.app.test` (`.ps1`). It is debuggable, so `choose.ps1` and `webview-js.ps1` work on it without touching the real app. `adb shell pm clear com.commercialbreakbreak.app.test` starts it over as new.

See [Testing on a device](../../docs/development.md#testing-on-a-device).

## The virtual controller (`vpad/`)

A real controller's D-pad reaches Android as joystick motion (a HAT), not as key events, and `adb shell input` can only send keys: the picker freeze in 0.8 (QA ONN-3) only showed with motion. `vpad` makes a virtual game controller on the device through Linux uinput, which adb's shell user may open, so tests send what a real pad sends: HAT D-pad, sticks (with optional drift) and buttons. By default it is a clone of the Shield's own pad ("NVIDIA Controller v01.04", Bluetooth, 0955:7214); other pads by their names and ids:

| Pad | `-name` | `-vendor` | `-product` |
|---|---|---|---|
| Shield (default) | `NVIDIA Controller v01.04` | `0x0955` | `0x7214` |
| Xbox Wireless | `Xbox Wireless Controller` | `0x045e` | `0x0b13` |
| DualSense | `DualSense Wireless Controller` | `0x054c` | `0x0ce6` |
| Switch Pro | `Pro Controller` | `0x057e` | `0x2009` |

Build it for the device's ABI (the Shield and phones are arm64, the onn 4K Pro is 32-bit ARM):

```
cd tools/qa/vpad
GOOS=linux GOARCH=arm64 go build -o vpad-arm64 .
GOOS=linux GOARCH=arm GOARM=7 go build -o vpad-arm .
```

(In PowerShell: `$env:GOOS='linux'; $env:GOARCH='arm64'; go build -o vpad-arm64 .`, then `$env:GOARCH='arm'; $env:GOARM='7'; go build -o vpad-arm .`.) The binaries are git-ignored. `dev.sh push` copies the right one to `/data/local/tmp/vpad`.

Commands, one per line (on its stdin, or appended to the file given with `-file`):

| Command | Does |
|---|---|
| `hat L\|R\|U\|D [ms]` | the D-pad, held `ms` (120) |
| `stick L\|R\|U\|D [ms]` | the left stick, ramped out, held `ms` (150) and back |
| `btn CODE [ms]` | a button (Linux key code), held `ms` (80): 304 A, 305 B, 307 X, 308 Y, 310 L1, 311 R1, 314 Select, 315 Start, 316 Home/guide, 317 L3, 318 R3, 172 Home, 158 Back |
| `drift on\|off` | small stick movements every 50 ms, as a worn stick sends |
| `w ms` | wait |
| `e TYPE CODE VALUE`, `s` | a raw event, a sync |
| `q` | remove the controller and quit |

```
D=onn tools/qa/dev.sh push
D=onn tools/qa/dev.sh pad                                      # a Shield pad
D=onn tools/qa/dev.sh pad "Xbox Wireless Controller" 0x045e 0x0b13
D=onn tools/qa/dev.sh p "hat R" "hat D" "btn 304"           # right, down, A
D=onn tools/qa/dev.sh padstop
```

## Host scripts

| Script | What it does | Example |
|---|---|---|
| `dev.sh` | One device by name: shell, screenshot (to `qa-out/`), the texts on screen with their bounds (`ui`), the focused view, remote keys, and the virtual controller (`push`, `pad`, `p`, `padstop`). `tools/qa/dev.sh` alone lists its commands. | `D=zen tools/qa/dev.sh shot hub` |
| `focus.ps1` | The focused view on screen and its bounds (uiautomator). | `tools/qa/focus.ps1 onn` |
| `picker-test.ps1` | The TV picker's D-pad map: for each tile, where Down goes and whether Up comes back (QA PK, the 0.8.1 "Down from a tile" fix). | `tools/qa/picker-test.ps1 onn` |
| `choose.ps1` | Sets the picker's chosen services in a debug build's preferences (`run-as`), with `backup` and `restore`. | `tools/qa/choose.ps1 shield youtube,pluto` |
| `webview-js.ps1` | Runs JavaScript in a service's page through WebView DevTools (debug builds only) and prints the result; without `-Expression` it lists the pages. | `tools/qa/webview-js.ps1 shield -Expression '@tools/qa/probe-testids.js'` |
| `probe-testids.js` | For `webview-js.ps1`: the page's shown elements with a `data-testid` (how `pluto-welcome.js` finds Pluto's buttons) and the focused one. | |
| `paint.ps1` | Paints grey boxes over a screenshot, in place, to hide account names before sharing it. | `tools/qa/paint.ps1 qa-out\zen-hub.png "40,120,300,60"` |
| `sheet.ps1` | A contact sheet of every screenshot in a folder. | `tools/qa/sheet.ps1 qa-out qa-out\sheet.png` |

## Device scripts (`device/`)

Run on the device after `dev.sh push`, from `/data/local/tmp` (`D=onn tools/qa/dev.sh sh "sh /data/local/tmp/fz.sh YouTubeCB2 key 1"`). `P=<package> sh ...` runs them on another package.

| Script | What it does | Run |
|---|---|---|
| `fz.sh` | Picker freeze probe (QA PK-8): service, Home (or hold Back), picker, then Right, Left, Right at once; prints the focus after each and Android's "no window focus" count. Repeat 15+ times per service. | `sh fz.sh YouTubeCB2 key 1 [home\|fresh\|holdback]` |
| `pk.sh` | One picker run with the virtual controller: HAT and stick moves, printing the focused tile's position after each (a repeated position is a dropped input, a skipped one a double move). | `sh pk.sh run1 [home\|direct\|real]` |
| `mv.sh` | Sends controller commands one by one and prints the picker's focused view after each. | `sh mv.sh "hat R" "stick L"` |
| `prompt.sh` | The controller's corner prompt (QA GC-4): optionally one controller command, then waits for the prompt and screenshots it (`/data/local/tmp/prompt.png`). | `sh prompt.sh 20 "btn 304"` |
| `bg.sh` | Background play on a phone (QA BG-1, BG-2): Home, then screen off, reading the media session and notification each time. | `sh bg.sh youtube` |
| `yt.sh` | YouTube's cold start on a TV: a screenshot every 1.5 s and the CB2 log lines, to see how long the signed-in home takes. | `sh yt.sh` |

Logs worth filtering on: `adb logcat -s CB2:* CB2Console:* CB2hints:* CB2picker:* CB2player:* CB2Update:*`, and for focus cases `dumpsys window | grep -E "mCurrentFocus|mFocusedApp"`.
