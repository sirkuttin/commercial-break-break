// Prime Video on TVs: its desktop website (and Amazon's sign-in pages), which expect a mouse. The
// D-pad's arrows move the focus to the nearest link, button or field in that direction (a small
// spatial navigation), OK presses it, and Back (sent as Escape) closes the player or a dialog, or
// else goes back a page (never to the sign-in pages once signed in; see "goBack"). A focused field takes Left and Right for its text; Up and Down leave it.
// The header is reached only by Up from the top row, a title page starts on its Play button, and
// buttons that spend money ask for a second OK (see "Purchase safety"). The player's keys are
// Amazon's own TV app's: OK and play/pause toggle the video, Left and Right skip 10 seconds, Up
// brings up the site's control bar on its X-Ray button and Down hides it, and the arrows then move
// through the bar; the volume is the TV's alone (see "In the player").
// A dialog or an error on top (Video Unavailable) takes OK and Back (see "A dialog on top").

const FOCUSABLE = [
  "a[href]", "button", "input:not([type=hidden])", "select", "textarea", "summary",
  "[tabindex]:not([tabindex='-1'])", "[role=button]", "[role=link]", "[role=tab]", "[role=menuitem]",
  "[role=option]", "[role=checkbox]", "[role=radio]", "[contenteditable=true]",
].join(",");
const KEYS = { ArrowLeft: "left", ArrowRight: "right", ArrowUp: "up", ArrowDown: "down" };

// Signed out, the site opens a "Sign In / Have an account?" pop-up (its sign-in coachmark) under the
// header on arrival, over the home banner: it took the focus's place and kept the D-pad from the
// page. The site leaves it closed for a day after it is dismissed, by the time it keeps under this
// name; set afresh on each page, it stays closed. Signing in stays in the header (Up from the top).
try {
  if (location.hostname.endsWith("primevideo.com")) localStorage.setItem("signInCoachmarkDismissedAt", String(Date.now()));
} catch (err) {}

// A visible ring on whatever has the focus (the site draws none for keyboard focus on most things).
const style = () => {
  const sheet = new CSSStyleSheet();
  sheet.replaceSync(
    "[data-cb2-focus] { outline: 4px solid #fff !important; outline-offset: 2px !important; " +
      "box-shadow: 0 0 0 7px rgba(26,152,255,.9) !important; border-radius: 6px; }" +
      // Inside the edges of something that clips it (a card: see "clipped"), drawn inside instead.
      "[data-cb2-focus][data-cb2-inset] { outline-offset: -4px !important; box-shadow: inset 0 0 0 7px rgba(26,152,255,.9) !important; }" +
      // The volume is the TV's: the player's own slider and mute button are gone (see "In the player").
      "#dv-web-player input[aria-label*=volume i], #dv-web-player button[aria-label*=mute i] { display: none !important; }" +
      // A frame wider than the screen (Explore & Shop's, 1368 px) made the browser zoom the whole page out.
      "iframe { max-width: 100% !important; }",
  );
  document.adoptedStyleSheets = [...document.adoptedStyleSheets, sheet];
};
if (document.documentElement) style();
else document.addEventListener("DOMContentLoaded", style, { once: true });

const visible = (el) => {
  const r = el.getBoundingClientRect();
  // (The player's scrub bar is a slider a few pixels high.)
  if (r.width < 4 || r.height < (el.type === "range" ? 1 : 4)) return null;
  if (r.bottom < -window.innerHeight || r.top > 2 * window.innerHeight) return null;
  if (el.disabled || el.closest("[aria-hidden=true],[inert]")) return null;
  // Hidden by an ancestor too (a closed menu's items keep their size).
  if (el.checkVisibility && !el.checkVisibility({ opacityProperty: true, visibilityProperty: true })) return null;
  // On screen, it must be what is drawn at its middle (not under another layer or clipped away).
  const x = r.left + r.width / 2, y = r.top + r.height / 2;
  if (x >= 0 && x < window.innerWidth && y >= 0 && y < window.innerHeight) {
    const hit = document.elementFromPoint(x, y);
    if (hit && hit !== el && !el.contains(hit) && !hit.contains(el)) return null;
  }
  return r;
};

// The site's player's video, if it is open and fills most of the screen. Only the player's own
// (in #dv-web-player): a title page's muted trailer behind its buttons is nearly as big.
const player = () => {
  for (const v of document.querySelectorAll("#dv-web-player video")) {
    const r = v.getBoundingClientRect();
    if (r.width >= window.innerWidth * 0.6 && r.height >= window.innerHeight * 0.6 && v.readyState > 0) return v;
  }
  return null;
};

// The site's header (sticky at the top): reached only by Up from the top row, never by Down or
// sideways from the page, so it doesn't catch the focus as the page scrolls under it.
const HEADER = "#pv-navigation-bar, [data-testid=pv-navigation-bar]";
const inHeader = (el) => Boolean(el.closest(HEADER));

// What OK should start with on a title page or the home page: its Play or Resume button.
// In order: a title page's own, a stand-in it shows while it loads (dp-atf-play-button-spinner,
// which does nothing and is replaced by the real one some seconds later), the home banner's.
const PLAY_FIRST = [
  "[data-testid=dp-atf-play-button]:not([aria-disabled=true])",
  "[data-testid=dp-atf-play-button-spinner]",
  "[data-testid=top-hero] [data-testid=play]",
];
const playButton = () => {
  for (const selector of PLAY_FIRST) {
    for (const el of document.querySelectorAll(selector)) {
      const r = visible(el);
      if (r && r.bottom > 0 && r.top < window.innerHeight) return el;
    }
  }
  return null;
};
const ACTIONS = "[data-testid=top-hero] [data-testid=action-box] a[href], [data-testid=top-hero] [data-testid=action-box] button";
// The home banner's Play while it is still loading (aria-disabled, a spinner in place of its icon;
// on the onn for about 20 s after the page loads): it takes no clicks, so the hit test at its
// middle finds the banner's buttons' box rather than the button. Shown and on screen, it stands in
// for the real one, as a title page's spinner does.
const bannerStandIn = () => {
  for (const el of document.querySelectorAll("[data-testid=top-hero] [data-testid=play]")) {
    const r = el.getBoundingClientRect();
    if (r.width < 4 || r.height < 4 || r.bottom <= 0 || r.top >= window.innerHeight) continue;
    if (el.checkVisibility && !el.checkVisibility({ opacityProperty: true, visibilityProperty: true })) continue;
    const box = el.closest("[data-testid=action-box]");
    const hit = document.elementFromPoint(r.left + r.width / 2, r.top + r.height / 2);
    if (box && hit && box.contains(hit)) return el;
  }
  return null;
};

const typing = (el) =>
  el && (el.isContentEditable || el.tagName === "TEXTAREA" ||
    (el.tagName === "INPUT" && !/^(button|submit|checkbox|radio|image|reset|file)$/i.test(el.type)));

// The ring reaches 9 px outside its element (outline and shadow). A row's cards clip it: the card
// and its picture hide what is outside them, and so does the row (it scrolls sideways and is only as
// tall as its cards), so only a thin inner line of it was left on the onn. True if something within
// a few levels up hides what is outside it and its edge is that close to [el]'s.
const RING = 9;
const CLIPS = /^(hidden|clip|auto|scroll)$/;
const clipped = (el) => {
  const r = el.getBoundingClientRect();
  let up = el;
  for (let i = 0; i < 8 && up && up !== document.body; i++, up = up.parentElement) {
    const cs = getComputedStyle(up);
    const x = CLIPS.test(cs.overflowX || ""), y = CLIPS.test(cs.overflowY || "");
    if (!x && !y) continue;
    const b = up.getBoundingClientRect();
    if (x && (r.left - b.left < RING || b.right - r.right < RING)) return true;
    if (y && (r.top - b.top < RING || b.bottom - r.bottom < RING)) return true;
  }
  return false;
};
let current = null;
const mark = (el) => {
  if (current && current !== el) {
    current.removeAttribute("data-cb2-focus");
    current.removeAttribute("data-cb2-inset");
  }
  current = el;
  if (!el) return;
  el.setAttribute("data-cb2-focus", "");
  if (clipped(el)) el.setAttribute("data-cb2-inset", "");
  else el.removeAttribute("data-cb2-inset");
};

// A card at the end of a row that scrolls sideways is scrolled in by the row's own side padding (at
// least 24 px), where its first card starts: scrolled in only as far as it takes, its edge sat on
// the screen's, under the row's arrow (seen on the onn: the ring cut off at the right).
const SIDE = 24;
const intoRow = (el) => {
  let row = el.parentElement;
  while (row && row !== document.body) {
    const ov = getComputedStyle(row).overflowX;
    if ((ov === "auto" || ov === "scroll") && row.scrollWidth > row.clientWidth + 1) break;
    row = row.parentElement;
  }
  if (!row || row === document.body) return;
  const cs = getComputedStyle(row);
  const b = row.getBoundingClientRect(), r = el.getBoundingClientRect();
  const left = Math.max(b.left, 0) + Math.max(SIDE, parseFloat(cs.paddingLeft) || 0);
  const right = Math.min(b.right, window.innerWidth) - Math.max(SIDE, parseFloat(cs.paddingRight) || 0);
  let dx = 0;
  if (r.right > right) dx = r.right - right;
  if (r.left - dx < left) dx = r.left - left; // wider than the space: its start shows
  if (Math.abs(dx) >= 1) row.scrollBy({ left: dx, behavior: "instant" });
};

// [block]: how it is scrolled into view: to the middle for the D-pad's moves, as little as it takes
// for the focus the page puts itself (so it doesn't scroll the page's banner away on arrival).
const focusOn = (el, block = "center") => {
  if (!el.matches("a[href],button,input,select,textarea,summary,[tabindex]")) el.setAttribute("tabindex", "-1");
  el.focus({ preventScroll: true });
  el.scrollIntoView({ block, inline: "nearest", behavior: "instant" });
  intoRow(el);
  mark(el);
};

// Where the focus goes from [a] (a box) in [dir], of [items] ({ el, r }): the nearest one ahead in
// that direction and in the same row (Left, Right) or column (Up, Down), i.e. one whose box overlaps
// [a]'s across it. Left and Right stay put at the end of a row: there is no jumping to the row below
// or above. Up and Down with nothing in their column take the nearest above or below, preferring
// the one that is least off to the side (unless [column]). Null if there is none.
const pick = (a, dir, items, column = false) => {
  const flat = dir === "left" || dir === "right";
  const [lo, hi] = flat ? ["top", "bottom"] : ["left", "right"];
  let band = null, bandScore = Infinity, loose = null, looseScore = Infinity;
  for (const { el, r } of items) {
    const along = dir === "left" ? a.left - r.right : dir === "right" ? r.left - a.right : dir === "up" ? a.top - r.bottom : r.top - a.bottom;
    if (along < -8) continue; // behind it, or on top of it
    const overlap = Math.min(a[hi], r[hi]) - Math.max(a[lo], r[lo]);
    const smaller = Math.min(a[hi] - a[lo], r[hi] - r[lo]);
    const centre = Math.abs((r[lo] + r[hi]) / 2 - (a[lo] + a[hi]) / 2);
    const distance = Math.max(0, along) + centre / 4;
    if (overlap >= smaller * 0.3) {
      if (distance < bandScore) { bandScore = distance; band = el; }
    } else if (!flat && !column) {
      const side = -overlap;
      if (distance + 2 * side < looseScore) { looseScore = distance + 2 * side; loose = el; }
    }
  }
  return band || loose;
};

const HERO = "[data-testid=top-hero], [data-testid=top-hero-wrapper]";
// The banner's picture is a link the size of the banner: the focus on it is hardly seen, and its
// buttons (Play, Watchlist, More details) do the same and more. Not in the way of the focus either:
// the banner's own arrows and page dots and sound buttons (the banner turns by itself; the focus
// only has its Play, Watchlist and More details), and the rows' arrows (Right past a row's last
// card on screen goes to the next card, which scrolls the row; the arrow took a press of its own).
const BANNER_LINK = "[data-testid=top-hero] [data-testid=image-link]";
const skipped = (el) =>
  el.matches(BANNER_LINK) ||
  el.matches("[data-testid=left-arrow],[data-testid=right-arrow]") ||
  Boolean(el.closest("[data-testid=navigation-slider],[data-testid*=mute i]")) ||
  /\b(un)?mute\b/i.test(el.getAttribute("aria-label") || "");
// The search results page (/search?phrase=…), and the header's search button and box.
const SEARCH_PAGE = /^\/(region\/[^/]+\/)?search\b/;
const SEARCH_BOX = "[data-testid=pv-nav-search-dropdown-content]";
const SEARCH_BUTTON = "[data-testid=pv-nav-search-dropdown-trigger]";
const searchButton = () => {
  const button = document.querySelector(SEARCH_BUTTON);
  return button && visible(button) ? button : null;
};
const next = (from, dir) => {
  const fromHeader = inHeader(from);
  // In the search box, Down from its field: its first result (the top left one), not the one
  // nearest the middle of the long field.
  const box = dir === "down" && typing(from) ? from.closest(SEARCH_BOX) : null;
  if (box) return topLeft((el) => box.contains(el) && !typing(el) && visible(el).top >= from.getBoundingClientRect().bottom - 8, true) || nearest(from, dir, true);
  if (SEARCH_PAGE.test(location.pathname)) {
    // On the search results page the search button is where the search is (OK opens its box with
    // the words searched for): Down from it goes to the first result, Up from the top row to it.
    if (fromHeader && dir === "down" && from.matches(SEARCH_BUTTON)) return topLeft() || nearest(from, dir, true);
    if (!fromHeader && dir === "up") return nearest(from, dir, false, null, null, true) || searchButton() || nearest(from, dir, true);
  }
  // Up from the home page's banner: the header. Nothing above its buttons is worth a stop (its
  // title's picture, its arrows, its trailer), and with the focus on one of them Up had to be
  // pressed again, or seemed to stop at the banner's arrow.
  if (!fromHeader && dir === "up" && from.closest(HERO)) return nearest(from, dir, true, from.closest(HERO)) || nearest(from, dir, false);
  // Up from the top row: the header, if nothing of the page is above. Up into the banner: its Play
  // (from a card under its Watchlist button that was the nearer one).
  if (!fromHeader && dir === "up") {
    const to = nearest(from, dir, false);
    if (to?.closest(HERO)) return [...to.closest(HERO).querySelectorAll("[data-testid=play]")].find((el) => visible(el)) || to;
    return to || nearest(from, dir, true);
  }
  // Down from the home page's banner: the first row, not the banner's own small controls or the
  // next banner title's buttons, which kept the focus in it.
  const hero = !fromHeader && dir === "down" ? from.closest(HERO) : null;
  if (hero) return nearest(from, dir, false, hero) || nearest(from, dir, false);
  return nearest(from, dir, fromHeader);
};

// [column]: only one in [from]'s row or column (none that is only off to the side of it).
const nearest = (from, dir, header, outside = null, pool = null, column = false) => {
  const items = [];
  for (const el of pool || document.querySelectorAll(FOCUSABLE)) {
    if (el === from || from.contains(el) || el.contains(from)) continue;
    if ((!header && inHeader(el)) || skipped(el)) continue;
    if (outside && outside.contains(el)) continue;
    const r = visible(el);
    if (r) items.push({ el, r });
  }
  return pick(from.getBoundingClientRect(), dir, items, column);
};
// The top-most visible candidate near the screen's top left (outside the header, unless [header]),
// of those [keep] keeps.
const topLeft = (keep = () => true, header = false) => {
  let best = null, bestScore = Infinity;
  for (const el of document.querySelectorAll(FOCUSABLE)) {
    if ((!header && inHeader(el)) || skipped(el)) continue;
    const r = visible(el);
    if (!r || r.bottom < 0 || r.top > window.innerHeight || !keep(el)) continue;
    const score = r.top * 2 + r.left;
    if (score < bestScore) { bestScore = score; best = el; }
  }
  return best;
};
// The first thing to focus: the page's Play or Resume button, else on the search results page the
// search button (as in Amazon's TV app, the search comes first and Down goes to the results), else
// the top-most visible candidate near the screen's top left, outside the header.
const first = () => {
  const play = playButton();
  if (play) return play;
  // A banner title with no Play button: its first button that doesn't buy ("More details").
  for (const el of document.querySelectorAll(ACTIONS)) {
    if (visible(el) && !isPurchase(el) && !skipped(el)) return el;
  }
  if (SEARCH_PAGE.test(location.pathname) && searchButton()) return searchButton();
  return topLeft();
};

// An open dialog's close button (sign-in prompts, the profile picker, trailers).
const closeDialog = () => {
  const dialogs = document.querySelectorAll("[role=dialog],[aria-modal=true],dialog[open]");
  for (const d of dialogs) {
    if (!visible(d)) continue;
    const close = d.querySelector("[aria-label*=lose i],[data-testid*=close i],button[class*=close i]");
    if (close) { close.click(); return true; }
  }
  return false;
};

// Purchase safety. The site has buttons that spend money at once: "Buy <title> $16.99" in the
// home page's rotating banner is a one-click purchase (data-testid=checkout-button), and others
// rent, buy, subscribe to a channel, start a paid trial or upgrade to ad-free. The banner turns to
// the next title by itself, so what is under the focus can become a Buy button just before OK is
// pressed. OK (or Space) on any of them only shows "Press OK again to buy"; a second OK on the same
// button, unchanged, between 0.6 and 3 seconds later goes through. Known by the site's test ids and
// addresses first, then by its English wording or a price.
const PURCHASE_IDS = /checkout|purchase|acquisition|upsell|subscri|\b(buy|rent|tvod|svod)[-_]?(button|btn|cta|link)\b/i;
const PURCHASE_PATH = /^\/(region\/[^/]+\/)?(offers|checkout|purchase|signup|subscribe|gp\/video\/(offers|checkout|signup))\b/i;
const PURCHASE_WORDS = /\b(rent|buy|pre-?order|subscribe|subscription|upgrade|go ad[- ]free|ad[- ]free|free trial|start (your )?(free )?trial|join prime|try (it )?free)\b/i;
const PRICE = /[$£€¥]\s?\d|\d[.,]\d\d\s?(\$|€|£)/;
const label = (el) => ((el.getAttribute("aria-label") || "") + " " + (el.textContent || "")).replace(/\s+/g, " ").trim();
const isPurchase = (el) => {
  for (let n = el; n && n !== document.body; n = n.parentElement) {
    const id = (n.getAttribute("data-testid") || "") + " " + (n.getAttribute("data-automation-id") || "");
    if (PURCHASE_IDS.test(id)) return true;
    if (n !== el && n.matches("article,li,section")) break; // only the button and its own box
  }
  const href = el.closest("a[href]")?.getAttribute("href");
  if (href) {
    try {
      if (PURCHASE_PATH.test(new URL(href, location.href).pathname)) return true;
    } catch (err) {}
  }
  const text = label(el);
  return PURCHASE_WORDS.test(text) || PRICE.test(text);
};
const verb = (el) => {
  const m = label(el).match(/\b(rent|subscri\w*|upgrade|trial|ad[- ]free|pre-?order)\b/i)?.[1]?.toLowerCase() || "";
  if (m === "rent") return "rent";
  if (m.startsWith("subscri") || m === "trial") return "subscribe";
  if (m === "upgrade" || m.startsWith("ad")) return "upgrade";
  if (m.startsWith("pre")) return "pre-order";
  return "buy";
};
let armed = null; // { el, text, at }
let heldUp = false; // the last OK or Space was held back: its keyup is too
let note = null;
const hideNote = () => {
  note?.remove();
  note = null;
};
const showNote = (text) => {
  hideNote();
  note = document.createElement("div");
  note.textContent = text;
  note.setAttribute("role", "alert");
  note.style.cssText = "position:fixed;left:50%;bottom:8%;transform:translateX(-50%);z-index:2147483647;" +
    "background:rgba(0,0,0,.88);color:#fff;font:600 28px/1.3 sans-serif;padding:18px 32px;border-radius:12px;" +
    "border:3px solid #ffb400;pointer-events:none;";
  (document.body || document.documentElement).appendChild(note);
  const shown = note;
  setTimeout(() => { if (note === shown) hideNote(); }, 3000);
};
// True if the press may go through; false if it was held back (it then asks for another).
const purchaseAllowed = (el, e) => {
  if (!el || !isPurchase(el)) return true;
  const text = label(el);
  const now = Date.now();
  if (!e.repeat && armed && armed.el === el && armed.text === text && now - armed.at >= 600 && now - armed.at <= 3000) {
    armed = null;
    hideNote();
    return true;
  }
  if (!e.repeat && !(armed && armed.el === el && armed.text === text && now - armed.at < 600)) {
    armed = { el, text, at: now };
    showNote(`Press OK again to ${verb(el)}`);
  }
  return false;
};
// The banner holds still while a button in it has the focus, as it does under a mouse.
const holdBanner = (el) => {
  const card = el.closest("[data-testid=top-hero] li, [data-testid=top-hero-card]");
  if (!card) return;
  for (const type of ["pointerover", "pointerenter", "mouseover", "mouseenter"]) {
    card.dispatchEvent(new MouseEvent(type, { bubbles: type.endsWith("over"), cancelable: true }));
  }
};

// In the player. The site's player pauses on Space but leaves the focus where it was, so Space
// also pressed whatever button had it, and OK did nothing; its own seeks on the arrows ran
// together when pressed quickly; its Up and Down changed its own volume (on top of the TV's); and
// its control bar (title, close, subtitles and audio, speed, episodes, X-Ray, the scrub bar and
// its buttons) shows only for a mouse that moves, which a remote never does. Here:
// - A key moves a mouse over the player (showBar), which is what shows the bar. As in Amazon's TV
//   app, any key brings it up and it fades 5 seconds after the last: Up with the focus on its
//   X-Ray button ("In scene", else the play button), Down hides it (from its bottom row), and with
//   the focus in it the arrows move between its controls, OK presses the one with the focus and
//   Back hides it.
// - Play/pause and OK toggle the video and show the bar (a Skip intro or Next episode button that is
//   shown without the bar is pressed by OK instead). A paused video says so on screen.
// - Left and Right (with the focus not in the bar) skip 10 seconds back and forward; presses add up
//   (three Rights are 30 seconds) and the seek is made once they stop, with the target shown at the
//   bottom. Held, they scan faster: 30-second steps after a moment, then 60. Rewind and
//   fast-forward do the same. Nothing is seeked before the video has played for 2 seconds, or while
//   it is still seeking: a seek too early made the player stall.
// - A short Menu press (the app sends it as Info, see ServiceActivity.menuKey) opens the site's
//   Settings (Subtitles, Audio, Speed) and puts the focus on its first item.
// - Up and Down are never the site's, and its volume is held at full, its slider and mute button
//   hidden: the volume is the TV's alone.
// - Back while a seek is still being added up cancels it, and with the bar shown hides it; otherwise
//   the player closes as usual.
const PLAYER = "#dv-web-player";
const BAR_ITEMS = "button,a[href],input,[role=button],[role=menuitem],[role=menuitemradio],[role=radio],[role=checkbox],[role=switch],[role=tab],[role=option]";
// Not in the bar's way: the volume is the TV's, and the window and screen are the app's.
const BAR_SKIP = /^(mute|unmute|volume|(enter|exit|leave) picture|(enter |exit )?full ?screen)/i;
const SKIP = /\b(skip|next episode|watch credits)\b/i;
const clock = (s) => {
  s = Math.max(0, Math.round(s));
  const h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60), sec = String(s % 60).padStart(2, "0");
  return h ? `${h}:${String(m).padStart(2, "0")}:${sec}` : `${m}:${sec}`;
};
const barControls = () => {
  const root = document.querySelector(PLAYER);
  if (!root) return [];
  return [...root.querySelectorAll(BAR_ITEMS)].filter((el) => !BAR_SKIP.test(el.getAttribute("aria-label") || "") && visible(el));
};
// Shown: its scrub bar (the only slider of it that has a size) is.
const barOpen = () => [...document.querySelectorAll(`${PLAYER} input[type=range]`)].some((el) => el.getBoundingClientRect().width > 100);
const skipButton = () => barControls().find((el) => SKIP.test(label(el))) || null;

// The player's mouse: the site shows its bar when the mouse moves over it, and hides it again after
// a second or two without.
let moves = 0, lastMove = -Infinity;
const moveMouse = () => {
  const x = window.innerWidth / 2 + (moves++ % 2 ? 6 : -6), y = window.innerHeight / 2;
  const target = document.elementFromPoint?.(x, y) || document.querySelector(PLAYER);
  if (!target) return;
  lastMove = Date.now();
  const init = { bubbles: true, cancelable: true, composed: true, view: window, clientX: x, clientY: y, screenX: x, screenY: y, movementX: moves % 2 ? 6 : -6, movementY: 1 };
  target.dispatchEvent(new (window.PointerEvent || MouseEvent)("pointermove", { ...init, pointerType: "mouse", pointerId: 1, isPrimary: true }));
  target.dispatchEvent(new MouseEvent("mousemove", init));
};
const lowestCommon = (els) => {
  let node = els[0];
  while (node && !els.every((el) => node.contains(el))) node = node.parentElement;
  return node || null;
};
let barUntil = 0, barTimer = 0, barTicks = 0, barPending = null, barGone = null;
const barActive = () => barOpen() || Date.now() < barUntil;
const focusBar = (el) => {
  el.focus({ preventScroll: true });
  reveal(el);
  mark(el);
};
// The list that scrolls (inside the player) around [el], or null.
const scrollBox = (el) => {
  for (let box = el.parentElement; box && box !== document.body; box = box.parentElement) {
    if (box.scrollHeight > box.clientHeight + 4 && /(auto|scroll)/.test(getComputedStyle(box).overflowY)) return box;
  }
  return null;
};
// Up and Down in such a list go to its previous and next control in order, also one scrolled out of
// sight (judged by where they are, the nearest one up was a tab above the list, and back again).
const listNeighbour = (el, dir) => {
  const box = scrollBox(el);
  if (!box || (dir !== "up" && dir !== "down")) return null;
  // Every control of the list with a size, also one scrolled under the panel's header (the bar's own
  // "is it drawn there" test leaves those out).
  const items = [...box.querySelectorAll(BAR_ITEMS)].filter((c) => {
    const r = c.getBoundingClientRect();
    return r.width >= 4 && r.height >= 4 && !c.disabled && !c.contains(el) && !el.contains(c) &&
      !c.parentElement?.closest?.(BAR_ITEMS) && !BAR_SKIP.test(c.getAttribute("aria-label") || "");
  });
  items.push(el);
  items.sort((a, b) => (a.compareDocumentPosition(b) & 4 ? -1 : 1));
  return items[items.indexOf(el) + (dir === "down" ? 1 : -1)] || null;
};
// A control in a list that scrolls inside the player (X-Ray's cast, a long Settings menu) is scrolled
// into its list's view: focused off the list's visible part it was invisible (seen on the onn: X-Ray's
// rows from the seventh on). Only the list scrolls, never the page.
const reveal = (el) => {
  const box = scrollBox(el);
  if (!box) return;
  const r = el.getBoundingClientRect(), b = box.getBoundingClientRect();
  if (r.top < b.top) box.scrollTop -= b.top - r.top + 8;
  else if (r.bottom > b.bottom) box.scrollTop += r.bottom - b.bottom + 8;
};
// The focus's first place when the bar comes up: its X-Ray button ("In scene"; Up is X-Ray's key in
// Amazon's app), else its play (or pause) button.
const XRAY = /^(in scene|x-?ray)\b/i;
const focusFirstControl = () => {
  const controls = barControls();
  const first = controls.find((el) => XRAY.test(label(el))) ||
    controls.find((el) => /^(play|pause)\b/i.test(el.getAttribute("aria-label") || "")) || controls.find((el) => el.type !== "range");
  if (first) focusBar(first);
  return Boolean(first);
};
// A menu or panel that pressing the bar's Settings (Subtitles, Audio, Speed, Video Quality) or
// X-Ray button opened, by its first control: it keeps the bar up, and Back closes it before the bar.
const OPTIONS = /^(settings|more options|options)$/i;
let panel = null;
// Also X-Ray's full panel however it was opened (its Close X-Ray button is there while it is).
const xrayClose = () => [...document.querySelectorAll(`${PLAYER} button`)].find((el) => /^close x-?ray$/i.test(el.getAttribute("aria-label") || "") && visible(el)) || null;
const panelOpen = () => Boolean(panel && panel.isConnected && visible(panel)) || Boolean(xrayClose());
// The open menu's (or panel's) own box: Up and Down stay in it while the focus is there (Down from a
// Settings menu's last item went on to the bar's Next Episode). Null for none.
let panelBox = null;
const xrayBox = () => xrayClose()?.closest?.("[class*=xrayVodApp]") || null;
const panelOf = (el) => {
  if (!panelOpen() || !el) return null;
  if (panelBox?.isConnected && panelBox.contains(el) && panelBox !== document.querySelector(PLAYER)) return panelBox;
  const x = xrayBox();
  return x && x.contains(el) ? x : null;
};
// Once the site has drawn it (a moment after the press), the focus goes to its first item.
const watchPanel = (before) => {
  let tries = 0;
  const look = () => {
    const item = barControls().find((el) => !before.has(el));
    if (item) {
      panel = item;
      const fresh = barControls().filter((el) => !before.has(el));
      panelBox = fresh.length > 1 ? lowestCommon(fresh) : item.parentElement;
      if (!barControls().includes(document.activeElement) || before.has(document.activeElement)) focusBar(item);
    } else if (++tries < 30) {
      setTimeout(look, 100);
    }
  };
  setTimeout(look, 100);
};
// Menu: the bar's Settings pressed. Else the subtitles or audio control, if the bar has one, just focused.
const openOptions = () => {
  const controls = barControls();
  const options = controls.find((el) => OPTIONS.test(el.getAttribute("aria-label") || ""));
  if (options) {
    pressControl(options);
    return true;
  }
  const audio = controls.find((el) => /subtitle|caption|audio/i.test(el.getAttribute("aria-label") || ""));
  if (audio) focusBar(audio);
  return Boolean(audio);
};
// Presses a control. The site redraws some of them as it is (Play becomes Pause), which drops the
// focus: it goes to the control now nearest to where it was.
const pressControl = (el) => {
  const was = el.getBoundingClientRect();
  const ax = was.left + was.width / 2, ay = was.top + was.height / 2;
  if (OPTIONS.test(el.getAttribute("aria-label") || "") || XRAY.test(label(el))) watchPanel(new Set(barControls()));
  el.click();
  setTimeout(() => {
    if (!barOpen() || barControls().includes(document.activeElement)) return;
    let best = null, bestDistance = 120;
    for (const c of barControls()) {
      const r = c.getBoundingClientRect();
      const d = Math.hypot(r.left + r.width / 2 - ax, r.top + r.height / 2 - ay);
      if (d < bestDistance) { bestDistance = d; best = c; }
    }
    if (best) focusBar(best);
  }, 200);
};
const unhideBar = () => {
  for (const el of barGone || []) el.style?.removeProperty("visibility");
  barGone = null;
};
// What hideBar hides: the lowest element that holds the bar's controls, unless that holds the video
// too (or is the player itself): a panel or menu the site draws somewhere else in the player (X-Ray,
// Settings) could put such an element above the video, and hiding it would hide the picture. Then
// only the controls themselves go.
const holdsVideo = (el) => el === document.querySelector(PLAYER) || [...el.querySelectorAll("video")].length > 0;
const barTick = () => {
  if (panelOpen()) barUntil = Date.now() + 5000;
  if (!player() || Date.now() >= barUntil) {
    hideBar();
    return;
  }
  if (++barTicks % 10 === 0) moveMouse();
  if (barPending && barOpen() && barPending()) barPending = null;
};
// Shows the bar (or keeps it) for another 5 seconds; [then]: what to do as soon as it is there (it
// returns true when done).
const showBar = (then = null) => {
  unhideBar();
  barUntil = Date.now() + 5000;
  if (then) barPending = then;
  if (Date.now() - lastMove > 400) moveMouse();
  if (!barTimer) {
    barTicks = 0;
    barTimer = setInterval(barTick, 100);
  }
};
// Hides it at once (its own timer takes a second or two), and the focus with it.
const hideBar = () => {
  clearInterval(barTimer);
  barTimer = 0;
  barUntil = 0;
  barPending = null;
  panel = null;
  lastMove = -Infinity;
  const controls = barControls().filter((el) => !SKIP.test(label(el)));
  const ranges = [...document.querySelectorAll(`${PLAYER} input[type=range]`)];
  const root = controls.length ? lowestCommon([...controls, ...ranges]) : null;
  const gone = root && !holdsVideo(root) ? [root] : root ? [...controls, ...ranges] : [];
  if (gone.length) {
    for (const el of gone) el.style?.setProperty("visibility", "hidden", "important");
    barGone = gone;
    setTimeout(() => { if (barGone === gone) unhideBar(); }, 2500);
  }
  if (document.activeElement?.closest?.(PLAYER)) focusPlayer();
  mark(null);
};
// The focus on the player itself (the box around its video, where the site puts it), with no ring.
// The site closes the player on Escape only with the focus in it: left on nothing (as hiding the bar
// used to leave it), Back did nothing until the bar was brought up again.
const focusPlayer = () => {
  const holder = player()?.parentElement?.closest("[tabindex]") || document.querySelector(PLAYER);
  if (!holder) return null;
  if (!holder.hasAttribute("tabindex")) holder.setAttribute("tabindex", "-1");
  holder.focus({ preventScroll: true });
  mark(null);
  return holder;
};

// Previews: the muted trailers that start by themselves in the home page's banner and behind a title
// page's buttons. They cost the TV a lot (about 36% of the browser's CPU, against 6% without) and
// the title page's trailer mode hid its details. Only the player's own video plays: a muted video
// that is on the page but not in the player is paused, and told to play, it doesn't.
const isPreview = (v) => v.isConnected && v.muted && !v.closest(PLAYER);
const playVideo = HTMLMediaElement.prototype.play;
HTMLMediaElement.prototype.play = function () {
  if (this instanceof HTMLVideoElement && isPreview(this)) return Promise.resolve();
  return playVideo.apply(this, arguments);
};
const stopPreviews = () => {
  for (const v of document.querySelectorAll("video")) {
    if (!v.paused && isPreview(v)) v.pause();
  }
};

let pauseNote = null;
const syncPauseNote = () => {
  const v = player();
  const paused = Boolean(v && v.paused && !v.ended && !v.seeking && v.played.length > 0);
  if (paused && !pauseNote) {
    pauseNote = document.createElement("div");
    pauseNote.textContent = "⏸  Paused";
    pauseNote.style.cssText = "position:fixed;left:50%;top:9%;transform:translateX(-50%);z-index:2147483647;" +
      "background:rgba(0,0,0,.75);color:#fff;font:600 34px/1.3 sans-serif;padding:12px 32px;border-radius:12px;pointer-events:none;";
    (document.body || document.documentElement).appendChild(pauseNote);
  } else if (!paused && pauseNote) {
    pauseNote.remove();
    pauseNote = null;
  }
};
// The TV's volume is the only one: the player's is held at full, and unmuted.
const pinVolume = (v) => {
  if (v.volume !== 1) v.volume = 1;
  if (v.muted) v.muted = false;
};
document.addEventListener("volumechange", (e) => {
  const v = e.target;
  if (v instanceof HTMLMediaElement && v.closest(PLAYER)) pinVolume(v);
}, true);
for (const type of ["play", "pause", "playing", "ended", "seeked"]) document.addEventListener(type, syncPauseNote, true);

let seekTarget = null, seekTimer = 0, seekSteps = 0;
let seekNote = null;
const showSeek = (text) => {
  if (!seekNote) {
    seekNote = document.createElement("div");
    seekNote.style.cssText = "position:fixed;left:50%;bottom:14%;transform:translateX(-50%);z-index:2147483647;" +
      "background:rgba(0,0,0,.8);color:#fff;font:600 30px/1.3 sans-serif;padding:14px 30px;border-radius:12px;pointer-events:none;";
    (document.body || document.documentElement).appendChild(seekNote);
  }
  seekNote.textContent = text;
};
const hideSeek = () => {
  seekNote?.remove();
  seekNote = null;
};
const endSeek = () => {
  clearTimeout(seekTimer);
  seekTarget = null;
  seekSteps = 0;
};
const playedSeconds = (v) => {
  let s = 0;
  for (let i = 0; i < v.played.length; i++) s += v.played.end(i) - v.played.start(i);
  return s;
};
// The video can be seeked: it has data, isn't in the middle of a seek, and has played a little.
const seekable = (v) => v.readyState >= 3 && !v.seeking && playedSeconds(v) >= 2;
const commitSeek = (tries) => {
  const v = player();
  if (!v || seekTarget == null) {
    endSeek();
    hideSeek();
    return;
  }
  if (!seekable(v) && tries < 40) {
    seekTimer = setTimeout(() => commitSeek(tries + 1), 250);
    return;
  }
  if (seekable(v)) v.currentTime = seekTarget;
  endSeek();
  setTimeout(hideSeek, 700);
};
const seekBy = (video, sign, repeat) => {
  seekSteps = repeat ? seekSteps + 1 : 0;
  const step = !repeat ? 10 : seekSteps > 20 ? 60 : seekSteps > 5 ? 30 : 10;
  const end = Number.isFinite(video.duration) ? Math.max(0, video.duration - 3) : Infinity;
  seekTarget = Math.max(0, Math.min(end, (seekTarget ?? video.currentTime) + sign * step));
  const delta = seekTarget - video.currentTime;
  showSeek(`${delta < 0 ? "⏪" : "⏩"} ${clock(seekTarget)}  (${delta < 0 ? "−" : "+"}${clock(Math.abs(delta))})`);
  clearTimeout(seekTimer);
  seekTimer = setTimeout(() => commitSeek(0), 600);
};
const togglePlay = (video) => {
  if (video.paused) video.play().catch(() => {});
  else video.pause();
};
// When Down last hid the bar, and how long Down presses after it leave it hidden.
let downHidAt = -Infinity;
const DOWN_QUIET_MS = 2000;
const playerKey = (e, video) => {
  const active = document.activeElement && document.activeElement !== document.body ? document.activeElement : null;
  const inBar = Boolean(active) && barControls().includes(active);
  const eat = () => {
    e.preventDefault();
    e.stopImmediatePropagation();
  };
  const hold = () => {
    heldUp = true;
    eat();
  };
  if (e.key === "Escape") {
    if (seekTarget != null) {
      endSeek();
      hideSeek();
      eat();
    } else if (noticeClose()) {
      noticeClose().click();
      eat();
    } else if (panelOpen()) {
      // The site's: it closes the menu or panel. The focus then goes back to the bar (it was left on
      // nothing after X-Ray closed).
      setTimeout(() => {
        // Not if the bar was hidden meanwhile (another Back).
        if (panelOpen() || !barOpen() || Date.now() >= barUntil) return;
        panel = null;
        panelBox = null;
        if (!barControls().includes(document.activeElement)) focusFirstControl();
      }, 300);
    } else if (barActive()) {
      hideBar();
      eat();
    } else {
      // The site's: it closes the player (and then back to where Play was pressed, see backToStart).
      // With the focus outside the player the site ignores it: given to the player again, there.
      if (!document.activeElement?.closest?.(PLAYER)) {
        const holder = focusPlayer();
        if (holder) {
          eat();
          for (const type of ["keydown", "keyup"]) {
            holder.dispatchEvent(new KeyboardEvent(type, { key: "Escape", code: "Escape", keyCode: 27, which: 27, bubbles: true, cancelable: true }));
          }
          return;
        }
      }
      backToStart();
    }
    return;
  }
  if (e.key === "ContextMenu" || e.key === "Info") {
    eat();
    if (!e.repeat) {
      if (barOpen()) {
        showBar();
        openOptions();
      } else {
        showBar(openOptions);
      }
    }
    return;
  }
  const dir = KEYS[e.key];
  if (dir === "up" || dir === "down") {
    eat();
    if (!barOpen()) {
      // Down while it was just hidden by Down stays hidden (hitting Down a bunch flickered the bar on
      // and off: each press undid the one before); each such press extends the quiet.
      if (dir === "down" && Date.now() - downHidAt < DOWN_QUIET_MS) {
        downHidAt = Date.now();
        return;
      }
      // Up: the bar on its X-Ray button; Down only brings the bar up, like any key.
      showBar(dir === "up" ? focusFirstControl : null);
      return;
    }
    // In an open menu or X-Ray's panel, Up and Down stay inside it: its list in order, and at its
    // ends nothing (Back closes it). Leaving it went on to the bar's controls, or at its bottom hid
    // the bar and lost the focus (and up to 0.9.4 hid the picture with it).
    const box = inBar ? panelOf(active) : null;
    if (box) {
      showBar();
      const inside = barControls().filter((c) => box.contains(c));
      const to = listNeighbour(active, dir) || nearest(active, dir, false, null, inside);
      if (to) focusBar(to);
      return;
    }
    if (dir === "down" && panelOpen() && inBar && !listNeighbour(active, dir) && !nearest(active, dir, false, null, barControls())) {
      showBar();
      return;
    }
    if (dir === "down" && !panelOpen() && (!inBar || (active.getBoundingClientRect().bottom > window.innerHeight * 0.85 && !nearest(active, dir, false, null, barControls())))) {
      hideBar();
      downHidAt = Date.now();
      return;
    }
    showBar();
    if (!inBar) focusFirstControl();
    else {
      const to = listNeighbour(active, dir) || nearest(active, dir, false, null, barControls());
      if (to) focusBar(to);
    }
    return;
  }
  if (e.key === "Enter" || e.key === " ") {
    if (inBar && active.type !== "range") {
      if (!e.repeat) pressControl(active);
      hold();
      showBar();
      return;
    }
    const skip = !barOpen() ? skipButton() : null;
    if (skip) {
      if (!e.repeat) skip.click();
      hold();
      return;
    }
  }
  if (e.keyCode === 179 || e.key === "MediaPlayPause" || e.key === "Enter" || e.key === " ") {
    if (!e.repeat) {
      togglePlay(video);
      showBar();
    }
    hold();
    return;
  }
  const sign = e.key === "ArrowRight" || e.key === "MediaFastForward" ? 1 : e.key === "ArrowLeft" || e.key === "MediaRewind" ? -1 : 0;
  if (sign) {
    if (dir && inBar && active.type !== "range") {
      eat();
      showBar();
      const to = nearest(active, dir, false, null, barControls());
      if (to) focusBar(to);
      return;
    }
    seekBy(video, sign, e.repeat);
    showBar();
    hold();
  }
  // Everything else is the site player's.
};

// A dialog on top (of the page or the player): an error such as "Video Unavailable", a prompt. OK
// presses its button (the one with the focus, else its first), Back dismisses it, and no key goes
// to the video or the page behind it.
const DIALOG = "[role=dialog],[role=alertdialog],[aria-modal=true],dialog[open]";
const DIALOG_BUTTONS = "button,a[href],[role=button],input[type=button],input[type=submit]";
const DISMISS = /\b(close|cancel|dismiss|ok|okay|got it|not now|no thanks|maybe later|continue|back)\b/i;
const dialogButtons = (dialog) => [...dialog.querySelectorAll(DIALOG_BUTTONS)].filter(visible);
// One that has the screen: a pop-up under the header or a banner at the bottom is not in the way.
const modal = (dialog) => {
  if (dialog.matches("[aria-modal=true],dialog[open]")) return true;
  const r = dialog.getBoundingClientRect();
  return r.width * r.height >= 0.25 * window.innerWidth * window.innerHeight;
};
// The player's own errors ("Video Unavailable", with its help link and OK button) are a layer with
// no role: found by its heading's words, and the nearest box around it that has a button.
const ERROR_WORDS = /\b(unavailable|problem playing|couldn.t play|can.t play|went wrong|error)\b/i;
const errorLayer = () => {
  const root = document.querySelector(PLAYER);
  if (!root) return null;
  for (const h of root.querySelectorAll("h1,h2,h3,[role=heading]")) {
    if (!ERROR_WORDS.test(h.textContent) || !visible(h)) continue;
    for (let n = h.parentElement; n && n !== root; n = n.parentElement) {
      if (dialogButtons(n).length) return n;
    }
  }
  return null;
};
const openDialog = () => {
  for (const d of document.querySelectorAll(DIALOG)) {
    if (visible(d) && modal(d) && dialogButtons(d).length) return d;
  }
  return errorLayer();
};
// A notice over the player (low bandwidth, standard definition) that has a close button of its own.
const noticeClose = () => {
  for (const alert of document.querySelectorAll(`${PLAYER} [role=alert]`)) {
    if (!visible(alert)) continue;
    const buttons = dialogButtons(alert);
    const close = buttons.find((b) => /close|dismiss/i.test(b.getAttribute("aria-label") || "")) || buttons.find((b) => !label(b));
    if (close) return close;
  }
  return null;
};
const closeButton = (dialog) => {
  for (const el of dialog.querySelectorAll("[aria-label*=lose i],[data-testid*=close i],button[class*=close i]")) {
    if (visible(el)) return el;
  }
  return null;
};
const primaryButton = (dialog) => {
  const buttons = dialogButtons(dialog);
  const close = closeButton(dialog);
  return buttons.find((el) => el !== close && el.tagName === "BUTTON") || buttons.find((el) => el !== close) || buttons[0] || null;
};
const dismissButton = (dialog) => {
  const buttons = dialogButtons(dialog);
  return closeButton(dialog) || buttons.find((el) => DISMISS.test(label(el))) || (buttons.length === 1 ? buttons[0] : null);
};
// True if the key was the dialog's.
const dialogKey = (e, dialog) => {
  const active = document.activeElement;
  const buttons = dialogButtons(dialog);
  const inside = active && buttons.includes(active);
  const eat = () => {
    e.preventDefault();
    e.stopImmediatePropagation();
  };
  if (e.key === "Escape") {
    const button = dismissButton(dialog);
    if (!button) return false;
    eat();
    if (!e.repeat) button.click();
    return true;
  }
  if (e.key === "Enter" || e.key === " ") {
    const button = inside ? active : primaryButton(dialog);
    heldUp = true;
    eat();
    if (button && !e.repeat && purchaseAllowed(button, e)) button.click();
    return true;
  }
  const dir = KEYS[e.key];
  if (dir) {
    eat();
    const to = inside ? nearest(active, dir, false, null, buttons) : buttons[0];
    if (to) focusOn(to);
    return true;
  }
  if (e.keyCode === 179 || /^Media(PlayPause|FastForward|Rewind)$/.test(e.key)) {
    eat();
    return true;
  }
  return false;
};

let backInPlayer = false;
window.addEventListener("keydown", (e) => {
  const video = player();
  const dialog = openDialog();
  if (e.key === "Escape") backInPlayer = Boolean(video) && !dialog;
  if (e.key === "Enter" || e.key === " ") heldUp = false;
  if (dialog && dialogKey(e, dialog)) return;
  if (!video && (e.key === "Enter" || e.key === " ")) {
    const target = document.activeElement && document.activeElement !== document.body ? document.activeElement : null;
    // OK on a title page with the focus nowhere presses its Play or Resume.
    const play = !target && DETAIL.test(location.pathname) ? playButton() : null;
    if (play) {
      heldUp = true;
      e.preventDefault();
      e.stopImmediatePropagation();
      focusOn(play, "nearest");
      if (!e.repeat && purchaseAllowed(play, e)) play.click();
      return;
    }
    if (target && !typing(target) && !purchaseAllowed(target, e)) {
      heldUp = true;
      e.preventDefault();
      e.stopImmediatePropagation();
      return;
    }
  }
  if (video && !dialog) {
    playerKey(e, video);
    return;
  }
  const dir = KEYS[e.key];
  const active = document.activeElement && document.activeElement !== document.body ? document.activeElement : null;
  if (dir) {
    if (typing(active) && (dir === "left" || dir === "right")) return;
    if (active?.tagName === "SELECT") return;
    const from = active && visible(active) ? active : null;
    const target = from ? next(from, dir) : first();
    e.preventDefault();
    e.stopPropagation();
    if (target) focusOn(target);
    else if (dir === "up" || dir === "down") window.scrollBy({ top: (dir === "up" ? -0.6 : 0.6) * window.innerHeight, behavior: "instant" });
    return;
  }
  if (e.key === "Enter" && active && !typing(active) && !active.matches("a[href],button,input,select,textarea,summary")) {
    // Things that only listen for clicks (a div with role=button, a tile).
    e.preventDefault();
    active.click();
  }
}, true);

// Space and Enter also act on keyup (a button's Space, some of the site's own handlers): a press
// held back above is held back here too.
for (const type of ["keyup", "keypress"]) {
  window.addEventListener(type, (e) => {
    if ((e.key === "Enter" || e.key === " ") && heldUp) {
      e.preventDefault();
      e.stopImmediatePropagation();
      if (type === "keyup") heldUp = false;
    }
  }, true);
}

// Back a page is the app's to do (cb2Mod, see ServiceActivity.pageBack): once signed in, Back must
// not return to Amazon's sign-in pages (the code page, or "error cache missed", as they were answers
// to a form), and from the first page it leaves to the picker. Without the app: history.
let leavingAt = -Infinity;
const inFrame = window.top !== window;
const goBack = () => {
  leavingAt = Date.now();
  // A frame in the page that has the focus (it has the page script too) asks the page: the app only takes Back from the page itself.
  if (inFrame) {
    try {
      window.top.postMessage("cb2:back", location.origin);
      return;
    } catch (err) {}
  }
  try {
    cb2Mod.postMessage(JSON.stringify({ back: true }));
  } catch (err) {
    history.back();
  }
};

window.addEventListener("message", (e) => {
  if (inFrame || e.origin !== location.origin) return;
  if (e.data === "cb2:back") goBack();
});

// Where the player was started from. A Play anywhere but on the title's own page (the home page's
// banner, a card's Play, a series page's Play that starts an episode) is a link to the title's page
// with "autoplay=1", which the site opens as a page of its own with the player over it; Back out of
// the player then left the title's page behind (often an episode's, not the card's). As in Amazon's
// TV app, Back from the player goes back to where Play was pressed, the focus on the card or button
// it was pressed on; a Play on the title's own page plays over it, and Back stays there.
// The site's router opens the title's page in the same document (seen on the onn), or it loads as a
// new one: where Play was pressed is kept in the tab's sessionStorage too, and so is the item to put
// the focus on for the page gone back to. Back goes back only if the history's entry before this
// one is the page Play was pressed on (the Navigation API's entries; without it, if the title's page
// was loaded anew from it).
const PLAYED_FROM = "cb2PlayedFrom", RETURN_TO = "cb2ReturnTo";
const kept = (name) => {
  try {
    const value = JSON.parse(sessionStorage.getItem(name));
    sessionStorage.removeItem(name);
    return value;
  } catch (err) {
    return null;
  }
};
const keep = (name, value) => {
  try {
    sessionStorage.setItem(name, JSON.stringify(value));
  } catch (err) {}
};
// { href, to, at, item, opened }: the page Play was pressed on, the title's page it opens, when, the
// item to come back to there, and whether the title's page was loaded anew from it.
let playedFrom = (() => {
  const saved = kept(PLAYED_FROM);
  return saved && saved.to === location.pathname && saved.href !== location.href && Date.now() - saved.at < 60000 ? { ...saved, opened: true } : null;
})();
// Pressed with OK (the site may open it from its own key handler, without a click) or clicked.
const notePlay = (target) => {
  const link = target instanceof Element ? target.closest("a[href]") : null;
  if (!link) return;
  let to;
  try {
    to = new URL(link.getAttribute("href"), location.href);
  } catch (err) {
    return;
  }
  if (to.searchParams.get("autoplay") !== "1") return;
  if (to.pathname === location.pathname) {
    playedFrom = null;
    return;
  }
  // A card's Play shows only while the card is open under a mouse: back on the page, the focus goes
  // to the card itself.
  const own = link.closest("article")?.querySelector("a[href*='/detail/']:not([href*='autoplay'])");
  playedFrom = { href: location.href, to: to.pathname, at: Date.now(), item: describeItem(own || link), opened: false };
  focusedOn.set(location.href, playedFrom.item);
  keep(PLAYED_FROM, playedFrom);
};
document.addEventListener("click", (e) => {
  if (!e.defaultPrevented) notePlay(e.target);
}, true);
window.addEventListener("keydown", (e) => {
  if (e.key === "Enter" && !e.repeat && !e.defaultPrevented && !player()) notePlay(document.activeElement);
}, true);
// Back went to the site's player: if Play was pressed on another page, and opened this one, back to
// it once the player has closed (not if it is still open after 3 s: the Back closed something else).
const backToStart = () => {
  const from = playedFrom;
  if (!from || location.href === from.href) return;
  const nav = window.navigation;
  const before = nav?.currentEntry ? nav.entries()[nav.currentEntry.index - 1] : undefined;
  if (!(nav?.currentEntry ? before?.url === from.href : from.opened)) return;
  let tries = 0;
  const wait = () => {
    if (player()) {
      if (++tries < 30) setTimeout(wait, 100);
      return;
    }
    playedFrom = null;
    if (location.href === from.href) return;
    // For the page gone back to: this document's (the router's), or a new one's.
    returnTo = { item: from.item, until: Date.now() + 8000 };
    keep(RETURN_TO, { href: from.href, item: from.item, at: Date.now() });
    goBack();
  };
  setTimeout(wait, 100);
};

// The header's search box (a pop-up over the page, with its keyboard).
const searchOpen = () => {
  const box = document.querySelector(SEARCH_BOX);
  return Boolean(box) && box.getBoundingClientRect().height > 0 && !box.closest("[aria-hidden=true]") && getComputedStyle(box).visibility !== "hidden";
};
// Closes it (its button toggles it, so only if it is still open when the site has had its turn) and
// puts the focus on the button.
const closeSearch = () => {
  setTimeout(() => {
    if (searchOpen()) document.querySelector(SEARCH_BUTTON)?.click();
    const button = document.querySelector(SEARCH_BUTTON);
    if (button && visible(button)) focusOn(button);
  }, 150);
};

// Back (Escape) that nothing handled leaves the focus where it was: the site blurs the focused item
// on Escape, and the page was then left with the focus nowhere, which the tick below "repaired" by
// picking another item (Back moved the focus about the rails). From the search box it goes to its button.
window.addEventListener("keydown", (e) => {
  if (e.key !== "Escape" || e.repeat) return;
  const before = document.activeElement;
  if (!before || before === document.body || (typing(before) && !before.closest(SEARCH_BOX))) return;
  const href = location.href;
  setTimeout(() => {
    const active = document.activeElement;
    if ((active && active !== document.body && active !== document.documentElement) || location.href !== href) return;
    if (Date.now() - leavingAt < 2000) return;
    const to = before.closest(SEARCH_BOX) ? document.querySelector(SEARCH_BUTTON) : before;
    if (to && document.contains(to) && visible(to)) focusOn(to);
  }, 150);
}, true);

// Back (Escape), after the page had its chance: the player and dialogs close themselves on Escape.
window.addEventListener("keydown", (e) => {
  if (e.key !== "Escape" || e.defaultPrevented) return;
  // The player was open as Back was pressed: it has closed itself by now, and that was the step back.
  if (backInPlayer || player()) return;
  // The player still loading (its spinner, no video yet), which ignored Back: its close button.
  const shell = document.querySelector("#dv-web-player");
  if (shell && visible(shell)) {
    const close = shell.querySelector("[aria-label*=lose i],[data-testid*=close i],button[class*=close i],[class*=closeButton i]");
    if (close) {
      close.click();
      backToStart();
      return;
    }
  }
  if (document.fullscreenElement) { document.exitFullscreen().catch(() => {}); return; }
  // The search box open: Back closes it (its keyboard, which the system closes first, is the first Back).
  if (searchOpen()) {
    document.activeElement?.blur?.();
    mark(null);
    closeSearch();
    return;
  }
  // In a field (Amazon's sign-in page): an empty one goes back at once; one with text in it is
  // left for the button below it (Continue), so the focus stays where it can be seen.
  const field = document.activeElement;
  if (typing(field)) {
    field.blur();
    mark(null);
    if (!(field.value ?? field.textContent ?? "").trim()) { goBack(); return; }
    const to = next(field, "down") || next(field, "up") || first();
    if (to && !typing(to)) focusOn(to);
    return;
  }
  if (closeDialog()) return;
  goBack();
});
// The focus ring follows clicks and the site's own focus changes too.
document.addEventListener("focusin", (e) => {
  const el = e.target instanceof Element ? e.target : null;

  mark(el?.tagName === "IFRAME" ? null : el);
  lastFocusAt = Date.now();
  if (el) holdBanner(el);
  if (armed && armed.el !== el) { armed = null; hideNote(); }
}, true);

// A title page opens with the focus on its Play or Resume button, so OK plays at once (the site
// leaves the focus nowhere). Once per page, and not if the user has already moved the focus.
// Closing the player (Back) comes back to it too.
const DETAIL = /^\/(region\/[^/]+\/)?detail\//;
let startedOn = null, autoFocused = null, watching = false;
// The home page's first focus, put on something else because the banner's Play was still loading:
// it moves on to the Play once that is there, unless a key has been pressed since (see focusPlay).
let provisional = null;
let lastPage = null, pageSince = Date.now(), lastFocusAt = 0;

// What had the focus on each page (by its address), to come back to after Back: its link, else
// its test id and words (the site draws a page anew, so not the element itself).
const focusedOn = new Map();
const describeItem = (el) => ({
  href: el.closest("a[href]")?.getAttribute("href") || null,
  testid: el.getAttribute("data-testid"),
  text: label(el).slice(0, 80),
});
const recall = () => {
  const was = focusedOn.get(location.href);
  if (!was) return null;
  for (const el of document.querySelectorAll(FOCUSABLE)) {
    if (inHeader(el) || !visible(el)) continue;
    const now = describeItem(el);
    if (was.href ? now.href === was.href : now.testid === was.testid && now.text === was.text) return el;
  }
  return null;
};
document.addEventListener("focusin", (e) => {
  const el = e.target instanceof Element ? e.target : null;
  if (el && el !== document.body && el.tagName !== "IFRAME" && !typing(el) && !inHeader(el)) focusedOn.set(location.href, describeItem(el));
}, true);
// Back out of the player to where Play was pressed (backToStart): the card or button it was pressed
// on gets the focus as soon as the page has drawn it (within 8 s, unless a key moved it first),
// wherever the site put it. Known by its title's address, the rest of which can change.
let returnTo = (() => {
  const saved = kept(RETURN_TO);
  return saved && saved.href === location.href && Date.now() - saved.at < 10000 ? { item: saved.item, until: Date.now() + 8000 } : null;
})();
const path = (href) => (href || "").split(/[?#]/)[0];
const returned = () => {
  if (!returnTo) return false;
  if (Date.now() > returnTo.until) {
    returnTo = null;
    return false;
  }
  for (const el of document.querySelectorAll(FOCUSABLE)) {
    if (inHeader(el) || !visible(el)) continue;
    const now = describeItem(el);
    if (returnTo.item.href ? path(now.href) === path(returnTo.item.href) : now.testid === returnTo.item.testid && now.text === returnTo.item.text) {
      returnTo = null;
      focusOn(el, "center");
      return true;
    }
  }
  return true; // still waiting for it: nothing else takes the focus meanwhile
};
window.addEventListener("keydown", (e) => {
  if (KEYS[e.key] || e.key === "Enter") returnTo = null;
  provisional = null;
}, true);

// On a title page with no Play (to rent or buy): its trailer or the watchlist button, else the
// first item on screen that doesn't spend money.
const FREE = /\b(trailer|watchlist|play|resume|watch now|more details)\b/i;
const freeAction = () => {
  let fallback = null;
  for (const el of document.querySelectorAll(FOCUSABLE)) {
    if (inHeader(el) || isPurchase(el)) continue;
    const r = visible(el);
    if (!r || r.bottom < 0 || r.top > window.innerHeight) continue;
    if (FREE.test(label(el))) return el;
    fallback ??= el;
  }
  return fallback;
};
const focusPlay = () => {
  // A frame in the page that doesn't have the focus leaves it where it is (it took the focus back from the page's tab).
  if (inFrame && !document.hasFocus()) return;
  syncPauseNote();
  stopPreviews();
  // A dialog has the focus on its button, so that it can be seen and OK presses it.
  const dialog = openDialog();
  if (dialog) {
    const active = document.activeElement;
    if (!(active && dialog.contains(active) && visible(active))) {
      const button = primaryButton(dialog);
      if (button) focusOn(button);
    }
    return;
  }
  const video = player();
  if (video) {
    watching = true;
    pinVolume(video);
    return;
  }
  if (watching) {
    // Closed some other way than Back (Back has taken where Play was pressed by now).
    watching = false;
    startedOn = null;
    playedFrom = null;
  }
  const page = location.pathname;
  if (page !== lastPage) {
    lastPage = page;
    pageSince = Date.now();
    startedOn = null;
    autoFocused = null;
    provisional = null;
  }
  const active = document.activeElement;
  const nowhere = !active || active === document.body || active === document.documentElement;
  // The button it was put on was the stand-in, or was redrawn: put it on the real one.
  if (startedOn === page && autoFocused && (nowhere || active === autoFocused) &&
      (!document.contains(autoFocused) || autoFocused.matches(PLAY_FIRST[1]))) {
    const play = playButton();
    if (play && play !== autoFocused) {
      autoFocused = play;
      focusOn(play, "nearest");
    }
    return;
  }
  if (!DETAIL.test(page)) {
    // Other pages (home, search results, after Back): whenever the focus is nowhere once they are
    // drawn (the site redraws, and Back comes to a page with none), it goes back to the item that
    // had it on this page, else the first one, so it can always be seen. Not a field (that would
    // open the keyboard).
    if (returned()) return;
    // On the banner's picture link (where the site itself puts the focus): its Play, or its More details.
    if (active?.matches?.(BANNER_LINK)) {
      const card = active.closest("li, [data-testid=top-hero-card]");
      const button = card?.querySelector("[data-testid=play], [data-testid=details-cta]");
      if (button) focusOn(button, "nearest");
      return;
    }
    // The home page starts on the banner's Play, as Amazon's TV app does. Its Play loads for some
    // 20 s on the onn, so the focus first goes to what is there (its loading stand-in, else the
    // first card) and moves to the Play once that is ready, unless the user has moved meanwhile (a
    // key) or the site moved it (up to 0.9.7 it stayed on the first Continue watching card).
    if (provisional) {
      if (Date.now() - pageSince > 40000 || !(nowhere || active === provisional)) {
        provisional = null;
        return;
      }
      const play = playButton() || bannerStandIn();
      if (play && play !== provisional) {
        focusOn(play, "nearest");
        provisional = play;
      }
      if (play && play.getAttribute("aria-disabled") !== "true" && playButton() === play) provisional = null;
      return;
    }
    if (!nowhere || Date.now() - pageSince < 1500) return;
    const was = recall();
    // The banner's own button is still loading (a spinner for some seconds): give it a moment, else
    // the first rail's card got the focus and the page scrolled away from the banner.
    if (!was && document.querySelector(HERO) && !playButton() && Date.now() - pageSince < 3500) return;
    const el = was || (document.querySelector(HERO) && !playButton() && bannerStandIn()) || first();
    if (el && !typing(el)) {
      focusOn(el, "nearest");
      if (!was && document.querySelector(HERO) && !(el === playButton() && el.getAttribute("aria-disabled") !== "true")) provisional = el;
    }
    return;
  }
  if (startedOn === page) {
    // Back to a title page: the item that had the focus.
    if (nowhere && Date.now() - pageSince >= 1500) {
      const el = recall();
      if (el) focusOn(el, "nearest");
    }
    return;
  }
  // The focus is the user's if it was put on something since this page came (not one left over
  // from the page before it, which the site's router hasn't removed yet: that left the title page
  // with no Play focused, and only a D-pad press to pick it).
  if (!nowhere && lastFocusAt >= pageSince && document.contains(active) && visible(active)) {
    startedOn = page;
    return;
  }
  // A title to rent or buy has no Play: a free action (its trailer, the watchlist), never a price.
  const play = playButton() || (Date.now() - pageSince >= 1500 ? freeAction() : null);
  if (play) {
    startedOn = page;
    autoFocused = play;
    focusOn(play, "nearest");
  }
};
setInterval(focusPlay, 500);
