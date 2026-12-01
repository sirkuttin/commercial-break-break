// Prime Video on TVs: its desktop website (and Amazon's sign-in pages), which expect a mouse. The
// D-pad's arrows move the focus to the nearest link, button or field in that direction (a small
// spatial navigation), OK presses it, and Back (sent as Escape) closes the player or a dialog, or
// else goes back a page. A focused field takes Left and Right for its text; Up and Down leave it.
// While a video fills the screen the arrows, OK and Escape go to the site's player as they are
// (it seeks, pauses and closes on them), and play/pause toggles the video.

const FOCUSABLE = [
  "a[href]", "button", "input:not([type=hidden])", "select", "textarea", "summary",
  "[tabindex]:not([tabindex='-1'])", "[role=button]", "[role=link]", "[role=tab]", "[role=menuitem]",
  "[role=option]", "[role=checkbox]", "[role=radio]", "[contenteditable=true]",
].join(",");
const KEYS = { ArrowLeft: "left", ArrowRight: "right", ArrowUp: "up", ArrowDown: "down" };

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

// The playing video, if it fills most of the screen (the site's player is open).
const player = () => {
  for (const v of document.querySelectorAll("video")) {
    const r = v.getBoundingClientRect();
    if (r.width >= window.innerWidth * 0.6 && r.height >= window.innerHeight * 0.6 && v.readyState > 0) return v;
  }
  return null;
};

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
const next = (from, dir) => {
  const a = from.getBoundingClientRect();
  const ax = a.left + a.width / 2, ay = a.top + a.height / 2;
  let best = null, bestScore = Infinity;
  for (const el of document.querySelectorAll(FOCUSABLE)) {
    if (el === from || from.contains(el) || el.contains(from)) continue;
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

// The first thing to focus: the top-most visible candidate near the screen's top left.
const first = () => {
  let best = null, bestScore = Infinity;
  for (const el of document.querySelectorAll(FOCUSABLE)) {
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

window.addEventListener("keydown", (e) => {
  const video = player();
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
  // Media play/pause (WebView's keyCode 179): the site's player has no such key.
  if (e.keyCode === 179 && video) {
    video.paused ? video.play() : video.pause();
    e.preventDefault();
    return;
  }
  if (video) return; // the site's player takes the arrows, OK and Escape itself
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
    if ((e.key === "Enter" || e.key === " ") && heldUp && !player()) {
      e.preventDefault();
      e.stopImmediatePropagation();
      if (type === "keyup") heldUp = false;
    }
  }, true);
}

// Back (Escape), after the page had its chance: the player and dialogs close themselves on Escape.
window.addEventListener("keydown", (e) => {
  if (e.key !== "Escape" || e.defaultPrevented) return;
  if (player()) return;
  if (document.fullscreenElement) { document.exitFullscreen().catch(() => {}); return; }
  if (typing(document.activeElement)) { document.activeElement.blur(); mark(null); return; }
  if (closeDialog()) return;
  history.back();
});

// The focus ring follows clicks and the site's own focus changes too.
document.addEventListener("focusin", (e) => {
  const el = e.target instanceof Element ? e.target : null;
  mark(el);
  if (el) holdBanner(el);
  if (armed && armed.el !== el) { armed = null; hideNote(); }
}, true);
