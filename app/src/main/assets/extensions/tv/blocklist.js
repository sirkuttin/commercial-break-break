// Ad request hosts, per service. A blocked ad request makes the service skip the ad break.
// `host` is a match-pattern host (a wildcard is only allowed as a leading "*.");
// `only`, when set, narrows it to hostnames matching that regex.
const BLOCKLIST = [
  // Tubi's ad server (rainmaker*.production-public.tubi.io) decides each ad break.
  // Tested: with it blocked, the movie starts at once and plays normally.
  { host: "*.production-public.tubi.io", only: /^rainmaker\d*\./ },
  // Tubi's ad videos.
  { host: "ark.tubi.video" },

  // Third-party ad and ad-measurement servers seen on Tubi's pages.
  { host: "*.amazon-adsystem.com" },
  { host: "*.doubleclick.net" },
  { host: "imasdk.googleapis.com" },
];
