// Fits the page to the screen. A page without a viewport meta tag (YouTube's TV app) may be zoomed
// out by WebView to show anything wider than the screen; the TV app then sizes itself to the larger
// window (1175x661 CSS pixels on a 960x540 screen) and its player controls run off the screen.

function addViewport() {
  if (document.querySelector("meta[name=viewport]")) return;
  const meta = document.createElement("meta");
  meta.name = "viewport";
  meta.content = "width=device-width, initial-scale=1, minimum-scale=1, maximum-scale=1, user-scalable=no";
  (document.head || document.documentElement).appendChild(meta);
}

// Added as the page starts, possibly before the document has an element to add the tag to.
if (document.documentElement) {
  addViewport();
} else {
  new MutationObserver((_, observer) => {
    if (!document.documentElement) return;
    observer.disconnect();
    addViewport();
  }).observe(document, { childList: true });
}
