package com.commercialbreakbreak.app

import android.view.KeyEvent

// Social networks, on phones and tablets only: they have no TV interface, so they get a phone
// launcher icon (an activity-alias in the manifest) but no TV tile and no place in the picker.
// Each still has its own activity, for the same reason as the services in Tiles.kt (its own task).

class XCB2 : ServiceActivity()

class BlueskyCB2 : ServiceActivity()

/** The social networks' websites, by id (see [Service.byId]). */
val socialServices = listOf(
    // X's full web app (feed, posting, video, messages). Promoted posts, accounts and trends come in
    // its timeline data and are removed there (x-ads.js), with x-ads.css hiding any that slip by.
    Service(
        id = "x",
        url = "https://x.com/",
        backKey = KeyEvent.KEYCODE_ESCAPE,
        phone = Service.Phone(
            url = "https://x.com/",
            // Promoted posts are removed by a mod (x.ads: x-ads.js, x-ads.css).
            domains = listOf("x.com", "twitter.com", "twimg.com"),
            // Links in posts go through t.co, to X itself or to other sites.
            redirectors = listOf("t.co"),
        ),
    ),
    // Bluesky's web app is the same as its app, and has no ads: nothing to change.
    Service(
        id = "bluesky",
        url = "https://bsky.app/",
        backKey = KeyEvent.KEYCODE_ESCAPE,
        // Links out go through go.bsky.app/redirect.
        phone = Service.Phone(url = "https://bsky.app/", domains = listOf("bsky.app"), redirectors = listOf("go.bsky.app")),
    ),
).associateBy { it.id }
