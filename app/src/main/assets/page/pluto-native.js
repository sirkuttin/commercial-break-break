// Pluto TV mod pluto.nativePlayer (TVs with hardware Widevine only): hands on-demand titles to the
// app's own HD player (NativePlayerActivity, with PlutoSource) instead of the page's.
//
// The page plays a movie or episode by asking streaming-url.json for its stream. That request is held
// here, and the app is told what to play over cb2Pluto: the title's id, where Pluto would start it
// (its "keep watching" time, from the playability.json answer the page gets just before), its name
// (from the page's own catalogue answers), its show (for the next episode), and the page's session
// start request (address and body), which the app repeats to start an HD session of its own.
// The page keeps its loading screen meanwhile. The app answers when its player closes:
// - "done": the title was watched natively; Back (see pressBack) closes the loading screen.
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
const titles = new Map(); // id -> { name, series, season, episode, showId }
const playable = new Map(); // id -> { at: ms, start: seconds or null }
let held = null; // { id, requests: [{ go, drop }] }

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

/** Notes names, series, season and episode numbers of titles in a catalogue answer. */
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
    if (answer.length < 3000000 && (answer[0] === '{' || answer[0] === '[')) learn(JSON.parse(answer), 0);
  } catch (e) {
    console.log(`CB2 pluto-native: ${e}`);
  }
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
  held = { id, requests: [request] };
  const title = titles.get(id) || {};
  // "Start over" chosen: from the beginning, whatever Pluto or the app remembered.
  const restart = Date.now() - restartAt < PLAY_WINDOW_MS;
  const start = playable.get(id).start; // Pluto's own place, kept for later visits
  console.log(`CB2 pluto-native: handing ${id} to the app (start ${start}${restart ? ', start over' : ''})`);
  channel().postMessage(JSON.stringify({
    type: 'play', contentId: id, start, restart, title, startUrl: pageStart.url, startBody: pageStart.body,
  }));
}

// When OK is pressed on a title page's "Start over" button (the page draws its own focus: the
// focused button has a Button_hasFocus class), the title starts from the beginning.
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
  console.log(`CB2 pluto-native: app says ${reply.go}`);
  // The held request is cancelled once the loading screen has gone: left pending, the page waited
  // on it the next time the same title was played.
  if (reply.go !== 'page') return pressBack(() => current.requests.forEach((request) => request.drop()));
  playable.delete(current.id); // its next request isn't handed over again
  if (reply.position > 0) seekWhenPlaying(reply.position);
  for (const request of current.requests) request.go();
}

/**
 * Back (Escape, the TV app's Back key): closes the loading screen the page kept while the native
 * player had the title. Sent from here: a key the app sends the WebView as the page shows again
 * doesn't reach it.
 */
function pressBack(then) {
  // The answer comes as the page shows again, and a key sent in its first moment back does nothing:
  // Back is sent once the page is visible, and again (a second apart, a few times at most) while
  // the loading screen is still there. Once it has gone, no more: another Back would leave the
  // title's page too.
  let waits = 0;
  let presses = 0;
  const press = () => {
    if (document.visibilityState !== 'visible' || !document.hasFocus()) {
      if (++waits < 50) setTimeout(press, 100); else then();
      return;
    }
    const target = document.activeElement || document.body;
    for (const type of ['keydown', 'keyup']) {
      target.dispatchEvent(new KeyboardEvent(type, { key: 'Escape', code: 'Escape', keyCode: 27, which: 27, bubbles: true, cancelable: true }));
    }
    setTimeout(() => { if (document.querySelector(LOADING) && ++presses < 6) press(); else then(); }, 1000);
  };
  setTimeout(press, 300);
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
