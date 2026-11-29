// Removes X's promoted posts ("Ad"), promoted accounts ("Who to follow") and promoted trends from
// the data its web app receives, before the page shows them. Timelines (home, replies, search,
// profiles, Explore) come from X's GraphQL API as lists of entries ("entries", or "items" inside a
// module such as a conversation or "Who to follow"). A promoted one carries promotedMetadata (or
// promoted_metadata) in its content, and its entryId starts with "promoted-". Without those entries
// the timeline lays itself out as if no ad had been sold. This follows uBlock Origin's x.com rule
// (json-prune of entries and items whose content holds promoted_metadata); our own implementation.
// x-ads.css hides whatever still gets through.

const LISTS = ["entries", "items", "moduleItems"];
const MARKERS = ["promotedMetadata", "promoted_metadata"];

// A marker in the entry or a few objects down (entry.content.itemContent, entry.item.itemContent,
// entry.content.content), not inside lists: a conversation holding one promoted reply keeps the
// rest, and the reply itself is removed from the module's items.
function hasMarker(node, depth) {
  if (!node || typeof node !== "object" || Array.isArray(node)) return false;
  if (MARKERS.some((key) => node[key])) return true;
  return depth > 0 && Object.values(node).some((value) => hasMarker(value, depth - 1));
}

function isPromoted(entry) {
  if (!entry || typeof entry !== "object" || !("entryId" in entry)) return false;
  return String(entry.entryId).startsWith("promoted") || hasMarker(entry, 3);
}

function removePromoted(node) {
  let removed = 0;
  if (Array.isArray(node)) {
    for (const value of node) removed += removePromoted(value);
  } else if (node && typeof node === "object") {
    for (const [key, value] of Object.entries(node)) {
      if (LISTS.includes(key) && Array.isArray(value)) {
        for (let i = value.length - 1; i >= 0; i--) {
          if (isPromoted(value[i])) {
            value.splice(i, 1);
            removed++;
          }
        }
      }
      removed += removePromoted(value);
    }
  }
  return removed;
}

// Only X's API responses (an object with "data") are searched.
function filter(data) {
  try {
    if (data && typeof data === "object" && "data" in data) {
      const removed = removePromoted(data);
      if (removed) {
        console.log(`CB2 x: removed ${removed} promoted item(s)`);
        cb2Acted("x.ads");
      }
    }
  } catch (e) {
    console.log(`CB2 x: response left unchanged: ${e}`);
  }
  return data;
}

// The page reads its API responses with JSON.parse (and possibly fetch's Response.json), so both
// are wrapped. JSON.parse also reads much else, so only text that mentions promotion is searched.
const parse = JSON.parse;
JSON.parse = function (...args) {
  const data = parse.apply(this, args);
  return typeof args[0] === "string" && args[0].includes("romoted") ? filter(data) : data;
};

const json = Response.prototype.json;
Response.prototype.json = async function (...args) {
  return filter(await json.apply(this, args));
};
