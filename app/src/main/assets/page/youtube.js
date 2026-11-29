// SponsorBlock for YouTube (the mod youtube.sponsorblock; TV interface and mobile site): skips, or
// offers to skip, the segments viewers marked in the public SponsorBlock database
// (https://sponsor.ajay.app). Each category is "skip", "ask" or "off" in the mod's options
// (cb2Mods["youtube.sponsorblock"]); "ask" shows "Skip intro?" while the segment plays: press OK on a
// TV (the app hands OK to the page while the prompt shows), tap it on a phone. A video's highlight
// can be offered too: "Jump to highlight?" as the video starts, or a controller's R3 on a TV.

const OPTIONS = cb2Mods["youtube.sponsorblock"] || {};
const CATEGORY_LABELS = {
  sponsor: "sponsor",
  selfpromo: "self-promotion",
  interaction: "subscribe reminder",
  intro: "intro",
  outro: "end cards",
  preview: "preview",
  filler: "filler",
  music_offtopic: "non-music part",
};
// Without options (an older setting), the categories skipped before there were any.
const DEFAULT_MODES = { sponsor: "skip", selfpromo: "skip", interaction: "skip" };
const mode = (category) => OPTIONS[category] || DEFAULT_MODES[category] || "off";
const CATEGORIES = Object.keys(CATEGORY_LABELS).filter((category) => mode(category) !== "off");
const HIGHLIGHT = OPTIONS.highlight === "ask";
const PROMPT_MS = 8000;

let videoId = null;
let segments = [];
// Segments already offered (or skipped) for this video, so each is asked about once.
let handled = new Set();

// Also runs on the mobile site (m.youtube.com) on phones and tablets.
const tv = location.pathname.startsWith("/tv");

// The TV interface keeps the video in the URL hash: youtube.com/tv#/watch?v=<id>&...
// The mobile site has it in the address: /watch?v=<id>, /shorts/<id>.
function currentVideoId() {
  if (!tv) {
    if (location.pathname === "/watch") return new URLSearchParams(location.search).get("v");
    return /^\/shorts\/([\w-]+)/.exec(location.pathname)?.[1] ?? null;
  }
  const query = location.hash.split("?")[1];
  return query ? new URLSearchParams(query).get("v") : null;
}

// Asks by the first 4 hex digits of the video ID's SHA-256, so the SponsorBlock server never learns
// which video is playing. The page may only connect to YouTube's own servers, so the request goes to
// a path on youtube.com that the app answers from sponsor.ajay.app (see Requests.kt).
async function lookUpSegments(id) {
  const categories = [...CATEGORIES, ...(HIGHLIGHT ? ["poi_highlight"] : [])];
  if (!categories.length) return [];
  try {
    const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(id));
    const prefix = [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("").slice(0, 4);
    const params = new URLSearchParams({ categories: JSON.stringify(categories), actionTypes: JSON.stringify(["skip", "poi"]) });
    const response = await fetch(`/cb2-sponsorblock/${prefix}?${params}`);
    const videos = await response.json();
    return videos.find((v) => v.videoID === id)?.segments ?? [];
  } catch (e) {
    console.log(`CB2 sponsorblock lookup failed: ${e}`);
    return [];
  }
}

async function refreshSegments() {
  const id = currentVideoId();
  if (id === videoId) return;
  videoId = id;
  segments = [];
  handled = new Set();
  closePrompt();
  // Whether R3 has a highlight to jump to, for the controller guide (TVs).
  if (tv) tellApp({ highlight: false });
  if (!id) return;
  const found = await lookUpSegments(id);
  if (id !== videoId) return; // switched videos while waiting
  segments = found || [];
  if (tv && highlightOf()) tellApp({ highlight: true });
  if (segments.length) console.log(`CB2 sponsorblock ${id}: ${segments.map((s) => s.category).join(", ")}`);
}

const BOX = tv ? {
  position: "fixed", top: "48px", right: "64px", zIndex: 2147483647,
  padding: "14px 28px", borderRadius: "28px", background: "rgba(0,0,0,0.8)",
  color: "#fff", font: "600 26px sans-serif", pointerEvents: "none",
} : {
  position: "fixed", top: "16px", left: "50%", transform: "translateX(-50%)", zIndex: 2147483647,
  padding: "8px 16px", borderRadius: "16px", background: "rgba(0,0,0,0.8)",
  color: "#fff", font: "600 14px sans-serif", pointerEvents: "none", whiteSpace: "nowrap",
};

// In full-screen video only the full-screen element is drawn.
const host = () => document.fullscreenElement || document.documentElement;

function showToast(text) {
  const toast = document.createElement("div");
  toast.textContent = text;
  Object.assign(toast.style, BOX);
  host().appendChild(toast);
  setTimeout(() => toast.remove(), 2500);
}

// The prompt on screen ("Skip intro?"), and what accepting it does.
let prompt = null;

function tellApp(message) {
  try {
    cb2Mod.postMessage(JSON.stringify(message));
  } catch (e) {}
}

// [range]: the segment asked about, while which the question stays (at most PROMPT_MS).
function showPrompt(question, accept, range = null) {
  closePrompt();
  const box = document.createElement("div");
  // On a TV OK answers it (the app passes it on); on a phone it is a button to tap.
  box.textContent = tv ? `${question}  Press OK` : `${question}  ›`;
  Object.assign(box.style, BOX, tv ? { border: "2px solid #fff" } : { pointerEvents: "auto", cursor: "pointer", border: "1px solid #fff" });
  const timer = setTimeout(closePrompt, PROMPT_MS);
  prompt = { box, timer, accept, range };
  console.log(`CB2 sponsorblock asks: ${question}`);
  if (!tv) {
    box.addEventListener("click", (event) => {
      event.stopPropagation();
      acceptPrompt();
    });
  }
  host().appendChild(box);
  if (tv) tellApp({ prompt: true });
}

function closePrompt() {
  if (!prompt) return;
  clearTimeout(prompt.timer);
  prompt.box.remove();
  prompt = null;
  if (tv) tellApp({ prompt: false });
}

function acceptPrompt() {
  const accept = prompt?.accept;
  closePrompt();
  accept?.();
}

function skip(video, start, end, category) {
  video.currentTime = end;
  console.log(`CB2 sponsorblock skipped ${category} ${Math.round(start)}-${Math.round(end)}`);
  showToast(`Skipped ${CATEGORY_LABELS[category] || category}`);
  cb2Acted("youtube.sponsorblock");
}

function highlightOf() {
  return segments.find((s) => s.category === "poi_highlight");
}

function jumpToHighlight(video) {
  const highlight = highlightOf();
  if (!highlight || !video) return;
  video.currentTime = highlight.segment[0];
  console.log(`CB2 sponsorblock jumped to the highlight at ${Math.round(highlight.segment[0])}`);
  cb2Acted("youtube.sponsorblock");
}

function onTime(video) {
  const t = video.currentTime;
  for (const s of segments) {
    const { segment: [start, end], category, UUID } = s;
    if (category === "poi_highlight") {
      // Offered once, near the start of the video, if the highlight is still ahead.
      if (HIGHLIGHT && !handled.has(UUID) && t < 30 && start > t + 5) {
        handled.add(UUID);
        showPrompt("Jump to highlight?", () => jumpToHighlight(video));
      }
      continue;
    }
    // Stop a little short of the end so a segment at the very end of the video doesn't loop.
    if (!(t >= start && t < end - 0.5 && end - start > 1)) {
      // Asked about once per visit: played (or seeked) back into, it is asked again.
      if (t < start - 1 || t >= end) handled.delete(UUID);
      continue;
    }
    if (mode(category) === "skip") {
      skip(video, start, end, category);
      return;
    }
    if (mode(category) === "ask" && !handled.has(UUID)) {
      handled.add(UUID);
      const label = CATEGORY_LABELS[category] || category;
      showPrompt(`Skip ${label}?`, () => {
        if (video.currentTime < end) skip(video, start, end, category);
      }, [start, end]);
      return;
    }
  }
  // Out of the segment asked about (it ended, or the user seeked away): the question goes.
  if (prompt?.range && (t >= prompt.range[1] || t < prompt.range[0] - 1)) closePrompt();
}

// The app's messages: "accept" (OK while the prompt shows), "highlight" (R3 on a controller).
let listening = false;
function listen() {
  if (listening || typeof cb2Mod === "undefined") return;
  listening = true;
  cb2Mod.addEventListener("message", (event) => {
    if (event.data === "accept") acceptPrompt();
    if (event.data === "highlight") jumpToHighlight(document.querySelector("video"));
  });
}

// The player's <video> element can be replaced, so attach to whichever one is current.
const watched = new WeakSet();
setInterval(() => {
  listen();
  refreshSegments();
  for (const video of document.querySelectorAll("video")) {
    if (watched.has(video)) continue;
    watched.add(video);
    video.addEventListener("timeupdate", () => onTime(video));
  }
}, 1000);
window.addEventListener("hashchange", refreshSegments);
