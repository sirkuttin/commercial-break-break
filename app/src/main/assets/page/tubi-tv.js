// Tubi's TV app: one Back leaves the player. Its own Back took three presses there: the first hid
// the player's controls and un-paused the video, the second did nothing to be seen, the third went
// back to the title page. The player is a page of its own (/ott/player/<id>, after the title's
// page in the history), so Back (Escape, keyCode 27) there goes back a page at once, which is
// where Tubi's own third Back went; Tubi saves the place as the player closes, as it does then.
// A live channel's player (/ott/live/<id>, after the live guide) took three Backs too: the same.
// A trailer and every other screen keep Tubi's own Back.

const PLAYER = /^\/ott\/(player|live)\/[^/]+\/?$/;
let heldBack = false; // the Back taken here: its keyup is too

window.addEventListener("keydown", (event) => {
  if (event.keyCode !== 27 || !PLAYER.test(location.pathname) || history.length <= 1) return;
  event.preventDefault();
  event.stopImmediatePropagation();
  heldBack = true;
  if (!event.repeat) history.back();
}, true);
window.addEventListener("keyup", (event) => {
  if (event.keyCode !== 27 || !heldBack) return;
  heldBack = false;
  event.preventDefault();
  event.stopImmediatePropagation();
}, true);
