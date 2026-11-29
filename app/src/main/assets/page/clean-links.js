// Clean links (the mods <service>.cleanLinks, phones): links the site copies or shares leave without
// their tracking parameters, and links out of the site skip its redirect wrapper.
//
// - Copied and shared links: YouTube's "Copy link" gives youtu.be/<id>?si=<who shared it>, Spotify's
//   and SoundCloud's add si= and utm_*, X's add s= and t=. Text the page puts on the clipboard
//   (navigator.clipboard.writeText, or a copy event's setData) and hands to navigator.share has those
//   parameters removed from every link in it.
// - Redirect wrappers: YouTube sends links in descriptions and comments through
//   youtube.com/redirect?q=<link>&event=...; a tap goes straight to <link> instead.

// Parameters that only say who shared, from where, or which ad was clicked.
const EVERYWHERE = [/^utm_/, /^fbclid$/, /^gclid$/, /^dclid$/, /^igsh(id)?$/, /^mc_eid$/, /^_hs(enc|mi)$/];
const PER_SITE = [
  [/(^|\.)(youtube\.com|youtu\.be)$/, [/^si$/, /^feature$/, /^pp$/]],
  [/(^|\.)(spotify\.com|spotify\.link)$/, [/^si$/, /^context$/, /^nd$/]],
  [/(^|\.)soundcloud\.com$|^on\.soundcloud\.com$/, [/^si$/, /^ref$/, /^p$/, /^c$/]],
  [/(^|\.)(x\.com|twitter\.com)$/, [/^s$/, /^t$/, /^ref_src$/, /^ref_url$/]],
];

function cleanUrl(text) {
  let url;
  try {
    url = new URL(text);
  } catch (e) {
    return text;
  }
  if (!/^https?:$/.test(url.protocol)) return text;
  const site = PER_SITE.filter(([host]) => host.test(url.hostname)).flatMap(([, names]) => names);
  const drop = [...url.searchParams.keys()].filter((name) => [...EVERYWHERE, ...site].some((pattern) => pattern.test(name)));
  if (!drop.length) return text;
  for (const name of drop) url.searchParams.delete(name);
  cb2Acted(MOD);
  return url.toString().replace(/\?$/, "");
}

const MOD = (() => {
  const host = location.hostname;
  if (host === "music.youtube.com") return "ytmusic.cleanLinks";
  if (/youtube\.com$/.test(host)) return "youtube.cleanLinks";
  if (/spotify\.com$/.test(host)) return "spotify.cleanLinks";
  if (/soundcloud\.com$/.test(host)) return "soundcloud.cleanLinks";
  return "x.cleanLinks";
})();

/** Every link in [text] without its tracking parameters. */
function clean(text) {
  if (typeof text !== "string") return text;
  return text.replace(/https?:\/\/[^\s"'<>]+/g, (link) => cleanUrl(link));
}

if (navigator.clipboard?.writeText) {
  const writeText = navigator.clipboard.writeText;
  navigator.clipboard.writeText = function (text) {
    return writeText.call(this, clean(text));
  };
}
const setData = DataTransfer.prototype.setData;
DataTransfer.prototype.setData = function (format, data) {
  return setData.call(this, format, /^text\/(plain|uri-list)$/i.test(format) ? clean(data) : data);
};
// Copying a selection (YouTube's mobile site selects the link in a hidden text field and runs
// execCommand("copy")): after the page's own copy listeners, the clipboard gets the cleaned text.
function selectedText() {
  const field = document.activeElement;
  if (field && /^(TEXTAREA|INPUT)$/.test(field.tagName) && typeof field.selectionStart === "number") {
    return field.value.slice(field.selectionStart, field.selectionEnd);
  }
  return String(getSelection() || "");
}
window.addEventListener("copy", (event) => {
  if (event.defaultPrevented || !event.clipboardData) return;
  const text = selectedText();
  const cleaned = clean(text);
  if (cleaned === text) return;
  setData.call(event.clipboardData, "text/plain", cleaned);
  event.preventDefault();
});
// The links YouTube shows in its share panel (and puts in the shared text) come in its data.
if (/(^|\.)youtube\.com$/.test(location.hostname)) {
  const scrub = (node) => {
    if (Array.isArray(node)) {
      node.forEach((value, i) => (typeof value === "string" ? (node[i] = clean(value)) : scrub(value)));
    } else if (node && typeof node === "object") {
      for (const [key, value] of Object.entries(node)) {
        if (typeof value === "string") {
          if (value.includes("si=") || value.includes("utm_")) node[key] = clean(value);
        } else {
          scrub(value);
        }
      }
    }
  };
  const parse = JSON.parse;
  JSON.parse = function (...args) {
    const data = parse.apply(this, args);
    // Only share data: the text mentions a share link with "si=".
    if (typeof args[0] === "string" && args[0].includes("si=") && args[0].includes("youtu")) scrub(data);
    return data;
  };
}
if (navigator.share) {
  const share = navigator.share;
  navigator.share = function (data, ...rest) {
    const cleaned = data && typeof data === "object" ? { ...data, url: clean(data.url), text: clean(data.text) } : data;
    if (cleaned && cleaned.url === undefined) delete cleaned.url;
    if (cleaned && cleaned.text === undefined) delete cleaned.text;
    return share.call(this, cleaned, ...rest);
  };
}

// YouTube's redirect wrapper: the link a tap would go through, rewritten as it is tapped.
document.addEventListener("click", (event) => {
  const link = event.target instanceof Element ? event.target.closest("a[href]") : null;
  if (!link) return;
  let url;
  try {
    url = new URL(link.href);
  } catch (e) {
    return;
  }
  if (!/(^|\.)youtube\.com$/.test(url.hostname) || url.pathname !== "/redirect") return;
  const target = url.searchParams.get("q");
  if (!target || !/^https?:\/\//.test(target)) return;
  link.href = cleanUrl(target);
  console.log(`CB2 clean links: ${link.href.slice(0, 80)} without YouTube's redirect`);
  cb2Acted(MOD);
}, true);
