// Paramount+ mod paramount.tvPlayer (TVs with hardware Widevine, while paramount.ads is on): hands
// movies and episodes to the app's own player (NativePlayerActivity, with ParamountSource) instead
// of the TV web app's (see ParamountNative.kt).
//
// The TV app plays a title by asking for its licence token (irdeto-control/session-token.json, an
// XMLHttpRequest that paramount.js points at the Android TV API). That request is held here, and the
// app is told what to play over cb2Paramount: the title's id, its details (name, series, season,
// episode, show, picture: from the TV app's own catalogue answers, videos/item.json, the show's episode
// lists and its dynamicplay answer), where Paramount+ would start it (its "continue watching" time:
// mediaTime in content/playability.json, medTime in dynamicplay; the page keeps these answers a
// while and doesn't always ask again before playing) and whether "Start over" was chosen. The page
// keeps its loading screen meanwhile. The app answers when its player closes:
// - "done": the title was watched in the app's player; the held request fails, and the page's
//   player closes on its error dialog, whose OK is pressed from here (see closePagePlayer).
// - "page": the app's player couldn't play it (or no better than the page here); the held request
//   goes ahead and the page plays it as it always did (from "position", seconds, if the app's
//   player had got that far), its ad breaks cut by paramount-ads.js.
// - "released": the app's player went on in picture-in-picture and the app showed the page again;
//   the loading screen closes as for "done".
// Live TV (an item marked isLive, or a token asked for a title the page didn't describe) is left
// to the page, as are trailers and clips.

const API = /\/apps-api\//;
const PLAYABILITY = /\/content\/playability\.json\?/;
const TOKEN = /\/irdeto-control\/session-token\.json\?/;
const ID = /^[A-Za-z0-9_-]{8,64}$/;
// "Start over" counts for a token request this soon after it was chosen.
const RESTART_WINDOW_MS = 20000;

const titles = new Map(); // id -> the catalogue fields the app needs
const starts = new Map(); // id -> Paramount+'s "continue watching" time (s)
let held = null; // { id, requests: [{ go, fail }], timer }

function channel() {
  return typeof cb2Paramount !== 'undefined' ? cb2Paramount : null;
}

function param(url, name) {
  try {
    return new URL(url, location.href).searchParams.get(name);
  } catch (e) {
    return null;
  }
}

const text = (v) => (typeof v === 'string' || typeof v === 'number') && `${v}` !== '' && `${v}` !== 'null' ? `${v}` : undefined;

// A catalogue item's picture (https), for the app's media session (a launcher's "Now playing" card):
// its thumbnail (the apps API's 16:9 still), else another image field the TV apps' answers use (a
// string, an object with a url or path, or a list of those, a 16:9 one first).
const PICTURE_KEYS = ['thumbnail', 'thumbnailUrl', 'videoThumbnailUrl', 'screenshot16_9', 'featuredImage', 'covers', 'image', 'images'];

function pictureUrl(v, depth) {
  if (!v || depth > 3) return undefined;
  if (typeof v === 'string') return /^https:\/\/\S+$/.test(v) && v.length < 2000 ? v : undefined;
  if (Array.isArray(v)) {
    const wide = v.filter((i) => i && /16:9|16x9|landscape/i.test(`${i.aspectRatio || i.type || i.name || ''}`));
    for (const i of [...wide, ...v]) {
      const url = pictureUrl(i, depth + 1);
      if (url) return url;
    }
    return undefined;
  }
  if (typeof v === 'object') return pictureUrl(v.url || v.path || v.src, depth + 1) || picture(v, depth + 1);
  return undefined;
}

function picture(value, depth = 0) {
  for (const key of PICTURE_KEYS) {
    const url = pictureUrl(value[key], depth);
    if (url) return url;
  }
  return undefined;
}

/**
 * Notes the titles in a catalogue answer: any object with a contentId and what describes a video
 * (its type, or whether it is a full episode or live), and the "continue watching" times next to
 * them (dynamicplay's medTime beside its model).
 */
function learn(value, depth) {
  if (!value || typeof value !== 'object' || depth > 12) return;
  if (Array.isArray(value)) {
    for (const item of value) learn(item, depth + 1);
    return;
  }
  const id = typeof value.contentId === 'string' && ID.test(value.contentId) ? value.contentId : null;
  if (id && ('mediaType' in value || 'fullEpisode' in value || 'isLive' in value)) {
    const known = titles.get(id) || {};
    const fresh = {
      name: text(value.label) || text(value.episodeTitle) || text(value.title),
      series: text(value.seriesTitle),
      season: text(value.seasonNum),
      episode: text(value.episodeNum),
      showId: text(value.cbsShowId) || text(value.showId),
      fullEpisode: typeof value.fullEpisode === 'boolean' ? value.fullEpisode : undefined,
      mediaType: text(value.mediaType),
      live: typeof value.isLive === 'boolean' ? value.isLive : undefined,
      artwork: picture(value),
    };
    for (const [key, v] of Object.entries(fresh)) if (v !== undefined) known[key] = v;
    titles.delete(id);
    titles.set(id, known);
    if (titles.size > 2000) titles.delete(titles.keys().next().value);
  }
  // dynamicplay: { medTime, model: { contentId, ... } }
  if (typeof value.medTime === 'number' && value.model && typeof value.model.contentId === 'string') {
    starts.set(value.model.contentId, value.medTime);
  }
  for (const key in value) {
    const v = value[key];
    if (v && typeof v === 'object') learn(v, depth + 1);
  }
}

/** Reads what the app needs from the page's own answers. */
function observe(url, answer) {
  try {
    if (typeof answer !== 'string' || !API.test(url) || !(answer[0] === '{' || answer[0] === '[')) return;
    if (answer.length > 3000000) return;
    const json = JSON.parse(answer);
    if (PLAYABILITY.test(url)) {
      const id = param(url, 'contentId') || json.contentId;
      if (id && typeof json.mediaTime === 'number') starts.set(id, json.mediaTime);
      return;
    }
    learn(json, 0);
  } catch (e) {
    console.log(`CB2 paramount-tv-native: ${e}`);
  }
}

/** True for a movie or an episode (not live TV, a trailer or a clip). */
function onDemand(title) {
  if (!title || title.live) return false;
  return title.fullEpisode === true || /^(movie|full episode)$/i.test(title.mediaType || '');
}

/** True if this token request is for a movie or episode. */
function handOver(url) {
  if (!TOKEN.test(url) || !channel()) return false;
  const id = param(url, 'contentId');
  if (!id || Date.now() - (pagePlays.get(id) || 0) < PAGE_PLAYS_MS) return false;
  return onDemand(titles.get(id));
}

// Titles the app's player gave back to the page, and how long the page keeps them.
const pagePlays = new Map(); // id -> ms
const PAGE_PLAYS_MS = 10 * 60000;

/** Holds a token request until the app says what to do: [request].go makes it, .fail fails it. */
function hold(url, request) {
  const id = param(url, 'contentId');
  if (held && held.id === id) {
    held.requests.push(request);
    console.log('CB2 paramount-tv-native: holding a repeat request');
    return;
  }
  // Another title while one is held (shouldn't happen: the page waits): the old one fails.
  if (held) for (const old of held.requests) old.fail();
  // The page's start timeout is paused while the app's player has the title (see answer).
  const timer = pauseLoadingTimer();
  if (!timer) console.log('CB2 paramount-tv-native: the page\'s start timeout wasn\'t found');
  held = { id, requests: [request], timer };
  offer(id);
}

/** Tells the app to play [id] (the held request's title). */
function offer(id) {
  const title = titles.get(id) || {};
  const restart = Date.now() - restartAt < RESTART_WINDOW_MS;
  const start = starts.has(id) ? starts.get(id) : null;
  console.log(`CB2 paramount-tv-native: handing ${id} to the app (start ${start}${restart ? ', start over' : ''})`);
  channel().postMessage(JSON.stringify({ type: 'title', contentId: id, start, restart, title }));
}

// "Start over" (the round arrow beside Resume) chosen with OK: the title starts from the beginning.
// The page draws its own focus: the focused button has a Button_hasFocus class (as on Pluto's TV
// app, which shares its platform).
let restartAt = 0;
window.addEventListener('keydown', (event) => {
  if (event.keyCode !== 13) return;
  const focused = document.querySelector('[class*="Button_hasFocus"]');
  const testId = focused && focused.getAttribute('data-testid');
  if (testId === 'restart-button' || (focused && /restart/i.test(focused.className))) restartAt = Date.now();
}, true);

/** The app's answer (see the top). */
function answer(message) {
  let reply;
  try {
    reply = JSON.parse(message);
  } catch (e) {
    return;
  }
  const current = held;
  held = null;
  if (!current) return;
  console.log(`CB2 paramount-tv-native: app says ${reply.go}`);
  if (reply.go !== 'page') return closePagePlayer(current);
  // The page plays it: its next token requests for it (a retry, say) aren't handed over a while.
  pagePlays.set(current.id, Date.now());
  if (reply.position > 0) seekWhenPlaying(reply.position);
  // The page's start timeout runs again, from the start: the page plays the title.
  if (current.timer) current.timer.id = pageSetTimeout(current.timer.run, current.timer.delay);
  for (const request of current.requests) request.go();
}

/**
 * The title was played in the app's player: the page's player, still waiting for the held token,
 * closes. Neither Back nor a failed token request closes it: it waits on its start timeout
 * (WithLoading, 60 s) and then shows its error dialog ("Something went wrong. Please try again
 * later."), whose OK goes back to the title's page. So that timeout runs now, the held requests
 * fail (no request is made), and the dialog's OK is pressed from here as it shows (a key the app
 * sends the WebView as the page shows again doesn't reach it): the user lands on the title's page,
 * where they chose it. Should the timeout not have been found (a new version of the page), it was
 * left running, and the dialog is waited for until the page gives up by itself.
 */
function closePagePlayer(current) {
  for (const request of current.requests) request.fail();
  if (current.timer) {
    try { current.timer.run(); } catch (e) { console.log(`CB2 paramount-tv-native: ${e}`); }
  }
  const until = Date.now() + (current.timer ? ERROR_WATCH_MS : LOADING_TIMEOUT_MS + ERROR_WATCH_MS);
  let presses = 0;
  const look = () => {
    const dialog = errorDialog();
    if (dialog && document.visibilityState === 'visible' && document.hasFocus()) {
      if (presses++ >= 3) return;
      console.log('CB2 paramount-tv-native: closing the page\'s player');
      const target = document.activeElement && dialog.contains(document.activeElement) ? document.activeElement : dialog;
      for (const type of ['keydown', 'keyup']) {
        target.dispatchEvent(new KeyboardEvent(type, { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true }));
      }
      setTimeout(look, 700); // pressed again should it still be there
      return;
    }
    if (Date.now() < until) setTimeout(look, 150);
  };
  setTimeout(look, 150);
}

// The page's error dialog (a React modal), and how long it is looked for after the app's player closed.
const ERROR_TEXT = /Something went wrong/i;
const ERROR_WATCH_MS = 15000;

// The page's start timeout: a 60 s timer it sets as its player starts loading a title, just before
// asking for the token (its code logs "WithLoading timeout expired. Canceling last action...").
// Left running while the app's player has the title, it would fire as the page shows again (its
// timers don't run while it is hidden) and end the page's player on its error dialog, even when
// the page is to play the title. The page's long timers are noted as they are set (this script
// runs before the page's own), so the one for the held title can be paused.
const LOADING_TIMEOUT = /WithLoading timeout/;
const LOADING_TIMEOUT_MS = 60000;
const pageSetTimeout = window.setTimeout;
const pageClearTimeout = window.clearTimeout;
// The last one set: { pageId (the id the page has), id (the timer running now), run, delay, at, done }.
let loadingTimer = null;
window.setTimeout = function (fn, delay) {
  if (typeof fn !== 'function' || !(delay >= 30000)) return pageSetTimeout.apply(this, arguments);
  let source = '';
  try { source = Function.prototype.toString.call(fn); } catch (e) {}
  if (!LOADING_TIMEOUT.test(source)) return pageSetTimeout.apply(this, arguments);
  const args = [].slice.call(arguments, 2);
  const timer = { delay, at: Date.now(), done: false };
  timer.run = () => {
    if (timer.done) return;
    timer.done = true;
    pageClearTimeout(timer.id);
    fn.apply(window, args);
  };
  timer.id = timer.pageId = pageSetTimeout(timer.run, delay);
  loadingTimer = timer;
  return timer.pageId;
};
// The page clears it once its player has started (or closed): then it is done, wherever it runs now.
window.clearTimeout = function (id) {
  const timer = loadingTimer;
  if (timer && id !== undefined && id === timer.pageId) {
    timer.done = true;
    pageClearTimeout(timer.id);
  }
  return pageClearTimeout.apply(this, arguments);
};

/** Pauses the start timeout set for the title being asked for now, and returns it (or null). */
function pauseLoadingTimer() {
  const timer = loadingTimer;
  if (!timer || timer.done || Date.now() - timer.at > 10000) return null;
  pageClearTimeout(timer.id);
  return timer;
}

function errorDialog() {
  for (const dialog of document.querySelectorAll('.ReactModal__Content, [role="dialog"]')) {
    if (ERROR_TEXT.test(dialog.textContent || '')) return dialog;
  }
  return null;
}

/** Once the page's player starts, moves it to [seconds] (where the app's player stopped). */
function seekWhenPlaying(seconds) {
  const until = Date.now() + 60000;
  const onPlaying = (event) => {
    const video = event.target;
    if (!(video instanceof HTMLVideoElement)) return;
    document.removeEventListener('playing', onPlaying, true);
    if (Date.now() < until && Number.isFinite(video.duration) && seconds < video.duration) video.currentTime = seconds;
  };
  document.addEventListener('playing', onPlaying, true);
}

// The page's requests: XMLHttpRequest (the token, and most catalogue requests) and fetch.
const proto = XMLHttpRequest.prototype;
const open = proto.open;
const send = proto.send;
proto.open = function (method, url) {
  this.__cb2Url = typeof url === 'string' ? url : `${url}`;
  return open.apply(this, arguments);
};
/** The page's apps API answers that are read (never the token's). */
function catalogue(url) {
  return API.test(url) && !TOKEN.test(url) && !/irdeto-control/.test(url);
}

// A held request that is to fail: sent to an http: address, which the (https:) page blocks before
// any connection is made, so the page sees an ordinary network error.
const NOWHERE = 'http://cb2.invalid/';

proto.send = function () {
  const url = this.__cb2Url;
  if (url && handOver(url)) {
    const xhr = this;
    const args = arguments;
    hold(url, {
      go: () => send.apply(xhr, args),
      fail: () => { open.call(xhr, 'GET', NOWHERE); send.call(xhr); },
    });
    return undefined;
  }
  if (url && catalogue(url)) {
    this.addEventListener('load', () => {
      if (this.status !== 200) return;
      let text;
      try {
        text = this.responseType === '' || this.responseType === 'text' ? this.responseText
          : this.responseType === 'json' ? JSON.stringify(this.response) : undefined;
      } catch (e) {}
      if (text !== undefined) observe(url, text);
    });
  }
  return send.apply(this, arguments);
};

const pageFetch = window.fetch;
window.fetch = function (input) {
  const url = typeof input === 'string' ? input : (input && input.url) || `${input}`;
  const result = pageFetch.apply(this, arguments);
  if (catalogue(url)) {
    result.then((response) => {
      if (response.ok) response.clone().text().then((text) => observe(url, text), () => {});
    }, () => {});
  }
  return result;
};

if (channel()) channel().addEventListener('message', (event) => answer(event.data));
