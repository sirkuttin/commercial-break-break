// Websites on phones and tablets: Android's WebView offers Widevine only at its software level,
// SW_SECURE_CRYPTO (it has no secure video path), while the sites ask for SW_SECURE_DECODE or
// higher. WebView refuses those requests outright and the site's player stops with an error (Pluto
// TV: "Error Code: 3304", Shaka Player's REQUESTED_KEY_SYSTEM_CONFIG_UNAVAILABLE). A refused
// Widevine request is asked again with those levels lowered to SW_SECURE_CRYPTO (Pluto TV's license
// server then grants keys: live channels and movies play). Players ask in two ways:
// navigator.requestMediaKeySystemAccess, and (Shaka Player) navigator.mediaCapabilities.decodingInfo
// with a key system configuration.
//
// It can't get past a license server that wants a verified platform: Paramount+'s refuses its
// website's licenses to Android's Widevine ("The clients' platform status (noVerification) is
// restricted", HTTP 403), whatever browser the site is told it is.

const SOFTWARE = "SW_SECURE_CRYPTO";
const isWidevine = (keySystem) => typeof keySystem === "string" && keySystem.startsWith("com.widevine");
const lower = (robustness) => (robustness && robustness !== SOFTWARE ? SOFTWARE : robustness);

const request = navigator.requestMediaKeySystemAccess;
if (request) {
  const lowerAll = (capabilities) => capabilities?.map((c) => ({ ...c, robustness: lower(c.robustness) }));
  navigator.requestMediaKeySystemAccess = async function (keySystem, configs) {
    try {
      return await request.call(navigator, keySystem, configs);
    } catch (e) {
      if (!isWidevine(keySystem) || !Array.isArray(configs)) throw e;
      const retry = configs.map((c) => ({ ...c, videoCapabilities: lowerAll(c.videoCapabilities), audioCapabilities: lowerAll(c.audioCapabilities) }));
      if (JSON.stringify(retry) === JSON.stringify(configs)) throw e;
      console.log(`CB2 widevine: access asked again at ${SOFTWARE}`);
      return request.call(navigator, keySystem, retry);
    }
  };
}

const decodingInfo = window.MediaCapabilities?.prototype.decodingInfo;
if (decodingInfo) {
  MediaCapabilities.prototype.decodingInfo = async function (config) {
    const result = await decodingInfo.call(this, config);
    const keys = config?.keySystemConfiguration;
    if (result.supported || !keys || !isWidevine(keys.keySystem)) return result;
    const retry = {
      ...config,
      keySystemConfiguration: {
        ...keys,
        ...(keys.video && { video: { ...keys.video, robustness: lower(keys.video.robustness) } }),
        ...(keys.audio && { audio: { ...keys.audio, robustness: lower(keys.audio.robustness) } }),
      },
    };
    if (JSON.stringify(retry) === JSON.stringify(config)) return result;
    const lowered = await decodingInfo.call(this, retry);
    if (lowered.supported) console.log(`CB2 widevine: ${config.video?.contentType ?? config.audio?.contentType} supported at ${SOFTWARE}`);
    return lowered.supported ? lowered : result;
  };
}
