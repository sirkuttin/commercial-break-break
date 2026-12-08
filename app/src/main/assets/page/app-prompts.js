// Hides the buttons and links of a mobile site that only lead to the service's app (the mods
// x.appPrompts and soundcloud.appPrompts, phones). CB² doesn't open app stores or other apps
// (Links.kt), so in the app these did nothing when tapped.
//
// Hidden as they are drawn (the sites draw their pages after load and again on each navigation):
// - links to an app store (Google Play, the App Store) or into an app (intent:, market:), such as
//   X's signed-out "Get the app" and SoundCloud's footer badges;
// - buttons and links whose whole label is an app prompt ("Get the app", "Listen in app", "Open in
//   app"...), such as SoundCloud's header button, which opens a sheet of links into the app. English
//   labels only: the sites' other languages keep the button (it still does nothing);
// - a link to the site's own /download page (SoundCloud's bottom bar "Download" tab: a page about
//   its app with a Google Play badge), or one marked to open the app store (X's launch_app_store=).
// A small pop-up that only offers the app (X's "Get the full app experience" over a profile, signed
// out) is closed with its own Dismiss or Close button, so the site knows it is closed; one without
// such a button is hidden.

if (window !== window.top) return;

const MOD = Object.keys(cb2Mods).find((id) => id.endsWith(".appPrompts")) || "appPrompts";

const STORE = /^(intent|market):|^https?:\/\/(play\.google\.com\/store|apps\.apple\.com\/|itunes\.apple\.com\/)/i;
const LABEL = /^(get|open|use|listen in|open in|continue in|download) (the )?(\S+ )?app$/i;

function isPrompt(el) {
  if (el.tagName === "A") {
    const href = el.getAttribute("href") || "";
    if (STORE.test(href) || /[?&]launch_app_store=/.test(href)) return true;
    try {
      const url = new URL(href, location.href);
      if (url.origin === location.origin && url.pathname === "/download") return true;
    } catch (e) {}
  }
  return LABEL.test((el.textContent || "").replace(/\s+/g, " ").trim());
}

let hidden = 0;

// A holder with nothing else in it but separators goes with the prompt: SoundCloud's tab is a link
// in a list item (the bar closes up), X's footer link sits in a span with the "·" after it.
function holder(el) {
  const parent = el.parentElement;
  if (!parent || parent === document.body || parent.children.length > 2) return el;
  const rest = (parent.textContent || "").replace(el.textContent || "", "");
  return /^[\s·•|]*$/.test(rest) ? parent : el;
}

function hide(el) {
  const target = holder(el);
  if (target.style.display === "none") return;
  target.style.setProperty("display", "none", "important");
  if (hidden++ === 0) cb2Acted(MOD);
}

const ACTIONS = "a, button, [role=button]";
const CLOSE = /^(dismiss|close|not now|no thanks)$/i;
const dismissed = new WeakSet();

// The pop-up [el] is in, when it is a small one (the prompt, its close button and one more at most).
function popupOf(el) {
  const dialog = el.closest("[role=dialog], [aria-modal=true]");
  return dialog && dialog.querySelectorAll(ACTIONS).length <= 3 ? dialog : null;
}

// X draws the pop-up before its buttons work: a press that early does nothing. So it is pressed again
// each 0.7 s while the pop-up is open, and hidden if the third press didn't close it.
function dismiss(dialog) {
  if (dismissed.has(dialog)) return;
  dismissed.add(dialog);
  if (hidden++ === 0) cb2Acted(MOD);
  const open = () => dialog.isConnected && dialog.getAttribute("data-state") !== "closed" && dialog.style.display !== "none";
  let presses = 0;
  const press = () => {
    if (!open()) return;
    const close = [...dialog.querySelectorAll(ACTIONS)].find((b) => CLOSE.test((b.getAttribute("aria-label") || b.textContent || "").trim()));
    if (!close || presses++ >= 3) {
      dialog.style.setProperty("display", "none", "important");
      return;
    }
    close.click();
    setTimeout(press, 700);
  };
  press();
}

function sweep() {
  for (const el of document.querySelectorAll(ACTIONS)) {
    if (!isPrompt(el)) continue;
    const popup = popupOf(el);
    if (popup) dismiss(popup);
    else hide(el);
  }
}

let queued = false;
function queue() {
  if (queued) return;
  queued = true;
  setTimeout(() => {
    queued = false;
    sweep();
  }, 100);
}

function start() {
  sweep();
  new MutationObserver(queue).observe(document.documentElement, { childList: true, subtree: true });
}

if (document.readyState === "loading") {
  document.addEventListener("DOMContentLoaded", start, { once: true });
} else {
  start();
}
