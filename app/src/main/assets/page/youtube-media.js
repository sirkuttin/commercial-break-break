// Answers YouTube's video capability queries with what the device really plays (`videoDecoders`, set
// by ServiceActivity from VideoDecoders.kt). Its TV app asks the way Cobalt (the YouTube-on-TV
// browser) understands, e.g. MediaSource.isTypeSupported('video/webm; codecs="vp9"; width=3840;
// height=2160; framerate=60'). WebView ignores those extra parameters and says yes to anything, even
// width=99999, so the TV app concludes they don't work and falls back to guessing: no 60 fps video
// at all, and nothing sharper than the player's size in CSS pixels (960x540, so 720p). Here a query
// is answered from the hardware decoders' real limits, the display's output mode (no more than it
// shows: a 1080p screen gets 1080p at most) and HDR support, and from how
// much video WebView has managed to show on this device (see the end), so the TV app offers every
// quality the device plays and none that would stall or stutter.

const VIDEO_CODECS = [
  [/^avc[13]\b/, "avc"],
  [/^(hev1|hvc1)\b/, "hevc"],
  [/^(vp9|vp09)\b/, "vp9"],
  [/^av01\b/, "av1"],
];
// Transfer characteristics in a vp09/av01 codec string (ISO/IEC 23091-2): 16 is PQ, 18 is HLG.
const HDR_TRANSFERS = { 16: "smpte2084", 18: "arib-std-b67" };
const MEDIA_CAPABILITIES_TRANSFERS = { srgb: "bt709", pq: "smpte2084", hlg: "arib-std-b67" };

// "video/webm; codecs=\"vp9\"; width=3840" -> { base: "video/webm; codecs=\"vp9\"", params: { width: "3840" } }.
// The parameters answered here are taken out; any others stay for WebView to judge.
const OWN_PARAMS = ["width", "height", "framerate", "bitrate", "eotf"];
function parseType(type) {
  const [mime, ...rest] = String(type).split(";").map((part) => part.trim());
  const kept = [mime];
  const params = {};
  for (const part of rest) {
    const eq = part.indexOf("=");
    const name = part.slice(0, eq).trim().toLowerCase();
    const value = part.slice(eq + 1).trim().replace(/^"|"$/g, "");
    if (eq > 0 && OWN_PARAMS.includes(name)) params[name] = value;
    else kept.push(part);
    if (name === "codecs") params.codecs = value;
  }
  return { mime: mime.toLowerCase(), base: kept.join("; "), params };
}

// Whether a video of this codec, size, frame rate, bitrate and transfer function plays smoothly;
// null where there's nothing to judge (not a video, or a codec not listed in videoDecoders).
function decodes({ mime, params }) {
  if (!mime.startsWith("video/") || !params.codecs) return null;
  const codec = params.codecs.split(",")[0].trim().toLowerCase();
  const family = VIDEO_CODECS.find(([pattern]) => pattern.test(codec))?.[1];
  if (!family) return null;

  const fields = codec.split(".");
  const transfer =
    family === "vp9" ? HDR_TRANSFERS[Number(fields[6])] : family === "av1" ? HDR_TRANSFERS[Number(fields[7])] : undefined;
  const eotfs = [params.eotf, transfer].filter(Boolean);
  if (eotfs.some((eotf) => !videoDecoders.eotf.includes(eotf))) return false; // HDR on an SDR screen

  const decoder = videoDecoders[family];
  const asked = ["width", "height", "framerate", "bitrate"].some((name) => name in params);
  // No hardware decoder: WebView would decode in software, which can't be relied on for any size.
  if (!decoder) return asked ? false : null;

  const tenBit =
    (family === "vp9" && (Number(fields[1]) >= 2 || Number(fields[3]) >= 10)) ||
    (family === "av1" && Number(fields[3]) >= 10) ||
    (family === "hevc" && /^(hev1|hvc1)\.2\b/.test(codec)) ||
    eotfs.some((eotf) => eotf !== "bt709");
  if (tenBit && !decoder.tenBit) return false;

  if (params.bitrate && !(Number(params.bitrate) <= decoder.maxBitrate)) return false;
  const width = Number(params.width || 0);
  const height = Number(params.height || 0);
  const fps = Number(params.framerate || 0);
  if ([width, height, fps].some((n) => !Number.isFinite(n) || n < 0)) return false;
  // The smallest listed size the video fits in (either way round), and the frame rate decoded there.
  const [long, short] = width >= height ? [width, height] : [height, width];
  // Nothing sharper or faster than the screen is sent (see VideoDecoders.screen): on a 1080p output
  // the most is 1080p, and 60 fps only at 60 Hz (59.94 Hz counts as 60).
  const screen = videoDecoders.display;
  if (screen && (long > screen.width || short > screen.height || fps > screen.fps + 0.5)) return false;
  const size = decoder.sizes.find(([w, h]) => long <= w && short <= h);
  if (!size || size[2] === 0) return false;
  if (width * height * fps >= showLimit()) return false;
  return fps <= size[2] + 0.5; // 59.94 fps counts as 60
}

// The functions are wrapped in proxies rather than replaced, so to the page they still look like
// WebView's own (same name, length and "[native code]" source).
MediaSource.isTypeSupported = new Proxy(MediaSource.isTypeSupported, {
  apply(isTypeSupported, self, [type]) {
    const parsed = parseType(type);
    return decodes(parsed) !== false && Reflect.apply(isTypeSupported, self, [parsed.base]);
  },
});

// The TV app also asks MediaCapabilities whether 4K AV1 decodes smoothly, which WebView answers
// with yes even for 8K. Judge the video part the same way; WebView still decides the rest.
if (window.MediaCapabilities) {
  MediaCapabilities.prototype.decodingInfo = new Proxy(MediaCapabilities.prototype.decodingInfo, {
    apply(decodingInfo, self, args) {
      const config = args[0];
      const video = config?.video;
      if (video?.contentType) {
        const parsed = parseType(video.contentType);
        for (const name of ["width", "height", "framerate", "bitrate"]) {
          if (video[name] !== undefined) parsed.params[name] = String(video[name]);
        }
        const eotf = MEDIA_CAPABILITIES_TRANSFERS[video.transferFunction];
        if (eotf) parsed.params.eotf = eotf;
        if (decodes(parsed) === false) {
          return Promise.resolve({ supported: false, smooth: false, powerEfficient: false, configuration: config });
        }
      }
      return Reflect.apply(decodingInfo, self, args);
    },
  });
}

// A decoder fast enough for a stream doesn't mean WebView can show it: it draws every frame itself
// (no hardware video overlay), and on a weak GPU that limits the pixels per second. The onn 4K Pro
// decodes 2160p60 but WebView showed only half its frames; the Shield shows all of them. That limit
// can't be read from the system, so it is measured: when playback drops more than 5% of its frames
// over half a minute, that pixel rate (width x height x frame rate) and anything above it are
// answered "no" from then on, for the next video (YouTube has already chosen this one's qualities).
// It is kept for 30 days, so a one-off slowdown doesn't cap the quality for good.
// It never goes below 1080p at 30 fps: up to 0.9.8 each bad half-minute (in the small picture-in-
// picture window, or the TV busy elsewhere) lowered it again, and the onn ended at 480p. Frames
// dropped in picture-in-picture or with the video not full screen aren't counted, and the key was
// renamed in 0.9.9 so every device starts over.
const SHOW_LIMIT_KEY = "cb2-video-show-limit-2";
const SHOW_LIMIT_FLOOR = 1920 * 1080 * 31; // 1080p30 is always offered
const SHOW_LIMIT_DAYS = 30;
const MEASURE_SECONDS = 30;
const SETTLE_SECONDS = 5; // a new stream or seek starts with a burst of dropped frames
const MAX_DROPPED = 0.05;

function showLimit() {
  try {
    const stored = JSON.parse(localStorage.getItem(SHOW_LIMIT_KEY));
    if (stored && Date.now() - stored.time < SHOW_LIMIT_DAYS * 86400000) return Math.max(stored.pixelRate, SHOW_LIMIT_FLOOR);
  } catch (e) {}
  return Infinity;
}

let measured = null;
setInterval(() => {
  const video = document.querySelector("video");
  if (!video || video.paused || video.seeking || video.playbackRate !== 1 || document.hidden || !video.videoHeight ||
      window.__cb2PictureOnly || video.getBoundingClientRect().width < window.innerWidth * 0.9) {
    measured = null;
    return;
  }
  const { droppedVideoFrames: dropped, totalVideoFrames: total } = video.getVideoPlaybackQuality();
  const now = performance.now() / 1000;
  const stream = `${video.currentSrc} ${video.videoWidth}x${video.videoHeight}`;
  // Start over on a new stream or quality, or when the position jumps (a seek or a skipped segment).
  if (!measured || measured.stream !== stream || Math.abs(video.currentTime - measured.time - (now - measured.now)) > 2) {
    measured = { stream, from: now + SETTLE_SECONDS };
  }
  if (now < measured.from) {
    Object.assign(measured, { dropped, total, start: video.currentTime });
  } else if (now - measured.from >= MEASURE_SECONDS) {
    const frames = total - measured.total;
    const fps = frames / (video.currentTime - measured.start);
    if (frames > 0 && (dropped - measured.dropped) / frames > MAX_DROPPED) {
      const pixelRate = video.videoWidth * video.videoHeight * fps * 0.95; // margin for the fps estimate
      if (pixelRate < showLimit()) localStorage.setItem(SHOW_LIMIT_KEY, JSON.stringify({ pixelRate, time: Date.now() }));
      console.log(`CB2 youtube: ${video.videoWidth}x${video.videoHeight}@${Math.round(fps)} dropped ` +
        `${dropped - measured.dropped} of ${frames} frames; higher qualities are off from the next video`);
    }
    Object.assign(measured, { from: now, dropped, total, start: video.currentTime });
  }
  Object.assign(measured, { time: video.currentTime, now });
}, 1000);
