// One press to a video's chapters in YouTube's TV interface (TVs only; youtube-chapters.js is the
// phone's). The TV interface lists them in a "Chapters" panel otherwise reached through the player's
// Description button, then down the description to its chapters: eleven presses. This opens that
// same panel, so choosing a chapter seeks as usual and Back returns to the video.
//
// The app asks for it (a controller's Y, or holding OK in the player; see ServiceActivity) over
// cb2Chapters, the message channel it gives only to YouTube's pages. In return this tells the app
// what's on screen, so it knows when those presses are for the chapters and the controller hints can
// say so: "none" (not watching a video with chapters), "watching" (on its watch page, which includes
// the suggestions below the player), or "player" (on the video or its controls).
//
// The chapters come from the video's watch data (its engagement panels), which the player keeps; the
// panel is opened with the command the description's own chapters item carries, through the TV
// interface's command resolver. Anything not found leaves YouTube as it is.

let reported = null;

function currentVideoId() {
  const query = location.hash.startsWith("#/watch") ? location.hash.split("?")[1] : null;
  return query ? new URLSearchParams(query).get("v") : null;
}

// The current video's chapters panel id: engagement-panel-macro-markers-description-chapters, or
// -auto-chapters for generated ones. The watch data is checked against the address, which changes first.
function chaptersPanel() {
  const id = currentVideoId();
  if (!id) return null;
  const data = document.querySelector(".html5-video-player")?.getWatchNextResponse?.();
  if (data?.currentVideoEndpoint?.watchEndpoint?.videoId !== id) return null;
  for (const panel of data.engagementPanels || []) {
    const identifier = panel?.engagementPanelSectionListRenderer?.panelIdentifier || "";
    if (/^engagement-panel-macro-markers-.*chapters$/.test(identifier)) return identifier;
  }
  return null;
}

// The TV interface's command resolver: its one instance, kept on its class. Found by what it does,
// as the interface's own names change with every build.
function commandResolver() {
  for (const value of Object.values(window._yttv || {})) {
    if (typeof value?.instance?.resolveCommand === "function") return value.instance;
  }
  return null;
}

function state() {
  const watch = document.querySelector("ytlr-watch-default");
  const focused = document.activeElement;
  // Side panels, menus and dialogs open outside the watch page and take the focus with them.
  if (!watch || !watch.contains(focused) || !chaptersPanel() || !commandResolver()) return "none";
  // The video itself (controls hidden) or its controls, not the suggestions below them (whose tiles
  // have a menu of their own on a held OK).
  return focused.closest("ytlr-pivot") ? "watching" : "player";
}

function report() {
  if (typeof cb2Chapters === "undefined") return;
  const now = state();
  if (now === reported) return;
  reported = now;
  cb2Chapters.postMessage(now);
}

function openChapters() {
  const panel = chaptersPanel();
  const resolver = commandResolver();
  if (!panel || !resolver) return;
  try {
    resolver.resolveCommand({ showEngagementPanelEndpoint: { panelIdentifier: panel } });
  } catch (e) {
    console.log(`CB2 chapters: ${e}`);
  }
}

function update() {
  try {
    report();
  } catch (e) {
    console.log(`CB2 chapters: ${e}`);
  }
}

let listening = false;
function listen() {
  if (listening || typeof cb2Chapters === "undefined") return;
  listening = true;
  cb2Chapters.addEventListener("message", (event) => {
    if (event.data === "open") openChapters();
  });
}

// Focus moves are reported at once (OK may be held a moment later); the rest (a video's data
// arriving, the next video) within half a second.
document.addEventListener("focusin", update, true);
window.addEventListener("hashchange", update);
setInterval(() => {
  listen();
  update();
}, 500);
