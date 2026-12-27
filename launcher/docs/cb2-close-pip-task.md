# Task for Commercial Break²: let the launcher close the corner window (Stop from the media session)

This is a self-contained brief for the AI agent working on Commercial Break² (CB², package `com.commercialbreakbreak.app`, repo `C:\REPOS\braveTV`). It was written by the launcher's side on 2026-12-07; the owner agreed to it that day. You can't see the launcher's repo and don't need to: everything you need is here.

## The goal

When a CB² video plays and the user presses Home, CB² moves the video into Android's picture-in-picture window (the "small window" in CB²'s code and logs) and keeps its media session active. The Commercial Break Launcher (`com.commercialbreakbreak.launcher`) shows that session in its **Now playing** row: a wide card (Select brings CB²'s screen back full screen), a Pause/Play square, and a Next square when the session has `ACTION_SKIP_TO_NEXT`. That row is meant to be the corner window's remote.

On Google TV the system itself offers the window's Full screen, Close and Pause by double-pressing Home. On the NVIDIA Shield (Android TV 11) double-pressing Home is NVIDIA's own shortcut, which the owner wants to keep, so on the Shield there is no easy way to close the window from the remote. The launcher now has a **Close** square for it. It needs CB² to accept a Stop from the media session and close the window.

## What the launcher does (already built)

- It shows **Close** only for a session from `com.commercialbreakbreak.app` whose `PlaybackState.getActions()` includes `PlaybackState.ACTION_STOP`, **and** only when CB²'s application meta-data `com.commercialbreakbreak.contract` is 3 or more. With contract 2 or less (every CB² up to now) there's no Close square at all, even if a session advertises STOP. The launcher reads the number when its home screen starts and whenever media sessions come and go (an update ends CB²'s sessions, so the new number is read before the next one shows).
- Select on Close calls `MediaController.getTransportControls().stop()` on CB²'s session. That's all: it doesn't open CB²'s screen or send any key.
- It expects CB² to then close the window and end the session. The launcher's card goes by itself when the session ends or stops being playing/paused (it shows only sessions in a playing or paused state).
- The launcher's square comes and goes with the STOP action: as soon as the session advertises it, Close appears; when it stops advertising it, Close goes.

## What CB² must do

The rule is **contract 3** of the two apps' agreement (`docs/cb2-contract.md` section 8 on the launcher's side). CB² is at contract 2 today (contract 2 added the Continue watching list at `content://com.commercialbreakbreak.app.launcher/continue`).

0. **Raise the contract from 2 to 3.** In the same change, set the application meta-data `com.commercialbreakbreak.contract` to `3` (in `AndroidManifest.xml`, an integer, where it says `2` today). Keep everything contracts 1 and 2 promise exactly as it is: the services list, setup, settings, the Now playing session, Continue watching. The launcher shows Close only with contract 3, so don't raise it without the rest of this task working, and don't ship the rest without raising it.
1. **Advertise STOP only while the video is in its picture-in-picture window.** While a service's video is in its small window, its session's `PlaybackState` actions also include `ACTION_STOP`. Full screen (the screen in front) it doesn't advertise STOP; if one comes anyway, it does nothing.
2. **Stop closes the window and ends the session**, exactly as when the user closes the window from the TV's own picture-in-picture menu: the video stops, the session ends (the launcher's card goes), the place is kept as it is today for that case, and the log says the same thing it says then ("its small window closed"; adding "from the launcher" or similar is fine). Stop never brings CB²'s screen to the front and never opens anything.
3. **Both kinds of session**, the web services' and CB²'s own player's (below).
4. **The remote's media keys don't change.** On CB²'s screen they still go to the page exactly as pressed (commit `1a78baf`, "Media keys go to every TV service's page exactly as pressed: no Play/Pause logic, no Stop that leaves, no Skip or headset remap"; `MediaKeys.kt`, `ServiceActivity.mediaKey`). Don't touch that key handling or give the screen's Stop key a meaning. The session's `onStop` from the launcher is a separate path. Note one overlap: while the video is in the small window the launcher (or another app) is in front, so a media key the user presses then isn't handled by CB²'s screen; Android hands it to the session, and the platform's default `MediaSession.Callback.onMediaButtonEvent` turns `KEYCODE_MEDIA_STOP` into `onStop()` once `ACTION_STOP` is advertised. That is also what `adb shell cmd media_session dispatch stop` sends. Letting it close the window there is fine and expected (it's the window's Stop); just don't change anything about keys while CB²'s screen is in front. If you think this overlap is wrong, say so in your reply instead of working around it.

### The web services: `ServiceActivity` and its `NowPlaying` session

Files, all in `C:\REPOS\braveTV\app\src\main\java\com\commercialbreakbreak\app\`:

- `NowPlaying.kt`: the platform `android.media.session.MediaSession` for a service's page, one per service screen. `Report.actions` (around line 92) builds the actions: PLAY, PAUSE, PLAY_PAUSE, SEEK_TO unless live, SKIP_TO_NEXT when the page has a next video. `show()` (around lines 428-470) sets the state with `.setActions(now.actions)` (around line 462). `create()` (around line 472) builds the session with `setCallback(Callback(), handler)`; the `Callback` (around line 485) has `onPlay`, `onPause`, `onSkipToNext`, `onSeekTo`, `onMediaButtonEvent`, but no `onStop`. `Hold` knows whether the screen is shown, small or gone (`screenSmall()`, `screenShown()`, `screenGone(why)`), and `screenGone` is what ends the session.
- `ServiceActivity.kt`: `inPip` (set in `onPictureInPictureModeChanged`, around line 1093); `onStop()` (around line 932) logs `"its small window closed"` when `inPip` and calls `nowPlaying?.screenGone(why)`; `closeSmallWindow()` (around line 1124) is how CB² itself closes the small window for another video (it calls `screenGone("its small window closed for another video")`, then `finish()`); `closeSmall` is the lambda handed to `ServicePip.opened`.
- `ServicePip.kt`: the picture-in-picture rules and the "one CB² video at a time" bookkeeping (`opened`, `closed`, `meet`).

What to change (adapt to the code as you find it):

- `NowPlaying` needs to know when its screen is in the small window (it already gets `screenSmall()`; `screenShown()`/`screenGone()` end that) and add `PlaybackState.ACTION_STOP` to the actions only then. The state must be published again when that changes, so the launcher's square appears as the window opens and goes as it comes back full screen.
- Add `onStop()` to its `Callback`: only while the screen is in the small window, ask the screen to close the window (for example a `close: () -> Unit` passed to `NowPlaying` by `ServiceActivity`, as `NativePlayerSession` gets one). Otherwise do nothing.
- In `ServiceActivity`, closing the window from Stop should end up the same as the TV's picture-in-picture Close: the video stops, the session ends, the log line reads "its small window closed" (plus where it came from), `ServicePip` forgets the window. Reuse `closeSmallWindow()` or the `onStop` path as fits; check what the TV's own Close leaves behind (whether the screen is finished or only stopped) and match it, so opening the service again afterwards behaves the same either way.

### CB²'s own player: `NativePlayerActivity` and `NativePlayerSession`

- `NativePlayerSession.kt` builds a Media3 `androidx.media3.session.MediaSession` (media3 1.11.1) around the player and already has a `close: () -> Unit` (the notification's close, the sleep timer). `NativePlayerActivity.kt` creates it (around line 178: `NativePlayerSession(this, source) { close(NativePlayer.Ending.Done, showPage = !stopped && !inPip) }`). Its `onStop()` (around line 734) closes the player when the small window was closed (`if (inPip && !screenOff) close(NativePlayer.Ending.Done, showPage = false)`), and `onPictureInPictureModeChanged` (around line 857) keeps `inPip`.
- **Check this first** (it's why the launcher waits for contract 3): Media3 turns the player's `COMMAND_STOP` into the platform session's `ACTION_STOP`, and `onConnect` passes the default player commands, which probably include it. If so, the player's session already advertises STOP today, full screen too, and a Stop from the launcher just calls `player.stop()`, leaving a stopped player (in the window, a still or black picture) instead of closing it. Look with `adb shell dumpsys media_session` while the player plays (the `actions=` number of CB²'s player session; `ACTION_STOP` is bit 1, so an odd number means STOP is advertised).
- What to change: while the player is in its small window, Stop closes the player as the TV's picture-in-picture Close does (the same `close(NativePlayer.Ending.Done, showPage = false)` path, position saved as it is today); full screen, Stop isn't advertised or does nothing (never a bare `player.stop()`). With Media3 that's usually a `ForwardingPlayer` whose `stop()` does this and whose available commands leave `COMMAND_STOP` out unless in the window (telling the session when it changes, so the platform state is updated), or the session's command handling; choose what fits the code. Make sure both a `transportControls.stop()` from another app and a Stop key handed to the session take the same path.

## Acceptance checks (on the Shield)

Device rules:

- Only the NVIDIA Shield, `192.168.12.101:5555` (`adb connect 192.168.12.101:5555`, then `adb -s 192.168.12.101:5555 ...`). Never touch the onn or any other device.
- The lock: `C:\Users\sirku\device-locks\shield.lock`. Take the Shield only if that file is absent: create it (write who you are, the task and the time) before your first adb command to the Shield, and delete it when you're done, also if you stop early. If it exists, someone else has the Shield: wait or stop and say so; never delete someone else's lock.

Install your CB² build on the Shield, then check, each with the log open (`adb -s 192.168.12.101:5555 logcat -s CB2 CB2player CB2pip`):

0. **Contract 3:** the installed build's meta-data reads 3. For example `aapt dump xmltree <your.apk> AndroidManifest.xml` (or `apkanalyzer manifest print <your.apk>`) shows `com.commercialbreakbreak.contract` with the value 3 (`0x3`), and the APK you checked is the one installed (`adb -s 192.168.12.101:5555 shell dumpsys package com.commercialbreakbreak.app | findstr versionName` matches it). Contracts 1 and 2 still work: the launcher's Favorites still has CB²'s chosen services and its Continue watching row still fills.
1. **Web service, in the window:** play a video in a TV service (YouTube, Tubi, Pluto TV, Paramount+ or Prime Video), press Home so it goes into the small window. `adb shell dumpsys media_session` shows CB²'s session with STOP in its actions (odd `actions=`). The launcher's Now playing row shows a Close square after Pause (and Next on YouTube).
2. **Stop closes it:** select Close on the launcher's card, or run `adb -s 192.168.12.101:5555 shell cmd media_session dispatch stop`. The small window closes, the video stops, the log says the small window closed and the session ended, `dumpsys media_session` shows CB²'s session inactive or gone, and the launcher's card goes. CB²'s screen does not come to the front.
3. **Full screen, no Stop:** with the same service full screen and playing, `dumpsys media_session` shows no STOP in its actions. `cmd media_session dispatch stop` (which hands the key straight to the media session, not to the screen) then does nothing: the service stays open, full screen, and the video goes on.
4. **Back from the window:** go into the window, then select the launcher's card so it comes back full screen: STOP disappears from the actions again.
5. **Opening the service again after a Stop** behaves as it does after closing the window from the TV's own picture-in-picture menu.
6. **CB²'s own player:** the same checks 1 to 4 with a title in CB²'s own player (Pluto TV's or Paramount+'s native player, whichever you can start). In particular, full screen, Stop must never just stop the player.
7. Nothing else changed: Pause/Play and Next from the launcher's card still work in the window, and the remote's media keys on CB²'s screen still go to the page as pressed.

If the launcher on the Shield shows no Close square even though `dumpsys` shows STOP advertised and the contract reads 3, it may be an older launcher build (or the home screen hasn't been reopened since the install: press Home once more): use `cmd media_session dispatch stop` for check 2 and say so in your reply; don't build, install or change the launcher.

## Reply

Reply with what you built (files and a short description), any deviations from this brief and why, the CB² version and commit, and the adb evidence for each check above: the relevant `dumpsys media_session` lines (actions before and after), the log lines, and what was on screen.
