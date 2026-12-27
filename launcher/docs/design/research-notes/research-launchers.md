# Third-party Android TV launchers: how they organise installed apps

Researched 2026-11-29. **Method note:** reddit.com, old.reddit.com, XDA forums, Google Play listing pages and some Android Authority articles refused automated fetches (403 or did not render). Reddit content below therefore comes from search-engine snippets of Reddit mirror pages, and from articles that quote Reddit. Where I could only see a snippet, the claim is marked as such. Anything I could not confirm is marked "(unverified)". I found nothing reliable on Dune, TCL, Ugoos or Homatics stock launchers beyond names in a link list, on "BeeTV launcher", or on an app called "AR Launcher" (the nearest match is Arc Launcher, covered below).

---

## Projectivy Launcher (Spocky)

- **Status and popularity:** It is the launcher cited most often. BGR calls it "arguably the most popular third-party smart TV launcher" ([BGR](https://www.bgr.com/2140758/best-smart-tv-launchers-you-can-try/)). Unstore recommends it as the first launcher to install on any Android TV box ([Unstore](https://unstore.io/discover/best-android-tv-launcher-apps/)). Android Authority calls it the cleanest launcher ([Android Authority](https://www.androidauthority.com/projectivy-launcher-android-tv-3684205/)). Version 4.72 added an icon pack browser and backup restore ([APKMirror](https://www.apkmirror.com/apk/spocky/projectivy-launcher-android-tv)).
- **Layout:**
  - Out of the box it shows all apps in one row and "Continue Watching" in another. Users can add more rows of apps, shortcuts and per-service recommendations ([PCWorld](https://www.pcworld.com/article/3197435/cant-stand-google-tv-make-it-look-like-roku-instead.html)).
  - The page scrolls vertically through rows ("categories/channels").
  - Under Settings > Appearance > Categories/Channels you can set vertical spacing, hide the row above the selection, unselected-row opacity and top margin. Limiting apps per row wraps them into more, centred rows ([r/Projectivy_Launcher via search snippet](https://redlib.hackliberty.org/r/Projectivy_Launcher/comments/1ldhkx3/keep_rows_static_stop_rows_going_up_and_down)).
  - Notebookcheck strips it to "a clean row of just the apps you need" by pushing other rows off-screen with vertical spacing ([Notebookcheck](https://www.notebookcheck.net/The-Google-TV-launcher-is-mess-of-adverts-but-this-replacement-is-a-clean-beautiful-ad-free-alternative.1018849.0.html)).
  - Tile count at 1080p: not documented (unverified).
- **Installed apps and new installs:**
  - The developer says every installed app is automatically available in a "TV apps" or "mobile apps" category, however it was installed. Users can define as many categories as they want (for example "Games", "Tools", "Streaming apps") and move apps into them ([XDA thread via search snippet](https://xdaforums.com/t/app-android-tv-projectivy-launcher.4436549/page-4)).
  - So new installs land in an automatic catch-all category, split by TV vs mobile. Where a new app sits inside that category (end of list or A-Z) is unverified.
- **Categories:**
  - Created and edited under Settings > Edit categories ([MakeTechEasier](https://maketecheasier.com/use-projectivy-launcher-android-tv)).
  - A category's settings include a "manage apps" picker ([r/Projectivy_Launcher via search snippet](https://redlib.hbubli.cc/r/Projectivy_Launcher/comments/1kd18nx/need_a_little_help_with_categories)).
  - Since 4.62 (Feb 2025) you can add an app to a category from the "All apps" panel by long-pressing it. All apps and Edit categories can also be opened from the settings category ([r/Projectivy_Launcher release thread via snippet](https://redlib.hackliberty.org/r/Projectivy_Launcher/comments/1itkang/462_released)).
  - Before that, a user reported that long-press only offered built-in categories such as Videos and Favorites, not their own ([snippet](https://redlib.ssps.io/r/Projectivy_Launcher/comments/1kd18nx/need_a_little_help_with_categories)).
  - Built-in categories ("now playing", "shortcuts") can be hidden ([APKMirror 4.36 notes](https://www.apkmirror.com/?p=5735386)).
  - A category disappears when every app in it is hidden ([XDA via snippet](https://xdaforums.com/t/app-android-tv-projectivy-launcher.4436549/page-80)).
- **Favourites and reordering:** "Press and hold an app to reorder your row so your most-used apps are first" ([Notebookcheck](https://www.notebookcheck.net/The-Google-TV-launcher-is-mess-of-adverts-but-this-replacement-is-a-clean-beautiful-ad-free-alternative.1018849.0.html)). A Favorites category exists ([snippet](https://redlib.ssps.io/r/Projectivy_Launcher/comments/1kd18nx/need_a_little_help_with_categories)).
- **All apps:** A separate "All apps" panel exists ([4.62 notes via snippet](https://redlib.hackliberty.org/r/Projectivy_Launcher/comments/1itkang/462_released)). Android Authority shows an "All apps categories" screen ([Android Authority](https://www.androidauthority.com/projectivy-launcher-android-tv-3684205/)).
- **Phone-only apps:**
  - Mobile apps get their own automatic category ([XDA via snippet](https://xdaforums.com/t/app-android-tv-projectivy-launcher.4436549/page-4)), and the README says mobile apps can be "integrated" ([GitHub](https://github.com/spocky/miproja1)).
  - Version 4.61 had a bug where mobile apps vanished from custom categories, fixed in 4.62 ([snippet](https://redlib.hackliberty.org/r/Projectivy_Launcher/comments/1itkang/462_released)).
  - Custom icons and banners can be set. One user reported that custom banners reverted after a reboot ([snippet](https://redlib.ssps.io/r/Projectivy_Launcher/comments/1idtvug/a_big_thank_you_to_the_devs)).
  - How a phone icon is drawn in a banner-shaped tile: unverified.
- **Hiding:** A common user approach is to create a category for frequently used apps and hide the rest ([snippet](https://redlib.hackliberty.org/r/Projectivy_Launcher/comments/1ldhkx3/keep_rows_static_stop_rows_going_up_and_down)). Android Authority's reviewer hid the preinstalled apps they never opened ([Android Authority](https://www.androidauthority.com/projectivy-launcher-android-tv-3684205/)).
- **Settings and top bar:**
  - Projectivy settings and the TV's system settings are both reachable from the home screen ([Android Authority](https://www.androidauthority.com/projectivy-launcher-android-tv-3684205/)). Settings also appears as a "settings category" (a row) ([snippet](https://redlib.hackliberty.org/r/Projectivy_Launcher/comments/1itkang/462_released)).
  - Taking over Home uses Settings > General > "Override current launcher", which needs the accessibility permission ([search summary of guides](https://maketecheasier.com/use-projectivy-launcher-android-tv)).
  - Whether settings open as a side panel or full screen: unverified.
  - The rows moving up and down when focus changes rows is a known complaint ([snippet](https://redlib.hackliberty.org/r/Projectivy_Launcher/comments/1ldhkx3/keep_rows_static_stop_rows_going_up_and_down)).
- **Look:**
  - The README lists animated GIF or video wallpapers, brightness, contrast, saturation, hue and blur adjustments, adaptive UI colours and wallpaper plugins ([GitHub](https://github.com/spocky/miproja1)).
  - Notebookcheck mentions wallpapers sourced from r/EarthPorn ([Notebookcheck](https://www.notebookcheck.net/The-Google-TV-launcher-is-mess-of-adverts-but-this-replacement-is-a-clean-beautiful-ad-free-alternative.1018849.0.html)).
  - Custom wallpapers need Premium ([BGR](https://www.bgr.com/2140758/best-smart-tv-launchers-you-can-try/)).
- **Praise:**
  - "Incredibly customizable" and it "gets out of the way, letting me decide what deserves to be front and center" ([Android Authority](https://www.androidauthority.com/projectivy-launcher-android-tv-3684205/)).
  - Lighter on resources than stock Google TV ([Notebookcheck](https://www.notebookcheck.net/The-Google-TV-launcher-is-mess-of-adverts-but-this-replacement-is-a-clean-beautiful-ad-free-alternative.1018849.0.html)).
- **Complaints:**
  - PCWorld calls it the most customizable option but also the most complex ([PCWorld](https://www.pcworld.com/article/3197435/cant-stand-google-tv-make-it-look-like-roku-instead.html)).
  - Unstore notes a long settings menu for first-time setup ([Unstore](https://unstore.io/discover/best-android-tv-launcher-apps/)).
  - Setup can involve ADB to disable the stock launcher ([Notebookcheck](https://www.notebookcheck.net/The-Google-TV-launcher-is-mess-of-adverts-but-this-replacement-is-a-clean-beautiful-ad-free-alternative.1018849.0.html)).
  - The Premium purchase flow failed for one reviewer ([Android Authority](https://www.androidauthority.com/projectivy-launcher-android-tv-3684205/)).
- **Price and ads:**
  - Free with no ads; AppGoblin reports in-app purchases but 0% ads ([AppGoblin](https://appgoblin.info/apps/com.spocky.projengmenu)).
  - Premium is about $7 ([Android Authority](https://www.androidauthority.com/projectivy-launcher-android-tv-3684205/)) or $7.50 ([Notebookcheck](https://www.notebookcheck.net/The-Google-TV-launcher-is-mess-of-adverts-but-this-replacement-is-a-clean-beautiful-ad-free-alternative.1018849.0.html)).

## FLauncher (open source, Flutter; GitLab original plus forks)

- **What it is:** Free, open source, no ads. Features listed: customisable categories, manual reordering within categories, wallpaper, clock, row or grid per category, non-TV (sideloaded) app support, App info, uninstall, force stop and navigation sounds ([GitHub mirror README](https://github.com/svrooij/flauncher)). The original is at [gitlab.com/flauncher/flauncher](https://gitlab.com/flauncher/flauncher/-/blame/master/README.md).
- **Layout:**
  - Each category is either a single horizontal row or a multi-row grid, and the page scrolls vertically through categories ([MakeUseOf](https://www.makeuseof.com/organize-android-tv-media-apps-with-flauncher/), [XDA](https://www.xda-developers.com/flauncher-android-tv/)).
  - "Row height" sets icon size per category ([MakeUseOf](https://www.makeuseof.com/organize-android-tv-media-apps-with-flauncher/)).
  - Tiles at 1080p: unverified.
- **Installed apps and new installs:**
  - By default there are only two categories, "TV Applications" and "Non-TV Applications" ([MakeUseOf](https://www.makeuseof.com/organize-android-tv-media-apps-with-flauncher/)). In other words, it sorts automatically by whether the app has TV support.
  - Each category can be sorted alphabetically or arranged manually ([MakeUseOf](https://www.makeuseof.com/organize-android-tv-media-apps-with-flauncher/)).
  - A new install presumably lands in one of the two default categories (unverified).
- **Making categories:**
  - Gear icon (top right) > Categories > "Add Category". Categories are reordered with up/down arrows next to each name.
  - Apps are added through Settings > Applications > "+" next to an app > choose a category ([MakeUseOf](https://www.makeuseof.com/organize-android-tv-media-apps-with-flauncher/)).
  - Categories can be renamed or hidden ([search summary](https://www.xda-developers.com/flauncher-android-tv/)).
- **Reordering:** Manual reordering within a category is supported ([README](https://github.com/svrooij/flauncher)). The exact remote gesture (likely long-press, then D-pad) is unverified.
- **Phone-only apps:** These are first-class. They get their own default category, and XDA describes FLauncher as meant to "open and manage sideloaded non-TV apps" ([XDA](https://www.xda-developers.com/flauncher-android-tv/)). How icons without a banner are drawn: unverified.
- **Hiding:**
  - Long-press an app > "Hide". Hidden apps are restored from Settings > Applications > hidden tab > "Unhide" ([MakeUseOf](https://www.makeuseof.com/organize-android-tv-media-apps-with-flauncher/)).
  - Unstore says you can hide the system apps you never use ([Unstore](https://unstore.io/discover/best-android-tv-launcher-apps/)).
- **Top bar and settings:** A gear icon at the top right plus a clock ([MakeUseOf](https://www.makeuseof.com/organize-android-tv-media-apps-with-flauncher/), [README](https://github.com/svrooij/flauncher)).
- **Look:**
  - Wallpapers: built-in gradients, local images or Unsplash ([MakeUseOf](https://www.makeuseof.com/organize-android-tv-media-apps-with-flauncher/)).
  - Changing the wallpaper needs a file explorer app on the device ([README](https://github.com/svrooij/flauncher)).
- **Praise and complaints:**
  - Praised as quiet and clean, with no commercial layer.
  - Criticised for having no app-channel rows and only light theming ([Unstore](https://unstore.io/discover/best-android-tv-launcher-apps/)).
  - The curator of a long launcher list calls it "the best so far" but "not perfect" ([gist](https://gist.github.com/denilsonsa/80cbb3a14b3bf63de75e6bf81c89ee05)).
- **Forks:** aLauncher, osrosal's fork, LTvLauncher and Arc Launcher ([gist](https://gist.github.com/denilsonsa/80cbb3a14b3bf63de75e6bf81c89ee05)).

## LTvLauncher and Arc Launcher (FLauncher forks, 2025–2026)

- **LTvLauncher (GPL-3):**
  - Adds a data-usage widget, an OLED screensaver with a moving clock, and an accessibility service that catches Home on Google TV ([listing summary](https://alternativeto.net/software/ltvlauncher/about)).
  - Sections can be added and removed. It shows sideloaded apps, which Google TV hides. Free, no ads, and installed by sideloading from GitHub ([BGR](https://www.bgr.com/2140758/best-smart-tv-launchers-you-can-try/)).
- **Arc Launcher (based on LTvLauncher):**
  - Free and open source, with an Apple-TV-inspired grid ([Android Authority via search](https://www.androidauthority.com/google-tv-arc-launcher-3656748/), [AlternativeTo](https://alternativeto.net/software/arc-launcher-androidtv-/about/)).
  - Detailed app-organisation behaviour: unverified.

## AT4K Launcher (and Kyu Launcher, same developer)

- **AT4K layout:**
  - tvOS (Apple TV) style: a large top shelf of content cards from the focused app, then an app grid of 5 icons per row (7 with Premium).
  - The page scrolls vertically, and the header can be removed ([lon.tv](https://blog.lon.tv/2026/04/12/the-at4k-launcher-for-google-tv-and-android-tv-brings-an-ad-free-experience-no-rooting-required/)).
  - It has a favourites bar and app folders ([BGR](https://www.bgr.com/2140758/best-smart-tv-launchers-you-can-try/)).
- **AT4K reordering and folders:** Hold Select to enter "jiggle" mode, then move apps or drop them onto each other to make folders. The reviewer built a Games folder "like Apple TV" ([lon.tv](https://blog.lon.tv/2026/04/12/the-at4k-launcher-for-google-tv-and-android-tv-brings-an-ad-free-experience-no-rooting-required/)).
- **AT4K hiding:** An app manager hides apps and offers force stop and uninstall. Settings are split into Android settings and AT4K's own options, with light and dark modes ([lon.tv](https://blog.lon.tv/2026/04/12/the-at4k-launcher-for-google-tv-and-android-tv-brings-an-ad-free-experience-no-rooting-required/)).
- **AT4K price:** Ad-free. Premium is a one-time $5 for video and image backgrounds and the 7-column grid ([lon.tv](https://blog.lon.tv/2026/04/12/the-at4k-launcher-for-google-tv-and-android-tv-brings-an-ad-free-experience-no-rooting-required/)).
- **AT4K setup and complaints:** It takes over Home through accessibility, with no root ([lon.tv](https://blog.lon.tv/2026/04/12/the-at4k-launcher-for-google-tv-and-android-tv-brings-an-ad-free-experience-no-rooting-required/)). The reviewer's only complaint was the custom-image menu.
- **Where new installs appear in AT4K:** unverified.
- **Kyu Launcher layout:** Roku-style, with a left sidebar of folders and a 3×3 app grid on Home. A default "Apps" folder exists, and long-press moves an app to another folder ([PCWorld](https://www.pcworld.com/article/3197435/cant-stand-google-tv-make-it-look-like-roku-instead.html)).
- **Kyu complaints:**
  - Having both a "Home" and an "Apps" folder is confusing.
  - Navigation glitches.
  - The reviewer wants Home to jump back to the top, as on Roku.
- **Kyu price:** Free, with a $4 add-on for themes ([PCWorld](https://www.pcworld.com/article/3197435/cant-stand-google-tv-make-it-look-like-roku-instead.html)).

## ATV Launcher / ATV Launcher Pro (DStudio Canada)

- **Developer:** Listed as DStudio Canada. I found no source linking it to "AppsTech" ([search summary](https://alternativeto.net/software/atv-launcher-pro/about)).
- **Layout (v0.1.40, 2026):**
  - A layout editor: press **Menu on any row** to move, hide, delete, restyle or resize it, with a live preview.
  - New sections can go between rows: app collections, folders, inputs, widgets, Watch Next and Recommended.
  - 12 row styles (dock, posters, hero banners, carousels, vertical grids) and 7 tile layouts.
  - Each row gets its own background, border, spacing, corner radius and tile size.
  - "Screen breaks" split long layouts into pages ([TuttoAndroid](https://www.tuttoandroid.net/news/2026/09/01/atv-launcher-pro-editor-layout-android-tv-1170418/)).
- **v0.1.41:** Fixed row arrangements, widgets placed inline in rows (weather, clock, Watch Next), and a modular status bar ([Digg summary](https://digg.com/tech/keab6yv9), [SmartWorld](https://www.smartworld.it/news/atv-launcher-0141-novita-android-tv-google-tv.html)).
- **Other features:** A "Home Button Redirect" option for TVs that block launcher takeover ([TuttoAndroid](https://www.tuttoandroid.net/news/2026/09/01/atv-launcher-pro-editor-layout-android-tv-1170418/)).
- **Default organisation:** One source describes a single row of recent apps with the drawer one click away ([Unstore](https://unstore.io/discover/best-android-tv-launcher-apps/)) (unverified for the current version).
- **Widgets:** They work on about 90% of devices, not on some Chinese boxes ([TuttoAndroid](https://www.tuttoandroid.net/news/2026/09/01/atv-launcher-pro-editor-layout-android-tv-1170418/)).
- **Price and ads:**
  - The free version shows ads ([search summary of user reviews](https://alternativeto.net/software/atv-launcher-pro/about)).
  - Pro costs about €3.19 one-time ([TuttoAndroid](https://www.tuttoandroid.net/news/2026/09/01/atv-launcher-pro-editor-layout-android-tv-1170418/)). Other sources say $2.99 or $4.99.
- **Reception:** Play rating around 3.1–3.5 ([search summary](https://appgoblin.info/apps/ca.dstudio.atvlauncher.pro)) (unverified).

## Wolf Launcher (SweenWolf; ATV Launcher derivative)

- **Status:** No longer updated, and some features are broken on current Android TV, Google TV and Fire TV. TROYPOINT recommends ATV Launcher instead ([TROYPOINT](https://troypoint.com/wolf-launcher/)).
- **Organisation:**
  - The home screen shows installed apps, including sideloaded ones, in "sections".
  - Hover an app > Options (≡) button > Configure to switch that tile between banner, vertical or horizontal display, show or hide the icon, change its size and set its background colour ([TROYPOINT](https://troypoint.com/wolf-launcher/)).
  - This per-tile treatment is one answer to phone apps that have no banner.
- **Praise:** Users could create categories, set icon sizes and a black background. Widgets needed USB debugging ([Channels community review](https://community.getchannels.com/t/review-of-wolf-launcher-atv-basic-launcher/27926)).

## Leanback on Fire (rockon999)

- **What it is:** A port of Google's Leanback launcher to Fire TV. Listing apps, launching them and editing the favourites row worked, but it "isn't ready to be a complete replacement" ([AFTVnews](https://www.aftvnews.com/?p=27680)).
- **Layout:** Music and Video sections sit above an Apps list. Readers complained that apps were sorted into Music unpredictably (Spotify in, other audio apps out), that favourites did not save, and that it was slow ([AFTVnews comments](https://www.aftvnews.com/?p=27680)).
- **Status:** The repository was archived in Sept 2023 ([GitHub](https://www.github.com/leanback-on-fire/LeanbackLauncher)).

## Sideload Launcher (Chainfire)

- **Origin (2014):** A grid of the ordinary phone-style launcher icons that Android TV hides, so you can open sideloaded apps ([Chainfire](https://chainfire.eu/articles/889/Sideload_Launcher_for_Android_TV_released), [Android Police](https://www.androidpolice.com/2014/10/23/chainfires-sideload-launcher-lets-android-tv-users-easily-start-sideloaded-apps/)).
- **Version 2.0 (2026):**
  - Favourites and recently-opened rows, and filters at the top by source and by device type (phone vs TV).
  - Icon shape and grid column count are adjustable, and it can be set as the default launcher.
  - No ads or tracking ([Digg summary of Android Authority](https://digg.com/tech/0bea5528-9604-4343-8ba3-862d57500990)).

## HALauncher

- **Layout (2015 review):** Play-Store-like look. Apps are grouped into three rows by compatibility: handheld-only, both, and TV-only. Sideloaded and native apps appear together ([Android Headlines](https://www.androidheadlines.com/2015/08/android-tv-quick-look-halauncher.html)).
- **Other features:** A classic Leanback-style grid with a customisable favourites row, weather and clock on top, and "unobtrusive ads" removable with Pro ([Unstore](https://unstore.io/discover/best-android-tv-launcher-apps/)) (unverified, since that source is thin).

## Sideload Channel Launcher 1–4 / Top TV Launcher 1–2 (DXIdev)

- **Sideload Channel Launcher:** A family of paid launchers with "fully customizable layouts", multiple user profiles, launch on boot and an accessibility button to open them ([BlueStacks listing](https://www.bluestacks.com/campaign/dxidev.sideloadchannel2/en)). SLC3 adds Reddit content, a file manager, wallpaper cycling and GIFs ([android-stats](https://android-stats.com/d/dxidev.sideloadchannel3)).
- **Top TV Launcher:** Listed alongside them by the same developer, and Top TV 2 has a trial ([gist](https://gist.github.com/denilsonsa/80cbb3a14b3bf63de75e6bf81c89ee05)). Feature details: unverified.

## Launcher Manager (helper, not a launcher)

- **Fire TV:** It switched Fire TV to a custom launcher, and Amazon blacklisted it ([AFTVnews](https://www.aftvnews.com/new-method-to-use-custom-launchers-on-fire-tvs-can-disable-amazons-app-blacklist/)). Later workarounds stopped working for commenters by Oct 2024 ([AFTVnews](https://www.aftvnews.com/how-to-install-a-custom-launcher-like-wolf-launcher-on-fire-tv-firestick-or-cube-new-july-2023-forever-loop-method/)).
- **Android/Google TV:** TROYPOINT says it is not needed with Projectivy, which can set itself as the default ([TROYPOINT](https://troypoint.com/launcher-manager)).

## TV Launcher (F-Droid, GPL-3)

- **Layout:** A grid of up to 14 apps plus a permanent "add" tile, on a dark background ([F-Droid](https://f-droid.org/packages/com.tvlauncher)).
- **Organisation:** Ordering is manual through a long-press menu (Open, Move Left, Move Right, App Info, Remove). The picker has search and the filter chips All / Selected / Shortcuts ([F-Droid](https://f-droid.org/packages/com.tvlauncher)).
- **Reception:** Reportedly called "set it and forget it" by r/AndroidTV users ([Droid4x](https://droid4x.com/best-android-tv-launchers/)) (weak source, unverified).

## Basic TV Launcher

- **Layout:** One row of all apps plus a favourites row. "Most basic, simple, and uncustomizable", no ads ([Channels community](https://community.getchannels.com/t/review-of-wolf-launcher-atv-basic-launcher/27926)).
- **Complaint:** It cannot move icons ([same thread](https://community.getchannels.com/t/review-of-wolf-launcher-atv-basic-launcher/27926)).

## Dispatch Launcher

- **Layout:** Rows of content centred on Plex. Every row can be switched off, and unwanted content can be hidden ([Android Authority](https://www.androidauthority.com/dispatch-launcher-android-google-tv-3472797/)).
- **Look:** Big imagery and animations, with High/Medium/Low graphics modes ([search summary](https://medium.com/@dispatchtvdev/dispatch-launcher-a-new-interface-for-android-and-google-tv-a7681946b372)).
- **App organisation:** Not documented (unverified).
- **Price:** 14-day trial, then $9.99 lifetime or $0.99/month ([Android Authority](https://www.androidauthority.com/dispatch-launcher-android-google-tv-3472797/)).

## Stock: Android TV Home (Leanback) and Google TV Home (for comparison)

- **Old Android TV (Leanback):**
  - Apps and Games were separate rows, and icons could not move between them. Shield added a fixed "SHIELD Hub" row.
  - To reorder: long-press Select, move with the arrows, Select to drop, then "Save & Exit". A trash can sits at the bottom for uninstalling ([How-To Geek](https://www.howtogeek.com/250878/how-to-organize-apps-on-android-tv-6.0-and-above/)).
- **Newer Android TV:**
  - A Home tab with suggested content and an Apps tab that lists all installed apps.
  - Rows are reordered by pressing D-pad Left twice on a row > Reorder ([Google](https://support.google.com/androidtv/answer/6121336?hl=en)).
- **Google TV:**
  - A "Your apps" row. Hold Select > Move > Left/Right > Select > Done, or use a "Reorder" tile at the end of the row.
  - An Apps tab browses by category ([Google](https://support.google.com/googletv/answer/10050570?hl=en)).
  - The row's length cap and where new installs land are not documented (unverified).
  - Phone-only sideloaded apps are not shown on Home ([Sony community via search](https://community.sony.hr/t5/android-tv/app-sorting-query/td-p/2381500)).
- **Sony:** Sony's Android TV shows only 50 apps in its "More apps" category, and the rest are hidden ([Sony support](https://www.sony.co.in/electronics/support/articles/00114669)).
- **Ads:** The list curator calls the Google recommendations a "huge unwanted advertisement taking up most of the screen space" ([gist](https://gist.github.com/denilsonsa/80cbb3a14b3bf63de75e6bf81c89ee05)). Shield users got non-removable "Promotional Channels" ([Notebookcheck](https://www.notebookcheck.net/Android-TV-has-ads-in-its-launcher-now.415895.0.html)).

---

## What users value

- **The home screen shows only the apps they choose, with the rest out of the way.**
  - "Letting me decide what deserves to be front and center" ([Android Authority](https://www.androidauthority.com/projectivy-launcher-android-tv-3684205/)).
  - A typical Projectivy setup is a favourites category with everything else hidden ([snippet](https://redlib.hackliberty.org/r/Projectivy_Launcher/comments/1ldhkx3/keep_rows_static_stop_rows_going_up_and_down)).
  - Tech Advisor likes "a simple app grid instead of Google's endless content carousels" ([search summary](https://www.techadvisor.com/article/2984615/google-tv-is-painfully-slow-but-these-5-apps-make-it-bearable-for-me.html)).
- **No ads and no recommendation rows.** This is the main reason people switch ([Unstore](https://unstore.io/discover/best-android-tv-launcher-apps/), [Channels community](https://community.getchannels.com/t/review-of-wolf-launcher-atv-basic-launcher/27926)).
- **User-made groups: categories, rows or folders.**
  - FLauncher's custom categories ("Movies, Live TV, Kids") ([MakeUseOf](https://www.makeuseof.com/organize-android-tv-media-apps-with-flauncher/)).
  - AT4K's Apple-TV-style folders ([lon.tv](https://blog.lon.tv/2026/04/12/the-at4k-launcher-for-google-tv-and-android-tv-brings-an-ad-free-experience-no-rooting-required/)).
  - The list curator's wishlist: folders or tags, sorting, sideloaded-app support, more than three items per row, easy App Info and Force Close, clock and date, no ads, no intrusive permissions ([gist](https://gist.github.com/denilsonsa/80cbb3a14b3bf63de75e6bf81c89ee05)).
- **A choice between A-Z and manual order, per group.** FLauncher offers both on each category ([MakeUseOf](https://www.makeuseof.com/organize-android-tv-media-apps-with-flauncher/)).
- **An automatic home for new installs, sorted by TV vs phone.** Projectivy uses "TV apps" and "mobile apps" ([XDA snippet](https://xdaforums.com/t/app-android-tv-projectivy-launcher.4436549/page-4)), FLauncher uses "TV Applications" and "Non-TV Applications", and HALauncher has its compatibility rows ([Android Headlines](https://www.androidheadlines.com/2015/08/android-tv-quick-look-halauncher.html)).
- **Sideloaded phone apps visible and openable.** Sideload Launcher exists for this alone. FLauncher, LTvLauncher and HALauncher advertise it ([Chainfire](https://chainfire.eu/articles/889/Sideload_Launcher_for_Android_TV_released), [BGR](https://www.bgr.com/2140758/best-smart-tv-launchers-you-can-try/)).
- **Remote-friendly editing in place.** ATV Launcher uses "press Menu on any row" ([TuttoAndroid](https://www.tuttoandroid.net/news/2026/09/01/atv-launcher-pro-editor-layout-android-tv-1170418/)). AT4K and Google TV use hold Select to enter a move mode ([lon.tv](https://blog.lon.tv/2026/04/12/the-at4k-launcher-for-google-tv-and-android-tv-brings-an-ad-free-experience-no-rooting-required/), [Google](https://support.google.com/googletv/answer/10050570?hl=en)).
- **Speed on cheap boxes** ([Notebookcheck](https://www.notebookcheck.net/The-Google-TV-launcher-is-mess-of-adverts-but-this-replacement-is-a-clean-beautiful-ad-free-alternative.1018849.0.html), [Unstore](https://unstore.io/discover/best-android-tv-launcher-apps/)).

## Common complaints

- **Setup effort and complexity.**
  - Projectivy is "the most complex" ([PCWorld](https://www.pcworld.com/article/3197435/cant-stand-google-tv-make-it-look-like-roku-instead.html)) with a "long settings menu for first-time setup" ([Unstore](https://unstore.io/discover/best-android-tv-launcher-apps/)).
  - ADB or accessibility steps are needed to take over Home ([Notebookcheck](https://www.notebookcheck.net/The-Google-TV-launcher-is-mess-of-adverts-but-this-replacement-is-a-clean-beautiful-ad-free-alternative.1018849.0.html), [PCWorld](https://www.pcworld.com/article/3197435/cant-stand-google-tv-make-it-look-like-roku-instead.html)).
  - Fire TV blocks launchers ([AFTVnews](https://www.aftvnews.com/how-to-install-a-custom-launcher-like-wolf-launcher-on-fire-tv-firestick-or-cube-new-july-2023-forever-loop-method/)).
- **Category workflows that are hard to find.** Users could not move apps into their own new categories from long-press until Projectivy 4.62 ([snippet](https://redlib.ssps.io/r/Projectivy_Launcher/comments/1kd18nx/need_a_little_help_with_categories)). Kyu's overlapping Home and Apps folders confuse people ([PCWorld](https://www.pcworld.com/article/3197435/cant-stand-google-tv-make-it-look-like-roku-instead.html)).
- **Automatic sorting that guesses wrong.** Leanback on Fire's Music and Video sections caught some apps and missed others ([AFTVnews](https://www.aftvnews.com/?p=27680)). The old stock launcher would not let users move an app between its Apps and Games rows ([How-To Geek](https://www.howtogeek.com/250878/how-to-organize-apps-on-android-tv-6.0-and-above/)).
- **Long and incomplete app lists.**
  - Sony caps "More apps" at 50 ([Sony](https://www.sony.co.in/electronics/support/articles/00114669)).
  - Google TV's single horizontal app row is criticised ([MakeUseOf](https://www.makeuseof.com/organize-android-tv-media-apps-with-flauncher/)).
  - The built-in recents row is considered insufficient ([Unstore](https://unstore.io/discover/best-android-tv-launcher-apps/)).
  - Long, specific Reddit complaints about A-Z-only lists: not found (unverified).
- **System app clutter.** Reviewers hide preinstalled apps first ([Android Authority](https://www.androidauthority.com/projectivy-launcher-android-tv-3684205/)). Shield's own fix is disabling apps in Settings ([NVIDIA](https://nvidia.custhelp.com/app/answers/detail/a_id/3342/~/how-do-i-disable-pre-installed-android-applications-on-shield-portable-%3F)). ADB debloat tools exist for the same reason ([TVSlim](https://github.com/jolabs40/TVSlim)).
- **Missing icons or banners for phone apps.** Grey placeholders on Fire TV ([AFTVnews](https://www.aftvnews.com/?p=38341)). Custom banners reverting in Projectivy ([snippet](https://redlib.ssps.io/r/Projectivy_Launcher/comments/1idtvug/a_big_thank_you_to_the_devs)).
- **Focus and motion.** Projectivy's rows sliding up and down as focus changes rows ([snippet](https://redlib.hackliberty.org/r/Projectivy_Launcher/comments/1ldhkx3/keep_rows_static_stop_rows_going_up_and_down)). Users want Home to jump back to the top ([PCWorld](https://www.pcworld.com/article/3197435/cant-stand-google-tv-make-it-look-like-roku-instead.html)).
- **Ads in free tiers and paywalled looks.** ATV Launcher Free shows ads. Wallpapers are premium in Projectivy and AT4K ([BGR](https://www.bgr.com/2140758/best-smart-tv-launchers-you-can-try/), [lon.tv](https://blog.lon.tv/2026/04/12/the-at4k-launcher-for-google-tv-and-android-tv-brings-an-ad-free-experience-no-rooting-required/)).
- **Abandonment.** Wolf Launcher and Leanback on Fire are dead, and users get stranded ([TROYPOINT](https://troypoint.com/wolf-launcher/), [GitHub](https://www.github.com/leanback-on-fire/LeanbackLauncher)).
