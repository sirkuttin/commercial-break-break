// Guards Pluto TV's favourite heart in the live guide (the pluto.favoriteGuard setting).
//
// Each channel row of the guide starts with the channel's logo, which takes the focus with a heart
// on it: OK there adds the channel to Pluto's favourites (or takes it off). It sits on the way
// between the category list and the programmes: Right from a category lands on it, and Left from
// a row's first programme stops on it before the categories. So OK pressed to play the channel
// after Right, or one Left short of the categories, favourited it. Here Left and Right pass over
// the logo: Right from the categories goes on to the channel's programme, Left from the first
// programme goes on to the categories. The heart stays reachable on purpose: hold Left (the
// remote's repeat) and the focus stops on the heart instead of going on to the categories; Up and
// Down there move along the hearts, Right goes back to the programmes, as before.
//
// Pluto's focus is in its page state, not the document's: the focused logo shows an element with
// the CSS module class "LiveEpgChannelLogo_focusRing…" inside the logo (focus id data-fcsid
// "epg-tile-<category>-<channel>-channel-logo"), a focused programme "ListingTile_focused…", the
// focused category "CategoryNavItem_focused…" under the list's focus id "epg-category-list". Seen
// in Pluto's lg-webos build, 8 Dec 2026. Pluto reads its keys at the document, so the extra Left
// or Right is sent there. Should the class names change, nothing is skipped.

if (window !== window.top) return;

const MOD = "pluto.favoriteGuard";
const LIST = '[data-fcsid="epg-category-list"]';
const LEFT = 37;
const RIGHT = 39;
const WAIT_MS = 2000; // how long Pluto may take to move its focus (a category loads its rows first)

function where() {
  const ring = document.querySelector('[class*="LiveEpgChannelLogo_focusRing"]');
  if (ring && /-channel-logo$/.test(ring.closest("[data-fcsid]")?.getAttribute("data-fcsid") || "")) return "logo";
  if (document.querySelector('[class*="ListingTile_focused"]')) return "programme";
  const list = document.querySelector(LIST);
  if (list && [...list.querySelectorAll("button")].some((b) => /(^|\s)CategoryNavItem_focused/.test(b.className))) return "category";
  return null;
}

function send(keyCode) {
  const key = keyCode === LEFT ? "ArrowLeft" : "ArrowRight";
  for (const type of ["keydown", "keyup"]) {
    document.dispatchEvent(new KeyboardEvent(type, { key, code: key, keyCode, which: keyCode, bubbles: true, cancelable: true }));
  }
}

let watch = 0;

// After [keyCode]: if Pluto's focus stops on a logo, one more [keyCode] takes it past.
// Right into a category just chosen lands while Pluto loads that category's rows: the extra Right
// can be lost and the focus put back on the new first logo, so it is sent again (up to 3 times,
// RESEND_MS apart) until the focus is off the logo or WAIT_MS has passed.
const RESEND_MS = 350;
const TICK_MS = 40;
function passOver(keyCode) {
  clearInterval(watch);
  let ticks = 0;
  let sent = 0;
  let last = -RESEND_MS;
  watch = setInterval(() => {
    const t = ++ticks * TICK_MS;
    if (t >= WAIT_MS) {
      clearInterval(watch);
      return;
    }
    // Not moved yet, moved past the logo, or just sent: wait (the deadline ends the watch).
    if (where() !== "logo" || sent >= 3 || t - last < RESEND_MS) return;
    send(keyCode);
    last = t;
    if (!sent++) {
      console.log(`CB2 pluto: passed over the favourite heart (${keyCode === LEFT ? "Left" : "Right"})`);
      cb2Acted(MOD);
    }
  }, TICK_MS);
}

let leftFrom = null; // a Left pressed on a programme, until it is let go: { held }

window.addEventListener("keydown", (event) => {
  if (!event.isTrusted) return;
  clearInterval(watch); // a key of the user's own: the focus is theirs again
  if (event.keyCode !== LEFT) leftFrom = null;
  if (event.keyCode !== LEFT && event.keyCode !== RIGHT) return;
  // Held Left: another keydown before the keyup (WebView doesn't always mark it as a repeat). The
  // focus stops on the heart; Pluto's next step would be the categories.
  if (event.keyCode === LEFT && (event.repeat || leftFrom)) {
    if (leftFrom) leftFrom.held = true;
    if (leftFrom && where() === "logo") {
      event.preventDefault();
      event.stopImmediatePropagation();
    }
    return;
  }
  clearInterval(watch);
  leftFrom = null;
  const from = where();
  if (event.keyCode === RIGHT && from === "category") passOver(RIGHT);
  else if (event.keyCode === LEFT && from === "programme") leftFrom = { held: false };
}, true);

// A Left let go before the remote repeated it is one step: past the heart, if it stops there.
window.addEventListener("keyup", (event) => {
  if (!event.isTrusted || event.keyCode !== LEFT || !leftFrom) return;
  const { held } = leftFrom;
  leftFrom = null;
  if (!held) passOver(LEFT);
}, true);
