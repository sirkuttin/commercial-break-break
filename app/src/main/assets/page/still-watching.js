// "Are you still watching?" answered for you (the mods youtube.stillWatching, tubi.stillWatching and
// paramount.stillWatching): playback goes on instead of stopping after a while without a key press.
//
// - YouTube (TV interface and mobile site) pauses after long viewing with "Video paused. Continue
//   watching?", which its player takes from a youThereRenderer in the player response's messages
//   (the TV app reads messages.find(e => e.youThereRenderer)). That message is removed from the data,
//   so the question is never scheduled. Our own implementation; SmartTube (MIT) does the same job in
//   its native player.
// - Tubi's TV app shows "Are you still watching?" with one button, "Continue Watching" (with a
//   countdown); Paramount+'s TV app has a "still-watching" dialog (live TV after 3 hours). When the
//   question is on screen and the remote's focus is on a button that continues, it is pressed (both
//   apps act on keys, not clicks). Anything else on screen is left alone.

const youtube = /(^|\.)youtube\.com$/.test(location.hostname);
const service = youtube ? "youtube" : location.hostname.includes("tubi") ? "tubi" : "paramount";
const MOD = `${service}.stillWatching`;

if (youtube) {
  function filter(data) {
    try {
      if (data && typeof data === "object" && "responseContext" in data && Array.isArray(data.messages)) {
        const before = data.messages.length;
        data.messages = data.messages.filter((message) => !message?.youThereRenderer);
        if (data.messages.length < before) {
          console.log("CB2 still watching: removed YouTube's \"Continue watching?\" timer");
          cb2Acted(MOD);
        }
      }
    } catch (e) {}
    return data;
  }

  const parse = JSON.parse;
  JSON.parse = function (...args) {
    return filter(parse.apply(this, args));
  };
  const json = Response.prototype.json;
  Response.prototype.json = async function (...args) {
    return filter(await json.apply(this, args));
  };
  // The mobile site's first player response is assigned to a global in the HTML. youtube-ads.js may
  // already watch it (its setter is kept and fed the filtered value).
  const previous = Object.getOwnPropertyDescriptor(window, "ytInitialPlayerResponse");
  let value;
  Object.defineProperty(window, "ytInitialPlayerResponse", {
    configurable: true,
    enumerable: true,
    get: () => (previous?.get ? previous.get() : value),
    set: (next) => {
      value = filter(next);
      previous?.set?.(value);
    },
  });
} else {
  const QUESTION = /are you still (watching|there)|still watching\?/i;
  const CONTINUE = /^(continue( watching)?|yes|i'?m (still )?(here|watching)|keep watching)\b/i;

  function pressEnter(target) {
    for (const type of ["keydown", "keyup"]) {
      target.dispatchEvent(new KeyboardEvent(type, { key: "Enter", code: "Enter", keyCode: 13, which: 13, bubbles: true, cancelable: true }));
    }
  }

  // The focused button, or failing that the highlighted one (Tubi marks it with a class).
  function continueButton() {
    const focused = document.activeElement;
    if (focused && focused !== document.body && CONTINUE.test(focused.textContent.trim())) return focused;
    for (const el of document.querySelectorAll("button, [role=button], [class*=utton]")) {
      if (CONTINUE.test(el.textContent.trim()) && /focus|hover|active|selected/i.test(el.className)) return el;
    }
    return null;
  }

  let last = 0;
  setInterval(() => {
    if (!document.body || Date.now() - last < 5000 || !QUESTION.test(document.body.textContent || "")) return;
    const button = continueButton();
    if (!button) return;
    last = Date.now();
    console.log(`CB2 still watching: answered "${button.textContent.trim()}"`);
    pressEnter(button);
    cb2Acted(MOD);
  }, 1000);
}
