// SponsorBlock for YouTube's TV interface: skips community-marked segments (sponsors, self-promotion,
// "like and subscribe" reminders) using the public SponsorBlock database (https://sponsor.ajay.app).

const CATEGORY_LABELS = {
  sponsor: "sponsor",
  selfpromo: "self-promotion",
  interaction: "subscribe reminder",
};

let videoId = null;
let segments = [];

// The TV interface keeps the video in the URL hash: youtube.com/tv#/watch?v=<id>&...
function currentVideoId() {
  const query = location.hash.split("?")[1];
  return query ? new URLSearchParams(query).get("v") : null;
}

async function refreshSegments() {
  const id = currentVideoId();
  if (id === videoId) return;
  videoId = id;
  segments = [];
  if (!id) return;
  const found = await browser.runtime.sendMessage({ type: "sponsorblock", videoId: id, categories: Object.keys(CATEGORY_LABELS) });
  if (id !== videoId) return; // switched videos while waiting
  segments = found || [];
  if (segments.length) console.log(`CB2 sponsorblock ${id}: ${segments.length} segment(s)`);
}

function showToast(text) {
  const toast = document.createElement("div");
  toast.textContent = text;
  Object.assign(toast.style, {
    position: "fixed", top: "48px", right: "64px", zIndex: 2147483647,
    padding: "14px 28px", borderRadius: "28px", background: "rgba(0,0,0,0.8)",
    color: "#fff", font: "600 26px sans-serif", pointerEvents: "none",
  });
  document.documentElement.appendChild(toast);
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
