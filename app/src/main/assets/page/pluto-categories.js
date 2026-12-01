// Faster category browsing in Pluto TV's live guide (the pluto.fastCategories setting).
//
// Pluto's category list (left of the live guide) loads a category's channel rows as soon as the
// focus lands on it: 4 to 8 requests and 1 to 2 s of busy page per step, and presses made meanwhile
// are lost (5 quick Downs moved one category). So while Pluto's focus is in that list, Up and Down
// are taken here instead: our own ring moves through the categories at once, and when the presses
// stop (SETTLE_MS) the final category is clicked, which is how Pluto's list takes the LG remote's
// pointer: its focus and rows go to that category alone. Any other key first commits the category
// chosen so far, then goes on to Pluto (Right then enters that category's rows).
//
// Pluto's own focus is in its page state, not the document's: the focused category's button has
// its CSS module class "CategoryNavItem_focused…", the categories are the buttons under the list's
// focus id (data-fcsid "epg-category-list"), each with its slug (data-category-slug).

if (window !== window.top) return;

const SETTLE_MS = 350;
const LIST = '[data-fcsid="epg-category-list"]';
const RING = "cb2-category-ring";
const DIM = "cb2-category-dim";

let target = null; // the button our ring is on while presses are pending
let timer = 0;
let shift = 0; // px the list is moved by us, so the ring stays where Pluto keeps its focus
let body = null; // the list's moving element (Pluto's transform on it)

function buttons() {
  const list = document.querySelector(LIST);
  return list ? [...list.querySelectorAll("button[data-category-slug]")] : [];
}

function plutoFocused(all) {
  return all.find((b) => /(^|\s)CategoryNavItem_focused/.test(b.className)) || null;
}

function style() {
  if (document.getElementById("cb2-category-style")) return;
  const css = document.createElement("style");
  css.id = "cb2-category-style";
  css.textContent =
    `.${RING}{outline:4px solid #ffd400 !important;outline-offset:2px;border-radius:6px;opacity:1 !important}` +
    `.${DIM}{opacity:.55 !important}`;
  (document.head || document.documentElement).appendChild(css);
}

function moveList(by) {
  body = body || document.querySelector(LIST)?.closest('[data-testid="transition-body"]');
  if (!body) return;
  shift += by;
  body.style.translate = shift ? `0 ${shift}px` : "";
}

function clearMarks() {
  for (const el of document.querySelectorAll(`.${RING}, .${DIM}`)) el.classList.remove(RING, DIM);
  if (body) body.style.translate = "";
  shift = 0;
  body = null;
}

function show(next, from) {
  style();
  for (const el of document.querySelectorAll(`.${RING}`)) el.classList.remove(RING);
  if (next === from) from.classList.remove(DIM);
  else from.classList.add(DIM);
  next.classList.add(RING);
  // Pluto keeps its focused category at one height and moves the list under it: do the same.
  const now = (target || from).getBoundingClientRect().top;
  moveList(now - next.getBoundingClientRect().top);
}

function commit() {
  clearTimeout(timer);
  timer = 0;
  const chosen = target;
  target = null;
  clearMarks();
  if (!chosen) return;
  const all = buttons();
  if (chosen.isConnected && chosen !== plutoFocused(all)) chosen.click();
}

function onKey(event) {
  if (!event.isTrusted) return;
  const up = event.key === "ArrowUp" || event.keyCode === 38;
  const down = event.key === "ArrowDown" || event.keyCode === 40;
  if (!up && !down) {
    if (target && event.type === "keydown") commit();
    return;
  }
  const all = buttons();
  const focused = plutoFocused(all);
  if (!focused) {
    if (target) commit();
    return;
  }
  if (event.type !== "keydown") {
    // Pluto's half of a press we took.
    if (target) { event.stopImmediatePropagation(); event.preventDefault(); }
    return;
  }
  const at = all.indexOf(target || focused);
  const next = all[at + (down ? 1 : -1)];
  if (!next) {
    // The list's end (or the first category, where Up is Pluto's): Pluto's own, unless we hold
    // presses, then it stays put.
    if (target) { event.stopImmediatePropagation(); event.preventDefault(); }
    return;
  }
  event.stopImmediatePropagation();
  event.preventDefault();
  show(next, focused);
  target = next;
  clearTimeout(timer);
  timer = setTimeout(commit, SETTLE_MS);
}

for (const type of ["keydown", "keyup", "keypress"]) window.addEventListener(type, onKey, true);
