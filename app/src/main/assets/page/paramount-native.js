// Paramount+ mod paramount.nativePlayer (phones): the website's movies and episodes play in the
// app's own player (NativePlayerActivity, see ParamountNative.kt), as the website's player can't
// play them on Android (Paramount+'s licence server refuses its licences there: "error code: 3304").
//
// A title plays on its video page (/shows/video/<id>/ for an episode, /movies/video/<id>/ for a
// film), whichever way it was opened. When such a page opens (loaded, or reached within the site),
// the app is told its id and path over cb2Paramount, and the page's own player is kept quiet (its
// videos paused and muted, so a pre-roll ad doesn't play behind the app's player). The app answers
// as its player closes:
// - "done" (or "released": the player went on in picture-in-picture): the page goes back to where
//   the title was chosen (the home page if it was opened directly);
// - "page": not used here (the website can't play it).
// Live TV (/live-tv/) is left to the website.

const VIDEO_PAGE = /^\/(shows|movies)\/video\/([A-Za-z0-9_-]{8,64})\/?$/;

let handed = null; // { path, at } while the app's player has the page's title
let lastPath = null;
let lastAt = 0;

function channel() {
  return typeof cb2Paramount !== "undefined" ? cb2Paramount : null;
}

/** Keeps the page's own player quiet while the app's player has its title. */
function quiet(event) {
  if (!handed || !(event.target instanceof HTMLMediaElement)) return;
  event.target.muted = true;
  event.target.pause();
}
document.addEventListener("play", quiet, true);
document.addEventListener("playing", quiet, true);

/** Hands the title of the page now shown to the app, if it is a video page. */
function check() {
  const m = VIDEO_PAGE.exec(location.pathname);
  if (!m || !channel()) return;
  const path = location.pathname;
  // The same page reported twice (a replaceState, a re-render) is one hand-over.
  if (path === lastPath && Date.now() - lastAt < 4000) return;
  lastPath = path;
  lastAt = Date.now();
  handed = { path, at: Date.now() };
  for (const media of document.querySelectorAll("video, audio")) { media.muted = true; media.pause(); }
  console.log(`CB2 paramount-native: handing ${m[2]} to the app`);
  channel().postMessage(JSON.stringify({ type: "play", contentId: m[2], path }));
}

/** The app's answer (see the top): back from the title's page. */
function answer(message) {
  let reply;
  try {
    reply = JSON.parse(message);
  } catch (e) {
    return;
  }
  const current = handed;
  if (!current) return;
  console.log(`CB2 paramount-native: app says ${reply.go}`);
  // Still on the title's page: back to where it was chosen.
  if (location.pathname === current.path) {
    lastPath = current.path;
    lastAt = Date.now();
    const cameFromSite = document.referrer.startsWith(location.origin) || history.length > 1;
    if (cameFromSite) history.back(); else location.replace("/home/");
  }
  // Quiet until the page has moved on.
  setTimeout(() => { if (handed === current) handed = null; }, 3000);
}

// The site moves between pages without loading them: its history calls, and Back.
for (const name of ["pushState", "replaceState"]) {
  const original = history[name];
  history[name] = function () {
    const result = original.apply(this, arguments);
    setTimeout(check, 0);
    return result;
  };
}
window.addEventListener("popstate", () => setTimeout(check, 0));
if (channel()) channel().addEventListener("message", (event) => answer(event.data));
check();
