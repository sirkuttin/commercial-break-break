# Commercial Break Launcher: user guide

For first release 0.9.0. Written for anyone with an Android TV, Google TV or Fire TV. You don't need to know what a "launcher" is.

## 1. What this is

When you press Home on your TV you land on a **home screen**. A **launcher** is the app that draws it. Commercial Break Launcher is a home screen with no ads on it: no promoted films, no promoted apps. Only your own apps and shows.

Its special trick is **Commercial Break²** (CB² for short), a separate app that gives you ad-free ways to watch Tubi, YouTube, Pluto TV, Paramount+ and more. The launcher puts those services first, in a row called Favorites, and helps you get CB² installed and set up.

They are **two separate apps**. You can use the launcher without CB² (it's still a tidy home screen), and CB² without the launcher. Each has its own updates.

![The home screen](guide/home-screen.png)

## 2. Installing it and making it your home screen

**Get the file.** The launcher needs Android 7.1 or newer (Commercial Break² itself needs Android 8). Download `commercial-break-launcher-v0.9.0.apk` from [GitHub Releases](https://github.com/sirkuttin/commercial-break-launcher/releases). It's installed by hand ("sideloaded"), since it isn't in a TV app store. Two common ways:

- **On the TV, with a downloader app:** many people use an app called Downloader. Type the address of the release page, download the APK and open it. Android will ask you to allow installing from that app (the question's wording and where it is vary by TV).
- **From a computer, with adb:** turn on developer options and network debugging on the TV (the names vary by TV), then run `adb connect <the TV's address>` and `adb install commercial-break-launcher-v0.9.0.apk`.

**Make it your home screen.** What works depends on the kind of TV:

- **Android TV** (for example the NVIDIA Shield): the TV can ask which home screen to use. After installing, press Home; if Android asks which home screen to use, pick Commercial Break Launcher, and choose the option to always use it if one is offered. If it doesn't ask, look in the TV's settings for the default home screen or default apps (the name varies by TV). Some Android TVs keep opening their own home screen whatever you choose; the launcher tells you if yours is one of them.
- **Google TV and Fire TV:** these systems don't let you swap the home screen, so for now Commercial Break Launcher is opened like any other app: find it among your apps and open it. Pressing Home still takes you to the TV's own home screen. A "Home button" feature for these TVs is planned for later, but it isn't in this release.

Once you're in the launcher, pressing **Home** (or **Back**) again brings you to the first Favorite at the top of the page.

## 3. First start

The first time you open a freshly installed launcher, a page says **A home screen with no ads on it** and offers three things. Do any of them now or later; nothing is required. (If you're updating from an earlier version, you won't see it.)

- **Make this your home screen**, so the Home button brings you here. Where the TV won't let you choose a home screen, it says so.
- **Get Commercial Break²**, for ad-free YouTube, Tubi, Pluto TV, Paramount+ and Prime Video.
- **Show what's playing**, to control music and corner videos from the home screen (section 5).

Anything already done says **Done**. **Start watching** (or **Back**) closes the page. While something is left, Settings (the gear) has **Finish setting up**, which opens it again. Making it your home screen stops counting as left once you've tried it, or where the TV offers no choice.

**Getting Commercial Break².** If CB² isn't on your TV yet, the first tile in Favorites says **Get Commercial Break²**.

1. Select it. If your TV doesn't yet let the launcher install apps, a panel on the right explains: *"This TV only installs apps from the Play Store unless you allow others. Next: in the list that opens, switch on Commercial Break Launcher, then press Back. The download starts by itself."* Choose **Open the setting**. On Fire TV the same switch is under Settings, My Fire TV, Developer options, Install unknown apps, and the panel says so.
2. The tile shows "Downloading…" with a progress bar. You can keep using the home screen meanwhile.
3. Android asks whether to install the app. Say yes.
4. CB² opens on its own welcome screen and asks which services you use. Choose yours.
5. You land back on the home screen with those services in Favorites, and a message: *"Done. Your Commercial Break² services are in Favorites."* Services you didn't choose aren't added; if you choose one later in CB², it appears by itself.

If CB² was already installed, there's nothing to do: its services show up in Favorites on their own.

## 4. The home screen

Top to bottom, each row only appears when it has something in it:

- **Now playing:** what's playing in the background (see section 5).
- **Favorites:** your Commercial Break² services first, then any apps you add.
- **Continue watching:** shows you started in CB²'s services, newest first, with how much is left. It appears once CB² (version 0.9.4 or newer) has something to offer. Select a tile to carry on where you stopped.
- **Apps:** the apps you installed, then the ones that came with the TV, then games, then phone-style apps, and at the end an **All apps** tile.
- **TV shortcuts:** Sleep now, Wi-Fi, Sound and the TV's full settings. A shortcut only shows if your TV has that screen.

**Moving around.** Left and Right move along a row; Up and Down change rows. The focused tile gets a white frame and its name appears under the row. **Select** opens it.

**Hold Select** (or press **Menu**) on a tile for its options, in a panel on the right:

![A tile's menu](guide/app-menu.png)

- **Open**.
- **Add to favorites / Remove from favorites.** Removing a Commercial Break² service is fine: add it back from the gear, Settings, Home screen, Hidden apps and services.
- **Move.** Press Left or Right to shift the tile along its row (it gets a yellow frame), then Select or Back to put it down. Works in Favorites and in Apps.
- **App info** and **Uninstall** (the TV's own screens; Uninstall isn't offered for apps that are part of the system).
- **Hide from home screen.** The app leaves Favorites and Apps but stays in All apps.

Continue watching tiles have **Resume**, **Remove from Continue watching** and **Hide this row** (bring it back in Settings, Home screen). Now playing, TV shortcuts and the All apps tile have no menu.

**The top bar.** On the left: voice search (the TV's own search or assistant) and All apps. On the right: notifications (where your TV has them), the network symbol (red and crossed out when there's no internet), the gear for Settings, and the clock.

**Settings** (the gear):

- **Finish setting up**, only while something from the first start page is left.
- **Home screen:** switch **Continue watching** (everyone who uses this TV can see it), **Now playing** and **TV shortcuts** on or off; **Hidden apps and services**, to show hidden apps again and add back Commercial Break² services you removed; and **Put it back to how it started**, which after asking resets favorites, order, hidden apps and the row switches.
- **Commercial Break²:** its services, controller and updates (or **Get Commercial Break²**).
- **TV settings**.
- **Help:** the remote's buttons, and **Go back to my old home screen**.

The launcher's version is at the bottom.

**All apps** (the grid button, or the last tile of the Apps row) lists everything on the TV, including hidden apps. Hold Select on any app for its menu. **Hold Back** on the home screen opens the TV's settings.

## 5. Now playing and the corner window

When an app plays music or video in the background, a **Now playing** card appears at the top of the home screen with the title, the artist or show and the app, plus **Pause** (it becomes **Play**) and, if the app can skip, **Next**. Select on the card opens the app.

**First time:** Android only lets a home screen see what's playing if you allow it. Choose **Show what's playing** on the first start page (later: Settings, Finish setting up) and switch on Commercial Break Launcher in the list that opens. Some TVs hide that switch; then the same panel shows a command to run once from a computer.

**Videos in Commercial Break²'s services.** Press **Home** while a video plays and the video shrinks into a small **corner window** that keeps playing while you use the home screen. The card is its remote:

![The corner window and the Now playing card](guide/corner-window.png)

- **Pause / Play** pauses or resumes the corner window.
- **Next** skips to the next video where the service has one (YouTube does).
- **Select on the card** brings the video back full screen.
- **Close** (an ✕) closes the corner window and stops the video. It appears only with a newer Commercial Break² than the one available today, so you won't see it yet.

Good to know: the corner window is on your TV's side. A TV that can't do picture-in-picture won't show one, and then there's no card either. A video that is paused or finished when you press Home gets no window. Only one video at a time. CB² has a setting to turn "Picture-in-picture when you press Home" off.

## 6. Updates

The launcher tells you about updates in one **message bar**, just under the top bar:

![The update bar](guide/update-bar.png)

- **Commercial Break²:** the launcher asks GitHub, at most once a day, if there's a newer CB². If so, the bar says **"Commercial Break² 0.9.3 is available."** Choose **Update**: the bar shows the download, then Android asks once to confirm the update, and the bar goes away. Choose **Later** and it says *"OK. It'll ask again tomorrow."*
- **The launcher itself:** it offers a newer release of itself in the same bar, with **Update** and **Later**.

Nothing updates without you pressing Update.

## 7. If something goes wrong

Everything the launcher has to tell you shows in the message bar (or briefly at the bottom of the screen). The messages, and what to do:

| You see | What it means, what to do |
|---|---|
| **No internet. Streaming services won't load until the TV is back online.** | The TV is offline. Choose **Network settings**. The bar goes by itself when the network is back. |
| **Couldn't reach GitHub to download Commercial Break². Check the TV's internet connection.** | Check the connection, then **Try again**. |
| **GitHub has no Commercial Break² to download right now. Try again later.** | Wait a bit, then **Try again**. |
| **The download didn't check out, so it wasn't installed.** | The file arrived damaged or wasn't the real app. **Try again**. |
| **The TV didn't allow the install.** | Choose **Open settings** and switch on Commercial Break Launcher under "install unknown apps" (on Fire TV: Developer options). |
| **The TV is out of space for Commercial Break². Free some space, then try again.** | Remove something you don't use, then **Try again**. |
| **Your Commercial Break² was installed from a different copy; uninstall it first.** | The CB² on your TV came from somewhere else, so Android won't replace it. **Uninstall** opens Android's own prompt. Uninstalling CB² also removes its sign-ins and settings, so only do it if you're happy to set it up again. |
| **Commercial Break² needs Android 8 or newer.** | This TV is too old for CB². |
| **This Commercial Break² (0.9.0) is older than the launcher needs.** | Choose **Update**. |
| **Install cancelled. Select Get Commercial Break² to try again.** / **Update cancelled. It'll ask again tomorrow.** | You said no to Android's question. Nothing was changed. |
| A tile saying **Not in Commercial Break² any more** | CB² dropped that service in an update. Select it, then **Remove from favorites** (or **Keep it for now**). |
| **Needs Commercial Break² 0.9.1 or newer** in Settings | Update CB² to open its settings from here. |
| No **Now playing** card | See section 5: switch on **Show what's playing** (Settings, Finish setting up), and check Now playing is on under Settings, Home screen. |
| No **Continue watching** row | It needs Commercial Break² 0.9.4 or newer and something you've started watching. |

**Put things back in order.** Settings, Home screen, **Put it back to how it started** resets favorites, the order of rows' tiles, hidden apps and the row switches. It asks first, and removes no apps.

**See hidden apps.** Open All apps: hidden apps are dimmed with a **Hidden** label. Hold Select on one and choose **Show on home screen**. Settings, Home screen, **Hidden apps and services** lists them too.

![Showing a hidden app again](guide/hidden-apps.png)

**Got a service back.** Removed a Commercial Break² service from Favorites by accident? Settings, Home screen, **Hidden apps and services**, select it: it returns at the end of Favorites.

## 8. What it never does

- **No ads and no promoted content.** The home screen only shows your services, your apps and your own shows.
- **No tracking.** There are no analytics, no accounts and no sign-in in the launcher, and it doesn't send anything about you anywhere. Your favorites, hidden apps and so on are kept on the TV only.
- **What it does use the internet for:** asking GitHub whether a newer Commercial Break² (or launcher) is out, downloading it when you press Update or Get, and fetching the small pictures for Continue watching from the addresses Commercial Break² gives it.
- **What it asks Android for:** to install apps (only when you choose Get or Update), to remove apps (only when you choose Uninstall), and, if you switch it on, to see what's playing so Now playing can show it. It uses that access for nothing else.
- **It never changes things silently.** Installing or updating always goes through Android's own confirmation.

The code is public, so you can check all of this: [github.com/sirkuttin/commercial-break-launcher](https://github.com/sirkuttin/commercial-break-launcher). It is free and in the public domain (The Unlicense).
