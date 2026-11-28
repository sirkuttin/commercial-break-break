package com.commercialbreakbreak.app

// One home-screen tile per service. Each is its own activity (not an activity-alias) because
// Android ignores taskAffinity on aliases: alias tiles shared one task, so opening one service
// brought back whichever other service was already open. The service id is in the manifest's
// meta-data for each tile.

class TubiCB2 : ServiceActivity()

class YouTubeCB2 : ServiceActivity()

class PlutoCB2 : ServiceActivity()
