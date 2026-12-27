// Now playing, on TVs for every service: tells the app what the page plays, so the app can announce it
// to Android in a media session (NowPlaying.kt) for launchers' "Now playing" cards, and takes that
// session's controls back. WebView has no Media Session API of its own, so without this a service's
// page shows up nowhere.
//
// - Watches the page's media elements (video and audio, caught on the way down, as media events don't
//   bubble) and reports over cb2NowPlaying, the app's message channel given only to the service's own
//   pages: the state ("playing", "buffering", "paused" or "none"), position and duration in seconds
//   (-1 for a live stream), the playback rate, the title, the artist (YouTube's channel, Pluto TV's
//   channel or show, Tubi's series, otherwise the service's name), a picture's address, and whether there is a next
//   video, and for a video its size (for picture-in-picture's window). Changes go at once, the
//   position about once a second while it plays.
// - Something counts when it has a source and sound (a muted preview on a browse screen doesn't) and
//   plays, or is paused after having played and is still on screen (a closed player's video is gone
//   or hidden). Otherwise the state is "none", and the app's session goes inactive.
// - While the page is hidden (the service's screen behind the launcher or another app), what played
//   last stays, paused where it was: the page's player may stop or unload its video when hidden, which
//   is a pause, not leaving playback.
// - YouTube: the video id comes from the player holding the video (the TV interface's Shorts have a
//   player of their own), else from the address. The title and channel for that id come first from
//   YouTube's own API answers as the page reads them (the player response's videoDetails, the watch
//   page's overlay in /next; see "YouTube's answers" below), then from the player, then from the
//   screen's text; the picture is the video's thumbnail. The page's own title ("YouTube on TV") is
//   never the title.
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

// Paramount+'s TV app (and Pluto TV's: the same platform) plays a show's trailer, with its sound,
// behind the show's page (a VideoSpliceBackground video, a preview from splice.amlg.io; seen on the
// Shield, 2026-12). That's scenery, not something watched: it never counts, so Home there leaves
// without a picture-in-picture window and the launcher shows no card for it.
// Tubi does the same with a short preview of the title in focus on its browse screens (from
// video-preview-lb…; seen on the onn 4K Pro, 2026-12-27: Home there made a window and a card of it).
const PREVIEW_SOURCE = /^https?:\/\/(([\w-]+\.)*splice\.amlg\.io\/|video-preview[\w-]*\.)/;

function backgroundPreview(m) {
  return PREVIEW_SOURCE.test(m.currentSrc || "") || Boolean(m.closest?.('[class*="VideoSpliceBackground"]'));
}

function counts(m) {
  if (!m || !(m.currentSrc || m.srcObject) || m.readyState === 0 || m.ended || !audible(m)) return false;
  if (backgroundPreview(m)) return false;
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

// YouTube's answers: the title and channel of each video the page hears about, by video id. YouTube's
// TV interface (youtube.com/tv, its "ytlr" app) has no player API on the page that says them (seen on
// the Shield: getVideoData and the screen's class names gave nothing, and the card said "YouTube"),
// but every video it plays comes with a player response (/youtubei/v1/player, or a Short's
// reel_item_watch with a playerResponse inside) whose videoDetails has videoId, title and author,
// and a watch page's /next answer names the video (currentVideoEndpoint) beside its overlay's title
// and channel. The page reads those answers with JSON.parse or fetch's Response.json (youtube-ads.js
// wraps the same two to cut ads), or as an XMLHttpRequest's json response: all three are watched
// here, read only, never changed. A player response asked ahead (the next video's) is kept under its
// own id, so it never names what plays now.
const youTubeVideos = new Map(); // id -> { title, author, rank }: rank 2 videoDetails, 1 the overlay
const VIDEO_ID = /^[\w-]{6,20}$/;

function runsText(value) {
  if (typeof value === "string") return value;
  if (typeof value?.simpleText === "string") return value.simpleText;
  if (Array.isArray(value?.runs)) return value.runs.map((run) => run?.text || "").join("");
  return "";
}

function rememberVideo(id, title, author, rank) {
  if (typeof id !== "string" || !VIDEO_ID.test(id)) return;
  title = String(title || "").replace(/\s+/g, " ").trim();
  author = String(author || "").replace(/\s+/g, " ").trim();
  if (!title) return;
  const known = youTubeVideos.get(id);
  if (known && known.rank > rank) return;
  youTubeVideos.delete(id);
  youTubeVideos.set(id, { title, author: author || known?.author || "", rank });
  if (youTubeVideos.size > 300) youTubeVideos.delete(youTubeVideos.keys().next().value);
}

// Notes the videos an API answer describes: any videoDetails with a videoId and a title, and a watch
// page's overlay (playerOverlayVideoDetailsRenderer: the title, and a subtitle whose first part is
// the channel) for the answer's currentVideoEndpoint.
function learnVideos(value, depth, current) {
  if (!value || typeof value !== "object" || depth > 14) return;
  if (Array.isArray(value)) {
    for (const item of value) learnVideos(item, depth + 1, current);
    return;
  }
  const details = value.videoDetails;
  if (details && typeof details.videoId === "string" && typeof details.title === "string") {
    rememberVideo(details.videoId, details.title, details.author, 2);
  }
  const overlay = value.playerOverlayVideoDetailsRenderer;
  if (overlay && current) {
    const channel = overlay.subtitle?.runs?.[0]?.text ?? runsText(overlay.subtitle).split(" • ")[0];
    rememberVideo(current, runsText(overlay.title), channel, 1);
  }
  for (const key in value) {
    // A player response's bulk (formats, storyboards, tracking) names no video.
    if (key === "streamingData" || key === "storyboards" || key === "playbackTracking") continue;
    const v = value[key];
    if (v && typeof v === "object") learnVideos(v, depth + 1, current);
  }
}

// An answer the page read: only YouTube's API answers (they carry a responseContext; a Short's
// reel_item_watch may carry its playerResponse alone).
function learnAnswer(data) {
  try {
    if (!data || typeof data !== "object" || !("responseContext" in data || "playerResponse" in data)) return;
    learnVideos(data, 0, data.currentVideoEndpoint?.watchEndpoint?.videoId);
  } catch (e) {
    console.log(`CB2 now playing: ${e}`);
  }
}

// What YouTube's answers said about [id], or null.
function answeredVideo(id) {
  return (id && youTubeVideos.get(id)) || null;
}

if (youtube) {
  const parse = JSON.parse;
  JSON.parse = function (...args) {
    const data = parse.apply(this, args);
    // Only text that can name a video is looked through (the page parses a lot of other JSON).
    if (typeof args[0] === "string" && /"(videoDetails|playerOverlayVideoDetailsRenderer)"/.test(args[0])) learnAnswer(data);
    return data;
  };
  if (typeof Response !== "undefined") {
    const json = Response.prototype.json;
    Response.prototype.json = async function (...args) {
      const data = await json.apply(this, args);
      learnAnswer(data);
      return data;
    };
  }
  if (typeof XMLHttpRequest !== "undefined") {
    const send = XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.send = function (...args) {
      this.addEventListener("load", () => {
        try {
          if (this.responseType === "json") learnAnswer(this.response);
        } catch (e) {}
      });
      return send.apply(this, args);
    };
  }
}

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

// The TV interface's own elements that may hold a player API, should the players above say nothing
// (guesses at its names, to be checked against a real page): the element, or a player it keeps.
const TV_PLAYERS = "ytlr-player, ytlr-watch-page, ytlr-shorts-page, ytlr-player-container, #player";

function tvPlayerData() {
  for (const el of document.querySelectorAll(TV_PLAYERS)) {
    for (const candidate of [el, el.player, el.playerApi, el.api]) {
      if (!candidate || typeof candidate !== "object") continue;
      const data = youTubeData(candidate);
      if (data.id || data.title) return data;
    }
  }
  return { id: "", title: "", author: "" };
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

// YouTube TV's watch page (youtube.com/tv, the "ytlr" interface) keeps the playing video's title and
// channel in its metadata tray, also while the controls (and so the tray) are hidden. Seen on the
// onn 4K Pro, 2026-11-30: the player's getVideoData() and player response carry the video id but an
// empty title and author there, so this tray is the only place that knows them.
const TV_TITLE = "ytlr-video-title-tray yt-formatted-string";
const TV_CHANNEL = "ytlr-video-metadata-line yt-formatted-string";

function tvWatchText(selector) {
  let el = null;
  try {
    el = document.querySelector(selector);
  } catch (e) {
    return ""; // a document that can't read the selector (the page tests' small DOM)
  }
  if (!el || el.closest("[class*='tile'], ytlr-tile-renderer")) return "";
  const text = String(el.textContent || "").replace(/[\s‎‏]+/g, " ").trim();
  return text.length <= 300 ? text : "";
}

function screenText(selector) {
  for (const el of document.querySelectorAll(selector)) {
    if (el.closest("[class*='tile'], ytlr-tile-renderer")) continue;
    const text = String(el.textContent || "").replace(/\s+/g, " ").trim();
    if (text && text.length <= 300 && shown(el)) return text;
  }
  return "";
}

// What YouTube's player plays: its player, video id, title and channel ("" where unknown). The title
// and channel for the id are YouTube's answers' where the page has read them (see "YouTube's
// answers"), else the player's, else the screen's.
function youTube(m) {
  const player = youTubePlayer(m);
  let data = youTubeData(player);
  if (!data.id && !data.title) data = tvPlayerData();
  const id = data.id || addressVideoId() || "";
  const answered = answeredVideo(id);
  if (answered) return { player, id, title: answered.title, author: answered.author || data.author };
  return {
    player,
    id,
    title: data.title || tvWatchText(TV_TITLE) || screenText(SCREEN_TITLE),
    author: data.author || tvWatchText(TV_CHANNEL) || screenText(SCREEN_CHANNEL),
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

// The launcher's Continue watching, on a YouTube screen that is open already (ServiceActivity.openTitle):
// the video opens inside the page that is there, as its own links do. Loading the page again would
// start YouTube over at its account screen. False where the page has no command resolver yet.
if (youtube) {
  window.__cb2OpenVideo = (id) => {
    const resolver = commandResolver();
    if (!resolver || !VIDEO_ID.test(String(id))) return false;
    try {
      resolver.resolveCommand({ watchEndpoint: { videoId: String(id) } });
      return true;
    } catch (e) {
      return false;
    }
  };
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

// Pluto TV's TV app (app-lgwebos.pluto.tv) has no such store. Its live guide marks the tile of the
// channel playing (data-testid "epg-tile-playing-indicator", seen on the Google TV emulator,
// 2026-12): that tile's title, its row's channel logo (whose alt is the channel's name) and its
// thumbnail (Pluto's image service: the width in the address is raised for a sharper picture) name
// what plays. The guide hides in full-screen live TV, so what it last said is kept for the video it
// was seen with (its source), and dropped once another source plays.
const plutoTv = /(^|\.)pluto\.tv$/.test(location.hostname);
let plutoLive = null; // { src, title, artist, artwork }

function plutoGuide(m) {
  if (!plutoTv) return null;
  const tile = document.querySelector('[data-testid="epg-tile-playing-indicator"]')?.closest('[data-testid="epg-tile"]');
  const title = tile?.querySelector('[data-testid="epg-tile-title"]')?.textContent?.trim();
  if (title) {
    const logo = tile.closest('[data-testid="epg-channel-row-container"]')?.querySelector('[data-testid*="-channel-logo-image"]');
    const thumbnail = tile.querySelector('[data-testid="epg-tile-thumbnail"] img:not([data-testid])')?.getAttribute("src");
    plutoLive = {
      src: m.currentSrc,
      title,
      artist: logo?.getAttribute("alt") || "",
      artwork: thumbnail ? thumbnail.replace(/\/w\d+-q(\d+)\//, "/w640-q$1/") : logo?.getAttribute("src"),
    };
  }
  return plutoLive?.src === m.currentSrc ? plutoLive : null;
}

// Tubi's TV app (ott-firetv-hyb.tubitv.com) plays a title at /ott/player/<id>, and keeps what it
// knows about each title in its Redux store (video.byId[<id>]: title, series_id, pictures; seen on
// the Google TV emulator, 2026-12). The page has no title or media session of its own. The store is
// found once, through React's fiber of any element, from the Provider that holds it.
const tubiTv = /(^|\.)tubitv\.com$/.test(location.hostname);
let tubiStore = null;

function findTubiStore() {
  if (tubiStore) return tubiStore;
  for (const el of document.querySelectorAll("#app *")) {
    const key = Object.keys(el).find((k) => k.startsWith("__reactFiber"));
    if (!key) continue;
    for (let fiber = el[key]; fiber; fiber = fiber.return) {
      const store = fiber.memoizedProps?.store;
      if (typeof store?.getState === "function") return (tubiStore = store);
    }
    return null;
  }
  return null;
}

function tubiTitle() {
  if (!tubiTv) return null;
  const id = /^\/ott\/player\/(\d+)/.exec(location.pathname)?.[1];
  if (!id) return null;
  const byId = findTubiStore()?.getState?.()?.video?.byId;
  const item = byId?.[id];
  if (!item?.title) return null;
  const series = item.series_id ? byId[item.series_id] || byId[`0${item.series_id}`] : null;
  const pictures = [item.thumbnails, item.landscape_images, item.hero_images, item.posterarts];
  return { title: item.title, artist: series?.title || "", artwork: pictures.map((p) => p?.[0]).find(Boolean) };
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
  return String(title || "").replace(/ [-|] YouTube$/, "").replace(/^Prime Video: /, "").trim();
}

// What opens what plays again, for the launcher's Continue watching (ContinueWatching.kt): the
// service's own id for the title, and the address of the service's page that opens it. Only for
// services whose pages have addresses of their own: YouTube (the TV interface opens a video from
// ?v=), Tubi (its player page, /ott/player/<id>) and Prime Video (the title's page, /detail/<asin>;
// the player is drawn over it, so the address stays; ?autoplay=1 makes it play at once). Pluto TV's and Paramount+'s TV pages never
// change their address, so nothing there can be opened again: no item, nothing listed. A Short
// loops and has no place to come back to.
function reopen(yt) {
  if (youtube) {
    if (!yt?.id || /\/shorts\//.test(location.hash + location.pathname)) return null;
    return { item: yt.id, link: `https://www.youtube.com/tv?v=${encodeURIComponent(yt.id)}` };
  }
  if (/(^|\.)tubitv\.com$/.test(location.hostname)) {
    const tubi = /^\/ott\/player\/(\d+)/.exec(location.pathname);
    return tubi ? { item: tubi[1], link: `${location.origin}/ott/player/${tubi[1]}` } : null;
  }
  if (/(^|\.)primevideo\.com$/.test(location.hostname)) {
    const prime = /^\/(?:[\w-]+\/)?detail\/([A-Za-z0-9]{8,})/.exec(location.pathname);
    return prime ? { item: prime[1], link: `${location.origin}/detail/${prime[1]}?autoplay=1` } : null;
  }
  return null;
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
  const store = meta || yt ? null : pluto() || plutoGuide(m) || tubiTitle();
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
    // A video (not sound alone), and its size: whether Home can take it into picture-in-picture, and
    // the small window's shape (ServicePip).
    video: m instanceof HTMLVideoElement,
    width: m.videoWidth || 0,
    height: m.videoHeight || 0,
    ...reopen(yt),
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
      window.__cb2AskedToPause = Date.now(); // picture-only.js: this pause is the user's, not the page's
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
