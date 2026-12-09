// Back at the top of Tubi, Pluto TV and Paramount+ (the last two are one platform): each answers it
// with "Do you really want to exit?" and Cancel or Exit buttons, and Back on that dialog only closes
// it, back to where Back came from (Tubi cycled between its top chips, its menu and the dialog for
// ever; Pluto's did the same between its menu and its dialog). Exit does nothing in a WebView. So
// when that dialog shows up right after a Back, it is closed (with Back, as the remote would) and
// the app leaves to its picker instead, as holding Back does and as YouTube's Back on Home does.
// The remote's Back reaches the page as Escape (Service.backKey).
// OK does the same: Paramount+'s menu has an "Exit Paramount+" item of its own, which asks the same
// question, and its Yes did nothing (seen on the onn, 9 Dec 2026). OK with the question already on
// screen is left to it (No closes it), so only an OK that brings the question up leaves.

const BACK = 27;
const OK = 13;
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

// Paramount+'s question doesn't close on a Back made by a script (only the remote's): still up a
// moment later, its No (or a Cancel) is pressed, so the question isn't there on coming back.
const NO = /^(no|cancel)$/i;
function closeLater() {
  setTimeout(() => {
    if (!dialogShown()) return;
    for (const el of document.querySelectorAll("button, [role=button]")) {
      if (NO.test((el.textContent || "").trim())) {
        el.click();
        return;
      }
    }
  }, 200);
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
  closeLater();
  try {
    cb2Mod.postMessage(JSON.stringify({ leave: true }));
  } catch (e) {}
}

window.addEventListener("keydown", (e) => {
  if (window.top !== window || !e.isTrusted) return;
  if (e.keyCode !== BACK && !(e.keyCode === OK && !dialogShown())) return;
  stopWatching();
  let polls = 0;
  watching = setInterval(() => (++polls > POLLS ? stopWatching() : check()), POLL_MS);
}, true);