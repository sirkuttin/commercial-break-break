// Background play, on phones and tablets for the services that have it (Service.Phone.backgroundPlay;
// YouTube and the music services): a playing video keeps playing, as sound, when the app goes to the
// background or the screen turns off, and the app shows a media notification for it (BackgroundPlay.kt,
// PlaybackService.kt).
//
// - Sites pause their video when the page is hidden (YouTube keeps background play for Premium). The
//   app keeps the page shown to WebView meanwhile (BackgroundPlay.PageView); should the page still be
//   hidden while something plays, it is told it is visible: document.visibilityState and
//   document.hidden say "visible", and the visibilitychange (and pagehide/freeze) events stop here,
//   until the page is really shown again. Hidden while nothing plays, the page is told as usual.
// - Reports what plays (title, channel, picture, position, whether there's a next video) to the app
//   through cb2Media, the app's message channel, given only to the service's own pages.
// - Takes the notification's buttons from the app: play, pause, next, previous, seek. The page's own
//   Media Session handlers (the ones Chrome's media notification would call) do them where it has set
//   any, the video element (or YouTube's player, for next) otherwise.

if (window !== window.top) return;

const realState = Object.getOwnPropertyDescriptor(Document.prototype, "visibilityState").get;
const realHidden = Object.getOwnPropertyDescriptor(Document.prototype, "hidden").get;
const realHasFocus = Document.prototype.hasFocus;
// True while the page is hidden but told it is visible.
let spoofing = false;

function reallyHidden() {
  return realState.call(document) === "hidden";
}

function override(name, value) {
  const real = Object.getOwnPropertyDescriptor(Document.prototype, name);
  if (!real?.get) return;
  Object.defineProperty(Document.prototype, name, {
    configurable: true,
    enumerable: real.enumerable,
    get() {
      return spoofing ? value : real.get.call(this);
    },
  });
}
override("visibilityState", "visible");
override("hidden", false);
override("webkitVisibilityState", "visible");
override("webkitHidden", false);
Document.prototype.hasFocus = function () {
  return spoofing || realHasFocus.call(this);
};

// The media element playing, or else the one that played last.
let lastMedia = null;

// Media elements kept out of the document (SoundCloud's player plays a new Audio() it never adds).
const detached = new WeakSet();

function media() {
  if (lastMedia?.isConnected || detached.has(lastMedia)) return lastMedia;
  return document.querySelector("video") ?? document.querySelector("audio");
}

function playing() {
  const m = media();
  return Boolean(m && !m.paused && !m.ended);
}

// Caught on the way down, before the page's own listeners (this script runs before the page's).
function onVisibility(event) {
  if (reallyHidden()) {
    if (spoofing || playing()) {
      spoofing = true;
      event.stopImmediatePropagation();
      console.log("CB2 background play: page hidden while playing, told it is visible");
    }
  } else if (spoofing) {
    // Shown again: the page never saw it hidden.
    spoofing = false;
    event.stopImmediatePropagation();
  }
}
window.addEventListener("visibilitychange", onVisibility, true);
window.addEventListener("webkitvisibilitychange", onVisibility, true);
for (const type of ["pagehide", "freeze"]) {
  window.addEventListener(type, (event) => {
    if (spoofing || (reallyHidden() && playing())) event.stopImmediatePropagation();
  }, true);
}

// The page's Media Session: what it says plays (title, channel, picture) and its handlers for the
// media buttons (YouTube's next and previous follow its playlists and autoplay). WebView has no
// Media Session API, so sites wouldn't give either: it gets a stand-in that keeps them for the app.
const handlers = {};
let metadata = null;
if (!("mediaSession" in navigator)) {
  window.MediaMetadata = class MediaMetadata {
    constructor({ title = "", artist = "", album = "", artwork = [] } = {}) {
      Object.assign(this, { title, artist, album, artwork: [...artwork] });
    }
  };
  const session = {
    playbackState: "none",
    get metadata() {
      return metadata;
    },
    set metadata(value) {
      metadata = value ?? null;
      report();
    },
    setActionHandler(action, handler) {
      if (handler) handlers[action] = handler;
      else delete handlers[action];
      report();
    },
    setPositionState() {},
    setMicrophoneActive() {},
    setCameraActive() {},
  };
  Object.defineProperty(Navigator.prototype, "mediaSession", { configurable: true, enumerable: true, get: () => session });
}

function largestArtwork(artwork) {
  let best = null;
  let bestSize = -1;
  for (const image of artwork || []) {
    const size = Math.max(0, ...String(image.sizes || "").split(/\s+/).map((s) => parseInt(s, 10) || 0));
    if (size > bestSize) {
      best = image.src;
      bestSize = size;
    }
  }
  return best;
}

// YouTube's player element, whose API says what it plays and can skip to the next video.
function youTubePlayer() {
  return document.getElementById("movie_player");
}

let lastReport = "";

function report(force = false) {
  if (typeof cb2Media === "undefined") return;
  const m = media();
  if (!m) return;
  const meta = navigator.mediaSession?.metadata;
  // Where the page sets no metadata: YouTube's player says what it plays, other sites have their title.
  const video = youTubePlayer()?.getVideoData?.();
  const state = {
    playing: !m.paused && !m.ended,
    title: meta?.title || video?.title || document.title.replace(/ - YouTube$/, ""),
    artist: meta?.artist || video?.author || "",
    artwork: largestArtwork(meta?.artwork) ?? (video?.video_id ? `https://i.ytimg.com/vi/${video.video_id}/hqdefault.jpg` : null),
    duration: Number.isFinite(m.duration) ? m.duration : 0,
    position: m.currentTime || 0,
    rate: m.playbackRate || 1,
    next: Boolean(handlers.nexttrack || youTubePlayer()?.nextVideo),
  };
  // Position aside, only changes are sent; the app works the position out from the rate meanwhile.
  const key = JSON.stringify({ ...state, position: 0 });
  if (key === lastReport && !force) return;
  lastReport = key;
  cb2Media.postMessage(JSON.stringify(state));
}

// Media events don't bubble, so they are caught on the way down too.
const MEDIA_EVENTS = ["play", "playing", "pause", "ended", "seeked", "ratechange", "durationchange", "emptied"];

function onMediaEvent(event) {
  if (!(event.target instanceof HTMLMediaElement)) return;
  if (event.type === "play" || event.type === "playing") lastMedia = event.target;
  report(event.type === "seeked" || event.type === "playing" || event.type === "pause");
}

for (const type of MEDIA_EVENTS) document.addEventListener(type, onMediaEvent, true);

// A media element outside the document sends its events to no one else: it is watched itself from
// its first play().
const realPlay = HTMLMediaElement.prototype.play;
HTMLMediaElement.prototype.play = function (...args) {
  if (!this.isConnected && !detached.has(this)) {
    detached.add(this);
    for (const type of MEDIA_EVENTS) this.addEventListener(type, onMediaEvent);
  }
  return realPlay.apply(this, args);
};
// The title can arrive after playback starts (the page's own title, where it sets no metadata).
setInterval(report, 2000);

// When asked to play while the page knows it is hidden (it was paused when it went), it is first told
// it is visible again, so it doesn't pause straight away.
function showPage() {
  if (spoofing || !reallyHidden()) return;
  spoofing = true;
  document.dispatchEvent(new Event("visibilitychange"));
}

function command({ action, position }) {
  const m = media();
  const handler = handlers[action === "next" ? "nexttrack" : action === "previous" ? "previoustrack" : action === "seek" ? "seekto" : action];
  switch (action) {
    case "play":
      showPage();
      if (handler) handler({ action: "play" });
      else m?.play();
      break;
    case "pause":
      if (handler) handler({ action: "pause" });
      else m?.pause();
      break;
    case "next":
      if (handler) handler({ action: "nexttrack" });
      else youTubePlayer()?.nextVideo?.();
      break;
    case "previous":
      if (handler) handler({ action: "previoustrack" });
      else if (m) m.currentTime = 0;
      break;
    case "seek":
      if (handler) handler({ action: "seekto", seekTime: position });
      else if (m) m.currentTime = position;
      break;
  }
}

if (typeof cb2Media !== "undefined") {
  cb2Media.addEventListener("message", (event) => {
    try {
      command(JSON.parse(event.data));
    } catch (e) {
      console.log(`CB2 background play: ${e}`);
    }
  });
}
