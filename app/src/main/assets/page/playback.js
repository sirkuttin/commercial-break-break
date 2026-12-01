// Tells the app what the video player is doing, for the controller hints over the screen
// (ButtonHints.kt), over cb2Playback, the app's message channel given only to the service's own pages:
// - "play" each time a video starts or resumes, so the hints get out of the way of its first seconds.
//   The media "play" event fires for a start or a resume, not for seeking or buffering; it doesn't
//   bubble, so it is caught on the way down.
// - "playing", "paused", "live" or "browse" as that changes, so the hints show the media buttons only
//   where they work. The player is open when a video with sound fills the screen (see inPlayer): the
//   TV apps' browse screens have no video, a small preview, or a muted one, and a player hidden behind
//   a menu is display:none. "live" is a live stream (no end): Pluto's live channels can't be paused or
//   wound, and its channel guide and menus are drawn over the live picture. The first "browse" waits
//   for the screen to be drawn (see screenReady).

const REPORT_MS = 500;
const BROWSE_AFTER_MS = 1000; // a player that closes for a moment (a channel change) stays open

function channel() {
  return typeof cb2Playback !== 'undefined' ? cb2Playback : null;
}

// The main, full-screen playback only, not a preview or trailer on a title page (Tubi plays one
// behind a title's details, quiet or not, about three quarters of the screen's height, from below
// its logo): the player's video fills the screen across or down (a film's black bars are drawn by
// the video element itself, or around a box that is still the whole width or height) and is centred.
const FILLS = 0.9;
const CENTRED = 0.06; // of the screen's size, the video's middle from the screen's

function inPlayer(video) {
  if (!(video.currentSrc || video.srcObject) || video.readyState === 0 || video.muted || video.volume === 0) return false;
  // Not played yet and not playing: a player still starting, or a splash's video waiting (Tubi's
  // intro, full screen and paused at its start for a moment), not a video the user paused.
  if (video.paused && video.played.length === 0) return false;
  const rect = video.getBoundingClientRect();
  const width = Math.min(rect.right, innerWidth) - Math.max(rect.left, 0);
  const height = Math.min(rect.bottom, innerHeight) - Math.max(rect.top, 0);
  if (width <= 0 || height <= 0 || width * height < innerWidth * innerHeight / 2) return false;
  if (width < innerWidth * FILLS || height < innerHeight * FILLS) {
    // Not the whole screen: a player's box fitted to its film (the whole width, bars above and
    // below), so the box has the picture's shape; a preview's box is cut to the page's layout.
    if (width < innerWidth * FILLS && height < innerHeight * FILLS) return false;
    if (!video.videoWidth || !video.videoHeight) return false;
    const shape = (rect.width / rect.height) / (video.videoWidth / video.videoHeight);
    if (Math.abs(shape - 1) > 0.03) return false;
  }
  if (Math.abs((rect.left + rect.right) / 2 - innerWidth / 2) > innerWidth * CENTRED ||
    Math.abs((rect.top + rect.bottom) / 2 - innerHeight / 2) > innerHeight * CENTRED) return false;
  return getComputedStyle(video).visibility !== 'hidden';
}

// For the log (logcat, the app's page console): what a video on the page is like.
function describe(video) {
  const rect = video.getBoundingClientRect();
  let opacity = 1;
  for (let el = video; el instanceof Element; el = el.parentElement) opacity *= Number(getComputedStyle(el).opacity);
  return `${Math.round(rect.width)}x${Math.round(rect.height)}@${Math.round(rect.left)},${Math.round(rect.top)} ` +
    `ready ${video.readyState} ${video.paused ? 'paused' : 'playing'} muted ${video.muted} vol ${video.volume} ` +
    `opacity ${opacity.toFixed(2)} t ${Math.round(video.currentTime)}/${Math.round(video.duration)} ` +
    `vis ${getComputedStyle(video).visibility} src ${(video.currentSrc || '').slice(0, 40)}`;
}

function playerState() {
  const videos = [...document.querySelectorAll('video')].filter(inPlayer);
  if (videos.length === 0) return 'browse';
  if (videos.some((video) => video.duration === Infinity)) return 'live';
  return videos.some((video) => !video.paused && !video.ended) ? 'playing' : 'paused';
}

let reported = null;
let browseSince = null;

// The first "browse" waits until the TV app has drawn its screen, not its splash: the app shows the
// controller's corner prompt on entering a service, and over a splash it went unseen. The TV apps put
// the focus on an item (a tile, a button) once their screen is up (during YouTube's splash the focus
// is on the whole page), or show a row of pictures (Tubi, which moves a focus of its own and keeps
// the page's on the body, draws its posters as background images); a splash has a
// logo at most. READY_AFTER_MS is the limit for an app that does neither.
const READY_AFTER_MS = 15000;
const READY_PICTURES = 3;
const READY_TEXT = 60; // characters
const loadedAt = Date.now();

function onScreen(el, minWidth, minHeight) {
  const rect = el.getBoundingClientRect();
  return rect.width >= minWidth && rect.height >= minHeight && rect.right > 0 && rect.bottom > 0 &&
    rect.left < innerWidth && rect.top < innerHeight;
}

function screenReady() {
  if (Date.now() - loadedAt > READY_AFTER_MS) return true;
  // A splash's video over the screen (Tubi's intro) hides the screen behind it.
  for (const video of document.querySelectorAll('video')) {
    if ((video.currentSrc || video.srcObject) && !video.ended && onScreen(video, innerWidth / 2, innerHeight / 2) &&
      getComputedStyle(video).visibility !== 'hidden') return false;
  }
  const focused = document.activeElement;
  if (focused && focused !== document.body && focused !== document.documentElement) {
    const rect = focused.getBoundingClientRect();
    const area = rect.width * rect.height;
    if (area > 0 && area < innerWidth * innerHeight / 2) return true;
  }
  // Pictures: images, or (Tubi's posters) boxes with a background image in their style.
  let pictures = 0;
  for (const img of document.images) {
    if (img.complete && img.naturalWidth > 0 && onScreen(img, 80, 45) && ++pictures >= READY_PICTURES) return true;
  }
  for (const box of document.querySelectorAll('[style*="background-image"]')) {
    if (onScreen(box, 80, 45) && ++pictures >= READY_PICTURES) return true;
  }
  // Or words: a splash has none (Pluto's welcome screen keeps the focus on the body too).
  return (document.body?.innerText ?? '').replace(/\s+/g, ' ').trim().length >= READY_TEXT;
}

function report() {
  const cb2 = channel();
  if (!cb2) return;
  const state = playerState();
  if (state === 'browse' && reported === null && !screenReady()) return;
  if (state === 'browse' && reported !== null && reported !== 'browse') {
    const now = Date.now();
    browseSince ??= now;
    if (now - browseSince < BROWSE_AFTER_MS) return;
  }
  browseSince = null;
  if (state === reported) return;
  reported = state;
  const videos = [...document.querySelectorAll('video')];
  // For the log: the pages' own console can be silenced, so it goes over the channel.
  cb2.postMessage(`log ${state}; ${videos.length} video(s)${videos.map((v) => `; ${describe(v)}`).join('')}`);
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

// Where the corner prompt has room (ButtonHints asks before it shows, see ServiceActivity's
// placePrompt): given boxes in the app's screen pixels ([left, top, right, bottom]) and the screen's
// width in them, the index of the first box with none of the page's controls, words or small
// pictures under it (a tab row, a network's logo, chips, a panel's first lines), or -1 if every box
// has some. Big pieces (a backdrop, the video, a row's frame) and things not drawn don't count.
function busy(el) {
  if (el === document.body || el === document.documentElement || el instanceof HTMLVideoElement) return false;
  const rect = el.getBoundingClientRect();
  if (rect.width * rect.height > innerWidth * innerHeight / 4) return false;
  if (el.checkVisibility && !el.checkVisibility({ opacityProperty: true, visibilityProperty: true })) return false;
  if (el.matches('a, button, input, select, textarea, img, svg, picture, canvas, [role], [tabindex]')) return true;
  for (const node of el.childNodes) {
    if (node.nodeType === Node.TEXT_NODE && node.textContent.trim()) return true;
  }
  return false;
}

function promptRoom(boxes, screenWidth) {
  const scale = innerWidth / screenWidth;
  return boxes.findIndex(([left, top, right, bottom]) => {
    for (let i = 0; i <= 4; i++) {
      for (let j = 0; j <= 2; j++) {
        const x = (left + (right - left) * i / 4) * scale;
        const y = (top + (bottom - top) * j / 2) * scale;
        if (x < 0 || y < 0 || x >= innerWidth || y >= innerHeight) continue;
        if (document.elementsFromPoint(x, y).some(busy)) return false;
      }
    }
    return true;
  });
}

if (window === window.top) Object.defineProperty(window, '__cb2PromptRoom', { value: promptRoom });
