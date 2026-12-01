// Keeps Pluto TV's live guide open (the pluto.keepGuide setting), and makes Back in full-screen
// live TV bring the guide back on the category you left.
//
// Pluto hides its live guide after a spell without key presses (12.5 s in its remote config,
// "livetv_epg_auto_hide_time"; 10 s without it) and drops into full-screen live TV, where the keys
// do other things. The timer is a debounce that Pluto's focus manager restarts on each focus move
// (a focus-changed listener, so the timer is set from "callOnFocusChangedHandlers"); when it fires
// it hides the guide. Seen in Pluto's lg-webos build (main.8570e2bf.js, chunk 12694, 2026-12) with
// DevTools. Here setTimeout is wrapped before the page's code runs: a timer of 5 s or more set from
// a focus-changed handler does nothing when it fires while the guide is on screen (its category
// list, focus id "epg-category-list"). The guide then stays until you leave it. Should Pluto rename
// the handler, nothing is held and the guide hides as before.
//
// Back in full-screen live TV is Pluto's own (it usually reopens the guide), but QA saw it do
// nothing after the controls faded. So after a real Back there, if the guide hasn't come back
// within BACK_WAIT_MS, Back is sent again from here (Pluto reads its keys at the document and
// takes the remote's Back as Escape, keyCode 27), up to BACK_TRIES times. When the guide shows
// again on another category than the one last browsed, that category is clicked, which is how
// Pluto's list takes the LG remote's pointer.

if (window !== window.top) return;

const MOD = "pluto.keepGuide";
const LIST = '[data-fcsid="epg-category-list"]';
const BACK_WAIT_MS = 700;
const BACK_TRIES = 3;
const RESTORE_MS = 4000;

const guideShown = () => !!document.querySelector(LIST);

function focusedCategory() {
  const list = document.querySelector(LIST);
  const all = list ? [...list.querySelectorAll("button[data-category-slug]")] : [];
  return all.find((b) => /(^|\s)CategoryNavItem_focused/.test(b.className))?.getAttribute("data-category-slug") || null;
}

// Full-screen live TV: Pluto's live player with nothing but its own overlay over it (the controls
// and the "On Now" strip come and go). Other screens (home, on demand, a title) bring many of
// Pluto's test ids along.
function fullScreenLive() {
  if (guideShown() || !document.querySelector('[data-testid="videoPlayer"]')) return false;
  if (document.querySelector('[data-testid="live-overlay-controls"], [data-testid="live-status-badge"]')) return true;
  return document.querySelectorAll("[data-testid]").length <= 6;
}

// ---- the guide's idle timer --------------------------------------------------------------------

let heldOnce = false;
const realSetTimeout = window.setTimeout;
window.setTimeout = function (fn, ms, ...rest) {
  if (typeof fn === "function" && ms >= 5000 && ms <= 600000) {
    const stack = new Error().stack || "";
    if (stack.includes("callOnFocusChangedHandlers")) {
      const run = fn;
      fn = function () {
        if (guideShown()) {
          if (!heldOnce) cb2Acted(MOD);
          heldOnce = true;
          return undefined;
        }
        return run.apply(this, arguments);
      };
    }
  }
  return realSetTimeout.call(this, fn, ms, ...rest);
};

// ---- the category to come back to --------------------------------------------------------------

let lastCategory = null;
let restoreUntil = 0;
let backTimer = 0;

function remember() {
  const slug = focusedCategory();
  if (slug) lastCategory = slug;
}

function restoreCategory() {
  if (!lastCategory || Date.now() > restoreUntil) return;
  const now = focusedCategory();
  if (!now) return;
  restoreUntil = 0;
  if (now === lastCategory) return;
  const list = document.querySelector(LIST);
  const button = [...(list ? list.querySelectorAll("button[data-category-slug]") : [])]
    .find((b) => b.getAttribute("data-category-slug") === lastCategory);
  if (button) button.click();
}

function sendBack() {
  for (const type of ["keydown", "keyup"]) {
    document.dispatchEvent(new KeyboardEvent(type, { key: "Escape", code: "Escape", keyCode: 27, which: 27, bubbles: true, cancelable: true }));
  }
}

function backUntilGuide(tries) {
  clearTimeout(backTimer);
  backTimer = realSetTimeout(() => {
    if (guideShown() || !fullScreenLive()) return;
    sendBack();
    if (tries > 1) backUntilGuide(tries - 1);
  }, BACK_WAIT_MS);
}

const isBack = (e) => e.key === "Escape" || e.key === "GoBack" || e.key === "BrowserBack" || e.keyCode === 27 || e.keyCode === 461 || e.keyCode === 166;

function onKey(event) {
  if (!event.isTrusted) return;
  if (guideShown()) {
    remember();
    return;
  }
  if (isBack(event) && fullScreenLive()) {
    restoreUntil = Date.now() + RESTORE_MS;
    backUntilGuide(BACK_TRIES);
  }
}
window.addEventListener("keydown", onKey, true);
window.addEventListener("keyup", (e) => { if (e.isTrusted && guideShown()) remember(); }, true);

function watch() {
  let shown = guideShown();
  new MutationObserver(() => {
    const now = guideShown();
    if (now && restoreUntil) restoreCategory();
    if (now !== shown) {
      shown = now;
      if (now) clearTimeout(backTimer);
    }
  }).observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ["class"] });
}

if (document.readyState === "loading") {
  document.addEventListener("DOMContentLoaded", watch, { once: true });
} else {
  watch();
}
