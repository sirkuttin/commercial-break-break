// Prime Video on TVs: its desktop website (and Amazon's sign-in pages), which expect a mouse. The
// D-pad's arrows move the focus to the nearest link, button or field in that direction (a small
// spatial navigation), OK presses it, and Back (sent as Escape) closes the player or a dialog, or
// else goes back a page (never to the sign-in pages once signed in; see "goBack"). A focused field takes Left and Right for its text; Up and Down leave it.
// The header is reached only by Up from the top row, a title page starts on its Play button, and
// buttons that spend money ask for a second OK (see "Purchase safety"). In the player OK and
// play/pause toggle the video and Left and Right seek (see "In the player").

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
      "box-shadow: 0 0 0 7px rgba(26,152,255,.9) !important; border-radius: 6px; }",
  );
  document.adoptedStyleSheets = [...document.adoptedStyleSheets, sheet];
};
if (document.documentElement) style();
else document.addEventListener("DOMContentLoaded", style, { once: true });

const visible = (el) => {
  const r = el.getBoundingClientRect();
  if (r.width < 4 || r.height < 4) return null;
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

const typing = (el) =>
  el && (el.isContentEditable || el.tagName === "TEXTAREA" ||
    (el.tagName === "INPUT" && !/^(button|submit|checkbox|radio|image|reset|file)$/i.test(el.type)));

let current = null;
const mark = (el) => {
  if (current && current !== el) current.removeAttribute("data-cb2-focus");
  current = el;
  if (el) el.setAttribute("data-cb2-focus", "");
};

const focusOn = (el) => {
  if (!el.matches("a[href],button,input,select,textarea,summary,[tabindex]")) el.setAttribute("tabindex", "-1");
  el.focus({ preventScroll: true });
  el.scrollIntoView({ block: "center", inline: "nearest", behavior: "instant" });
  mark(el);
};

// The candidate nearest [from] in [dir]: mostly in that direction, ranked by distance along it plus
// twice the sideways offset, so the next item in a row beats one in the row below.
const HERO = "[data-testid=top-hero], [data-testid=top-hero-wrapper]";
// The banner's picture is a link the size of the banner: the focus on it is hardly seen, and its
// buttons (Play, Watchlist, More details) do the same and more.
const BANNER_LINK = "[data-testid=top-hero] [data-testid=image-link]";
const next = (from, dir) => {
  const fromHeader = inHeader(from);
  // Up from the top row: the header, if nothing of the page is above.
  if (!fromHeader && dir === "up") return nearest(from, dir, false) || nearest(from, dir, true);
  // Down from the home page's banner: the first row, not the banner's own small controls (its
  // page dots, its sound button) or the next banner title's buttons, which kept the focus in it.
  const hero = !fromHeader && dir === "down" ? from.closest(HERO) : null;
  if (hero) return nearest(from, dir, false, hero) || nearest(from, dir, false);
  return nearest(from, dir, fromHeader);
};

const nearest = (from, dir, header, outside = null) => {
  const a = from.getBoundingClientRect();
  const ax = a.left + a.width / 2, ay = a.top + a.height / 2;
  let best = null, bestScore = Infinity;
  for (const el of document.querySelectorAll(FOCUSABLE)) {
    if (el === from || from.contains(el) || el.contains(from)) continue;
    if ((!header && inHeader(el)) || el.matches(BANNER_LINK)) continue;
    if (outside && outside.contains(el)) continue;
    const r = visible(el);
    if (!r) continue;
    let along, side;
    if (dir === "left") { along = a.left - r.right; side = Math.max(0, Math.max(r.top - a.bottom, a.top - r.bottom)); }
    else if (dir === "right") { along = r.left - a.right; side = Math.max(0, Math.max(r.top - a.bottom, a.top - r.bottom)); }
    else if (dir === "up") { along = a.top - r.bottom; side = Math.max(0, Math.max(r.left - a.right, a.left - r.right)); }
    else { along = r.top - a.bottom; side = Math.max(0, Math.max(r.left - a.right, a.left - r.right)); }
    if (along < -Math.min(a.width, a.height, r.width, r.height) / 2) continue; // behind, or overlapping too much
    const cx = r.left + r.width / 2, cy = r.top + r.height / 2;
    const centre = dir === "left" || dir === "right" ? Math.abs(cy - ay) : Math.abs(cx - ax);
    const score = Math.max(0, along) + 2 * side + centre / 4;
    if (score < bestScore) { bestScore = score; best = el; }
  }
  return best;
};

// The first thing to focus: the page's Play or Resume button, else the top-most visible candidate
// near the screen's top left, outside the header.
const first = () => {
  const play = playButton();
  if (play) return play;
  // A banner title with no Play button: its first button that doesn't buy ("More details").
  for (const el of document.querySelectorAll(ACTIONS)) {
    if (visible(el) && !isPurchase(el) && !el.matches(BANNER_LINK)) return el;
  }
  let best = null, bestScore = Infinity;
  for (const el of document.querySelectorAll(FOCUSABLE)) {
    if (inHeader(el) || el.matches(BANNER_LINK)) continue;
    const r = visible(el);
    if (!r || r.bottom < 0 || r.top > window.innerHeight) continue;
    const score = r.top * 2 + r.left;
    if (score < bestScore) { bestScore = score; best = el; }
  }
  return best;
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
// together when pressed quickly. Here:
// - Play/pause and OK toggle the video (OK presses a focused Skip or Next episode button instead).
// - Left and Right seek 10 seconds back and forward; presses add up (three Rights are 30 seconds)
//   and the seek is made once they stop, with the target shown at the bottom. Holding one scans
//   faster: 30-second steps after a moment, then 60. Rewind and fast-forward do the same.
// - Back while a seek is still being added up cancels it; otherwise the player closes as usual.
const SKIP = /\b(skip|next episode|watch credits)\b/i;
const clock = (s) => {
  s = Math.max(0, Math.round(s));
  const h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60), sec = String(s % 60).padStart(2, "0");
  return h ? `${h}:${String(m).padStart(2, "0")}:${sec}` : `${m}:${sec}`;
};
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
const seekBy = (video, sign, repeat) => {
  seekSteps = repeat ? seekSteps + 1 : 0;
  const step = !repeat ? 10 : seekSteps > 20 ? 60 : seekSteps > 5 ? 30 : 10;
  const end = Number.isFinite(video.duration) ? Math.max(0, video.duration - 3) : Infinity;
  seekTarget = Math.max(0, Math.min(end, (seekTarget ?? video.currentTime) + sign * step));
  const delta = seekTarget - video.currentTime;
  showSeek(`${delta < 0 ? "⏪" : "⏩"} ${clock(seekTarget)}  (${delta < 0 ? "−" : "+"}${clock(Math.abs(delta))})`);
  clearTimeout(seekTimer);
  seekTimer = setTimeout(() => {
    const v = player();
    if (v && seekTarget != null) v.currentTime = seekTarget;
    endSeek();
    setTimeout(hideSeek, 700);
  }, 600);
};
const togglePlay = (video) => {
  if (video.paused) video.play().catch(() => {});
  else video.pause();
};
const playerKey = (e, video) => {
  const active = document.activeElement && document.activeElement !== document.body ? document.activeElement : null;
  const onSkip = active && SKIP.test(label(active)) && visible(active);
  const hold = () => {
    heldUp = true;
    e.preventDefault();
    e.stopImmediatePropagation();
  };
  if (e.keyCode === 179 || e.key === "MediaPlayPause" || ((e.key === "Enter" || e.key === " ") && !onSkip)) {
    if (!e.repeat) togglePlay(video);
    hold();
    return;
  }
  const sign = e.key === "ArrowRight" || e.key === "MediaFastForward" ? 1 : e.key === "ArrowLeft" || e.key === "MediaRewind" ? -1 : 0;
  if (sign) {
    seekBy(video, sign, e.repeat);
    hold();
    return;
  }
  if (e.key === "Escape" && seekTarget != null) {
    endSeek();
    hideSeek();
    hold();
  }
  // Everything else (Up, Down, Back) is the site player's.
};

let backInPlayer = false;
window.addEventListener("keydown", (e) => {
  const video = player();
  if (e.key === "Escape") backInPlayer = Boolean(video);
  if (e.key === "Enter" || e.key === " ") heldUp = false;
  if (!video && (e.key === "Enter" || e.key === " ")) {
    const target = document.activeElement && document.activeElement !== document.body ? document.activeElement : null;
    if (target && !typing(target) && !purchaseAllowed(target, e)) {
      heldUp = true;
      e.preventDefault();
      e.stopImmediatePropagation();
      return;
    }
  }
  if (video) {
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
// to a form), and from the first page after them it leaves to the picker. Without the app: history.
const goBack = () => {
  try {
    cb2Mod.postMessage(JSON.stringify({ back: true }));
  } catch (err) {
    history.back();
  }
};

// Back (Escape), after the page had its chance: the player and dialogs close themselves on Escape.
window.addEventListener("keydown", (e) => {
  if (e.key !== "Escape" || e.defaultPrevented) return;
  // The player was open as Back was pressed: it has closed itself by now, and that was the step back.
  if (backInPlayer || player()) return;
  // The player still loading (its spinner, no video yet), which ignored Back: its close button.
  const shell = document.querySelector("#dv-web-player");
  if (shell && visible(shell)) {
    const close = shell.querySelector("[aria-label*=lose i],[data-testid*=close i],button[class*=close i],[class*=closeButton i]");
    if (close) { close.click(); return; }
  }
  if (document.fullscreenElement) { document.exitFullscreen().catch(() => {}); return; }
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
  mark(el);
  if (el) holdBanner(el);
  if (armed && armed.el !== el) { armed = null; hideNote(); }
}, true);

// A title page opens with the focus on its Play or Resume button, so OK plays at once (the site
// leaves the focus nowhere). Once per page, and not if the user has already moved the focus.
// Closing the player (Back) comes back to it too.
let startedOn = null, autoFocused = null, watching = false;
let lastPage = null, pageSince = Date.now();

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
  if (el && el !== document.body && !typing(el) && !inHeader(el)) focusedOn.set(location.href, describeItem(el));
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
  if (player()) {
    watching = true;
    return;
  }
  if (watching) {
    watching = false;
    startedOn = null;
  }
  const page = location.pathname;
  if (page !== lastPage) {
    lastPage = page;
    pageSince = Date.now();
  }
  const active = document.activeElement;
  const nowhere = !active || active === document.body || active === document.documentElement;
  // The button it was put on was the stand-in, or was redrawn: put it on the real one.
  if (startedOn === page && autoFocused && (nowhere || active === autoFocused) &&
      (!document.contains(autoFocused) || autoFocused.matches(PLAY_FIRST[1]))) {
    const play = playButton();
    if (play && play !== autoFocused) {
      autoFocused = play;
      focusOn(play);
    }
    return;
  }
  if (!/^\/(region\/[^/]+\/)?detail\//.test(page)) {
    // Other pages (home, search results, after Back): whenever the focus is nowhere once they are
    // drawn (the site redraws, and Back comes to a page with none), it goes back to the item that
    // had it on this page, else the first one, so it can always be seen. Not a field (that would
    // open the keyboard).
    // On the banner's picture link (where the site itself puts the focus): its Play, or its More details.
    if (active?.matches?.(BANNER_LINK)) {
      const card = active.closest("li, [data-testid=top-hero-card]");
      const button = card?.querySelector("[data-testid=play], [data-testid=details-cta]");
      if (button) focusOn(button);
      return;
    }
    if (!nowhere || Date.now() - pageSince < 1500) return;
    const el = recall() || first();
    if (el && !typing(el)) focusOn(el);
    return;
  }
  if (startedOn === page) {
    // Back to a title page: the item that had the focus.
    if (nowhere && Date.now() - pageSince >= 1500) {
      const el = recall();
      if (el) focusOn(el);
    }
    return;
  }
  if (!nowhere && document.contains(active) && visible(active)) {
    startedOn = page;
    return;
  }
  // A title to rent or buy has no Play: a free action (its trailer, the watchlist), never a price.
  const play = playButton() || (Date.now() - pageSince >= 1500 ? freeAction() : null);
  if (play) {
    startedOn = page;
    autoFocused = play;
    focusOn(play);
  }
};
setInterval(focusPlay, 500);
