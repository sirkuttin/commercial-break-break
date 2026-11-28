// GeckoView delivers the remote's media keys with keyCode 0, but TV web apps recognize them by
// keyCode. Re-send them with the codes each app expects: an Android/Fire TV's codes, except on
// Pluto, whose TV app (on a device it doesn't recognize) maps play/pause, fast-forward and rewind
// to the keyboard keys D, F and S.
const PLUTO = location.hostname.endsWith(".pluto.tv");
const KEYS = PLUTO
  ? { MediaPlayPause: ["MediaPlayPause", 68], MediaFastForward: ["MediaFastForward", 70], MediaRewind: ["MediaRewind", 83] }
  : {
      MediaPlayPause: ["MediaPlayPause", 179],
      MediaFastForward: ["MediaFastForward", 228],
      MediaRewind: ["MediaRewind", 227],
      // A game controller's Start button on YouTube (see Service.startKey). GeckoView drops
      // Android's search key, so Start arrives as MediaTopMenu; YouTube opens search on BrowserSearch.
      MediaTopMenu: ["BrowserSearch", 170],
    };

for (const type of ["keydown", "keyup"]) {
  window.addEventListener(type, (e) => {
    const resend = KEYS[e.key];
    if (!resend || e.keyCode !== 0) return;
    const [key, keyCode] = resend;
    e.preventDefault();
    e.stopImmediatePropagation();
    e.target.dispatchEvent(new KeyboardEvent(type, { key, keyCode, which: keyCode, bubbles: true, cancelable: true }));
  }, true);
}
