// Tells the app what the video player is doing, for the controller hints over the screen
// (ButtonHints.kt), over cb2Playback, the app's message channel given only to the service's own pages:
// - "play" each time a video starts or resumes, so the hints get out of the way of its first seconds.
//   The media "play" event fires for a start or a resume, not for seeking or buffering; it doesn't
//   bubble, so it is caught on the way down.
// - "playing", "paused", "live" or "browse" as that changes, so the hints show the media buttons only
//   where they work. The player is open when a video with sound covers at least half the screen: the
//   TV apps' browse screens have no video, a small preview, or a muted one, and a player hidden behind
//   a menu is display:none. "live" is a live stream (no end): Pluto's live channels can't be paused or
//   wound, and its channel guide and menus are drawn over the live picture.

const REPORT_MS = 500;
const BROWSE_AFTER_MS = 1000; // a player that closes for a moment (a channel change) stays open

function channel() {
  return typeof cb2Playback !== 'undefined' ? cb2Playback : null;
}

function inPlayer(video) {
  if (!(video.currentSrc || video.srcObject) || video.readyState === 0 || video.muted) return false;
  const rect = video.getBoundingClientRect();
  const width = Math.min(rect.right, innerWidth) - Math.max(rect.left, 0);
  const height = Math.min(rect.bottom, innerHeight) - Math.max(rect.top, 0);
  if (width <= 0 || height <= 0 || width * height < innerWidth * innerHeight / 2) return false;
  return getComputedStyle(video).visibility !== 'hidden';
}

function playerState() {
  const videos = [...document.querySelectorAll('video')].filter(inPlayer);
  if (videos.length === 0) return 'browse';
  if (videos.some((video) => video.duration === Infinity)) return 'live';
  return videos.some((video) => !video.paused && !video.ended) ? 'playing' : 'paused';
}

let reported = null;
let browseSince = null;

function report() {
  const cb2 = channel();
  if (!cb2) return;
  const state = playerState();
  if (state === 'browse' && reported !== null && reported !== 'browse') {
    const now = Date.now();
    browseSince ??= now;
    if (now - browseSince < BROWSE_AFTER_MS) return;
  }
  browseSince = null;
  if (state === reported) return;
  reported = state;
  cb2.postMessage(state);
}

function update() {
  try {
    report();
  } catch (e) {
    console.log(`CB2 playback: ${e}`);
  }
}

document.addEventListener('play', (event) => {
  if (event.target instanceof HTMLMediaElement) channel()?.postMessage('play');
}, true);
for (const type of ['play', 'pause', 'ended', 'emptied', 'loadeddata', 'volumechange', 'durationchange']) {
  document.addEventListener(type, (event) => {
    if (event.target instanceof HTMLMediaElement) update();
  }, true);
}
setInterval(update, REPORT_MS);
