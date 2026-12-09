// Tubi's TV app: one Back leaves the player. Its own Back took three presses there: the first hid
// the player's controls and un-paused the video, the second did nothing to be seen, the third went
// back to the title page. The player is a page of its own (/ott/player/<id>, after the title's
// page in the history), so Back (Escape, keyCode 27) there goes back a page at once, which is
// where Tubi's own third Back went; Tubi saves the place as the player closes, as it does then.
// A live channel's player (/ott/live/<id>, after the live guide) took three Backs too: the same.
// A trailer and every other screen keep Tubi's own Back.
//
// Back from a live channel lands on the row it was opened from. Tubi keeps the guide's focus in its
// Redux store (ottUI.epg: the focused channel, its category's slug as focusedContainerId, and the
// row's index in the whole guide), and the guide draws its focus from there. Opening a channel
// clears the category, so back in the guide Tubi put the focus on the channel's first listing:
// a channel listed under several categories (Best of Family Feud: Recommended and Games &
// Competition) came back at the top of the guide, under Recommended. So the guide's focus is
// remembered while it shows, and after Back from that channel the category and row are put back
// with Tubi's own action (tb/ott/SET_EPG_ACTIVE_CONTENT, as its guide sends when the focus moves).
// The store is found through React's internal fiber on the app's elements (the Provider's store
// prop). Seen in Tubi's firetv-hyb build (main.905ef938.js), 8 Dec 2026. Without the store, Back
// still leaves the player as before.

const PLAYER = /^\/ott\/(player|live)\/[^/]+\/?$/;
const LIVE = /^\/ott\/live\/([^/]+)\/?$/;
const GUIDE = /^\/mode\/live\/?$/;
const SET_EPG = "tb/ott/SET_EPG_ACTIVE_CONTENT";
const RESTORE_MS = 4000;
let heldBack = false; // the Back taken here: its keyup is too

// ---- the guide's focus -------------------------------------------------------------------------

let store = null;
let saved = null; // the guide's focus as last seen: { id, container, index, program }
let restoreUntil = 0;

function findStore() {
  if (store) return store;
  const root = document.getElementById("app") || document.body;
  if (!root) return null;
  const els = [root, ...root.querySelectorAll("*")].slice(0, 50);
  for (const el of els) {
    const key = Object.keys(el).find((k) => k.startsWith("__reactFiber$"));
    if (!key) continue;
    for (let f = el[key], i = 0; f && i < 100; f = f.return, i++) {
      const s = f.memoizedProps?.store;
      if (s && typeof s.getState === "function" && typeof s.dispatch === "function" && typeof s.subscribe === "function") {
        store = s;
        store.subscribe(changed);
        changed();
        return store;
      }
    }
    return null;
  }
  return null;
}

const epg = () => {
  try {
    return store.getState().ottUI.epg;
  } catch (e) {
    return null;
  }
};

function restore() {
  const e = epg();
  if (!e || !saved || e.focusedContentId !== saved.id || e.focusedContainerId === saved.container) return;
  store.dispatch({
    type: SET_EPG,
    payload: { focusedId: saved.id, focusedContainerId: saved.container, focusedContentIndex: saved.index, programIndex: saved.program },
  });
  console.log(`CB2 tubi: back on channel ${saved.id} under ${saved.container}`);
}

function changed() {
  const e = epg();
  if (!e || !GUIDE.test(location.pathname)) return;
  if (restoreUntil) {
    if (Date.now() > restoreUntil) restoreUntil = 0;
    else return restore();
  }
  if (e.focusedContentId && e.focusedContainerId) {
    saved = { id: e.focusedContentId, container: e.focusedContainerId, index: e.focusedContentIndex, program: e.focusedProgramIndex };
  }
}

// ---- Back ---------------------------------------------------------------------------------------

window.addEventListener("keydown", (event) => {
  if (event.keyCode !== 27 || !PLAYER.test(location.pathname) || history.length <= 1) {
    // A key of the user's own in the guide ends the restoring: the focus is theirs.
    if (restoreUntil && event.isTrusted && GUIDE.test(location.pathname)) restoreUntil = 0;
    findStore();
    return;
  }
  event.preventDefault();
  event.stopImmediatePropagation();
  heldBack = true;
  if (event.repeat) return;
  const live = LIVE.exec(location.pathname);
  if (live && findStore() && saved && saved.id === live[1]) {
    restoreUntil = Date.now() + RESTORE_MS;
    // Before the guide is drawn again, and once more as it takes its focus.
    store.dispatch({ type: SET_EPG, payload: { focusedId: saved.id, focusedContainerId: saved.container, focusedContentIndex: saved.index } });
    console.log(`CB2 tubi: Back to channel ${saved.id} under ${saved.container}`);
  }
  history.back();
}, true);
window.addEventListener("keyup", (event) => {
  if (event.keyCode !== 27 || !heldBack) return;
  heldBack = false;
  event.preventDefault();
  event.stopImmediatePropagation();
}, true);
