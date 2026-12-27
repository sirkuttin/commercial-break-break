# TV home screens: how installed apps are shown, pinned and reached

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
