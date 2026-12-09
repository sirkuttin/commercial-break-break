// A minimal fake browser for the page-script tests (tools/test-pages.mjs): just enough DOM, events,
// timers and fetch Response for the app's page scripts (app/src/main/assets/page) to run in Node's
// vm, the way ServiceActivity.addPageAssets adds them to a page. Not a browser: selectors are
// simple ones only (a tag or *, [attr], [attr=value], [attr*=value], #id, .class, and comma lists), layout is a
// fixed box for every element not hidden, and time only moves when a test says so (clock.advance).

import vm from "node:vm";

// ---- Events ------------------------------------------------------------------------------------

export class Event {
  constructor(type, init = {}) {
    this.type = type;
    this.bubbles = Boolean(init.bubbles);
    this.cancelable = Boolean(init.cancelable);
    this.isTrusted = Boolean(init.isTrusted);
    this.target = null;
    this.currentTarget = null;
    this.defaultPrevented = false;
    this._stop = false;
    this._stopNow = false;
  }
  stopPropagation() {
    this._stop = true;
  }
  stopImmediatePropagation() {
    this._stop = true;
    this._stopNow = true;
  }
  preventDefault() {
    if (this.cancelable) this.defaultPrevented = true;
  }
}

export class KeyboardEvent extends Event {
  constructor(type, init = {}) {
    super(type, { bubbles: true, cancelable: true, ...init });
    this.key = init.key ?? "";
    this.keyCode = init.keyCode ?? 0;
    this.repeat = Boolean(init.repeat);
  }
}

export class MouseEvent extends Event {
  constructor(type, init = {}) {
    super(type, init);
    this.clientX = init.clientX ?? 0;
    this.clientY = init.clientY ?? 0;
    this.movementX = init.movementX ?? 0;
    this.movementY = init.movementY ?? 0;
  }
}

export class PointerEvent extends MouseEvent {
  constructor(type, init = {}) {
    super(type, init);
    this.pointerType = init.pointerType ?? "";
  }
}

export class MessageEvent extends Event {
  constructor(type, init = {}) {
    super(type, init);
    this.data = init.data;
  }
}

export class EventTarget {
  constructor() {
    this._listeners = [];
  }
  addEventListener(type, listener, options) {
    if (!listener) return;
    const capture = typeof options === "boolean" ? options : Boolean(options?.capture);
    const once = typeof options === "object" && Boolean(options?.once);
    if (this._listeners.some((l) => l.type === type && l.listener === listener && l.capture === capture)) return;
    this._listeners.push({ type, listener, capture, once });
  }
  removeEventListener(type, listener, options) {
    const capture = typeof options === "boolean" ? options : Boolean(options?.capture);
    this._listeners = this._listeners.filter((l) => !(l.type === type && l.listener === listener && l.capture === capture));
  }
  // The path from the window down to this target (the window, the document, then the elements).
  _path() {
    return [this];
  }
  dispatchEvent(event) {
    event.target = this;
    const path = this._path();
    const run = (node, phase) => {
      for (const l of [...node._listeners]) {
        if (l.type !== event.type) continue;
        if (phase === "capture" && !l.capture) continue;
        if (phase === "bubble" && l.capture) continue;
        if (l.once) node.removeEventListener(l.type, l.listener, l.capture);
        event.currentTarget = node;
        if (typeof l.listener === "function") l.listener.call(node, event);
        else l.listener.handleEvent(event);
        if (event._stopNow) return;
      }
    };
    // Capture: from the top down to the target's parent.
    for (let i = 0; i < path.length - 1 && !event._stop; i++) run(path[i], "capture");
    // At the target: its listeners in the order added.
    if (!event._stop) run(this, "target");
    // Bubble: back up.
    if (event.bubbles) for (let i = path.length - 2; i >= 0 && !event._stop; i--) run(path[i], "bubble");
    return !event.defaultPrevented;
  }
}

// ---- Nodes -------------------------------------------------------------------------------------

export class Node extends EventTarget {
  constructor() {
    super();
    this.parentNode = null;
    this.childNodes = [];
    this.ownerDocument = null;
  }
  get parentElement() {
    return this.parentNode instanceof Element ? this.parentNode : null;
  }
  get isConnected() {
    let node = this;
    while (node.parentNode) node = node.parentNode;
    return node instanceof Document;
  }
  get textContent() {
    return this.childNodes.map((c) => c.textContent).join("");
  }
  set textContent(value) {
    for (const c of [...this.childNodes]) this.removeChild(c);
    if (value) this.appendChild(new Text(String(value), this.ownerDocument));
  }
  get children() {
    return this.childNodes.filter((c) => c instanceof Element);
  }
  get childElementCount() {
    return this.children.length;
  }
  appendChild(child) {
    if (child.parentNode) child.parentNode.removeChild(child);
    child.parentNode = this;
    this.childNodes.push(child);
    mutated(this);
    return child;
  }
  removeChild(child) {
    const i = this.childNodes.indexOf(child);
    if (i < 0) throw new Error("not a child");
    this.childNodes.splice(i, 1);
    child.parentNode = null;
    mutated(this);
    return child;
  }
  remove() {
    this.parentNode?.removeChild(this);
  }
  contains(other) {
    for (let node = other; node; node = node.parentNode) if (node === this) return true;
    return false;
  }
  // Only DOCUMENT_POSITION_FOLLOWING (4) and PRECEDING (2), by document order.
  compareDocumentPosition(other) {
    let root = this;
    while (root.parentNode) root = root.parentNode;
    const order = [root, ...root._descendants()];
    return order.indexOf(other) > order.indexOf(this) ? 4 : 2;
  }
  _path() {
    const path = [];
    for (let node = this; node; node = node.parentNode) path.unshift(node);
    // Events in the document reach the window too.
    if (path[0] instanceof Document && path[0].defaultView) path.unshift(path[0].defaultView._target);
    return path;
  }
  *_descendants() {
    for (const child of this.children) {
      yield child;
      yield* child._descendants();
    }
  }
  querySelectorAll(selector) {
    const match = compile(selector);
    return [...this._descendants()].filter(match);
  }
  querySelector(selector) {
    const match = compile(selector);
    for (const el of this._descendants()) if (match(el)) return el;
    return null;
  }
}

export class Text extends Node {
  constructor(data, doc) {
    super();
    this.data = data;
    this.ownerDocument = doc;
  }
  get textContent() {
    return this.data;
  }
}

export class Element extends Node {
  constructor(tagName, doc) {
    super();
    this.tagName = tagName.toUpperCase();
    this.localName = tagName.toLowerCase();
    this.ownerDocument = doc;
    this.attributes = new Map();
    this.scrollTop = 0;
  }
  getAttribute(name) {
    return this.attributes.has(name) ? this.attributes.get(name) : null;
  }
  setAttribute(name, value) {
    this.attributes.set(name, String(value));
    mutated(this);
  }
  hasAttribute(name) {
    return this.attributes.has(name);
  }
  removeAttribute(name) {
    this.attributes.delete(name);
    mutated(this);
  }
  get id() {
    return this.getAttribute("id") ?? "";
  }
  get className() {
    return this.getAttribute("class") ?? "";
  }
  get classList() {
    const el = this;
    const names = () => el.className.split(/\s+/).filter(Boolean);
    return {
      contains: (name) => names().includes(name),
      add: (...add) => el.setAttribute("class", [...new Set([...names(), ...add])].join(" ")),
      remove: (...gone) => el.setAttribute("class", names().filter((n) => !gone.includes(n)).join(" ")),
    };
  }
  get dataset() {
    const out = {};
    for (const [name, value] of this.attributes) {
      if (name.startsWith("data-")) out[name.slice(5).replace(/-([a-z])/g, (_, c) => c.toUpperCase())] = value;
    }
    return out;
  }
  get innerText() {
    return this.textContent;
  }
  matches(selector) {
    return compile(selector)(this);
  }
  closest(selector) {
    const match = compile(selector);
    for (let el = this; el instanceof Element; el = el.parentNode) if (match(el)) return el;
    return null;
  }
  // Every element not hidden (by a hidden attribute on it or an ancestor) and in the document has
  // the same box, 200 by 50 at the top left: enough for scripts that only check that something is
  // shown. A data-box="left,top,width,height" attribute gives it a place, for those that look at where.
  getBoundingClientRect() {
    let shown = this.isConnected;
    for (let el = this; el instanceof Element; el = el.parentNode) if (el.hasAttribute("hidden")) shown = false;
    const box = this.getAttribute("data-box");
    const [left, top, width, height] = !shown ? [0, 0, 0, 0] : box ? box.split(",").map(Number) : [0, 0, 200, 50];
    return { x: left, y: top, left, top, width, height, right: left + width, bottom: top + height };
  }
  click() {
    this.dispatchEvent(new Event("click", { bubbles: true, cancelable: true }));
  }
  focus() {
    if (this.ownerDocument) this.ownerDocument.activeElement = this;
  }
  blur() {
    if (this.ownerDocument?.activeElement === this) this.ownerDocument.activeElement = null;
  }
  scrollIntoView() {}
  // A list that scrolls: data-scroll="contentHeight" makes it taller inside than its data-box, with
  // overflow-y auto (see getComputedStyle); scrollTop is kept as set.
  get scrollHeight() {
    const scroll = this.getAttribute("data-scroll");
    return scroll ? Number(scroll) : this.clientHeight;
  }
  get clientHeight() {
    return this.getBoundingClientRect().height;
  }
  // A row that scrolls sideways: data-scroll-x="contentWidth" (overflow-x auto, see getComputedStyle).
  // Nothing moves: scrollBy only notes what it was asked (in scrolledBy).
  get scrollWidth() {
    const scroll = this.getAttribute("data-scroll-x");
    return scroll ? Number(scroll) : this.clientWidth;
  }
  get clientWidth() {
    return this.getBoundingClientRect().width;
  }
  scrollBy(options) {
    (this.scrolledBy ||= []).push(options.left ?? 0);
  }
}

export class HTMLElement extends Element {
  /** An input's or button's type attribute. */
  get type() {
    return this.getAttribute("type") ?? "";
  }
  /** The style attribute as a declaration list (see StyleDeclaration). */
  get style() {
    return new StyleDeclaration(this);
  }
}

/**
 * An element's inline style, read from and written to its style attribute ("name: value !important;
 * ..."), in the order the properties were first set, as a browser keeps it. Values are kept as
 * written: no shorthands, no colour normalising.
 */
export class StyleDeclaration {
  constructor(el) {
    this._el = el;
  }
  _read() {
    const props = new Map();
    for (const part of String(this._el.getAttribute("style") ?? "").split(";")) {
      const i = part.indexOf(":");
      if (i < 0) continue;
      const name = part.slice(0, i).trim().toLowerCase();
      let value = part.slice(i + 1).trim();
      const important = value.endsWith("!important");
      if (important) value = value.slice(0, -"!important".length).trim();
      if (name) props.set(name, { value, priority: important ? "important" : "" });
    }
    return props;
  }
  _write(props) {
    const text = [...props].map(([name, p]) => `${name}: ${p.value}${p.priority ? " !important" : ""};`).join(" ");
    this._el.setAttribute("style", text);
  }
  getPropertyValue(name) {
    return this._read().get(name)?.value ?? "";
  }
  getPropertyPriority(name) {
    return this._read().get(name)?.priority ?? "";
  }
  setProperty(name, value, priority = "") {
    const props = this._read();
    if (value === "" || value == null) props.delete(name);
    else props.set(name, { value: String(value), priority: priority === "important" ? "important" : "" });
    this._write(props);
  }
  removeProperty(name) {
    const props = this._read();
    const old = props.get(name)?.value ?? "";
    props.delete(name);
    this._write(props);
    return old;
  }
  get cssText() {
    return this._el.getAttribute("style") ?? "";
  }
}

/** A video or audio element: plays when told to, and sends the media events (which don't bubble). */
export class HTMLMediaElement extends HTMLElement {
  constructor(tagName, doc) {
    super(tagName, doc);
    this.paused = true;
    this.ended = false;
    this.muted = false;
    this.volume = 1;
    this.duration = 600;
    this.currentTime = 0;
    this.playbackRate = 1;
    this.readyState = 4; // HAVE_ENOUGH_DATA
    this.srcObject = null;
    this._played = 0;
    this._playedSeconds = 10;
    this.seeking = false;
  }
  static HAVE_FUTURE_DATA = 3;
  get currentSrc() {
    return this.getAttribute("src") ?? "";
  }
  get poster() {
    return this.getAttribute("poster") ?? "";
  }
  /** Played at all (its TimeRanges' length), and for how long (one range from 0, _playedSeconds long). */
  get played() {
    return { length: this._played, start: () => 0, end: () => this._playedSeconds };
  }
  play() {
    if (this.paused) {
      this._played = 1;
      this.paused = false;
      this.dispatchEvent(new Event("play"));
      this.dispatchEvent(new Event("playing"));
    }
    return Promise.resolve();
  }
  pause() {
    if (!this.paused) {
      this.paused = true;
      this.dispatchEvent(new Event("pause"));
    }
  }
}

export class HTMLVideoElement extends HTMLMediaElement {}
export class HTMLAudioElement extends HTMLMediaElement {}

export class Document extends Node {
  constructor() {
    super();
    this.ownerDocument = this;
    this.readyState = "complete";
    this.title = "";
    this.activeElement = null;
    this.adoptedStyleSheets = [];
    this.defaultView = null;
    this._visibility = "visible";
    this._focused = true;
    this.documentElement = this.appendChild(this.createElement("html"));
    this.head = this.documentElement.appendChild(this.createElement("head"));
    this.body = this.documentElement.appendChild(this.createElement("body"));
  }
  get visibilityState() {
    return this._visibility;
  }
  get hidden() {
    return this._visibility === "hidden";
  }
  hasFocus() {
    return this._focused;
  }
  createElement(tag) {
    const name = tag.toLowerCase();
    if (name === "video") return new HTMLVideoElement(name, this);
    if (name === "audio") return new HTMLAudioElement(name, this);
    return new HTMLElement(name, this);
  }
  createTextNode(data) {
    return new Text(data, this);
  }
  getElementById(id) {
    return this.querySelector(`#${id}`);
  }
  /** The element drawn at the point: the last one in the document whose box has it (later and deeper is on top). */
  elementFromPoint(x, y) {
    let hit = null;
    for (const el of this.body._descendants()) {
      const r = el.getBoundingClientRect();
      if (r.width > 0 && r.height > 0 && x >= r.left && x < r.right && y >= r.top && y < r.bottom) hit = el;
    }
    return hit;
  }
}

export class CSSStyleSheet {
  replaceSync() {}
}

export class Navigator {}

// ---- Selectors ---------------------------------------------------------------------------------

function compile(selector) {
  const tests = selector.split(",").map((s) => s.trim()).map(compileComplex);
  return (el) => tests.some((t) => t(el));
}

/** A selector of compounds with descendant combinators (a b c). */
function compileComplex(part) {
  const compounds = [];
  let depth = 0, current = "";
  for (const ch of part) {
    if (ch === "[" || ch === "(") depth++;
    if (ch === "]" || ch === ")") depth--;
    if (/\s/.test(ch) && depth === 0) {
      if (current) compounds.push(current);
      current = "";
    } else current += ch;
  }
  if (current) compounds.push(current);
  const tests = compounds.map(compileCompound);
  const last = tests.pop();
  return (el) => {
    if (!last(el)) return false;
    // The rest must match ancestors, in order, from the nearest.
    let node = el.parentNode;
    for (let i = tests.length - 1; i >= 0; i--) {
      while (node instanceof Element && !tests[i](node)) node = node.parentNode;
      if (!(node instanceof Element)) return false;
      node = node.parentNode;
    }
    return true;
  };
}

function compileCompound(part) {
  const re = /^([a-zA-Z][a-zA-Z0-9-]*|\*)?((?:\[[^\]]+\]|#[\w-]+|\.[\w-]+|:not\((?:[^()]|\([^()]*\))*\))*)$/;
  const m = re.exec(part);
  if (!m) throw new Error(`fake DOM: unsupported selector "${part}"`);
  const tag = m[1] && m[1] !== "*" ? m[1].toUpperCase() : null;
  const checks = [];
  for (const [, attr, id, cls, not] of m[2].matchAll(/\[([^\]]+)\]|#([\w-]+)|\.([\w-]+)|:not\(((?:[^()]|\([^()]*\))*)\)/g)) {
    if (id) checks.push((el) => el.id === id);
    else if (cls) checks.push((el) => el.classList.contains(cls));
    else if (not !== undefined) {
      const inner = compileCompound(not.trim());
      checks.push((el) => !inner(el));
    } else {
      const a = /^\s*([\w-]+)\s*(?:(\*?=)\s*(?:"([^"]*)"|'([^']*)'|([^\s"']+))(\s+i)?)?\s*$/.exec(attr);
      if (!a) throw new Error(`fake DOM: unsupported attribute selector "[${attr}]"`);
      const [, name, op, v1, v2, v3, fold] = a;
      const value = v1 ?? v2 ?? v3;
      const norm = (v) => (fold ? v.toLowerCase() : v);
      const matches = op === "*=" ? (v) => norm(v).includes(norm(value)) : (v) => norm(v) === norm(value);
      checks.push((el) => el.hasAttribute(name) && (value === undefined || matches(el.getAttribute(name))));
    }
  }
  return (el) => el instanceof Element && (!tag || el.tagName === tag) && checks.every((c) => c(el));
}
// ---- HTML fixtures -----------------------------------------------------------------------------

const VOID = new Set(["area", "br", "col", "embed", "hr", "img", "input", "link", "meta", "source", "track", "wbr"]);

/** Parses a fixture's HTML (well-formed, no scripts) into [parent]. */
export function parseInto(parent, html) {
  const doc = parent.ownerDocument;
  const token = /<!--[\s\S]*?-->|<\/([\w-]+)\s*>|<([\w-]+)((?:\s+[^\s=>/]+(?:\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+))?)*)\s*(\/?)>|([^<]+)/g;
  const stack = [parent];
  for (const [, close, open, attrs, selfClose, text] of html.matchAll(token)) {
    const top = stack[stack.length - 1];
    if (close) {
      if (stack.length > 1) stack.pop();
    } else if (open) {
      const el = doc.createElement(open);
      for (const [, name, v1, v2, v3] of (attrs || "").matchAll(/([^\s=>/]+)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+)))?/g)) {
        el.attributes.set(name, v1 ?? v2 ?? v3 ?? "");
      }
      top.appendChild(el);
      if (!selfClose && !VOID.has(open.toLowerCase())) stack.push(el);
    } else if (text && text.trim()) {
      top.appendChild(doc.createTextNode(text.trim()));
    }
  }
  return parent;
}

// ---- Mutation observers ------------------------------------------------------------------------

let observers = [];
function mutated(node) {
  for (const o of observers) if (o._target && o._target.contains(node)) o._schedule();
}

export class MutationObserver {
  constructor(callback) {
    this._callback = callback;
    this._target = null;
    this._pending = false;
  }
  observe(target) {
    this._target = target;
    if (!observers.includes(this)) observers.push(this);
  }
  disconnect() {
    this._target = null;
    observers = observers.filter((o) => o !== this);
  }
  takeRecords() {
    return [];
  }
  _schedule() {
    if (this._pending) return;
    this._pending = true;
    queueMicrotask(() => {
      this._pending = false;
      if (this._target) this._callback([{ type: "childList" }], this);
    });
  }
}

// ---- Time --------------------------------------------------------------------------------------

/** Timers that run only when [advance] moves the clock. */
export class Clock {
  constructor() {
    this.now = 0;
    this.timers = new Map();
    this.next = 1;
  }
  setTimeout(fn, ms = 0, ...args) {
    const id = this.next++;
    this.timers.set(id, { at: this.now + Math.max(0, ms), fn, args, every: null });
    return id;
  }
  setInterval(fn, ms = 0, ...args) {
    const id = this.next++;
    this.timers.set(id, { at: this.now + Math.max(1, ms), fn, args, every: Math.max(1, ms) });
    return id;
  }
  clear(id) {
    this.timers.delete(id);
  }
  /** Moves the clock on by [ms], running each timer as it falls due. */
  async advance(ms) {
    const end = this.now + ms;
    for (;;) {
      await settle();
      let due = null;
      for (const [id, t] of this.timers) if (t.at <= end && (!due || t.at < due[1].at)) due = [id, t];
      if (!due) break;
      const [id, t] = due;
      this.now = t.at;
      if (t.every) t.at += t.every;
      else this.timers.delete(id);
      t.fn(...t.args);
    }
    this.now = end;
    await settle();
  }
}

/** Lets promises and microtasks (mutation observers) run. */
export async function settle() {
  for (let i = 0; i < 5; i++) await new Promise((resolve) => setImmediate(resolve));
}

// ---- The page ----------------------------------------------------------------------------------

/**
 * A fresh page at [url]: a vm context whose global is the window, with a document (optionally
 * holding [html] in its body), timers on a [Clock], a fetch Response, and the app's message
 * channels (cb2Mod for mods' "acted", cb2Media for background play, cb2NowPlaying for the TVs'
 * media session, cb2Pip for picture-in-picture's picture only) recording what is posted.
 */
export function page({ url = "https://example.com/", html = "", top = true } = {}) {
  observers = [];
  const clock = new Clock();
  const logs = [];
  const posted = { cb2Mod: [], cb2Media: [], cb2NowPlaying: [], cb2Pip: [], cb2Prime: [] };
  const document = new Document();
  const windowTarget = new EventTarget();
  const location = new URL(url);

  // The fetch Response the page reads its API answers with; json() parses the text itself (not
  // with the page's JSON.parse, which scripts wrap separately).
  const realParse = JSON.parse;
  class Response {
    constructor(body, init = {}) {
      this._body = typeof body === "string" ? body : JSON.stringify(body);
      this.status = init.status ?? 200;
      this.statusText = init.statusText ?? "";
      this.ok = this.status >= 200 && this.status < 300;
      this.headers = init.headers ?? {};
      this.url = "";
    }
    clone() {
      const copy = new Response(this._body, this);
      copy.url = this.url;
      return copy;
    }
    async json() {
      return realParse(this._body);
    }
    async text() {
      return this._body;
    }
  }

  function channel(name) {
    const target = new EventTarget();
    target.postMessage = (message) => posted[name].push(message);
    /** The app sends the page a message. */
    target.send = (data) => target.dispatchEvent(new MessageEvent("message", { data }));
    return target;
  }

  const globals = {
    console: { log: (...args) => logs.push(args.join(" ")), warn: (...args) => logs.push(args.join(" ")), error: (...args) => logs.push(args.join(" ")) },
    document,
    location,
    navigator: new Navigator(),
    Document,
    Navigator,
    Node,
    Element,
    HTMLElement,
    HTMLMediaElement,
    HTMLVideoElement,
    HTMLAudioElement,
    Text,
    Event,
    KeyboardEvent,
    MouseEvent,
    PointerEvent,
    MessageEvent,
    CSSStyleSheet,
    EventTarget,
    MutationObserver,
    Response,
    URL,
    URLSearchParams,
    setTimeout: (fn, ms, ...args) => clock.setTimeout(fn, ms, ...args),
    setInterval: (fn, ms, ...args) => clock.setInterval(fn, ms, ...args),
    clearTimeout: (id) => clock.clear(id),
    clearInterval: (id) => clock.clear(id),
    queueMicrotask,
    cb2Mod: channel("cb2Mod"),
    cb2Media: channel("cb2Media"),
    cb2NowPlaying: channel("cb2NowPlaying"),
    cb2Pip: channel("cb2Pip"),
    cb2Prime: channel("cb2Prime"),
    // Everything is shown, as getBoundingClientRect has it.
    // data-clip: hides what is outside its box (overflow hidden), as a card does.
    getComputedStyle: (el) => ({
      visibility: "visible",
      opacity: "1",
      overflowY: el?.hasAttribute?.("data-scroll") ? "auto" : el?.hasAttribute?.("data-clip") ? "hidden" : "visible",
      overflowX: el?.hasAttribute?.("data-scroll-x") ? "auto" : el?.hasAttribute?.("data-clip") ? "hidden" : "visible",
    }),
    Audio: class Audio extends HTMLAudioElement {
      constructor(src) {
        super("audio", document);
        if (src) this.setAttribute("src", src);
      }
    },
  };
  const context = vm.createContext(globals);
  // The context's global object is the window.
  const window = vm.runInContext("globalThis", context);
  window.window = window;
  window.self = window;
  window.top = top ? window : {};
  window.parent = window.top;
  window._target = windowTarget;
  window.scrollBy = () => {};
  window.addEventListener = windowTarget.addEventListener.bind(windowTarget);
  window.removeEventListener = windowTarget.removeEventListener.bind(windowTarget);
  window.dispatchEvent = windowTarget.dispatchEvent.bind(windowTarget);
  document.defaultView = window;
  if (html) parseInto(document.body, html);

  return {
    window,
    document,
    clock,
    logs,
    posted,
    /** Mods' acted reports (cb2Acted), by mod id. */
    acted: () => posted.cb2Mod.map((m) => realParse(m).acted),
    /** Runs a page script as the app adds it: in its own scope, after the mods' prelude. */
    run(source, mods = {}) {
      const prelude =
        `const cb2Mods = ${JSON.stringify(mods)};\n` +
        "const cb2Acted = (id) => { try { cb2Mod.postMessage(JSON.stringify({ acted: id })); } catch (e) {} };\n";
      vm.runInContext(`(() => {\n${prelude}${source}\n})();`, context);
    },
    /** Evaluates [code] in the page. */
    eval: (code) => vm.runInContext(code, context),
    /** The page is hidden (the app in the background) or shown, as WebView tells it. */
    setVisibility(state) {
      document._visibility = state;
      document.dispatchEvent(new Event("visibilitychange", { bubbles: true }));
    },
  };
}
