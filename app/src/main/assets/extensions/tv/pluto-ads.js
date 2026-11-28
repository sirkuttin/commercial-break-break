// Pluto TV stitches ads into its on-demand streams on the server: the DASH manifest for a movie or
// episode is one long presentation whose Periods alternate between pieces of the title and ad or
// promo clips, all served from the same video host, so blocking requests can't remove them.
// Instead, rewrite the manifest: keep only the title's Periods (those whose id starts with the
// title's clip id, which together run far longer than any ad), and close the gaps they leave.
// Live channels (dynamic manifests) are left alone.

function isoSeconds(value) {
  const m = /^PT(?:(\d+(?:\.\d+)?)H)?(?:(\d+(?:\.\d+)?)M)?(?:(\d+(?:\.\d+)?)S)?$/.exec(value || "");
  return m ? (Number(m[1] || 0) * 3600) + (Number(m[2] || 0) * 60) + Number(m[3] || 0) : NaN;
}

function stripAds(text) {
  const doc = new DOMParser().parseFromString(text, "application/xml");
  const mpd = doc.documentElement;
  if (mpd.localName !== "MPD" || mpd.getAttribute("type") !== "static") return null;
  const periods = [...mpd.children].filter((e) => e.localName === "Period");
  const clipOf = (p) => (p.getAttribute("id") || "").split("-")[0];
  const durations = periods.map((p) => isoSeconds(p.getAttribute("duration")));
  if (periods.length < 2 || durations.some((d) => !(d > 0))) return null;

  const totals = new Map();
  periods.forEach((p, i) => totals.set(clipOf(p), (totals.get(clipOf(p)) || 0) + durations[i]));
  const title = [...totals].sort((a, b) => b[1] - a[1])[0][0];
  if (totals.size < 2) return null;

  let start = 0;
  let removed = 0;
  let removedCount = 0;
  periods.forEach((p, i) => {
    if (clipOf(p) !== title) {
      removed += durations[i];
      removedCount++;
      p.remove();
      return;
    }
    p.setAttribute("start", `PT${start.toFixed(3)}S`);
    start += durations[i];
  });
  mpd.setAttribute("mediaPresentationDuration", `PT${start.toFixed(3)}S`);
  console.log(`CB2 pluto: removed ${removedCount} ad periods (${Math.round(removed)} s)`);
  return new XMLSerializer().serializeToString(doc);
}

browser.webRequest.onBeforeRequest.addListener(
  (details) => {
    if (details.method !== "GET") return {};
    const filter = browser.webRequest.filterResponseData(details.requestId);
    const chunks = [];
    filter.ondata = (e) => chunks.push(e.data);
    filter.onstop = () => {
      const original = new Uint8Array(chunks.reduce((n, c) => n + c.byteLength, 0));
      let offset = 0;
      for (const c of chunks) {
        original.set(new Uint8Array(c), offset);
        offset += c.byteLength;
      }
      let output = original;
      try {
        const rewritten = stripAds(new TextDecoder().decode(original));
        if (rewritten) output = new TextEncoder().encode(rewritten);
      } catch (e) {
        console.log(`CB2 pluto: manifest left unchanged: ${e}`);
      }
      filter.write(output);
      filter.close();
    };
    return {};
  },
  // On-demand titles only; live channels use .../stitch/dash/channel/...
  { urls: ["*://*.pluto.tv/apps-api/playout/*/stitch/dash/episode/*"] },
  ["blocking"]
);
