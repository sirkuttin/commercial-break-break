# Task for Commercial Break²: fix the launcher QA follow-ups

This is a self-contained brief for the AI agent working on Commercial Break² (CB², package `com.commercialbreakbreak.app`, repo `C:\REPOS\braveTV`). It was written on 2026-12-07 from the Commercial Break Launcher’s full QA report. You can't see the launcher's repo and don't need to: the observations, contract and checks you need are here.

## The goal

Fix the CB² issues that make the launcher's **Now playing** and **Continue watching** rows misleading or hard to use, ensure the GitHub release/update path serves the current CB² APK, and verify the fixes on the named devices. Keep the launcher contract in `docs/cb2-contract.md` sections 6 and 7. This task does not include closing the picture-in-picture window from the launcher; that is already covered by `docs/cb2-close-pip-task.md` (contract 3, section 8).

## Context

The launcher asks `https://api.github.com/repos/sirkuttin/commercial-break-break/releases/latest` and expects an asset named `commercial-break-break-v<version>.apk`. In the QA run, GitHub's latest was v0.9.3 although the Shield ran CB² 0.9.6 and the repo had Release v0.9.4, v0.9.5 and v0.9.6 commits. The launcher therefore offered no usable update and its debug-extra install attempt downloaded an older APK, rejected with `Cb2Installer: the download didn't check out: older than the installed one`.

I rechecked the API while preparing this task: it now returns tag **v0.9.7**, URL `https://github.com/sirkuttin/commercial-break-break/releases/tag/v0.9.7`, with `commercial-break-break-v0.9.7.apk` and `mapping-v0.9.7.txt`. The problem seen by QA is therefore no longer the live API state. The release history has Release v0.9.4 through v0.9.7 commits. `tools/release.ps1` and `docs/development.md` say the default release command prepares the build/files and prints git/gh publish commands; only `-Publish` commits, pushes and creates a GitHub release. That is a likely explanation for how release commits can exist without GitHub's latest moving, but verify the repo and GitHub release state before deciding the exact cause. Do not claim that v0.9.3 is still latest.

The launcher contract says (section 6) an active playback session has `TITLE`, `ARTIST` (channel/show/service), artwork as `ART` or `ART_URI`, and `DURATION` unless playback is live. Section 7 requires Continue watching rows to have a useful title/picture when available, position and duration (`0` if live or unknown), a `live` flag, and an intent that resumes that item at its saved place.

QA findings (full report: `C:\Users\sirku\AppData\Local\Temp\opencode\cb-launcher-qa\full\qa-report.md`):

1. **YouTube Continue watching resume:** On the Shield, holding Select on the first tile (“I Played Path of Exile 2 …”, 6 min left) and choosing Resume left the screen black for about 30 seconds with no media session. Up showed YouTube's player outline, Play button and grey placeholders. Selecting Play started at 357 seconds, so the position was right. Exact log: `CB2: youtube: opened on bw8RCC8xZ5w at 350 s`; decoder log: `cr_MediaCodecBridge: Releasing: OMX.Nvidia.vp9.decode`. QA also observed YouTube's “Who's watching?” account screen on an earlier open this way. Make resume start reliably without a manual Up/Play, and handle the account chooser if it is the cause or a repeatable part of this path. Screenshots: `s89-yt-resume`, `s90`, `s91`, `s92-yt-after-up`, `s93-yt-play`.
2. **Tubi and Pluto Now playing metadata:** On the Shield while “Bringing Down the House” played, the card said title “Tubi”, artist “Tubi”, with the CB² banner. Session metadata was `description=Tubi, Tubi, null`; Continue watching already had the real title. A live Pluto channel showed title/artist “Pluto TV” and a yellow progress bar. Supply real title/show or channel and artwork wherever available, and omit `DURATION` for live media so no progress bar is implied. Screenshots: `s109-np-tubi`, `s115-np-pluto`, `s117`.
3. **Pluto picture-in-picture content:** After opening a live Pluto channel and pressing Home on the Shield, the corner window showed Pluto's side menu (“Featured / Live TV / Movies / Sports”) over the video, then Pluto's Paramount+ bumper. The window should show the video picture only, as intended by CB²'s picture-only behavior. Screenshot: `small\s115-pip-crop.jpg` (the later bumper is `s116-pip-crop`).
4. **Prime Video Continue watching title/art:** The Shield's provider list contained id `primevideo:0I4OWKAPLUWIO5013W3F3ZN952`, title `Watch movies, TV shows, sports, and live TV`, and the Prime Video logo. That is the site's SEO/page title rather than the actual show. It had been removed in earlier QA and was hidden by the launcher, so it did not appear on screen in this run. Report/repair title and image extraction so a specific playable title does not get stored with generic page metadata.
5. **GitHub releases:** Verify why v0.9.4–v0.9.6 release commits did not correspond to GitHub's latest v0.9.3 during the QA run, and verify that v0.9.7 now has the expected published/latest status and exact APK asset. Fix the release process so every stable release is published as GitHub's latest release with the exact expected APK asset name; ensure the current release is published correctly. If the release is already correct (as the API currently indicates), preserve that result and fix any process gap that would allow the mismatch to recur. The current API observation is a snapshot, so recheck it when you do the work.

## What to change

Adapt to the current code; these are read-only pointers I checked in `C:\REPOS\braveTV`:

- **Release/update path:** `tools/release.ps1` (especially its `-Publish` and `-Prerelease` behavior), `docs/development.md` section “Releasing”, and `app/build.gradle.kts` for the release version. `-Prerelease` intentionally excludes a release from `/releases/latest`; stable releases need the APK asset named exactly `commercial-break-break-v<version>.apk`. Ensure build/release output, tag, attached asset and GitHub latest status agree. The update client is documented in `docs/development.md` under `Updates.kt` / `UpdateActivity.kt`.
- **Now playing metadata and session:** `app/src/main/java/com/commercialbreakbreak/app/NowPlaying.kt` builds `MediaMetadata` and `PlaybackState` from page reports; `ServiceActivity.kt` wires each TV page, picture-in-picture mode and `NowPlaying`; `ContinueWatching.kt` tracks, looks up and stores titles, pictures, positions and live/duration values. Tubi already has a lookup path in `ContinueWatching.kt`; trace why its real title does not reach the session metadata. Follow the same page-to-report/session flow for Pluto, including live channels, and avoid setting duration for live playback.
- **YouTube resume / account chooser:** `ServiceActivity.kt` handles the launch intent and resume setup; `NowPlaying.kt` waits for the page report, seek and play; inspect the relevant scripts under `app/src/main/assets/page/`, especially `youtube.js`, `youtube-media.js`, `youtube-guest.js`, `youtube-prompts.js`, and `still-watching.js`. Identify why a Continue watching intent opens at the requested item but the player stays black until an extra key press, and why the account chooser appears on this entry path. Preserve the correct seek point.
- **Pluto picture-only window:** `ServiceActivity.kt` owns the WebView picture-in-picture lifecycle; inspect `app/src/main/assets/page/picture-only.js` and the Pluto page scripts under `app/src/main/assets/page/` (including `pluto-guide.js`, `pluto-categories.js` and `pluto-native.js`). Keep Pluto's navigation/menu out of the small window and show only its video surface.
- **Prime Video Continue watching:** `ContinueWatching.kt` owns tracker lookup and title validation; inspect `app/src/main/assets/page/primevideo-tv.js` and `primevideo-native.js` for the real playing title/art available to the tracker. Never save a generic landing-page SEO title as the program name.

Do not weaken the provider contract to make the card look better: keep useful metadata flowing through the existing reports/provider. If a site's current page does not expose data, explain what can be recovered from CB²'s existing playback/request information and leave truly unavailable fields null rather than inventing a title or image.

## Acceptance checks

Use only these devices: NVIDIA Shield `192.168.12.101:5555`, and emulator `emulator-5554` (`cb2-tv`) where needed. Do not touch any other device.

Device locks:

- Before the first adb command to the Shield, take `C:\Users\sirku\device-locks\shield.lock` only if it is absent; write who you are, this task and the time. Remove only the lock you created when finished, including if stopping early. If it exists, do not use the Shield or remove that lock.
- Before the first adb command to the emulator, take `C:\Users\sirku\device-locks\cb2-tv.lock` only if it is absent, with the same information. Remove only the lock you created when finished. If it exists, do not use the emulator or remove that lock.
- Do not alter unrelated device state. Install only the CB² build needed for the checks; do not change accounts, settings or launcher data. If a check needs sign-in, ask the owner to perform it rather than changing account state yourself.

On the Shield, exercise Continue watching resume for YouTube from the launcher tile. It should show/play the saved video without the prolonged black screen or manual Up then Play, resume at the stored point, and not force an unnecessary “Who's watching?” selection on every resume. Capture the relevant `logcat -s CB2` evidence and screenshots. Also open Tubi and Pluto TV playback, check the launcher's Now playing card, then Home to the small window for Pluto. The card should identify the actual title/channel and show artwork when available; live Pluto should have no duration/progress bar; Pluto's window should contain only the video. Query sessions with `adb -s 192.168.12.101:5555 shell dumpsys media_session` and collect `adb -s 192.168.12.101:5555 logcat -s CB2` around each case.

Check Continue watching data on both devices where the relevant item is available:

```powershell
adb -s 192.168.12.101:5555 shell content query --uri content://com.commercialbreakbreak.app.launcher/continue
adb -s emulator-5554 shell content query --uri content://com.commercialbreakbreak.app.launcher/continue
```

Confirm the Prime Video item `primevideo:0I4OWKAPLUWIO5013W3F3ZN952` is either absent when it cannot be resumed or has the actual program title and suitable art, not `Watch movies, TV shows, sports, and live TV` with the Prime logo. Verify its intent still opens the correct item at the stored place. Check live entries have `duration_ms=0` and `live=1`.

Make an HTTPS request to GitHub's latest-release endpoint after the release work. Confirm the tag/version matches the current stable CB² version and that assets include the exact `commercial-break-break-v<version>.apk` name (mapping asset may also be present). Verify the release is published and marked latest, not a draft or prerelease. Check the APK/version and update flow sufficiently to establish that the launcher can find and accept it; do not downgrade an installed app.

Before **any** GitHub-visible action—creating/editing a release, uploading an asset, pushing a tag/branch or publishing—show the owner the exact proposed release/tag, notes and assets and wait for their approval. You may prepare and verify all local changes and release files first. Do not use `tools/release.ps1 -Publish` until that approval is given; it commits, pushes and publishes. If the release is already correctly published, don't republish it; report the API evidence and what process change prevents recurrence.

Use the repo's release checks and relevant tests for the code changes. No launcher source or contract changes are part of this task. Do not implement the separate Close/STOP work from `docs/cb2-close-pip-task.md`.

## What to reply with

Report each issue addressed and its cause; include the tests and device checks run, with any blocked check and why. State what the live GitHub API returned (latest tag and APK asset), the actual cause of the QA release mismatch, what release-process change prevents recurrence, and whether a GitHub-visible publication was made. If publication needs owner approval, give the exact proposed tag, release notes and assets and wait for approval before doing it. Mention anything in the current code or release process that changed the diagnosis.
