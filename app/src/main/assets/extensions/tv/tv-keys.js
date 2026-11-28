// GeckoView delivers the remote's media keys with keyCode 0, but TV web apps recognize them
// by the keyCodes an Android/Fire TV sends. Re-send them with those codes.
const MEDIA_KEY_CODES = { MediaPlayPause: 179, MediaFastForward: 228, MediaRewind: 227 };

for (const type of ["keydown", "keyup"]) {
  window.addEventListener(type, (e) => {
    const keyCode = MEDIA_KEY_CODES[e.key];
    if (!keyCode || e.keyCode !== 0) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    e.target.dispatchEvent(new KeyboardEvent(type, { key: e.key, keyCode, which: keyCode, bubbles: true, cancelable: true }));
  }, true);
}
