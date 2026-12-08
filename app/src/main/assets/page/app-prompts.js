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
//   its app with a Google Play badge).

if (window !== window.top) return;

const MOD = Object.keys(cb2Mods).find((id) => id.endsWith(".appPrompts")) || "appPrompts";

const STORE = /^(intent|market):|^https?:\/\/(play\.google\.com\/store|apps\.apple\.com\/|itunes\.apple\.com\/)/i;
const LABEL = /^(get|open|use|listen in|open in|continue in|download) (the )?(\S+ )?app$/i;

function isPrompt(el) {
  if (el.tagName === "A") {
    const href = el.getAttribute("href") || "";
    if (STORE.test(href)) return true;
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

function sweep() {
  for (const el of document.querySelectorAll("a, button, [role=button]")) {
    if (isPrompt(el)) hide(el);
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
