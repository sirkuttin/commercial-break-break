// Paramount+ fix: Widevine playback. (Removing the ads is a mod: paramount-ads.js.)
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
