// Skips Tubi's welcome screen by choosing "Watch as Guest" (sign in later from Tubi's menu).

const GUEST_LABEL = "Watch as Guest";

function findGuestButton() {
  for (const el of document.querySelectorAll("button, a, [role=button], [tabindex], div, span")) {
    if (el.childElementCount === 0 && el.textContent.trim() === GUEST_LABEL) {
      return el.closest("button, a, [role=button], [tabindex]") || el;
    }
  }
  return null;
}

function pressKey(key, keyCode) {
  for (const type of ["keydown", "keyup"]) {
    document.activeElement.dispatchEvent(
      new KeyboardEvent(type, { key, code: key, keyCode, which: keyCode, bubbles: true, cancelable: true })
    );
  }
}

function chooseGuest() {
  const button = findGuestButton();
  if (!button) return false;
  console.log("braveTV choosing Watch as Guest");
  button.click();
  // Tubi's TV app acts on remote keys rather than clicks: focus starts on the button above,
  // so if the click did nothing, move down to "Watch as Guest" and press select.
  setTimeout(() => {
    if (findGuestButton()) {
      pressKey("ArrowDown", 40);
      setTimeout(() => pressKey("Enter", 13), 300);
    }
  }, 700);
  return true;
}

// Diagnostics: report what the player is playing (ad videos come from ark.tubi.video).
setInterval(() => {
  for (const v of document.querySelectorAll("video")) {
    if (!v.paused) console.log(`braveTV video t=${Math.round(v.currentTime)}/${Math.round(v.duration)} src=${v.currentSrc.slice(0, 60)}`);
  }
}, 10000);

// GeckoView delivers the remote's media keys with keyCode 0, but Tubi's Fire TV build
// recognizes them only by the keyCodes a Fire TV sends. Re-send them with those codes.
const MEDIA_KEY_CODES = { MediaPlayPause: 179, MediaFastForward: 228, MediaRewind: 227 };

for (const type of ["keydown", "keyup"]) {
  window.addEventListener(type, (e) => {
    const keyCode = MEDIA_KEY_CODES[e.key];
    if (!keyCode || e.keyCode !== 0) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    e.target.dispatchEvent(new KeyboardEvent(type, { key: e.key, keyCode, which: keyCode, bubbles: true, cancelable: true }));
  }, true);
}

// The welcome screen is drawn after the app starts, so watch for it for a short while.
const observer = new MutationObserver(() => {
  if (chooseGuest()) observer.disconnect();
});
if (!chooseGuest()) {
  observer.observe(document.documentElement, { childList: true, subtree: true });
  setTimeout(() => observer.disconnect(), 30000);
}
