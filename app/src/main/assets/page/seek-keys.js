// Left and Right, and Rewind and Fast forward (WebView sends those as 227 and 228), seek 10 seconds
// in a TV app's player, as in every service. Tubi's and YouTube's own pause the video and wait for
// OK to confirm the new place (a strip of thumbnails, "Press Enter to seek to position and resume"),
// so a press never just moved the film on. Held, the steps grow (30 s, then 60 s); the video jumps a
// moment after the last one, the target shown meanwhile. Only in a player (a video that fills the
// screen, with sound and a picture, not live), and while the TV app's own controls are on screen its
// arrows are left alone (they move along its progress bar, buttons and suggestions): the media keys
// seek either way.

const LEFT = 37;
const RIGHT = 39;
const REWIND = 227;
const FAST_FORWARD = 228;
const COMMIT_MS = 500;
const REPEAT_MS = 200; // a held key steps this often, whatever its repeat rate
const FILLS = 0.9;
let seekTarget = null;
let seekSteps = 0;
let seekStepAt = 0;
let seekTimer = 0;
let seekNote = null;
let seeking = null; // the key taken here: its keyup is too

// The player's video: playing or paused (not a splash that never played), with sound, filling the
// screen (a preview or trailer behind a title's details doesn't).
function video() {
  for (const v of document.querySelectorAll("video")) {
    if (v.readyState < 2 || !Number.isFinite(v.duration) || v.duration <= 0 || v.muted) continue;
    if (v.paused && v.currentTime === 0) continue;
    const rect = v.getBoundingClientRect();
    if (rect.width >= innerWidth * FILLS && rect.height >= innerHeight * FILLS) return v;
  }
  return null;
}

// The TV app's controls (title, progress bar, buttons) come and go: the bar's time labels are
// on screen and opaque only while they are shown (Tubi's slide up from below the screen, YouTube's fade).
const TIME = /^-?\d{1,2}:\d\d(:\d\d)?$/;
function opacity(el) {
  let o = 1;
  for (; el instanceof Element; el = el.parentElement) {
    const style = getComputedStyle(el);
    if (style.visibility === "hidden" || style.display === "none") return 0;
    o *= Number(style.opacity);
  }
  return o;
}

function controlsShown() {
  for (const el of document.querySelectorAll("span, div, p, yt-formatted-string")) {
    if (el.children.length !== 0 || !TIME.test(el.textContent.trim())) continue;
    const rect = el.getBoundingClientRect();
    if (rect.width > 0 && rect.top >= 0 && rect.bottom <= innerHeight && opacity(el) > 0.5) return true;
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
  if (window.top !== window) return;
  const key = event.keyCode;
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
