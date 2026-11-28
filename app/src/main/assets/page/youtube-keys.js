// A game controller's Y (menu) button arrives as Android's search key (see Service.menuKey), which
// WebView passes on as BrowserSearch but with keyCode 0. YouTube's TV app opens search on keyCode
// 170, so re-send it with that code.
for (const type of ["keydown", "keyup"]) {
  window.addEventListener(type, (e) => {
    if (e.key !== "BrowserSearch" || e.keyCode !== 0) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    e.target.dispatchEvent(new KeyboardEvent(type, { key: e.key, keyCode: 170, which: 170, bubbles: true, cancelable: true }));
  }, true);
}
