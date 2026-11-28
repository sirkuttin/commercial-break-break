// YouTube's TV interface puts some ads in the page data itself rather than in the video: a
// "Sponsored" banner at the top of the home page (a page-top ad slot holding a tvMastheadRenderer,
// sometimes playing an ad video), "Sponsored" tiles inside the shelves and search results (in-feed
// ad slots), and ad clips between Shorts. Drop those items from the responses before the page sees
// them: the page then lays itself out as if no ad had been sold, leaving no empty spot for the
// D-pad to land on.
//
// The renderer names follow the ad filters of two open-source YouTube TV clients, webosbrew's
// youtube-webos (src/adblock.js) and TizenTube (mods/features/adblock.js), both GPL-3.0; this is
// our own implementation, not their code. They patch fixed paths through JSON.parse in the page;
// here any matching item is removed wherever it sits in the response.

function isAd(item) {
  return Boolean(
    item.adSlotRenderer ||
      item.tvMastheadRenderer || // older home pages sent the banner without an ad-slot wrapper
      item.command?.reelWatchEndpoint?.adClientParams?.isAd // an ad between Shorts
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
    for (const value of Object.values(node)) removed += removeAds(value);
  }
  return removed;
}

browser.webRequest.onBeforeRequest.addListener(
  (details) => {
    const filter = browser.webRequest.filterResponseData(details.requestId);
    const chunks = [];
    filter.ondata = (e) => chunks.push(e.data);
    filter.onstop = async () => {
      const original = new Uint8Array(await new Blob(chunks).arrayBuffer());
      let output = original;
      try {
        const json = JSON.parse(new TextDecoder().decode(original));
        const removed = removeAds(json);
        if (removed) {
          output = new TextEncoder().encode(JSON.stringify(json));
          console.log(`CB2 youtube: removed ${removed} ad item(s) from the page`);
        }
      } catch (e) {
        console.log(`CB2 youtube: response left unchanged: ${e}`);
      }
      filter.write(output);
      filter.close();
    };
    return {};
  },
  // Home page and its shelves (continuations are browse requests too), search results, Shorts.
  {
    urls: [
      "*://www.youtube.com/youtubei/v1/browse*",
      "*://www.youtube.com/youtubei/v1/search*",
      "*://www.youtube.com/youtubei/v1/reel/*",
    ],
  },
  ["blocking"]
);
