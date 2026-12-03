// Back at the top of Tubi, Pluto TV and Paramount+ (the last two are one platform): each answers it
// with "Do you really want to exit?" and Cancel or Exit buttons, and Back on that dialog only closes
// it, back to where Back came from (Tubi cycled between its top chips, its menu and the dialog for
// ever; Pluto's did the same between its menu and its dialog). Exit does nothing in a WebView. So
// when that dialog shows up right after a Back, it is closed (with Back, as the remote would) and
// the app leaves to its picker instead, as holding Back does and as YouTube's Back on Home does.
// The remote's Back reaches the page as Escape (Service.backKey).

const BACK = 27;
const ASKS = /(?:want|like) to exit\b/i;
const POLL_MS = 50;
const POLLS = 30; // 1.5 s

let watching = 0;

function dialogShown() {
  return ASKS.test(document.body?.innerText ?? "");
}

function pressBack() {
  const target = document.activeElement || document.body;
  for (const type of ["keydown", "keyup"]) {
    target.dispatchEvent(new KeyboardEvent(type, { key: "Escape", code: "Escape", keyCode: BACK, which: BACK, bubbles: true, cancelable: true }));
  }
}

function stopWatching() {
  clearInterval(watching);
  watching = 0;
}

function check() {
  if (!dialogShown()) return;
  stopWatching();
  console.log("CB2 exit-dialog: the app asked to exit, leaving to the picker instead");
  pressBack();
  try {
    cb2Mod.postMessage(JSON.stringify({ leave: true }));
  } catch (e) {}
}

window.addEventListener("keydown", (e) => {
  if (window.top !== window || !e.isTrusted || e.keyCode !== BACK) return;
  stopWatching();
  let polls = 0;
  watching = setInterval(() => (++polls > POLLS ? stopWatching() : check()), POLL_MS);
}, true);