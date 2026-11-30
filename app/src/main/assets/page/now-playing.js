// Now playing, on TVs for every service: tells the app what the page plays, so the app can announce it
// to Android in a media session (NowPlaying.kt) for launchers' "Now playing" cards, and takes that
// session's controls back. WebView has no Media Session API of its own, so without this a service's
// page shows up nowhere.
//
// - Watches the page's media elements (video and audio, caught on the way down, as media events don't
//   bubble) and reports over cb2NowPlaying, the app's message channel given only to the service's own
//   pages: the state ("playing", "buffering", "paused" or "none"), position and duration in seconds
//   (-1 for a live stream), the playback rate, the title, the artist (YouTube's channel, Pluto TV's
//   channel or show, otherwise the service's name), a picture's address, and whether there is a next
//   video. Changes go at once, the position about once a second while it plays.
// - Something counts when it has a source and sound (a muted preview on a browse screen doesn't) and
//   plays, or is paused after having played and is still on screen (a closed player's video is gone
//   or hidden). Otherwise the state is "none", and the app's session goes inactive.
// - While the page is hidden (the service's screen behind the launcher or another app), what played
//   last stays, paused where it was: the page's player may stop or unload its video when hidden, which
//   is a pause, not leaving playback.
// - YouTube: the title, channel and video id come from the player holding the video (the TV
//   interface's Shorts have a player of their own), else from the address and the screen's text; the
//   picture is the video's thumbnail. The page's own title ("YouTube on TV") is never the title.
// - Takes the session's buttons from the app: play, pause, seek and next (YouTube only: its player's
//   next video, or its watch data's autoplay video).
//
// `serviceName` comes from the app (ServiceActivity.addPageAssets).

if (window !== window.top) return;

const POSITION_EVERY_MS = 1000;
const CHECK_EVERY_MS = 2000; // a title or picture that arrives after playback starts

function channel() {
  return typeof cb2NowPlaying !== "undefined" ? cb2NowPlaying : null;
}

// The media element last played, or seen by its events.
let current = null;

function audible(m) {
  return !m.muted && m.volume > 0;
}

function shown(el) {
  if (el instanceof HTMLAudioElement) return true;
  if (!el.isConnected) return false;
  const rect = el.getBoundingClientRect();
  return rect.width > 0 && rect.height > 0 && getComputedStyle(el).visibility !== "hidden";
}

function counts(m) {
  if (!m || !(m.currentSrc || m.srcObject) || m.readyState === 0 || m.ended || !audible(m)) return false;
  if (!m.paused) return true;
  return m.played.length > 0 && shown(m);
}

// What the page plays: the element playing (the last one played first), or else one paused.
function media() {
  const all = [...document.querySelectorAll("video, audio")];
  if (current && !all.includes(current)) all.unshift(current);
  const counting = all.filter(counts);
  const playing = counting.filter((m) => !m.paused);
  if (playing.includes(current)) return current;
  if (playing.length) return playing[0];
  if (counting.includes(current)) return current;
  return counting[0] ?? null;
}

// YouTube (its TV interface and its websites).
const youtube = /(^|\.)youtube\.com$/.test(location.hostname);
const PLAYERS = "#movie_player, .html5-video-player";

// What the player says it plays: its video data, else its player response's video details.
function youTubeData(player) {
  let data = null;
  let details = null;
  try {
    data = player?.getVideoData?.();
  } catch (e) {}
  try {
    details = player?.getPlayerResponse?.()?.videoDetails;
  } catch (e) {}
  return {
    id: data?.video_id || details?.videoId || "",
    title: data?.title || details?.title || "",
    author: data?.author || details?.author || "",
  };
}

// The player of what plays: the one holding the media element (the TV interface has more than one:
// Shorts play in a player of their own, while #movie_player keeps the watch player's), else one that
// knows its video, else the first.
function youTubePlayer(m = media()) {
  if (!youtube) return null;
  const holding = m?.closest?.(PLAYERS);
  if (holding) return holding;
  const all = [...document.querySelectorAll(PLAYERS)];
  return all.find((player) => youTubeData(player).id) ?? all[0] ?? null;
}

// The video's id in the address: the TV interface keeps it in the hash (#/watch?v=<id>, a Short's
// #/shorts/<id> or ?v=), the websites in the address (?v=<id>, /shorts/<id>).
function addressVideoId() {
  for (const part of [location.hash.replace(/^#/, ""), location.pathname + location.search]) {
    const short = /\/shorts\/([\w-]{6,})/.exec(part);
    if (short) return short[1];
    const query = part.split("?")[1];
    const v = query ? new URLSearchParams(query).get("v") : null;
    if (v) return v;
  }
  return null;
}

// The title and channel as the screen shows them, should the player not say (a player in a shape not
// seen yet). Text in a browse tile doesn't count.
const SCREEN_TITLE = ".ytp-title-text, #video-title, [class*='video-title'], [class*='videoTitle'], [class*='shorts-title'], [class*='shortsTitle']";
const SCREEN_CHANNEL = ".ytp-title-channel-name, [class*='channel-name'], [class*='channelName'], [class*='owner-name'], [class*='ownerName'], [class*='byline']";

function screenText(selector) {
  for (const el of document.querySelectorAll(selector)) {
    if (el.closest("[class*='tile'], ytlr-tile-renderer")) continue;
    const text = String(el.textContent || "").replace(/\s+/g, " ").trim();
    if (text && text.length <= 300 && shown(el)) return text;
  }
  return "";
}

// What YouTube's player plays: its player, video id, title and channel ("" where unknown).
function youTube(m) {
  const player = youTubePlayer(m);
  const data = youTubeData(player);
  return {
    player,
    id: data.id || addressVideoId() || "",
    title: data.title || screenText(SCREEN_TITLE),
    author: data.author || screenText(SCREEN_CHANNEL),
  };
}

// The TV interface's next video: the watch data's autoplay video, opened through the interface's
// command resolver (found by what it does, as in youtube-tv-chapters.js).
function youTubeAutoplay(player) {
  const data = player?.getWatchNextResponse?.();
  const sets = data?.contents?.singleColumnWatchNextResults?.autoplay?.autoplay?.sets;
  const endpoint = sets?.[0]?.autoplayVideo ?? sets?.[0]?.nextVideoRenderer?.maybeHistoryEndpointRenderer?.endpoint;
  return endpoint?.watchEndpoint?.videoId ? endpoint : null;
}

function commandResolver() {
  for (const value of Object.values(window._yttv || {})) {
    if (typeof value?.instance?.resolveCommand === "function") return value.instance;
  }
  return null;
}

function hasNext(player) {
  if (!player) return false;
  return Boolean((youTubeAutoplay(player) && commandResolver()) || typeof player.nextVideo === "function");
}

function next(player) {
  if (!player) return;
  const endpoint = youTubeAutoplay(player);
  const resolver = endpoint ? commandResolver() : null;
  if (resolver) resolver.resolveCommand(endpoint);
  else player.nextVideo?.();
}

// Pluto TV's player store, where the page has one (its website does): a live channel's programme,
// a movie or an episode.
function pluto() {
  const content = window.__tnPersistentPlayerStore__?.getState?.()?.content;
  if (!content) return null;
  if (content.kind === "channel" && content.tile) {
    const tile = content.tile;
    return { title: tile.name || tile.episodeTitle || tile.channelName || "", artist: tile.channelName || "", artwork: tile.contentImageUrl || tile.channelLogoUrl };
  }
  const item = content.item;
  if (!item) return null;
  if (content.kind === "episode") return { title: item.title || item.label || "", artist: item.seriesTitle || "", artwork: item.thumb || item.thumbnail };
  return { title: content.catalogTitle || item.title || "", artist: "", artwork: item.thumbnail || item.thumb };
}

function metaContent(name) {
  return document.querySelector(`meta[property="${name}"], meta[name="${name}"]`)?.content || "";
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

function absolute(url) {
  if (!url) return null;
  try {
    return new URL(url, location.href).href;
  } catch (e) {
    return null;
  }
}

function cleanTitle(title) {
  return String(title || "").replace(/ [-|] YouTube$/, "").trim();
}

// A page title that is only the service's own name ("YouTube on TV", "YouTube", "Tubi") isn't the
// title of what plays.
function pageTitle() {
  const title = cleanTitle(metaContent("og:title") || document.title);
  if (!title || title === serviceName) return "";
  if (youtube && /^youtube\b/i.test(title)) return "";
  return title;
}

function state() {
  const m = media();
  if (!m) return { state: "none" };
  const meta = navigator.mediaSession?.metadata;
  const yt = youtube ? youTube(m) : null;
  const store = meta || yt ? null : pluto();
  const live = !Number.isFinite(m.duration);
  return {
    state: m.paused ? "paused" : m.readyState < HTMLMediaElement.HAVE_FUTURE_DATA ? "buffering" : "playing",
    position: live ? -1 : m.currentTime || 0,
    duration: live ? -1 : m.duration || 0,
    rate: m.playbackRate || 1,
    title: cleanTitle(meta?.title || yt?.title || store?.title) || pageTitle() || serviceName,
    artist: meta?.artist || yt?.author || store?.artist || serviceName,
    artwork: absolute(largestArtwork(meta?.artwork) ||
      (yt?.id ? `https://i.ytimg.com/vi/${yt.id}/hqdefault.jpg` : null) ||
      store?.artwork || m.poster || metaContent("og:image")),
    next: hasNext(yt?.player),
  };
}

// The last report of something playing or paused, kept while the page is hidden.
let lastActive = null;

// What to report: the page's state, except that a page hidden (the service's screen out of sight)
// doesn't leave playback: what played last is paused where it was.
function reported() {
  const now = state();
  if (now.state !== "none") {
    lastActive = now;
    return now;
  }
  if (document.hidden && lastActive) return { ...lastActive, state: "paused" };
  lastActive = null;
  return now;
}

// A page that never plays anything says nothing.
let lastKey = JSON.stringify({ state: "none", position: 0 });
let lastSent = 0;

// Changes go at once; the position alone at most once a second (force: at once too).
function report(force = false) {
  const cb2 = channel();
  if (!cb2) return;
  let now;
  try {
    now = reported();
  } catch (e) {
    console.log(`CB2 now playing: ${e}`);
    return;
  }
  const key = JSON.stringify({ ...now, position: 0 });
  const time = Date.now();
  if (key === lastKey) {
    if (now.state === "none") return;
    if (!force && (now.state !== "playing" || time - lastSent < POSITION_EVERY_MS)) return;
  }
  lastKey = key;
  lastSent = time;
  cb2.postMessage(JSON.stringify(now));
}

const AT_ONCE = ["play", "playing", "pause", "ended", "emptied", "durationchange", "loadedmetadata", "ratechange", "seeked", "volumechange", "waiting"];

function onMediaEvent(event) {
  if (!(event.target instanceof HTMLMediaElement)) return;
  if (event.type === "play" || event.type === "playing") current = event.target;
  report(event.type !== "timeupdate");
}

for (const type of [...AT_ONCE, "timeupdate"]) document.addEventListener(type, onMediaEvent, true);

// A media element kept out of the document sends its events to no one else: it is watched itself
// from its first play().
const watched = new WeakSet();
const realPlay = HTMLMediaElement.prototype.play;
HTMLMediaElement.prototype.play = function (...args) {
  if (!this.isConnected && !watched.has(this)) {
    watched.add(this);
    for (const type of [...AT_ONCE, "timeupdate"]) this.addEventListener(type, onMediaEvent);
  }
  return realPlay.apply(this, args);
};

window.addEventListener("hashchange", () => report());
document.addEventListener("visibilitychange", () => report(true));
setInterval(() => report(), CHECK_EVERY_MS);

function command({ action, position }) {
  const m = media() ?? current;
  const player = youTubePlayer(m);
  switch (action) {
    case "play":
      if (typeof player?.playVideo === "function") player.playVideo();
      else m?.play()?.catch?.(() => {});
      break;
    case "pause":
      if (typeof player?.pauseVideo === "function") player.pauseVideo();
      else m?.pause();
      break;
    case "seek":
      if (!m || !Number.isFinite(m.duration)) break;
      if (typeof player?.seekTo === "function") player.seekTo(position, true);
      else m.currentTime = position;
      break;
    case "next":
      next(player);
      break;
  }
}

let listening = false;
function listen() {
  const cb2 = channel();
  if (listening || !cb2) return;
  listening = true;
  cb2.addEventListener("message", (event) => {
    try {
      command(JSON.parse(event.data));
    } catch (e) {
      console.log(`CB2 now playing: ${e}`);
    }
  });
}
listen();
setInterval(listen, CHECK_EVERY_MS);
