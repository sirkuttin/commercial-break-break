# Commercial Break² remote config

This branch holds only the app's signed remote config, `cb2-config.json`. The app reads it from
https://raw.githubusercontent.com/sirkuttin/commercial-break-break/config/cb2-config.json
once a day, with its update check, and ignores it unless its signature checks out with the public key
built into the app. It is data only (settings forced off, a minimum version, a few strings); it never
carries code.

Don't edit it here: use `tools/config.ps1` on main (see docs/development.md, "Remote config").