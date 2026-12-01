// Removes Prime Video's ads from what its web player is told to play (the primevideo.ads mod, TVs
// and phones). The ads are put in by the player itself, not cut into the stream:
// - GetVodPlaybackResources (atv-ps.primevideo.com/playback/prs/) answers with the title's
//   playlist, intraTitlePlaylist: "Main" items are pieces of the title (each its own manifest,
//   startMs to endMs in the title's time, split at the breaks), "Card" items are the rating card
//   before it, and "Remote" items are the ad breaks, each a URL to /cdp/getVideoAds?...&adMarkerId=
//   <title time in ms> that the player asks for its ads when it gets there. The Remote items are
//   dropped, so the player goes from one Main piece straight to the next: the pieces keep their own
//   times, so the scrub bar, resume points and Continue watching stay in the title's time. (The
//   pieces can't be made into one: each piece's manifest address is signed for its own range.)
// - The same answer's pause ads (pauseBehavior, pauseAdsResolution: an ad shown when paused) are
//   removed.
// - If a getVideoAds request is still made (a player that asked before the playlist was cleaned,
//   or a newer one), it is answered with an empty break, as when no ad was sold.
// The player fetches both with fetch(); XMLHttpRequest is covered too.

const MOD = "primevideo.ads";
const ON = MOD in cb2Mods;

const PLAYBACK = /\/playback\/prs\/GetVodPlaybackResources/;
const AD_CALL = /\/cdp\/getVideoAds/;
const PAUSE_ADS = ["pauseBehavior", "pauseAdsResolution"];

let acted = false;
const report = () => {
  if (!acted) {
    acted = true;
    cb2Acted(MOD);
  }
};

/** Cleans a GetVodPlaybackResources answer in place; true if it removed anything. */
function cleanPlayback(data) {
  const urls = data?.vodPlaylistedPlaybackUrls?.result?.playbackUrls;
  if (!urls || typeof urls !== "object") return false;
  let removed = 0;
  for (const key of PAUSE_ADS) {
    if (key in urls) {
      delete urls[key];
      removed++;
    }
  }
  const list = urls.intraTitlePlaylist;
  if (Array.isArray(list)) {
    const kept = list.filter((item) => item?.type !== "Remote");
    // Only if a piece of the title is left: an answer of nothing but ads is left as it is.
    if (kept.some((item) => item?.type === "Main")) {
      removed += list.length - kept.length;
      urls.intraTitlePlaylist = kept;
      for (const item of kept) {
        // Ads drawn over the title (empty so far, but the same kind of thing).
        if (Array.isArray(item?.nonLinearAds) && item.nonLinearAds.length) {
          item.nonLinearAds = [];
          removed++;
        }
      }
    }
  }
  return removed > 0;
}

/** The answer to a getVideoAds request: an empty break for the same session and marker. */
function emptyAds(url) {
  let params;
  try {
    params = new URL(url, location.href).searchParams;
  } catch (e) {
    params = new URLSearchParams();
  }
  return JSON.stringify({
    description: { adDeliverySessionId: params.get("adDeliverySessionId") || "", adMarkerId: params.get("adMarkerId") || "0" },
    playlist: [],
  });
}

/** A GetVodPlaybackResources body with its ads removed, or the body itself if there were none. */
function rewrite(text) {
  let data;
  try {
    data = JSON.parse(text);
  } catch (e) {
    return text;
  }
  if (!cleanPlayback(data)) return text;
  report();
  console.log("CB2 primevideo-ads: ad breaks and pause ads removed from the playlist");
  return JSON.stringify(data);
}

const urlOf = (input) => (typeof input === "string" ? input : input instanceof URL ? input.href : input?.url || "");

if (ON && window.fetch) {
  const original = window.fetch;
  window.fetch = async function (input, init) {
    const url = urlOf(input);
    if (AD_CALL.test(url)) {
      report();
      return new Response(emptyAds(url), { status: 200, headers: { "Content-Type": "application/json" } });
    }
    const response = await original.apply(this, arguments);
    if (!PLAYBACK.test(url) || !response.ok) return response;
    try {
      const text = await response.clone().text();
      const cleaned = rewrite(text);
      if (cleaned === text) return response;
      const out = new Response(cleaned, { status: response.status, statusText: response.statusText, headers: response.headers });
      // Some players read response.url; a constructed Response has none.
      Object.defineProperty(out, "url", { value: response.url });
      return out;
    } catch (e) {
      return response;
    }
  };
}

if (ON && window.XMLHttpRequest) {
  const proto = XMLHttpRequest.prototype;
  const open = proto.open;
  const send = proto.send;
  const urls = new WeakMap();
  proto.open = function (method, url) {
    urls.set(this, String(url));
    return open.apply(this, arguments);
  };
  proto.send = function () {
    const url = urls.get(this) || "";
    if (PLAYBACK.test(url) || AD_CALL.test(url)) {
      const xhr = this;
      const body = () => {
        if (xhr.readyState !== 4) return null;
        if (AD_CALL.test(url)) return emptyAds(url);
        const type = xhr.responseType;
        if (type && type !== "text" && type !== "json") return null;
        const raw = type === "json" ? JSON.stringify(xhr.response) : xhr.responseText;
        return raw ? rewrite(raw) : null;
      };
      let cached;
      const cleaned = () => (cached !== undefined ? cached : (cached = body()));
      const getter = (name, base) => {
        const desc = Object.getOwnPropertyDescriptor(proto, name);
        Object.defineProperty(xhr, name, {
          configurable: true,
          get() {
            const value = desc?.get ? desc.get.call(xhr) : undefined;
            const text = cleaned();
            if (text == null) return value;
            return base(text, value);
          },
        });
      };
      getter("responseText", (text) => text);
      getter("response", (text, value) => (xhr.responseType === "json" ? JSON.parse(text) : typeof value === "string" ? text : value));
      if (AD_CALL.test(url)) getter("status", () => 200);
    }
    return send.apply(this, arguments);
  };
}
