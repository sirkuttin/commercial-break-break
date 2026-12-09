// Removes YouTube's ads from the data its TV interface receives, before the page acts on it:
// - Video ads: a video's player response lists its ads (adPlacements, adSlots, playerAds). Without
//   them the player has no ad to play and starts the video at once.
// - In-page ads: a "Sponsored" banner at the top of the home page (a page-top ad slot holding a
//   tvMastheadRenderer, sometimes playing an ad video), "Sponsored" tiles inside the shelves and
//   search results (in-feed ad slots), and ad clips between Shorts. Dropping those items makes the
//   page lay itself out as if no ad had been sold, leaving no empty spot for the D-pad to land on.
// - Shopping pop-ups: a video whose creator tagged products gets a "View products" chip over the
//   picture for ten seconds at the moments set (a TV watch page's
//   playerOverlays.playerOverlayRenderer.timelyActionRenderers[], type TIMELY_ACTION_TYPE_SHOPPING);
//   OK on it opens the products, each with a QR code to buy it on a phone. The chip goes; the other
//   timely actions (the "Up next" card near the end) stay. Seen on MKBHD's iPhone 17 Pro review,
//   8 Dec 2026.
// On phones the same pass also removes the app and Premium prompts while the youtube.appPrompts mod
// is on (see "Prompts" below; youtube-prompts.js and youtube-prompts.css do the rest).
//
// The page reads its data with JSON.parse (and fetch's Response.json), so both are wrapped. The
// approach and the property names follow two open-source YouTube TV clients, webosbrew's
// youtube-webos (src/adblock.js) and TizenTube (mods/features/adblock.js), both GPL-3.0; this is our
// own implementation, not their code. They patch fixed paths; here any matching item is removed
// wherever it sits in the response.

const ADS_MOD = location.host === "music.youtube.com" ? "ytmusic.ads" : "youtube.ads";
const PROMPTS_MOD = "youtube.appPrompts";
// This script is added for either mod; each part works only while its mod is on.
const ADS = ADS_MOD in cb2Mods;
const PROMPTS = PROMPTS_MOD in cb2Mods;

const PLAYER_AD_KEYS = ["adPlacements", "adSlots", "playerAds"];

// A timely action (a pop-up over the video at a set time) that sells: shopping, or one that opens
// the products or a product's QR code. (The sign-in screen's QR code is no timely action.)
const SHOPPING = /shopping_panel|product_qr|productListItemRenderer|qrCodeRenderer/;

function isShopping(action) {
  if (/SHOPPING/.test(action.type || "")) return true;
  try {
    return SHOPPING.test(JSON.stringify(action));
  } catch (e) {
    return false;
  }
}

function isAd(item) {
  return Boolean(
    item.adSlotRenderer ||
      (item.timelyActionRenderer && isShopping(item.timelyActionRenderer)) ||
      item.tvMastheadRenderer || // older home pages sent the banner without an ad-slot wrapper
      item.command?.reelWatchEndpoint?.adClientParams?.isAd || // an ad between Shorts
      // The mobile site (phones and tablets): feed items wrapping an ad slot, and older ad renderers.
      item.richItemRenderer?.content?.adSlotRenderer ||
      item.promotedSparklesWebRenderer ||
      item.compactPromotedVideoRenderer ||
      item.promotedVideoRenderer ||
      item.searchPyvRenderer
  );
}

// Prompts: the app and Premium offers in the mobile sites' data (m.youtube.com, music.youtube.com).
// - Mealbars, the bars that slide up from the bottom ("Try 1 month of Premium for $0"): a page
//   response's overlay.mealbarPromoRenderer, a player response's messages[] item, or an action that
//   opens one (openPopupAction with a mealbarPromoRenderer popup). They are all promotions; the
//   sites' own notices (autoplay, "Saved to playlist") use other renderers.
// - m.youtube.com's promo wrapper (overlay.commandWrapperPromoRenderer), and a bottom sheet
//   (overlay.bottomSheetOverlayRenderer) that leads to the app or Premium ("Continue in the app").
// - Home-page banners (statementBannerRenderer, brandVideoSingletonRenderer, brandVideoShelfRenderer)
//   that lead to the app or a Premium offer. Their other uses (doodle banners) stay.
// - Menu and side-menu entries whose one action opens the app (YouTube Music's "Open App", a link
//   to app.music.youtube.com).
// What leads to the app or Premium is told by addresses and endpoint names, not by wording, so it
// doesn't depend on the language.
const APP_URL = /^(intent:|vnd\.youtube:|market:)|^https?:\/\/(app\.music\.youtube\.com|play\.google\.com\/store\/apps|apps\.apple\.com|itunes\.apple\.com)/;
const SELLS = /nativeAppDeeplinkEndpoint|mweb_c3_open_app|mweb_to_native_app|app\.music\.youtube\.com|play\.google\.com\/store\/apps|apps\.apple\.com|ypcGetOffersEndpoint|ypcGetOfflineUpsellEndpoint|"\/(music_)?premium[/?"]|youtube\.com\/(music_)?premium|"SPunlimited/;
const BANNERS = ["statementBannerRenderer", "brandVideoSingletonRenderer", "brandVideoShelfRenderer"];

function sells(value) {
  try {
    return SELLS.test(JSON.stringify(value));
  } catch (e) {
    return false;
  }
}

const isBanner = (item) => BANNERS.some((key) => item[key]) && sells(item);

function isMealbar(item) {
  const action = item.openPopupAction || item.command?.openPopupAction;
  return Boolean(item.mealbarPromoRenderer || action?.popup?.mealbarPromoRenderer);
}

// An item (a menu or side-menu entry, a button) whose one action opens the app or its store page.
function opensApp(item) {
  const keys = Object.keys(item);
  if (keys.length > 2) return false; // one renderer, possibly with trackingParams beside it
  const renderer = item[keys.find((key) => key.endsWith("Renderer"))];
  const endpoint = renderer && (renderer.navigationEndpoint || renderer.serviceEndpoint || renderer.command);
  if (!endpoint) return false;
  return Boolean(endpoint.nativeAppDeeplinkEndpoint || APP_URL.test(endpoint.urlEndpoint?.url || ""));
}

function isPrompt(item) {
  return (
    isMealbar(item) ||
    isBanner(item) ||
    Boolean(item.richSectionRenderer?.content && isBanner(item.richSectionRenderer.content)) ||
    opensApp(item)
  );
}

// The prompts that are properties rather than list items. Returns how many went.
function removePromptProperties(node) {
  let removed = 0;
  const overlay = node.overlay;
  if (overlay && typeof overlay === "object" && !Array.isArray(overlay)) {
    for (const key of ["mealbarPromoRenderer", "commandWrapperPromoRenderer"]) {
      if (key in overlay) {
        delete overlay[key];
        removed++;
      }
    }
    if (overlay.bottomSheetOverlayRenderer && sells(overlay.bottomSheetOverlayRenderer)) {
      delete overlay.bottomSheetOverlayRenderer;
      removed++;
    }
    if (removed && !Object.keys(overlay).length) delete node.overlay;
  }
  // The banner at the top of m.youtube.com's home page.
  if (node.bigYoodle && typeof node.bigYoodle === "object" && isBanner(node.bigYoodle)) {
    delete node.bigYoodle;
    removed++;
  }
  return removed;
}

const removed = { ads: 0, prompts: 0 };

function clean(node) {
  if (Array.isArray(node)) {
    for (let i = node.length - 1; i >= 0; i--) {
      const item = node[i];
      if (item && typeof item === "object" && !Array.isArray(item)) {
        if (ADS && isAd(item)) {
          node.splice(i, 1);
          removed.ads++;
          continue;
        }
        if (PROMPTS && isPrompt(item)) {
          node.splice(i, 1);
          removed.prompts++;
          continue;
        }
      }
      clean(item);
    }
  } else if (node && typeof node === "object") {
    if (ADS) {
      for (const key of PLAYER_AD_KEYS) {
        if (key in node) {
          delete node[key];
          removed.ads++;
        }
      }
    }
    if (PROMPTS) removed.prompts += removePromptProperties(node);
    for (const value of Object.values(node)) clean(value);
  }
}

// Only YouTube's API responses (they all carry a responseContext) are searched, not every bit of
// JSON the page parses.
function filter(data) {
  try {
    if (data && typeof data === "object" && "responseContext" in data) {
      removed.ads = removed.prompts = 0;
      clean(data);
      if (removed.ads) {
        console.log(`CB2 youtube: removed ${removed.ads} ad item(s)`);
        cb2Acted(ADS_MOD);
      }
      if (removed.prompts) {
        console.log(`CB2 youtube: removed ${removed.prompts} app or Premium prompt(s)`);
        cb2Acted(PROMPTS_MOD);
      }
    }
  } catch (e) {
    console.log(`CB2 youtube: response left unchanged: ${e}`);
  }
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

// The mobile site's watch pages carry the first video's player response in the HTML, as a script
// that assigns an object (var ytInitialPlayerResponse = {...}), so JSON.parse never sees it. A setter
// on the global filters it as it is assigned. (The TV interface doesn't use these globals.)
for (const name of ["ytInitialPlayerResponse", "ytInitialData", "ytInitialReelWatchSequenceResponse"]) {
  let value;
  Object.defineProperty(window, name, {
    configurable: true,
    enumerable: true,
    get: () => value,
    set: (next) => {
      value = filter(next);
    },
  });
}
