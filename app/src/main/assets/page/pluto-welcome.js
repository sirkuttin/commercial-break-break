// Skips Pluto TV's welcome screen ("Stream now. Pay never.") by choosing "Not Now", which opens
// Pluto's home (the live guide, a channel focused) as that button does.
//
// Pluto's TV app sends each launch to its sign-up slides (its upsell route, "regwall" in its code)
// before the home screen. Its "Not Now" button is found by Pluto's own test id for it,
// "homepage-button", inside the slides' button group, "cta-buttons", so any language works; the
// English label is only a fallback should the id change. Pluto's router keeps the address as it
// is, so the launch's screen is told from the same slides opened later by the user (from a premium
// channel) by coming first: the watch ends after a skip, at the user's first key press elsewhere,
// or after a minute.

if (window !== window.top) return;

const MOD = "pluto.skipWelcome";
const WATCH_MS = 60000;

function shown(el) {
  const box = el?.getBoundingClientRect();
  return !!box && box.width > 0 && box.height > 0;
}

function notNowButton() {
  const group = document.querySelector('[data-testid="cta-buttons"]');
  if (!group) return null;
  const byId = group.querySelector('[data-testid="homepage-button"]');
  if (byId) return byId;
  for (const el of group.querySelectorAll("*")) {
    if (el.childElementCount === 0 && /^not now$/i.test(el.textContent.trim())) {
      return el.closest("button, [role=button], [tabindex]") || el.parentElement;
    }
  }
  return null;
}

// Pluto's buttons take a click as the LG remote's pointer does, which runs the button's own action
// (the remote's focus is Pluto's own, not the page's). Clicked once a step until the screen has
// gone, in case the first comes before the button is ready.
function skip() {
  if (!notNowButton()) return false;
  let presses = 0;
  const timer = setInterval(() => {
    const button = notNowButton();
    if (!button || ++presses > 20) {
      clearInterval(timer);
      if (!button) cb2Acted(MOD);
      return;
    }
    if (shown(button)) button.click();
  }, 400);
  return true;
}

function watchForWelcome() {
  const observer = new MutationObserver(() => {
    if (skip()) stop();
  });
  // A key pressed with no welcome screen up is the user at work in Pluto: whatever slides come
  // after are theirs.
  const onKey = (event) => {
    if (event.isTrusted && !notNowButton()) stop();
  };
  function stop() {
    observer.disconnect();
    window.removeEventListener("keydown", onKey, true);
  }
  if (!skip()) {
    observer.observe(document.documentElement, { childList: true, subtree: true });
    window.addEventListener("keydown", onKey, true);
    setTimeout(stop, WATCH_MS);
  }
}

if (document.readyState === "loading") {
  document.addEventListener("DOMContentLoaded", watchForWelcome, { once: true });
} else {
  watchForWelcome();
}
