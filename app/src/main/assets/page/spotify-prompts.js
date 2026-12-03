// Your Library on Spotify's mobile web player (the mod spotify.appPrompts, phones; the buttons are
// hidden by spotify-prompts.css).
//
// The player's bottom bar has Home, Search and Your Library, but the player has no library page:
// a tap on Your Library is cancelled and opens a pop-up, "Enjoy Your Library ... in the Spotify
// App" with a Get App button. The one library page it does have is Liked Songs (/collection/tracks,
// for signed-in accounts; signed out it goes back to Home), so the tap goes there instead, inside
// the page like any other tab, which keeps what plays going.

const BAR = '[data-testid="bottom-tab-navigation"]';
const LIBRARY = "/collection/tracks";

// The bar's link for Your Library: its links are Home (always first), Search, Your Library and
// Get App (/download). The label is only matched in English, so the position decides too.
function isLibrary(link) {
  const links = [...link.closest(BAR).querySelectorAll("a")];
  let path;
  try {
    path = new URL(link.href, location.href).pathname;
  } catch (e) {
    return false;
  }
  if (/\/(search|download)(\/|$)/.test(path)) return false;
  return /library/i.test(link.textContent || "") || links.indexOf(link) > 0;
}

document.addEventListener(
  "click",
  (event) => {
    const link = event.target instanceof Element ? event.target.closest(`${BAR} a`) : null;
    if (!link || !isLibrary(link)) return;
    event.preventDefault();
    event.stopImmediatePropagation();
    try {
      history.pushState(history.state, "", LIBRARY);
      window.dispatchEvent(new PopStateEvent("popstate", { state: history.state }));
      console.log("CB2 spotify: Your Library opened Liked Songs");
      cb2Acted("spotify.appPrompts");
    } catch (e) {
      console.log(`CB2 spotify: Your Library left as it was: ${e}`);
      location.assign(LIBRARY);
    }
  },
  true,
);
