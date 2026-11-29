// SponsorBlock for YouTube's TV interface: skips community-marked segments (sponsors, self-promotion,
// "like and subscribe" reminders) using the public SponsorBlock database (https://sponsor.ajay.app).

const CATEGORY_LABELS = {
  sponsor: "sponsor",
  selfpromo: "self-promotion",
  interaction: "subscribe reminder",
};

let videoId = null;
let segments = [];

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
  try {
    const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(id));
    const prefix = [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("").slice(0, 4);
    const params = new URLSearchParams({ categories: JSON.stringify(Object.keys(CATEGORY_LABELS)), actionTypes: JSON.stringify(["skip"]) });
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
  if (!id) return;
  const found = await lookUpSegments(id);
  if (id !== videoId) return; // switched videos while waiting
  segments = found || [];
  if (segments.length) console.log(`CB2 sponsorblock ${id}: ${segments.length} segment(s)`);
}

function showToast(text) {
  const toast = document.createElement("div");
  toast.textContent = text;
  Object.assign(toast.style, tv ? {
    position: "fixed", top: "48px", right: "64px", zIndex: 2147483647,
    padding: "14px 28px", borderRadius: "28px", background: "rgba(0,0,0,0.8)",
    color: "#fff", font: "600 26px sans-serif", pointerEvents: "none",
  } : {
    position: "fixed", top: "16px", left: "50%", transform: "translateX(-50%)", zIndex: 2147483647,
    padding: "8px 16px", borderRadius: "16px", background: "rgba(0,0,0,0.8)",
    color: "#fff", font: "600 14px sans-serif", pointerEvents: "none", whiteSpace: "nowrap",
  });
  // In full-screen video only the full-screen element is drawn.
  (document.fullscreenElement || document.documentElement).appendChild(toast);
  setTimeout(() => toast.remove(), 2500);
}

function skipIfInSegment(video) {
  const t = video.currentTime;
  for (const { segment: [start, end], category } of segments) {
    // Stop a little short of the end so a segment at the very end of the video doesn't loop.
    if (t >= start && t < end - 0.5 && end - start > 1) {
      video.currentTime = end;
      console.log(`CB2 sponsorblock skipped ${category} ${Math.round(start)}-${Math.round(end)}`);
      showToast(`Skipped ${CATEGORY_LABELS[category] || category}`);
      cb2Acted("youtube.sponsorblock");
      return;
    }
  }
}

// The player's <video> element can be replaced, so attach to whichever one is current.
const watched = new WeakSet();
setInterval(() => {
  refreshSegments();
  for (const video of document.querySelectorAll("video")) {
    if (watched.has(video)) continue;
    watched.add(video);
    video.addEventListener("timeupdate", () => skipIfInSegment(video));
  }
}, 1000);
window.addEventListener("hashchange", refreshSegments);
