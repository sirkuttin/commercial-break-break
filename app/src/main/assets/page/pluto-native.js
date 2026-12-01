// Pluto TV mod pluto.nativePlayer (TVs with hardware Widevine only): hands on-demand titles to the
// app's own HD player (NativePlayerActivity, with PlutoSource) instead of the page's.
//
// The page plays a movie or episode by asking streaming-url.json for its stream. That request is held
// here, and the app is told what to play over cb2Pluto: the title's id, where Pluto would start it
// (its "keep watching" time, from the playability.json answer the page gets just before), its name
// and picture (from the page's own catalogue answers), its show (for the next episode), and the page's session
// start request (address and body), which the app repeats to start an HD session of its own.
// The page keeps its loading screen meanwhile. The app answers when its player closes:
// - "done": the title was watched natively; Back (see pressBack) closes the loading screen and the
//   held request is left unanswered until the title is played again (see answer and replay).
// - "page": the native player couldn't play it; the held request goes ahead and the page plays it
//   as it always did (from "position", seconds, if the native player had got that far).
// - "released": the native player went on in picture-in-picture and the app showed the page
//   again; the loading screen closes as for "done".
// Live channels (contentType=channel) are left to the page.

const API = /\/apps-api\//;
const START = /\/platform\/start\.json/;
const STREAM = /\/apps-api\/v[\d.]+\/[^/]+\/streaming-url\.json\?/;
const PLAYABILITY = /\/content\/playability\.json\?/;
const NEXT_ITEM = /\/video\/autoplay\/next-item\.json\?/;
const ID = /^[0-9a-f]{24}$/;
// The page's player screen while it waits for the held stream (its CSS module class names).
const LOADING = '[class*="LoadingSpinner_spinner"], [class*="LoadingOverlay_overlay"]';
// The page asks whether a title may play just before playing it; a stream request without one
// (a preview, say) is left alone.
const PLAY_WINDOW_MS = 20000;

let pageStart = null; // { url, body } of the page's session start
const titles = new Map(); // id -> { name, series, season, episode, showId, artwork }
const playable = new Map(); // id -> { at: ms, start: seconds or null }
let held = null; // { id, requests: [{ go, drop }] }
let parked = null; // { id, requests, at: ms }: held requests of a title the app played, unanswered (see answer)
// Pluto's player asks whether the parked title may play again by itself, a few seconds after its
// loading screen closed; only a later ask is the user playing it again (see replay).
const PARKED_QUIET_MS = 8000;
// After the page asks whether the parked title may play, how long to wait for a new stream request
// before taking it that the page waits on the parked one (see replay).
const REPLAY_MS = 1500;
// Pluto's error page after a long session (see watchForError), and how long it is looked for.
const ERROR_TEXT = /Something went wrong/i;
const ERROR_WATCH_MS = 15000;

// The page's start timeout: Pluto's TV app is Paramount+'s platform (see paramount-tv-native.js),
// whose player sets a 60 s timer as it starts loading a title, just before asking for its stream
// (its code logs "WithLoading timeout expired. Canceling last action..."), and shows "Something went
// wrong. Please try again later." when it fires. Left running while the app's player has the
// title, it fired as the page showed again (its timers barely run while it is hidden): after a
// movie of some minutes, Back from the app's player landed on that error (issue #5). The page's
// long timers are noted as they are set (this script runs before the page's own), so the one for
// the held title can be paused while the app plays it.
const LOADING_TIMEOUT = /WithLoading timeout/;
const pageSetTimeout = window.setTimeout;
const pageClearTimeout = window.clearTimeout;
// The last one set: { pageId (the id the page has), id (the timer running now), run, delay, at, done }.
let loadingTimer = null;
window.setTimeout = function (fn, delay) {
  if (typeof fn !== 'function' || !(delay >= 10000)) return pageSetTimeout.apply(this, arguments);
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
  // Set again (the page's loading screen re-renders) while the app's player has the title: paused too.
  if (held && held.timer) {
    pageClearTimeout(timer.id);
    held.timer = timer;
  }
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

/** The page plays the title after all: its start timeout runs again, from the start. */
function resumeLoadingTimer(timer) {
  if (timer && !timer.done) timer.id = pageSetTimeout(timer.run, timer.delay);
}

function channel() {
  return typeof cb2Pluto !== 'undefined' ? cb2Pluto : null;
}

function param(url, name) {
  try {
    return new URL(url, location.href).searchParams.get(name);
  } catch (e) {
    return null;
  }
}

// A catalogue item's picture (https), for the app's media session (a launcher's "Now playing" card):
// its thumbnail (the TV app's apps API, shared with Paramount+), else another image field Pluto's
// answers use (featuredImage, screenshot16_9 or covers: a string, an object with a url or path, or a
// list of those, a 16:9 one first).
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

/** Notes names, series, season and episode numbers and pictures of titles in a catalogue answer. */
function learn(value, depth) {
  if (!value || typeof value !== 'object' || depth > 12) return;
  if (Array.isArray(value)) {
    for (const item of value) learn(item, depth + 1);
    return;
  }
  const id = [value.contentId, value._id, value.content_id, value.id].find((v) => typeof v === 'string' && ID.test(v));
  if (id) {
    const known = titles.get(id) || {};
    const text = (v) => (typeof v === 'string' || typeof v === 'number') && `${v}` !== '' ? `${v}` : undefined;
    const series = value.series && typeof value.series === 'object' ? value.series.name : value.seriesTitle;
    const fresh = {
      name: text(value.name) || text(value.title) || text(value.label),
      series: text(series),
      season: text(value.season) || text(value.seasonNum),
      episode: text(value.number) || text(value.episodeNum) || text(value.episode),
      showId: text(value.showId),
      artwork: picture(value),
    };
    for (const [key, v] of Object.entries(fresh)) if (v !== undefined && known[key] === undefined) known[key] = v;
    titles.set(id, known);
    if (titles.size > 3000) titles.delete(titles.keys().next().value);
  }
  for (const key in value) {
    const v = value[key];
    if (v && typeof v === 'object') learn(v, depth + 1);
  }
}

/** Reads what the app needs from the page's own requests and their answers. */
function observe(url, body, answer) {
  try {
    if (START.test(url) && typeof body === 'string') pageStart = { url: new URL(url, location.href).href, body };
    if (typeof answer !== 'string' || !API.test(url)) return;
    if (PLAYABILITY.test(url)) {
      const json = JSON.parse(answer);
      const id = param(url, 'contentId');
      if (id) playable.set(id, { at: Date.now(), start: typeof json.mediaTime === 'number' ? json.mediaTime : null });
      if (id && parked && parked.id === id) {
        if (Date.now() - parked.at < PARKED_QUIET_MS && !userAgain()) console.log('CB2 pluto-native: Pluto\'s player asks again by itself; ignored');
        else setTimeout(() => replay(id), REPLAY_MS);
      }
      return;
    }
    if (NEXT_ITEM.test(url)) {
      const id = param(url, 'contentId');
      const show = param(url, 'showId');
      if (id && show && show !== '-1' && param(url, 'contentType') === 'show') {
        const known = titles.get(id) || {};
        known.showId = show;
        titles.set(id, known);
      }
    }
    if (answer.length < 3000000 && (answer[0] === '{' || answer[0] === '[')) learnLater(answer);
  } catch (e) {
    console.log(`CB2 pluto-native: ${e}`);
  }
}

// Catalogue answers are read for names when the page is idle, one at a time, not as they arrive:
// parsing and walking every apps API answer at once (the page's own handlers wait behind it) can
// hold the main thread while the user moves through Pluto's screens. A title's name is only needed
// when it is handed over, which first reads whatever is still waiting.
const unread = [];
let readScheduled = false;
function learnLater(answer) {
  unread.push(answer);
  if (unread.length > 50) unread.shift();
  scheduleRead();
}

function scheduleRead() {
  if (readScheduled || unread.length === 0) return;
  readScheduled = true;
  const run = () => {
    readScheduled = false;
    learnOne();
    scheduleRead();
  };
  if (typeof requestIdleCallback === 'function') requestIdleCallback(run, { timeout: 3000 });
  else setTimeout(run, 1000);
}

function learnOne() {
  const answer = unread.shift();
  if (answer === undefined) return;
  try {
    learn(JSON.parse(answer), 0);
  } catch (e) {
    console.log(`CB2 pluto-native: ${e}`);
  }
}

function learnUnread() {
  while (unread.length) learnOne();
}

/** True if this is Pluto's player asking again by itself for the title just parked (see answer). */
function retry(url) {
  return !!parked && STREAM.test(url) && param(url, 'contentId') === parked.id && Date.now() - parked.at < PARKED_QUIET_MS && !userAgain();
}

/**
 * True if the user pressed OK since the parked title was handed back: Play pressed again within
 * seconds of backing out of the app's player (still "Starting in HD…") was taken for Pluto's own
 * retry, ignored, and left a black loading page for 20 s and more (QA, the onn, 2026-12-01).
 */
function userAgain() {
  return !!parked && okAt > parked.at;
}

/** True if this stream request is a movie or episode the page is about to play. */
function handOver(url) {
  if (!STREAM.test(url) || param(url, 'contentType') !== 'vod' || !channel() || !pageStart) return false;
  const id = param(url, 'contentId');
  const play = id && playable.get(id);
  return !!play && Date.now() - play.at < PLAY_WINDOW_MS;
}

/** Holds a stream request until the app says what to do: [request].go makes it, .drop cancels it. */
function hold(url, request) {
  const id = param(url, 'contentId');
  if (held && held.id === id) {
    held.requests.push(request);
    console.log('CB2 pluto-native: holding a repeat request');
    return;
  }
  held = { id, requests: [request], timer: pauseLoadingTimer() };
  // A new request for the parked title: the page didn't wait on the old one, which stays unanswered.
  if (parked && parked.id === id) parked = null;
  offer(id);
}

/**
 * The page asked to play the parked title again (its playability.json) and, rather than asking for
 * its stream anew, waits on the parked request: the app plays it again, with the parked requests
 * held as a new request would be.
 */
function replay(id) {
  if (!parked || parked.id !== id || held || !channel() || !pageStart) return;
  if (!playable.has(id) || Date.now() - playable.get(id).at > PLAY_WINDOW_MS) return;
  held = { id, requests: parked.requests, timer: pauseLoadingTimer() };
  parked = null;
  console.log('CB2 pluto-native: the page waits on the request it made last time');
  offer(id);
}

/** Tells the app to play [id] (the held request's title). */
function offer(id) {
  learnUnread();
  const title = titles.get(id) || {};
  // "Start over" chosen: from the beginning, whatever Pluto or the app remembered.
  const restart = Date.now() - restartAt < PLAY_WINDOW_MS;
  const start = playable.get(id).start; // Pluto's own place, kept for later visits
  const timeout = held && held.timer ? '' : ', start timeout not found';
  console.log(`CB2 pluto-native: handing ${id} to the app (start ${start}${restart ? ', start over' : ''}${timeout})`);
  channel().postMessage(JSON.stringify({
    type: 'play', contentId: id, start, restart, title, startUrl: pageStart.url, startBody: pageStart.body,
  }));
}

// When OK is pressed on a title page's "Start over" button (the page draws its own focus: the
// focused button has a Button_hasFocus class), the title starts from the beginning.
let restartAt = 0;
// The user's last OK (a real key, not one sent from here): a parked title asked for again after it
// is the user playing it again, however soon after the last hand-over (see userAgain).
let okAt = 0;
window.addEventListener('keydown', (event) => {
  if (event.keyCode !== 13) return;
  if (event.isTrusted) okAt = Date.now();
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
  console.log(`CB2 pluto-native: app says ${reply.go}`);
  if (reply.go !== 'page') {
    // The held request is left unanswered (parked) and Back closes the loading screen. Answered
    // (cancelled, up to 0.8), Pluto's player went on to load the title by itself behind the title's
    // page: it played there out of sight (moving Pluto's keep-watching place) and, after a long
    // session, ended on "Something went wrong". Pluto's player asks again by itself a few seconds
    // later, which is ignored; when the user plays the title again, the page waits on the parked
    // request, which is handed to the app once more (see replay).
    parked = { id: current.id, requests: current.requests, at: Date.now() };
    pressBack();
    return watchForError();
  }
  if (parked && parked.id === current.id) parked = null;
  playable.delete(current.id); // its next request isn't handed over again
  resumeLoadingTimer(current.timer);
  if (reply.position > 0) seekWhenPlaying(reply.position);
  for (const request of current.requests) request.go();
}

/**
 * Back (Escape, the TV app's Back key): closes the loading screen the page kept while the native
 * player had the title. Sent from here: a key the app sends the WebView as the page shows again
 * doesn't reach it.
 */
function pressBack() {
  // The answer comes as the page shows again, and a key sent in its first moment back does nothing:
  // Back is sent once the page is visible, and again (a second apart, a few times at most) while
  // the loading screen is still there. Once it has gone, no more: another Back would leave the
  // title's page too.
  let waits = 0;
  let presses = 0;
  const press = () => {
    if (document.visibilityState !== 'visible' || !document.hasFocus()) {
      if (++waits < 50) setTimeout(press, 100);
      return;
    }
    const target = document.activeElement || document.body;
    for (const type of ['keydown', 'keyup']) {
      target.dispatchEvent(new KeyboardEvent(type, { key: 'Escape', code: 'Escape', keyCode: 27, which: 27, bubbles: true, cancelable: true }));
    }
    setTimeout(() => { if (document.querySelector(LOADING) && ++presses < 6) press(); }, 1000);
  };
  setTimeout(press, 300);
}

/**
 * The fallback should the start timeout not have been paused (not found in a new version of the
 * page): after a long session Pluto's player gives up on the stream request it waited for as the
 * page shows again, and shows its error page ("Something went wrong. Please try again later."),
 * whose OK starts the title again; Back does nothing there. Pluto's TV app has no address for a
 * title's page, so the page is hidden at once (the error isn't left on screen) and loaded afresh:
 * Pluto opens on its start screen.
 */
function watchForError() {
  const until = Date.now() + ERROR_WATCH_MS;
  const look = () => {
    const text = document.body ? document.body.innerText || '' : '';
    if (ERROR_TEXT.test(text)) {
      console.log('CB2 pluto-native: Pluto gave up waiting for the stream; loading it afresh');
      document.documentElement.style.visibility = 'hidden';
      location.reload();
      return;
    }
    if (Date.now() < until) setTimeout(look, 200);
  };
  setTimeout(look, 200);
}

/** Once the page's player starts, moves it to [seconds] (where the native player stopped). */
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

// fetch: the page's stream requests (and its catalogue answers, read from a copy).
const pageFetch = window.fetch;
window.fetch = function (input, init) {
  const url = typeof input === 'string' ? input : (input && input.url) || `${input}`;
  if (retry(url)) {
    // Parked with the first: left unanswered as well.
    console.log('CB2 pluto-native: the page asks again by itself; left waiting');
    const args = arguments;
    return new Promise((resolve, reject) => parked.requests.push({
      go: () => pageFetch.apply(window, args).then(resolve, reject),
      drop: () => reject(new DOMException('The native player played it', 'AbortError')),
    }));
  }
  if (handOver(url)) {
    const args = arguments;
    return new Promise((resolve, reject) => hold(url, {
      go: () => pageFetch.apply(window, args).then(resolve, reject),
      drop: () => reject(new DOMException('The native player played it', 'AbortError')),
    }));
  }
  const body = init && typeof init.body === 'string' ? init.body : undefined;
  const result = pageFetch.apply(this, arguments);
  if (API.test(url)) {
    result.then((response) => {
      if (response.ok) response.clone().text().then((text) => observe(url, body, text), () => {});
    }, () => {});
  }
  return result;
};

// XMLHttpRequest: the session start and most catalogue requests.
const proto = XMLHttpRequest.prototype;
const open = proto.open;
const send = proto.send;
proto.open = function (method, url) {
  this.__cb2Url = typeof url === 'string' ? url : `${url}`;
  return open.apply(this, arguments);
};
proto.send = function (body) {
  const url = this.__cb2Url;
  if (url && API.test(url)) {
    if (START.test(url)) observe(url, body, undefined);
    this.addEventListener('load', () => {
      if (this.status !== 200) return;
      let text;
      try {
        text = this.responseType === '' || this.responseType === 'text' ? this.responseText
          : this.responseType === 'json' ? JSON.stringify(this.response) : undefined;
      } catch (e) {}
      if (text !== undefined) observe(url, undefined, text);
    });
  }
  return send.apply(this, arguments);
};

if (channel()) channel().addEventListener('message', (event) => answer(event.data));
