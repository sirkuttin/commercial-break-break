# Research: making Home open the launcher (2026-11-29)

Web research only; nothing here was tried on a device yet. Unverified points are marked. Backlog card: "Home button on Google TV and Fire TV".

## In short

- **Shield and other plain Android TV:** fully supported. Pick the launcher as the home screen once; Home and power-on go to it.
- **Google TV** (Chromecast, Streamer, onn 4K Pro, TCL…): no official way. Launchers like Projectivy catch the Home button with an accessibility permission. It mostly works, but firmware updates break it now and then (March 2026, many TCL sets). Usual fixes: switch the permission off and on, or turn off Google's home screen from a computer (ADB).
- **Rough edges on Google TV:** Google's home screen may flash briefly; the remote's YouTube button or the long-press dashboard can stop working; the TV may feel slower; updates can quietly undo things.
- **Fire TV (Fire OS):** Amazon has blocked home-screen replacements again and again (2022, 2023, 2024, October 2025). The only dependable way is a remote button set to open the launcher. Treat true Home replacement on Fire TV as unsupported.
- **New Fire TV sticks on Vega OS** (Fire TV Stick 4K Select 2025, Fire TV Stick HD 2026, reportedly the 2026 Fire TV Stick 4K) don't run Android apps: the launcher can't be installed there at all.
- **Google Play:** using accessibility for a launcher is allowed, but needs an in-app explanation screen, a declaration form and a demo video (irrelevant while we sideload).
- **Hold Back anywhere for Settings:** should work with the same accessibility permission on Android TV and Google TV; some basic remotes can't send a long press.

## Android TV (Shield, Android 11)

A normal HOME/LAUNCHER intent filter, chosen once by the user. The system then starts the launcher at boot as the home screen; no boot receiver needed. (Android Authority, Nov 2026: a stock-launcher change moved where Home's focus lands on the Shield; stock launcher only.)

## Google TV (Android 12–14)

| Method | 2026 status | Notes |
|---|---|---|
| HOME role / `cmd package set-home-activity` / RoleManager | Doesn't work | hwbusters (TCL, Android 14): reports success, Home still opens Google TV. No "Default apps > Home" picker. |
| Accessibility service (Projectivy "Home Button Override", Dispatch "Simple Mode", LTvLauncher "Home Button Fix") | Works, with breakage | March 2026 TCL firmware stopped it; toggling accessibility off/on fixes many. Accessibility settings resetting is a recurring complaint. Dispatch's developer reports a noticeable performance cost. |
| ADB `pm disable-user --user 0` of `com.google.android.apps.tv.launcherx` **and** `com.google.android.tungsten.setupwraith` | Works, most robust | setupwraith otherwise re-enables launcherx. Side effects: YouTube remote button dies, TV input switching needs the launcher, some users needed factory resets. Dispatch's "Advanced Mode" does it via the ADB TV app. Whether updates re-enable launcherx: unverified. |
| Button Mapper / Key Mapper remapping Home | Works on many devices | Same mechanism; can conflict with a launcher's own override. |

How the accessibility override works (Projectivy is closed source; unverified):
- (a) Key filter: `flagRequestFilterKeyEvents`, consume `KEYCODE_HOME` in `onKeyEvent`, start our activity. No flash, but whether Home reaches the filter varies by device (an AOSP flag `home_button_uses_keycode_home` suggests Google is changing Home routing).
- (b) Window watch: on `TYPE_WINDOW_STATE_CHANGED` for package `launcherx`, bring ours to front. Works however Home is wired, but flashes.

Recommended: build both, (a) first and (b) as the safety net; offer ADB disabling as an "advanced" option with a clear way back; keep the long-press Home dashboard working (Dispatch had to restore it in Oct 2024).

## Fire TV

- Fire OS 6/7/8 (API 25/28/30): HOME picker blocked since 7.2.7.3 / 6.2.8.7 (2022). Launcher Manager (log watching) blacklisted 2023; Launcher Manager Mini (Apr 2024) fragile. A Sept 2025 system-privilege ADB exploit allowed disabling Amazon's launcher; patched in 8.1.5.3 / 7.7.0.6 (Oct 2025). Jan 2026: Amazon also blocks installing some sideloaded apps. Amazon's docs: Home "is a system event and cannot be intercepted"; whether an accessibility service sees Home on current builds is untested.
- Recommended: an ordinary app, opened by a customisable remote button (AFTVnews "middle-man" methods) or from the app row. No Home takeover.
- Vega OS: no Android apps, no sideloading. Out of scope.

## Boot and long-press Back

- Since Android 10 a boot receiver can't start an activity from the background (Shield, Google TV, Fire OS 8; Fire OS 6/7 unaffected), except with `SYSTEM_ALERT_WINDOW` (no settings screen on Android TV; `adb shell appops set <pkg> SYSTEM_ALERT_WINDOW allow`) or from a bound accessibility service (unverified on current docs). So "start on power-on" on Google TV = the accessibility service starts at boot and opens the launcher. Also handle waking from standby.
- Long-press Back globally: with key filtering, take Back on DOWN, time until UP: past the threshold open Settings, otherwise `performGlobalAction(GLOBAL_ACTION_BACK)`. Key repeats probably don't reach the filter (unverified). HDMI-CEC TV remotes often can't send a hold. Which intent opens Google TV's quick-settings panel: unverified.

## To test on real devices

1. Shield and an Android 14 Google TV: does `onKeyEvent` get `KEYCODE_HOME` (down and up), and can we consume it before launcherx appears?
2. Window-watch fallback: flash length, no loops.
3. The accessibility service opening the launcher after cold boot and after standby.
4. Long-press Back timing on the Bluetooth remote; CEC behaviour.
5. After disabling launcherx + setupwraith: YouTube button, Assistant/mic, Home long-press dashboard, Settings; survives reboot and a launcher update?
6. Accessibility staying on after a firmware update (detect and prompt again).
7. UI performance with the service on and off.
8. Fire OS 7/8: does an accessibility service see Home at all? Remote-button launch path.
9. Startup on minSdk 25 (Fire OS 6).

The Shield covers Android TV only; the Google TV and Fire TV questions need other devices.

## Sources

- [Android Authority: Google TV update blocks Projectivy override](https://www.androidauthority.com/google-tv-update-blocks-projectivy-override-3649445)
- [Phonandroid, 17 Mar 2026: TCL firmware, ADB fix](https://www.phonandroid.com/?p=2687694)
- [Gadget Hacks: Projectivy setup guide](https://android.gadgethacks.com/how-to/best-google-tv-launcher-replacement-projectivy-setup-guide/)
- [hwbusters: TCL 98C7K HOME role test](https://hwbusters.com/software/ai-tv-debloating-tcl-98c7k-benchmarks/5/)
- [Android Authority: Home button navigation change, Nov 2026](https://www.androidauthority.com/android-tv-home-button-navigation-change-3731451/)
- [FLauncher README](https://github.com/svrooij/flauncher)
- [freya.cat: Google TV debloat](https://freya.cat/blog/post/2025-03-11)
- [Dispatch changelog](https://dispatch.featurebase.app/changelog)
- [LTvLauncher](https://p.codekk.com/detail/69cab7d45b02fc5c75bb9de9)
- [9to5Google: Streamer remote remap](https://9to5google.com/2024/09/26/google-tv-remote-remap-screenshots/)
- [Android Authority: Button Mapper slowdown](https://www.androidauthority.com/why-uninstall-button-mapper-apps-google-tv-3594762/)
- [AOSP-derived commit: home_button_uses_keycode_home](https://gitlab.e.foundation/e/os/android_frameworks_base/-/commit/622a882e1f17d108a336ecfd3e4eb7aa9707f1e6)
- [Google Play Accessibility API policy](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en)
- [Malwarebytes: Google's 2026 accessibility crackdown](https://www.malwarebytes.com/blog/mobile/2026/03/google-cracks-down-on-android-apps-abusing-accessibility)
- [Android: background activity starts](https://developer.android.com/guide/components/activities/background-starts)
- [TvOverlay (appops overlay grant)](https://github.com/gugutab/TvOverlay)
- [AFTVnews: Amazon blocks custom launchers](https://www.aftvnews.com/amazon-blocks-custom-home-launchers-with-latest-fire-tv-software-update/)
- [AFTVnews: Launcher Manager home hook, 2023](https://www.aftvnews.com/new-method-released-to-remap-the-home-button-and-app-shortcut-buttons-of-fire-tv-remotes/)
- [AFTVnews: Launcher Manager Mini, 2024](https://www.aftvnews.com/?p=42631)
- [AFTVnews: Sept 2025 exploit](https://aftvnews.com/new-fire-tv-exploit-once-again-allows-custom-launchers-disabling-updates-disabling-amazons-app-blacklist-and-more)
- [AFTVnews: exploit patched, Oct 2025](https://www.aftvnews.com/?p=45480)
- [AFTVnews: open launchers with remote buttons](https://www.aftvnews.com/?p=44313)
- [9to5Google: Fire TV blocks some sideloads, Jan 2026](https://9to5google.com/2026/01/31/amazon-fire-tv-is-now-blocking-the-installation-of-some-sideloaded-apps/)
- [Amazon: Fire TV remote input](https://developer.amazon.com/docs/fire-tv/remote-input.html)
- [Amazon: Announcing Vega OS](https://developer.amazon.com/apps-and-games/blogs/2025/09/announcing-vega-os)
- [GSMArena: new Fire TV Stick 4K on Vega](https://www.gsmarena.com/newsdetail.php3?c=10001&idNews=74843)
- [Android Authority: Fire TV Stick HD](https://www.androidauthority.com/fire-tv-stick-hd-side-warning-3658819/)
- [Google Watch Blog: Wolf Launcher, 2025](https://www.googlewatchblog.de/2025/01/amazon-fire-tv-stick-alternativer-launcher-bringt-neue-features-so-laesst-sich-der-wolf-launcher-installieren/)
