// For webview-js.ps1: the page's address, its focused element, and the first 40 shown elements with
// a data-testid (how pluto-welcome.js finds Pluto's buttons), with their position and text.
(() => {
  const out = [];
  for (const el of document.querySelectorAll("[data-testid]")) {
    const b = el.getBoundingClientRect();
    if (!b.width) continue;
    out.push(
      `${el.tagName} testid=${el.dataset.testid} fcsid=${el.dataset.fcsid || ""} class=${String(el.className).slice(0, 80)} ` +
        `[${Math.round(b.left)},${Math.round(b.top)} ${Math.round(b.width)}x${Math.round(b.height)}] ` +
        (el.innerText || "").trim().slice(0, 30).replace(/\n/g, "|"),
    );
  }
  const active = document.activeElement;
  return `${location.href}\nactive: ${active.tagName} ${String(active.className).slice(0, 80)}\n${out.slice(0, 40).join("\n")}`;
})()
