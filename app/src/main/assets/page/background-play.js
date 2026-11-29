// Background play, on phones and tablets for the services that have it (Service.Phone.backgroundPlay;
// YouTube, Pluto TV and the music services): a playing video keeps playing, as sound, when the app
// goes to the background or the screen turns off, and the app shows a media notification for it
// (BackgroundPlay.kt, PlaybackService.kt). A muted video doesn't count as playing.
//
// - Sites pause their video when the page is hidden (YouTube keeps background play for Premium). The
//   app keeps the page shown to WebView meanwhile (BackgroundPlay.PageView); should the page still be
//   hidden while something plays, it is told it is visible: document.visibilityState and
//   document.hidden say "visible", and the visibilitychange (and pagehide/freeze) events stop here,
//   until the page is really shown again. Hidden while nothing plays, the page is told as usual.
// - Reports what plays (title, channel, picture, position, whether there's a next video, whether it can go back) to the app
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

// Media elements kept out of the document (SoundCloud's player plays a new Audio() it never adds),
// and weakly the same ones in a list, for the sleep timer to pause them all (see sleep()).
const detached = new WeakSet();
const detachedList = [];

function media() {
  if (lastMedia?.isConnected || detached.has(lastMedia)) return lastMedia;
  return document.querySelector("video") ?? document.querySelector("audio");
}

// Playing with sound: a muted video (Pluto TV's preview of a live channel while you browse) is
// left to pause in the background like any hidden page's, and starts no notification.
function audible(m) {
  return !m.paused && !m.ended && !m.muted && m.volume > 0;
}

function playing() {
  const m = media();
  return Boolean(m && audible(m));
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

// Pluto TV sets no metadata either; its player's store says what it plays: a live channel's
// programme (from the guide, as it was when the channel was tuned), a movie or an episode.
function plutoNowPlaying() {
  const content = window.__tnPersistentPlayerStore__?.getState?.()?.content;
  if (!content) return null;
  if (content.kind === "channel" && content.tile) {
    const tile = content.tile;
    const channel = tile.channelName || "";
    // Past the end of the programme it was tuned to: only the channel is known for sure.
    if (Date.parse(tile.endDateISO) < Date.now()) return { title: channel, artist: "Pluto TV", artwork: tile.channelLogoUrl };
    return { title: tile.name || tile.episodeTitle || channel, artist: channel, artwork: tile.contentImageUrl || tile.channelLogoUrl };
  }
  const item = content.item;
  if (!item) return null;
  if (content.kind === "episode") {
    const number = item.seasonNum && item.episodeNum ? ` · S${item.seasonNum} E${item.episodeNum}` : "";
    return { title: item.title || item.label || "", artist: (item.seriesTitle || "") + number, artwork: item.thumb || item.thumbnail };
  }
  return { title: content.catalogTitle || item.title || "", artist: "Pluto TV", artwork: item.thumbnail || item.thumb };
}

let lastReport = "";

function report(force = false) {
  if (typeof cb2Media === "undefined") return;
  const m = media();
  if (!m) return;
  const meta = navigator.mediaSession?.metadata;
  // Where the page sets no metadata: YouTube's and Pluto's players say what they play, other sites
  // have their title.
  const video = youTubePlayer()?.getVideoData?.();
  const pluto = meta ? null : plutoNowPlaying();
  // A live stream (duration Infinity) can't seek or restart.
  const live = !Number.isFinite(m.duration);
  const state = {
    playing: audible(m),
    title: meta?.title || video?.title || pluto?.title || document.title.replace(/ - YouTube$/, ""),
    artist: meta?.artist || video?.author || pluto?.artist || "",
    artwork: largestArtwork(meta?.artwork) ?? (video?.video_id ? `https://i.ytimg.com/vi/${video.video_id}/hqdefault.jpg` : null) ?? pluto?.artwork ?? null,
    duration: live ? 0 : m.duration,
    position: live ? 0 : m.currentTime || 0,
    rate: m.playbackRate || 1,
    next: Boolean(handlers.nexttrack || youTubePlayer()?.nextVideo),
    previous: Boolean(handlers.previoustrack || !live),
  };
  // Position aside, only changes are sent; the app works the position out from the rate meanwhile.
  const key = JSON.stringify({ ...state, position: 0 });
  if (key === lastReport && !force) return;
  lastReport = key;
  cb2Media.postMessage(JSON.stringify(state));
}

// Media events don't bubble, so they are caught on the way down too.
const MEDIA_EVENTS = ["play", "playing", "pause", "ended", "seeked", "ratechange", "durationchange", "emptied", "volumechange"];

function onMediaEvent(event) {
  if (!(event.target instanceof HTMLMediaElement)) return;
  if (event.type === "play" || event.type === "playing") lastMedia = event.target;
  report(event.type === "seeked" || event.type === "playing" || event.type === "pause" || event.type === "volumechange");
}

for (const type of MEDIA_EVENTS) document.addEventListener(type, onMediaEvent, true);

// A media element outside the document sends its events to no one else: it is watched itself from
// its first play().
const realPlay = HTMLMediaElement.prototype.play;
HTMLMediaElement.prototype.play = function (...args) {
  if (!this.isConnected && !detached.has(this)) {
    detached.add(this);
    detachedList.push(new WeakRef(this));
    for (const type of MEDIA_EVENTS) this.addEventListener(type, onMediaEvent);
  }
  // Paused by the app (the notification's pause of a live stream, or the sleep timer): the page
  // doesn't restart it.
  if (this === held || asleep) return Promise.resolve();
  return realPlay.apply(this, args);
};

// A live stream the app paused. Pluto TV's live player can't pause: it plays its video again
// whenever it pauses. So the page's play() is refused for it until the notification's play, a tap
// or key in the page (which plays it again, live TV having no play button of its own) or a new
// stream in it.
let held = null;

function release(resume) {
  const m = held;
  if (!m) return;
  held = null;
  if (resume && m.paused) realPlay.call(m).catch(() => {});
}
for (const type of ["pointerdown", "keydown"]) window.addEventListener(type, () => release(true), true);
document.addEventListener("loadstart", (event) => {
  if (event.target === held) release(false);
}, true);
// The title can arrive after playback starts (the page's own title, where it sets no metadata).
setInterval(report, 2000);

// When asked to play while the page knows it is hidden (it was paused when it went), it is first told
// it is visible again, so it doesn't pause straight away.
function showPage() {
  if (spoofing || !reallyHidden()) return;
  spoofing = true;
  document.dispatchEvent(new Event("visibilitychange"));
}

// Pauses one media element as the notification's pause does: a live stream is held paused, since
// Pluto TV's live player plays it again whenever it pauses.
function pause(m) {
  if (!Number.isFinite(m.duration)) held = m;
  m.pause();
}

// The sleep timer (ServiceActivity.sleepNow): everything stops. The page's own pause first (its Media
// Session handler, which also stops a queue from moving on), then every media element still playing,
// in the document or kept out of it (SoundCloud's new Audio()). It stays stopped: until the user taps
// or presses a key in the page, or plays from the notification, whatever the page starts by itself
// (YouTube Music moved on to the next song as the last one was paused) is paused again.
let asleep = false;

function wake() {
  asleep = false;
}
for (const type of ["pointerdown", "keydown"]) window.addEventListener(type, wake, true);
document.addEventListener("play", (event) => {
  if (asleep && event.target instanceof HTMLMediaElement) event.target.pause();
}, true);

function sleep() {
  asleep = true;
  try {
    handlers.pause?.({ action: "pause" });
  } catch (e) {
    console.log(`CB2 sleep timer: ${e}`);
  }
  for (let i = detachedList.length - 1; i >= 0; i--) {
    if (!detachedList[i].deref()) detachedList.splice(i, 1);
  }
  const all = new Set([...document.querySelectorAll("video, audio"), ...detachedList.map((ref) => ref.deref())]);
  for (const m of all) if (m && !m.paused) pause(m);
  report(true);
}

function command({ action, position }) {
  if (action === "play" || action === "next" || action === "previous") wake();
  const m = media();
  const handler = handlers[action === "next" ? "nexttrack" : action === "previous" ? "previoustrack" : action === "seek" ? "seekto" : action];
  switch (action) {
    case "play":
      showPage();
      if (held) release(true);
      else if (handler) handler({ action: "play" });
      else m?.play();
      break;
    case "pause":
      if (handler) handler({ action: "pause" });
      else if (m) pause(m);
      break;
    case "sleep":
      sleep();
      break;
    case "next":
      if (handler) handler({ action: "nexttrack" });
      else youTubePlayer()?.nextVideo?.();
      break;
    case "previous":
      if (handler) handler({ action: "previoustrack" });
      else if (m && Number.isFinite(m.duration)) m.currentTime = 0;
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
