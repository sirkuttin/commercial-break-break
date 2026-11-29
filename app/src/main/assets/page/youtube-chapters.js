// A "Chapters" button under the video on YouTube's mobile site (phones and tablets), shown when the
// video has chapters. It opens YouTube's own chapter list, the one otherwise reached through the
// description or the chapter name in the player's controls (only there while they show), so tapping
// a chapter seeks as usual. It names the chapter playing: "Chapters · Intro". Being part of the page
// below the player, it is out of the way of the player's controls and not drawn in full screen.
//
// The chapters come from the watch page's data (its engagement panels), not from the page's layout,
// and the list is opened by tapping YouTube's own buttons. Anything not found leaves the page as it is.

let bar = null;
let label = null;
let cached = { data: null, chapters: null };

function text(value) {
  return value?.simpleText ?? value?.runs?.map((run) => run.text).join("") ?? "";
}

// The current video's chapters panel: its id (also the class of the panel when shown) and chapters.
// The mobile site is a single-page app: the data is checked against the address, which changes first.
function currentChapters() {
  if (location.pathname !== "/watch") return null;
  const data = document.querySelector("ytm-watch")?.data;
  if (!data || data.currentVideoEndpoint?.watchEndpoint?.videoId !== new URLSearchParams(location.search).get("v")) return null;
  if (cached.data === data) return cached.chapters;
  let found = null;
  for (const panel of data.engagementPanels || []) {
    const renderer = panel?.engagementPanelSectionListRenderer;
    // engagement-panel-macro-markers-description-chapters, or -auto-chapters for generated ones.
    if (!/chapters/.test(renderer?.panelIdentifier || "")) continue;
    const chapters = (renderer.content?.macroMarkersListRenderer?.contents || [])
      .map((item) => item.macroMarkersListItemRenderer)
      .filter(Boolean)
      .map((item) => ({ start: item.onTap?.watchEndpoint?.startTimeSeconds ?? 0, title: text(item.title) }));
    if (chapters.length) {
      found = { panel: renderer.panelIdentifier, chapters };
      break;
    }
  }
  cached = { data, chapters: found };
  return found;
}

function waitFor(find, ms) {
  return new Promise((resolve) => {
    const until = Date.now() + ms;
    (function check() {
      const found = find();
      if (found || Date.now() > until) resolve(found);
      else setTimeout(check, 100);
    })();
  });
}

async function openChapters() {
  const current = currentChapters();
  if (!current) return;
  const shown = () => document.querySelector(`ytm-engagement-panel-section-list-renderer.${CSS.escape(current.panel)}`);
  if (shown()) return;
  // Through the description, whose chapters section has a "View all" button that swaps the
  // description for the list (it shows for a moment). The chapter name in the player's controls
  // doesn't do: it isn't there before the player's first tap, and it ignores taps it doesn't get
  // from the screen. Should "View all" be missing, the description stays open, chapters and all.
  document.querySelector("ytm-slim-video-metadata-section-renderer yt-video-metadata-view-model, ytm-slim-video-metadata-section-renderer [role=button]")?.click();
  // The description can have other such sections (key moments, say): the one listing these chapters.
  const viewAll = await waitFor(() => {
    const sections = [...document.querySelectorAll("panel-container .macromarker")];
    const ours = sections.find((section) => section.textContent.includes(current.chapters[0].title)) ?? sections[0];
    return ours?.querySelector(".ytm-rich-list-header-nav-button button");
  }, 2000);
  viewAll?.click();
  if (!(await waitFor(shown, 1000))) console.log("CB2 chapters: YouTube's chapter list didn't open");
}

function chaptersIcon() {
  const ns = "http://www.w3.org/2000/svg";
  const svg = document.createElementNS(ns, "svg");
  svg.setAttribute("viewBox", "0 0 24 24");
  svg.setAttribute("width", "20");
  svg.setAttribute("height", "20");
  svg.setAttribute("aria-hidden", "true");
  const path = document.createElementNS(ns, "path");
  path.setAttribute("d", "M3 5h2v2H3zm4 0h14v2H7zM3 11h2v2H3zm4 0h14v2H7zm-4 6h2v2H3zm4 0h14v2H7z");
  path.setAttribute("fill", "currentColor");
  svg.appendChild(path);
  return svg;
}

function createBar() {
  bar = document.createElement("div");
  bar.id = "cb2-chapters";
  Object.assign(bar.style, { display: "flex", justifyContent: "flex-end", padding: "8px 12px 0" });
  const button = document.createElement("button");
  button.type = "button";
  // YouTube's chip look; its colors follow the page's text color, so light and dark themes both fit.
  Object.assign(button.style, {
    display: "inline-flex", alignItems: "center", gap: "6px", maxWidth: "75%", height: "32px",
    padding: "0 12px", border: "none", borderRadius: "16px", color: "inherit",
    background: "color-mix(in srgb, currentColor 10%, transparent)",
    font: "500 14px Roboto, Arial, sans-serif", cursor: "pointer",
  });
  label = document.createElement("span");
  Object.assign(label.style, { overflow: "hidden", textOverflow: "ellipsis", whiteSpace: "nowrap" });
  button.append(chaptersIcon(), label);
  button.addEventListener("click", openChapters);
  bar.appendChild(button);
}

function update() {
  const current = currentChapters();
  // Under the video: first in the part of the watch page below the player.
  const below = current && document.querySelector("ytm-watch .watch-below-the-player");
  if (!below) {
    bar?.remove();
    return;
  }
  if (!bar) createBar();
  if (below.firstElementChild !== bar) below.prepend(bar);
  const time = document.querySelector("#player-container-id video")?.currentTime ?? 0;
  const playing = current.chapters.filter((chapter) => chapter.start <= time).pop() ?? current.chapters[0];
  const wanted = playing.title ? `Chapters · ${playing.title}` : "Chapters";
  if (label.textContent !== wanted) label.textContent = wanted;
}

setInterval(() => {
  try {
    update();
  } catch (e) {
    console.log(`CB2 chapters: ${e}`);
  }
}, 500);
