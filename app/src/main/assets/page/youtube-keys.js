// Keys in YouTube's TV app (youtube.com/tv), every page of it.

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

// The sidebar (the "guide"): each entry's element carries its data, whose icon names it whatever the
// language: WHAT_TO_WATCH is Home, SIGN_IN the signed-out "Sign in" entry at the top.
const ENTRY = "ytlr-guide-entry-renderer";
const iconOf = (entry) => {
  try {
    return entry?.data?.icon?.iconType ?? null;
  } catch (e) {
    return null;
  }
};
const focusedEntry = () => document.activeElement?.closest?.(ENTRY) ?? null;

const BACK = 27; // the app sends the remote's Back as Escape (Service.backKey)
const UP = 38;
const DOWN = 40;
const OK = 13;

// Keys whose keydown was taken here: their keyup is taken too, so the page never sees half a press.
const taken = new Set();
function take(e) {
  e.preventDefault();
  e.stopImmediatePropagation();
  if (e.type === "keydown") taken.add(e.keyCode);
}
// True while this script presses a key for the page, which it lets through.
let pressing = false;
function press(keyCode, key) {
  const target = document.activeElement || document.body;
  pressing = true;
  try {
    for (const type of ["keydown", "keyup"]) {
      target.dispatchEvent(new KeyboardEvent(type, { key, keyCode, which: keyCode, bubbles: true, cancelable: true }));
    }
  } finally {
    pressing = false;
  }
}

// Back on Home in the sidebar has nowhere left to go, and YouTube answers it with its account screen
// ("Welcome back" for a guest, the profile picker when signed in), which takes several presses and a
// reload to get out of. There it leaves to the app's picker instead, as holding Back does.
function backAtHome(e) {
  if (e.keyCode !== BACK || iconOf(focusedEntry()) !== "WHAT_TO_WATCH") return false;
  take(e);
  console.log("CB2 youtube: Back on Home, leaving to the picker");
  try {
    cb2Mod.postMessage(JSON.stringify({ leave: true }));
  } catch (err) {}
  return true;
}

// The sidebar opens an entry's page as soon as the entry has the focus, so moving up past "Sign in"
// (signed out) swapped the page for the sign-in code screen. Up onto "Sign in" now only marks it;
// OK opens it, any other key leaves the focus where it was.
//
// The mark copies YouTube's own focus look: a light pill with dark text. YouTube draws that pill as
// an element of its own behind the entry's button (the entry's first child, a div), and colours the
// label and icon (and the lockup around them) with their own rules, so the entry that keeps the
// focus has its pill hidden and both entries' labels and icons are given the colour outright. Up
// to 0.9.7 only the buttons were styled: the focused entry kept its pill (two highlights) and
// "Sign in" was light on light.
let marked = null;
const MARK = [["background-color", "#f1f1f1"], ["color", "#0f0f0f"], ["border-radius", "0.75rem"]];
const UNMARK = [["background-color", "transparent"], ["color", "#f1f1f1"]];
const HIDDEN = [["visibility", "hidden"]];
const styled = [];
function style(el, rules) {
  if (!el?.style) return;
  for (const [name, value] of rules) el.style.setProperty(name, value, "important");
  styled.push([el, rules]);
}
// The entry's button styled as [rules], its label and icon in the same colour.
function styleEntry(entry, rules) {
  const button = entry.querySelector("ytlr-button") || entry;
  style(button, rules);
  const colour = rules.filter(([name]) => name === "color");
  for (const el of button.querySelectorAll("yt-formatted-string, yt-icon")) style(el, colour);
  return button;
}
function mark(entry) {
  marked = entry;
  styleEntry(entry, MARK);
  const current = focusedEntry();
  if (!current) return;
  const button = styleEntry(current, UNMARK);
  // YouTube's focus pill: the entry's children other than its button and its collapsed label.
  for (const child of current.children) {
    if (child !== button && !child.contains(button) && child.tagName !== "YT-FORMATTED-STRING") style(child, HIDDEN);
  }
}
function unmark() {
  marked = null;
  for (const [el, rules] of styled.splice(0)) for (const [name] of rules) el.style.removeProperty(name);
}
function entryAbove(entry) {
  const entries = [...document.querySelectorAll(ENTRY)];
  const i = entries.indexOf(entry);
  return i > 0 ? entries[i - 1] : null;
}
function signInNeedsOk(e) {
  if (marked) {
    if (!marked.isConnected || focusedEntry() === null) {
      unmark();
      return false;
    }
    if (e.keyCode === OK) {
      take(e);
      unmark();
      // The page moves the focus up onto "Sign in" itself, which opens it.
      press(UP, "ArrowUp");
      return true;
    }
    if (e.keyCode === UP || e.keyCode === DOWN || e.keyCode === BACK) {
      // Nothing above "Sign in"; Down and Back return to the entry that still has the focus.
      take(e);
      unmark();
      return true;
    }
    unmark();
    return false;
  }
  if (e.keyCode !== UP) return false;
  const current = focusedEntry();
  const above = current && entryAbove(current);
  if (!above || iconOf(above) !== "SIGN_IN") return false;
  take(e);
  mark(above);
  return true;
}

window.addEventListener("keydown", (e) => {
  if (window.top !== window || pressing) return;
  if (signInNeedsOk(e) || backAtHome(e)) return;
}, true);
window.addEventListener("keyup", (e) => {
  if (pressing || !taken.delete(e.keyCode)) return;
  e.preventDefault();
  e.stopImmediatePropagation();
}, true);
