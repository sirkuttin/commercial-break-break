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
  console.log("CB2 choosing Watch as Guest");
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
