// Removes YouTube's ads from the data its TV interface receives, before the page acts on it:
// - Video ads: a video's player response lists its ads (adPlacements, adSlots, playerAds). Without
//   them the player has no ad to play and starts the video at once.
// - In-page ads: a "Sponsored" banner at the top of the home page (a page-top ad slot holding a
//   tvMastheadRenderer, sometimes playing an ad video), "Sponsored" tiles inside the shelves and
//   search results (in-feed ad slots), and ad clips between Shorts. Dropping those items makes the
//   page lay itself out as if no ad had been sold, leaving no empty spot for the D-pad to land on.
//
// The page reads its data with JSON.parse (and fetch's Response.json), so both are wrapped. The
// approach and the property names follow two open-source YouTube TV clients, webosbrew's
// youtube-webos (src/adblock.js) and TizenTube (mods/features/adblock.js), both GPL-3.0; this is our
// own implementation, not their code. They patch fixed paths; here any matching item is removed
// wherever it sits in the response.

const PLAYER_AD_KEYS = ["adPlacements", "adSlots", "playerAds"];

function isAd(item) {
  return Boolean(
    item.adSlotRenderer ||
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

function removeAds(node) {
  let removed = 0;
  if (Array.isArray(node)) {
    for (let i = node.length - 1; i >= 0; i--) {
      if (node[i] && typeof node[i] === "object" && isAd(node[i])) {
        node.splice(i, 1);
        removed++;
      } else {
        removed += removeAds(node[i]);
      }
    }
  } else if (node && typeof node === "object") {
    for (const key of PLAYER_AD_KEYS) {
      if (key in node) {
        delete node[key];
        removed++;
      }
    }
    for (const value of Object.values(node)) removed += removeAds(value);
  }
  return removed;
}

// Only YouTube's API responses (they all carry a responseContext) are searched, not every bit of
// JSON the page parses.
function filter(data) {
  try {
    if (data && typeof data === "object" && "responseContext" in data) {
      const removed = removeAds(data);
      if (removed) {
        console.log(`CB2 youtube: removed ${removed} ad item(s)`);
        cb2Acted(location.host === "music.youtube.com" ? "ytmusic.ads" : "youtube.ads");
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
