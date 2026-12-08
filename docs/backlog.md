# Backlog

Ideas and agreed work that isn't built yet. A card says what you'd see, why, what it costs and what is known. Move a card to Done, with its commit, when it ships.

## Proposed

### Prime Video: our own player and interface (2026-12-03)

**What you'd see.** Prime Video in CB² behaves like Tubi, YouTube, Pluto TV and Paramount+ in the app's own player: the same remote keys, a control bar made for a remote, subtitles and audio choice in a list, Skip intro, Next episode, picture-in-picture, the launcher's Now playing card, and no mouse-shaped player to fight.

**Why.** Prime Video has no TV web app that serves a browser (its living-room HTML5 app, `atv-ext.amazon.com/blast-app-hosting/html5/`, is only handed out to registered device types: HTTP 400 for every user agent tried, 2026-12-03). CB² loads the desktop website as Chrome, whose player is made for a mouse; `primevideo-tv.js` (47 KB) fakes mouse movement to make the site's control bar appear. QA (qa/prime-video-qa-2026-12-02.md, qa/controls-compare-prime.md) and the owner both find it poor: after the work so far the keys behave, but focus can still leave the player (seen 2026-12-03: Menu, then about ten Downs leaves the bar up with no focus ring and keys that go nowhere) and the owner saw the video disappear after opening X-Ray and pressing Down several times (not reproduced: the titles on the Shield have no X-Ray; it needs a signed-in account).

**Not an option.** Presenting as a registered Amazon device (forged device type and keys): against Amazon's terms, a DRM circumvention risk, and likely to break whenever they change a key.

**What is known (read-only check on the Shield, a free title, signed out, 2026-12-03).** The web player's own requests, replayed from the PC with the page's cookies, body and headers, answer HTTP 200, so the page can hand them over as pluto-native.js and paramount-tv-native.js do:
- `POST atv-ps.primevideo.com/playback/prs/GetVodPlaybackResources` (query: `deviceID`, `deviceTypeID=AOAGZA014O5RE`, `titleId`, ...; body JSON with `globalParameters.deviceCapabilityFamily: "WebPlayer"` and a signed `playbackEnvelope`; cookies `session-id`, `session-token`, `at-main-av`, ...). The answer has the title's playlist (`Main` pieces with `startMs` and `endMs`, `Remote` ad items between them), audio tracks (30 or more languages), 49 subtitle tracks, `transitionTimecodes` (end credits, next up), trick-play, and the X-Ray data (`vodXrayMetadata`).
- Each `Main` piece's manifest is plain DASH on a CDN (a 5 MB `.mpd`, no cookies needed, H.264 up to about 1040 px tall on this title, Widevine and PlayReady content protection).
- `POST atv-ps.primevideo.com/playback/drm-vod/GetWidevineLicense`: JSON `{includeHdcpTestKey, playbackEnvelope, licenseChallenge...}`, answer `{widevineLicense: {license: <base64>}}`: standard enough for a custom `MediaDrmCallback`.
- No stream-update heartbeat was seen in 60 s of playback.

**What isn't known (the first things a spike would settle).**
- The CDN access tokens say `expiryPolicy: "Renew"` (`accessTokenGetUrl`, an 840 s lifetime): how a player renews them for segment requests.
- Whether ExoPlayer plays the pieces (a 5 MB manifest per piece) as one title with the ad items left out, and whether the licence server gives the keys to the app's own Widevine (L1) player for the web device type, and at what quality (the web page plays about 1080p on the Shield now).
- The `playbackEnvelope`: where the page gets it, and whether the app can ask for it without the page; whether Amazon wants the usage and audit calls the page sends.
- Account-bound behaviour (resume points, profiles, rentals, purchase safety) with a signed-in account.

**Cost.** Several days after a spike of a few hours. It would be a new `PlayerSource` (`PrimeSource`) beside `PlutoSource` and `ParamountSource`, and a `primevideo-native.js` to hand titles over, with the page's player as the fallback (`pageCanPlay`). X-Ray would need its own screen (the data is in the answer) or be left out.

**Recommendation.** Spike first: play one free title natively with the page's playback request, no ads, and see whether it holds for 10 minutes. Meanwhile, tighten the script (focus never leaves the player; Down never runs off the end of a menu or X-Ray panel; consider leaving X-Ray out of the bar's walk) as the stop-gap. Then QA with a signed-in account for X-Ray, profiles and resume.

**Progress (2026-12-07).** The stop-gap shipped in 0.9.5 and 0.9.6 (X-Ray and the Settings menu work with the remote). The prototype is built behind a test setting, off by default (docs/development.md, Prime Video in the app's player): on the onn, signed in, Reacher plays in the app's player from Amazon's resume point at 1080p, ads left out, across the joins between pieces, for 12.5 minutes and more; from any place in the title (the pieces made one manifest), with Amazon's subtitles, and on to the next episode by itself. Amazon's progress is reported while it plays too, and the place the player reaches is the one Amazon keeps: the page's own watch session (made just before the hand-over) is silenced while the app has the title, its stop at the hand-over place having otherwise landed as the page showed again and undone the app's place (Back at 2405 s, the next start 2321 s before the fix and 2407 s after it). Left before it can be on by default: a longer watch (a whole film), signed-out free titles, and the Shield.

## Done

Nothing recorded here yet; see `git log` and `docs/development.md`.
