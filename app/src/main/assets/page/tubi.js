// Skips Tubi's welcome screen by choosing "Watch as Guest" (sign in later from Tubi's menu).

const GUEST_LABEL = "Watch as Guest";

function findGuestButton() {
  for (const el of document.querySelectorAll("button, a, [role=button], [tabindex], div, span")) {
    if (el.childElementCount === 0 && el.textContent.trim() === GUEST_LABEL) {
      // Tubi's buttons are plain divs: the label's parent carries the highlight.
      return el.closest("button, a, [role=button], [tabindex]") || el.parentElement;
    }
  }
  return null;
}

// The remote's highlight on a button (Tubi marks it with an ott-button--hover class).
function isHighlighted(button) {
  return /hover|focused/i.test(button.className);
}

function pressKey(key, keyCode) {
  for (const type of ["keydown", "keyup"]) {
    document.activeElement.dispatchEvent(
      new KeyboardEvent(type, { key, code: key, keyCode, which: keyCode, bubbles: true, cancelable: true })
    );
  }
}

// Tubi's TV app acts on remote keys rather than clicks, and ignores them for a moment after the
// screen appears (keys sent at once did nothing in WebView). So keep pressing, once a step:
// Down until "Watch as Guest" is highlighted (it starts on "Continue with Amazon", above), then
// select, until the screen is gone. Select is only pressed with the guest button highlighted.
function chooseGuest() {
  if (!findGuestButton()) return false;
  let presses = 0;
  const timer = setInterval(() => {
    const button = findGuestButton();
    if (!button || ++presses > 30) {
      clearInterval(timer);
      return;
    }
    if (isHighlighted(button)) pressKey("Enter", 13);
    else pressKey("ArrowDown", 40);
  }, 500);
  return true;
}

// The welcome screen is drawn after the app starts, so watch for it for a short while.
function watchForWelcome() {
  const observer = new MutationObserver(() => {
    if (chooseGuest()) observer.disconnect();
  });
  if (!chooseGuest()) {
    observer.observe(document.documentElement, { childList: true, subtree: true });
    setTimeout(() => observer.disconnect(), 30000);
  }
}

// Added as the page starts, before the document has any content.
if (document.readyState === "loading") {
  document.addEventListener("DOMContentLoaded", watchForWelcome, { once: true });
} else {
  watchForWelcome();
}
