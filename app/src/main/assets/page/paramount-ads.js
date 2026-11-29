// Paramount+ mod paramount.ads: no ads in on-demand titles.
//
// On-demand streams come from Google DAI with the ads stitched in on the server: the DASH manifest's
// Periods alternate between the programme (ids "0", "1", ...) and ads ("pre-roll-1-ad-1",
// "mid-roll-2-ad-3", ...), and DAI's stream description lists the ad breaks, from which the player
// shows ad markers and converts between stream and programme time. Both are rewritten together, so
// the player sees an ad-free stream. Live channels (DAI "linear" streams) are left alone.

const VOD_MANIFEST = /^https:\/\/dai\.google\.com\/ondemand\/dash\//;
const VOD_STREAM = /^https:\/\/dai\.google\.com\/ondemand\/v\d+\/dash\/content\/.*\/stream(\?|$)/;
const AD_PERIOD = /-roll-\d+-ad-\d+$/;

/** The stream description without its ad breaks. */
function stripStream(stream) {
  if (!stream || !Array.isArray(stream.ad_breaks) || !stream.ad_breaks.length) return stream;
  console.log(`CB2 paramount: removed ${stream.ad_breaks.length} ad break(s)`);
  cb2Acted("paramount.ads");
  const copy = Object.assign({}, stream, { ad_breaks: [] });
  if (typeof stream.content_duration === "number") copy.total_duration = stream.content_duration;
  return copy;
}

/** A static DASH manifest without its ad Periods, or null to leave it as it is. */
function stripManifest(text) {
  const doc = new DOMParser().parseFromString(text, "application/xml");
  const mpd = doc.documentElement;
  if (mpd.localName !== "MPD" || mpd.getAttribute("type") !== "static") return null;
  const periods = [...mpd.children].filter((e) => e.localName === "Period");
  const ads = periods.filter((p) => AD_PERIOD.test(p.getAttribute("id") || ""));
  if (!ads.length || ads.length === periods.length) return null;
  const durations = periods.map((p) => seconds(p.getAttribute("duration")));
  if (durations.some((d) => !(d > 0))) return null;
  let start = 0;
  periods.forEach((period, i) => {
    if (ads.includes(period)) {
      mpd.removeChild(period);
    } else {
      if (period.hasAttribute("start")) period.setAttribute("start", `PT${start.toFixed(3)}S`);
      start += durations[i];
    }
  });
  mpd.setAttribute("mediaPresentationDuration", `PT${start.toFixed(3)}S`);
  console.log(`CB2 paramount: removed ${ads.length} ad period(s)`);
  return new XMLSerializer().serializeToString(doc);
}

/** An ISO 8601 duration such as PT1H2M3.5S in seconds, or NaN. */
function seconds(value) {
  const m = /^PT(?:([\d.]+)H)?(?:([\d.]+)M)?(?:([\d.]+)S)?$/.exec(value || "");
  return m ? (+m[1] || 0) * 3600 + (+m[2] || 0) * 60 + (+m[3] || 0) : NaN;
}

const proto = XMLHttpRequest.prototype;
const getResponse = Object.getOwnPropertyDescriptor(proto, "response").get;
const getResponseText = Object.getOwnPropertyDescriptor(proto, "responseText").get;
const open = proto.open;
proto.open = function (method, url, ...rest) {
  if (typeof url === "string" && VOD_STREAM.test(url)) answerWithoutAds(this);
  return open.call(this, method, url, ...rest);
};

/** Makes a DAI stream request's response read without ad breaks. */
function answerWithoutAds(xhr) {
  let text;
  const fixedText = (raw) => {
    if (text === undefined) {
      try { text = JSON.stringify(stripStream(JSON.parse(raw))); } catch (e) { text = raw; }
    }
    return text;
  };
  Object.defineProperty(xhr, "responseText", {
    configurable: true,
    get() {
      const raw = getResponseText.call(this);
      return this.readyState === 4 && this.status < 300 ? fixedText(raw) : raw;
    },
  });
  Object.defineProperty(xhr, "response", {
    configurable: true,
    get() {
      const raw = getResponse.call(this);
      if (this.readyState !== 4 || this.status >= 300) return raw;
      if (typeof raw === "string") return fixedText(raw);
      return raw && typeof raw === "object" && !(raw instanceof ArrayBuffer) ? stripStream(raw) : raw;
    },
  });
}

// shaka fetches manifests with fetch(), which it looks up when its script loads, after this one.
const fetch = window.fetch;
window.fetch = async function (input, init) {
  const response = await fetch.apply(this, arguments);
  const url = typeof input === "string" ? input : input && input.url;
  if (!response.ok || !VOD_MANIFEST.test(url || "")) return response;
  try {
    const out = stripManifest(await response.clone().text());
    if (out) return new Response(out, { status: response.status, statusText: response.statusText, headers: response.headers });
  } catch (e) {
    console.log("CB2 paramount: manifest left unchanged: " + e);
  }
  return response;
};
