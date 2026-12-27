# Commercial Break Launcher: plan

Informal on purpose: a few milestones, done slowly and properly, one at a time. Each feature is a card in the [backlog](backlog.md), decided a few at a time.

## The idea

A home screen for Android TV, Google TV and Fire TV whose standout feature is [Commercial Break²](https://github.com/sirkuttin/commercial-break-break): its ad-free services are the first thing you see, and getting them set up is effortless. The launcher and Commercial Break² stay **two separate apps**. Commercial Break² keeps its own releases; the launcher finds it, opens its services, and helps install and set it up.

No ads on the home screen either: the stock launchers fill theirs with promoted films and apps (on the Shield: a rotating banner for Prime Video and Google TV films, "Featured by Google Play", a promoted app above the app list). This launcher never shows promoted content, only your services and apps.

How we work: few features, each one solid on every kind of TV before the next. First a plain launcher that does the basics right, then the Commercial Break² integration and setup flows.

## Milestones

### 0. Scaffold (done, 2026-11-29)

Builds and runs on the Shield: a row of Commercial Break²'s services (found from CB²'s manifest, so new ones appear by themselves) and a row of installed apps, moved through with the remote, kept up to date when apps are installed or removed.

### 1. A basic launcher you can live with

The launcher is the real home screen on every kind of TV, and nothing you need from the stock home screen is missing.

- **Home goes to the launcher** on Android TV (done: the `HOME` filter), Google TV and Fire TV. On Google TV and Fire TV the system doesn't let you pick a home screen, so the launcher needs an accessibility service that notices the stock home screen and replaces it, the way Projectivy and others do, plus a short setup screen that walks you through turning that service on. Turning off the stock launcher over ADB is a fallback for advanced users only, not something the launcher does.
- **Nothing lost from the stock home screen:** the TV's settings, and on Google TV and Fire TV whatever else lives only there (inputs, notifications, profiles, sleep). Decide which of these need a button.
- **Apps row basics:** long-press menu (open, app info, uninstall, hide), hidden apps can be brought back.
- **Looks and focus:** tile size and spacing that work on 720p and 1080p screens, nothing clipped, sensible focus after Home and after an app closes.
- **Tested on** the Shield, a Google TV box and a Fire TV.

### 2. Commercial Break², rock solid

The reason to use this launcher. From a fresh TV to ad-free TV in as few presses as possible, and it stays working.

- **Not installed:** the launcher offers to install Commercial Break² from its GitHub releases, downloads it, checks it and installs it (Commercial Break² already does this for its own updates; the same approach). Handles the "Install unknown apps" permission prompt with clear words, on Android TV, Google TV and Fire TV.
- **First run:** after install, Commercial Break²'s service choice (and sign-ins where needed) runs from the launcher, and you land back on the home screen with your services in the top row.
- **A real contract between the two apps:** today the launcher guesses which of CB²'s activities are TV services (a `service` meta-data plus a banner). Agree something explicit in Commercial Break² (e.g. a `tv` flag, or CB² telling the launcher which services you chose) and keep both repos in step.
- **Updates:** the launcher shows when Commercial Break² has an update and can install it.
- **Every failure has a clear message:** download fails, install refused, CB² too old, a service that no longer exists.

### 3. First release

- The launcher's own release key (kept like Commercial Break²'s: outside the repo) and signed release builds. **Done:** the key exists, `tools/release.ps1` builds, checks and (on the owner's say) publishes a release ([development.md](development.md), Releasing).
- Self-updating from GitHub releases, as Commercial Break² does. **Done** (`LauncherUpdates.kt`, spec 7.3b); a pre-release is the beta channel.
- A guide with screenshots, release notes (the GitHub repository exists, private; the owner makes it public when the first release is published).
- **First release: 0.9.0**, published as a GitHub pre-release until the signed build has passed full QA.

### Later (not planned yet)

Ideas to come back to after milestone 3, in no order: content rows ("continue watching" from Commercial Break²), favorites and reordering, a clock and status bar, wallpaper, voice search, inputs, a phone version. Recommendation rows from other apps are out: Android only lets the system launcher read them.

## Open questions

1. **More test devices:** for now everything is tested on the Shield; the onn 4K Pro belongs to Commercial Break² development. When testing elsewhere becomes essential (first: the Home button on Google TV and Fire TV, milestone 1), we'll ask for a Google TV target (later possibly the onn) and a Fire TV (Fire OS 7 and 8 behave differently around third-party launchers).
