# Trial: the Home button on Google TV (onn 4K Pro, Android 14)

What this tries: the accessibility service in `HomeButtonService.kt`, described in [the research](home-button.md). The emulators' answers come first, then the onn's. The blanks further down are still to be tried.

## What the onn 4K Pro showed (2026-12-27)

Build URO4.260304.092, Android 14, debug launcher 0.9.0 installed by adb, a virtual remote (`uinput`). **The real remote's buttons haven't been tried.** Google's home screen, normally off on this TV, was on for the trial.

- **Without the service** Home opens Google's screen (its HOME priority is 2, ours 0).
- **Switching it on (1):** the panel's "Open the setting" reaches the accessibility screen and the launcher is listed under Services. Android warns it "can collect all of the text you type, except passwords". With the restriction simulated (`appops set ... ACCESS_RESTRICTED_SETTINGS ignore`), OK on the switch does nothing and **the TV says nothing** (2 of 2); back in the launcher the panel explains it and shows the command. With `allow` the switch turns on. Not tried: a launcher really installed without adb.
- **Key filter (3):** every press worked: singles, and eight quick ones. Ours resumed 9 to 80 ms after the button was released.
- **Window watching alone (3):** five of five single presses and eight quick ones ended on ours; Google's class name is `com.google.android.apps.tv.launcherx.home.HomeActivity`, recognized. Ours resumed about 0.5 to 1 s after the release, so Google's screen can show for a moment. No 5 s delay.
- **Home during a video:** the corner window appears and stays, with the key filter (Tubi) and with window watching alone (YouTube).
- **Double-press Home (4)** opens the TV's own controls for the corner window. The key filter takes both presses, so they don't open; our Now playing row has Pause and Close instead.
- **Held Home (4)** opens TV settings. Sleep and wake (5) returns to the screen that was in front, and Home still works.
- **Switched off (6):** Home opens Google's screen again.
- **Not tried:** the real remote (Home, held Home, the Netflix and other app buttons, Assistant), a restart, a night, an install without adb, an update by the launcher itself.


## What the emulators showed (2026-12-26)

Android TV 11, Google TV 14 and Google TV 16 (WebView 143), all at 1080p. The remote was a virtual one (`uinput`; `adb shell input keyevent HOME` goes around the key filter, so it says nothing about it). On Google TV 16 that tool's first press looks 900 ms longer than it was: send a few.

- **Choosing the home app does nothing where Google's home screen has a higher priority.** `tvlauncher` (Android TV 11) and `launcherx` (14) declare HOME with priority 2, and an ordinary app can't go above 0. Android asks, accepts the answer, and still opens Google's. The launcher now checks the priorities (`SetupRules.choiceCounts`) and doesn't ask where it wouldn't count.
- **The service** is listed on 14 under Settings > Accessibility > Services and can be switched on there. Android's warning says it can collect what you type; the setup panel says so first. It stays on after a restart and an update. On 11 the accessibility screen an app can open is an empty stub, so the panel gives directions instead.
- **Key filter:** on 14, Google's screen never showed, ours came 95 to 155 ms after the press, and eight quick presses all worked. On 16, five of five. A held Home opens TV settings.
- **Window watching alone (14):** four of four single presses, 125 to 245 ms after asking; eight quick presses end on ours.
- **Not answered here:** whether Android refuses the switch when the launcher wasn't installed by adb (question 1), the flash as the eye sees it, the onn's own buttons, and how the onn holds up overnight.

## Before

- Take the device lock (`C:\Users\sirkuttin\device-locks\onn.lock`, see CLAUDE.md) and delete it afterwards.
- Use a **debug** build (`./gradlew assembleDebug`): only it can switch the two methods off one at a time.
- The TV's build in the first trial: URO4.260304.092
- In one terminal, keep the log running:

```bash
adb -s 192.168.12.169:5555 logcat -v time -s HomeButton ActivityTaskManager
```

Commands used below (each with `adb -s 192.168.12.169:5555 shell`):

| To | Command |
|---|---|
| open the setup panel | `am start -n com.commercialbreakbreak.launcher/.HomeButtonDebugActivity` |
| key filter only | `am start -n com.commercialbreakbreak.launcher/.HomeButtonDebugActivity --es key on --es window off` |
| window watching only | `am start -n com.commercialbreakbreak.launcher/.HomeButtonDebugActivity --es key off --es window on` |
| both (normal) | `am start -n com.commercialbreakbreak.launcher/.HomeButtonDebugActivity --es key on --es window on` |
| see whether Android restricts it | `appops get com.commercialbreakbreak.launcher ACCESS_RESTRICTED_SETTINGS` |
| see who installed it | `dumpsys package com.commercialbreakbreak.launcher \| grep -iE "installer\|packageSource"` |

## 1. Can it be switched on without a computer?

Installing with `adb install` doesn't count: Android doesn't restrict those. Uninstall, then install the APK the way a user would, from a file manager or the Downloader app. The launcher has no menu item for this yet: open the setup panel with the table's first command and choose Open the setting (this checks Android's restriction; also note whether the switch can be found by hand in the TV's Settings > Accessibility, as a user without a computer would).

- Is there an accessibility screen, and is the launcher listed on it? ______
- Does the switch turn on? If not, what exactly does the TV say? ______
- If refused: does any TV menu allow it (Settings > Apps > the launcher > "Allow restricted settings")? ______
- If refused and no menu: run `appops set com.commercialbreakbreak.launcher ACCESS_RESTRICTED_SETTINGS allow`, then try again. Does it turn on? ______
- Back in the launcher after each try: did the right panel show ("It's on" / "still off", with the command)? ______

## 2. Does the way it was installed matter?

Uninstall, then have another app install it through a `PackageInstaller` session (for example Obtainium or SAI; note the installer and `packageSource` from the table's command).

- Which installer, and what did `dumpsys` say? ______
- Does the switch turn on with no restriction? ______
- With it on, update the launcher by its own update (docs/development.md, "Testing without a release", `-PtestVersion=0.9.1 -PtestVersionCode=3`). Is the switch still on, and does Home still work without touching it? ______
- The same after `adb install -r` of a newer build: ______

## 3. Does each method work, and how long is the flash?

For each, press Home ten times from: Netflix playing, YouTube playing, TV settings, the launcher itself. A screen recording (or a phone filming the TV at 60 fps) shows the flash as the eye sees it; the log gives the times (the number starting each `HomeButton` line is milliseconds since boot).

- Key filter only: from `Home key up` to `our home screen resumed`.
- Window watching only: from `window … the home screen` to `our home screen resumed`.

| | Key filter | Window watching |
|---|---|---|
| Does `Home key down` appear at all? | | (not used) |
| Does Google's screen show, and for how long | | |
| Log times (ms), typical and worst | | |
| From Netflix / YouTube / settings / launcher | | |
| Times out of 10 it failed | | |

- Window watching: what class name does the log give for Google's home screen, and is it marked `the home screen`? (If it says `left alone`, this method does nothing: note the name.) ______
- Window watching: is the first Home press after several seconds delayed by about 5 s? (Android holds back app starts after Home.) ______

## 4. Is anything else broken?

With both methods on:

- Other remote buttons: Netflix, YouTube, any other app buttons. ______
- Back, arrows, OK, volume, mic / Assistant, input button. ______
- Held Home: we open TV settings (the key filter takes Google's own held-Home screen away). What did held Home do before, and is that a loss? ______
- Google's dashboard, inputs, profile switching, notifications, screensaver: does any of them get pushed aside? (Look for `left alone` lines.) ______
- Press Home quickly eight times: any loop or flicker? With window watching only, does the log say it's `leaving it alone for a while` (15 s after six in a row), and does it come back afterwards? ______
- Does the TV feel slower? ______

## 5. Restart, sleep, wake

- Restart the TV: is the switch still on? Which screen do you end up on, and after how long? ______
- Sleep and wake, from the launcher and from inside an app: where do you land? ______
- Leave it off overnight: still on and working? ______

## 6. Turning it off

- Switch it off in the accessibility settings: Home opens Google's screen again, nothing else changed. ______

## Known limits

- A short Home press acts when the button is released.
- If the launcher was made Home with `cmd package set-home-activity` on a Google TV that still opens Google's screen, the service takes Android's word and does nothing. Check: `cmd package resolve-activity -a android.intent.action.MAIN -c android.intent.category.HOME`.
- The offer also appears on an Android TV that uses Google's older home screen (`tvlauncher`, such as a Shield) until the launcher is chosen as Home there.

## Releasing it

Release builds don't have the service: it's declared only in `app/src/debug/AndroidManifest.xml`, and `HomeButton.isNeeded` and `HomeButton.setup` do nothing without it. After a successful trial, to switch it on:

1. Move the `<service android:name=".HomeButtonService">` block from `app/src/debug/AndroidManifest.xml` into `app/src/main/AndroidManifest.xml`.
2. Offer it: a Settings item "Home button" while `HomeButton.isNeeded(this)`, calling `HomeButton.setup(this)`, and the same in `SetupActivity` at its `HOOK` comment.
3. Run `./gradlew assembleRelease` and check the TV lists the service in its accessibility settings. Update the Google TV row in [development.md](../development.md).

The debug switches and `HomeButtonDebugActivity` stay debug-only.
