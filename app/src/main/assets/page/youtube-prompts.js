// The app and Premium prompts that YouTube's mobile sites draw from their settings rather than
// from data (the mod youtube.appPrompts, phones; youtube-ads.js removes those in the data, and
// youtube-prompts.css hides whatever still gets drawn).
//
// The sites read their settings from ytcfg, which an inline script fills with ytcfg.set({...})
// before the app's code runs. This turns off the ones that put an "Open App" button in the top bar
// as they are set:
// - m.youtube.com: SHOW_OPEN_APP_BUTTON (signed in), and the experiment mweb_app_upsell_button,
//   which turns a signed-out watch page's "Sign in" button into "Open App" (without it, the button
//   is "Sign in" again).
// - music.youtube.com: enable_music_mweb_app_bar_app_install_entry (the top bar's "Open App",
//   signed in) and enable_music_mweb_logged_out_cta_optimization ("Open App" in place of "Sign in",
//   signed out), and the app entries of the account and side menus.

const CONFIG_OFF = ["SHOW_OPEN_APP_BUTTON"];
const FLAGS_OFF = [
  "mweb_app_upsell_button",
  "mweb_app_upsell_button_direct_to_app",
  "enable_music_mweb_app_bar_app_install_entry",
  "enable_music_mweb_logged_out_cta_optimization",
  "enable_music_mweb_profile_menu_app_install_entry",
  "enable_music_mweb_side_nav_app_install_entry",
];

// Turns the listed settings off in one ytcfg.set argument. Returns how many were on.
function turnOff(config) {
  let changed = 0;
  if (!config || typeof config !== "object") return 0;
  for (const key of CONFIG_OFF) {
    if (config[key]) {
      config[key] = false;
      changed++;
    }
  }
  const flags = config.EXPERIMENT_FLAGS;
  if (flags && typeof flags === "object") {
    for (const key of FLAGS_OFF) {
      if (flags[key] && flags[key] !== "false") {
        flags[key] = false;
        changed++;
      }
    }
  }
  return changed;
}

function wrapSet(set) {
  if (typeof set !== "function" || set.cb2Wrapped) return set;
  const wrapped = function (...args) {
    let changed = 0;
    try {
      if (args.length > 1 && typeof args[0] === "string") {
        // ytcfg.set(key, value)
        if (CONFIG_OFF.includes(args[0]) && args[1]) {
          args[1] = false;
          changed++;
        } else if (args[0] === "EXPERIMENT_FLAGS") {
          changed += turnOff({ EXPERIMENT_FLAGS: args[1] });
        }
      } else {
        changed += turnOff(args[0]);
      }
    } catch (e) {
      console.log(`CB2 youtube: settings left unchanged: ${e}`);
    }
    if (changed) {
      console.log(`CB2 youtube: turned off ${changed} app prompt setting(s)`);
      cb2Acted("youtube.appPrompts");
    }
    return set.apply(this, args);
  };
  wrapped.cb2Wrapped = true;
  return wrapped;
}

// The page declares `var ytcfg = {d, get, set, ...}` (or assigns window.ytcfg): a setter on the
// global wraps its set() as it arrives, before the first ytcfg.set call.
function watch(cfg) {
  if (!cfg || typeof cfg !== "object") return cfg;
  let set = wrapSet(cfg.set);
  try {
    Object.defineProperty(cfg, "set", {
      configurable: true,
      enumerable: true,
      get: () => set,
      set: (next) => {
        set = wrapSet(next);
      },
    });
  } catch (e) {
    console.log(`CB2 youtube: can't watch the settings: ${e}`);
  }
  return cfg;
}

// A promo bar that still opens (youtube-prompts.css hides it): YouTube Music shows it in a dialog,
// which stays open around the hidden bar and keeps taps from reaching the page, so it is closed.
document.addEventListener(
  "iron-overlay-opened",
  (event) => {
    const dialog = event.target;
    if (dialog?.querySelector?.("ytmusic-mealbar-promo-renderer") && typeof dialog.close === "function") {
      dialog.close();
      console.log("CB2 youtube: closed a promo bar");
      cb2Acted("youtube.appPrompts");
    }
  },
  true,
);

let ytcfg = watch(window.ytcfg);
Object.defineProperty(window, "ytcfg", {
  configurable: true,
  enumerable: true,
  get: () => ytcfg,
  set: (next) => {
    ytcfg = next === ytcfg ? next : watch(next);
  },
});
