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

// Left and Right, and Rewind and Fast forward (WebView sends those as 227 and 228), seek 10 seconds
// in the player, as in every service. Tubi's own pause the video and open a strip of thumbnails that
// OK must then confirm ("Press Enter to seek to position and resume"), so a press never just moved
// the film on. Held, the steps grow (30 s, then 60 s); the video jumps a moment after the last one,
// the target shown meanwhile. While Tubi's own controls are on screen its arrows are left alone (they
// move along its progress bar and buttons). Not in a live channel (nothing to seek in), nor before
// the video has a picture.
const PLAY_PAGE = /^\/ott\/player\/[^/]+\/?$/;
const LEFT = 37;
const RIGHT = 39;
const REWIND = 227;
const FAST_FORWARD = 228;
const COMMIT_MS = 500;
const REPEAT_MS = 200; // a held key steps this often, whatever its repeat rate
let seekTarget = null;
let seekSteps = 0;
let seekStepAt = 0;
let seekTimer = 0;
let seekNote = null;
let seeking = null; // the key taken here: its keyup is too

function video() {
  for (const v of document.querySelectorAll("video")) {
    if (v.readyState >= 2 && Number.isFinite(v.duration) && v.duration > 0) return v;
  }
  return null;
}

// Tubi's controls (title, progress bar, buttons) slide up from below the screen: the bar's time
// labels are on screen only while they are shown.
const TIME = /^-?\d{1,2}:\d\d(:\d\d)?$/;
function controlsShown() {
  for (const el of document.querySelectorAll("span, div, p")) {
    if (el.children.length !== 0 || !TIME.test(el.textContent.trim())) continue;
    const rect = el.getBoundingClientRect();
    if (rect.width > 0 && rect.top >= 0 && rect.bottom <= innerHeight) return true;
  }
  return false;
}

const clock = (s) => {
  s = Math.max(0, Math.round(s));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = String(s % 60).padStart(2, "0");
  return h ? `${h}:${String(m).padStart(2, "0")}:${sec}` : `${m}:${sec}`;
};

function showSeek(text) {
  if (!seekNote) {
    seekNote = document.createElement("div");
    seekNote.style.cssText = "position:fixed;left:50%;bottom:14%;transform:translateX(-50%);z-index:2147483647;" +
      "background:rgba(0,0,0,.8);color:#fff;font:600 30px/1.3 sans-serif;padding:14px 30px;border-radius:12px;pointer-events:none;";
    (document.body || document.documentElement).appendChild(seekNote);
  }
  seekNote.textContent = text;
}

function hideSeek() {
  seekNote?.remove();
  seekNote = null;
}

function seekBy(v, sign, repeat) {
  const now = Date.now();
  if (repeat && now - seekStepAt < REPEAT_MS) return;
  seekStepAt = now;
  seekSteps = repeat ? seekSteps + 1 : 0;
  const step = !repeat ? 10 : seekSteps > 20 ? 60 : seekSteps > 5 ? 30 : 10;
  const end = Math.max(0, v.duration - 3);
  seekTarget = Math.max(0, Math.min(end, (seekTarget ?? v.currentTime) + sign * step));
  const delta = seekTarget - v.currentTime;
  showSeek(`${delta < 0 ? "⏪" : "⏩"} ${clock(seekTarget)}  (${delta < 0 ? "−" : "+"}${clock(Math.abs(delta))})`);
  clearTimeout(seekTimer);
  seekTimer = setTimeout(() => {
    const playing = video();
    if (playing && seekTarget !== null) playing.currentTime = seekTarget;
    seekTarget = null;
    setTimeout(hideSeek, 700);
  }, COMMIT_MS);
}

window.addEventListener("keydown", (event) => {
  const key = event.keyCode;
  if (!PLAY_PAGE.test(location.pathname)) return;
  const media = key === REWIND || key === FAST_FORWARD;
  if (!media && key !== LEFT && key !== RIGHT) return;
  const v = video();
  if (!v || (!media && controlsShown())) return;
  event.preventDefault();
  event.stopImmediatePropagation();
  seeking = key;
  seekBy(v, key === RIGHT || key === FAST_FORWARD ? 1 : -1, event.repeat);
}, true);
window.addEventListener("keyup", (event) => {
  if (seeking === null || event.keyCode !== seeking) return;
  seeking = null;
  event.preventDefault();
  event.stopImmediatePropagation();
}, true);
