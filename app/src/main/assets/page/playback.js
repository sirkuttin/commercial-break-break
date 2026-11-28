// Tells the app each time a video starts or resumes playing, so the controller hints over the
// screen (ButtonHints.kt) get out of the way of a video's first seconds. "play" fires for a start or
// a resume, not for seeking or buffering; it doesn't bubble, so it is caught on the way down.
// cb2Playback is the app's message channel, given only to the service's own pages.
document.addEventListener('play', (event) => {
  if (event.target instanceof HTMLMediaElement && typeof cb2Playback !== 'undefined') {
    cb2Playback.postMessage('play');
  }
}, true);
