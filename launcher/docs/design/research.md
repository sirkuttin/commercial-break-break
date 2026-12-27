# How TV home screens show your apps: research for Commercial Break Launcher

Researched 2026-11-29. I looked at the home screens of Google TV, the older Android TV (what the Shield runs), Fire TV (three generations), Roku, Apple TV, Samsung, LG, Xbox and PlayStation, and at the third-party Android TV launchers (Projectivy, FLauncher and its forks, AT4K, ATV Launcher, Wolf, Leanback on Fire, Sideload Launcher and others). The question was mainly the one you raised: **how should installed apps be shown on the home screen?** Every claim has its source link in the two appendices at the end. Reddit, XDA and the Play Store block automated reading, so user opinions there come from search snippets and articles that quote them; the appendices mark those.

## The short version

1. **There are two ways to show apps, and the grid way is the one people like.** Apple TV and Roku make the home screen *a grid of all your apps* (Apple: 6 across; Roku: 3 or 4 across). There's no separate "all apps" screen to learn. Reviewers call them the cleanest home screens ([Tom's Guide](https://www.tomsguide.com/au/tvs/i-ditched-lgs-webos-smart-platform-for-roku-and-ill-never-go-back), [Six Colors](https://sixcolors.com/member/2023/08/57-app-icons-and-nothing-good-on/)). Everyone else (Google TV, Fire TV, LG, Samsung, Xbox, PlayStation) shows *one row* of apps and needs a second place for the rest. When Fire TV dropped its app grid in 2026, AFTVnews called it "easily the worst" change ([AFTVnews](https://www.aftvnews.com/full-overview-of-the-new-2026-fire-tv-interface-redesign-everything-that-has-changed-and-more/)).
2. **People want to choose the order, and hate tiles that move by themselves.** Every system lets you reorder. The ones that reorder automatically draw complaints: Roku's automatic "App Order" ([Cord Cutters News](https://cordcuttersnews.com/rokus-new-feature-keeps-rearanging-your-home-screen-here-is-how-to-stop-it-on-roku-tvs-and-roku-streaming-players/)), Roku's 2026 home that "changes from day to day" ([Kotaku](https://kotaku.com/its-not-just-you-everyone-is-mad-at-rokus-horrible-update-2000714762)), and PlayStation's recent-only row you can't pin ([Tom's Guide](https://www.tomsguide.com/features/ps5-ui-is-a-mess-heres-what-needs-fixing)).
3. **Moving an app works the same everywhere:** hold Select, choose Move, use the arrows, press Select to drop it (Google TV, Fire TV, Samsung, Apple, Xbox). Our launcher already does this for Favorites.
4. **The first row is "favorites" almost everywhere:** Apple's top row, the old Android TV Favorites row (with a "+" at its end), Fire TV's first 6 apps. That matches the Favorites row you already have.
5. **The TV's own apps are clutter people want out of the way.** Xbox added "Hide system apps" in 2025 ([Xbox Wire](https://news.xbox.com/en-us/2025/05/16/xbox-insiders-get-new-ways-to-personalize-home/)); LG lets you hide preinstalled apps; reviewers of Projectivy hide the preinstalled apps first ([Android Authority](https://www.androidauthority.com/projectivy-launcher-android-tv-3684205/)).
6. **Phone-only apps need a decent look, not a grey box.** Fire TV shows them as plain grey bars ([AFTVnews](https://www.aftvnews.com/full-overview-of-the-new-2026-fire-tv-interface-redesign-everything-that-has-changed-and-more/)); Google TV doesn't show them at all; Projectivy and FLauncher put them in their own "mobile apps" / "Non-TV applications" group automatically ([MakeUseOf](https://www.makeuseof.com/organize-android-tv-media-apps-with-flauncher/)).
7. **Third-party launchers that people praise keep it simple:** a small set of chosen apps up top, everything else in automatic groups below. The two newest ad-free ones, AT4K and Arc Launcher (2026), are exactly "rows on top, a grid of apps below, the page scrolls" ([lon.tv](https://blog.lon.tv/2026/04/12/the-at4k-launcher-for-google-tv-and-android-tv-brings-an-ad-free-experience-no-rooting-required/)). Projectivy is praised for freedom but called "the most complex" to set up ([PCWorld](https://www.pcworld.com/article/3197435/cant-stand-google-tv-make-it-look-like-roku-instead.html)).
8. **Small things users ask for:** Home (or Back) should jump to the top of the page ([PCWorld](https://www.pcworld.com/article/3197435/cant-stand-google-tv-make-it-look-like-roku-instead.html)); rows shouldn't jump around as you move between them (a common Projectivy complaint); a clock on the home screen (AFTVnews misses it on Fire TV).
9. **Ads are the biggest source of anger,** especially when added after you bought the device: the Shield's 2021 update (92% of 2,822 readers "hate" the ads, [Android Authority](https://www.androidauthority.com/nvidia-shield-tv-ads-1239563/)), ads in Google TV's "Apps only" mode, Fire TV putting an ad between the menu and your apps. The lesson: **nothing between Home and your apps**, which is already your rule.

## Each one in a few lines

| Home screen | How your apps are shown | Getting to all apps | What's liked | What's disliked |
|---|---|---|---|---|
| **Apple TV** | Grid of all apps, 6 across; top row is special (shows a preview); folders | It *is* all apps | Cleanest, no ads in the grid, you control it | TV app and home overlap; no widgets |
| **Roku** (classic) | Grid of all apps, 3 across (4 with small tiles); also inputs | It *is* all apps | Simple; often recommended over LG | Ads beside the grid; 2026 redesign and automatic app order hated |
| **Google TV** | One "Your apps" row under content rows, about 10 visible | "Add apps" tile at the end, Apps tab | All apps in the row since 2024, Reorder tile | Apps are too far down; ads everywhere |
| **Android TV** (Shield) | Favorites row at the top with a "+" tile; channel rows below | Apps icon left of Favorites; hold Home for a side list | Choose your favorites | 2021 ad banner; "too confusing" |
| **Fire TV 2020** | 6 apps in the top bar; Recent Apps row | "…" opens a grid | Short | Grid hard to reach |
| **Fire TV 2026** | One long row under an ad banner, about 10 visible | No grid any more | Every app in one row | Lost the grid, ad in the way |
| **Samsung** | Apps section/tab, row of apps; old: bar at the bottom over live TV | Apps tab | Old bar over live TV was loved | New full-screen home; ads can't be turned off |
| **LG** | Apps row among many rows incl. an ad banner | Row, "Edit" at its end | Hide preinstalled apps | "Looks cluttered"; ad takes a third of the screen |
| **Xbox** | Recently used row (9), up to 3 pinned at its front | "My games & apps" library | Hide system apps, fewer tiles option | Promotional rows |
| **PlayStation** | Recently played row (9), can't pin | Library tile at the end | | "UI is a mess"; row too short |
| **Projectivy** | Rows you design; by default one row of all apps; TV and mobile apps auto-grouped | All apps panel | Ad-free, you decide what's up front | Complex setup; rows jump around |
| **FLauncher** | Groups, each a row or a grid, A to Z or your order | Everything is on home | Quiet, open source, phone apps first-class | Little theming |
| **AT4K / Arc** (2026) | Favorites bar, then a grid of apps 5 across (Apple-style); page scrolls | It *is* all apps | Ad-free, clean, folders | Few reviews yet |

## What this means for our launcher

- **Show all apps on the home screen as a grid under the two rows you already have**, rather than one long row plus a separate All apps screen. That's Direction B in the mockups, and the prototype.
- **Order:** apps you installed first, then the TV's own apps ("Came with the TV"), then Games, then Phone apps as small icons. A to Z inside each group until you move something; after that your order sticks and new apps go at the end. Never reorder by usage.
- **Same Move as everywhere else:** hold Select, Move, arrows, Select.
- **Back goes to the top**, Home goes to the top; the page moves by whole lines and only when it must.
- **Keep:** no ads ever, clock in the corner, Settings in a side panel, hold Back for Sleep.
- **Not now** (good ideas from the research for later cards): folders (Apple, AT4K), a "Move to front" menu item (Fire TV, Roku), an option to hide the "Came with the TV" group entirely (Xbox).

The full notes follow: Appendix A covers the TV platforms, Appendix B the third-party launchers.

---

# Appendix A: TV platforms in detail

Research date 2026-11-29. Every claim has a source link. "(unverified)" marks things I believe but could not confirm from a source, or that only appeared in reader comments. Version details change often (several platforms are in staged rollouts), so dates are given where known.

---

## 1. Google TV (current, 2024-2026)

**1. How installed apps are shown and ordered**
- Installed apps sit in a horizontal **"Your apps" row** on the home (For you) tab, below the content rows at the top. You "scroll down to the 'Your apps' row" ([Google help](https://support.google.com/chromecast/answer/12390692?hl=en)).
- Before March 2024 the row showed **only 12 apps** before you had to open the full list ([How-To Geek](https://www.howtogeek.com/694783/how-to-customize-the-google-tv-home-screen/); [SamMobile, Nov 2023](https://sammobile.com/news/google-tv-homescreen-circular-app-icons)).
- In the March 2024 refresh the row "now shows all of your apps". Icons became smaller and **circular**, and **just under 10 fit on screen at once, up from 7** ([9to5Google, 2024-03-06](https://9to5google.com/2024/03/06/chromecast-google-tv-homescreen-update-2024/)).
- Order is user-set (see 2). I could not confirm the default order for newly installed apps (unverified).
- It is a single row, not a grid.

**2. Favorites / pinning**
- There is no separate favourites row. The order of "Your apps" is the favourites mechanism.
- To move an app: **hold Select until a menu appears, choose Move, press Left/Right, press Select to drop it, then choose Done** to save ([Google help](https://support.google.com/chromecast/answer/12390692?hl=en)). How-To Geek's version ends with pressing Back to finish ([How-To Geek](https://www.howtogeek.com/694783/how-to-customize-the-google-tv-home-screen/)).
- Alternatively, select the **"Reorder" tile at the end of the row** ([Google help](https://support.google.com/googletv/answer/10050570?hl=en)).

**3. Reaching "all apps"**
- The end of the row has two tiles, **"Reorder" and "Add apps"**. "Add apps" opens the Apps tab, not the Play Store ([9to5Google](https://9to5google.com/2024/03/06/chromecast-google-tv-homescreen-update-2024/)).
- Before 2024 there was a **"See all"** option on the row that opened the full list ([How-To Geek](https://www.howtogeek.com/694783/how-to-customize-the-google-tv-home-screen/)).
- The **Apps tab** at the top is for discovery. It has app categories and "Apps from my other devices" ([Google help](https://support.google.com/googletv/answer/10050570?hl=en)). It is not a plain grid of installed apps.
- The late-2025 redesign cut the tabs down to **Home, Live and Apps** ([9to5Google, 2025-11-13](https://9to5google.com/2025/11/13/google-tv-homescreen-redesign-2025/)).

**4. Focus behaviour**
- Pressing Home lands on the For you/Home tab with the hero carousel at the top (unverified exact focus target).
- Tom's Guide complained that you must "click down twice (or right, thrice) to get to your actual apps" ([Tom's Guide](https://www.tomsguide.com/news/chromecast-with-google-tv-flaw)).
- I could not find documentation on how far a focused tile enlarges or whether focused apps get a label (unverified).

**5. Top bar**
- Left: tabs. Right: **search, settings gear and Google TV logo**. The gear and the mic are tabs you slide onto rather than buttons you click ([9to5Google, 2023](https://9to5google.com/2023/03/09/google-tv-quick-settings-redesign/)).
- The 2025 redesign has icons for **search, screensaver and quick settings**, plus a **profile menu** that holds watchlist, library, services and content preferences ([9to5Google 2025](https://9to5google.com/2025/11/13/google-tv-homescreen-redesign-2025/)).

**6. Settings access**
- Settings opens a **side-panel quick settings dashboard** first ([9to5Google](https://9to5google.com/2023/03/09/google-tv-quick-settings-redesign/)). The panel shows the day, date and time top-left, shortcuts to full settings and the account switcher, and a 2x2 grid of tiles (Screensaver, Wi-Fi, Accessibility, Bluetooth).
- **Long-pressing Home** opens the Home panel through that dashboard ([Google help](https://support.google.com/chromecast/answer/15158065?hl=en)).

**7. Density**
- The page scrolls vertically through: hero carousel, content rows, Your apps, and more rows. About 10 app icons fit across the screen ([9to5Google](https://9to5google.com/2024/03/06/chromecast-google-tv-homescreen-update-2024/)).

**8. Clutter control**
- **Apps only mode** (profile > Settings > Accounts & Sign In > account) hides recommendations ([How-To Geek](https://www.howtogeek.com/694783/how-to-customize-the-google-tv-home-screen/)). On Sony sets it also disables system-wide search and Google Assistant ([Android Authority via search](https://www.androidauthority.com/google-tv-ads-projectivy-launcher-3573626)).
- Apps without a TV banner: Android TV apps must provide a **320x180 banner** (or an adaptive 16:9 banner) and a `LEANBACK_LAUNCHER` activity ([Android TV checklist](https://developer.android.com/training/tv/publishing/checklist); [TV icon guidelines](https://developer.android.com/design/ui/tv/guides/system/tv-app-icon-guidelines)). Apps without a leanback activity don't appear on the home screen (unverified for Google TV specifically).

**9. Ads**
- The rotating top carousel mixes recommended and "Sponsored" items.
- In October 2024 Google added a **large rotating ad at the top of the grid in Apps only mode** in several European countries ([9to5Google](https://9to5google.com/2024/10/29/google-tv-apps-only-ads-expansion/); [AFTVnews](https://www.aftvnews.com/google-tvs-apps-only-mode-now-shows-ads-in-more-countries/)).
- Google surveyed users on whether the ad volume was "acceptable" ([9to5Google](https://9to5google.com/2024/11/18/google-tv-homescreen-ads-survey/)).

**10. Praise and complaints**
- Praise: the March 2024 change, which put every app in the row with reorder and add buttons ([9to5Google](https://9to5google.com/2024/03/06/chromecast-google-tv-homescreen-update-2024/)). A 2025 commenter found the redesign confusing for about a week, then fine ([9to5Google 2025](https://9to5google.com/2025/11/13/google-tv-homescreen-redesign-2025/)).
- Complaints: apps sit too far down; ads keep spreading (TechRadar: ["Google TV's ad creep wouldn't be acceptable on Android phones"](https://techradar.com/features/google-tvs-ad-creep-wouldnt-be-acceptable-on-an-android-phone)). Android Authority recommends the third-party Projectivy launcher to get away from the ads ([Android Authority](https://www.androidauthority.com/google-tv-ads-projectivy-launcher-3573626)).

---

## 2. Android TV stock launcher (pre-Google TV; Oreo-era "TV launcher", plus the 2021 update)

**1. How installed apps are shown and ordered**
- Since Android 8.0 the **top row is the "Favorites" row**, just below the search box. **"You can select the exact apps that appear here, as well as their order"** ([AFTVnews, 2017](https://www.aftvnews.com/?p=21515)).
- Below it come the **Play Next / Watch Next** row and one row ("Channel") per app ([AFTVnews](https://www.aftvnews.com/?p=21515); [Android dev blog](https://android-developers.googleblog.com/2017/12/phasing-out-legacy-recommendations-on.html)).
- Before Oreo (Leanback, 5.0-7.x) there was a single recommendations row at the top, with Apps and Games rows of banners below it ([Android dev docs](https://developer.android.com/training/tv/discovery/recommendations)).

**2. Favorites / pinning**
- Add a favourite by scrolling to the **"+" tile at the end of the first row**, which opens the installed-apps list ([Beebom](https://beebom.com/customize-your-android-tv-home-screen/amp/)). Sony's manuals call the action **"Add app to favorites"**.
- **Pressing and holding Enter** on a favourite lets you change its position or remove it ([Sony support via search](https://www.sony.co.uk/electronics/support/televisions-projectors-lcd-tvs-android-/articles/00201152)).
- I found no documented maximum number of favourites (unverified).

**3. Reaching "all apps"**
- A circular **"Apps" icon on the left** of the favourites row opens a **grid of installed apps** to the right, and you can reorder within it ([AFTVnews 2017](https://www.aftvnews.com/?p=21515)).
- On Shield, **holding Home opens a side menu listing all installed apps** ([Android Headlines, 2018](https://www.androidheadlines.com/2018/05/android-tv-a-closer-look-at-oreo-on-the-nvidia-shield.html)). The same menu lets you move apps, remove them from home, or uninstall them ([Beebom](https://beebom.com/customize-your-android-tv-home-screen/amp/)).
- Google's current help page describes an **Apps tab** that shows "all the apps you've installed" ([Google help](https://support.google.com/androidtv/answer/6121336?hl=en)).

**4. Focus behaviour**
- Rows can be reordered: "press the D-pad left twice, select the Reorder icon" ([Google help](https://support.google.com/androidtv/answer/6121336?hl=en)). This shows that each row has controls docked to its left.
- Focus landing on Home press, tile enlarge and labels: not documented in what I found. From memory, the focused tile scales up and shows its app name (unverified).

**5. Top bar**
- Search sits at the top-left ([AFTVnews](https://www.aftvnews.com/?p=21515)). Notifications, inputs, network, settings gear and clock sit at the top right (unverified; not described in sources found). Android Headlines says notifications became "more prominent" in Oreo ([Android Headlines](https://www.androidheadlines.com/2018/05/android-tv-a-closer-look-at-oreo-on-the-nvidia-shield.html)).

**6. Settings access**
- **Holding Back opens Settings as an overlay**, with "Sleep now" near the top ([Android Headlines](https://www.androidheadlines.com/2018/05/android-tv-a-closer-look-at-oreo-on-the-nvidia-shield.html)). The gear opens a right-side panel (unverified).

**7. Density**
- The page scrolls vertically. Android Headlines noted that **"fewer apps fit on screen at once, so you scroll more"** ([Android Headlines](https://www.androidheadlines.com/2018/05/android-tv-a-closer-look-at-oreo-on-the-nvidia-shield.html)).

**8. Clutter control**
- **Settings > Device preferences > Home screen > Customize channels** turns rows on or off ([Google help](https://support.google.com/androidtv/answer/6121336?hl=en)).
- Each new app may add one default channel automatically. Other channels need the user's approval ([AFTVnews](https://www.aftvnews.com/?p=21515); [Android dev docs](https://developer.android.com/training/tv/discovery/recommendations)).

**9. Ads**
- In June 2021 an Android TV Home update added **large banner ads covering roughly the top half of the screen**, some autoplaying video and audio. Shield owners had paid for an ad-free device ([Gizmodo](https://gizmodo.com/nvidia-shield-tv-owners-are-pissed-about-the-banner-ads-1847185249); [AFTVnews, 2021-06-28](https://www.aftvnews.com/?p=37006)).

**10. Praise and complaints**
- The 2021 update was hated. The Android TV Home Play Store listing fell to **1 star**, and in Android Authority's poll of 2,822 readers, **92% said they hate the ads** ([Android Authority](https://www.androidauthority.com/nvidia-shield-tv-ads-1239563/)).
- TechRadar's take on the Oreo layout: ["probably still too confusing"](https://techradar.com/news/android-tv-gets-a-new-look-with-android-o-but-it-may-still-be-too-confusing).

---

## 3. NVIDIA Shield

- Shield runs **stock Android TV**, not full Google TV. The 2021 Android TV Home update gave it "a partial version of Google TV's interface", with a **Discover tab** and banner ads ([AFTVnews](https://www.aftvnews.com/?p=37006); [Android Authority](https://www.androidauthority.com/nvidia-shield-tv-ads-1239563/)).
- Since then everything in the Android TV section applies: favourites row, Apps grid, hold-Home app list, hold-Back settings.
- Workarounds users cite: uninstall the Android TV Home update (Settings > Apps > System apps), turn off Play Store auto-update, or **install a third-party launcher** ([Android Authority](https://www.androidauthority.com/nvidia-shield-tv-ads-1239563/)).
- Recent software (9.2 in 2025, 9.2.4 in February 2026) was quality-of-life work with no launcher change I could find ([9to5Google](https://9to5google.com/2025/02/05/nvidia-shield-tv-9-2-update-changelog/); [NVIDIA release notes](https://www.nvidia.com/en-us/shield/software-update/)).
- With the Oreo update, **holding Home became the "gateway to all apps"** via the side menu ([Android Headlines](https://www.androidheadlines.com/2018/05/android-tv-a-closer-look-at-oreo-on-the-nvidia-shield.html)).

---

## 4. Amazon Fire TV

There are three generations to keep apart:
- **(a) Pre-2020:** a "Your Apps & Channels" row on the home page.
- **(b) 2020-2025:** an app row of about 6 icons in the centre navigation bar.
- **(c) 2025-2026 redesign:** one long app row below the content.

**1. How installed apps are shown and ordered**
- (a) The home page had a **"Your Apps & Channels" row**, renamed from "Your Apps & Games" in 2018. Amazon Channel subscriptions appeared in it as tiles too ([AFTVnews 2018](https://www.aftvnews.com/?p=28415)).
- (b) The December 2020 interface put **6 apps** in the navigation bar, next to Home/Find/Live and the profile ([AFTVnews](https://www.aftvnews.com/?p=35492); [TechCrunch 2020](https://techcrunch.com/2020/09/24/amazon-redesigns-fire-tv-introduces-new-fire-tv-stick-and-low-cost-fire-tv-stick-lite)).
  - A **"Recent Apps" row**, third on the page, showed recently used apps ([AFTVnews](https://www.aftvnews.com/?p=35492)).
  - Highlighting one of the 6 apps showed **"App Peek"**, a preview of that app's content.
- (c) From late 2024 (tests) and February 2026 (rollout), apps form **one row below the hero ad and the first recommendation row**. It shows **about 10-10.5 apps at once versus 6 before**, and scrolls through every installed app (the author got through 70 apps in about 6 seconds) ([AFTVnews 2024](https://www.aftvnews.com/?p=44103); [AFTVnews 2026 overview](https://www.aftvnews.com/full-overview-of-the-new-2026-fire-tv-interface-redesign-everything-that-has-changed-and-more/)).
  - Apps **can't be sorted by recency**, and the "Recently used" row is gone ([PCWorld, 2026-03-26](https://www.pcworld.com/article/3099205/fire-tvs-biggest-update-in-years-and-how-to-deal-with-it.html)).

**2. Favorites / pinning**
- 2018: highlight an item, press **Menu, then "Move"**. There was a "move to front" option, and you could push channels to the end ([AFTVnews 2018](https://www.aftvnews.com/?p=28415)).
- 2019: a **"Pin to Front" / "Unpin"** option, also via Menu. Pinned items go first, and new or unpinned apps go "immediately after the last pinned app". To get a custom order you had to unpin everything and re-pin in reverse order ([AFTVnews 2019](https://www.aftvnews.com/?p=33023)).
- A later update brought back "Move" and "Move to front" ([search summary of AFTVnews](https://www.aftvnews.com/?p=33023)).
- 2020: in the app grid, **the first 6 apps are visually separated** to show they are the ones in the nav bar. Reorder with **Menu**, or **hold Select to pick up and move** ([AFTVnews](https://www.aftvnews.com/?p=35492)).
- Amazon help: press Menu, or **hold Select** on the "New Fire TV Experience", then choose **"Move or Reorder"** ([Amazon help](https://digprjsurvey.amazon.com/csad/help/node/GEE43R7R6NPT4MRA)).
- 2026: **hold Select, then "Move"**. The Menu button no longer opens app options ([AFTVnews 2026](https://www.aftvnews.com/full-overview-of-the-new-2026-fire-tv-interface-redesign-everything-that-has-changed-and-more/)). The old pinned-favourites limit of **6** is gone ([PCWorld](https://www.pcworld.com/article/3099205/fire-tvs-biggest-update-in-years-and-how-to-deal-with-it.html)).

**3. Reaching "all apps"**
- Pre-2020: **hold Home, then "Apps"** opened the grid ([AFTVnews 2019](https://www.aftvnews.com/?p=33023)). A "See All" tile at the end of the row is widely remembered, but I could not confirm it (unverified).
- 2020: a **"…" icon** in the nav bar opened the full grid. AFTVnews criticised it because the menu list doesn't scroll ([AFTVnews](https://www.aftvnews.com/?p=35492)). Amazon help also points to an "Applications" icon at the right end of the nav bar ([Amazon help](https://digprjsurvey.amazon.com/csad/help/node/GEE43R7R6NPT4MRA)).
  - An **"All Your Apps"** button at the bottom of the grid led to the Appstore list, where hidden apps could be found again ([AFTVnews](https://www.aftvnews.com/?p=35492)).
- 2026: **the app grid is gone**. Installed apps exist only in the home row and in Settings > manage apps. Holding Home no longer offers "Apps", and the remote's Apps button opens the Appstore's featured list ([AFTVnews 2026](https://www.aftvnews.com/full-overview-of-the-new-2026-fire-tv-interface-redesign-everything-that-has-changed-and-more/)).

**4. Focus behaviour**
- 2020: the first app was **2 presses right** of Home ([AFTVnews 2024](https://www.aftvnews.com/?p=44103)).
- 2026: Home opens on the nav bar. Pressing down lands on the **ad banner**, which you must pass through to reach the apps (one more press than before). Pausing on the banner expands it to nearly full screen ([AFTVnews 2026](https://www.aftvnews.com/full-overview-of-the-new-2026-fire-tv-interface-redesign-everything-that-has-changed-and-more/)).
- App Peek (a preview when an app tile is focused) was removed ([PCWorld](https://www.pcworld.com/article/3099205/fire-tvs-biggest-update-in-years-and-how-to-deal-with-it.html)).

**5. Top bar**
- 2026: a menu icon, then Home, Live, Search, Movies, TV Shows, News, Sports and seasonal tabs. "My Stuff" moved to the Menu button ([PCWorld](https://www.pcworld.com/article/3099205/fire-tvs-biggest-update-in-years-and-how-to-deal-with-it.html); [AFTVnews 2026](https://www.aftvnews.com/full-overview-of-the-new-2026-fire-tv-interface-redesign-everything-that-has-changed-and-more/)).
- 2020: profile icon plus Home/Find/Live/Library and the 6 apps ([TechCrunch](https://techcrunch.com/2020/09/24/amazon-redesigns-fire-tv-introduces-new-fire-tv-stick-and-low-cost-fire-tv-stick-lite)).
- AFTVnews wants a home screen clock and doesn't have one ([AFTVnews 2026](https://www.aftvnews.com/full-overview-of-the-new-2026-fire-tv-interface-redesign-everything-that-has-changed-and-more/)).

**6. Settings access**
- 2026: **hold Home** opens a right-side panel with display, audio, sleep timer and smart home controls, and it works during playback. **Hold Menu** gives profile, store and settings shortcuts. PCWorld calls the split unintuitive ([PCWorld](https://www.pcworld.com/article/3099205/fire-tvs-biggest-update-in-years-and-how-to-deal-with-it.html)).
- Full Settings is a full-screen grid.

**7. Density**
- 2026: ad banner, one content row, the app row (about 10 visible), then more rows. Vertical scroll.

**8. Clutter control**
- 2020: **"Remove from your apps"** hides an app for the current profile without uninstalling it. Amazon's own apps can't be hidden ([AFTVnews](https://www.aftvnews.com/?p=35492)).
- **Sideloaded apps without a banner show as plain gray bars** ([AFTVnews 2026](https://www.aftvnews.com/full-overview-of-the-new-2026-fire-tv-interface-redesign-everything-that-has-changed-and-more/)).

**9. Ads**
- A **large sponsored hero** at the top, plus a big banner further down ([PCWorld](https://www.pcworld.com/article/3099205/fire-tvs-biggest-update-in-years-and-how-to-deal-with-it.html)).
- Video and audio autoplay can be turned off in Settings > Preferences > Featured Content.

**10. Praise and complaints**
- AFTVnews calls the missing app grid **"easily the worst" change**, because it forces more time on the ad-filled home. The author likes having every app in one row ([AFTVnews 2026](https://www.aftvnews.com/full-overview-of-the-new-2026-fire-tv-interface-redesign-everything-that-has-changed-and-more/)).
- Readers called moving the apps down "ridiculous and unintuitive". One reader was won over by 10 apps per row ([AFTVnews 2024 comments](https://www.aftvnews.com/?p=44103)).

---

## 5. Roku

**1. How installed apps are shown and ordered**
- Classic Roku: a **left menu plus a grid of app tiles, 3 columns wide** ([PCWorld](https://www.pcworld.com/article/2357968/4-simple-steps-to-improve-roku-home-screen.html)).
- TechRadar describes the classic grid as **3 columns x 4 rows (12 tiles)**. The "smaller" setting gives **4x4 (16)** ([TechRadar via search](https://www.techradar.com/televisions/roku-could-be-planning-to-make-its-smart-tv-menu-bigger-and-better)). My recollection is that about 3 full rows (9 tiles) are fully visible on a 1080p screen (unverified).
- Order is user-set. Roku tested an **automatic "App Order"** that reorders by use. Users report the "Manual" setting doesn't always hold, or is missing ([Roku Community](https://community.roku.com/t5/Features-settings-updates/App-Order-keeps-changing-even-though-it-is-set-to-Manual/m-p/984734); [Cord Cutters News](https://cordcuttersnews.com/rokus-new-feature-keeps-rearanging-your-home-screen-here-is-how-to-stop-it-on-roku-tvs-and-roku-streaming-players/)).
- **HDMI inputs appear as tiles in the same grid** ([Roku support](https://support.roku.com/article/why-does-my-roku-home-screen-look-different)).
- New apps go to the end of the grid by default (unverified). One user reports new apps appearing on top ([Roku Community](https://community.roku.com/t5/Features-settings-updates/New-APPs-appearing-on-top-of-my-arranged-Apps/m-p/1007005)).

**2. Favorites / pinning**
- There is no separate favourites row. The grid order is the favourites.
- To move: **highlight the tile, press * (Star), choose "Move app" (or "Move app to the top"), move with the arrows, press OK**, one tile at a time ([Roku support](https://support.roku.com/article/why-does-my-roku-home-screen-look-different); [Roku Community](https://community.roku.com/t5/Channels-viewing/Any-way-to-arrange-the-display-of-channels-on-the-Home-page/m-p/942925)).
- The order is stored per device ([SlashGear](https://www.slashgear.com/1657341/roku-home-screen-move-apps-channels/)).
- The 2026 home adds **Quick Access**, a row near the top that Roku fills automatically from usage. Users can add or remove items with Star ([Roku support](https://support.roku.com/article/why-does-my-roku-home-screen-look-different)).

**3. Reaching "all apps"**
- The grid is the full list, so there is no separate screen.
- In the 2026 layout the grid sits in an **"Apps" section further down the page**. A missing app is added through Search ("Add App") ([Roku support](https://support.roku.com/article/why-does-my-roku-home-screen-look-different)).

**4. Focus behaviour**
- Classic: Home lands on the left menu ("Home") with the grid to the right (unverified).
- 2026: the side menu stays collapsed until you press Left ([Roku support](https://support.roku.com/article/why-does-my-roku-home-screen-look-different)).
- The focused tile gets a highlight frame (unverified).

**5. Top bar / status**
- Classic: there is no real top bar. Search, Settings, Live TV and similar sit in the left menu, and the clock is at the top right (unverified).
- 2026: press Left to open the collapsed Home Screen Menu with the same items ([Roku support](https://support.roku.com/article/why-does-my-roku-home-screen-look-different)).

**6. Settings access**
- Settings is a left-menu item that opens a full-screen, Roku-style column menu (unverified).

**7. Density**
- 12 tiles (3x4), or 16 (4x4) with "Smaller" tiles, in a vertically scrolling grid ([PCWorld](https://www.pcworld.com/article/2357968/4-simple-steps-to-improve-roku-home-screen.html)).

**8. Clutter control**
- **Settings > Home Screen** has these options ([PCWorld](https://www.pcworld.com/article/2357968/4-simple-steps-to-improve-roku-home-screen.html); [Roku support](https://support.roku.com/article/why-does-my-roku-home-screen-look-different)):
  - Tile Size
  - Recommendation Row: Hide
  - Shortcuts: untick
  - Menu Items: hide Live TV, Featured Free and others
  - Quick Access: hide (the App Grid then takes its place)

**9. Ads**
- **Banner ads under the left menu cannot be hidden** ([PCWorld](https://www.pcworld.com/article/2357968/4-simple-steps-to-improve-roku-home-screen.html)).
- Fast Company says streamers can't buy their way into the new recommendation tiles, but display ads remain on the side and bottom of the sidebar ([Fast Company via search](https://www.fastcompany.com/91548233/why-rokus-iconic-home-screen-finally-got-a-reboot)).

**10. Praise and complaints**
- The classic grid is famously simple and is often recommended over webOS ([Tom's Guide, "I ditched LG's webOS for Roku"](https://www.tomsguide.com/au/tvs/i-ditched-lgs-webos-smart-platform-for-roku-and-ill-never-go-back)).
- The June 2026 redesign drew backlash, summarised in Kotaku's headline ["everyone is mad"](https://kotaku.com/its-not-just-you-everyone-is-mad-at-rokus-horrible-update-2000714762):
  - HDMI inputs are no longer pinned at the top.
  - The layout changes from day to day.
  - A Reddit user: "cannot change the position of apps"
  - A Reddit workaround thread restores the old look ([r/Roku](https://www.reddit.com/r/Roku/comments/1ufv4cn/heres_how_to_make_the_new_home_screen_look_more/)).

---

## 6. Apple tvOS (17, 18, 26)

**1. How installed apps are shown and ordered**
- Apps form a **grid of landscape rounded-rectangle icons** (800x480 px source, layered for the parallax effect) ([HIG App icons](https://developer.apple.com/design/human-interface-guidelines/app-icons)).
- tvOS 17 shrank the icons from **5 to 6 per row** ([Apple "What's new in tvOS 17"](https://support.apple.com/en-lb/guide/tv/atvb457e13ae/17.0/tvos); [Six Colors](https://sixcolors.com/member/2023/08/57-app-icons-and-nothing-good-on/); the exact count is from a [MacRumors forum](https://forums.macrumors.com/threads/tvos17-small-clock.2406889/page-2) comment).
- Order is fully user-arranged. New apps go to the end of the grid (unverified).
- The **top row is special**. Apple's HIG calls it the **"Dock"**: when an app in it is focused, the area above (the **Top Shelf**) shows that app's content ([HIG Top Shelf](https://developer.apple.com/design/human-interface-guidelines/top-shelf)).

**2. Favorites / pinning**
- Favouriting means putting the app in the top row. Apple: "Place your favorite apps on the top row … when they're highlighted, you see a preview" ([Apple support](https://support.apple.com/guide/tv/atvbad14dc6a/tvos)).
- To move an app: **press and hold the clickpad on the app, choose "Edit Home Screen", drag it, then press the clickpad centre to save** ([Apple support](https://support.apple.com/guide/tv/atvbad14dc6a/tvos)).
- **Folders**:
  - Create: hold, then **Move to > New Folder**, and name it.
  - Add an app: Move to > [folder].
  - Take an app out: Move to > Home Screen.
  - A folder is deleted when its last app is removed ([Apple support](https://support.apple.com/guide/tv/atvbad14dc6a/tvos)).
- **One Home Screen** syncs the layout across Apple TVs (default profile only) ([Apple support](https://support.apple.com/guide/tv/atvbad14dc6a/tvos)).

**3. Reaching "all apps"**
- The Home Screen *is* the full list of apps (grid plus folders). There is no separate drawer.

**4. Focus behaviour**
- Focused icons **lift up, sway with the touch surface and light up (parallax)**. The system may crop the edges as the icon scales, so keep a safe zone ([HIG App icons](https://developer.apple.com/design/human-interface-guidelines/app-icons)).
- App names are shown only under the focused icon (unverified, commonly observed).
- When the Apple TV app is focused in the Dock, **full-screen previews start playing and "soon the Dock slides away"** ([HIG Top Shelf](https://developer.apple.com/design/human-interface-guidelines/top-shelf)). Swipe up for full-screen previews ([Apple support](https://support.apple.com/guide/tv/atvbad14dc6a/tvos)).
- The TV button can go to either the Home Screen or the TV app, set in Settings (unverified).

**5. Top bar / status**
- tvOS 17 moved status into **Control Center at the top right** (time, active profile, more on demand). It hides during playback ([Apple newsroom via search](https://images.apple.com/newsroom/topics/tv/); [AppleInsider](https://appleinsider.com/inside/tvos-17)).
- The Home Screen has no permanent clock.

**6. Settings access**
- Settings is an app icon on the grid that opens full screen. Control Center is a top-right overlay panel.

**7. Density**
- Top Shelf takes roughly the top half of the screen, followed by rows of 6 icons. The grid scrolls vertically, and the Top Shelf scrolls away when you move down (unverified).
- Top Shelf content sizes ([HIG](https://developer.apple.com/design/human-interface-guidelines/top-shelf)):
  - Static image: 2320x720 pt
  - Sectioned row, poster: 404x608 pt
  - Inset banners: 1940x692 pt

**8. Clutter control**
- Folders, and deleting apps.
- tvOS 26 added a **Sing icon by default; it can be turned off in Settings** ([AppleInsider](https://appleinsider.com/articles/25/06/18/tvos-26-hands-on-sleek-liquid-glass-redesign-new-control-center-and-more)). MJ Tsai notes it can't be deleted ([mjtsai](https://mjtsai.com/blog/2025/06/10/tvos-26-announced/)).
- Every app ships its own TV-shaped icon, so there is no "missing banner" problem.

**9. Ads**
- The Apple TV app's Top Shelf shows "What to Watch" promos by default. You can switch it to "Up Next" via **Settings > Apps > TV > Top Shelf** ([Six Colors](https://sixcolors.com/member/2023/08/57-app-icons-and-nothing-good-on/); [Apple discussions](https://discussions.apple.com/thread/255442233)).
- The HIG tells developers to **"Avoid showing advertisements or prices"** in Top Shelf ([HIG](https://developer.apple.com/design/human-interface-guidelines/top-shelf)).

**10. Praise and complaints**
- Widely praised as the cleanest home screen: an ad-free grid that the user controls.
- tvOS 26 brought Liquid Glass but "doesn't look all that different from tvOS 18" ([PCWorld](https://www.pcworld.com/article/2847724/apple-tv-isnt-changing-much-in-2025.html)).
- Complaints ([Six Colors](https://sixcolors.com/member/2023/08/57-app-icons-and-nothing-good-on/)):
  - The Home Screen and the TV app overlap.
  - Recommendations are poor.
  - There are no widgets.
  - Smart home controls are buried in Control Center.

---

## 7. Samsung Tizen

**1. How installed apps are shown and ordered**
- Old (2016 to about 2022): pressing Home brought up a **bottom launcher bar over live TV**, with "two layers, the launcher on the bottom and a preview on the top" ([iF Design 2016](https://ifdesign.com/en/winner-ranking/project/2016-smart-hub/203663)). It used colourful tiles ([Reviewed](https://televisions.reviewed.com/features/sponsored-content-whats-so-smart-about-samsungs-smart-hub)).
  - Users miss being able to "continue watching while I scroll left and right through these apps" ([Samsung Community](https://community.samsung.com/us/conversations/Projectors-Other-TVs/Bring-back-pop-up-home-screen/us_2680458)).
- Current (Tizen 7/8 onward): a **full-screen home**. Tizen 8 split it into **"Discover" and "Apps"** sections, with favourite apps, a "Recent" window and Continue Watching, plus a left sidebar ([SamMobile via search](https://www.sammobile.com/opinion/samsung-tv-tizen-9-update-fixes-four-major-issues-i-faced/)).
- Tizen 10 (2026) moves the **sidebar to the top** ([SamMobile](https://www.sammobile.com/opinion/samsung-tv-tizen-9-update-fixes-four-major-issues-i-faced/)).
- Order is user-set (see 2).

**2. Favorites / pinning**
- To move an app: in the **Apps** tab, **hold Select** on the app, press Left/Right, press Select. Or use **"Edit List" at the end of the app list** ([Samsung India](https://www.samsung.com/in/support/tv-audio-video/how-to-move-and-rearrange-apps-in-samsung-tv/); [Samsung Levant](https://www.samsung.com/levant/support/tv-audio-video/how-to-install-and-manage-apps-on-your-samsung-tv/)).

**3. Reaching "all apps"**
- The **Apps** tab/section. SamMobile criticised it for having no search or sort ([SamMobile via search](https://sammobile.com/opinion/hidden-app-store-one-ui-for-samsung-tv-unlike-anything-else)).

**4. Focus behaviour**
- Not documented in sources found (unverified).

**5. Top bar**
- Tizen 8/9 use a left sidebar with search. Tizen 10 moves it to the top ([SamMobile](https://www.sammobile.com/opinion/samsung-tv-tizen-9-update-fixes-four-major-issues-i-faced/)).

**6. Settings access**
- Tizen 9: the Settings quick menu is now a **smaller panel in the lower-left corner**, with adjustable size and transparency, replacing a big centre overlay ([SamMobile](https://www.sammobile.com/opinion/samsung-tv-tizen-9-update-fixes-four-major-issues-i-faced/)).

**7. Density**
- Full-screen, vertically scrolling, with content "strips" filling the space ([Samsung Community, via search](https://us.community.samsung.com/t5/Projectors-Other-TVs/Bring-back-pop-up-home-screen/m-p/2680458)).

**8. Clutter control**
- Pre-installed apps can't be deleted ([Samsung Levant](https://www.samsung.com/levant/support/tv-audio-video/how-to-install-and-manage-apps-on-your-samsung-tv/)).
- Under Start Screen Options you can turn off "Autorun Samsung TV Plus" and "Autorun Last App" ([SamMobile](https://www.sammobile.com/opinion/samsung-tv-tizen-9-update-fixes-four-major-issues-i-faced/)).

**9. Ads**
- RTINGS: Samsung's home ads and sponsored content **can't be disabled** ([RTINGS](https://www.rtings.com/tv/learn/best-smart-features)). Every Samsung TV they have tested shows some ads ([RTINGS ads](https://www.rtings.com/tv/tests/ads-in-smart-tv)).
- Some European users now see banners even in apps-only mode ([TechRadar via search](https://www.techradar.com/televisions/ive-used-samsung-tvs-for-years-and-this-one-important-feature-is-now-the-best-its-ever-been)).

**10. Praise and complaints**
- A moderator says you **can't revert to the old bar**, and users find the new home "far less desirable" ([Samsung Community](https://community.samsung.com/us/conversations/Projectors-Other-TVs/Bring-back-pop-up-home-screen/us_2680458)).
- Another post: a "massive full screen home screen that I can barely customise" ([Samsung community via search](https://r1.community.samsung.com/t5/tv-audio/the-revamped-tizen-os-is-terrible/td-p/23910509)).

---

## 8. LG webOS

**1. How installed apps are shown and ordered**
- Old (webOS 1-5): a **bottom "launcher bar" of app cards over live TV**, similar to Samsung's (unverified; no source fetched).
- webOS 22 onward: a full-screen home. The **webOS 26 home** has 14 numbered zones ([LG developer](https://webostv.developer.lge.com/develop/guides/home-screen)):
  - global tab on the left (guide, search, settings, notifications, account)
  - hero banner
  - Quick Cards
  - **Apps**
  - recent input and recommendations
  - LG Channels
  - Live TV
  - an **inline advertising banner**
  - Shopping, and more rows
- The apps row is user-ordered.

**2. Favorites / pinning**
- **Scroll to the end of the apps row and select "Edit"**, or **long-press an app or the wheel** to enter "Edit App List", then move apps left or right ([Tom's Guide via search](https://www.tomsguide.com/tvs/7-tips-and-tricks-to-make-your-lg-tv-even-better); [BGR](https://bgr.com/2240043/customize-lg-tv-webos/)).
- The edit mode also has a reset-order option (LG Brazil, via search; unverified).

**3. Reaching "all apps"**
- The apps row on the home page. Exact "all apps" screen: unverified.

**4. Focus behaviour**
- Not documented in sources found (unverified). The Magic Remote pointer is an alternative to the D-pad.

**5. Top bar**
- webOS 26 uses a **left global tab** with guide, search, settings, notifications and account ([LG developer](https://webostv.developer.lge.com/develop/guides/home-screen)).

**6. Settings access**
- The gear button opens **Quick Settings**, whose tiles can be added, removed and moved ([BGR](https://bgr.com/2240043/customize-lg-tv-webos/)). Full settings is a separate screen.

**7. Density**
- Many rows; vertical scroll. Tom's Guide says the **banner ad takes about a third of the screen** ([Tom's Guide](https://www.tomsguide.com/au/tvs/i-ditched-lgs-webos-smart-platform-for-roku-and-ill-never-go-back)).

**8. Clutter control**
- webOS 25: **hide pre-installed apps with the eye icon**; delete third-party apps with the trash icon. Card and content rows can also be reordered or hidden ([BGR](https://bgr.com/2240043/customize-lg-tv-webos/)).
- "Home Promotion" and "Content Recommendation" can be turned off ([Tom's Guide](https://www.tomsguide.com/au/tvs/i-ditched-lgs-webos-smart-platform-for-roku-and-ill-never-go-back)).
- Some LG sets have a **Home Style: Updated Home / Basic Home** toggle (Settings > General > Home Settings) ([LG support, via search](https://www.lg.com/us/support/help-library/lg-tv-why-did-my-tv-home-screen-change--20153123016028LST)).

**9. Ads**
- Ads are targeted by viewing history, with no opt-out ([RTINGS via search](https://www.rtings.com/tv/learn/what-is-webos)).
- Screensaver ads were added; they can be disabled ([Thurrott](https://www.thurrott.com/smart-home/310234/lg-starts-showing-screensaver-ads-on-its-smart-tvs)).

**10. Praise and complaints**
- webOS 22 was criticised as cluttered. webOS 23 and 24 improved it ([TechRadar](https://techradar.com/televisions/i-tested-lgs-new-webos-on-its-latest-tvs-and-i-loved-these-3-big-upgrades)).
- Tom's Guide: "it's no secret that webOS looks cluttered".

---

## 9. Xbox (Series X|S dashboard)

**1. How installed apps are shown and ordered**
- The top of Home has a **recently played games and apps row, 9 tiles by default**, ordered by recency ([Thurrott](https://www.thurrott.com/?p=322444)).
- Below it are user-added pins, groups and promotional rows.
- The full list is **My games & apps** (the tile at the end of the recent row; unverified position).

**2. Favorites / pinning**
- Since mid-2025 you can **pin up to 3 games or apps into the recent row** so they stay at its front ([Xbox Wire, 2025-05-16](https://news.xbox.com/en-us/2025/05/16/xbox-insiders-get-new-ways-to-personalize-home/); [Engadget](https://www.engadget.com/gaming/xbox/xbox-will-let-you-pin-up-to-three-favorite-games-to-your-homescreen-200051956.html)).
- Older pins and groups: press **Menu, then "Add to Home"**. To move one, highlight it, **press A, move with the D-pad, press A** ([SlashGear](https://www.slashgear.com/1471780/how-to-customize-your-xbox-x-s-home-screen/)).

**3. Reaching "all apps"**
- **My games & apps** is a full-screen library with a left-side filter list (Games, Apps, Groups, Manage) ([SlashGear](https://www.slashgear.com/1471780/how-to-customize-your-xbox-x-s-home-screen/); layout details unverified).

**4. Focus behaviour**
- Not documented in sources found. The focused tile expands slightly and shows a label (unverified).

**5. Top bar**
- Profile, notifications and clock along the top. The Xbox button opens the Guide, a left-side overlay (unverified).

**6. Settings access**
- Guide overlay > Profile & system > Settings, which is full screen ([SlashGear](https://www.slashgear.com/1471780/how-to-customize-your-xbox-x-s-home-screen/)).

**7. Density**
- 9 tiles in the recent row by default. **"Reduce Tile Count"** lowers it, and there is a tile-size option ([Xbox Wire](https://news.xbox.com/en-us/2025/05/16/xbox-insiders-get-new-ways-to-personalize-home/)).

**8. Clutter control**
- **"Hide System Apps"** removes Settings, Store and similar from the recent row ([Xbox Wire](https://news.xbox.com/en-us/2025/05/16/xbox-insiders-get-new-ways-to-personalize-home/)).
- Path: Settings > General > Personalization > Games & apps ([Thurrott](https://www.thurrott.com/?p=322444)).

**9. Ads**
- Promotional/store rows appear on Home (unverified details).

**10. Praise and complaints**
- The 2025 options were welcomed as decluttering ([gHacks](https://www.ghacks.net/2025/05/19/xbox-is-testing-new-home-screen-customizations/)). I found no dedicated critical review.

---

## 10. PlayStation 5

**1. How installed apps are shown and ordered**
- **One horizontal row of game icons, ordered by recently played**. "Only nine icons will be displayed before the remainders fall off-screen into your game library" ([Tom's Guide](https://www.tomsguide.com/features/ps5-ui-is-a-mess-heres-what-needs-fixing); [GameSpot via search](https://www.gamespot.com/articles/how-to-customize-your-ps5-home-screen/1100-6496418/)).
- Tabs at the top are **Games and Media**, and apps live under Media ([OpenCritic](https://opencritic.com/news/28950/playstation-5-april-system-update-introduces-major-redesign)).

**2. Favorites / pinning**
- The home row can't be pinned or reordered. Kotaku noted the PS4 let you extend the bar and the PS5 doesn't ([Tom's Guide](https://www.tomsguide.com/features/ps5-ui-is-a-mess-heres-what-needs-fixing)).
- "Gamelists" (folders) exist inside the library (single secondary source, [CyberPost](https://cyberpost.co/?p=368748); unverified).

**3. Reaching "all apps"**
- The **Game Library tile at the end of the row** ([Push Square forum](https://www.pushsquare.com/forums/ps5/the_home_screen_needs_to_have_a_longer_row_of_games_or_a_second_row)). It opens a full-screen grid with "Installed" and "Your Collection" tabs.
- The April 2026 beta moves the top into a **ribbon of Games, Library, Media Apps, PS Plus and PS Store tabs (switched with L1/R1)**, and the home row becomes games only ([Push Square](https://www.pushsquare.com/news/2026/04/heres-a-better-look-at-ps5s-redesigned-home-menu-currently-in-beta)).

**4. Focus behaviour**
- When focused, the game icon enlarges, its title appears beside it, and the background turns into the game's key art (unverified; common knowledge).

**5. Top bar**
- Search, settings, profile and clock at the top right (unverified).
- The PS button opens **Control Center**, a bottom strip whose icons can be moved or hidden ([PlayStation support](https://www.playstation.com/en-us/support/games/customize-ps5-control-center/)).

**6. Settings access**
- A full-screen Settings screen, opened from the top-right gear (unverified).

**7. Density**
- One row of 9 icons. Below it, the game's activity cards. The Welcome hub uses resizable widgets ([Engadget](https://www.engadget.com/gaming/playstation/the-ps5-is-getting-a-more-customizable-home-screen-192824758.html)).

**8. Clutter control**
- The library shows "literally everything you've ever downloaded", including uninstalled games ([Tom's Guide](https://www.tomsguide.com/features/ps5-ui-is-a-mess-heres-what-needs-fixing)).

**9. Ads**
- PS Store and PS Plus tiles sit in the row today; the 2026 beta moves them to tabs ([GameGeeker via search](https://gamegeeker.com/news/ps5-dashboard-ui-update-rollout?market=US)). There are also ads in the Welcome hub ([Kotaku](https://kotaku.com/-ps5-firmware-update-ads-welcome-hub-custom-widgets-1851661075)).

**10. Praise and complaints**
- Users want a longer row or a second row, because games "get quickly tapped out" ([Push Square forum](https://www.pushsquare.com/forums/ps5/the_home_screen_needs_to_have_a_longer_row_of_games_or_a_second_row)).
- Tom's Guide: ["PS5 UI is a mess"](https://www.tomsguide.com/features/ps5-ui-is-a-mess-heres-what-needs-fixing).

---

## Patterns across platforms

**How apps are laid out**
- **Two families.**
  - *Grid-first:* Apple (6 per row), Roku (3 or 4 columns, 12-16 tiles visible), and the old Android TV Apps grid.
  - *One row inside a scrolling page:* Google TV (about 10 visible), Fire TV 2026 (about 10.5), LG, Samsung, Xbox (9), PS5 (9).
- Grid-first systems have one obvious "my stuff" surface. Row systems always need a second surface for the rest of the apps.
- **The home grid *is* the full app list** on Apple and Roku. They need no "All apps" screen, and both are praised for clarity. Platforms that split "favourites row" from "all apps" spend clicks and confusion on the second surface. Fire TV lost its grid in 2026 and AFTVnews called that "easily the worst" change.

**Ordering and pinning**
- **User-ordered beats automatic.** Every platform lets users reorder. Automatic ordering causes complaints: Roku's auto "App Order" and the instability of its 2026 home, and the PS5's recency-only row with no pinning. Xbox's answer is a hybrid, 3 pins in front of a recency list.
- **The reorder interaction has converged.** Hold Select on the tile, pick "Move", use the D-pad, press Select or OK to drop. Google TV, Fire TV 2026, Samsung, Apple (hold, Edit Home Screen) and Xbox (A, D-pad, A) all do it this way. Roku uses the Star (options) button instead.
- A **"Reorder"/"Edit" tile at the end of the row** (Google TV, LG, Samsung "Edit List") is a discoverable second entry point.
- **"Move to front/top"** (Fire TV, Roku) is a cheap shortcut that matters with long lists.
- **The top row is the "favourites" position.** Apple makes the first row special (Top Shelf preview); old Android TV made row 1 the Favorites row with a "+" tile at its end; Fire TV 2020 visually set off the first 6 apps in the grid.

**Reaching all apps**
- Common entry points: a tile at the end of the row ("See all", "…", "Add apps", PS5's Game Library tile), a tab (Google TV Apps, Samsung Apps), a long-press of Home (Android TV/Shield side list, old Fire TV), or a left icon (Android TV Oreo "Apps" circle).
- Users praise the paths that are a single press.

**Clutter, missing banners and settings**
- **Hiding apps without uninstalling** (Fire TV per profile; LG eye icon; Xbox "Hide system apps") is standard and wanted.
- **Banner-less apps** look bad: Fire TV shows sideloaded apps as gray bars. Android TV needs a 320x180 or 16:9 banner, so a fallback (icon plus name on a coloured card) is worth having.
- **Quick settings lives in a side or corner panel** (Google TV right panel, Fire TV hold-Home right panel, Samsung lower-left panel, Android TV hold-Back overlay, LG Quick Settings). Full settings is a separate screen.

**Ads and resentment**
- Adding ads after purchase triggers the strongest resentment: Shield 2021 (92% "hate"), Google TV Apps-only mode 2024, Roku 2026, and Fire TV putting an ad between the nav and the apps.
- The design lessons:
  - Nothing should sit between Home and the user's apps.
  - Apps should be reachable in at most 1-2 presses.
  - Users' order must never be rearranged without consent.

---

# Appendix B: third-party Android TV launchers in detail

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
