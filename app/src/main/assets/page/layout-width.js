// Lays the page out `layoutWidth` CSS pixels wide (set by ServiceActivity from Service.layoutWidth);
// WebView then scales it to fit the screen. The page's own viewport tag (width=device-width) arrives
// with its HTML after this runs, so viewport tags are rewritten as the HTML is parsed.

// The scale that fits it to the screen is also the least: WebView shrinks the whole page to fit its
// widest content (Prime Video's Explore & Shop tab has a frame 1368 px wide), which zoomed it out.
const fit = screen.width > 0 ? screen.width / layoutWidth : 0;
const content = `width=${layoutWidth}` + (fit > 0 && fit < 1 ? `, minimum-scale=${fit}, initial-scale=${fit}` : "");

const observer = new MutationObserver((records) => {
  for (const record of records) {
    for (const node of record.addedNodes) {
      if (node.nodeName === "META" && node.name === "viewport") node.content = content;
    }
  }
});
observer.observe(document, { childList: true, subtree: true });

// The tag is in the page's HTML, so once that is parsed there is nothing more to watch.
document.addEventListener("DOMContentLoaded", () => {
  observer.disconnect();
  if (document.querySelector("meta[name=viewport]")) return;
  const meta = document.createElement("meta");
  meta.name = "viewport";
  meta.content = content;
  document.head.appendChild(meta);
});
