// Picture only, on TVs for every service: while the service's screen is in picture-in-picture (the
// small window in a corner, ServiceActivity and ServicePip), the page shows only the video that plays,
// filling the window, with no captions, controls, rows or overlays over it. The app says so over
// cb2Pip, the message channel given only to the service's own pages: {"pip": true} as the window
// shrinks (or just before), {"pip": false} as it comes back full screen or closes.
//
// - The video: made to fill the viewport, over everything (position fixed at 0 on all sides, the
//   whole width and height, object-fit contain on black, the highest z-index), with its native
//   controls and captions off.
// - Everything else: each element beside the video's ancestors, at every level up to <body> (also
//   inside a shadow root), is made fully transparent (opacity 0). That keeps the page's layout and
//   focus as they are (visibility or display would lose the focused item), and nothing else is left
//   to draw over the video.
// - The video's ancestors: whatever would trap a fixed element in a box of their own (transform,
//   filter, perspective, contain, will-change, backdrop-filter, clip-path, content-visibility)
//   or fade it (opacity) is neutralised.
// - While it is on, the window's blur and resize events don't reach the page: its window loses the
//   focus and shrinks in picture-in-picture, and players that pause on blur, or re-lay out (and fight
//   the video's size) on resize, would do so. Back full screen the page is the size it last saw.
// - A video the page pauses itself in the first moments (on blur or resize, as some do) plays on; one
//   the user paused or closed (now-playing.js's "pause" command) stays paused.
// - Each second it checks again: a video that started in another element (an ad, the next episode)
//   takes over, and elements the page added meanwhile are hidden too. A property the page set again
//   on the video (YouTube's player sets its size) is set back.
// - "pip off" restores every element exactly: each style attribute as it was, unless the page
//   changed it meanwhile, in which case only what this script set is taken back out.
//
// Never anything that blanks the video: it stays in its place in the document, playing.

if (window !== window.top) return;

function channel() {
  return typeof cb2Pip !== "undefined" ? cb2Pip : null;
}

const CHECK_EVERY_MS = 1000;
// How long after "pip on" a pause the page makes by itself is undone.
const KEEP_PLAYING_MS = 3000;
// A pause this soon after the user asked for one is the user's.
const ASKED_MS = 1500;

const VIDEO_STYLE = {
  position: "fixed",
  top: "0px",
  left: "0px",
  right: "0px",
  bottom: "0px",
  width: "100%",
  height: "100%",
  "max-width": "none",
  "max-height": "none",
  "min-width": "0px",
  "min-height": "0px",
  "margin-top": "0px",
  "margin-right": "0px",
  "margin-bottom": "0px",
  "margin-left": "0px",
  "object-fit": "contain",
  "background-color": "black",
  "z-index": "2147483647",
  transform: "none",
  filter: "none",
  "clip-path": "none",
  opacity: "1",
  visibility: "visible",
  display: "block",
};

const ANCESTOR_STYLE = {
  transform: "none",
  filter: "none",
  perspective: "none",
  contain: "none",
  "will-change": "auto",
  "backdrop-filter": "none",
  "clip-path": "none",
  "content-visibility": "visible",
  opacity: "1",
};

const HIDDEN_STYLE = { opacity: "0" };

let on = false;
let target = null; // the video shown
let since = 0; // when "pip on" came
let wasPlaying = false;
let timer = null;
// Element -> { style: the style attribute before (null: none), props: { name: [value, priority] }
// before, set: { name: value } as the browser keeps what was set here, written: the attribute as
// last written here, changed: the page wrote to it meanwhile }.
const touched = new Map();
const controls = new Map(); // video -> its controls attribute before
const tracks = new Map(); // text track -> its mode before

function now() {
  return Date.now();
}

// The video to show: one playing (with a source), the largest first, else one that has played.
function pickVideo() {
  const all = [...document.querySelectorAll("video")];
  if (target && !all.includes(target) && target.isConnected) all.unshift(target);
  const usable = all.filter((v) => (v.currentSrc || v.srcObject) && v.readyState > 0 && !v.ended);
  const area = (v) => {
    const r = v.getBoundingClientRect();
    return r.width * r.height;
  };
  const playing = usable.filter((v) => !v.paused).sort((a, b) => area(b) - area(a));
  if (playing.includes(target)) return target;
  if (playing.length) return playing[0];
  if (target && usable.includes(target)) return target;
  return usable.filter((v) => v.played?.length > 0)[0] ?? null;
}

// Whether [name] on [el] is still as set here.
function ours(el, record, name) {
  return name in record.set && el.style.getPropertyValue(name) === record.set[name] && el.style.getPropertyPriority(name) === "important";
}

function setStyle(el, props) {
  let record = touched.get(el);
  if (!record) {
    record = { style: el.getAttribute("style"), props: {}, set: {}, written: null, changed: false };
    touched.set(el, record);
  } else if (el.getAttribute("style") !== record.written) {
    record.changed = true;
  }
  for (const [name, value] of Object.entries(props)) {
    if (!(name in record.props)) record.props[name] = [el.style.getPropertyValue(name), el.style.getPropertyPriority(name)];
    if (ours(el, record, name)) continue;
    el.style.setProperty(name, value, "important");
    // As the browser keeps it ("#000" would read back as "rgb(0, 0, 0)").
    record.set[name] = el.style.getPropertyValue(name);
  }
  record.written = el.getAttribute("style");
}

function restore(el, record) {
  const current = el.getAttribute("style");
  if (!record.changed && current === record.written) {
    // Untouched by the page meanwhile: exactly as it was.
    if (record.style === null) el.removeAttribute("style");
    else el.setAttribute("style", record.style);
    return;
  }
  // The page changed it meanwhile: only what was set here goes back, where it is still ours.
  for (const name of Object.keys(record.set)) {
    if (!ours(el, record, name)) continue;
    const [before, priority] = record.props[name];
    if (before) el.style.setProperty(name, before, priority);
    else el.style.removeProperty(name);
  }
  if (el.getAttribute("style") === "") el.removeAttribute("style");
}

// The element's parent in the rendered tree: its parent element, or a shadow root's host.
function up(el) {
  const parent = el.parentNode;
  if (!parent) return { parent: null, siblings: [] };
  if (parent.host && !(parent instanceof Element)) return { parent: parent.host, siblings: [...parent.children].filter((c) => c !== el) };
  if (!(parent instanceof Element)) return { parent: null, siblings: [] };
  return { parent, siblings: [...parent.children].filter((c) => c !== el) };
}

function show(video) {
  setStyle(video, VIDEO_STYLE);
  if (video.hasAttribute("controls") && !controls.has(video)) {
    controls.set(video, video.getAttribute("controls"));
    video.removeAttribute("controls");
  }
  for (const track of video.textTracks ? [...video.textTracks] : []) {
    if (track.mode === "showing" && !tracks.has(track)) {
      tracks.set(track, track.mode);
      track.mode = "hidden";
    }
  }
  // Up to <body>: the elements beside each ancestor are hidden, the ancestors (and <body>) let the
  // video fill the window.
  const body = document.body;
  let el = video;
  while (el && el !== body && el !== document.documentElement) {
    const { parent, siblings } = up(el);
    for (const sibling of siblings) {
      // A style or script element draws nothing.
      if (/^(SCRIPT|STYLE|LINK|META|TEMPLATE)$/.test(sibling.tagName)) continue;
      setStyle(sibling, HIDDEN_STYLE);
    }
    if (parent && parent !== document.documentElement) setStyle(parent, ANCESTOR_STYLE);
    el = parent;
  }
}

function restoreAll() {
  for (const [el, record] of [...touched].reverse()) restore(el, record);
  touched.clear();
  for (const [video, value] of controls) video.setAttribute("controls", value);
  controls.clear();
  for (const [track, mode] of tracks) track.mode = mode;
  tracks.clear();
}

function apply() {
  if (!on) return;
  const video = pickVideo();
  if (!video) return; // nothing to show yet: the page as it is, checked again
  if (video !== target) {
    if (target) restoreAll();
    target = video;
  }
  show(video);
}

function onPause(event) {
  if (!on || event.target !== target || !wasPlaying) return;
  if (now() - since > KEEP_PLAYING_MS) return;
  if (now() - (window.__cb2AskedToPause ?? -Infinity) < ASKED_MS) {
    wasPlaying = false; // it stays the user's to start again
    return;
  }
  // The page paused it as the window lost the focus or shrank: it plays on.
  console.log("CB2 picture only: the page paused the video, playing on");
  target.play()?.catch?.(() => {});
}

function start() {
  if (on) return;
  on = true;
  window.__cb2PictureOnly = true; // youtube-media.js: frames dropped in the small window don't count
  since = now();
  target = null;
  apply();
  wasPlaying = Boolean(target && !target.paused);
  timer = setInterval(apply, CHECK_EVERY_MS);
}

function stop() {
  if (!on) return;
  on = false;
  window.__cb2PictureOnly = false;
  clearInterval(timer);
  timer = null;
  restoreAll();
  target = null;
}

// Added before the page's own scripts run, so these come first and can keep the events from them.
for (const type of ["blur", "resize"]) {
  window.addEventListener(type, (event) => {
    if (on) event.stopImmediatePropagation();
  }, true);
}
document.addEventListener("pause", onPause, true);

let listening = false;
function listen() {
  const cb2 = channel();
  if (listening || !cb2) return;
  listening = true;
  cb2.addEventListener("message", (event) => {
    try {
      const message = JSON.parse(event.data);
      if (message.pip === true) start();
      else if (message.pip === false) stop();
    } catch (e) {
      console.log(`CB2 picture only: ${e}`);
    }
  });
  // The app answers on the channel it was spoken to on: say this page is here.
  cb2.postMessage(JSON.stringify({ ready: true }));
}
listen();
setInterval(listen, CHECK_EVERY_MS * 2);
