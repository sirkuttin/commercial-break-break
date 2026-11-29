// Presses the TV app's own "Skip Intro" / "Skip Recap" button as soon as it shows (the mods
// tubi.skipIntro and paramount.skipIntro). With the mod's "Next episode at the credits" option on, it
// also presses "Skip Credits" / "Next Episode" when the credits start; that is off by default.
//
// Both apps have these buttons in their players (Tubi: "Skip Intro", "Skip Recap", "Skip Credits",
// "Next Episode in Ns"; Paramount+: its skip_intro_enabled feature). They act on remote keys: the
// button is pressed with Enter once the app has put its highlight on it (it does as it appears), and
// clicked otherwise.

const MOD = location.hostname.includes("tubi") ? "tubi.skipIntro" : "paramount.skipIntro";
const options = cb2Mods[MOD] || {};
const LABELS = options.next === "on"
  ? /^(skip (intro|recap|credits)|next episode( in \d+s?)?|play next( episode)?)$/i
  : /^skip (intro|recap)$/i;

function pressEnter(target) {
  for (const type of ["keydown", "keyup"]) {
    target.dispatchEvent(new KeyboardEvent(type, { key: "Enter", code: "Enter", keyCode: 13, which: 13, bubbles: true, cancelable: true }));
  }
}

function visible(el) {
  const rect = el.getBoundingClientRect();
  return rect.width > 0 && rect.height > 0 && getComputedStyle(el).visibility !== "hidden";
}

// The innermost element with the label, and the button around it.
function findButton() {
  for (const el of document.querySelectorAll("button, [role=button], [tabindex], div, span")) {
    if (el.childElementCount === 0 && LABELS.test(el.textContent.trim()) && visible(el)) {
      return el.closest("button, [role=button], [tabindex]") || el.parentElement || el;
    }
  }
  return null;
}

let pressed = null; // the button last pressed, and when
setInterval(() => {
  const button = findButton();
  if (!button) {
    pressed = null;
    return;
  }
  if (pressed?.button === button && Date.now() - pressed.time < 3000) return;
  const highlighted = button.contains(document.activeElement) || /focus|hover|selected|active/i.test(button.className);
  console.log(`CB2 skip intro: pressed "${button.textContent.trim()}"`);
  if (highlighted) pressEnter(document.activeElement && button.contains(document.activeElement) ? document.activeElement : button);
  else button.click();
  pressed = { button, time: Date.now() };
  cb2Acted(MOD);
}, 500);
