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
    console.log(`braveTV blocked ${details.url.slice(0, 120)}`);
    return { cancel: true };
  },
  { urls: BLOCKLIST.map((e) => `*://${e.host}/*`) },
  ["blocking"]
);
