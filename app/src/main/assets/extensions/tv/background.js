function hostMatches(host, hostname) {
  return host.startsWith("*.")
    ? hostname === host.slice(2) || hostname.endsWith(host.slice(1))
    : hostname === host;
}

browser.webRequest.onBeforeRequest.addListener(
  (details) => {
    const { hostname } = new URL(details.url);
    const entry = BLOCKLIST.find((e) => hostMatches(e.host, hostname));
    if (!entry || (entry.only && !entry.only.test(hostname))) return {};
    console.log(`CB2 blocked ${details.url.slice(0, 120)}`);
    return { cancel: true };
  },
  { urls: BLOCKLIST.map((e) => `*://${e.host}/*`) },
  ["blocking"]
);

// SponsorBlock lookups for youtube.js. Asks by the first 4 hex digits of the video ID's SHA-256,
// so the SponsorBlock server never learns which video is playing.
browser.runtime.onMessage.addListener(async (message) => {
  if (message.type !== "sponsorblock") return undefined;
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(message.videoId));
  const prefix = [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("").slice(0, 4);
  const params = new URLSearchParams({ categories: JSON.stringify(message.categories), actionTypes: JSON.stringify(["skip"]) });
  try {
    const response = await fetch(`https://sponsor.ajay.app/api/skipSegments/${prefix}?${params}`);
    if (!response.ok) return []; // 404 = no segments for any video with this prefix
    const videos = await response.json();
    return videos.find((v) => v.videoID === message.videoId)?.segments ?? [];
  } catch (e) {
    console.log(`CB2 sponsorblock lookup failed: ${e}`);
    return [];
  }
});
