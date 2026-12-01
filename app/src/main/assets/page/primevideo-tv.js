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

window.addEventListener("keydown", (e) => {
  const video = player();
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
document.addEventListener("focusin", (e) => mark(e.target instanceof Element ? e.target : null), true);
