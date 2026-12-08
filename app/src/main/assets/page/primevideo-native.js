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
// - "ended": watched to the end: the page goes to the title's end and on to the next episode (its
//   Next Episode button), which plays here and is handed over again; else its player closes.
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
  // The subtitles (TTML files of the whole title): one per language, plain subtitles before CC.
  const subtitles = [];
  for (const kind of ["Subtitle", "Sdh"]) {
    for (const s of data?.timedTextUrls?.result?.subtitleUrls || []) {
      if (s?.type !== kind || !s.url || !s.languageCode || subtitles.some((t) => t.language === s.languageCode)) continue;
      subtitles.push({ url: s.url, language: s.languageCode, name: s.displayName || s.languageCode });
    }
  }
  if (!mains.length || !envelope || !handoff || !titleId) return;
  last = {
    at: Date.now(),
    titleId,
    license: url.replace("/playback/prs/GetVodPlaybackResources", "/playback/drm-vod/GetWidevineLicense"),
    envelope,
    handoff,
    mains,
    full: Number(data.vodPlaylistedPlaybackUrls.result.playbackUrls.fullTitleDurationMs) || 0,
    subtitles,
  };
}

// The website's player keeps a playback session of its own (cdp/playback/pes), and its stop is
// what Amazon's watch position follows: a page paused at the hand-over place must not report it
// after the app's player has gone further. So the page's session is let start (a hand-back to the
// page goes on with it), and its updates and stop are answered here, unheard by Amazon, while the
// app's player has the title. A hand-back, or the title's end (which the page marks watched), lets
// them through again.
const muted = new Set();
const tokens = new Map();

if (window.fetch) {
  const original = window.fetch;
  window.fetch = async function (input, init) {
    const url = typeof input === "string" ? input : input?.url || "";
    const call = /\/cdp\/playback\/pes\/(\w+)/.exec(url)?.[1];
    let body = null;
    try {
      // The website's own calls pass their JSON in init.body (a string).
      body = call && init?.body ? JSON.parse(init.body) : null;
    } catch (e) {
      body = null;
    }
    if (call !== "StartSession" && body) {
      const handoff = tokens.get(body.sessionToken);
      if (handoff && muted.has(handoff)) {
        return call === "UpdateSession"
          ? new Response(JSON.stringify({ callbackIntervalInSeconds: 180, sessionToken: body.sessionToken }), { status: 200 })
          : new Response("{}", { status: 200 });
      }
    }
    const response = await original.apply(this, arguments);
    if (call === "StartSession" && body?.sessionHandoff && response.ok) {
      response.clone().json().then((data) => {
        if (data?.sessionToken) tokens.set(data.sessionToken, body.sessionHandoff);
      }).catch(() => {});
    }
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
  handed = { video, titleId: last.titleId, handoff: last.handoff };
  // The page's own session reports no more (see the fetch wrapper): the app's place is the one.
  muted.add(last.handoff);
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
    subtitles: last.subtitles,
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

// A mouse moved over the player, which then draws its controls.
function showControls() {
  const player = document.querySelector(PLAYER);
  if (!player) return;
  const x = window.innerWidth / 2, y = window.innerHeight / 2;
  const init = { bubbles: true, cancelable: true, composed: true, view: window, clientX: x, clientY: y, movementX: 5, movementY: 1 };
  const target = document.elementFromPoint?.(x, y) || player;
  if (window.PointerEvent) target.dispatchEvent(new PointerEvent("pointermove", { ...init, pointerType: "mouse", pointerId: 1, isPrimary: true }));
  target.dispatchEvent(new MouseEvent("mousemove", init));
}

// The player's Next Episode button, while its controls are drawn.
function nextEpisode() {
  return [...document.querySelectorAll(`${PLAYER} button, ${PLAYER} [role=button]`)]
    .find((el) => /^next episode\b/i.test((el.getAttribute("aria-label") || el.textContent || "").trim())) || null;
}

function answer(message) {
  const done = handed;
  handed = null;
  if (!done) return;
  const video = done.video;
  const position = Number(message.position);
  // The page's own session hears Amazon again: it goes on with the title (a hand-back), or its
  // last seconds tell Amazon the title was watched (the end).
  if (message.go === "page" || message.go === "ended") muted.delete(done.handoff);
  if (message.go === "page") {
    if (position > 0) video.currentTime = position;
    video.play()?.catch?.(() => {});
  } else if (message.go === "ended") {
    // Watched to the end in the app's player: the page's video goes to its last moments (Amazon then
    // counts it watched), and on to the next episode, which plays here and is handed over again; a
    // film or a last episode closes the page's player.
    // The player draws its controls (Next Episode among them) only for a moving mouse: one is moved
    // over it first. Without a Next Episode, the page plays its last seconds, and Amazon's own end
    // of a title follows (its next-up autoplay, or back to the title's page).
    if (video.isConnected && Number.isFinite(video.duration)) video.currentTime = Math.max(0, video.duration - 3);
    showControls();
    setTimeout(() => {
      const next = nextEpisode();
      if (next) {
        console.log("CB2 prime native: on to the next episode");
        next.click();
      } else {
        console.log("CB2 prime native: no next episode button; the title ends in the page");
        video.play()?.catch?.(() => closePlayer());
      }
    }, 800);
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
