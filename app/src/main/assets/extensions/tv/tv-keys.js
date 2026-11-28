// GeckoView delivers the remote's media keys with keyCode 0, but TV web apps recognize them
// by keyCode. Re-send them with the codes each app expects: an Android/Fire TV's codes, except
// on Pluto, whose TV app (on a device it doesn't recognize) maps play/pause, fast-forward and
// rewind to the keyboard keys D, F and S.
const MEDIA_KEY_CODES = location.hostname.endsWith(".pluto.tv")
  ? { MediaPlayPause: 68, MediaFastForward: 70, MediaRewind: 83 }
  : { MediaPlayPause: 179, MediaFastForward: 228, MediaRewind: 227 };

for (const type of ["keydown", "keyup"]) {
  window.addEventListener(type, (e) => {
    const keyCode = MEDIA_KEY_CODES[e.key];
    if (!keyCode || e.keyCode !== 0) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    e.target.dispatchEvent(new KeyboardEvent(type, { key: e.key, keyCode, which: keyCode, bubbles: true, cancelable: true }));
  }, true);
}
