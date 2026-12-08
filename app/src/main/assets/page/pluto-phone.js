// Pluto TV's website on phones (pluto.tv, desktop version): a movie or episode starts with sound.
//
// Pluto plays the live channel's preview muted while you browse, and keeps that mute for the next
// title it plays, so a movie started from the menu played muted, and its full-screen view has no
// speaker to tap. (Muted, it also doesn't play on in the background: see background-play.js.) So
// as an on-demand title plays, a mute that wasn't the user's own is lifted on the video (Pluto's
// player follows it). A user who muted with Pluto's speaker button (.btn-volume) or M keeps the
// mute, until they unmute.

if (window !== window.top) return;

// True while the user's own last speaker press (or M) left the sound off.
let userMuted = false;

function video() {
  return document.querySelector("video");
}

function silent(v) {
  return v.muted || v.volume === 0;
}

// A live channel, or nothing known yet, is left as Pluto has it.
function onDemand() {
  const kind = window.__tnPersistentPlayerStore__?.getState?.()?.content?.kind;
  return typeof kind === "string" && kind !== "channel";
}

// After the user's press, whatever the speaker is left at is what they want.
function noteUserChoice() {
  setTimeout(() => {
    const v = video();
    if (v) userMuted = silent(v);
  }, 300);
}
document.addEventListener("click", (event) => {
  if (event.isTrusted && event.target instanceof Element && event.target.closest(".btn-volume")) noteUserChoice();
}, true);
document.addEventListener("keydown", (event) => {
  if (event.isTrusted && (event.key === "m" || event.key === "M")) noteUserChoice();
}, true);

// Media events don't bubble: caught on the way down.
document.addEventListener("playing", (event) => {
  const v = event.target;
  if (!(v instanceof HTMLVideoElement) || userMuted || !silent(v) || !onDemand()) return;
  // On the video itself: a click on Pluto's speaker button also reaches the player's own click
  // handler, which pauses the video.
  v.muted = false;
  if (v.volume === 0) v.volume = 1;
  console.log("CB2 pluto: an on-demand title started muted (the preview's mute): unmuted");
}, true);

// The account pages (sign in, sign up: /account/...) without the live channel's player. Pluto docks
// it at the bottom of every page, as wide as the phone (a quarter of the screen); on the sign-in page
// it covered the form, and with the keyboard up the email field itself. Hidden there (not stopped:
// it is paused or muted while you browse) and back on the next page.
const ACCOUNT = "cb2-pluto-account";
const style = document.createElement("style");
style.textContent = `html.${ACCOUNT} [class*="PersistentAlwaysOnPlayer_dock"] { display: none !important; }`;
(document.head || document.documentElement).appendChild(style);
function followPage() {
  document.documentElement.classList.toggle(ACCOUNT, /\/account\//.test(location.pathname));
}
followPage();
// Pluto's router changes the address without loading a page.
for (const name of ["pushState", "replaceState"]) {
  const original = history[name];
  history[name] = function (...args) {
    const result = original.apply(this, args);
    followPage();
    return result;
  };
}
window.addEventListener("popstate", followPage);
