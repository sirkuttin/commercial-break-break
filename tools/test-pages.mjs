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

// YouTube's TV sidebar as the page draws it (1 Dec 2026, signed out): each entry's element carries
// its data, whose icon names it.
const YT_GUIDE =
  "<ytlr-app><ytlr-guide-response>" +
  ["SIGN_IN:Sign in", "SEARCH:Search", "WHAT_TO_WATCH:Home", "TAB_SHORTS:Shorts", "TAB_SUBSCRIPTIONS:Subscriptions"]
    .map((e) => `<ytlr-guide-entry-renderer role="tab" data-icon="${e.split(":")[0]}"><ytlr-button>${e.split(":")[1]}</ytlr-button></ytlr-guide-entry-renderer>`)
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
  key(13);
  assert.equal(p.document.activeElement, entry("Sign in"), "OK moves the focus up, which opens it");
  same(reached, [38]);
  assert.doesNotMatch(entry("Sign in").getAttribute("style") ?? "", /background-color/);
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

// ---- seek-keys.js ------------------------------------------------------------------------------

// Left, Right, Rewind and Fast forward seek 10 s in a player (the page's own stay while its controls show).
const TUBI_PLAYER = "https://ott-firetv-hyb.tubitv.com/ott/player/100012345";

async function tubiPlayer(url, { duration = 3000, controls = false } = {}) {
  const html = '<video src="blob:x"></video>' + (controls ? '<span id="left">00:10</span><span id="right">-49:50</span>' : "");
  const p = await newPage({ url, html });
  p.window.innerWidth = 200;
  p.window.innerHeight = 50;
  const video = p.document.querySelector("video");
  video.duration = duration;
  video.currentTime = 100;
  p.run(script("seek-keys.js"));
  let page = 0;
  p.window.addEventListener("keydown", () => page++);
  const key = (keyCode, repeat = false, type = "keydown") => {
    const e = new p.window.KeyboardEvent(type, { keyCode });
    e.repeat = repeat;
    p.window.dispatchEvent(e);
    return e;
  };
  const note = () => p.document.querySelector("div")?.textContent ?? null;
  return { p, video, key, note, pageKeys: () => page };
}

test("seek-keys: Right and Left seek 10 seconds, shown as a note, and the video jumps a moment later", async () => {
  const { p, video, key, note, pageKeys } = await tubiPlayer(TUBI_PLAYER);
  key(39);
  assert.equal(video.currentTime, 100, "not at once");
  assert.match(note(), /1:50 {2}\(\+0:10\)/);
  await p.clock.advance(600);
  assert.equal(video.currentTime, 110);
  key(37);
  key(37);
  await p.clock.advance(600);
  assert.equal(video.currentTime, 90, "quick presses add up");
  assert.equal(pageKeys(), 0, "Tubi's own scan never starts");
});

test("seek-keys: Rewind and Fast forward seek 10 seconds as Left and Right do, with Tubi's controls shown too", async () => {
  const { p, video, key } = await tubiPlayer(TUBI_PLAYER, { controls: true });
  key(228);
  await p.clock.advance(600);
  assert.equal(video.currentTime, 110);
  key(227);
  await p.clock.advance(600);
  assert.equal(video.currentTime, 100);
});

test("seek-keys: a held key steps on, 30 s once held a while, and its keyup is Tubi's no more than its keydown", async () => {
  const { p, video, key } = await tubiPlayer(TUBI_PLAYER);
  key(39);
  for (let i = 0; i < 8; i++) {
    await new Promise((r) => setTimeout(r, 210));
    key(39, true);
  }
  const up = key(39, false, "keyup");
  assert.ok(up.defaultPrevented);
  await p.clock.advance(600);
  assert.equal(video.currentTime, 100 + 10 + 5 * 10 + 3 * 30);
});

test("seek-keys: a seek stays inside the film", async () => {
  const { p, video, key } = await tubiPlayer(TUBI_PLAYER, { duration: 105 });
  key(39);
  await p.clock.advance(600);
  assert.equal(video.currentTime, 102);
  video.currentTime = 4;
  key(37);
  await p.clock.advance(600);
  assert.equal(video.currentTime, 0);
});

test("seek-keys: Tubi's own arrows move along its controls while they are shown", async () => {
  const { video, key, pageKeys } = await tubiPlayer(TUBI_PLAYER, { controls: true });
  key(39);
  key(37);
  assert.equal(pageKeys(), 2);
  assert.equal(video.currentTime, 100);
});

test("seek-keys: live TV, a video not ready, a muted or small one (a preview) and a splash keep the page's keys", async () => {
  const cases = {
    live: (v) => { v.duration = Infinity; },
    early: (v) => { v.readyState = 0; },
    muted: (v) => { v.muted = true; },
    splash: (v) => { v.currentTime = 0; },
  };
  for (const [name, change] of Object.entries(cases)) {
    const t = await tubiPlayer(TUBI_PLAYER);
    change(t.video);
    t.key(39);
    await t.p.clock.advance(600);
    assert.equal(t.pageKeys(), 1, name);
    assert.equal(t.video.currentTime, name === "splash" ? 0 : 100, name);
  }
  const small = await tubiPlayer(TUBI_PLAYER);
  small.p.window.innerWidth = 400;
  small.key(39);
  assert.equal(small.pageKeys(), 1, "a video not filling the screen");
});

test("seek-keys: YouTube's player seeks the same way", async () => {
  const { p, video, key } = await tubiPlayer("https://www.youtube.com/tv#/watch?v=aqz-KE-bpKQ");
  key(39);
  await p.clock.advance(600);
  assert.equal(video.currentTime, 110);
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
