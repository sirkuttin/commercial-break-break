// Prime Video mod primevideo.nativePlayer (TVs with hardware Widevine, off by default while it is
// tried out): hands movies and episodes to the app's own player (NativePlayerActivity, with
// PrimeSource) instead of the website's, which is made for a mouse.
//
// The website's player asks GetVodPlaybackResources (atv-ps.primevideo.com) for a title's playlist:
// its pieces ("Main" items, each a DASH manifest with its start and end in the title; "Remote" items
// between them are ad breaks), and a session token for the licence. The request's body carries the
// title's playback envelope, which the licence request (GetWidevineLicense, same address query)
// needs too. Both are noted here as the page reads them.
//
// The answer doesn't say where to start (the page seeks to Amazon's resume point itself), so the
// page is let start: once the title plays, its video is paused and the app is told over cb2Prime
// what to play and from where. The app answers when its player closes:
// - "done" (with "position", s): the page's video goes to that place, so Amazon's own resume point
//   follows, and its player closes.
// - "page" (with "position", s): the app's player couldn't play it; the page plays on from there.
// - "released": the app's player went on in picture-in-picture: the page's video stays paused.
// A muted video (a title page's preview) is never handed over.

if (window !== window.top) return;

const PRS = /\/playback\/prs\/GetVodPlaybackResources\?/;
const PLAYER = "#dv-web-player";
// How long after the playlist answer the title must start playing for it to be the one handed over.
const ANSWER_FRESH_MS = 120000;
// How long the title plays in the page before it is handed over (the page seeks to its resume point first).
const SETTLE_MS = 1500;

let last = null; // the playlist answer last read: { at, titleId, license, envelope, handoff, mains, full }
let handed = null; // { video, titleId }: the title the app's player has, until it answers

function channel() {
  return typeof cb2Prime !== "undefined" ? cb2Prime : null;
}

function note(url, body, data) {
  const mains = (data?.vodPlaylistedPlaybackUrls?.result?.playbackUrls?.intraTitlePlaylist || [])
    .filter((p) => p?.type === "Main" && Array.isArray(p.urls) && p.urls[0]?.url)
    .map((p) => ({ url: p.urls[0].url, startMs: Number(p.startMs) || 0, endMs: Number(p.endMs) || 0 }));
  const envelope = body?.globalParameters?.playbackEnvelope;
  const handoff = data?.sessionization?.sessionHandoffToken;
  const titleId = new URL(url, location.href).searchParams.get("titleId");
  if (!mains.length || !envelope || !handoff || !titleId) return;
  last = {
    at: Date.now(),
    titleId,
    license: url.replace("/playback/prs/GetVodPlaybackResources", "/playback/drm-vod/GetWidevineLicense"),
    envelope,
    handoff,
    mains,
    full: Number(data.vodPlaylistedPlaybackUrls.result.playbackUrls.fullTitleDurationMs) || 0,
  };
}

if (window.fetch) {
  const original = window.fetch;
  window.fetch = async function (input, init) {
    const url = typeof input === "string" ? input : input?.url || "";
    const response = await original.apply(this, arguments);
    if (PRS.test(url) && response.ok) {
      try {
        const text = typeof init?.body === "string" ? init.body : input instanceof Request ? await input.clone().text() : null;
        note(url, text ? JSON.parse(text) : null, await response.clone().json());
      } catch (e) {
        console.log(`CB2 prime native: ${e}`);
      }
    }
    return response;
  };
}

// The episode line under the player's title ("S1 E8 Pie"), and the title.
function names() {
  const text = (selector) => (document.querySelector(selector)?.textContent || "").replace(/\s+/g, " ").trim();
  const heading = text(".atvwebplayersdk-title-text") || document.title.replace(/^Prime Video: /, "");
  const line = text(".atvwebplayersdk-subtitle-text");
  const episode = /^S(\d+)\s*E(\d+)\s*(.*)$/i.exec(line);
  if (episode) return { name: episode[3] || line, series: heading, season: episode[1], episode: episode[2] };
  return { name: heading, series: null, season: null, episode: null };
}

function handOver(video) {
  const cb2 = channel();
  if (!cb2 || !last || Date.now() - last.at > ANSWER_FRESH_MS || handed) return;
  if (!video.isConnected || video.muted || video.paused || !Number.isFinite(video.duration)) return;
  const position = video.currentTime || 0;
  video.pause();
  handed = { video, titleId: last.titleId };
  const title = names();
  console.log(`CB2 prime native: handing over ${last.titleId} at ${Math.round(position)} s`);
  cb2.postMessage(JSON.stringify({
    type: "play",
    titleId: last.titleId,
    title,
    position,
    license: last.license,
    envelope: last.envelope,
    handoff: last.handoff,
    mains: last.mains,
    full: last.full,
  }));
  last = null;
}

let settle = 0;
document.addEventListener("playing", (e) => {
  const video = e.target;
  if (!(video instanceof HTMLVideoElement) || !video.closest(PLAYER)) return;
  // Paused while the app's player has the title: the page doesn't play it meanwhile.
  if (handed && handed.video === video) {
    video.pause();
    return;
  }
  clearTimeout(settle);
  settle = setTimeout(() => handOver(video), SETTLE_MS);
}, true);

function closePlayer() {
  const buttons = [...document.querySelectorAll(`${PLAYER} button, ${PLAYER} [role=button]`)];
  const label = (el) => el.getAttribute("aria-label") || "";
  const close = buttons.find((el) => /^close player$/i.test(label(el))) || buttons.find((el) => /^close\b/i.test(label(el)) && !/x-?ray/i.test(label(el)));
  if (close) close.click();
  else history.back();
}

function answer(message) {
  const done = handed;
  handed = null;
  if (!done) return;
  const video = done.video;
  const position = Number(message.position);
  if (message.go === "page") {
    if (position > 0) video.currentTime = position;
    video.play()?.catch?.(() => {});
  } else if (message.go === "done") {
    // Amazon's resume point follows the place the app's player reached, as the page reports it on closing.
    if (position > 0 && video.isConnected) video.currentTime = position;
    setTimeout(closePlayer, 400);
  }
  // "released": the app's player plays on in picture-in-picture; the page's video stays paused.
}

let listening = false;
function listen() {
  const cb2 = channel();
  if (listening || !cb2) return;
  listening = true;
  cb2.addEventListener("message", (event) => {
    try {
      answer(JSON.parse(event.data));
    } catch (e) {
      console.log(`CB2 prime native: ${e}`);
    }
  });
}
listen();
setInterval(listen, 2000);
