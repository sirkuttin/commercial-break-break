// YouTube's account screen, signed out (the mod youtube.guestSkip, TVs): picks "Watch as guest" for
// the user. A device that isn't signed in gets the screen at the first launch ("Sign in with Google
// ... More options") and again whenever Back reaches it ("Welcome back": Sign in with your phone,
// with your remote, Add a kid account, then, below a divider, Watch as guest, four presses down).
//
// Only the signed-out screen is touched: it shows a sign-in code (the activation code beside the
// menu). The signed-in profile picker (the profiles' pictures, Add account, Watch as guest) has no
// code and is left to the user, who picks their own profile.
//
// YouTube's TV app only answers keys, so the script presses them: Down until "Watch as guest" has
// the focus, then OK. The entry is the last menu item, after the divider ("Watch as guest" in
// English).

const WELCOME = "ytlr-welcome";
const CODE = "ytlr-url-sign-in-renderer, ytlr-qr-code-renderer";
const ITEM = "ytlr-compact-link-renderer";
const DOWN = 40;
const OK = 13;

function press(keyCode, key) {
  const target = document.activeElement || document.body;
  for (const type of ["keydown", "keyup"]) {
    target.dispatchEvent(new KeyboardEvent(type, { key, keyCode, which: keyCode, bubbles: true, cancelable: true }));
  }
}

/** The signed-out account screen's "Watch as guest" item, or null on any other screen. */
function guestItem(welcome) {
  if (!welcome.querySelector(CODE)) return null; // no sign-in code: signed in, the profile picker
  const items = [...welcome.querySelectorAll(ITEM)];
  if (items.length < 2) return null;
  const last = items[items.length - 1];
  if (/watch as guest/i.test(last.innerText || "")) return last;
  // Another language: the item after the divider.
  const divider = welcome.querySelector("ytlr-divider-renderer");
  const after = divider && (divider.compareDocumentPosition?.(last) & 4); // DOCUMENT_POSITION_FOLLOWING
  return after ? last : null;
}

// The first-launch screen has one button, "More options", which opens the menu with the guest item.
function moreOptions(welcome) {
  if (!welcome.querySelector(CODE) || welcome.querySelector(ITEM)) return null;
  const buttons = welcome.querySelectorAll("ytlr-button-renderer");
  return buttons.length === 1 ? buttons[0] : null;
}

let steps = 0;
let handled = null; // the screen already picked from (one pick per screen shown)
let opened = null; // the first-launch screen whose More options was pressed

function tick() {
  if (window.top !== window) return;
  const welcome = document.querySelector(WELCOME);
  if (!welcome || !welcome.isConnected) {
    handled = null;
    steps = 0;
    return;
  }
  if (handled === welcome) return;
  const focused = document.activeElement;
  if (!focused || !welcome.contains(focused)) return; // not drawn yet
  const more = moreOptions(welcome);
  if (more) {
    // Once per screen: the menu takes a moment to open.
    if (!more.contains(focused) || opened === welcome) return;
    opened = welcome;
    press(OK, "Enter");
    return;
  }
  const item = guestItem(welcome);
  if (!item) return;
  if (item.contains(focused)) {
    handled = welcome;
    steps = 0;
    press(OK, "Enter");
    console.log("CB2 youtube: watching as a guest (the account screen was skipped)");
    cb2Acted("youtube.guestSkip");
    return;
  }
  // Down to it, a press at a time, at most the menu's length.
  if (++steps > 8) {
    handled = welcome;
    console.log("CB2 youtube: couldn't reach Watch as guest");
    return;
  }
  press(DOWN, "ArrowDown");
}

if (window.top === window) setInterval(tick, 300);
