// Tests for the app's page scripts (app/src/main/assets/page): each runs in a fake page
// (tools/page-tests/fake-dom.mjs) against saved samples of a service's data and screens
// (tools/page-tests/fixtures), and the test checks what the script removed or did.
//
//   node tools/test-pages.mjs            all tests
//   node tools/test-pages.mjs youtube    only tests whose name contains "youtube"
//
// Needs Node 18 or later, nothing installed. Exits with 1 if a test fails. The fake page is not a
// browser (see fake-dom.mjs): these tests catch a script that no longer finds or removes what it
// should in data of a known shape, not a service that changed its data. Re-save the fixtures from a
// real page now and then to catch that.

import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import path from "node:path";

const here = path.dirname(fileURLToPath(import.meta.url));
const pages = path.join(here, "..", "app", "src", "main", "assets", "page");
const fixtures = path.join(here, "page-tests", "fixtures");

const script = (name) => readFileSync(path.join(pages, name), "utf8");
const fixture = (name) => readFileSync(path.join(fixtures, name), "utf8");

// Each test gets a fresh copy of the fake DOM module (a new URL is a new module instance), since
// scripts patch its prototypes (background-play.js patches Document and HTMLMediaElement).
let fresh = 0;
async function newPage(options) {
  const dom = await import(new URL(`./page-tests/fake-dom.mjs?page=${++fresh}`, import.meta.url));
  return dom.page(options);
}

const tests = [];
const test = (name, fn) => tests.push({ name, fn });

/** The same JSON, whatever realm the objects come from. */
const same = (actual, expected, message) => assert.equal(JSON.stringify(actual), JSON.stringify(expected), message);

// ---- youtube-ads.js ----------------------------------------------------------------------------

const YOUTUBE_TV = "https://www.youtube.com/tv";

test("youtube-ads: a TV player response loses its ads and keeps the video", async () => {
  const p = await newPage({ url: YOUTUBE_TV });
  p.run(script("youtube-ads.js"), { "youtube.ads": {} });
  const data = p.eval("JSON.parse")(fixture("youtube-tv-player-with-ads.json"));
  for (const key of ["adPlacements", "adSlots", "playerAds"]) assert.ok(!(key in data), `${key} still there`);
  assert.equal(data.videoDetails.videoId, "aqz-KE-bpKQ");
  assert.equal(data.streamingData.adaptiveFormats.length, 2);
  assert.equal(data.playabilityStatus.status, "OK");
  same(p.acted(), ["youtube.ads"]);
});

test("youtube-ads: the TV home page loses its banner and sponsored tiles, in place", async () => {
  const p = await newPage({ url: YOUTUBE_TV });
  p.run(script("youtube-ads.js"), { "youtube.ads": {} });
  const data = p.eval("JSON.parse")(fixture("youtube-tv-home-with-ads.json"));
  const sections = data.contents.tvBrowseRenderer.content.tvSurfaceContentRenderer.content.sectionListRenderer.contents;
  // Both banners (with and without an ad slot) are gone; the two shelves stay.
  assert.equal(sections.length, 2);
  const ids = (shelf) => shelf.shelfRenderer.content.horizontalListRenderer.items.map((i) => i.tileRenderer?.contentId ?? "?");
  same(ids(sections[0]), ["video-1", "video-2", "video-3"]);
  same(ids(sections[1]), ["short-1", "short-2"]);
  same(p.acted(), ["youtube.ads"]);
});

// A TV watch page's overlays (8 Dec 2026, MKBHD's iPhone 17 Pro review, trimmed): a shopping chip
// at 1:14 that opens the tagged products (each with a QR code), and the "Up next" card at the end.
const YT_TV_NEXT_WITH_SHOPPING = JSON.stringify({
  responseContext: {},
  playerOverlays: { playerOverlayRenderer: {
    timelyActionRenderers: [
      { timelyActionRenderer: { type: "TIMELY_ACTION_TYPE_SHOPPING", triggerTimeMs: 74200, timeoutMs: 10000, actionButtons: [
        { buttonRenderer: { text: { runs: [{ text: "View products" }] }, icon: { iconType: "BAG" },
          command: { showEngagementPanelEndpoint: { identifier: { surface: "ENGAGEMENT_PANEL_SURFACE_WATCH", tag: "shopping_panel_for_entry_point_9" } } } } }] } },
      // The same pop-up should YouTube give it another type: it still opens a product's QR code.
      { timelyActionRenderer: { type: "TIMELY_ACTION_TYPE_PRODUCT", actionButtons: [
        { buttonRenderer: { command: { showEngagementPanelEndpoint: { identifier: { tag: "PAproduct_qr" } } } } }] } },
      { timelyActionRenderer: { type: "TIMELY_ACTION_TYPE_UP_NEXT", triggerTimeMs: 733644, actionButtons: [
        { itemSectionRenderer: { contents: [{ lockupViewModel: { contentId: "xRla0izRxqU" } },
          { buttonRenderer: { icon: { iconType: "CLOSE" }, command: { signalAction: { signal: "HIDE_TIMELY_ACTION" } } } }] } }] } },
    ],
    decoratedPlayerBarRenderer: { decoratedPlayerBarRenderer: {} },
  } },
  endscreen: { endscreenRenderer: { elements: [{ endscreenElementRenderer: { id: "next" } }] } },
});

test("youtube-ads: the TV watch page loses its shopping pop-ups and keeps Up next and the end screen", async () => {
  const p = await newPage({ url: YOUTUBE_TV });
  p.run(script("youtube-ads.js"), { "youtube.ads": {} });
  const data = p.eval("JSON.parse")(YT_TV_NEXT_WITH_SHOPPING);
  const overlay = data.playerOverlays.playerOverlayRenderer;
  same(overlay.timelyActionRenderers.map((a) => a.timelyActionRenderer.type), ["TIMELY_ACTION_TYPE_UP_NEXT"]);
  assert.ok(overlay.decoratedPlayerBarRenderer, "the player bar stays");
  assert.equal(data.endscreen.endscreenRenderer.elements.length, 1);
  same(p.acted(), ["youtube.ads"]);
});

test("youtube-ads: the sign-in screen's QR code is left alone", async () => {
  const p = await newPage({ url: YOUTUBE_TV });
  p.run(script("youtube-ads.js"), { "youtube.ads": {} });
  const signIn = '{"responseContext":{},"contents":[{"qrCodeRenderer":{"style":"QR_CODE_RENDERER_STYLE_TWO_COLUMN"}}]}';
  same(p.eval("JSON.parse")(signIn).contents.length, 1);
  same(p.acted(), []);
});

test("youtube-ads: fetch's Response.json is filtered too", async () => {
  const p = await newPage({ url: YOUTUBE_TV });
  p.run(script("youtube-ads.js"), { "youtube.ads": {} });
  const Response = p.eval("Response");
  const data = await new Response(fixture("youtube-tv-player-with-ads.json")).json();
  assert.ok(!("adPlacements" in data));
  assert.equal(data.videoDetails.title.startsWith("Big Buck Bunny"), true);
});

test("youtube-ads: JSON that isn't a YouTube API response is left alone", async () => {
  const p = await newPage({ url: YOUTUBE_TV });
  p.run(script("youtube-ads.js"), { "youtube.ads": {} });
  const data = p.eval("JSON.parse")('{"adPlacements":[1],"items":[{"adSlotRenderer":{}}]}');
  assert.equal(data.adPlacements.length, 1);
  assert.equal(data.items.length, 1);
  same(p.acted(), []);
});

test("youtube-ads: with the ads mod off nothing is removed", async () => {
  const p = await newPage({ url: YOUTUBE_TV });
  p.run(script("youtube-ads.js"), {});
  const data = p.eval("JSON.parse")(fixture("youtube-tv-player-with-ads.json"));
  assert.equal(data.adPlacements.length, 2);
  assert.equal(data.adSlots.length, 1);
  same(p.acted(), []);
});

test("youtube-ads: the mobile site's player response in the page's HTML is filtered as it is set", async () => {
  const p = await newPage({ url: "https://m.youtube.com/watch?v=aqz-KE-bpKQ" });
  p.run(script("youtube-ads.js"), { "youtube.ads": {} });
  // The page's inline script: var ytInitialPlayerResponse = {...} (an object, not JSON.parse).
  p.eval(`var ytInitialPlayerResponse = ${fixture("youtube-tv-player-with-ads.json")};`);
  const data = p.eval("window.ytInitialPlayerResponse");
  assert.ok(!("adPlacements" in data) && !("playerAds" in data));
  assert.equal(data.videoDetails.videoId, "aqz-KE-bpKQ");
});

test("youtube-ads: the mobile home page loses ads and Premium prompts, and keeps a doodle banner", async () => {
  const p = await newPage({ url: "https://m.youtube.com/" });
  p.run(script("youtube-ads.js"), { "youtube.ads": {}, "youtube.appPrompts": {} });
  const data = p.eval("JSON.parse")(fixture("youtube-mobile-home-with-prompts.json"));
  assert.ok(!("overlay" in data), "the Premium mealbar (and its emptied overlay) is gone");
  const items = data.contents.singleColumnBrowseResultsRenderer.tabs[0].tabRenderer.content.richGridRenderer.contents;
  const kinds = items.map((i) => i.richItemRenderer?.content?.videoWithContextRenderer?.videoId ??
    i.richSectionRenderer?.content?.statementBannerRenderer?.title?.runs?.[0]?.text);
  same(kinds, ["video-1", "Today's doodle", "video-2"]);
  same(p.acted().sort(), ["youtube.ads", "youtube.appPrompts"]);
});

test("youtube-ads: prompts alone, with the ads mod off, keep the ads", async () => {
  const p = await newPage({ url: "https://m.youtube.com/" });
  p.run(script("youtube-ads.js"), { "youtube.appPrompts": {} });
  const data = p.eval("JSON.parse")(fixture("youtube-mobile-home-with-prompts.json"));
  const items = data.contents.singleColumnBrowseResultsRenderer.tabs[0].tabRenderer.content.richGridRenderer.contents;
  assert.ok(items.some((i) => i.richItemRenderer?.content?.adSlotRenderer), "the ad stays");
  assert.ok(!("overlay" in data), "the mealbar goes");
  same(p.acted(), ["youtube.appPrompts"]);
});

test("youtube-ads: YouTube Music reports as its own mod", async () => {
  const p = await newPage({ url: "https://music.youtube.com/" });
  p.run(script("youtube-ads.js"), { "ytmusic.ads": {} });
  const data = p.eval("JSON.parse")(fixture("youtube-tv-player-with-ads.json"));
  assert.ok(!("adPlacements" in data));
  same(p.acted(), ["ytmusic.ads"]);
});

// ---- x-ads.js ----------------------------------------------------------------------------------

const entryIds = (data) => {
  const out = [];
  for (const e of data.data.home.home_timeline_urt.instructions[0].entries) {
    out.push(e.entryId);
    for (const i of e.content.items || []) out.push(i.entryId);
  }
  return out;
};

test("x-ads: promoted posts and accounts leave the timeline; the rest stays", async () => {
  const p = await newPage({ url: "https://x.com/home" });
  p.run(script("x-ads.js"), { "x.ads": {} });
  const data = p.eval("JSON.parse")(fixture("x-home-timeline.json"));
  // Gone: promoted-tweet-1002 (its id), tweet-1003 (promotedMetadata), tweet-1004 (promoted_metadata,
  // deeper) and the promoted account in "Who to follow". A post that only says "promoted" stays.
  same(entryIds(data), ["tweet-1001", "who-to-follow-1005", "who-to-follow-1005-user-1", "cursor-top-1006"]);
  same(p.acted(), ["x.ads"]);
});

test("x-ads: Response.json is filtered too", async () => {
  const p = await newPage({ url: "https://x.com/home" });
  p.run(script("x-ads.js"), { "x.ads": {} });
  const Response = p.eval("Response");
  const data = await new Response(fixture("x-home-timeline.json")).json();
  assert.equal(entryIds(data).length, 4);
});

test("x-ads: JSON that isn't an API response, or doesn't mention promotion, is left alone", async () => {
  const p = await newPage({ url: "https://x.com/home" });
  p.run(script("x-ads.js"), { "x.ads": {} });
  const parse = p.eval("JSON.parse");
  assert.equal(parse('{"a":1,"entries":[{"entryId":"promoted-x"}]}').entries.length, 1);
  assert.equal(parse('{"data":{"entries":[{"entryId":"tweet-1"}]}}').data.entries.length, 1);
  same(p.acted(), []);
});

// ---- youtube-keys.js, youtube-guest.js ---------------------------------------------------------

// YouTube's TV sidebar as the page draws it (1 Dec 2026, signed out; the focus pill and label seen
// 8 Dec 2026): each entry's element carries its data, whose icon names it. YouTube's focus pill is
// the entry's first child (a div holding a div), behind the button; the label is a
// yt-formatted-string inside the button.
const YT_GUIDE =
  "<ytlr-app><ytlr-guide-response>" +
  ["SIGN_IN:Sign in", "SEARCH:Search", "WHAT_TO_WATCH:Home", "TAB_SHORTS:Shorts", "TAB_SUBSCRIPTIONS:Subscriptions"]
    .map((e) => `<ytlr-guide-entry-renderer role="tab" data-icon="${e.split(":")[0]}"><div class="pill"><div></div></div><ytlr-button>${e.split(":")[1]}<yt-formatted-string></yt-formatted-string></ytlr-button></ytlr-guide-entry-renderer>`)
    .join("") +
  "</ytlr-guide-response><yt-route><ytlr-surface-page><button id=tile>A video</button></ytlr-surface-page></yt-route></ytlr-app>";

/** A YouTube TV page with youtube-keys.js, recording the keys that reach the page itself. */
async function youtubeKeysPage() {
  const p = await newPage({ url: YOUTUBE_TV, html: YT_GUIDE });
  for (const entry of p.document.querySelectorAll("ytlr-guide-entry-renderer")) entry.data = { icon: { iconType: entry.getAttribute("data-icon") } };
  const reached = [];
  p.document.addEventListener("keydown", (e) => reached.push(e.keyCode));
  // The page's own Up and Down in the sidebar.
  const entries = () => [...p.document.querySelectorAll("ytlr-guide-entry-renderer")].map((e) => e.querySelector("ytlr-button")).filter(Boolean);
  p.document.addEventListener("keydown", (e) => {
    const i = entries().indexOf(p.document.activeElement);
    if (i < 0) return;
    if (e.keyCode === 38 && i > 0) entries()[i - 1].focus();
    if (e.keyCode === 40 && i < entries().length - 1) entries()[i + 1].focus();
  });
  p.run(script("youtube-keys.js"));
  const { KeyboardEvent } = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  const key = (keyCode) => {
    for (const type of ["keydown", "keyup"]) (p.document.activeElement || p.document.body).dispatchEvent(new KeyboardEvent(type, { keyCode, isTrusted: true }));
  };
  const entry = (label) => entries().find((b) => b.textContent === label);
  const left = () => p.posted.cb2Mod.filter((m) => JSON.parse(m).leave).length;
  return { p, reached, key, entry, left };
}

test("youtube-keys: Back on Home in the sidebar leaves to the picker; YouTube never sees it", async () => {
  const { p, reached, key, entry, left } = await youtubeKeysPage();
  entry("Home").focus();
  key(27);
  assert.equal(left(), 1);
  same(reached, []);
});

test("youtube-keys: Back anywhere else is YouTube's", async () => {
  const { p, reached, key, entry, left } = await youtubeKeysPage();
  entry("Subscriptions").focus();
  key(27);
  p.document.querySelector("#tile").focus();
  key(27);
  assert.equal(left(), 0);
  same(reached, [27, 27]);
});

test("youtube-keys: Up onto Sign in only marks it; OK opens it", async () => {
  const { p, reached, key, entry } = await youtubeKeysPage();
  entry("Search").focus();
  key(38);
  assert.equal(p.document.activeElement, entry("Search"), "the focus stays on Search");
  same(reached, []);
  assert.match(entry("Sign in").getAttribute("style") ?? "", /background-color/);
  // One highlight: Search's own focus pill is hidden while Sign in is marked, and each label is
  // coloured for its background.
  const pill = (label) => entry(label).parentNode.querySelector(".pill");
  assert.match(pill("Search").getAttribute("style") ?? "", /visibility: hidden/);
  assert.doesNotMatch(pill("Sign in").getAttribute("style") ?? "", /visibility/);
  const labelStyle = (label) => entry(label).querySelector("yt-formatted-string").getAttribute("style") ?? "";
  assert.match(labelStyle("Sign in"), /color: #0f0f0f/, "dark on the light mark");
  assert.match(labelStyle("Search"), /color: #f1f1f1/, "light on the dark sidebar");
  key(13);
  assert.equal(p.document.activeElement, entry("Sign in"), "OK moves the focus up, which opens it");
  same(reached, [38]);
  assert.doesNotMatch(entry("Sign in").getAttribute("style") ?? "", /background-color/);
  assert.doesNotMatch(pill("Search").getAttribute("style") ?? "", /visibility/, "Search's pill is back");
});

test("youtube-keys: Down or Back after marking Sign in stays on Search", async () => {
  for (const code of [40, 27]) {
    const { p, reached, key, entry, left } = await youtubeKeysPage();
    entry("Search").focus();
    key(38);
    key(code);
    assert.equal(p.document.activeElement, entry("Search"));
    same(reached, []);
    assert.equal(left(), 0);
    // The next Up marks it again.
    key(38);
    same(reached, []);
  }
});

test("youtube-keys: Up between other sidebar entries is YouTube's", async () => {
  const { p, reached, key, entry } = await youtubeKeysPage();
  entry("Shorts").focus();
  key(38);
  assert.equal(p.document.activeElement, entry("Home"));
  same(reached, [38]);
});

// The signed-out account screen (1 Dec 2026, "Welcome back") and the menu's focus moving on Down.
const YT_WELCOME =
  "<ytlr-app><yt-route><ytlr-welcome><ytlr-two-column-renderer><div id=menu>" +
  ["Sign in with your phone", "Sign in with your remote", "Add a kid account"].map((t) => `<ytlr-compact-link-renderer><ytlr-button>${t}</ytlr-button></ytlr-compact-link-renderer>`).join("") +
  "<ytlr-divider-renderer></ytlr-divider-renderer><ytlr-compact-link-renderer><ytlr-button>Watch as guest</ytlr-button></ytlr-compact-link-renderer>" +
  "</div><ytlr-url-sign-in-renderer>yt.be/activate RVXH-HXHT</ytlr-url-sign-in-renderer></ytlr-two-column-renderer></ytlr-welcome></yt-route></ytlr-app>";

async function youtubeWelcomePage(html = YT_WELCOME) {
  const p = await newPage({ url: YOUTUBE_TV, html });
  const presses = [];
  const buttons = () => [...p.document.querySelectorAll("ytlr-button")];
  p.document.addEventListener("keydown", (e) => {
    const i = buttons().indexOf(p.document.activeElement);
    if (e.keyCode === 40 && i >= 0 && i < buttons().length - 1) buttons()[i + 1].focus();
    if (e.keyCode === 13) presses.push(p.document.activeElement?.textContent);
  });
  buttons()[0]?.focus();
  p.run(script("youtube-guest.js"), { "youtube.guestSkip": {} });
  return { p, presses };
}

test("youtube-guest: the signed-out account screen picks Watch as guest", async () => {
  const { p, presses } = await youtubeWelcomePage();
  await p.clock.advance(3000);
  same(presses, ["Watch as guest"]);
  same(p.acted(), ["youtube.guestSkip"]);
});

test("youtube-guest: the signed-in profile picker (no sign-in code) is left alone", async () => {
  const html = YT_WELCOME.replace(/<ytlr-url-sign-in-renderer>.*<\/ytlr-url-sign-in-renderer>/, "");
  const { p, presses } = await youtubeWelcomePage(html);
  await p.clock.advance(5000);
  same(presses, []);
  same(p.acted(), []);
});

test("youtube-guest: the first launch's More options opens the menu first", async () => {
  const html =
    "<ytlr-app><yt-route><ytlr-welcome><ytlr-welcome-immersive-value-prop><ytlr-button-renderer><button id=more>More options</button></ytlr-button-renderer></ytlr-welcome-immersive-value-prop>" +
    "<ytlr-qr-code-renderer></ytlr-qr-code-renderer></ytlr-welcome></yt-route></ytlr-app>";
  const p = await newPage({ url: YOUTUBE_TV, html });
  p.document.querySelector("#more").focus();
  const opened = [];
  p.document.addEventListener("keydown", (e) => {
    if (e.keyCode === 13) opened.push(p.document.activeElement.id);
  });
  p.run(script("youtube-guest.js"), { "youtube.guestSkip": {} });
  await p.clock.advance(3000);
  same(opened, ["more"], "pressed once, then waits for the menu");
});

test("youtube-guest: frames inside the page are left alone", async () => {
  const p = await newPage({ url: YOUTUBE_TV, html: YT_WELCOME, top: false });
  p.document.querySelector("ytlr-button").focus();
  const presses = [];
  p.document.addEventListener("keydown", (e) => presses.push(e.keyCode));
  p.run(script("youtube-guest.js"), { "youtube.guestSkip": {} });
  await p.clock.advance(3000);
  same(presses, []);
});

// ---- paramount.js ------------------------------------------------------------------------------

// Paramount+'s signed-out welcome (1 Dec 2026): the promo carousel and its two buttons.
const PARAMOUNT_WELCOME =
  '<div id="root"><div data-testid="upsell-bold-text">LIVE SPORTS</div>' +
  '<div data-testid="cta-buttons"><button data-testid="cta-button">GET STARTED</button><button data-testid="login-button">SIGN IN</button></div></div>';

async function paramountPage(html) {
  const p = await newPage({ url: "https://www.paramountplus.com/smart-console-apps/lg-webos/", html });
  p.eval("globalThis.XMLHttpRequest = function () {}; XMLHttpRequest.prototype.open = function () {};");
  const reached = [];
  p.document.addEventListener("keydown", (e) => reached.push(e.keyCode));
  p.run(script("paramount.js"));
  const { KeyboardEvent } = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  const back = () => {
    for (const type of ["keydown", "keyup"]) p.document.body.dispatchEvent(new KeyboardEvent(type, { keyCode: 27, isTrusted: true }));
  };
  const left = () => p.posted.cb2Mod.filter((m) => JSON.parse(m).leave).length;
  return { reached, back, left };
}

test("paramount: Back on the signed-out welcome leaves to the picker", async () => {
  const { reached, back, left } = await paramountPage(PARAMOUNT_WELCOME);
  back();
  assert.equal(left(), 1);
  same(reached, []);
});

// Signed in (8 Dec 2026): the menu on the left, minimized beside a screen's rows or open (expanded).
const paramountMenu = (state) =>
  `<div id="root"><div id="nav-bar" class="_fcsc focusable-div NavBar_nav__ogNDI NavBar_${state}__2U3Eu"><div>Home</div><div>Shows</div></div>` +
  '<div class="rows"><div>Keep Watching</div></div></div>';

test("paramount: Back with the menu open (the top, signed in) leaves to the picker; beside the rows it is Paramount+'s", async () => {
  const open = await paramountPage(paramountMenu("expanded"));
  open.back();
  assert.equal(open.left(), 1);
  same(open.reached, [], "Paramount+ doesn't close its menu as well");
  const rows = await paramountPage(paramountMenu("minimized"));
  rows.back();
  assert.equal(rows.left(), 0);
  same(rows.reached, [27], "Paramount+ goes up the screen, or opens its menu");
});

test("paramount: Back on any other screen is Paramount+'s", async () => {
  const { reached, back, left } = await paramountPage('<div id="root"><div data-testid="button-key-container">How would you like to sign in?</div></div>');
  back();
  assert.equal(left(), 0);
  same(reached, [27]);
});

// ---- pluto-welcome.js --------------------------------------------------------------------------

const PLUTO_TV = "https://pluto.tv/lg/";

/** Pluto's "Not Now": the slides close and its home opens, as its own button does. */
function plutoOpensHomeOnNotNow(p, presses) {
  const button = p.document.querySelector('[data-testid="homepage-button"]');
  button.addEventListener("click", () => {
    presses.push("Not Now");
    p.document.querySelector('[data-testid="regwall-slides"]').remove();
  });
}

test("pluto-welcome: the welcome screen at launch is skipped with Not Now", async () => {
  const p = await newPage({ url: PLUTO_TV, html: fixture("pluto-welcome.html") });
  const presses = [];
  plutoOpensHomeOnNotNow(p, presses);
  p.run(script("pluto-welcome.js"), { "pluto.skipWelcome": {} });
  await p.clock.advance(1000);
  same(presses, ["Not Now"]);
  assert.equal(p.document.querySelector('[data-testid="cta-buttons"]'), null);
  same(p.acted(), ["pluto.skipWelcome"]);
});

test("pluto-welcome: slides that appear after the page loads are skipped too", async () => {
  const p = await newPage({ url: PLUTO_TV, html: fixture("pluto-home.html") });
  p.run(script("pluto-welcome.js"), { "pluto.skipWelcome": {} });
  await p.clock.advance(2000);
  // Pluto's router shows the slides a little later.
  const { parseInto } = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  parseInto(p.document.querySelector("#root"), fixture("pluto-welcome.html"));
  const presses = [];
  plutoOpensHomeOnNotNow(p, presses);
  await p.clock.advance(1000);
  same(presses, ["Not Now"]);
  same(p.acted(), ["pluto.skipWelcome"]);
});

test("pluto-welcome: after the user's first key press the slides are theirs", async () => {
  const p = await newPage({ url: PLUTO_TV, html: fixture("pluto-home.html") });
  p.run(script("pluto-welcome.js"), { "pluto.skipWelcome": {} });
  const { KeyboardEvent, parseInto } = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  p.document.body.dispatchEvent(new KeyboardEvent("keydown", { key: "ArrowDown", isTrusted: true }));
  // The user opens a premium channel: Pluto shows the slides.
  parseInto(p.document.querySelector("#root"), fixture("pluto-welcome.html"));
  const presses = [];
  plutoOpensHomeOnNotNow(p, presses);
  await p.clock.advance(5000);
  same(presses, []);
  same(p.acted(), []);
});

// ---- pluto-categories.js -----------------------------------------------------------------------

/** Pluto's category list (its own focus ids and CSS module classes), the focus on the first. */
const PLUTO_CATEGORIES = '<div id="root"><div data-testid="transition-body"><div data-fcsid="epg-category-list">' +
  ["featured", "movies", "comedy", "westerns", "sci-fi"].map((slug, i) =>
    `<div data-fcsid="epg-vertical-category-item-${slug}"><button class="CategoryNavItem_categoryNavItem__x ${i ? "CategoryNavItem_enabled__x" : "CategoryNavItem_focused__x"}" data-category-slug="${slug}">${slug}</button></div>`).join("") +
  "</div></div></div>";

test("pluto-categories: quick Downs reach Pluto as one click on the category they stop on", async () => {
  const p = await newPage({ url: PLUTO_TV, html: PLUTO_CATEGORIES });
  const plutoKeys = [];
  const clicks = [];
  p.document.addEventListener("keydown", (e) => plutoKeys.push(e.key));
  for (const b of p.document.querySelectorAll("button")) b.addEventListener("click", () => clicks.push(b.getAttribute("data-category-slug")));
  p.run(script("pluto-categories.js"), { "pluto.fastCategories": {} });
  const { KeyboardEvent } = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  for (let i = 0; i < 3; i++) {
    p.document.body.dispatchEvent(new KeyboardEvent("keydown", { key: "ArrowDown", bubbles: true, cancelable: true, isTrusted: true }));
    await p.clock.advance(100);
  }
  same(plutoKeys, []);
  same(clicks, []);
  assert.ok(p.document.querySelector('[data-category-slug="westerns"]').classList.contains("cb2-category-ring"));
  await p.clock.advance(400);
  same(clicks, ["westerns"]);
  assert.equal(p.document.querySelector(".cb2-category-ring"), null);
});

test("pluto-categories: keys outside the category list are Pluto's", async () => {
  const p = await newPage({ url: PLUTO_TV, html: PLUTO_CATEGORIES.replace("CategoryNavItem_focused__x", "CategoryNavItem_enabled__x") });
  const plutoKeys = [];
  p.document.addEventListener("keydown", (e) => plutoKeys.push(e.key));
  p.run(script("pluto-categories.js"), { "pluto.fastCategories": {} });
  const { KeyboardEvent } = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  p.document.body.dispatchEvent(new KeyboardEvent("keydown", { key: "ArrowDown", bubbles: true, cancelable: true, isTrusted: true }));
  same(plutoKeys, ["ArrowDown"]);
});

// ---- pluto-favorites.js ------------------------------------------------------------------------

// One row of Pluto's live guide (8 Dec 2026): the category list, the channel's logo (its heart) and
// the first programme. Pluto's own focus is a class on the focused one; Left and Right move it
// along category, logo, programme at the document, as Pluto does.
const PLUTO_ROW =
  '<div data-fcsid="epg-category-list"><button id=cat class="CategoryNavItem_categoryNavItem__ThNbr">Movies</button></div>' +
  '<div data-fcsid="epg-tile-moviesus-franchise-channel-logo"><div id=logo class="LiveEpgChannelLogo_epgLogoContainer__dH2bb"></div></div>' +
  '<div data-fcsid="epg-tile-moviesus-franchise-41046627"><div id=tile class="ListingTile_listing__6VCJt">Indiana Jones</div></div>';

async function plutoRow(start) {
  const p = await newPage({ url: "https://app-lgwebos.pluto.tv/smart-console-apps/lg-webos/", html: PLUTO_ROW });
  const order = ["category", "logo", "programme"];
  let at = start;
  const hearts = [];
  const draw = () => {
    p.document.querySelector("#cat").setAttribute("class", "CategoryNavItem_categoryNavItem__ThNbr" + (at === "category" ? " CategoryNavItem_focused__y0ldi" : ""));
    p.document.querySelector("#logo").setAttribute("class", "LiveEpgChannelLogo_epgLogoContainer__dH2bb" + (at === "logo" ? " LiveEpgChannelLogo_focusRing__9w9D6" : ""));
    p.document.querySelector("#tile").setAttribute("class", "ListingTile_listing__6VCJt" + (at === "programme" ? " ListingTile_focused__KO4lz" : ""));
  };
  draw();
  p.document.addEventListener("keydown", (e) => {
    const i = order.indexOf(at);
    if (e.keyCode === 37 && i > 0) at = order[i - 1];
    if (e.keyCode === 39 && i < order.length - 1) at = order[i + 1];
    if (e.keyCode === 13 && at === "logo") hearts.push("favourite");
    draw();
  });
  p.run(script("pluto-favorites.js"), { "pluto.favoriteGuard": {} });
  const { KeyboardEvent } = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  const down = (keyCode, init = {}) => p.document.body.dispatchEvent(new KeyboardEvent("keydown", { keyCode, isTrusted: true, ...init }));
  const up = (keyCode) => p.document.body.dispatchEvent(new KeyboardEvent("keyup", { keyCode, isTrusted: true }));
  const press = async (keyCode) => { down(keyCode); up(keyCode); await p.clock.advance(200); };
  const setAt = (where) => { at = where; draw(); };
  return { p, press, down, up, at: () => at, setAt, hearts };
}

test("pluto-favorites: Right from the categories passes over the heart onto the programme", async () => {
  const { p, press, at, hearts } = await plutoRow("category");
  await press(39);
  same(at(), "programme");
  await press(13);
  same(hearts, [], "OK plays, it doesn't favourite");
  same(p.acted(), ["pluto.favoriteGuard"]);
});

test("pluto-favorites: Right into a category still loading its rows gets past the heart once they are drawn", async () => {
  const { p, press, at, setAt } = await plutoRow("category");
  await press(39);
  same(at(), "programme");
  // The category's rows arrive: Pluto puts the focus on the new first logo.
  setAt("logo");
  await p.clock.advance(500);
  same(at(), "programme");
});

test("pluto-favorites: Left from the first programme passes over the heart to the categories", async () => {
  const { press, at } = await plutoRow("programme");
  await press(37);
  same(at(), "category");
});

test("pluto-favorites: holding Left stops on the heart, where OK still favourites", async () => {
  const { p, down, up, at, hearts } = await plutoRow("programme");
  down(37);
  await p.clock.advance(400);
  same(at(), "logo");
  // The remote's repeat: another keydown before the keyup (WebView doesn't mark it as a repeat).
  down(37);
  down(37);
  up(37);
  await p.clock.advance(400);
  same(at(), "logo");
  down(13);
  same(hearts, ["favourite"]);
});

test("pluto-favorites: on the heart, Left and Right are Pluto's own", async () => {
  const { press, at } = await plutoRow("logo");
  await press(39);
  same(at(), "programme");
  const second = await plutoRow("logo");
  await second.press(37);
  same(second.at(), "category");
});

// ---- pluto-guide.js ----------------------------------------------------------------------------

test("pluto-guide: Pluto's idle timer doesn't hide the guide while it is shown, and runs once it isn't", async () => {
  const p = await newPage({ url: PLUTO_TV, html: PLUTO_CATEGORIES });
  p.run(script("pluto-guide.js"), { "pluto.keepGuide": {} });
  // Pluto's focus manager restarts its debounced hide from a focus-changed listener.
  const hides = [];
  p.eval("(log) => { const callOnFocusChangedHandlers = () => setTimeout(() => log.push('hide'), 12500); callOnFocusChangedHandlers(); }")(hides);
  await p.clock.advance(13000);
  same(hides, []);
  same(p.acted(), ["pluto.keepGuide"]);
  // Other timers are Pluto's as before.
  p.eval("(log) => setTimeout(() => log.push('other'), 12500)")(hides);
  await p.clock.advance(13000);
  same(hides, ["other"]);
  // With the guide gone (full-screen live TV), the hide goes ahead.
  p.document.querySelector('[data-fcsid="epg-category-list"]').remove();
  p.eval("(log) => { const callOnFocusChangedHandlers = () => setTimeout(() => log.push('hide'), 12500); callOnFocusChangedHandlers(); }")(hides);
  await p.clock.advance(13000);
  same(hides, ["other", "hide"]);
});

test("pluto-guide: Back in full-screen live TV that doesn't bring the guide back is sent again", async () => {
  const p = await newPage({ url: PLUTO_TV, html: '<div id="root"><div data-testid="videoPlayer"></div><div data-testid="live-overlay-controls"></div></div>' });
  const sent = [];
  p.document.addEventListener("keydown", (e) => { if (!e.isTrusted) sent.push(e.keyCode); });
  p.run(script("pluto-guide.js"), { "pluto.keepGuide": {} });
  const { KeyboardEvent } = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  p.document.body.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", keyCode: 27, bubbles: true, cancelable: true, isTrusted: true }));
  await p.clock.advance(800);
  same(sent, [27]);
  await p.clock.advance(3000);
  same(sent, [27, 27, 27]);
});

test("pluto-guide: Back elsewhere (the guide shown) is left to Pluto", async () => {
  const p = await newPage({ url: PLUTO_TV, html: PLUTO_CATEGORIES + '<div data-testid="videoPlayer"></div>' });
  const sent = [];
  p.document.addEventListener("keydown", (e) => { if (!e.isTrusted) sent.push(e.keyCode); });
  p.run(script("pluto-guide.js"), { "pluto.keepGuide": {} });
  const { KeyboardEvent } = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  p.document.body.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", keyCode: 27, bubbles: true, cancelable: true, isTrusted: true }));
  await p.clock.advance(3000);
  same(sent, []);
});

test("pluto-welcome: the watch ends after a minute", async () => {
  const p = await newPage({ url: PLUTO_TV, html: fixture("pluto-home.html") });
  p.run(script("pluto-welcome.js"), { "pluto.skipWelcome": {} });
  await p.clock.advance(61000);
  const { parseInto } = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  parseInto(p.document.querySelector("#root"), fixture("pluto-welcome.html"));
  const presses = [];
  plutoOpensHomeOnNotNow(p, presses);
  await p.clock.advance(5000);
  same(presses, []);
});

test("pluto-welcome: without Pluto's id, the English label is found", async () => {
  const html = fixture("pluto-welcome.html").replace('data-testid="homepage-button"', 'data-testid="renamed"');
  const p = await newPage({ url: PLUTO_TV, html });
  const presses = [];
  p.document.querySelector('[data-testid="renamed"]').addEventListener("click", () => {
    presses.push("Not Now");
    p.document.querySelector('[data-testid="regwall-slides"]').remove();
  });
  p.run(script("pluto-welcome.js"), { "pluto.skipWelcome": {} });
  await p.clock.advance(1000);
  same(presses, ["Not Now"]);
});

test("pluto-welcome: a button that isn't shown yet is pressed once it is", async () => {
  const html = fixture("pluto-welcome.html").replace('data-testid="cta-buttons"', 'data-testid="cta-buttons" hidden');
  const p = await newPage({ url: PLUTO_TV, html });
  const presses = [];
  plutoOpensHomeOnNotNow(p, presses);
  p.run(script("pluto-welcome.js"), { "pluto.skipWelcome": {} });
  await p.clock.advance(1000);
  same(presses, []);
  p.document.querySelector('[data-testid="cta-buttons"]').removeAttribute("hidden");
  await p.clock.advance(500);
  same(presses, ["Not Now"]);
});

test("pluto-welcome: frames inside the page are left alone", async () => {
  const p = await newPage({ url: PLUTO_TV, html: fixture("pluto-welcome.html"), top: false });
  const presses = [];
  plutoOpensHomeOnNotNow(p, presses);
  p.run(script("pluto-welcome.js"), { "pluto.skipWelcome": {} });
  await p.clock.advance(1000);
  same(presses, []);
});

// ---- background-play.js ------------------------------------------------------------------------

/** A page with a video, which the test plays, and the page's own "pause when hidden" handler. */
async function videoPage(url = "https://m.youtube.com/watch?v=aqz-KE-bpKQ") {
  const p = await newPage({ url, html: '<div id="player"><video src="https://example.com/v.mp4"></video></div>' });
  p.run(script("background-play.js"), {});
  const video = p.document.querySelector("video");
  const seen = [];
  // The site's own listener, added after the app's script, as the page's scripts run later.
  p.document.addEventListener("visibilitychange", () => {
    seen.push(p.document.visibilityState);
    if (p.document.hidden) video.pause();
  });
  return { p, video, seen };
}

test("background-play: hidden while playing, the page is told it is still visible", async () => {
  const { p, video, seen } = await videoPage();
  await video.play();
  p.setVisibility("hidden");
  same(seen, [], "the page's visibilitychange listener didn't run");
  assert.equal(p.document.visibilityState, "visible");
  assert.equal(p.document.hidden, false);
  assert.equal(video.paused, false);
  // Shown again: the page never saw it hidden.
  p.setVisibility("visible");
  same(seen, []);
});

test("background-play: hidden while paused, or muted, the page is told as usual", async () => {
  const { p, seen } = await videoPage();
  p.setVisibility("hidden");
  same(seen, ["hidden"]);
  assert.equal(p.document.hidden, true);

  const muted = await videoPage();
  muted.video.muted = true;
  await muted.video.play();
  muted.p.setVisibility("hidden");
  same(muted.seen, ["hidden"]);
  assert.equal(muted.video.paused, true);
});

test("background-play: reports what plays to the app, from the page's Media Session", async () => {
  const { p, video } = await videoPage("https://music.youtube.com/watch?v=x");
  p.eval(`navigator.mediaSession.metadata = new MediaMetadata({ title: "Song", artist: "Band",
    artwork: [{ src: "https://img/small.jpg", sizes: "60x60" }, { src: "https://img/big.jpg", sizes: "544x544" }] });
    navigator.mediaSession.setActionHandler("nexttrack", () => {});`);
  await video.play();
  const last = JSON.parse(p.posted.cb2Media.at(-1));
  assert.equal(last.playing, true);
  assert.equal(last.title, "Song");
  assert.equal(last.artist, "Band");
  assert.equal(last.artwork, "https://img/big.jpg");
  assert.equal(last.next, true);
  assert.equal(last.duration, 600);
});

test("background-play: the notification's pause and play reach the page's own handlers", async () => {
  const { p, video } = await videoPage();
  const calls = [];
  p.eval("navigator.mediaSession").setActionHandler("pause", () => calls.push("pause"));
  p.eval("navigator.mediaSession").setActionHandler("play", () => calls.push("play"));
  await video.play();
  p.window.cb2Media.send(JSON.stringify({ action: "pause" }));
  p.window.cb2Media.send(JSON.stringify({ action: "play" }));
  same(calls, ["pause", "play"]);
  // Without a handler, the video itself.
  p.eval("navigator.mediaSession").setActionHandler("pause", null);
  p.window.cb2Media.send(JSON.stringify({ action: "pause" }));
  assert.equal(video.paused, true);
  p.window.cb2Media.send(JSON.stringify({ action: "seek", position: 42 }));
  assert.equal(video.currentTime, 42);
});

test("background-play: the sleep timer stops a detached new Audio() too, and keeps it stopped", async () => {
  const { p, video } = await videoPage("https://soundcloud.com/");
  // SoundCloud plays an Audio element it never adds to the page.
  const audio = p.eval('const a = new Audio("https://cf-media.sndcdn.com/track.mp3"); a');
  await audio.play();
  await video.play();
  p.window.cb2Media.send(JSON.stringify({ action: "sleep" }));
  assert.equal(audio.paused, true, "the detached audio is paused");
  assert.equal(video.paused, true, "the video is paused");
  // The page moves on to the next song by itself: refused while asleep.
  await audio.play();
  assert.equal(audio.paused, true);
  // A tap in the page wakes it.
  const { Event } = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  p.window.dispatchEvent(new Event("pointerdown"));
  await audio.play();
  assert.equal(audio.paused, false);
});

test("background-play: a live stream paused from the notification stays paused until played", async () => {
  const { p, video } = await videoPage("https://pluto.tv/live-tv/");
  video.duration = Infinity;
  await video.play();
  p.window.cb2Media.send(JSON.stringify({ action: "pause" }));
  assert.equal(video.paused, true);
  // Pluto's live player plays it again whenever it pauses: refused.
  await video.play();
  assert.equal(video.paused, true);
  p.window.cb2Media.send(JSON.stringify({ action: "play" }));
  assert.equal(video.paused, false);
  const last = JSON.parse(p.posted.cb2Media.at(-1));
  assert.equal(last.duration, 0, "a live stream has no length to seek in");
});

// ---- now-playing.js ----------------------------------------------------------------------------

/** A TV page with a video, given now-playing.js as the app adds it (with the service's name). */
async function nowPlayingPage(url, serviceName, html = '<div><video src="https://example.com/v.mp4"></video></div>') {
  const p = await newPage({ url, html });
  p.run(`const serviceName = ${JSON.stringify(serviceName)};\n${script("now-playing.js")}`);
  const video = p.document.querySelector("video");
  const last = () => JSON.parse(p.posted.cb2NowPlaying.at(-1));
  return { p, video, last };
}

test("now-playing: a YouTube TV video reports its title, channel, thumbnail and next", async () => {
  const { p, video, last } = await nowPlayingPage("https://www.youtube.com/tv#/watch?v=aqz-KE-bpKQ", "YouTube",
    '<div class="html5-video-player"><video src="https://example.com/v.mp4"></video></div>');
  const calls = [];
  const player = p.document.querySelector(".html5-video-player");
  player.getVideoData = () => ({ video_id: "aqz-KE-bpKQ", title: "Big Buck Bunny", author: "Blender" });
  player.nextVideo = () => calls.push("next");
  player.pauseVideo = () => { calls.push("pause"); video.pause(); };
  player.seekTo = (s) => calls.push(`seek ${s}`);
  await video.play();
  const now = last();
  assert.equal(now.state, "playing");
  assert.equal(now.title, "Big Buck Bunny");
  assert.equal(now.artist, "Blender");
  assert.equal(now.artwork, "https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg");
  assert.equal(now.duration, 600);
  assert.equal(now.next, true);
  // The session's buttons reach the player.
  p.window.cb2NowPlaying.send(JSON.stringify({ action: "pause" }));
  p.window.cb2NowPlaying.send(JSON.stringify({ action: "seek", position: 42 }));
  p.window.cb2NowPlaying.send(JSON.stringify({ action: "next" }));
  same(calls, ["pause", "seek 42", "next"]);
  assert.equal(last().state, "paused");
});

test("now-playing: a YouTube TV Short reports its own player's title, channel and thumbnail", async () => {
  // As seen on the Shield: the Short plays in a player of its own, #movie_player (the watch player)
  // knows nothing, and the page's title is "YouTube on TV".
  const { p, video, last } = await nowPlayingPage("https://www.youtube.com/tv#/browse?c=FEshorts", "YouTube",
    '<div id="movie_player" class="html5-video-player"></div>' +
    '<div class="ytlr-shorts-player"><div class="html5-video-player"><video src="https://example.com/v.mp4"></video></div></div>');
  p.document.title = "YouTube on TV";
  p.document.querySelector("#movie_player").getVideoData = () => ({ video_id: "", title: "", author: "" });
  const shorts = video.parentNode;
  shorts.getVideoData = () => ({ video_id: "nprShort01", title: "Earthquakes, aftershocks rattle Southern California", author: "NPR" });
  const calls = [];
  shorts.pauseVideo = () => calls.push("pause");
  await video.play();
  assert.equal(last().title, "Earthquakes, aftershocks rattle Southern California");
  assert.equal(last().artist, "NPR");
  assert.equal(last().artwork, "https://i.ytimg.com/vi/nprShort01/hqdefault.jpg");
  // The session's buttons go to the Short's player.
  p.window.cb2NowPlaying.send(JSON.stringify({ action: "pause" }));
  same(calls, ["pause"]);
});

test("now-playing: YouTube's player response, the address and the screen's text when the player says less", async () => {
  const { p, video, last } = await nowPlayingPage("https://www.youtube.com/tv#/shorts/abcDEF12345", "YouTube",
    '<ytlr-tile-renderer class="video-title">A tile</ytlr-tile-renderer>' +
    '<div class="ytlr-shorts-title">On screen</div><div class="ytlr-channel-name">@NPR</div>' +
    '<div class="html5-video-player"><video src="https://example.com/v.mp4"></video></div>');
  p.document.title = "YouTube on TV";
  const player = video.parentNode;
  await video.play();
  // Nothing from the player: the address's id, the screen's title and channel.
  assert.equal(last().title, "On screen");
  assert.equal(last().artist, "@NPR");
  assert.equal(last().artwork, "https://i.ytimg.com/vi/abcDEF12345/hqdefault.jpg");
  // The player response's video details.
  player.getPlayerResponse = () => ({ videoDetails: { videoId: "xyz98765432", title: "From the response", author: "A channel" } });
  await p.clock.advance(2000);
  assert.equal(last().title, "From the response");
  assert.equal(last().artist, "A channel");
  assert.equal(last().artwork, "https://i.ytimg.com/vi/xyz98765432/hqdefault.jpg");
});

test("now-playing: YouTube TV's title and channel come from the player response the page read", async () => {
  // As on the Shield: the TV interface's player says nothing (no getVideoData), the screen's class
  // names match nothing, and the page's title is "YouTube on TV"; the id is in the address.
  const { p, video, last } = await nowPlayingPage("https://www.youtube.com/tv#/watch?v=aqz-KE-bpKQ", "YouTube",
    '<div class="html5-video-player"><video src="https://example.com/v.mp4"></video></div>');
  p.document.title = "YouTube on TV";
  // The page reads the player response (JSON.parse), and one asked ahead for the next video.
  const data = p.eval("JSON.parse")(fixture("youtube-tv-player-with-ads.json"));
  assert.equal(data.videoDetails.videoId, "aqz-KE-bpKQ", "the answer reaches the page unchanged");
  p.eval("JSON.parse")(JSON.stringify({ responseContext: {}, videoDetails: { videoId: "nextVideo01", title: "Asked ahead", author: "Someone" } }));
  await video.play();
  assert.equal(last().title, "Big Buck Bunny 60fps 4K - Official Blender Foundation Short Film");
  assert.equal(last().artist, "Blender");
  assert.equal(last().artwork, "https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg");
});

test("now-playing: YouTube TV's answers read with Response.json: a /next overlay, then a Short's player response", async () => {
  const { p, video, last } = await nowPlayingPage("https://www.youtube.com/tv#/watch?v=cutCable123", "YouTube",
    '<div class="html5-video-player"><video src="https://example.com/v.mp4"></video></div>');
  p.document.title = "YouTube on TV";
  const Response = p.eval("Response");
  // A watch page's /next answer: the video it is for, and the overlay's title and channel.
  await new Response({
    responseContext: {},
    currentVideoEndpoint: { watchEndpoint: { videoId: "cutCable123" } },
    playerOverlays: { playerOverlayRenderer: { videoDetails: { playerOverlayVideoDetailsRenderer: {
      title: { simpleText: "What If You Cut A Deep Sea Internet Cable?" },
      subtitle: { runs: [{ text: "Cleo Abram" }, { text: " • " }, { text: "2.1M views" }] },
    } } } },
  }).json();
  await video.play();
  assert.equal(last().title, "What If You Cut A Deep Sea Internet Cable?");
  assert.equal(last().artist, "Cleo Abram");
  // A Short: its reel_item_watch answer carries the player response; the address names the Short.
  await new Response({ responseContext: {}, playerResponse: { videoDetails: { videoId: "nprShort01", title: "Why the moon is drifting away", author: "NPR" } } }).json();
  p.window.location.hash = "#/shorts/nprShort01";
  await p.clock.advance(2000);
  assert.equal(last().title, "Why the moon is drifting away");
  assert.equal(last().artist, "NPR");
  assert.equal(last().artwork, "https://i.ytimg.com/vi/nprShort01/hqdefault.jpg");
});

test("now-playing: YouTube's answers win over the screen's text once the page reads them, beside youtube-ads", async () => {
  const { p, video, last } = await nowPlayingPage("https://www.youtube.com/tv#/watch?v=aqz-KE-bpKQ", "YouTube",
    '<div class="ytlr-video-title">Something on screen</div>' +
    '<div class="html5-video-player"><video src="https://example.com/v.mp4"></video></div>');
  // The app adds youtube-ads.js too: both wrap JSON.parse, and each still does its part.
  p.run(script("youtube-ads.js"), { "youtube.ads": {} });
  await video.play();
  assert.equal(last().title, "Something on screen");
  const data = p.eval("JSON.parse")(fixture("youtube-tv-player-with-ads.json"));
  assert.ok(!("adPlacements" in data), "the ads are still cut");
  await p.clock.advance(2000);
  assert.equal(last().title, "Big Buck Bunny 60fps 4K - Official Blender Foundation Short Film");
  assert.equal(last().artist, "Blender");
});

test("now-playing: YouTube with nothing known is \"YouTube\", never \"YouTube on TV\"", async () => {
  const { p, video, last } = await nowPlayingPage("https://www.youtube.com/tv#/", "YouTube",
    '<div class="html5-video-player"><video src="https://example.com/v.mp4"></video></div>');
  p.document.title = "YouTube on TV";
  await video.play();
  assert.equal(last().title, "YouTube");
  assert.equal(last().artist, "YouTube");
  assert.equal(last().artwork, null);
});

test("now-playing: a hidden page pauses what played, and leaves it only once shown", async () => {
  const { p, video, last } = await nowPlayingPage("https://www.youtube.com/tv#/watch?v=aqz-KE-bpKQ", "YouTube",
    '<div class="html5-video-player"><video src="https://example.com/v.mp4"></video></div>');
  video.parentNode.getVideoData = () => ({ video_id: "aqz-KE-bpKQ", title: "Big Buck Bunny", author: "Blender" });
  await video.play();
  video.currentTime = 12;
  video.dispatchEvent(new p.window.Event("timeupdate"));
  // Home: the page is hidden, and its player unloads the video.
  p.setVisibility("hidden");
  video.removeAttribute("src");
  video.readyState = 0;
  video.paused = true;
  video.dispatchEvent(new p.window.Event("emptied"));
  let now = last();
  assert.equal(now.state, "paused", "hidden: paused, not none");
  assert.equal(now.title, "Big Buck Bunny");
  assert.equal(now.position, 12);
  assert.equal(now.duration, 600);
  await p.clock.advance(10000);
  assert.equal(last().state, "paused");
  // Shown again with nothing to play: it has left playback.
  p.setVisibility("visible");
  assert.equal(last().state, "none");
});

test("now-playing: a muted preview isn't playing, and a closed player ends it", async () => {
  const { p, video, last } = await nowPlayingPage("https://ott-firetv-hyb.tubitv.com/", "Tubi");
  video.muted = true;
  await video.play();
  assert.equal(p.posted.cb2NowPlaying.length, 0, "nothing reported for a muted preview");
  video.muted = false;
  video.dispatchEvent(new p.window.Event("volumechange"));
  assert.equal(last().state, "playing");
  assert.equal(last().title, "Tubi", "no title anywhere: the service's name");
  video.pause();
  assert.equal(last().state, "paused");
  // The player closes: its video is hidden.
  video.parentNode.setAttribute("hidden", "");
  await p.clock.advance(2000);
  assert.equal(last().state, "none");
  const reports = p.posted.cb2NowPlaying.length;
  await p.clock.advance(10000);
  assert.equal(p.posted.cb2NowPlaying.length, reports, "\"none\" is said once");
});

test("now-playing: a live channel has no position or length, and no next", async () => {
  const { p, video, last } = await nowPlayingPage("https://app-lgwebos.pluto.tv/", "Pluto TV");
  p.document.title = "Pluto TV - Live";
  video.duration = Infinity;
  await video.play();
  const now = last();
  assert.equal(now.position, -1);
  assert.equal(now.duration, -1);
  assert.equal(now.next, false);
  assert.equal(now.title, "Pluto TV - Live");
  assert.equal(now.artist, "Pluto TV");
});

test("now-playing: Pluto TV's live guide names the channel playing, and keeps it while the guide is hidden", async () => {
  // As seen in Pluto's lg-webos app on the Google TV emulator: the playing tile carries the
  // indicator, its row the channel logo.
  const guide =
    '<div data-testid="epg-channel-row-container">' +
    '<div><img alt="Pluto TV Spotlight" data-testid="epg-tile-featured-plutotvspotlight-channel-logo-image" src="https://images.plutostatic.tv/logo.png"></div>' +
    '<div data-testid="epg-tile"><div data-testid="epg-tile-thumbnail">' +
    '<img src="https://images.plutostatic.tv/thumbnails/photos/w113-q85/ptv/episodes/1/poster16_9.jpg">' +
    '<div data-testid="epg-tile-playing-indicator"><img data-testid="provided-image" src="/live.gif"></div></div>' +
    '<div data-testid="epg-tile-title">Steel Magnolias</div></div>' +
    '<div data-testid="epg-tile"><div data-testid="epg-tile-title">Pure Country</div></div></div>';
  const { p, video, last } = await nowPlayingPage("https://app-lgwebos.pluto.tv/smart-console-apps/lg-webos/", "Pluto TV",
    `<div id="guide">${guide}</div><div><video src="https://example.com/live.m3u8"></video></div>`);
  await video.play();
  assert.equal(last().title, "Steel Magnolias");
  assert.equal(last().artist, "Pluto TV Spotlight");
  assert.equal(last().artwork, "https://images.plutostatic.tv/thumbnails/photos/w640-q85/ptv/episodes/1/poster16_9.jpg");
  // Full-screen live TV: the guide is gone, the same video plays on.
  const box = p.document.querySelector("#guide");
  box.parentNode.removeChild(box);
  await p.clock.advance(2000);
  assert.equal(last().title, "Steel Magnolias");
  // Another stream without the guide: nothing is known about it.
  video.setAttribute("src", "https://example.com/other.m3u8");
  await video.play();
  await p.clock.advance(2000);
  assert.equal(last().title, "Pluto TV");
  assert.equal(last().artist, "Pluto TV");
});

test("now-playing: Tubi's player names its title and series from the app's store", async () => {
  const { p, video, last } = await nowPlayingPage("https://ott-firetv-hyb.tubitv.com/ott/player/700123?detailPlay=true", "Tubi",
    '<div id="app"><div id="root-view"><video src="https://example.com/v.m3u8"></video></div></div>');
  const byId = {
    "700123": { id: "700123", title: "S01:E02 - The Second One", series_id: "300456", thumbnails: ["//canvas-lb.tubitv.com/opts/a/b/thumb"] },
    "0300456": { id: "0300456", title: "A Show" },
  };
  const store = { getState: () => ({ video: { byId } }) };
  p.document.querySelector("#root-view")["__reactFiber$test"] = { memoizedProps: {}, return: { memoizedProps: { store }, return: null } };
  await video.play();
  assert.equal(last().title, "S01:E02 - The Second One");
  assert.equal(last().artist, "A Show");
  assert.equal(last().artwork, "https://canvas-lb.tubitv.com/opts/a/b/thumb");
});

test("now-playing: Paramount+'s trailer behind a show's page, with its sound, isn't playing", async () => {
  // As seen on the Shield: the show's page plays its trailer unmuted in a VideoSpliceBackground.
  const { p, video } = await nowPlayingPage("https://www.paramountplus.com/smart-console-apps/lg-webos/", "Paramount+",
    '<div class="VideoSpliceBackground_videoWrapper__MW-5b"><video class="VideoSpliceBackground_video__3DUBm" ' +
    'src="https://splice.amlg.io/api/v2/video/Jd2DcWZjGco1Ff3S9O_LBZYaVWMn7w1X/preview/high69.mp4"></video></div>');
  await video.play();
  await p.clock.advance(2000);
  assert.equal(p.posted.cb2NowPlaying.length, 0, "nothing reported for a trailer");
  // The same preview anywhere else (its source alone) doesn't count either.
  const other = await nowPlayingPage("https://www.paramountplus.com/smart-console-apps/lg-webos/", "Paramount+",
    '<div><video src="https://splice.amlg.io/api/v2/video/x/preview/high69.mp4"></video></div>');
  await other.video.play();
  await other.p.clock.advance(2000);
  assert.equal(other.p.posted.cb2NowPlaying.length, 0);
});

test("now-playing: Tubi's preview of the title in focus, with its sound, isn't playing", async () => {
  // As seen on the onn: a browse screen plays a short preview, and Home made a corner window of it.
  const { p, video } = await nowPlayingPage("https://ott-firetv-hyb.tubitv.com/", "Tubi",
    '<div><video src="https://video-preview-lb.example.com/a/b.mp4"></video></div>');
  await video.play();
  await p.clock.advance(2000);
  assert.equal(p.posted.cb2NowPlaying.length, 0, "nothing reported for a preview");
});

test("now-playing: what opens the title again, where the page has an address of its own", async () => {
  // YouTube: the video's id, opened by the TV interface from ?v=. A Short loops: nothing to come back to.
  const yt = await nowPlayingPage("https://www.youtube.com/tv#/watch?v=aqz-KE-bpKQ", "YouTube",
    '<div class="html5-video-player"><video src="https://example.com/v.mp4"></video></div>');
  yt.video.parentNode.getVideoData = () => ({ video_id: "aqz-KE-bpKQ", title: "Big Buck Bunny", author: "Blender" });
  await yt.video.play();
  assert.equal(yt.last().item, "aqz-KE-bpKQ");
  assert.equal(yt.last().link, "https://www.youtube.com/tv?v=aqz-KE-bpKQ");
  const short = await nowPlayingPage("https://www.youtube.com/tv#/shorts/abcDEF12345", "YouTube",
    '<div class="html5-video-player"><video src="https://example.com/v.mp4"></video></div>');
  await short.video.play();
  assert.equal(short.last().item, undefined);
  assert.equal(short.last().link, undefined);
  // Tubi: only its player page, by the title's id.
  const tubi = await nowPlayingPage("https://ott-firetv-hyb.tubitv.com/ott/player/100066346?detailPlay=true", "Tubi");
  await tubi.video.play();
  assert.equal(tubi.last().item, "100066346");
  assert.equal(tubi.last().link, "https://ott-firetv-hyb.tubitv.com/ott/player/100066346");
  const tubiTitle = await nowPlayingPage("https://ott-firetv-hyb.tubitv.com/video/100066346/a-movie", "Tubi");
  await tubiTitle.video.play();
  assert.equal(tubiTitle.last().item, undefined);
  // Prime Video: the title's page (the player is drawn over it), told to play at once; its name without "Prime Video: ".
  const prime = await nowPlayingPage("https://www.primevideo.com/detail/0ILGJ4D4ZYPGJCCG2VNGX3LCR3?ref_=atv_plr_detail_play", "Prime Video");
  prime.p.document.title = "Prime Video: Hotel Transylvania: Transformania";
  await prime.video.play();
  assert.equal(prime.last().item, "0ILGJ4D4ZYPGJCCG2VNGX3LCR3");
  assert.equal(prime.last().link, "https://www.primevideo.com/detail/0ILGJ4D4ZYPGJCCG2VNGX3LCR3?autoplay=1");
  assert.equal(prime.last().title, "Hotel Transylvania: Transformania");
  // Pluto TV's and Paramount+'s pages never change their address: nothing to open again.
  const pluto = await nowPlayingPage("https://app-lgwebos.pluto.tv/", "Pluto TV");
  await pluto.video.play();
  assert.equal(pluto.last().item, undefined);
  assert.equal(pluto.last().link, undefined);
});

test("now-playing: YouTube opens a video inside the page that is open (the launcher's Continue watching)", async () => {
  const { p } = await nowPlayingPage("https://www.youtube.com/tv#/", "YouTube",
    '<div class="html5-video-player"><video src="https://example.com/v.mp4"></video></div>');
  assert.equal(p.window.__cb2OpenVideo("aqz-KE-bpKQ"), false, "no command resolver yet: the app loads the page instead");
  const commands = [];
  p.window._yttv = { app: { instance: { resolveCommand: (command) => commands.push(command) } } };
  assert.equal(p.window.__cb2OpenVideo("aqz-KE-bpKQ"), true);
  same(commands, [{ watchEndpoint: { videoId: "aqz-KE-bpKQ" } }]);
  assert.equal(p.window.__cb2OpenVideo("not an id!"), false);
});

test("now-playing: the position goes about once a second while playing", async () => {
  const { p, video } = await nowPlayingPage("https://ott-firetv-hyb.tubitv.com/", "Tubi");
  // The page's clock is the fake one.
  p.window.Date.now = () => p.clock.now;
  await video.play();
  const start = p.posted.cb2NowPlaying.length;
  for (let i = 0; i < 4; i++) {
    video.currentTime += 0.25;
    video.dispatchEvent(new p.window.Event("timeupdate"));
  }
  assert.equal(p.posted.cb2NowPlaying.length, start, "within the second: nothing more");
  await p.clock.advance(1000);
  video.currentTime += 0.25;
  video.dispatchEvent(new p.window.Event("timeupdate"));
  assert.equal(JSON.parse(p.posted.cb2NowPlaying.at(-1)).position, 1.25);
});

// ---- primevideo-ads.js -------------------------------------------------------------------------

const PRIME = "https://www.primevideo.com/detail/0ABC/";
const PLAYBACK_URL = "https://atv-ps.primevideo.com/playback/prs/GetVodPlaybackResources?deviceTypeID=X&titleId=Y";

/** A Prime Video page whose network answers GetVodPlaybackResources with the saved playlist. */
async function primePage(mods = { "primevideo.ads": {} }) {
  const p = await newPage({ url: PRIME });
  const requests = [];
  p.window.fetch = async (input) => {
    const url = typeof input === "string" ? input : input.url;
    requests.push(url);
    const Response = p.eval("Response");
    if (url.includes("GetVodPlaybackResources")) return new Response(fixture("primevideo-playback-with-ads.json"));
    return new Response('{"description":{},"playlist":[{"type":"AD"}]}');
  };
  p.run(script("primevideo-ads.js"), mods);
  return { p, requests };
}

const playlistOf = (data) => data.vodPlaylistedPlaybackUrls.result.playbackUrls.intraTitlePlaylist;

// ---- primevideo-native.js ----------------------------------------------------------------------

/** A Prime Video title playing in the website's player, with primevideo-native.js (the hand-over to the app's player). */
async function primeNativePage() {
  const p = await newPage({
    url: PRIME,
    html: '<div id="dv-web-player"><span class="atvwebplayersdk-title-text">Reacher</span>' +
      '<span class="atvwebplayersdk-subtitle-text">S1 E8 Pie</span><video data-box="0,0,1280,720"></video></div>',
  });
  p.window.Date.now = () => p.clock.now;
  const Response = p.eval("Response");
  // What reaches the network: the tests' answer below; the page's own (PES) session is answered by
  // primevideo-native.js itself while the app's player has the title, and not seen here.
  const requests = [];
  p.window.fetch = async (url, init) => {
    requests.push({ url: String(url), body: init?.body ? JSON.parse(init.body) : null });
    if (/cdp\/playback\/pes\/StartSession/.test(String(url))) {
      return new Response(JSON.stringify({ callbackIntervalInSeconds: 180, sessionToken: "TOKEN" }), { status: 200 });
    }
    return new Response(JSON.stringify({
      sessionization: { sessionHandoffToken: "HAND" },
      timedTextUrls: { result: { subtitleUrls: [
        { type: "Sdh", languageCode: "en-us", displayName: "English [CC]", url: "https://tt.example/en-cc.ttml2" },
        { type: "Subtitle", languageCode: "en-us", displayName: "English", url: "https://tt.example/en.ttml2" },
        { type: "Sdh", languageCode: "fr-fr", displayName: "Français [CC]", url: "https://tt.example/fr-cc.ttml2" },
      ] } },
      vodPlaylistedPlaybackUrls: { result: { playbackUrls: { fullTitleDurationMs: 100000, intraTitlePlaylist: [
        { type: "Remote" },
        { type: "Main", startMs: 0, endMs: 60000, urls: [{ url: "https://cdn.example/a.mpd" }, { url: "https://akamai.example/a.mpd" }] },
        { type: "Remote" },
        { type: "Main", startMs: 60000, endMs: 100000, urls: [{ url: "https://cdn.example/b.mpd" }] },
      ] } } },
    }));
  };
  p.run(script("primevideo-native.js"));
  const video = p.document.querySelector("video");
  video.duration = 100;
  return { p, video, requests, sent: () => p.posted.cb2Prime.map((m) => JSON.parse(m)) };
}

test("primevideo-native: once the title plays, its video pauses and the app is given the pieces, the licence and the place", async () => {
  const { p, video, sent } = await primeNativePage();
  await p.window.fetch(PLAYBACK_URL, { method: "POST", body: JSON.stringify({ globalParameters: { playbackEnvelope: "ENV" } }) });
  video.currentTime = 42;
  await video.play();
  assert.equal(sent().length, 0, "not at once: the page seeks to Amazon's resume point first");
  await p.clock.advance(1600);
  assert.equal(video.paused, true, "the page's video stops");
  const [play] = sent();
  assert.equal(play.type, "play");
  assert.equal(play.titleId, "Y");
  assert.equal(play.position, 42);
  assert.equal(play.envelope, "ENV");
  assert.equal(play.handoff, "HAND");
  assert.equal(play.license, "https://atv-ps.primevideo.com/playback/drm-vod/GetWidevineLicense?deviceTypeID=X&titleId=Y");
  same(play.mains, [{ url: "https://cdn.example/a.mpd", startMs: 0, endMs: 60000 }, { url: "https://cdn.example/b.mpd", startMs: 60000, endMs: 100000 }]);
  same(play.title, { name: "Pie", series: "Reacher", season: "1", episode: "8" });
  // One subtitle file per language, the plain one before CC.
  same(play.subtitles, [
    { url: "https://tt.example/en.ttml2", language: "en-us", name: "English" },
    { url: "https://tt.example/fr-cc.ttml2", language: "fr-fr", name: "Français [CC]" },
  ]);
  // While the app's player has it, the page doesn't play it.
  await video.play();
  assert.equal(video.paused, true);
  // The app's player couldn't: the page plays on from where it got to.
  p.window.cb2Prime.send(JSON.stringify({ go: "page", position: 75 }));
  assert.equal(video.currentTime, 75);
  assert.equal(video.paused, false);
});

test("primevideo-native: the page's own watch session is silenced while the app's player has the title; a hand-back or the end lets it through", async () => {
  const start = async (go) => {
    const { p, video, requests } = await primeNativePage();
    await p.window.fetch(PLAYBACK_URL, { method: "POST", body: JSON.stringify({ globalParameters: { playbackEnvelope: "ENV" } }) });
    video.currentTime = 42;
    await video.play();
    await p.clock.advance(1600);
    // The website's player starts its own playback session, just before it is handed over.
    const begun = await p.window.fetch("https://atv-ps.primevideo.com/cdp/playback/pes/StartSession", {
      method: "POST",
      body: JSON.stringify({ sessionHandoff: "HAND", streamInfo: {} }),
    });
    assert.equal((await begun.json()).sessionToken, "TOKEN");
    if (go) p.window.cb2Prime.send(JSON.stringify({ go, position: 75 }));
    const pes = (call) => p.window.fetch(`https://atv-ps.primevideo.com/cdp/playback/pes/${call}`, {
      method: "POST",
      body: JSON.stringify({ sessionToken: "TOKEN", streamInfo: {} }),
    });
    return { p, pes, heard: () => requests.filter((r) => /pes\//.test(r.url)).length };
  };
  // Watched on in the app's player: the page's updates and stop are answered here, unheard by
  // Amazon (its video is paused at the hand-over place, which would undo the app's place).
  const { p, pes, heard } = await start();
  assert.equal((await (await pes("UpdateSession")).json()).sessionToken, "TOKEN");
  same(await (await pes("StopSession")).json(), {});
  assert.equal(heard(), 1, "only the session's start was Amazon's");
  // A hand-back to the page: it goes on with the title, its session with it.
  p.window.cb2Prime.send(JSON.stringify({ go: "page", position: 75 }));
  await pes("UpdateSession");
  assert.equal(heard(), 2);
  // Done: the page is moved to the app's place and closes, so its own report would say the same;
  // the app's stop stays the one that counts.
  const done = await start("done");
  await done.pes("UpdateSession");
  assert.equal(done.heard(), 1);
  // The end: the page's own last seconds tell Amazon the title was watched.
  const ended = await start("ended");
  await ended.pes("UpdateSession");
  assert.equal(ended.heard(), 2);
});

test("primevideo-native: watched to the end, the page goes on to the next episode and hands it over again; else it closes", async () => {
  const { p, video, sent } = await primeNativePage();
  const player = p.document.querySelector("#dv-web-player");
  const clicks = [];
  const button = (label) => {
    const b = p.document.createElement("button");
    b.setAttribute("aria-label", label);
    b.addEventListener("click", () => clicks.push(label));
    player.appendChild(b);
  };
  button("Close player");
  button("Next Episode");
  await p.window.fetch(PLAYBACK_URL, { method: "POST", body: JSON.stringify({ globalParameters: { playbackEnvelope: "ENV" } }) });
  video.currentTime = 10;
  await video.play();
  await p.clock.advance(1600);
  assert.equal(sent().length, 1);
  p.window.cb2Prime.send(JSON.stringify({ go: "ended" }));
  assert.equal(video.currentTime, 97, "to its last moments: Amazon counts it watched");
  await p.clock.advance(900);
  same(clicks, ["Next Episode"]);
  // The next episode plays in the page and goes to the app's player again.
  await p.window.fetch(PLAYBACK_URL, { method: "POST", body: JSON.stringify({ globalParameters: { playbackEnvelope: "ENV2" } }) });
  video.pause();
  video.currentTime = 0;
  await video.play();
  await p.clock.advance(1600);
  assert.equal(sent().length, 2);
  assert.equal(sent()[1].envelope, "ENV2");
  // The last episode or a film (no Next Episode): the page plays its last seconds, and Amazon's own
  // end of a title follows.
  player.querySelector('[aria-label="Next Episode"]').remove();
  p.window.cb2Prime.send(JSON.stringify({ go: "ended" }));
  await p.clock.advance(900);
  same(clicks, ["Next Episode"]);
  assert.equal(video.paused, false);
  assert.equal(video.currentTime, 97);
});

test("primevideo-native: done moves the page to the place reached and closes its player; a muted preview or an old answer is never handed over", async () => {
  const { p, video, sent } = await primeNativePage();
  // A preview: muted.
  await p.window.fetch(PLAYBACK_URL, { method: "POST", body: JSON.stringify({ globalParameters: { playbackEnvelope: "ENV" } }) });
  video.muted = true;
  await video.play();
  await p.clock.advance(1600);
  assert.equal(sent().length, 0);
  video.pause();
  video.muted = false;
  // An answer read long before the title plays isn't this title's.
  await p.clock.advance(130000);
  await video.play();
  await p.clock.advance(1600);
  assert.equal(sent().length, 0);
  // A fresh one is.
  await p.window.fetch(PLAYBACK_URL, { method: "POST", body: JSON.stringify({ globalParameters: { playbackEnvelope: "ENV" } }) });
  video.pause();
  await video.play();
  await p.clock.advance(1600);
  assert.equal(sent().length, 1);
  const closes = [];
  p.document.querySelector("#dv-web-player").appendChild(p.document.createElement("button"));
  const close = p.document.querySelector("#dv-web-player button");
  close.setAttribute("aria-label", "Close player");
  close.addEventListener("click", () => closes.push("close"));
  p.window.cb2Prime.send(JSON.stringify({ go: "done", position: 90 }));
  assert.equal(video.currentTime, 90, "Amazon's resume point follows the app's player");
  await p.clock.advance(500);
  same(closes, ["close"]);
});

test("primevideo-ads: the playlist loses its ad breaks and pause ads; the title's pieces keep their times", async () => {
  const { p } = await primePage();
  const data = await (await p.window.fetch(PLAYBACK_URL, { method: "POST" })).json();
  const list = playlistOf(data);
  same(list.map((i) => i.type), ["Card", "Main", "Main"]);
  // The pieces meet where the break was, in the title's time, so resume points stay right.
  same(list.filter((i) => i.type === "Main").map((i) => [i.startMs, i.endMs]), [[0, 638012], [638012, 1491000]]);
  const urls = data.vodPlaylistedPlaybackUrls.result.playbackUrls;
  assert.ok(!("pauseBehavior" in urls) && !("pauseAdsResolution" in urls), "pause ads still there");
  assert.equal(urls.fullTitleDurationMs, 1497006);
  assert.equal(list[1].urls[0].url, "https://cdn.example/dm/TOKEN3/title/manifest.mpd");
  same(p.acted(), ["primevideo.ads"]);
});

test("primevideo-ads: text() is cleaned too, and the answer keeps its status", async () => {
  const { p } = await primePage();
  const response = await p.window.fetch(PLAYBACK_URL);
  assert.equal(response.status, 200);
  const text = await response.text();
  assert.ok(!text.includes("getVideoAds") && !text.includes("PAUSE"));
});

test("primevideo-ads: an ad request is answered with an empty break, without asking the network", async () => {
  const { p, requests } = await primePage();
  const url = "https://atv-ps.primevideo.com/cdp/getVideoAds?version=v1&adDeliverySessionId=S1&adMarkerId=638012&failover=false";
  const data = await (await p.window.fetch(url)).json();
  same(data, { description: { adDeliverySessionId: "S1", adMarkerId: "638012" }, playlist: [] });
  same(requests, []);
  same(p.acted(), ["primevideo.ads"]);
});

test("primevideo-ads: other answers, and a playlist with no piece of the title, are left alone", async () => {
  const { p } = await primePage();
  const adsOnly = JSON.stringify({ vodPlaylistedPlaybackUrls: { result: { playbackUrls: { intraTitlePlaylist: [{ type: "Remote" }] } } } });
  // Another address passes through untouched.
  const other = await (await p.window.fetch("https://www.primevideo.com/api/getDetailPage")).json();
  same(other.playlist, [{ type: "AD" }]);
  same(p.acted(), []);
  // Ads alone: nothing to play either way, so nothing is changed.
  const { p: q } = await newPageWithPlayback(adsOnly);
  const data = await (await q.window.fetch(PLAYBACK_URL)).json();
  same(playlistOf(data), [{ type: "Remote" }]);
  same(q.acted(), []);
});

async function newPageWithPlayback(body) {
  const p = await newPage({ url: PRIME });
  p.window.fetch = async () => new (p.eval("Response"))(body);
  p.run(script("primevideo-ads.js"), { "primevideo.ads": {} });
  return { p };
}

test("primevideo-ads: with the mod off nothing changes", async () => {
  const { p, requests } = await primePage({});
  const data = await (await p.window.fetch(PLAYBACK_URL)).json();
  same(playlistOf(data).map((i) => i.type), ["Remote", "Card", "Main", "Remote", "Main"]);
  assert.ok("pauseAdsResolution" in data.vodPlaylistedPlaybackUrls.result.playbackUrls);
  await p.window.fetch("https://atv-ps.primevideo.com/cdp/getVideoAds?adMarkerId=0");
  assert.equal(requests.length, 2);
  same(p.acted(), []);
});

test("now-playing: a video says it is one, with its size, for picture-in-picture's window", async () => {
  const { video, last } = await nowPlayingPage("https://ott-firetv-hyb.tubitv.com/", "Tubi");
  video.videoWidth = 1920;
  video.videoHeight = 800;
  await video.play();
  assert.equal(last().video, true);
  assert.equal(last().width, 1920);
  assert.equal(last().height, 800);
});

test("now-playing: sound alone isn't a video", async () => {
  const { p, last } = await nowPlayingPage("https://ott-firetv-hyb.tubitv.com/", "Tubi", '<audio src="https://example.com/a.mp3"></audio>');
  await p.document.querySelector("audio").play();
  assert.equal(last().state, "playing");
  assert.equal(last().video, false);
  assert.equal(last().width, 0);
});

// ---- picture-only.js ---------------------------------------------------------------------------

// A TV app's watch screen: the app scaled by a transform, the player with its video (sized by the
// page), controls and captions beside it, rows of tiles, and an overlay at the end of the body.
const WATCH_SCREEN =
  '<div id="app" style="transform: scale(1.5); opacity: 0.9">' +
    '<div id="player" class="player" style="position: relative">' +
      '<video src="https://example.com/v.mp4" style="width: 960px; height: 540px; left: 10px" controls=""></video>' +
      '<div id="controls">Play</div>' +
      '<div id="captions">Hello</div>' +
    "</div>" +
    '<div id="rows"><div class="tile">A</div></div>' +
  "</div>" +
  '<div id="overlay" style="z-index: 10">Ad</div>' +
  "<script></script>";

async function pictureOnlyPage(html = WATCH_SCREEN) {
  const p = await newPage({ url: "https://www.youtube.com/tv", html });
  p.window.Date.now = () => p.clock.now;
  p.run(script("picture-only.js"));
  const $ = (selector) => p.document.querySelector(selector);
  const pip = (on) => p.window.cb2Pip.send(JSON.stringify({ pip: on }));
  return { p, $, pip, video: $("video") };
}

const styles = (p) => [...p.document.body._descendants()].map((el) => `${el.tagName}#${el.id}=${el.getAttribute("style")}`);

test("picture-only: the page says it is there, so the app can tell it", async () => {
  const { p } = await pictureOnlyPage();
  same(p.posted.cb2Pip.map((m) => JSON.parse(m)), [{ ready: true }]);
});

test("picture-only: pip on shows the playing video alone, filling the window", async () => {
  const { p, $, pip, video } = await pictureOnlyPage();
  await video.play();
  pip(true);
  const style = video.style;
  for (const [name, value] of [["position", "fixed"], ["top", "0px"], ["left", "0px"], ["right", "0px"], ["bottom", "0px"],
    ["width", "100%"], ["height", "100%"], ["object-fit", "contain"], ["background-color", "black"], ["z-index", "2147483647"],
    ["visibility", "visible"], ["opacity", "1"]]) {
    assert.equal(style.getPropertyValue(name), value, name);
    assert.equal(style.getPropertyPriority(name), "important", `${name} important`);
  }
  assert.ok(!video.hasAttribute("controls"), "no native controls");
  // Everything beside it, at every level, is transparent: controls, captions, rows, the overlay.
  for (const id of ["controls", "captions", "rows", "overlay"]) {
    assert.equal($(`#${id}`).style.getPropertyValue("opacity"), "0", id);
    assert.equal($(`#${id}`).style.getPropertyPriority("opacity"), "important", id);
  }
  // Its ancestors don't trap or fade it.
  for (const id of ["player", "app"]) {
    assert.equal($(`#${id}`).style.getPropertyValue("transform"), "none", id);
    assert.equal($(`#${id}`).style.getPropertyValue("opacity"), "1", id);
  }
  assert.equal($("script").getAttribute("style"), null, "a script element is left alone");
  assert.equal(p.document.documentElement.getAttribute("style"), null, "<html> is left alone");
  assert.equal(video.paused, false, "still playing");
});

test("picture-only: pip off restores every element exactly", async () => {
  const { p, pip, video } = await pictureOnlyPage();
  const before = styles(p);
  await video.play();
  pip(true);
  await p.clock.advance(5000);
  pip(false);
  same(styles(p), before);
  assert.ok(video.hasAttribute("controls"), "native controls back");
  // And again: on and off as often as the window comes and goes.
  pip(true);
  pip(false);
  same(styles(p), before);
});

test("picture-only: what the page changes meanwhile stays the page's", async () => {
  const { p, $, pip, video } = await pictureOnlyPage();
  await video.play();
  pip(true);
  // The page's player sets the video's size for the small window, and hides its controls.
  video.style.setProperty("width", "320px");
  $("#controls").style.setProperty("display", "none");
  await p.clock.advance(1000);
  // Set back while it lasts.
  assert.equal(video.style.getPropertyValue("width"), "100%");
  assert.equal(video.style.getPropertyPriority("width"), "important");
  pip(false);
  // The video's own size from before; the controls as the page left them.
  assert.equal(video.style.getPropertyValue("width"), "960px");
  assert.equal(video.style.getPropertyValue("position"), "");
  assert.equal($("#controls").style.getPropertyValue("display"), "none");
  assert.equal($("#controls").style.getPropertyValue("opacity"), "");
});

test("picture-only: the page doesn't hear the window's blur or resize meanwhile", async () => {
  const { p, pip, video } = await pictureOnlyPage();
  const heard = [];
  p.window.addEventListener("blur", () => heard.push("blur"));
  p.window.addEventListener("resize", () => heard.push("resize"));
  await video.play();
  pip(true);
  p.window.dispatchEvent(new p.window.Event("blur"));
  p.window.dispatchEvent(new p.window.Event("resize"));
  same(heard, []);
  pip(false);
  p.window.dispatchEvent(new p.window.Event("resize"));
  same(heard, ["resize"]);
});

test("picture-only: a pause the page makes as the window shrinks is undone; a later one isn't", async () => {
  const { p, pip, video } = await pictureOnlyPage();
  await video.play();
  pip(true);
  await p.clock.advance(500);
  video.pause();
  await p.clock.advance(0);
  assert.equal(video.paused, false, "plays on");
  await p.clock.advance(5000);
  video.pause(); // the user's pause, from the remote's media key
  assert.equal(video.paused, true);
});

test("picture-only: Pause from the launcher just after the window shrinks stays paused", async () => {
  const { p, pip, video } = await pictureOnlyPage();
  p.run(script("now-playing.js"));
  await video.play();
  pip(true);
  await p.clock.advance(1800);
  p.window.cb2NowPlaying.send(JSON.stringify({ action: "pause" }));
  await p.clock.advance(100);
  assert.equal(video.paused, true, "one press is enough");
  p.window.cb2NowPlaying.send(JSON.stringify({ action: "play" }));
  await p.clock.advance(100);
  assert.equal(video.paused, false);
});

test("picture-only: another video that starts (an ad, the next episode) takes over", async () => {
  const { p, $, pip, video } = await pictureOnlyPage(WATCH_SCREEN.replace('<div id="controls">', '<video id="next" src="https://example.com/n.mp4"></video><div id="controls">'));
  const next = $("#next");
  await video.play();
  pip(true);
  assert.equal(next.style.getPropertyValue("opacity"), "0");
  video.pause();
  video.ended = true;
  await next.play();
  await p.clock.advance(1000);
  assert.equal(next.style.getPropertyValue("position"), "fixed");
  assert.equal(video.style.getPropertyValue("position"), "", "the first one is as it was");
  assert.equal(video.style.getPropertyValue("opacity"), "0", "and hidden beside the new one");
  pip(false);
  assert.equal(next.getAttribute("style"), null);
});

test("picture-only: with no video yet the page is left as it is, and the video found once it plays", async () => {
  const { p, pip, video } = await pictureOnlyPage();
  const before = styles(p);
  pip(true);
  same(styles(p), before);
  await video.play();
  await p.clock.advance(1000);
  assert.equal(video.style.getPropertyValue("position"), "fixed");
  pip(false);
  same(styles(p), before);
});

test("picture-only: frames inside the page are left alone", async () => {
  const p = await newPage({ url: "https://www.youtube.com/tv", html: WATCH_SCREEN, top: false });
  p.run(script("picture-only.js"));
  same(p.posted.cb2Pip, []);
});

// ---- tubi-tv.js --------------------------------------------------------------------------------

/** Tubi's page at [url], with tubi-tv.js, a history that counts its back()s and Tubi's own Back handler. */
async function tubiPage(url) {
  const p = await newPage({ url });
  const seen = { back: 0, page: 0 };
  p.window.history = { length: 3, back: () => seen.back++ };
  p.run(script("tubi-tv.js"));
  p.window.addEventListener("keydown", (e) => { if (e.keyCode === 27) seen.page++; });
  const press = () => {
    p.window.dispatchEvent(new p.window.KeyboardEvent("keydown", { key: "Escape", keyCode: 27 }));
    p.window.dispatchEvent(new p.window.KeyboardEvent("keyup", { key: "Escape", keyCode: 27 }));
  };
  return { p, seen, press };
}

test("tubi-tv: one Back in a live channel's player goes back to the guide too", async () => {
  const { seen, press } = await tubiPage("https://ott-firetv-hyb.tubitv.com/ott/live/400000179");
  press();
  same(seen, { back: 1, page: 0 });
});

test("tubi-tv: one Back in the player goes back a page, and Tubi doesn't see it", async () => {
  const { seen, press } = await tubiPage("https://ott-firetv-hyb.tubitv.com/ott/player/100012345");
  press();
  same(seen, { back: 1, page: 0 });
});

test("tubi-tv: Back elsewhere (a title page, the live guide, a trailer) is Tubi's own", async () => {
  for (const url of ["https://ott-firetv-hyb.tubitv.com/ott/video/100012345", "https://ott-firetv-hyb.tubitv.com/mode/live", "https://ott-firetv-hyb.tubitv.com/ott/player/1/trailer/2"]) {
    const { seen, press } = await tubiPage(url);
    press();
    same(seen, { back: 0, page: 1 }, url);
  }
});

/** A stand-in for Tubi's Redux store (only ottUI.epg), reached from #app through React's fiber. */
function tubiStore(p, epg) {
  const listeners = [];
  const store = {
    state: { ottUI: { epg: { activeContentId: "", activeContainerId: "", focusedContentIndex: 0, focusedProgramIndex: 0, ...epg } } },
    sent: [],
    getState: () => store.state,
    subscribe: (fn) => listeners.push(fn),
    // Tubi's reducer: each field given replaces the one kept.
    dispatch(action) {
      store.sent.push(action);
      if (action.type === "tb/ott/SET_EPG_ACTIVE_CONTENT") {
        const { focusedId, focusedContainerId, focusedContentIndex } = action.payload;
        const e = store.state.ottUI.epg;
        store.state = { ottUI: { epg: { ...e, focusedContentId: focusedId ?? e.focusedContentId, focusedContainerId: focusedContainerId ?? e.focusedContainerId, focusedContentIndex: focusedContentIndex ?? e.focusedContentIndex } } };
      }
      for (const fn of listeners) fn();
    },
    // Tubi changing its own state (the guide's focus moving, the player clearing the category).
    set(epgChange) {
      store.state = { ottUI: { epg: { ...store.state.ottUI.epg, ...epgChange } } };
      for (const fn of listeners) fn();
    },
  };
  const app = p.document.createElement("div");
  app.setAttribute("id", "app");
  app["__reactFiber$abc"] = { memoizedProps: { className: "x" }, return: { memoizedProps: { store }, return: null } };
  p.document.body.appendChild(app);
  return store;
}

const TUBI = "https://ott-firetv-hyb.tubitv.com";
const key = (p, keyCode) => p.window.dispatchEvent(new p.window.KeyboardEvent("keydown", { keyCode, isTrusted: true }));

test("tubi-tv: Back from a live channel puts the guide's focus back on the category it was opened from", async () => {
  // Best of Family Feud is listed under Recommended (first) and Games & Competition (row 79).
  const { p, seen, press } = await tubiPage(`${TUBI}/mode/live`);
  const store = tubiStore(p, { focusedContentId: "653200", focusedContainerId: "games_competition", focusedContentIndex: 80 });
  key(p, 38); // Up onto Family Feud
  store.set({ focusedContentId: "400000196", focusedContentIndex: 79 });
  // OK: the channel's player; Tubi clears the category.
  p.window.location.pathname = "/ott/live/400000196";
  store.set({ focusedContainerId: "" });
  press();
  assert.equal(seen.back, 1);
  // The guide again: Tubi would focus the channel's first listing, under Recommended.
  p.window.location.pathname = "/mode/live";
  store.set({ focusedContainerId: "recommended_linear_channels", focusedContentIndex: 0 });
  same(store.state.ottUI.epg.focusedContainerId, "games_competition");
  same(store.state.ottUI.epg.focusedContentIndex, 79);
  same(store.state.ottUI.epg.focusedContentId, "400000196");
});

test("tubi-tv: after Back the focus is the user's again: their own move under another category stays", async () => {
  const { p, press } = await tubiPage(`${TUBI}/mode/live`);
  const store = tubiStore(p, { focusedContentId: "400000196", focusedContainerId: "games_competition", focusedContentIndex: 79 });
  key(p, 40);
  store.set({ focusedContentId: "400000196" });
  p.window.location.pathname = "/ott/live/400000196";
  store.set({ focusedContainerId: "" });
  press();
  p.window.location.pathname = "/mode/live";
  store.set({ focusedContainerId: "" });
  same(store.state.ottUI.epg.focusedContainerId, "games_competition");
  key(p, 38); // the user moves on, onto the same channel's other listing
  store.set({ focusedContainerId: "recommended_linear_channels", focusedContentIndex: 0 });
  same(store.state.ottUI.epg.focusedContainerId, "recommended_linear_channels");
});

test("tubi-tv: Back from a channel other than the one left in the guide changes nothing in the guide", async () => {
  const { p, seen, press } = await tubiPage(`${TUBI}/mode/live`);
  const store = tubiStore(p, { focusedContentId: "400000196", focusedContainerId: "games_competition", focusedContentIndex: 79 });
  key(p, 40);
  store.set({});
  // Channel up in the player: another channel.
  p.window.location.pathname = "/ott/live/715952";
  press();
  assert.equal(seen.back, 1);
  p.window.location.pathname = "/mode/live";
  store.set({ focusedContentId: "715952", focusedContainerId: "recommended_linear_channels", focusedContentIndex: 2 });
  same(store.sent, []);
  same(store.state.ottUI.epg.focusedContainerId, "recommended_linear_channels");
});

// ---- exit-dialog.js ----------------------------------------------------------------------------

/** Tubi's page with exit-dialog.js, recording the Back that reaches the page. */
async function exitPage(html = "<div id=menu>Home</div>") {
  const p = await newPage({ url: "https://ott-firetv-hyb.tubitv.com/", html });
  p.run(script("exit-dialog.js"));
  const reached = [];
  p.window.addEventListener("keydown", (e) => { if (!e.isTrusted) reached.push(e.keyCode); });
  const back = (isTrusted = true) => p.window.dispatchEvent(new p.window.KeyboardEvent("keydown", { keyCode: 27, isTrusted }));
  const ask = () => {
    const dialog = p.document.createElement("div");
    dialog.textContent = "Are you sure? Do you really want to exit Tubi? Cancel Exit";
    p.document.body.appendChild(dialog);
  };
  const left = () => p.posted.cb2Mod.filter((m) => JSON.parse(m).leave).length;
  return { p, reached, back, ask, left };
}

test("exit-dialog: the exit question after Back is closed with Back and the app leaves to the picker", async () => {
  const { p, reached, back, ask, left } = await exitPage();
  back();
  await p.clock.advance(100);
  assert.equal(left(), 0, "nothing asked yet");
  ask();
  await p.clock.advance(100);
  assert.equal(left(), 1);
  same(reached, [27], "the question closed with Back, as the remote's");
  await p.clock.advance(2000);
  assert.equal(left(), 1, "once");
});

test("exit-dialog: Pluto's wording is the same question", async () => {
  const { p, back, ask, left } = await exitPage();
  back();
  ask();
  p.document.body.textContent = "Are you sure you would like to exit Pluto TV? No Yes";
  await p.clock.advance(100);
  assert.equal(left(), 1);
});

test("exit-dialog: Back that opens something else leaves nothing, and the question long after a Back is not taken", async () => {
  const { p, back, ask, left } = await exitPage();
  back();
  await p.clock.advance(2000);
  ask();
  await p.clock.advance(1000);
  assert.equal(left(), 0);
});

test("exit-dialog: OK on a menu's own Exit item (Paramount+'s) that asks the question leaves too; OK on the question is its own", async () => {
  const { p, reached, left } = await exitPage();
  const ok = () => p.window.dispatchEvent(new p.window.KeyboardEvent("keydown", { keyCode: 13, isTrusted: true }));
  ok();
  await p.clock.advance(100);
  assert.equal(left(), 0, "nothing asked yet");
  p.document.body.textContent = "Are you sure you would like to exit Paramount+? No Yes";
  await p.clock.advance(100);
  assert.equal(left(), 1);
  same(reached, [27], "the question closed with Back");
  const t = await exitPage();
  t.ask();
  t.p.window.dispatchEvent(new t.p.window.KeyboardEvent("keydown", { keyCode: 13, isTrusted: true }));
  await t.p.clock.advance(200);
  assert.equal(t.left(), 0, "OK on No (or Yes) with the question up is the page's");
});

test("exit-dialog: a question that a script's Back doesn't close (Paramount+'s) is closed with its No", async () => {
  const { p, left } = await exitPage();
  p.window.dispatchEvent(new p.window.KeyboardEvent("keydown", { keyCode: 13, isTrusted: true }));
  const dialog = p.document.createElement("div");
  const title = p.document.createElement("h2");
  title.textContent = "Are you sure you would like to exit Paramount+?";
  const no = p.document.createElement("button");
  no.textContent = "No";
  const yes = p.document.createElement("button");
  yes.textContent = "Yes";
  for (const el of [title, no, yes]) dialog.appendChild(el);
  p.document.body.appendChild(dialog);
  const pressed = [];
  no.addEventListener("click", () => { pressed.push("no"); dialog.remove(); });
  yes.addEventListener("click", () => pressed.push("yes"));
  await p.clock.advance(100);
  assert.equal(left(), 1);
  await p.clock.advance(300);
  same(pressed, ["no"]);
});

test("exit-dialog: keys that aren't the remote's Back, and frames, are left alone", async () => {
  const { p, back, ask, left } = await exitPage();
  back(false);
  ask();
  await p.clock.advance(200);
  assert.equal(left(), 0);
  const frame = await newPage({ url: "https://ott-firetv-hyb.tubitv.com/", top: false });
  frame.run(script("exit-dialog.js"));
  frame.window.dispatchEvent(new frame.window.KeyboardEvent("keydown", { keyCode: 27, isTrusted: true }));
  const dialog = frame.document.createElement("div");
  dialog.textContent = "Do you really want to exit Tubi?";
  frame.document.body.appendChild(dialog);
  await frame.clock.advance(200);
  assert.equal(frame.posted.cb2Mod.length, 0);
});

// ---- paramount.js: fast-forward and rewind -----------------------------------------------------

async function paramountPlayer(duration) {
  const p = await newPage({ url: "https://www.paramountplus.com/smart-console-apps/lg-webos/", html: '<video src="blob:x"></video>' });
  p.window.innerWidth = 200;
  p.window.innerHeight = 50;
  const video = p.document.querySelector("video");
  video.duration = duration;
  video.currentTime = 100;
  // The page has an XMLHttpRequest (the script patches its open for the DRM token).
  p.window.XMLHttpRequest = class { open() {} };
  p.run(script("paramount.js"));
  let page = 0;
  p.window.addEventListener("keydown", () => page++);
  const key = (keyCode, repeat = false) => {
    const down = new p.window.KeyboardEvent("keydown", { keyCode });
    down.repeat = repeat;
    p.window.dispatchEvent(down);
  };
  return { video, key, pageKeys: () => page };
}

test("paramount: fast-forward and rewind are 10-second steps, each repeat of a held key one more", async () => {
  const { video, key, pageKeys } = await paramountPlayer(3000);
  key(70);
  assert.equal(video.currentTime, 110);
  key(70, true);
  key(70, true);
  assert.equal(video.currentTime, 130);
  key(83);
  assert.equal(video.currentTime, 120);
  assert.equal(pageKeys(), 0, "the page's own scan never starts");
});

test("paramount: live TV keeps the page's own keys", async () => {
  const { video, key, pageKeys } = await paramountPlayer(Infinity);
  key(70);
  assert.equal(video.currentTime, 100);
  assert.equal(pageKeys(), 1);
});

// ---- primevideo-tv.js: the player ---------------------------------------------------------------

// The site's control bar (as of 2 Dec 2026): it exists only for a second or two after a mouse moves.
const PRIME_BAR =
  '<div id="bar" data-box="0,0,1280,720">' +
  '<button aria-label="Close player" data-box="26,19,41,41"></button>' +
  '<button aria-label="Turn on subtitles" data-box="1011,19,41,41"></button>' +
  '<button aria-label="Mute" data-box="1052,19,41,41"></button>' +
  '<input type="range" aria-label="Volume" data-box="1056,69,32,151">' +
  '<button aria-label="Speed: 1x" data-box="1173,19,41,41">1x</button>' +
  '<button aria-label="Settings" data-box="1214,19,41,41"></button>' +
  '<button role="button" data-box="26,565,120,45">In scene</button>' +
  '<input type="range" aria-label="Seek" data-box="87,630,1105,3">' +
  '<button aria-label="Skip back 10 seconds" data-box="563,655,41,41"></button>' +
  '<button aria-label="Play" data-box="613,649,54,54"></button>' +
  '<button aria-label="Skip forward 10 seconds" data-box="677,655,41,41"></button>' +
  "</div>";

/** A Prime Video page at [url] with primevideo-tv.js (a 1280 by 720 window); [reached]: the keys the site's own handlers get. */
async function primeTvPage(html = "", url = "https://www.primevideo.com/") {
  const p = await newPage({ url, html });
  p.window.innerWidth = 1280;
  p.window.innerHeight = 720;
  p.window.Date.now = () => p.clock.now;
  const dom = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  const reached = [];
  p.document.addEventListener("keydown", (e) => reached.push(e.key));
  p.run(script("primevideo-tv.js"));
  const press = (key, init = {}) => {
    const target = p.document.activeElement || p.document.body;
    const down = new dom.KeyboardEvent("keydown", { key, ...init });
    target.dispatchEvent(down);
    target.dispatchEvent(new dom.KeyboardEvent("keyup", { key, ...init }));
    return down;
  };
  const label = () => p.document.activeElement?.getAttribute("aria-label") ?? p.document.activeElement?.tagName ?? null;
  const notes = () => p.document.body.children.map((c) => c.textContent).filter(Boolean);
  return { p, dom, reached, press, label, notes };
}

/** The player: a playing video, and the site showing its bar for 1.7 s after each mouse move (and, as it does, ignoring other synthetic events). */
async function primePlayer() {
  const t = await primeTvPage('<div id="dv-web-player" data-box="0,0,1280,720"><video data-box="0,0,1280,720"></video></div>');
  const { p, dom } = t;
  const root = p.document.querySelector("#dv-web-player");
  const video = p.document.querySelector("video");
  video.currentTime = 100;
  video.duration = 3000;
  await video.play();
  const site = { moves: 0, timer: 0, volumeKeys: 0 };
  p.document.addEventListener("mousemove", () => {
    site.moves++;
    if (!root.querySelector("#bar")) dom.parseInto(root, PRIME_BAR);
    p.clock.clear(site.timer);
    site.timer = p.clock.setTimeout(() => root.querySelector("#bar")?.remove(), 1700);
  }, true);
  // The site's own Up and Down: its volume.
  p.document.addEventListener("keydown", (e) => {
    if (e.key === "ArrowUp" || e.key === "ArrowDown") {
      site.volumeKeys++;
      video.volume = Math.max(0, video.volume - 0.1);
    }
  });
  const barShown = () => Boolean(root.querySelector("#bar"));
  const control = (label) => root.querySelector(`[aria-label="${label}"]`);
  const named = () => p.document.activeElement?.getAttribute("aria-label") || p.document.activeElement?.textContent;
  return { ...t, root, video, site, barShown, control, named };
}

test("primevideo-tv: OK in the player toggles it and shows the site's bar; a pause says so", async () => {
  const { p, press, reached, video, barShown, notes } = await primePlayer();
  const ok = press("Enter");
  assert.equal(video.paused, true);
  assert.equal(ok.defaultPrevented, true);
  assert.ok(barShown(), "the bar is shown");
  same(reached, [], "the key never reaches the site");
  assert.ok(notes().some((n) => /Paused/.test(n)), "a visible pause state");
  press("Enter");
  assert.equal(video.paused, false);
  assert.ok(!notes().some((n) => /Paused/.test(n)), "and it goes when playing");
});

test("primevideo-tv: Up brings up the bar on its X-Ray button and the arrows move through it; never the volume", async () => {
  const { p, press, reached, video, barShown, label, named, site } = await primePlayer();
  const up = press("ArrowUp");
  assert.equal(up.defaultPrevented, true);
  assert.ok(barShown());
  await p.clock.advance(150);
  assert.equal(named(), "In scene");
  press("ArrowUp");
  assert.equal(label(), "Close player", "up to the top row");
  press("ArrowDown");
  assert.equal(named(), "In scene");
  press("ArrowDown");
  assert.equal(label(), "Seek");
  press("ArrowDown");
  assert.equal(label(), "Play");
  press("ArrowRight");
  assert.equal(label(), "Skip forward 10 seconds");
  press("ArrowRight");
  assert.equal(label(), "Skip forward 10 seconds", "stays at the edge");
  press("ArrowLeft");
  press("ArrowLeft");
  assert.equal(label(), "Skip back 10 seconds");
  assert.ok(barShown(), "and the bar is still up");
  same(reached, []);
  assert.equal(site.volumeKeys, 0);
  assert.equal(video.volume, 1);
  assert.equal(video.currentTime, 100, "arrows in the bar don't seek");
});

test("primevideo-tv: Up with no X-Ray button in the bar puts the focus on play", async () => {
  const { p, press, root, label } = await primePlayer();
  press("ArrowDown");
  root.querySelector("#bar").children.find((c) => c.textContent === "In scene").remove();
  press("ArrowUp");
  assert.equal(label(), "Play");
});

test("primevideo-tv: Down hides the bar from its bottom row, or when the focus isn't in it; from a hidden bar it only shows it", async () => {
  const { p, press, reached, root, barShown, label, site } = await primePlayer();
  const hidden = () => root.querySelector("#bar")?.style.getPropertyValue("visibility") === "hidden";
  const down = press("ArrowDown");
  assert.equal(down.defaultPrevented, true);
  assert.ok(barShown(), "any arrow brings the bar up");
  assert.ok(!["Play", "Pause"].includes(label()), "with the focus where it was");
  press("ArrowDown");
  assert.ok(hidden(), "and Down again hides it");
  await p.clock.advance(2600);
  assert.ok(!barShown());
  press("ArrowUp");
  await p.clock.advance(150);
  press("ArrowDown");
  press("ArrowDown");
  assert.equal(label(), "Play");
  press("ArrowDown");
  assert.ok(hidden(), "Down from the bottom row hides it");
  assert.notEqual(label(), "Play", "the focus goes with it");
  same(reached, []);
  assert.equal(site.volumeKeys, 0);
});

test("primevideo-tv: hitting Down again and again leaves the bar hidden instead of flickering it on and off", async () => {
  const { p, press, root, barShown } = await primePlayer();
  const hidden = () => root.querySelector("#bar")?.style.getPropertyValue("visibility") === "hidden";
  press("ArrowDown");
  assert.ok(barShown(), "the first Down brings the bar up");
  press("ArrowDown");
  assert.ok(hidden(), "the second hides it");
  for (let i = 0; i < 8; i++) {
    await p.clock.advance(150);
    press("ArrowDown");
    assert.ok(hidden(), `Down ${i + 3} leaves it hidden`);
  }
  // Left alone for a while, Down brings it up again.
  await p.clock.advance(2100);
  press("ArrowDown");
  assert.ok(barShown() && !hidden(), "after a pause Down shows it again");
});

test("primevideo-tv: hiding the bar never hides the video, even with a panel of the site's elsewhere in the player", async () => {
  const { p, press, root, video, dom, barShown } = await primePlayer();
  press("ArrowUp");
  await p.clock.advance(150);
  // X-Ray's panel (or a menu) drawn beside the video, not inside the bar: the controls' lowest common
  // holder is now the player itself, which holds the video.
  dom.parseInto(root, '<div id="panel"><button aria-label="Cast" data-box="900,100,200,60">Cast</button></div>');
  press("Escape");
  const hiddenOf = (el) => el.style.getPropertyValue("visibility") === "hidden";
  assert.ok(!hiddenOf(root), "the player is not hidden");
  assert.ok(!hiddenOf(video), "nor is the video");
  assert.ok(hiddenOf(root.querySelector('[aria-label="Play"]')), "the bar's controls are");
  assert.ok(barShown());
  await p.clock.advance(2600);
  assert.ok(!hiddenOf(video) && !hiddenOf(root), "and still nothing of the picture is hidden afterwards");
});

test("primevideo-tv: the mute button and volume slider are not in the way, and the volume is held at full", async () => {
  const { p, press, video, control, label, root } = await primePlayer();
  press("ArrowUp");
  await p.clock.advance(150);
  press("ArrowUp");
  assert.equal(label(), "Close player", "up from X-Ray, to the top row");
  press("ArrowRight");
  assert.equal(label(), "Turn on subtitles");
  press("ArrowRight");
  assert.equal(label(), "Speed: 1x", "Mute is skipped");
  press("ArrowLeft");
  press("ArrowLeft");
  assert.equal(label(), "Close player", "and the way back");
  // The site (or its saved setting) turns the volume down or mutes: it is put back.
  video.volume = 0.3;
  video.dispatchEvent(new p.window.Event("volumechange"));
  assert.equal(video.volume, 1);
  video.muted = true;
  video.dispatchEvent(new p.window.Event("volumechange"));
  assert.equal(video.muted, false);
  assert.ok(control("Mute"), "(it is hidden by the style sheet, not removed)");
  assert.ok(root);
});


test("primevideo-tv: a muted preview outside the player keeps its mute", async () => {
  const { p, press } = await primeTvPage('<div id="hero"><video data-box="0,0,200,100"></video></div>');
  const preview = p.document.querySelector("video");
  preview.muted = true;
  preview.dispatchEvent(new p.window.Event("volumechange"));
  assert.equal(preview.muted, true);
  assert.ok(press);
});

test("primevideo-tv: OK presses the control with the focus, and the focus stays in the bar when the site redraws it", async () => {
  const { p, press, control, label, video, root, dom } = await primePlayer();
  press("ArrowUp");
  await p.clock.advance(150);
  press("ArrowDown");
  press("ArrowDown");
  const clicks = [];
  control("Play").addEventListener("click", () => {
    clicks.push("Play");
    // The site swaps the button for a Pause one.
    const old = control("Play");
    old.setAttribute("aria-label", "Pause");
    const fresh = old.cloneNode ? old : old;
    fresh.remove();
    dom.parseInto(root.querySelector("#bar"), '<button aria-label="Pause" data-box="613,649,54,54"></button>');
  });
  press("Enter");
  same(clicks, ["Play"]);
  assert.equal(video.paused, false, "the key pressed the button, it didn't toggle the video as well");
  await p.clock.advance(300);
  assert.equal(label(), "Pause", "the focus went to the new button");
});

test("primevideo-tv: Left and Right seek 10 seconds each, add up, and show the bar", async () => {
  const { p, press, video, barShown, reached, notes } = await primePlayer();
  press("ArrowRight");
  assert.ok(barShown());
  assert.ok(notes().some((n) => /1:50/.test(n)), "the target is shown");
  await p.clock.advance(300);
  assert.equal(video.currentTime, 100, "not yet");
  press("ArrowRight");
  press("ArrowRight");
  await p.clock.advance(800);
  assert.equal(video.currentTime, 130);
  press("ArrowLeft");
  await p.clock.advance(800);
  assert.equal(video.currentTime, 120);
  same(reached, []);
});

test("primevideo-tv: nothing is seeked in the first 2 seconds of playing, or in the middle of a seek", async () => {
  const { p, press, video } = await primePlayer();
  video._playedSeconds = 0.4;
  press("ArrowRight");
  await p.clock.advance(1500);
  assert.equal(video.currentTime, 100, "too early: held back");
  video._playedSeconds = 2.5;
  await p.clock.advance(300);
  assert.equal(video.currentTime, 110, "made once it can be");
  // Still seeking (no 'seeked' yet): wait.
  video.seeking = true;
  press("ArrowRight");
  await p.clock.advance(1500);
  assert.equal(video.currentTime, 110);
  video.seeking = false;
  await p.clock.advance(300);
  assert.equal(video.currentTime, 120);
  // Not enough data yet.
  video.readyState = 1;
  press("ArrowLeft");
  await p.clock.advance(1500);
  assert.equal(video.currentTime, 120);
  video.readyState = 4;
  await p.clock.advance(300);
  assert.equal(video.currentTime, 110);
});

test("primevideo-tv: a seek that can't be made is dropped after a while", async () => {
  const { p, press, video } = await primePlayer();
  video.readyState = 1;
  press("ArrowRight");
  await p.clock.advance(15000);
  video.readyState = 4;
  await p.clock.advance(2000);
  assert.equal(video.currentTime, 100);
});

test("primevideo-tv: the bar hides 5 seconds after the last key, the mouse kept moving until then", async () => {
  const { p, press, barShown, site } = await primePlayer();
  press("ArrowUp");
  await p.clock.advance(4500);
  assert.ok(barShown(), "still shown");
  assert.ok(site.moves >= 4, `the mouse keeps moving (${site.moves})`);
  press("ArrowRight"); // any key keeps it
  await p.clock.advance(4500);
  assert.ok(barShown());
  await p.clock.advance(3000);
  assert.ok(!barShown(), "gone");
  const moves = site.moves;
  await p.clock.advance(3000);
  assert.equal(site.moves, moves, "and the mouse stays still");
});

test("primevideo-tv: Back hides the bar at once; the next Back is the site's (it closes the player)", async () => {
  const { p, press, reached, root, barShown, label } = await primePlayer();
  press("ArrowUp");
  await p.clock.advance(150);
  press("ArrowDown");
  press("ArrowDown");
  assert.equal(label(), "Play");
  const back = press("Escape");
  assert.equal(back.defaultPrevented, true);
  same(reached, []);
  assert.equal(root.querySelector("#bar").style.getPropertyValue("visibility"), "hidden");
  assert.notEqual(label(), "Play", "the focus is gone with it");
  await p.clock.advance(2000);
  assert.ok(!barShown());
  press("Escape");
  same(reached, ["Escape"]);
});

test("primevideo-tv: Back with a seek being added up cancels the seek", async () => {
  const { p, press, reached, video, notes } = await primePlayer();
  press("ArrowRight");
  press("Escape");
  await p.clock.advance(2000);
  assert.equal(video.currentTime, 100);
  same(reached, []);
  assert.ok(!notes().some((n) => /1:50/.test(n)));
});

test("primevideo-tv: Menu opens the bar's Settings and focuses its first item; the bar stays up while it is open, and Back closes it first", async () => {
  const { p, press, reached, root, dom, video, barShown, label } = await primePlayer();
  // The site's Settings: a menu that closes on Escape.
  p.document.addEventListener("click", (e) => {
    if (e.target.getAttribute?.("aria-label") !== "Settings" || root.querySelector("#menu")) return;
    dom.parseInto(root.querySelector("#bar"),
      '<div id="menu" data-box="966,69,288,252"><button aria-label="Subtitles" data-box="975,126,271,34"></button>' +
      '<button aria-label="Audio" data-box="975,167,271,34"></button></div>');
  }, true);
  p.document.addEventListener("keydown", (e) => {
    if (e.key !== "Escape" || !root.querySelector("#menu")) return;
    root.querySelector('[aria-label="Settings"]').focus();
    root.querySelector("#menu").remove();
  });
  const menu = press("Info");
  assert.equal(menu.defaultPrevented, true);
  await p.clock.advance(400);
  assert.ok(root.querySelector("#menu"), "Settings was pressed");
  assert.equal(label(), "Subtitles");
  press("ArrowDown");
  assert.equal(label(), "Audio");
  press("ArrowDown");
  press("ArrowDown");
  assert.equal(label(), "Audio", "Down at the menu's end stays in it (not the bar's controls below)");
  await p.clock.advance(12000);
  assert.ok(barShown(), "the bar stays while the menu is open");
  assert.equal(label(), "Audio");
  press("Escape");
  same(reached, ["Escape"], "Back is the site's: it closes the menu");
  assert.ok(!root.querySelector("#menu"));
  assert.ok(barShown());
  press("Escape");
  same(reached, ["Escape"], "then the bar goes first");
  await p.clock.advance(2600);
  press("Escape");
  same(reached, ["Escape", "Escape"], "and then the player");
  assert.equal(video.paused, false);
});

test("primevideo-tv: OK on X-Ray opens its panel with the focus on its first control; Back closes it before the bar", async () => {
  const { p, press, reached, root, dom, barShown, named } = await primePlayer();
  p.document.addEventListener("click", (e) => {
    if (e.target.textContent !== "In scene" || root.querySelector("#xray")) return;
    dom.parseInto(root, '<div id="xray" data-box="900,0,380,720"><button aria-label="Close X-Ray" data-box="1200,10,60,60"></button></div>');
  }, true);
  p.document.addEventListener("keydown", (e) => {
    if (e.key !== "Escape" || !root.querySelector("#xray")) return;
    p.document.activeElement.blur();
    root.querySelector("#xray").remove();
  });
  press("ArrowUp");
  await p.clock.advance(150);
  assert.equal(named(), "In scene");
  press("Enter");
  await p.clock.advance(400);
  assert.equal(named(), "Close X-Ray");
  await p.clock.advance(8000);
  assert.ok(barShown(), "the bar stays while the panel is open");
  press("Escape");
  same(reached, ["Escape"], "the site's Back closes the panel");
  press("Escape");
  same(reached, ["Escape"], "then the bar goes");
  assert.equal(root.querySelector("#bar").style.getPropertyValue("visibility"), "hidden");
});

test("primevideo-tv: in X-Ray's panel Up and Down go through its list in order, scroll it, and Down at its end stays", async () => {
  const { p, press, reached, root, dom, video, named } = await primePlayer();
  // As on the onn (Reacher): the panel on the right, its tabs, and a cast list taller than its view.
  const rows = Array.from({ length: 10 }, (_, i) =>
    `<button class="row" aria-label="Row ${i + 1}" data-box="838,${128 + i * 104},416,92"></button>`).join("");
  p.document.addEventListener("click", (e) => {
    if (e.target.textContent !== "In scene" || root.querySelector("#xray")) return;
    dom.parseInto(root, '<div id="xray" data-box="812,0,468,720">' +
      '<button aria-label="Close X-Ray" data-box="1212,9,44,43"></button>' +
      '<button role="tab" aria-label="In Scene" data-box="812,63,117,46">In Scene</button>' +
      '<button role="tab" aria-label="Cast" data-box="929,63,117,46">Cast</button>' +
      `<div id="list" data-box="812,120,468,600" data-scroll="1100">${rows}</div></div>`);
  }, true);
  press("ArrowUp");
  await p.clock.advance(150);
  press("Enter");
  await p.clock.advance(400);
  assert.equal(named(), "Close X-Ray");
  for (let i = 0; i < 3 && !/^Row/.test(named()); i++) press("ArrowDown");
  assert.equal(named(), "Row 1", "from the top into the list, at its first row");
  for (let i = 2; i <= 10; i++) {
    press("ArrowDown");
    assert.equal(named(), `Row ${i}`, "in order, also below the list's visible part");
  }
  assert.ok(root.querySelector("#list").scrollTop > 0, "the list scrolled to show it");
  for (let i = 0; i < 5; i++) press("ArrowDown");
  assert.equal(named(), "Row 10", "Down at the end stays there");
  assert.ok(root.querySelector("#xray"), "the panel stays open");
  press("ArrowUp");
  assert.equal(named(), "Row 9", "and Up goes back up the list");
  const hiddenOf = (el) => el.style.getPropertyValue("visibility") === "hidden";
  assert.ok(!hiddenOf(video) && !hiddenOf(root), "the picture is never hidden");
  same(reached, []);
});

test("primevideo-tv: Menu with no Settings button focuses the subtitles control; a held Menu key's repeats do nothing", async () => {
  const { p, press, root, named, label } = await primePlayer();
  press("ArrowDown");
  const bar = root.querySelector("#bar");
  bar.children.find((c) => c.getAttribute("aria-label") === "Settings").remove();
  press("ContextMenu");
  assert.equal(label(), "Turn on subtitles");
  press("ArrowDown");
  assert.equal(named(), "Seek");
  press("ContextMenu", { repeat: true });
  assert.equal(named(), "Seek", "a repeat is ignored");
});

test("primevideo-tv: held Left and Right scan on, 30 seconds a step after five repeats and 60 after twenty, the target shown", async () => {
  const { p, press, video, notes } = await primePlayer();
  const shown = () => notes().find((n) => /[⏪⏩]/.test(n));
  press("ArrowRight");
  for (let i = 0; i < 5; i++) press("ArrowRight", { repeat: true });
  assert.match(shown(), /2:40/, "ten seconds for each of the first six");
  press("ArrowRight", { repeat: true });
  assert.match(shown(), /3:10/, "then 30 seconds");
  for (let i = 0; i < 14; i++) press("ArrowRight", { repeat: true });
  assert.match(shown(), /10:10/);
  press("ArrowRight", { repeat: true });
  assert.match(shown(), /11:10/, "and 60 seconds from the 21st");
  await p.clock.advance(800);
  assert.equal(video.currentTime, 670);
  press("ArrowLeft");
  press("ArrowLeft", { repeat: true });
  await p.clock.advance(800);
  assert.equal(video.currentTime, 650, "a new press starts at 10 seconds again");
});

test("primevideo-tv: Play/pause, rewind and fast-forward keys toggle and skip 10 seconds, with the bar shown", async () => {
  const { p, press, video, barShown, reached } = await primePlayer();
  press("MediaPlayPause");
  assert.equal(video.paused, true);
  assert.ok(barShown());
  press("MediaPlayPause");
  assert.equal(video.paused, false);
  press("MediaFastForward");
  await p.clock.advance(800);
  assert.equal(video.currentTime, 110);
  press("MediaRewind");
  press("MediaRewind");
  await p.clock.advance(800);
  assert.equal(video.currentTime, 90);
  same(reached, []);
});

test("primevideo-tv: a Skip intro button shown without the bar is pressed by OK", async () => {
  const { p, press, video, dom, root } = await primePlayer();
  dom.parseInto(root, '<button id="skip" data-box="1000,500,200,60">Skip Intro</button>');
  const clicks = [];
  p.document.querySelector("#skip").addEventListener("click", () => clicks.push("skip"));
  press("Enter");
  same(clicks, ["skip"]);
  assert.equal(video.paused, false, "the video plays on");
});
// ---- primevideo-tv.js: dialogs and errors -------------------------------------------------------

// The player's error layer ("Video Unavailable", 2 Dec 2026): no role, its help link and an OK button.
const PRIME_ERROR =
  '<div id="err" data-box="0,0,1280,720"><div data-box="96,263,439,191">' +
  '<div tabindex="0" data-box="96,263,439,43"><h2 data-box="96,263,439,43">Video Unavailable</h2></div>' +
  '<a href="https://www.primevideo.com/help?nodeId=X" data-box="96,345,300,20">www.primevideo.com/help?nodeId=X</a>' +
  '<button data-box="96,421,40,26">OK</button></div></div>';

test("primevideo-tv: the error layer gets the focus on its OK button; OK presses it, never the video", async () => {
  const { p, press, reached, video, dom, root, label } = await primePlayer();
  dom.parseInto(root, PRIME_ERROR);
  const clicks = [];
  p.document.querySelector("button").addEventListener("click", () => clicks.push("OK"));
  await p.clock.advance(600);
  assert.equal(p.document.activeElement.textContent, "OK", "the button that dismisses it has the focus, not its help link");
  assert.ok(p.document.activeElement.hasAttribute("data-cb2-focus"), "and a ring");
  const ok = press("Enter");
  same(clicks, ["OK"]);
  assert.equal(ok.defaultPrevented, true);
  assert.equal(video.paused, false, "the video isn't toggled");
  same(reached, []);
  assert.ok(label);
});

test("primevideo-tv: Back dismisses the error layer (it presses its OK), and the site doesn't see it", async () => {
  const { p, press, reached, dom, root } = await primePlayer();
  dom.parseInto(root, PRIME_ERROR);
  const clicks = [];
  p.document.querySelector("button").addEventListener("click", () => clicks.push("OK"));
  const back = press("Escape");
  same(clicks, ["OK"]);
  assert.equal(back.defaultPrevented, true);
  same(reached, []);
});

test("primevideo-tv: no key goes to the video behind an error: arrows move between its buttons, the volume is left alone", async () => {
  const { p, press, reached, video, dom, root, site } = await primePlayer();
  dom.parseInto(root, PRIME_ERROR);
  await p.clock.advance(600);
  press("ArrowUp");
  assert.match(p.document.activeElement.textContent, /help/, "Up: its link");
  press("ArrowDown");
  assert.equal(p.document.activeElement.textContent, "OK");
  press("ArrowRight");
  press("ArrowLeft");
  press(" ");
  assert.equal(p.document.activeElement.textContent, "OK");
  press("MediaPlayPause", { keyCode: 179 });
  same(reached, []);
  assert.equal(site.volumeKeys, 0);
  assert.equal(video.paused, false);
  assert.equal(video.currentTime, 100);
});

test("primevideo-tv: with the error gone the player's keys are back", async () => {
  const { p, press, video, dom, root } = await primePlayer();
  dom.parseInto(root, PRIME_ERROR);
  await p.clock.advance(600);
  root.querySelector("#err").remove();
  p.document.activeElement = null;
  press("Enter");
  assert.equal(video.paused, true);
});

test("primevideo-tv: a dialog (sign-in prompt, a confirmation) takes OK and Back too", async () => {
  const t = await primeTvPage(
    '<div id="a-page" data-box="0,0,1280,720"><a href="/x" data-box="10,10,100,40">Link behind</a>' +
    '<div role="dialog" aria-modal="true" data-box="300,200,600,300"><p>Sign in to continue</p>' +
    '<button id="signin" data-box="320,400,120,40">Sign in</button><button id="cancel" data-box="460,400,120,40">Cancel</button></div></div>');
  const { p, press, reached } = t;
  const clicks = [];
  for (const b of p.document.querySelectorAll("button")) b.addEventListener("click", () => clicks.push(b.id));
  await p.clock.advance(1600);
  assert.equal(p.document.activeElement.id, "signin", "the first button has the focus");
  press("ArrowRight");
  assert.equal(p.document.activeElement.id, "cancel");
  press("ArrowLeft");
  press("ArrowLeft");
  assert.equal(p.document.activeElement.id, "signin", "the focus stays in the dialog, not the link behind");
  press("Enter");
  press("Escape");
  same(clicks, ["signin", "cancel"]);
  same(reached, []);
});

test("primevideo-tv: a pop-up that doesn't have the screen (a banner) is not a dialog", async () => {
  const t = await primeTvPage(
    '<div id="a-page" data-box="0,0,1280,720"><a href="/x" data-box="10,10,100,40">Link</a>' +
    '<div role="dialog" data-box="0,680,1280,40"><button data-box="1100,685,100,30">Accept</button></div></div>');
  await t.p.clock.advance(1600);
  assert.notEqual(t.p.document.activeElement?.textContent, "Accept");
});

test("primevideo-tv: Back closes a notice over the player (bandwidth, standard definition); OK still toggles the video", async () => {
  const { p, press, reached, video, dom, root } = await primePlayer();
  dom.parseInto(root, '<div role="alert" data-box="640,370,614,350"><span data-box="660,380,500,60">Your device\'s available bandwidth is too low</span>' +
    '<button aria-label="Close" data-box="1200,380,30,30"></button><button data-box="680,600,200,40">Don\'t show again</button></div>');
  const clicks = [];
  p.document.querySelector("[aria-label=Close]").addEventListener("click", () => clicks.push("close"));
  press("Escape");
  same(clicks, ["close"]);
  press("Enter");
  assert.equal(video.paused, true, "OK is the video's");
  same(reached, []);
});
// ---- primevideo-tv.js: Back ---------------------------------------------------------------------

const backs = (p) => p.posted.cb2Mod.filter((m) => JSON.parse(m).back).length;

/** The home page with the header's search button and box (open, with its text field) and a card. */
const PRIME_SEARCH =
  '<div id="pv-navigation-bar" data-box="0,0,1280,90"><button data-testid="pv-nav-search-dropdown-trigger" aria-label="Search Prime Video" data-box="1080,12,39,37"></button>' +
  '<div data-testid="pv-nav-search-dropdown-content" data-box="275,49,747,124"><input type="search" data-box="300,60,600,50"></div></div>' +
  '<a href="/detail/1" data-box="66,300,400,200">A card</a>';

function primeSearchPage(t) {
  const trigger = t.p.document.querySelector("[data-testid=pv-nav-search-dropdown-trigger]");
  const box = t.p.document.querySelector("[data-testid=pv-nav-search-dropdown-content]");
  // The site: its button toggles the box.
  trigger.addEventListener("click", () => (box.hasAttribute("aria-hidden") ? box.removeAttribute("aria-hidden") : box.setAttribute("aria-hidden", "true")));
  return { trigger, box, field: t.p.document.querySelector("input") };
}

// A card of the home page's row, open under a mouse (its Play shows only then), and the player the
// site draws over the title's page; the site closes it on Escape only with the focus in it.
const PRIME_CARD =
  '<ul><li><article data-testid="card"><a id="card" href="/detail/S?ref_=hm_1" data-box="44,400,280,157">Reacher</a>' +
  '<a id="cardplay" data-testid="play" href="/detail/E?autoplay=1&amp;t=110" data-box="60,560,229,40">Resume S2 E1</a></article></li></ul>';

/** The page at [from] with [html]: OK on [playId], the site's router opening the title's page E (the history: from, E), its player playing. */
async function primePlayFrom(from, html, playId) {
  const t = await primeTvPage(html, from);
  const { p, dom } = t;
  const play = p.document.querySelector(`#${playId}`);
  play.focus();
  t.press("Enter");
  play.click();
  const before = p.window.location.href;
  p.window.location.href = "https://www.primevideo.com/detail/E?ref_=atv_plr_landingpage_play";
  p.window.navigation = { currentEntry: { index: 1 }, entries: () => [{ url: before }, { url: p.window.location.href }] };
  for (const el of [...p.document.body.children]) el.remove();
  dom.parseInto(p.document.body, '<div id="dv-web-player" data-box="0,0,1280,720"><div id="holder" tabindex="-1" data-box="0,0,1280,720"><video data-box="0,0,1280,720"></video></div></div>');
  await p.document.querySelector("video").play();
  p.document.activeElement = null;
  // The site: Escape with the focus in the player closes it.
  const closes = [];
  p.document.addEventListener("keydown", (e) => {
    if (e.key === "Escape" && p.document.activeElement?.closest?.("#dv-web-player")) {
      closes.push(e.key);
      p.document.querySelector("#dv-web-player").remove();
    }
  });
  await p.clock.advance(600);
  return { ...t, closes, before };
}

test("primevideo-tv: Back from a title played from a home page card closes the player, goes back home, and puts the focus on the card", async () => {
  const t = await primePlayFrom("https://www.primevideo.com/", PRIME_CARD, "cardplay");
  const { p, dom } = t;
  t.press("Escape");
  same(t.closes, ["Escape"], "one Back closes the player, the focus being nowhere");
  await p.clock.advance(300);
  assert.equal(backs(p), 1, "and goes back a page");
  // The router draws the home page again (the card closed), the focus nowhere.
  p.window.location.href = t.before;
  dom.parseInto(p.document.body, PRIME_CARD.replace(/<a id="cardplay".*?<\/a>/, ""));
  p.document.activeElement = null;
  await p.clock.advance(600);
  assert.equal(p.document.activeElement?.id, "card");
});

test("primevideo-tv: Back from a title played on its own page (or one gone to from elsewhere) stays on that page", async () => {
  // Played on its own title page: the address is the title's, before and after.
  const own = await primePlayFrom("https://www.primevideo.com/detail/E", '<a id="resume" data-testid="dp-atf-play-button" href="/detail/E?autoplay=1" data-box="44,490,372,62">Resume</a>', "resume");
  own.press("Escape");
  await own.p.clock.advance(3500);
  same(own.closes, ["Escape"]);
  assert.equal(backs(own.p), 0);
  // A series page's Play of an episode, where the history's entry before is not the series page.
  const series = await primePlayFrom("https://www.primevideo.com/detail/S", '<a id="play" data-testid="dp-atf-play-button" href="/detail/E?autoplay=1" data-box="44,490,372,62">Play</a>', "play");
  series.p.window.navigation = { currentEntry: { index: 0 }, entries: () => [{ url: series.p.window.location.href }] };
  series.press("Escape");
  await series.p.clock.advance(3500);
  assert.equal(backs(series.p), 0);
});

test("primevideo-tv: Back in the player that only closes a panel doesn't go back a page", async () => {
  const t = await primePlayFrom("https://www.primevideo.com/", PRIME_CARD, "cardplay");
  const { p } = t;
  // The site's Escape closes something of its own and leaves the player open.
  p.document.querySelector("#holder").focus();
  p.document.addEventListener("keydown", (e) => e.key === "Escape" && e.stopImmediatePropagation(), true);
  t.press("Escape");
  await p.clock.advance(4000);
  assert.ok(p.document.querySelector("video"), "still open");
  assert.equal(backs(p), 0);
});

test("primevideo-tv: Back in the search box with text closes it and puts the focus on its button, in one press", async () => {
  const t = await primeTvPage(PRIME_SEARCH);
  const { trigger, box, field } = primeSearchPage(t);
  field.value = "dx";
  field.focus();
  t.press("Escape");
  await t.p.clock.advance(400);
  assert.ok(box.hasAttribute("aria-hidden"), "closed");
  assert.equal(t.p.document.activeElement, trigger, "the focus is on the search button, not on a card behind it");
  assert.equal(backs(t.p), 0, "and Back hasn't left the page");
  // The next Back is the page's: up a level, or out.
  t.press("Escape");
  assert.equal(backs(t.p), 1);
});

test("primevideo-tv: Back with the search box open and nothing typed closes it too", async () => {
  const t = await primeTvPage(PRIME_SEARCH);
  const { trigger, box, field } = primeSearchPage(t);
  field.focus();
  t.press("Escape");
  await t.p.clock.advance(400);
  assert.ok(box.hasAttribute("aria-hidden"));
  assert.equal(t.p.document.activeElement, trigger);
  assert.equal(backs(t.p), 0);
});

test("primevideo-tv: a search box the site closed itself on Back is not toggled open again", async () => {
  const t = await primeTvPage(PRIME_SEARCH);
  const { trigger, box, field } = primeSearchPage(t);
  field.focus();
  // The site closes it on Escape, and takes the key.
  t.p.document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") {
      box.setAttribute("aria-hidden", "true");
      field.blur();
      e.preventDefault();
    }
  });
  t.press("Escape");
  await t.p.clock.advance(400);
  assert.ok(box.hasAttribute("aria-hidden"), "still closed");
  assert.equal(t.p.document.activeElement, trigger);
});

test("primevideo-tv: Back that the page only blurs the focus on doesn't move the focus", async () => {
  const t = await primeTvPage('<a id="one" href="/detail/1" data-box="66,300,400,200">One</a><a id="two" href="/detail/2" data-box="500,300,400,200">Two</a>');
  const { p } = t;
  p.document.querySelector("#two").focus();
  // The site takes Escape (closing a menu, say) and drops the focus.
  p.document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") {
      p.document.activeElement.blur();
      e.preventDefault();
    }
  });
  t.press("Escape");
  await p.clock.advance(1000);
  assert.equal(p.document.activeElement?.id, "two");
  assert.equal(backs(p), 0);
});

test("primevideo-tv: Back on the page posts back once, and a frame leaves it to the page", async () => {
  const t = await primeTvPage('<a id="one" href="/detail/1" data-box="66,300,400,200">One</a>');
  t.p.document.querySelector("#one").focus();
  t.press("Escape");
  assert.equal(backs(t.p), 1);
  // A frame of the page that has the focus: the page's script gets the message, the app only hears the page.
  const p = await newPage({ url: "https://www.primevideo.com/gp/video/salp/i", html: '<a href="/x" data-box="0,0,100,40">Shop</a>', top: false });
  const sent = [];
  p.window.top.postMessage = (m, origin) => sent.push([m, origin]);
  p.window.innerWidth = 1280;
  p.window.innerHeight = 720;
  p.run(script("primevideo-tv.js"));
  p.document.querySelector("a").focus();
  p.window.dispatchEvent(new p.window.KeyboardEvent("keydown", { key: "Escape" }));
  same(sent, [["cb2:back", "https://www.primevideo.com"]]);
  same(p.posted.cb2Mod, []);
});

test("primevideo-tv: a frame in the page that doesn't have the focus doesn't take it", async () => {
  const p = await newPage({ url: "https://www.primevideo.com/gp/video/salp/i", html: '<a href="/x" data-box="0,0,100,40">Shop</a>', top: false });
  p.window.innerWidth = 1280;
  p.window.innerHeight = 720;
  p.window.Date.now = () => p.clock.now;
  p.run(script("primevideo-tv.js"));
  p.document._focused = false;
  await p.clock.advance(5000);
  assert.equal(p.document.activeElement, null);
  p.document._focused = true;
  await p.clock.advance(2500);
  assert.equal(p.document.activeElement?.tagName, "A", "with the focus it picks its first item as any page");
});
// ---- primevideo-tv.js: moving the focus ---------------------------------------------------------

// The home page: the header, the banner (with its arrows and sound button, which the page turns by itself), two rails.
const PRIME_HOME =
  '<div id="pv-navigation-bar" data-box="0,0,1280,60"><a id="home" href="/" data-box="20,10,60,40">Home</a><a id="movies" href="/m" data-box="100,10,60,40">Movies</a></div>' +
  '<div data-testid="top-hero" data-box="0,80,1280,300">' +
  '<button id="larrow" data-testid="left-arrow" aria-label="Move back to title number 1" data-box="0,200,40,60"></button>' +
  '<a id="play" data-testid="play" href="/detail/H" data-box="60,280,150,50">Watch now</a>' +
  '<button id="watchlist" aria-label="Add to Watchlist" data-box="220,280,50,50"></button>' +
  '<button id="mute" aria-label="Unmute" data-box="1200,100,40,40"></button>' +
  '<button id="rarrow" data-testid="right-arrow" aria-label="Move forward to title number 2" data-box="1240,200,40,60"></button>' +
  "</div>" +
  '<a id="c1" href="/detail/1" data-box="60,400,200,120">One</a><a id="c2" href="/detail/2" data-box="300,400,200,120">Two</a><a id="c3" href="/detail/3" data-box="540,400,200,120">Three</a>' +
  '<a id="d1" href="/detail/4" data-box="60,560,200,120">Four</a><a id="d2" href="/detail/5" data-box="300,560,200,120">Five</a>';

async function primeHomeFocus(start) {
  const t = await primeTvPage(PRIME_HOME);
  t.p.document.querySelector(`#${start}`).focus();
  const at = () => t.p.document.activeElement?.id;
  const go = (...keys) => keys.forEach((k) => t.press(k));
  return { ...t, at, go };
}

test("primevideo-tv: Right and Left stay in the row, and stop at its ends", async () => {
  const { go, at } = await primeHomeFocus("c1");
  go("ArrowLeft");
  assert.equal(at(), "c1", "no further left");
  go("ArrowRight", "ArrowRight");
  assert.equal(at(), "c3");
  go("ArrowRight", "ArrowRight", "ArrowRight");
  assert.equal(at(), "c3", "the row's end: not the row below, nor the banner's arrow");
});

test("primevideo-tv: Up and Down go to what is above and below", async () => {
  const { go, at } = await primeHomeFocus("c1");
  go("ArrowDown");
  assert.equal(at(), "d1");
  go("ArrowUp", "ArrowUp");
  assert.equal(at(), "play", "the banner's Watch now");
  go("ArrowUp");
  assert.equal(at(), "movies", "the header, above the banner");
  go("ArrowDown");
  assert.equal(at(), "play");
});

test("primevideo-tv: from the end of a short row Down takes the nearest below", async () => {
  const { go, at } = await primeHomeFocus("c3");
  go("ArrowDown");
  assert.equal(at(), "d2");
});

test("primevideo-tv: the banner's arrows and sound button are not in the way", async () => {
  const { go, at } = await primeHomeFocus("play");
  go("ArrowLeft");
  assert.equal(at(), "play", "not the banner's back arrow");
  go("ArrowRight");
  assert.equal(at(), "watchlist");
  go("ArrowRight", "ArrowRight");
  assert.equal(at(), "watchlist", "not the forward arrow or the sound button");
  go("ArrowDown");
  assert.equal(at(), "c1", "the first rail, not the banner's other controls");
});

test("primevideo-tv: Up from any of the banner's buttons goes to the header; Up from a card goes to the banner's Play", async () => {
  const { go, at } = await primeHomeFocus("watchlist");
  go("ArrowUp");
  assert.equal(at(), "movies", "the header, not the banner's arrow or picture");
  const t = await primeHomeFocus("c2");
  t.go("ArrowUp");
  assert.equal(t.at(), "play", "Play, though the Watchlist button is nearer the card's middle");
});

test("primevideo-tv: Right past a row's last card on screen goes to the next card, not the row's arrow", async () => {
  const t = await primeTvPage(
    '<a id="c1" href="/detail/1" data-box="44,400,280,157">One</a><a id="c2" href="/detail/2" data-box="348,400,280,157">Two</a>' +
    '<button id="arrow" data-testid="right-arrow" aria-label="next 3 titles" data-box="1236,400,44,157"></button>' +
    '<a id="c3" href="/detail/3" data-box="1260,400,280,157">Three</a>',
  );
  t.p.document.querySelector("#c2").focus();
  t.press("ArrowRight");
  assert.equal(t.p.document.activeElement.id, "c3");
});

// A row as the site draws it (9 Dec 2026): a list that scrolls sideways, each card's link as big as
// the card, which hides what is outside it (so did the row, as tall as its cards).
const PRIME_ROW =
  '<div data-testid="top-hero" data-box="0,80,1280,300"><a id="play" data-testid="play" href="/detail/H" data-box="60,280,150,50">Watch now</a></div>' +
  '<ul id="row" data-scroll-x="3000" data-box="0,400,1280,157">' +
  '<li><article data-clip data-box="10,400,280,157"><a id="c1" href="/detail/1" data-box="10,400,280,157">One</a></article></li>' +
  '<li><article data-clip data-box="348,400,280,157"><a id="c2" href="/detail/2" data-box="348,400,280,157">Two</a></article></li>' +
  '<li><article data-clip data-box="1000,400,280,157"><a id="c3" href="/detail/3" data-box="1000,400,280,157">Three</a></article></li>' +
  "</ul>";

test("primevideo-tv: a card at either end of a row is scrolled in by a margin, and its ring is drawn inside it", async () => {
  const t = await primeTvPage(PRIME_ROW);
  const { p } = t;
  const row = p.document.querySelector("#row");
  p.document.querySelector("#c2").focus();
  t.press("ArrowLeft");
  assert.equal(p.document.activeElement.id, "c1");
  same(row.scrolledBy, [-14], "10 px from the left edge: scrolled to 24 px");
  assert.ok(p.document.querySelector("#c1").hasAttribute("data-cb2-inset"), "the card clips the ring: drawn inside");
  t.press("ArrowRight");
  same(row.scrolledBy, [-14], "a card well inside the row doesn't scroll it");
  t.press("ArrowRight");
  assert.equal(p.document.activeElement.id, "c3");
  same(row.scrolledBy, [-14, 24], "flush with the right edge: scrolled to 24 px from it");
  assert.ok(!p.document.querySelector("#c1").hasAttribute("data-cb2-inset"), "the old card loses it");
  t.press("ArrowUp");
  assert.equal(p.document.activeElement.id, "play");
  assert.ok(p.document.querySelector("#play").hasAttribute("data-cb2-focus"));
  assert.ok(!p.document.querySelector("#play").hasAttribute("data-cb2-inset"), "the banner's Play has room: the ring outside");
});

// The home page as it loads on the onn (9 Dec 2026): the banner's buttons are not shown for some
// seconds, then its Play is there but loading (aria-disabled, a spinner; it takes no clicks, so its
// buttons' box is what is found at its middle), and some 20 s after the page loaded it is ready.
const PRIME_LOADING =
  '<div id="pv-navigation-bar" data-box="0,0,1280,60"><a id="home" href="/" data-box="20,10,60,40">Home</a></div>' +
  '<div data-testid="top-hero" data-box="0,80,1280,300"><div id="box" data-testid="action-box" hidden data-box="44,280,400,62">' +
  '<a id="play" data-testid="play" aria-disabled="true" role="button" data-box="44,280,150,62">Watch</a>' +
  '<button id="watchlist" aria-label="Add to Watchlist" data-box="220,280,61,61"></button>' +
  '<div id="cover" data-box="44,280,150,62"></div></div></div>' +
  '<a id="c1" href="/detail/1" data-box="44,400,280,157">Reacher</a><a id="c2" href="/detail/2" data-box="348,400,280,157">Two</a>';

async function primeLoadingHome() {
  const t = await primeTvPage(PRIME_LOADING);
  const { p } = t;
  const $ = (s) => p.document.querySelector(s);
  return {
    ...t,
    at: () => p.document.activeElement?.id,
    shown: () => $("#box").removeAttribute("hidden"),
    ready: () => {
      $("#cover").remove();
      $("#play").setAttribute("aria-disabled", "false");
    },
  };
}

test("primevideo-tv: the home page ends up on the banner's Play though it loads after the rows", async () => {
  const t = await primeLoadingHome();
  await t.p.clock.advance(4000);
  assert.equal(t.at(), "c1", "the banner has nothing yet: the first card, so the focus shows");
  t.shown();
  await t.p.clock.advance(600);
  assert.equal(t.at(), "play", "its Play, still loading");
  t.ready();
  await t.p.clock.advance(600);
  assert.equal(t.at(), "play", "and ready");
  t.press("ArrowRight");
  await t.p.clock.advance(3000);
  assert.equal(t.at(), "watchlist", "the user's moves are theirs");
});

test("primevideo-tv: the home page's first focus stays where the user moved it before the banner's Play was there", async () => {
  const t = await primeLoadingHome();
  await t.p.clock.advance(4000);
  assert.equal(t.at(), "c1");
  t.press("ArrowRight");
  assert.equal(t.at(), "c2");
  t.shown();
  t.ready();
  await t.p.clock.advance(3000);
  assert.equal(t.at(), "c2");
});

// ---- primevideo-tv.js: search -------------------------------------------------------------------

// The search results page (8 Dec 2026): the header's search button, the Filter menu at the top right, the results.
const PRIME_RESULTS =
  '<div id="pv-navigation-bar" data-box="0,0,1280,60"><a id="home" href="/" data-box="150,10,70,40">Home</a>' +
  '<button id="search" data-testid="pv-nav-search-dropdown-trigger" aria-label="Search Prime Video" data-box="1080,12,39,37"></button></div>' +
  '<button id="filter" data-box="1110,88,126,55">Filter</button>' +
  '<a id="r1" href="/detail/1" data-box="44,172,280,157">Reacher</a><a id="r2" href="/detail/2" data-box="348,172,280,157">Neagley</a>' +
  '<a id="r3" href="/detail/3" data-box="44,353,280,157">Jack Ryan</a>';

test("primevideo-tv: the search results page starts on the search button; Down goes to the first result, Up from the top row back to it", async () => {
  const t = await primeTvPage(PRIME_RESULTS, "https://www.primevideo.com/search?phrase=reacher");
  const at = () => t.p.document.activeElement?.id;
  await t.p.clock.advance(2000);
  assert.equal(at(), "search");
  t.press("ArrowDown");
  assert.equal(at(), "r1", "the first result, not Filter");
  t.press("ArrowRight");
  t.press("ArrowUp");
  assert.equal(at(), "search", "from the top row: not Filter");
  t.press("ArrowDown");
  t.press("ArrowDown");
  t.press("ArrowUp");
  assert.equal(at(), "r1", "from a lower row: the result above");
});

test("primevideo-tv: Down from the search box's field goes to its first result, not the one under the field's middle", async () => {
  const t = await primeTvPage(
    '<div id="pv-navigation-bar" data-box="0,0,1280,60"><div data-testid="pv-nav-search-dropdown-content" data-box="198,72,885,430">' +
    '<input id="field" type="search" data-box="275,109,670,50"><button aria-label="Clear" data-box="961,114,77,41">Clear</button>' +
    '<a id="s1" href="/detail/1" data-box="235,175,189,166">Reacher</a><a id="s2" href="/detail/2" data-box="442,175,189,166">Jack Reacher</a>' +
    '<a id="s3" href="/detail/3" data-box="649,175,189,166">Jack Ryan</a></div></div>',
  );
  t.p.document.querySelector("#field").focus();
  t.press("ArrowDown");
  assert.equal(t.p.document.activeElement.id, "s1");
});

test("primevideo-tv: the header's Left and Right stay in it", async () => {
  const { go, at } = await primeHomeFocus("movies");
  go("ArrowRight");
  assert.equal(at(), "movies");
  go("ArrowLeft", "ArrowLeft");
  assert.equal(at(), "home");
});

// ---- primevideo-tv.js: a title page's Play -------------------------------------------------------

const PRIME_TITLE = '<a id="resume" data-testid="dp-atf-play-button" aria-disabled="false" href="/gp/video/detail/x/ref=play" data-box="44,490,372,62"><span>Resume S1 E8</span></a><button id="trailer" data-box="44,300,100,60">Trailer</button>';

test("primevideo-tv: a title page puts the focus on Play even if the page before still had one, and again on the way back", async () => {
  const t = await primeTvPage('<a id="card" href="/detail/X" data-box="60,400,200,120">Card</a>');
  const { p } = t;
  p.document.querySelector("#card").focus();
  await p.clock.advance(600);
  // The site's router: the title page is drawn, the address changes, the old focus is still there for a moment.
  p.window.location.pathname = "/detail/X";
  const dom = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  dom.parseInto(p.document.body, PRIME_TITLE);
  await p.clock.advance(600);
  assert.equal(p.document.activeElement.id, "resume", "Play has the focus");
  // Back to the home page, and in again.
  p.window.location.pathname = "/";
  p.document.querySelector("#resume").remove();
  p.document.querySelector("#trailer").remove();
  p.document.activeElement = null;
  await p.clock.advance(2500);
  p.window.location.pathname = "/detail/X";
  dom.parseInto(p.document.body, PRIME_TITLE);
  p.document.activeElement = p.document.querySelector("#card");
  await p.clock.advance(600);
  assert.equal(p.document.activeElement.id, "resume", "the second visit too");
});

test("primevideo-tv: the user's own focus on a title page is left where it is", async () => {
  const t = await primeTvPage("");
  const { p } = t;
  p.window.location.pathname = "/detail/X";
  const dom = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  dom.parseInto(p.document.body, PRIME_TITLE.replace("data-testid", "data-x"));
  await p.clock.advance(600);
  const trailer = p.document.querySelector("#trailer");
  trailer.focus();
  trailer.dispatchEvent(new dom.Event("focusin", { bubbles: true }));
  p.document.querySelector("#resume").setAttribute("data-testid", "dp-atf-play-button");
  await p.clock.advance(3000);
  assert.equal(p.document.activeElement.id, "trailer");
});

test("primevideo-tv: OK on a title page with the focus nowhere presses Play", async () => {
  const t = await primeTvPage(PRIME_TITLE);
  const { p } = t;
  p.window.location.pathname = "/detail/X";
  const clicks = [];
  p.document.querySelector("#resume").addEventListener("click", () => clicks.push("play"));
  const ok = t.press("Enter");
  same(clicks, ["play"]);
  assert.equal(ok.defaultPrevented, true);
  assert.equal(p.document.activeElement.id, "resume");
});
// ---- primevideo-tv.js: previews -----------------------------------------------------------------

test("primevideo-tv: muted previews on the page don't play; the player's video and unmuted ones do", async () => {
  const t = await primeTvPage('<div id="hero"><video id="preview"></video></div><div id="dv-web-player" data-box="0,0,1280,720"><video id="main"></video></div><video id="loud"></video>');
  const { p } = t;
  const preview = p.document.querySelector("#preview");
  preview.muted = true;
  await preview.play();
  assert.equal(preview.paused, true, "a muted preview outside the player is not started");
  // The player's own video, even if it starts muted, and a video that isn't muted.
  const main = p.document.querySelector("#main");
  main.muted = true;
  await main.play();
  assert.equal(main.paused, false);
  const loud = p.document.querySelector("#loud");
  await loud.play();
  assert.equal(loud.paused, false);
  // One that plays already when the script gets to it is stopped by the next tick.
  p.document.querySelector("#preview").muted = false;
  await preview.play();
  preview.muted = true;
  await p.clock.advance(600);
  assert.equal(preview.paused, true);
  assert.equal(main.paused, false, "and the player's keeps playing");
});

test("primevideo-tv: a video made apart from the page plays (the player may start it before it is added)", async () => {
  const t = await primeTvPage("");
  const video = t.p.document.createElement("video");
  video.muted = true;
  await video.play();
  assert.equal(video.paused, false);
});
// ---- app-prompts.js ----------------------------------------------------------------------------

/** X's signed-out start page, as m.x.com drew it (Dec 2026), trimmed. */
const X_SIGNED_OUT = '<div id="react-root"><div class="mt-8 flex w-full flex-col items-center px-8">' +
  '<h1>See what’s happening</h1>' +
  '<a href="https://play.google.com/store/apps/details?id=com.twitter.android&amp;referrer=utm_source%3Drweb" data-slot="xds-button" class="x-button">Get the app</a>' +
  '<div class="flex flex-col justify-center gap-5 pt-2"><span>Already have an account?</span>' +
  '<a class="rounded-full border" href="/i/jf/onboarding/web?mode=login">Sign in</a></div></div>' +
  '<nav><span class="flex items-center"><a href="/tos">Terms</a><span>·</span></span>' +
  '<span class="flex items-center"><a target="_blank" href="https://help.x.com/using-x/download-the-x-app">Get App</a><span>·</span></span></nav></div>';

/** SoundCloud's mobile site (m.soundcloud.com, Dec 2026): its header, bottom bar and footer, trimmed. */
const SOUNDCLOUD_PAGE = '<div id="__next"><header><div class="Header_RightContainer__1VyFh">' +
  '<button class="Button_Tertiary__3-xll" type="button"><span>Sign in</span></button>' +
  '<button class="Button_Primary__ka8Iw" type="button"><span class="Typography_Heading4__2tI40">Listen in app</span></button></div></header>' +
  '<main><a href="/discover/sets/charts-top:all-music">Top 50</a></main>' +
  '<footer><div class="FooterStoreSection_StoreIcon__355f9"><a class="StoreLink_StoreLinkButton__3_Qd3" aria-label="Go to Google Play" ' +
  'href="https://play.google.com/store/apps/details?id=com.soundcloud.android"><img alt=""></a></div></footer>' +
  '<nav><ul><li class="NavBar_NavBarLinkItemWrapper__dlEcJ"><a class="NavBar_NavBarLink__EkA8q" href="/">Home</a></li>' +
  '<li class="NavBar_NavBarLinkItemWrapper__dlEcJ"><a class="NavBar_NavBarLink__EkA8q" href="/search">Search</a></li>' +
  '<li class="NavBar_NavBarLinkItemWrapper__dlEcJ"><a class="NavBar_NavBarLink__EkA8q" href="/download"><svg><title>Download</title></svg>Download</a></li></ul></nav></div>';

const isHidden = (el) => el.style.getPropertyValue("display") === "none";

test("app-prompts: X's signed-out Get the app goes; Sign in and the other links stay", async () => {
  const p = await newPage({ url: "https://x.com/", html: X_SIGNED_OUT });
  p.run(script("app-prompts.js"), { "x.appPrompts": {} });
  const links = [...p.document.querySelectorAll("a")];
  const byText = (text) => links.find((a) => a.textContent.trim() === text);
  assert.ok(isHidden(byText("Get the app")));
  assert.ok(isHidden(byText("Get App").parentElement), "the footer's Get App too, with its separator");
  assert.ok(!isHidden(byText("Terms").parentElement));
  assert.ok(!isHidden(byText("Sign in")));
  assert.ok(!isHidden(byText("Terms")));
  same(p.acted(), ["x.appPrompts"]);
});

test("app-prompts: SoundCloud's Listen in app, store badge and Download tab go; the rest stays", async () => {
  const p = await newPage({ url: "https://m.soundcloud.com/", html: SOUNDCLOUD_PAGE });
  p.run(script("app-prompts.js"), { "soundcloud.appPrompts": {} });
  const buttons = [...p.document.querySelectorAll("button")];
  assert.ok(isHidden(buttons.find((b) => b.textContent === "Listen in app")));
  assert.ok(!isHidden(buttons.find((b) => b.textContent === "Sign in")));
  assert.ok(isHidden(p.document.querySelector(".FooterStoreSection_StoreIcon__355f9")), "the store badge, with its holder");
  const tabs = [...p.document.querySelectorAll("li")];
  same(tabs.map(isHidden), [false, false, true], "the Download tab's list item goes, so the bar closes up");
  assert.ok(!isHidden(p.document.querySelector("main a")));
  same(p.acted(), ["soundcloud.appPrompts"]);
});

test("app-prompts: X's app pop-up over a profile is closed with its own Dismiss", async () => {
  const p = await newPage({
    url: "https://x.com/NASA",
    html: '<main><a href="/NASA/status/1">A post</a><div role="dialog" aria-modal="true" data-state="open"><div aria-hidden="true"></div>' +
      '<div><h2>Get the full app experience</h2><div class="relative mt-2 w-full">' +
      '<a href="https://m.x.com/NASA?launch_app_store=true&amp;ct=profile-modal" data-slot="xds-button">Open X</a></div></div>' +
      '<button data-slot="xds-button" aria-label="Dismiss" type="button">×</button></div></main>',
  });
  // X's buttons work only after a moment: the first press does nothing, the second closes it.
  let dismissed = 0;
  p.document.querySelector('[aria-label="Dismiss"]').addEventListener("click", () => {
    if (++dismissed === 2) p.document.querySelector("[role=dialog]").remove();
  });
  p.run(script("app-prompts.js"), { "x.appPrompts": {} });
  await p.clock.advance(5000);
  assert.equal(dismissed, 2, "pressed again until it closed, then left alone");
  assert.ok(!isHidden(p.document.querySelector('a[href="/NASA/status/1"]')));
  same(p.acted(), ["x.appPrompts"]);
});

test("app-prompts: a prompt drawn after the page loads goes too", async () => {
  const p = await newPage({ url: "https://m.soundcloud.com/", html: '<div id="__next"></div>' });
  p.run(script("app-prompts.js"), { "soundcloud.appPrompts": {} });
  const { parseInto } = await import(new URL(`./page-tests/fake-dom.mjs?page=${fresh}`, import.meta.url));
  parseInto(p.document.querySelector("#__next"), '<button type="button"><span>Open in app</span></button><button type="button">Play</button>');
  await p.clock.advance(200);
  const [open, play] = p.document.querySelectorAll("button");
  assert.ok(isHidden(open));
  assert.ok(!isHidden(play));
});

// ---- Run ---------------------------------------------------------------------------------------

const only = process.argv[2];
let failed = 0;
let ran = 0;
for (const { name, fn } of tests) {
  if (only && !name.includes(only)) continue;
  ran++;
  try {
    await fn();
    console.log(`ok    ${name}`);
  } catch (e) {
    failed++;
    console.log(`FAIL  ${name}\n      ${String(e?.stack || e).split("\n").slice(0, 6).join("\n      ")}`);
  }
}
console.log(`\n${ran - failed} of ${ran} page-script tests passed.`);
process.exit(failed ? 1 : 0);
