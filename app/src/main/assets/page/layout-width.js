// Lays the page out `layoutWidth` CSS pixels wide (set by ServiceActivity from Service.layoutWidth);
// WebView then scales it to fit the screen. The page's own viewport tag (width=device-width) arrives
// with its HTML after this runs, so viewport tags are rewritten as the HTML is parsed.

const content = `width=${layoutWidth}`;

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
