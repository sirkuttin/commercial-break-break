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
