// Paramount+ fixes: Widevine playback, and single seeks on fast-forward and rewind. (Removing the ads is a mod: paramount-ads.js.)
//
// The TV builds only use PlayReady (the DRM of the TVs and consoles they ship to; an unrecognized
// device gets the PS4 profile), and Android's WebView only has Widevine, so every title failed with
// "error code - 3304" (shaka error 6001: no usable key system). Three changes:
//  - The DRM session token comes from the Android TV app's API instead of the LG one. Irdeto, which
//    runs the license servers, refuses Widevine licenses for the LG API's tokens ("No valid
//    entitlement policy found", whatever platform is asked for); the Android TV API's tokens are
//    entitled to Widevine, and it hands out the Widevine license URL, so the app sets up Widevine.
//  - shaka prefers Widevine (and gets a Widevine server should the app still be handed PlayReady's).
//  - The player asks for Widevine at SW_SECURE_DECODE robustness, which WebView refuses (it accepts
//    none or SW_SECURE_CRYPTO); without one the device's CDM picks its own level.

const PLAYREADY = "com.microsoft.playready";
const WIDEVINE = "com.widevine.alpha";
const TOKEN_PATH = /\/apps-api\/(v[\d.]+)\/lg\/irdeto-control\/session-token\.json/;

const proto = XMLHttpRequest.prototype;
const open = proto.open;
proto.open = function (method, url, ...rest) {
  if (typeof url === "string") url = url.replace(TOKEN_PATH, "/apps-api/$1/androidtv/irdeto-control/session-token.json");
  return open.call(this, method, url, ...rest);
};

function patch(shaka) {
  const Player = shaka.Player;
  if (!Player || !Player.prototype || Player.prototype.__cb2) return;
  Player.prototype.__cb2 = true;
  const load = Player.prototype.load;
  Player.prototype.load = function (...args) {
    const servers = this.getConfiguration().drm.servers;
    const drm = { preferredKeySystems: [WIDEVINE], defaultVideoRobustnessForWidevine: "", defaultAudioRobustnessForWidevine: "" };
    const playready = servers[PLAYREADY];
    if (!servers[WIDEVINE] && playready && playready.includes("/playready/rightsmanager.asmx")) {
      drm.servers = { [WIDEVINE]: playready.replace("/playready/rightsmanager.asmx", "/widevine/getlicense") };
    }
    this.configure({ drm });
    return load.apply(this, args);
  };
}

/** Calls [then] with the value of target[name] as soon as it is set (or now, if it already is). */
function whenSet(target, name, then) {
  if (target[name]) return then(target[name]);
  let current;
  Object.defineProperty(target, name, {
    configurable: true,
    enumerable: true,
    get: () => current,
    set: (value) => {
      current = value;
      if (value) then(value);
    },
  });
}

// The player's script (loaded later) publishes shaka as window.shaka, whole (shaka's compiled build)
// or as an empty namespace that its classes are added to.
whenSet(window, "shaka", (shaka) => whenSet(shaka, "Player", () => patch(shaka)));

// Back on the signed-out welcome (the promo carousel with GET STARTED and SIGN IN) did nothing in
// Paramount+'s TV app; only holding Back left. That is its top level, so Back leaves to the app's
// picker there. The welcome's buttons are only in the page while it is shown (the sign-in screens
// replace it), and the remote's Back reaches the page as Escape (Service.backKey).
// Signed in, Back from a screen's rows goes up to its top and then opens the menu on the left (with
// its Exit Paramount+, which does nothing in a WebView), and Back on the open menu closed it again:
// Back went round between the rows and the menu for ever (seen on the onn, 8 Dec 2026). The open
// menu is the top level, so Back there leaves to the picker too, from any of its screens.
const menuOpen = () => Boolean(document.querySelector('#nav-bar[class*="NavBar_expanded"]'));
let leaving = false;
window.addEventListener("keydown", (e) => {
  if (window.top !== window || e.keyCode !== 27) return;
  const welcome = Boolean(document.querySelector('[data-testid="login-button"]'));
  if (!welcome && !menuOpen()) return;
  e.preventDefault();
  e.stopImmediatePropagation();
  leaving = true;
  console.log(`CB2 paramount: Back on the ${welcome ? "welcome" : "menu"}, leaving to the picker`);
  try {
    cb2Mod.postMessage(JSON.stringify({ leave: true }));
  } catch (err) {}
}, true);
window.addEventListener("keyup", (e) => {
  if (!leaving || e.keyCode !== 27) return;
  leaving = false;
  e.preventDefault();
  e.stopImmediatePropagation();
}, true);

// Fast-forward and rewind in the web player (the remote's keys and a controller's R1 and L1, which
// the app sends as F and S, the keys this TV build scans on). The player's own scan ran on by
// itself after a single press, minutes ahead, until Back. Here each press is one 10-second step,
// and holding the key steps on with its repeats, so a scan stops as the key is let go. Not in live
// TV (no end to seek in), nor outside the player.
const FAST_FORWARD = 70; // F
const REWIND = 83; // S
const STEP_S = 10;

function onDemandVideo() {
  for (const video of document.querySelectorAll("video")) {
    if (video.readyState === 0 || !Number.isFinite(video.duration) || video.duration <= 0) continue;
    const rect = video.getBoundingClientRect();
    if (rect.width * rect.height >= innerWidth * innerHeight / 2) return video;
  }
  return null;
}

let stepping = null; // the key being held back, for its keyup too
window.addEventListener("keydown", (event) => {
  if (event.keyCode !== FAST_FORWARD && event.keyCode !== REWIND) return;
  const video = onDemandVideo();
  if (!video) return;
  event.preventDefault();
  event.stopImmediatePropagation();
  stepping = event.keyCode;
  const sign = event.keyCode === FAST_FORWARD ? 1 : -1;
  video.currentTime = Math.max(0, Math.min(video.duration - 1, video.currentTime + sign * STEP_S));
}, true);
for (const type of ["keyup", "keypress"]) {
  window.addEventListener(type, (event) => {
    if (stepping === null || (event.keyCode !== stepping && event.charCode !== stepping + 32)) return;
    event.preventDefault();
    event.stopImmediatePropagation();
    if (type === "keyup") stepping = null;
  }, true);
}
