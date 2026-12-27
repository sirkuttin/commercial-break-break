package com.commercialbreakbreak.app

import android.app.Activity
import android.app.ActivityManager
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.PowerManager
import android.util.Rational
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject

/**
 * Shows one service's TV web app full-screen in Android's WebView. The TV app does its own D-pad
 * navigation; this activity only translates the remote's Back button (and any keys in
 * [Service.keyMap]) into the keys the TV app expects, and a game controller's buttons and sticks
 * into the remote's keys (see [Gamepad]).
 */
abstract class ServiceActivity : Activity() {

    private lateinit var service: Service
    private lateinit var view: WebView
    private lateinit var gamepad: Gamepad
    /** False on phones and tablets, which get the service's mobile website, driven by touch. */
    private var tv = true
    private lateinit var phone: PhoneScreen
    private var phoneRequests: Requests? = null
    /** Phones, for services with background play: keeps a video playing with the app in the background. */
    private var backgroundPlay: BackgroundPlay? = null
    /** TVs only: which controller button does what, shown while a controller is in use. */
    private var hints: ButtonHints? = null
    /** True while a key made from controller input is handled, so the hints don't take it for the remote. */
    private var replaying = false
    /** What playback.js last reported: [PLAYING], [PAUSED], [LIVE], [BROWSE], or null before it has (see [watchPlayback]). */
    private var playerState: String? = null
    /** What youtube-tv-chapters.js last reported: [NO_CHAPTERS], "watching" or [IN_PLAYER] (see [watchChapters]). */
    private var chapterState = NO_CHAPTERS
    /** The page that reported it, which opens the chapters when asked. */
    private var chapterPage: JavaScriptReplyProxy? = null
    /** OK pressed in the player, held back until it is let go (a press) or held (the chapters). */
    private var heldSelect: KeyEvent? = null
    /** A key whose press opened the chapters: the rest of that press (repeats, release) goes nowhere. */
    private var swallowed: Int? = null
    /** When each media key was last offered to the page (SystemClock.uptimeMillis), for [mediaOffered]. */
    private val mediaOfferedAt = HashMap<Int, Long>()
    /** The service's mods as its pages were set up with (see [applyMods]). */
    private lateinit var mods: Mods.State
    private lateinit var requests: Requests
    /** The page scripts added for [mods], replaced when they change. */
    private var scripts: ScriptHandler? = null
    /** The page that last reported over cb2Mod (see [watchMods]): it gets R3's jump to the highlight. */
    private var modPage: JavaScriptReplyProxy? = null
    /** True while the video on screen has a SponsorBlock highlight R3 jumps to (YouTube). */
    private var highlight = false
    /** TVs: what the page plays, announced in a media session for launchers (see [NowPlaying]). */
    private var nowPlaying: NowPlaying? = null
    /** TVs that have picture-in-picture: Home takes a playing video into a small window (see [ServicePip]). */
    private var pipSupported = false
    /** In the small window (picture-in-picture). */
    private var inPip = false
    /** Picture-in-picture was just granted: onPause comes before the window says so. */
    private var enteringPip = false
    /** What Android was last told (Android 12+: whether Home takes the screen in by itself; the shape), or null. */
    private var pipParamsSet: Triple<Boolean, Int, Int>? = null
    /**
     * Every Home (or other app) gets one log line: into picture-in-picture, or why not. True once this
     * time out of the front has had it; [leftWhy] is the reason as the screen paused (before the
     * page's video is held as paused), for the line onStop writes when onUserLeaveHint didn't.
     */
    private var leaveLogged = false
    private var leftWhy: String? = null
    /** One of the app's own screens is opening over this one (see [startActivityForResult]). */
    private var ownScreenOpening = false
    /** The page's end of cb2Pip (picture-only.js): the video alone while the window is small. */
    private var pipPage: JavaScriptReplyProxy? = null
    /** This screen's way of closing its small window, for another CB² video (see [ServicePip.opened]). */
    private val closeSmall: () -> Unit = { closeSmallWindow() }
    /** The small window with nothing playing in it for [ServicePip.NOTHING_PLAYS_MS] closes. */
    private val nothingPlays = Runnable {
        if (inPip && nowPlaying?.latest?.active != true) {
            Cb2Log.i(TAG, "${service.id}: nothing has played in the small window for a while, closing it")
            closeSmallWindow()
        }
    }
    private var nothingPlaysPending = false
    /**
     * Android said yes to [enterPictureInPictureMode] but may never call
     * [onPictureInPictureModeChanged] (seen on the Shield, 2026-12-07: Pluto TV's screen went into the
     * small window and the callback never came, so the window wasn't registered with [ServicePip]
     * and stayed up when Tubi CB² was opened, and Tubi's own Home was then refused). Checked a moment
     * later, and handled as the callback would be.
     */
    private val pipCheck = Runnable {
        if (::view.isInitialized && !inPip && isInPictureInPictureMode) {
            Cb2Log.i(TAG, "${service.id}: in picture-in-picture without Android saying so; handled as if it had")
            pipModeChanged(true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tv = Device.isTv(this)
        if (tv) {
            keepScreenOn(null)
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            Device.hidePhoneIcons(this)
        }

        // Each service's activity (see Tiles.kt) names its service in the manifest's meta-data.
        // The activity class is the fallback, should the meta-data be missing.
        val info = runCatching { packageManager.getActivityInfo(componentName, PackageManager.GET_META_DATA) }.getOrNull()
        val id = info?.metaData?.getString("service") ?: tiles.firstOrNull { it.activity == javaClass }?.id
        val base = Service.byId(id)
        if (base == null) {
            // Not worth a crash (an old launcher shortcut, say): say so and close.
            Cb2Log.w(TAG, "no service for $componentName")
            Toast.makeText(this, "Commercial Break²: unknown service, please reinstall", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        if (tv && !base.tv) {
            // A phone-only service (opened on a TV with adb or a copied shortcut): it has no TV app.
            Toast.makeText(this, "${info?.loadLabel(packageManager) ?: "This service"} is for phones and tablets only", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        // A phone's first service on a fresh install asks which services to show first, then opens
        // (see PhoneSetupActivity). Before any WebView: an install with WebView data isn't asked.
        // Debug builds: `--ez first_run true` asks anyway, to check it on a set-up phone.
        val askFirst = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 && intent.getBooleanExtra("first_run", false)
        if (!tv && savedInstanceState == null && (askFirst || ServiceChoice.askOnPhone(this))) {
            startActivity(PhoneSetupActivity.firstRun(this, base.id))
            finish()
            return
        }
        service = if (tv) base else base.forPhone()
        mods = Mods.state(this, service.id, tv)
        Mods.noteOn(this, mods)
        gamepad = Gamepad(service.menuKey) { replay(it) }

        // Debug builds can be inspected over adb (chrome://inspect).
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) WebView.setWebContentsDebuggingEnabled(true)

        val pageView = if (service.backgroundPlay && mods.on(BACKGROUND_PLAY)) BackgroundPlay.PageView(this) else null
        view = pageView ?: WebView(this)
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true // the TV apps keep their state (guest choice, settings) there
            // Autoplay only for services that ask for it (see Service.autoplay): it makes Tubi start a
            // movie on launch, and YouTube plays fine after a key press.
            mediaPlaybackRequiresUserGesture = !service.autoplay
            // The remote config can replace it (RemoteConfig.userAgent).
            RemoteConfig.userAgent(this@ServiceActivity, service)?.let { userAgentString = it }
            // A TV service with no TV web app shows its desktop website (Prime Video).
            if (tv && service.desktopSite) PhoneScreen.asChrome(view, desktop = true, windows = service.desktopWindows)
            // Lets the page's viewport tag (set to Service.layoutWidth in addPageAssets) choose the
            // layout width, and scales that width to fit the screen.
            if (service.layoutWidth != null) {
                useWideViewPort = true
                loadWithOverviewMode = true
            }
        }
        // Sign-ins can go through the service's other domains.
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
        if (!tv) {
            val ownHosts = listOf(service.origin.substringAfter("://")) + service.phone?.domains.orEmpty()
            val name = info?.loadLabel(packageManager)?.toString()?.removeSuffix(" CB²") ?: service.id
            phone = PhoneScreen(this, view, service.phone?.desktopSite == true, ownHosts, service.phone?.redirectors.orEmpty(), service.url, name)
        }

        val appContext = applicationContext
        val serviceId = service.id
        requests = Requests(service, view.settings.userAgentString, mods) { mod -> Mods.acted(appContext, serviceId, mod) }
        if (!tv) {
            Requests.watchServiceWorkers(requests)
            phoneRequests = requests
        }
        view.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) = requests.intercept(request)

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                !tv && phone.overrideLoading(request)

            // A TV app's own "exit" (Pluto's "exit Pluto TV?" dialog) closes the window, which WebView
            // turns into a blank page: return to the picker instead.
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                if (url == "about:blank" && !isFinishing) leave()
            }

            // Also called for the page's own navigations (a single-page app's route changes).
            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                requests.pageChanged(url)
            }

            // Phones: Google refusing to sign in here gets a message rather than its error page.
            override fun onPageFinished(view: WebView, url: String) {
                if (!tv) phone.pageFinished(url)
            }

            // Back to a page that was the answer to a form (Amazon's sign-in codes) is not in the cache:
            // Chrome's "error cache missed" page, which nothing on the screen gets out of. Loads the
            // service's home instead, a moment later (a load started before the error page is shown
            // is lost to it), and not if that is what failed, which would go on forever.
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (!service.sharedTvRules || !request.isForMainFrame || !error.description.contains("CACHE_MISS", ignoreCase = true)) return
                val failed = request.url.toString()
                if (failed.trimEnd('/') == service.url.trimEnd('/')) return
                Cb2Log.w(TAG, "${service.id}: ${failed.take(80)} was not in the cache, loading the home page")
                view.postDelayed({ if (!isFinishing) view.loadUrl(service.url) }, 500)
            }

            // WebView hands keys the page ignored back to Android, which turns an unused Escape into
            // its fallback, Back, which is translated into Escape again: an endless stream of Escapes
            // that keeps reopening Pluto's exit dialog. The page is the only thing that acts on keys.
            override fun onUnhandledKeyEvent(view: WebView, event: KeyEvent) {}

            // Without this a crashed or killed page renderer takes the whole app down.
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                Cb2Log.w(TAG, "page renderer gone (crashed: ${detail.didCrash()}), reloading")
                recreate()
                return true
            }
        }
        view.webChromeClient = object : WebChromeClient() {
            // YouTube's TV app requires Widevine (EME) and otherwise reports "This video format is not
            // supported". Nothing else (camera, microphone, ...) is granted.
            override fun onPermissionRequest(request: PermissionRequest) {
                val granted = request.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
                if (granted.isEmpty()) request.deny() else request.grant(granted.toTypedArray())
            }

            // WebView draws a grey play button over videos without a poster; show nothing instead.
            override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)

            // The mobile sites' video full-screen button (the TV apps are full-screen already).
            override fun onShowCustomView(custom: View, callback: CustomViewCallback) {
                if (tv) super.onShowCustomView(custom, callback) else phone.showVideo(custom, callback)
            }

            override fun onHideCustomView() {
                if (tv) super.onHideCustomView() else phone.hideVideo()
            }

            // Phones: "Continue with Google" and other sign-ins' popups (see SignInPopup). TVs keep
            // WebView's single window (multiple windows are only turned on for phones).
            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean =
                !tv && phone.openWindow(isUserGesture, resultMsg)

            // Page console messages go to logcat for diagnosis.
            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                Cb2Log.i(CONSOLE_TAG, message.message())
                return true
            }
        }
        addPageAssets()
        watchMods()
        if (pageView != null) backgroundPlay = BackgroundPlay(this, service.id, pageView, pageOrigins())

        if (tv) {
            val hints = ButtonHints(this) { dispatchKeyEvent(it) }.apply {
                mods = { openMods() }
                controllerSettings = { startActivity(ControllerSettings.intent(this@ServiceActivity)) }
                report = { ReportActivity.open(this@ServiceActivity, service = service.id) }
                place = { boxes, done -> placePrompt(boxes, done) }
                setScreen(controllerScreen())
            }
            this.hints = hints
            watchPlayback()
            nowPlaying = NowPlaying(this, service.id, view, pageOrigins()) { mediaOffered(it) }.apply {
                changed = { pipFollow() }
                tracker = ContinueWatching.tracker(applicationContext, service.id, serviceName())
                resumed = { resumeDone() }
                closeWindow = { closeSmallWindow("its small window closed, Stop from the media session") }
            }
            pipSupported = packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
            watchPip()
            // Listened for even with the mod off: the mod can be turned on while the service is open.
            if (service.chapters) watchChapters()
            if (service.id == "pluto") watchPluto()
            if (service.id == "paramount") watchParamountTv()
            if (service.id == "primevideo") watchPrime()
            setContentView(FrameLayout(this).apply {
                addView(view)
                addView(hints, ButtonHints.overlayParams())
            })
        } else {
            setContentView(phone.root)
            Look.lightBarIcons(window) // the page sits below the status bar, on black
            if (service.id == "paramount") watchParamount()
        }
        // Before the update check, which may fetch the config (see configTaken).
        RemoteConfig.taken.add(configTaken)
        Updates.onOpen(this)
        SleepTimer.prefs(this).registerOnSharedPreferenceChangeListener(sleepTimerChanged)
        watchSleepTimer()
        view.requestFocus()

        // A launch can name a page within the service (e.g. a YouTube video); anything else opens its
        // home. A screen rebuilt for a mod (see applyMods) returns to the page it showed.
        val page = savedInstanceState?.getString(PAGE) ?: intent.dataString
        view.loadUrl(page?.takeIf { it.startsWith(service.url) } ?: service.url)
        if (savedInstanceState == null) startResume(intent)
        if (savedInstanceState?.getBoolean(APPLIED) == true) showApplied()
    }

    /**
     * The launcher's Continue watching opened this screen on a title (see [ContinueWatching.intentUri]:
     * the title's page as the data, its id and place as extras): once the page plays it, it seeks to the
     * place and plays (see [NowPlaying.resume]). The page may not play on its own until a key is pressed
     * (see Service.autoplay), so that is allowed until it has played.
     */
    private fun startResume(intent: Intent) {
        val item = intent.getStringExtra(ContinueWatching.EXTRA_ITEM) ?: return
        if (!tv) return
        val position = intent.getLongExtra(ContinueWatching.EXTRA_RESUME_MS, 0).coerceAtLeast(0)
        Cb2Log.i(TAG, "${service.id}: opened on $item at ${position / 1000} s")
        if (view.settings.mediaPlaybackRequiresUserGesture) {
            view.settings.mediaPlaybackRequiresUserGesture = false
            gestureRestore = true
        }
        nowPlaying?.resume(item, position)
    }

    /** The page has played the title it was opened on (or the wait is over): playing needs a key press again, as the service wants. */
    private fun resumeDone() {
        if (!gestureRestore) return
        gestureRestore = false
        view.settings.mediaPlaybackRequiresUserGesture = !service.autoplay
    }

    /** True while [startResume] has let the page play without a key press. */
    private var gestureRestore = false

    /**
     * The screen is open already and is opened on a title (the launcher's Continue watching again): the
     * title's page replaces the page, or, for YouTube, which starts over at its account screen when
     * its page is loaded again, is opened inside the page that is there (see now-playing.js's
     * __cb2OpenVideo), the page loaded only if that can't.
     */
    private fun openTitle(intent: Intent) {
        val item = intent.getStringExtra(ContinueWatching.EXTRA_ITEM) ?: return
        val link = intent.dataString?.takeIf { it.startsWith(service.url) } ?: return
        startResume(intent)
        if (nowPlaying?.latest?.item == item) return
        if (service.id == "youtube") {
            view.evaluateJavascript("window.__cb2OpenVideo ? window.__cb2OpenVideo(${JSONObject.quote(item)}) : false") { done ->
                if (done != "true" && !isDestroyed) view.loadUrl(link)
            }
        } else {
            view.loadUrl(link)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::view.isInitialized) view.url?.let { outState.putString(PAGE, it) }
        if (restartedForMods) outState.putBoolean(APPLIED, true)
    }

    /** True once the screen is being rebuilt for a changed mod (see [applyMods]). */
    private var restartedForMods = false

    override fun onResume() {
        super.onResume()
        if (::view.isInitialized) {
            // The app's own player had a title from this page: the page hears how it ended, or the
            // player comes back to full screen. A player with another service's title, in
            // picture-in-picture or out of sight, closes instead (see NativePlayer.meeting).
            NativePlayer.pageShown(service.id)
            // So does another service's page in picture-in-picture (one CB² video at a time).
            ServicePip.pageShown(service.id)
            applyMods()
            // In front again (and the app's player may be done with the title: the page's session
            // counts again); Play from a launcher's card may have brought it back, to play here.
            nowPlaying?.screenShown()
            // The setting may have changed meanwhile.
            pipParamsSet = null
            leaveLogged = false
            leftWhy = null
            ownScreenOpening = false
            pipFollow()
            // The picker comes back on this service, however it was opened (a home-screen tile or
            // the launcher's row as well as the picker) and however it is left (Back, Home).
            if (tv && tiles.any { it.id == service.id }) ServiceChoice.tvPrefs(this).edit().putString(ServiceChoice.LAST, service.id).apply()
        }
        // After a crash: "Commercial Break² closed unexpectedly. Report it?" (once).
        ReportActivity.askAfterCrash(this, service.id)
    }

    /**
     * Pluto's movies and episodes go to the app's own HD player (see [PlutoNative], pluto-native.js):
     * the page asks over cb2Pluto, holding its stream request, and hears how it ended as it shows again.
     */
    private fun watchPluto() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(view, "cb2Pluto", setOf(service.origin)) { _, message, _, isMainFrame, reply ->
            if (!isMainFrame || !PlutoNative.enabled(service, mods, tv)) return@addWebMessageListener
            val request = message.data?.let { PlutoNative.parse(it) } ?: return@addWebMessageListener
            val source = PlutoSource(applicationContext, request, view.settings.userAgentString)
            NativePlayer.begin(this, source) { ending -> answerPage(reply, ending) }
            nowPlaying?.refresh() // the player's own session counts meanwhile
        }
    }

    /**
     * Phones: Paramount+'s movies and episodes go to the app's own player (see [ParamountNative],
     * paramount-native.js): the page says which title it opened over cb2Paramount, and hears how
     * the player ended as it shows again (it then goes back from the title).
     */
    private fun watchParamount() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(view, "cb2Paramount", pageOrigins()) { _, message, _, isMainFrame, reply ->
            if (!isMainFrame || !ParamountNative.enabled(service, mods, tv)) return@addWebMessageListener
            val request = message.data?.let { ParamountNative.parse(it) } ?: return@addWebMessageListener
            ParamountNative.play(this, request, view.settings.userAgentString) { ending -> answerPage(reply, ending) }
        }
    }

    /**
     * TVs: Paramount+'s movies and episodes go to the app's own player (see [ParamountNative],
     * paramount-tv-native.js): the page asks over cb2Paramount, holding its licence token request,
     * and hears how it ended as it shows again (it plays the title itself if the player couldn't).
     * Listened for even with the mod off: the mod can be turned on while the service is open.
     */
    private fun watchParamountTv() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(view, "cb2Paramount", setOf(service.origin)) { _, message, _, isMainFrame, reply ->
            if (!isMainFrame || !ParamountNative.tvEnabled(service, mods, tv)) return@addWebMessageListener
            val request = message.data?.let { ParamountNative.parseTv(it) } ?: return@addWebMessageListener
            ParamountNative.playTv(this, request, view.settings.userAgentString) { ending -> answerPage(reply, ending) }
            nowPlaying?.refresh() // the player's own session counts meanwhile
        }
    }

    /**
     * TVs: Prime Video's movies and episodes go to the app's player (see [PrimeNative],
     * primevideo-native.js): the page says what plays and from where once it plays, its own video
     * paused, and hears how the app's player ended. On "done" it is given the place reached too, so
     * that Amazon's own resume point follows (the page's player reports it as it closes).
     * Listened for even with the mod off: the mod can be turned on while the service is open.
     */
    private fun watchPrime() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(view, PrimeNative.CHANNEL, setOf(service.origin)) { _, message, _, isMainFrame, reply ->
            if (!isMainFrame || !PrimeNative.enabled(service, mods, tv)) return@addWebMessageListener
            val request = message.data?.let { PrimeNative.parse(it) } ?: return@addWebMessageListener
            val appContext = applicationContext
            val source = PrimeSource(request, view.settings.userAgentString)
            NativePlayer.begin(this, source) { ending ->
                val answer = JSONObject()
                when (ending) {
                    is NativePlayer.Ending.Page -> answer.put("go", "page").put("position", ending.position / 1000.0)
                    // Watched to the end: the page marks it watched and goes on to the next episode.
                    NativePlayer.Ending.Done -> if (source.watchedToEnd) answer.put("go", "ended") else answer.put("go", "done")
                        .put("position", (PlayerResume.saved(appContext, "primevideo", request.title.id)?.position ?: 0) / 1000.0)
                    null -> answer.put("go", "released")
                }
                runCatching { reply.postMessage(answer.toString()) }
            }
            nowPlaying?.refresh() // the player's own session counts meanwhile
        }
    }

    /**
     * Tells the page how the app's player ended (null: it went on in picture-in-picture). Except
     * when the page is to play the title itself, the page then goes back to where the title was
     * chosen (Pluto closes its loading screen with Back).
     */
    private fun answerPage(reply: JavaScriptReplyProxy, ending: NativePlayer.Ending?) {
        val answer = JSONObject()
        when (ending) {
            is NativePlayer.Ending.Page -> answer.put("go", "page").put("position", ending.position / 1000)
            NativePlayer.Ending.Done -> answer.put("go", "done")
            null -> answer.put("go", "released")
        }
        runCatching { reply.postMessage(answer.toString()) }
    }

    /**
     * Brings the open service up to date with its mods, as changed on its Settings screen (opened from
     * here or elsewhere): page scripts and flags take a reload at the same address, a mod that
     * decides how the screen is built rebuilds it (see [Mods.Apply]).
     */
    private fun applyMods() {
        val next = Mods.state(this, service.id, tv)
        val change = mods.change(next)
        mods = next
        requests.mods = next
        Mods.noteOn(this, next)
        when (change) {
            Mods.Apply.RESTART -> {
                // The rebuilt screen says "Settings applied" (see onCreate).
                restartedForMods = true
                recreate()
            }
            Mods.Apply.RELOAD -> {
                Cb2Log.i(TAG, "mods changed, reloading ${view.url}")
                scripts?.remove()
                scripts = null
                addPageAssets()
                chapterState = NO_CHAPTERS
                chapterPage = null
                highlight = false
                hints?.setScreen(controllerScreen())
                view.reload()
                showApplied()
            }
            else -> {}
        }
    }

    /** The note "Settings applied", bottom left for 2 s: shown after a change made the page reload. */
    private fun showApplied() {
        val note = SettingsApplied(this)
        addContentView(note, note.layoutParams())
        note.show()
    }

    /** Opens the Settings screen for this service (see [ModsActivity]); coming back applies its changes. */
    private fun openMods() {
        startActivity(ModsActivity.intent(this, service.id))
    }

    /**
     * Keeps up with what the mods' page scripts report over cb2Mod (the service's own pages only):
     * that a mod acted (`{"acted": id}`, for its health), and on TVs whether the video has a
     * SponsorBlock highlight (`{"highlight": true|false}`), Back at the TV app's top level
     * (`{"leave": true}`: back to the picker) and Back a page (`{"back": true}`, see [pageBack]).
     */
    private fun watchMods() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(view, "cb2Mod", pageOrigins()) { _, message, _, isMainFrame, reply ->
            val report = message.data?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@addWebMessageListener
            report.optString("acted").takeIf { it.isNotEmpty() }?.let { Mods.acted(this, service.id, it) }
            if (isMainFrame) modPage = reply
            // Back on a TV app's top level, where the app itself has nowhere to go (youtube-keys.js,
            // paramount.js): leave to the picker, as holding Back does.
            if (isMainFrame && tv && report.optBoolean("leave") && !isFinishing) {
                Cb2Log.i(TAG, "the page asked to leave (Back at its top level)")
                leave()
            }
            if (isMainFrame && tv && report.optBoolean("back") && !isFinishing) pageBack()
            // Whether R3 has a SponsorBlock highlight to jump to (youtube.js), for the controller guide.
            if (isMainFrame && report.has("highlight") && report.optBoolean("highlight") != highlight) {
                highlight = report.optBoolean("highlight")
                hints?.setScreen(controllerScreen())
            }
        }
    }

    /**
     * Back a page for a page script that has nothing of its own to close (primevideo-tv.js): past
     * the sign-in pages once signed in, and to the picker from the first page after them (see [SignInHistory]).
     */
    private fun pageBack() {
        val step = runCatching { SignInHistory.step(view) }.getOrNull()
        if (step == null) {
            Cb2Log.i(TAG, "${service.id}: Back at the first page, leaving")
            leave()
        } else {
            Cb2Log.i(TAG, "${service.id}: Back ${-step} page(s)")
            view.goBackOrForward(step)
        }
    }

    /** A remote's Menu key, held back until it is let go (a press, for the page) or held (the Settings screen). */
    private var heldMenu: KeyEvent? = null

    /** Holding a remote's Menu key opens the Settings screen (see dispatchKeyEvent); true if the key was taken. */
    private fun menuKey(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val held = heldMenu
            if (event.repeatCount == 0) {
                heldMenu = event
            } else if (event.isLongPress || (held != null && event.eventTime - held.downTime >= ViewConfiguration.getLongPressTimeout())) {
                // The long press alone counts: the Shield keeps a Menu press's first DOWN from the app.
                heldMenu = null
                openMods()
            }
            return true
        }
        val held = heldMenu ?: return true // the end of a press that opened the Settings screen
        heldMenu = null
        // WebView gives pages no key for Menu at all, so Prime Video's page (which opens its player's
        // Settings on it, as Amazon's TV app does) is sent Info instead.
        if (service.id == "primevideo") {
            view.dispatchKeyEvent(withKeyCode(held, KeyEvent.KEYCODE_INFO))
            view.dispatchKeyEvent(withKeyCode(event, KeyEvent.KEYCODE_INFO))
            return true
        }
        super.dispatchKeyEvent(held)
        super.dispatchKeyEvent(event)
        return true
    }

    /**
     * Adds the service's page scripts and style sheets (its own, then those of its mods that are on)
     * to its pages before the page's own scripts run, so they can hook what they need to (YouTube's
     * ad filters patch JSON.parse). Each script gets `cb2Mods`, the mods' settings (see [Mods]), and
     * `cb2Acted(id)`, for a mod to say it acted. Kept in the page's own scopes, not on window.
     */
    private fun addPageAssets() {
        @Suppress("DEPRECATION") // Activity.getDisplay is API 30
        val screen = if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay
        val decoders = if (service.videoDecoders) "const videoDecoders = ${VideoDecoders.json(screen)};\n" else ""
        val prelude = "const cb2Mods = ${mods.json()};\n" +
            "const cb2Acted = (id) => { try { cb2Mod.postMessage(JSON.stringify({ acted: id })); } catch (e) {} };\n" + decoders
        val sources = (service.pageAssets + mods.assets).map { name ->
            val source = assets.open("page/$name").use { it.readBytes().decodeToString() }
            if (name.endsWith(".css")) {
                // A constructed style sheet: pages with a strict style-src (YouTube) refuse <style> elements.
                "(() => { const sheet = new CSSStyleSheet(); sheet.replaceSync(${JSONObject.quote(source)}); " +
                    "document.adoptedStyleSheets = [...document.adoptedStyleSheets, sheet]; })();"
            } else {
                // Each script in its own scope, so they can't clash with each other or the page.
                "(() => {\n$prelude$source\n})();"
            }
        } + listOfNotNull(service.layoutWidth?.let { width ->
            val source = assets.open("page/layout-width.js").use { it.readBytes().decodeToString() }
            "(() => {\nconst layoutWidth = $width;\n$source\n})();"
        }, if (tv) {
            // Every TV service: tells the controller hints what the player is doing (see watchPlayback).
            "(() => {\n${assets.open("page/playback.js").use { it.readBytes().decodeToString() }}\n})();\n" +
                // Every TV service: what plays, for the media session launchers show (see NowPlaying).
                "(() => {\nconst serviceName = ${JSONObject.quote(serviceName())};\n" +
                "${assets.open("page/${NowPlaying.SCRIPT}").use { it.readBytes().decodeToString() }}\n})();\n" +
                // Every TV service: the video alone in picture-in-picture's small window (see watchPip).
                "(() => {\n${assets.open("page/$PICTURE_ONLY").use { it.readBytes().decodeToString() }}\n})();"
        } else {
            null
        }, if (PlutoNative.enabled(service, mods, tv)) {
            // Pluto on a TV with hardware Widevine: movies and episodes go to the HD player (see watchPluto).
            "(() => {\n$prelude${assets.open("page/${PlutoNative.SCRIPT}").use { it.readBytes().decodeToString() }}\n})();"
        } else {
            null
        }, if (PrimeNative.enabled(service, mods, tv)) {
            // Prime Video on a TV with hardware Widevine, the test setting on: titles go to the app's player (see watchPrime).
            "(() => {\n$prelude${assets.open("page/${PrimeNative.SCRIPT}").use { it.readBytes().decodeToString() }}\n})();"
        } else {
            null
        }, if (ParamountNative.tvEnabled(service, mods, tv)) {
            // Paramount+ on a TV with hardware Widevine: movies and episodes go to the app's player (see watchParamountTv).
            "(() => {\n$prelude${assets.open("page/${ParamountNative.TV_SCRIPT}").use { it.readBytes().decodeToString() }}\n})();"
        } else {
            null
        }, if (view is BackgroundPlay.PageView) {
            // Phones: keeps the page playing when hidden, and reports what plays (see BackgroundPlay).
            "(() => {\n$prelude${assets.open("page/background-play.js").use { it.readBytes().decodeToString() }}\n})();"
        } else {
            null
        })
        if (sources.isEmpty()) return
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            scripts = WebViewCompat.addDocumentStartJavaScript(view, sources.joinToString("\n"), pageOrigins())
        } else {
            Cb2Log.w(TAG, "this WebView can't add page scripts; ad filters and fixes are off")
        }
    }

    /** The service's name as its tile shows it ("Pluto TV"). */
    private fun serviceName() = tiles.firstOrNull { it.id == service.id }?.name ?: service.id

    /** The service's own pages: those that get its page scripts. */
    private fun pageOrigins() = setOf(service.origin) + if (service.onPhone) service.phone!!.otherOrigins else service.otherOrigins

    /**
     * What is on screen for the controller guidance ([ButtonHints]): the player (playing or paused),
     * browsing or live TV as playback.js reported, and what Y does (see [Gamepad]).
     */
    private fun controllerScreen(): ButtonHints.Screen {
        // YouTube's menu key opens search (or, during a video with chapters, the chapters); the
        // others' is a Back step towards their side menu.
        val y = service.menuKey?.let {
            when {
                chapterState != NO_CHAPTERS -> "Chapters"
                it == KeyEvent.KEYCODE_SEARCH -> "Search"
                else -> "Menu"
            }
        }
        val name = serviceName()
        // R3 jumps to a SponsorBlock highlight on YouTube only (youtube.js).
        val r3 = if (service.id == "youtube") highlight else null
        return ButtonHints.serviceScreen(name, playerState, y, chapterState != NO_CHAPTERS, r3, promptCorner())
    }

    /**
     * Where the corner prompt goes, clear of the service's logo (the design's top right, 32 dp down
     * and 48 dp in, is free in YouTube's player and in Pluto's and Paramount+'s screens). The TV
     * pages lay out in dp (960 wide at 1080p and 720p alike), so these hold on every TV.
     */
    private fun promptCorner() = when {
        // The YouTube logo sits at the top right while browsing (about 808 to 906 dp across, 40 to 64
        // down): the prompt goes beside it, on the line of the search bar.
        service.id == "youtube" && playerState == BROWSE -> ButtonHints.Corner(32, 176)
        // Tubi's logo (852 to 925 dp, 28 to 51 down) is on its browse screens and over a title's
        // trailer: the prompt goes under it (on browse screens above the first row's posters, from
        // 104 dp down).
        service.id == "tubi" -> ButtonHints.Corner(60, 48)
        else -> ButtonHints.Corner.DEFAULT
    }

    /**
     * Where the corner prompt has room on the page (playback.js's __cb2PromptRoom): the first of
     * [boxes] (screen pixels, the hints overlay's, which covers the page) with none of the page's
     * controls, words or small pictures under it. A page that doesn't answer (the script isn't
     * there, a page of another site) gets the first.
     */
    private fun placePrompt(boxes: List<android.graphics.Rect>, done: (Int) -> Unit) {
        val width = view.width
        if (width == 0) return done(0)
        val list = boxes.joinToString(",", "[", "]") { "[${it.left},${it.top},${it.right},${it.bottom}]" }
        view.evaluateJavascript("window.__cb2PromptRoom ? window.__cb2PromptRoom($list, $width) : 0") { result ->
            done(result?.toIntOrNull() ?: 0)
        }
    }

    /**
     * The TV's screen stays on while a video plays (and until the page has said what it is doing);
     * browsing, or a video left paused, lets it go to the screensaver as the system's settings say.
     * (Not for a service without [Service.sharedTvRules]: its screen stays on.)
     */
    private fun keepScreenOn(state: String?) {
        if ((state == BROWSE || state == PAUSED) && service.sharedTvRules) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /**
     * Keeps up with what playback.js reports: each start or resume of a video, so the hints keep out
     * of its first seconds, and whether a video fills the screen and plays, which decides the hints'
     * buttons. (The app's audio can't tell: WebView keeps its audio stream running through pauses.)
     * Only the service's own pages get the reporting object; the player state counts from the page
     * itself, not its frames.
     */
    private fun watchPlayback() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(view, "cb2Playback", setOf(service.origin)) { _, message, _, isMainFrame, _ ->
            when (val state = message.data) {
                PLAY -> hints?.playbackStarted()
                PLAYING, PAUSED, LIVE, BROWSE -> if (isMainFrame && state != playerState) {
                    playerState = state
                    if (tv) keepScreenOn(state)
                    hints?.setScreen(controllerScreen())
                }
                // What the page's videos were like at a change of state ("log paused; 1 video(s); ...").
                else -> if (state?.startsWith("log ") == true) Cb2Log.i(TAG, "playback ${if (isMainFrame) "" else "(frame) "}${state.removePrefix("log ")}")
            }
        }
    }

    /**
     * Keeps up with what youtube-tv-chapters.js reports: whether a video with chapters is on screen,
     * and whether the player (the video or its controls) has the focus. That decides what a
     * controller's Y and holding OK do (see [chapterKey]) and what the hints call Y. The reports come
     * as they change, from the service's own pages only.
     */
    private fun watchChapters() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(view, "cb2Chapters", setOf(service.origin)) { _, message, _, isMainFrame, reply ->
            val state = message.data
            if (!isMainFrame || state == null) return@addWebMessageListener
            chapterPage = reply
            val labelChanges = (state == NO_CHAPTERS) != (chapterState == NO_CHAPTERS)
            chapterState = state
            if (labelChanges) hints?.setScreen(controllerScreen())
        }
    }

    /**
     * While a video with chapters is on screen, a controller's Y opens its chapters instead of
     * search, and so does holding OK (or A) in the player; true if the key was taken for that. OK is
     * held back there until it is let go or held long enough: a press then goes on to the page as
     * usual, just as it is let go.
     */
    private fun chapterKey(event: KeyEvent): Boolean {
        val key = event.keyCode
        if (key == swallowed) {
            if (event.action == KeyEvent.ACTION_UP) swallowed = null
            return true
        }
        when (key) {
            KeyEvent.KEYCODE_BUTTON_Y -> if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && chapterState != NO_CHAPTERS) {
                openChapters(key)
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                val held = heldSelect
                if (held == null || held.keyCode != key) {
                    if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0 || chapterState != IN_PLAYER) return false
                    heldSelect = event
                    return true
                }
                if (event.action == KeyEvent.ACTION_UP) {
                    heldSelect = null
                    super.dispatchKeyEvent(held)
                    super.dispatchKeyEvent(event)
                } else if (event.isLongPress || event.eventTime - held.downTime >= ViewConfiguration.getLongPressTimeout()) {
                    heldSelect = null
                    openChapters(key)
                }
                return true
            }
        }
        return false
    }

    /** Asks the page for the chapters (see youtube-tv-chapters.js); the rest of [key]'s press is dropped. */
    private fun openChapters(key: Int) {
        swallowed = key
        chapterPage?.postMessage(OPEN_CHAPTERS)
    }

    /**
     * A media key, always taken: Android hands one the screen leaves to the media session, which is
     * ours (see [NowPlaying]) and would hand it back here. The page gets it as pressed, through the
     * service's key map, and what it does with it is the service's own (see [MediaKeys]).
     */
    private fun mediaKey(event: KeyEvent): Boolean {
        val key = event.keyCode
        val sent = service.keyMap[key] ?: key
        mediaOfferedAt[sent] = SystemClock.uptimeMillis()
        // The page changes video: the session stays up meanwhile (see NowPlaying.nextAsked).
        if (key == KeyEvent.KEYCODE_MEDIA_NEXT && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
            nowPlaying?.latest?.next == true) nowPlaying?.nextAsked()
        if (sent == key) super.dispatchKeyEvent(event) else view.dispatchKeyEvent(withKeyCode(event, sent))
        return true
    }

    /** True if [keyCode] went to the page a moment ago (see [NowPlaying]: the session ignores what WebView hands back). */
    private fun mediaOffered(keyCode: Int) = SystemClock.uptimeMillis() - (mediaOfferedAt[keyCode] ?: Long.MIN_VALUE / 2) < MEDIA_OFFERED_MS

    /** Sends a key made from controller input through the usual handling, as the remote's. */
    private fun replay(event: KeyEvent) {
        replaying = true
        try {
            dispatchKeyEvent(event)
        } finally {
            replaying = false
        }
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (!::view.isInitialized) return super.dispatchGenericMotionEvent(event)
        if (hints?.onMotion(event) == true) return true
        return gamepad.onMotion(event) || super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // A phone's Back gesture or button (see PhoneScreen.back). Taken here, before the page or a
        // full-screen video's view: left to Android, Back closed the service even with pages to go
        // back to. On Android 16+ Back only comes as a key because the manifest turns predictive Back
        // off (enableOnBackInvokedCallback="false"), which would hide the Back key events TVs rely on.
        if (!tv && ::phone.isInitialized && event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) phone.back()
            return true
        }
        // Phones and tablets are touch only: other keys (a keyboard's) are left to Android and the page.
        if (!tv || !::view.isInitialized) return super.dispatchKeyEvent(event)
        // The controller guidance takes Select and held Start (its guide) and presses that close it.
        if (!replaying && hints?.onKey(event) == true) return true
        // The Settings screen: holding a remote's Menu key where it has one (a short Menu press still
        // goes to the page). On a controller it is the guide's "CB² settings" button (hold Start or
        // press Select for the guide); the left stick press doesn't open it, being pressed by accident.
        if (event.keyCode == KeyEvent.KEYCODE_MENU && menuKey(event)) return true
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_THUMBL) return true // does nothing (and nothing in the TV apps)
        // A controller's R3 (the right stick pressed): SponsorBlock's jump to the video's highlight.
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_THUMBR) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) modPage?.postMessage(HIGHLIGHT)
            return true
        }
        // Before the controller's buttons are translated (Y would become search), and again for the
        // keys they are translated to (A becomes OK).
        if (service.chapters && mods.on(TV_CHAPTERS) && chapterKey(event)) return true
        // A game controller's buttons act as the remote's keys, then go through the same handling.
        // Always consumed: if the page ignored the key, Android would otherwise send the button's
        // fallback key (Start falls back to select, for instance).
        gamepad.translate(event)?.let {
            replay(it)
            return true
        }
        if (MediaKeys.isMediaKey(event.keyCode)) return mediaKey(event)
        service.keyMap[event.keyCode]?.let {
            view.dispatchKeyEvent(withKeyCode(event, it))
            return true
        }
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        // Long-press Back closes the service and returns to the picker: not every TV app has an
        // exit of its own (Tubi's Back only goes between its menu and its rows).
        if (event.action == KeyEvent.ACTION_DOWN && event.isLongPress) {
            leave()
            return true
        }
        if (event.repeatCount == 0) {
            view.dispatchKeyEvent(KeyEvent(event.action, service.backKey))
        }
        return true
    }

    /**
     * Shows the picker. The service's screen stays as it is behind it, as after Home: its video
     * stops as the screen goes out of sight (onStop), and opening the service again shows it where
     * it was. Up to 0.9.2 the screen closed here, so the service started over on its next opening
     * (Pluto TV, whose address never changes, at its live guide).
     */
    private fun leave() {
        if (!tv) return finish() // phones have no picker
        startActivity(Intent(this, PickerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun withKeyCode(event: KeyEvent, keyCode: Int) = KeyEvent(
        event.downTime, event.eventTime, event.action, keyCode, event.repeatCount, event.metaState,
        event.deviceId, event.scanCode, event.flags, event.source,
    )

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus && ::gamepad.isInitialized) gamepad.release()
        // A press cut short (the rest of it won't come): forget it.
        if (!hasFocus) {
            heldSelect = null
            heldMenu = null
            swallowed = null
        }
    }

    override fun onPause() {
        super.onPause()
        // Sign-ins must survive the app being stopped; WebView only writes cookies out now and then.
        // The WebView itself isn't paused (WebView.onPause, pauseTimers): Home leaves the service
        // running, and background play (see BackgroundPlay) needs the page going.
        CookieManager.getInstance().flush()
        // Into picture-in-picture the video is still seen and plays on (see ServicePip): nothing
        // changes. The WebView is never paused there either (no WebView.onPause or pauseTimers), so
        // the page, its sound and its audio focus go on.
        if (inPip || enteringPip || isInPictureInPictureMode) return
        if (::view.isInitialized && tv) leftWhy = leaveReason()
        // Maybe on the way out of sight: what plays is held as paused until the screen is back, or
        // gone (onStop), which ends the session (see NowPlaying).
        nowPlaying?.screenLeft()
    }

    override fun onStart() {
        super.onStart()
        // Back in sight in the small window (the screen turned on again): the session counts again.
        if (inPip) nowPlaying?.screenSmall()
    }

    /**
     * Out of sight altogether: Home or another app without picture-in-picture (the setting off, or
     * nothing playing), the small window closed (its ✕, swiped away, or closed by Android), the screen
     * off. The page's video stops and its media session ends, so the launcher's Now playing card goes
     * (a CB² video's session is only there while it can be seen). The page itself stays as it is:
     * opening the service again shows it where it was.
     */
    override fun onStop() {
        super.onStop()
        if (!::view.isInitialized || !tv) return
        enteringPip = false
        val screenOff = getSystemService(PowerManager::class.java)?.isInteractive == false
        val why = when {
            screenOff -> "the screen went off"
            inPip -> "its small window closed"
            isFinishing -> "closing"
            else -> "left without picture-in-picture"
        }
        if (!leaveLogged && !inPip && !isFinishing) {
            leaveLogged = true
            Cb2Log.i(TAG, "${service.id}: left without picture-in-picture (" +
                (if (screenOff) "the screen went off" else leftWhy ?: leaveReason()) + ")")
        }
        nowPlaying?.screenGone(why)
        handler.removeCallbacks(nothingPlays)
        nothingPlaysPending = false
    }

    /**
     * The service opened again while it is in the small window (its tile, or the launcher's Now
     * playing card, whose session activity is this screen): Android brings a picture-in-picture
     * screen opened again back full screen; should it not, the screen's own task is brought to the
     * front, which does.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (inPip || isInPictureInPictureMode) backToFullScreen()
        if (tv && ::view.isInitialized && ::service.isInitialized) openTitle(intent)
    }

    private fun backToFullScreen() {
        runCatching {
            val tasks = getSystemService(ActivityManager::class.java).appTasks
            @Suppress("DEPRECATION") // RecentTaskInfo.id: taskId is API 29
            val task = tasks.firstOrNull { val info = it.taskInfo ?: return@firstOrNull false; (if (Build.VERSION.SDK_INT >= 29) info.taskId else info.id) == taskId }
            if (task != null) {
                Cb2Log.i(TAG, "${service.id}: back to full screen from the small window")
                task.moveToFront()
            }
        }.onFailure { Cb2Log.w(TAG, "${service.id}: can't bring the small window back to full screen: $it") }
    }

    // ---- Picture-in-picture (see ServicePip) ----

    /**
     * Keeps up with picture-only.js (the service's own page, main frame): it says it is there, which
     * gives the channel to tell it when the window is small.
     */
    private fun watchPip() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(view, PIP_CHANNEL, setOf(service.origin)) { _, message, _, isMainFrame, reply ->
            if (!isMainFrame || message.data?.contains("\"ready\"") != true) return@addWebMessageListener
            pipPage = reply
            // A page loaded while the window is small shows the video alone too.
            if (inPip) pictureOnly(true)
        }
    }

    /** Tells the page to show the video alone ([on]) or to be itself again. */
    private fun pictureOnly(on: Boolean) {
        runCatching { pipPage?.postMessage(JSONObject().put("pip", on).toString()) }
            .onFailure { Cb2Log.w(TAG, "picture only: page gone: $it") }
    }

    /** True while the app's own player has this service's title: its own window is the one. */
    private fun playerHasIt(): Boolean {
        val handover = NativePlayer.current ?: return false
        return handover.open && !handover.released && handover.source.service == service.id
    }

    /** Whether leaving now would take the screen into picture-in-picture (see [ServicePip.shouldEnter]). */
    private fun pipWanted() = pipWhyNot() == null

    /** Why leaving now would not take the screen into picture-in-picture, or null (see [ServicePip.whyNot]). */
    private fun pipWhyNot() = ServicePip.whyNot(
        tv, pipSupported, mods.on(ServicePip.MOD), nowPlaying?.latest, playerHasIt(), isFinishing,
    )

    /**
     * Why the screen is going out of sight without picture-in-picture, as it pauses: the rules'
     * reason, else the app's own screen, else Android not taking it in though it was wanted (Android
     * 12+ was told to; older ones only on onUserLeaveHint, which a start with
     * FLAG_ACTIVITY_NO_USER_ACTION skips).
     */
    private fun leaveReason(): String = pipWhyNot() ?: when {
        ownScreenOpening -> "one of the app's own screens opened"
        Build.VERSION.SDK_INT >= 31 && pipParamsSet?.first == true -> "Android didn't take it in, though told to: the start skipped user leaving (FLAG_ACTIVITY_NO_USER_ACTION), or the TV was asleep"
        Build.VERSION.SDK_INT >= 31 -> "Android wasn't told yet (no report from the page since it came to the front)"
        else -> "Android gave no user-leaving hint (the start skipped it)"
    }

    private fun pipParams(auto: Boolean): PictureInPictureParams {
        val report = nowPlaying?.latest
        val (width, height) = ServicePip.ratio(report?.width ?: 0, report?.height ?: 0)
        val builder = PictureInPictureParams.Builder().setAspectRatio(Rational(width, height))
        if (Build.VERSION.SDK_INT >= 31) {
            // Android 12 and later take the screen in by themselves as the user leaves, while it plays.
            builder.setAutoEnterEnabled(auto).setSeamlessResizeEnabled(false)
        }
        return builder.build()
    }

    /**
     * After each report from the page (and as the screen comes back): Android 12 and later are told
     * whether leaving should take the screen into picture-in-picture by itself, and the small window
     * gets the video's shape. With nothing playing in the small window for a while, it closes.
     */
    private fun pipFollow() {
        if (!pipSupported || !tv || isDestroyed) return
        val report = nowPlaying?.latest
        val (width, height) = ServicePip.ratio(report?.width ?: 0, report?.height ?: 0)
        val auto = !inPip && pipWanted()
        val wanted = Triple(auto, width, height)
        if ((Build.VERSION.SDK_INT >= 31 || inPip) && wanted != pipParamsSet) {
            runCatching { setPictureInPictureParams(pipParams(auto)) }
                .onSuccess { pipParamsSet = wanted }
                .onFailure { Cb2Log.w(TAG, "picture-in-picture parameters refused: $it") }
        }
        if (inPip) {
            if (report?.active == true) {
                handler.removeCallbacks(nothingPlays)
                nothingPlaysPending = false
            } else if (!nothingPlaysPending) {
                nothingPlaysPending = true
                handler.postDelayed(nothingPlays, ServicePip.NOTHING_PLAYS_MS)
            }
        }
    }

    /**
     * Home or another app opened over the service (not the app's own screens, see
     * [startActivityForResult]): a playing video goes into the small window, where supported and
     * wanted. Android 12 and later have usually done so already ([pipFollow]); asking again then
     * does nothing.
     */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!::view.isInitialized || !tv || inPip || isInPictureInPictureMode) return
        val why = pipWhyNot()
        if (why != null) {
            leaveLogged = true
            Cb2Log.i(TAG, "${service.id}: left without picture-in-picture ($why)")
            return
        }
        // Before the window shrinks: the page lays the video out alone once, at full size.
        pictureOnly(true)
        val entered = runCatching { enterPictureInPictureMode(pipParams(auto = true)) }
            .onFailure { Cb2Log.w(TAG, "${service.id}: picture-in-picture refused: $it") }.getOrDefault(false)
        leaveLogged = true
        if (entered) {
            enteringPip = true
            Cb2Log.i(TAG, "${service.id}: into picture-in-picture (asked as the user left)")
            handler.postDelayed(pipCheck, PIP_CHECK_MS)
        } else if (!isInPictureInPictureMode) {
            Cb2Log.i(TAG, "${service.id}: left without picture-in-picture (Android refused it)")
            pictureOnly(false)
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipModeChanged(isInPictureInPictureMode)
    }

    /** The screen went into the small window or out of it (from Android's callback, or [pipCheck]). */
    private fun pipModeChanged(isInPictureInPictureMode: Boolean) {
        if (!::view.isInitialized) return
        handler.removeCallbacks(pipCheck)
        if (isInPictureInPictureMode && inPip) return // the late callback after pipCheck
        inPip = isInPictureInPictureMode
        enteringPip = false
        val state = nowPlaying?.latest?.state ?: "nothing reported"
        if (inPip) {
            // Not asked for in onUserLeaveHint: Android 12+ took it in by itself (auto-enter).
            Cb2Log.i(TAG, "${service.id} in picture-in-picture, $state" + if (leaveLogged) "" else " (Android took it in as the user left)")
            leaveLogged = true
            ServicePip.opened(service.id, closeSmall)
            hints?.visibility = View.GONE
            pictureOnly(true)
            nowPlaying?.screenSmall()
        } else {
            Cb2Log.i(TAG, "${service.id} out of picture-in-picture, $state")
            ServicePip.closed(closeSmall)
            handler.removeCallbacks(nothingPlays)
            nothingPlaysPending = false
            hints?.visibility = View.VISIBLE
            pictureOnly(false)
            nowPlaying?.screenNotSmall()
        }
        pipParamsSet = null
        pipFollow()
    }

    /**
     * The small window closes for another CB² video (another service's screen or page, the app's
     * player; see [ServicePip.meeting]), after nothing has played in it for a while, or for the
     * session's Stop (the launcher's Close): its video stops, its session ends, and the screen
     * closes, as the app's player's small window does and as the TV's own Close leaves it. Nothing
     * is opened.
     */
    private fun closeSmallWindow(why: String = "its small window closed for another video") {
        if (!inPip || isFinishing || isDestroyed) return
        ServicePip.closed(closeSmall)
        nowPlaying?.screenGone(why)
        finish()
    }

    /**
     * The app's own screens (Settings, Controller settings, a report, the player, the picker, the
     * update screen) and the sleep timer's Home are the app's doing, not the user leaving: on a TV
     * they never take the service into picture-in-picture. Android then skips onUserLeaveHint
     * (FLAG_ACTIVITY_NO_USER_ACTION), and Android 12 and later's own entry is turned off first.
     */
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        if (tv && ::view.isInitialized) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            ownScreenOpening = true
            if (Build.VERSION.SDK_INT >= 31 && pipParamsSet?.first == true) {
                runCatching { setPictureInPictureParams(pipParams(auto = false)) }
                pipParamsSet = pipParamsSet?.copy(first = false)
            }
        }
        super.startActivityForResult(intent, requestCode, options)
    }

    private val handler = Handler(Looper.getMainLooper())
    /** When the sleep timer this service waits for goes off (see [watchSleepTimer]). */
    private var sleepAt = 0L
    private val sleep = Runnable { sleepNow() }
    // Kept in a field: SharedPreferences holds its listeners weakly.
    private val sleepTimerChanged = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> watchSleepTimer() }

    /**
     * A config taken while the service is open may turn settings on or off (Paramount+'s players wait
     * for its keys): the page gets them at once, as after a change in Settings (see [RemoteConfig.taken]).
     */
    private val configTaken: () -> Unit = {
        runOnUiThread { if (::view.isInitialized && !isDestroyed) applyMods() }
    }

    /**
     * Waits for the sleep timer (see [SleepTimer]), however it was started: from this service's Mods
     * screen, or another's while this one plays in the background.
     */
    private fun watchSleepTimer() {
        handler.removeCallbacks(sleep)
        val end = SleepTimer.endAt(this) ?: return
        sleepAt = end
        handler.postDelayed(sleep, end - System.currentTimeMillis())
    }

    /** The sleep timer went off: pause what plays, or close the service (TVs then show the home screen). */
    private fun sleepNow() {
        val end = sleepAt
        // Cancelled or restarted meanwhile (another open service may have marked it as gone off).
        if (SleepTimer.storedEnd(this) != end && SleepTimer.firedAt(this) != end) return
        SleepTimer.fired(this, end)
        val mod = Mods.byId(SleepTimer.ID) ?: return
        val action = Mods.choice(this, service.id, mod, mod.choices.first { it.key == SleepTimer.ACTION })
        Cb2Log.i(TAG, "sleep timer: $action")
        if (action == SleepTimer.CLOSE) {
            if (tv) startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        } else {
            // Phones with background play: as its notification's pause, through the page's Media
            // Session (which also stops a queue moving on) and the media it tracks, also an Audio()
            // kept out of the document (SoundCloud's), which the document's own list doesn't have.
            if (backgroundPlay?.sleep() != true) {
                view.evaluateJavascript("document.querySelectorAll('video, audio').forEach((media) => media.pause())", null)
            }
            Toast.makeText(this, "Sleep timer: paused", Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(sleep)
        handler.removeCallbacks(pipCheck)
        RemoteConfig.taken.remove(configTaken)
        if (::view.isInitialized) SleepTimer.prefs(this).unregisterOnSharedPreferenceChangeListener(sleepTimerChanged)
        backgroundPlay?.close()
        ServicePip.closed(closeSmall)
        nowPlaying?.release()
        phoneRequests?.let { Requests.forget(it) }
        if (!tv && ::phone.isInitialized) phone.closeWindow()
        if (::view.isInitialized) view.destroy() // not when onCreate found no service
        super.onDestroy()
    }

    private companion object {
        const val TAG = "CB2"
        const val CONSOLE_TAG = "CB2Console"
        /** How long after Android said yes to picture-in-picture [pipCheck] looks. */
        const val PIP_CHECK_MS = 1000L
        // playback.js's messages.
        const val PLAY = "play"
        const val PLAYING = "playing"
        const val PAUSED = "paused"
        const val LIVE = "live"
        const val BROWSE = "browse"
        // youtube-tv-chapters.js's messages.
        const val NO_CHAPTERS = "none"
        const val IN_PLAYER = "player"
        const val OPEN_CHAPTERS = "open"
        // cb2Mod: jump to the video's highlight (youtube.js).
        const val HIGHLIGHT = "highlight"
        const val PAGE = "page"
        /** picture-only.js, added to every TV service's pages, and its message channel. */
        const val PICTURE_ONLY = "picture-only.js"
        const val PIP_CHANNEL = "cb2Pip"
        /** Saved over a rebuild for a mod: the rebuilt screen says "Settings applied". */
        const val APPLIED = "settings-applied"
        // Mods the app itself carries out here (see Mods).
        const val BACKGROUND_PLAY = "phone.backgroundPlay"
        const val TV_CHAPTERS = "youtube.tvChapters"
        /** How long after a media key went to the page the session still takes its return from WebView for it. */
        const val MEDIA_OFFERED_MS = 1_000L
    }
}
