package com.commercialbreakbreak.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * The Commercial Break² icon on a phone or tablet: a hub for what the service icons' long-press menus
 * offer, for launchers (like Nova) whose home-screen shortcuts have no such menu. It lists the services
 * chosen (their icons shown, see [ServiceChoice.phoneShown]): a tap opens one, its **Settings** button
 * its Settings ([ModsActivity]). Below: **Choose services** ([PhoneSetupActivity]), **Add icons to
 * home screen** (a shortcut per chosen service not on it yet, see [PinQueue]) and **Check for updates**
 * ([UpdateActivity]), with the "Update available" bar on top when there is one, and the version and
 * a link to the guide at the foot (opened in the browser: the one link out of the app).
 *
 * A fresh install opened here first asks "Which services do you use?". TVs have no such icon (their
 * one tile opens the picker); opened on one anyway, it goes to the picker.
 */
class PhoneHomeActivity : Activity() {

    private lateinit var services: LinearLayout
    private lateinit var updateSlot: LinearLayout
    /** "Allow notifications", while the app may not show them (see [fillNotifications]). */
    private lateinit var notifySlot: LinearLayout
    private lateinit var pins: PinQueue

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Device.isTv(this)) {
            Device.hidePhoneIcons(this)
            startActivity(Intent(this, PickerActivity::class.java))
            finish()
            return
        }
        pins = PinQueue(this) {}
        window.setBackgroundDrawable(ColorDrawable(Look.BACKGROUND))
        setContentView(layout())
        Look.lightBarIcons(window)
        // A fresh install asks which services to show first; the hub shows when that is answered.
        // Debug builds: `--ez first_run true` asks anyway, to check it on a set-up phone.
        val askFirst = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 && intent.getBooleanExtra("first_run", false)
        if (savedInstanceState == null && (askFirst || ServiceChoice.askOnPhone(this))) {
            startActivity(PhoneSetupActivity.fromHub(this))
        }
    }

    override fun onResume() {
        super.onResume()
        if (!::pins.isInitialized) return
        // The choice may have changed meanwhile (Choose services, or a service icon's menu).
        fillServices()
        fillNotifications()
        pins.onResume()
        // As the TV picker: the "Update available" bar above the list (once; Updates.prompt skips a second).
        Updates.onOpen(this) { bar -> updateSlot.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48))) }
        ReportActivity.askAfterCrash(this)
    }

    override fun onPause() {
        super.onPause()
        if (::pins.isInitialized) pins.onPause()
    }

    override fun onDestroy() {
        if (::pins.isInitialized) pins.release()
        super.onDestroy()
    }

    private fun dp(value: Int) = Look.dp(this, value)

    private fun layout(): View {
        updateSlot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        notifySlot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        services = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(24))
            addView(Look.brand(context))
            addView(updateSlot, params(top = 16))
            addView(Look.text(context, "Your services", 24f, bold = true), params(top = 18))
            addView(Look.text(context, "Tap one to open it. Settings changes what Commercial Break² does in it.", 14f, Look.DIM), params(top = 4))
            addView(services, params(top = 12))
            addView(notifySlot, params(top = 0))
            addView(action("Choose services", "Which services you use, and their icons") { startActivity(PhoneSetupActivity.choose(this@PhoneHomeActivity)) }, params(top = 16))
            addView(action("Add icons to home screen", "A home-screen icon for each service that has none") { addIcons() }, params(top = 8))
            addView(action("Check for updates", null) { Updates.checkNow(this@PhoneHomeActivity) }, params(top = 8))
            addView(action("Report a problem", "Tell the developer what went wrong; you see what is sent first") { ReportActivity.open(this@PhoneHomeActivity) }, params(top = 8))
            addView(Look.text(context, "Version ${Updates.installed(context)}", 13f, Look.DIM), params(top = 28))
            addView(Look.text(context, "How to use Commercial Break² (the guide)", 14f, LINK).apply {
                paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
                setPadding(0, dp(8), 0, dp(8))
                setOnClickListener { openGuide() }
            }, params(top = 2))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Look.BACKGROUND)
            addView(column)
        }
        // Edge to edge (Android 15 and later draw under the system bars): keep between them.
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        }
        return scroll
    }

    private fun params(top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        .apply { topMargin = dp(top) }

    /** A card's background, lit as it is touched. */
    private fun pressable(color: Int, radius: Float): Drawable =
        RippleDrawable(ColorStateList.valueOf(Color.argb(0x40, 0xFF, 0xFF, 0xFF)), Look.rounded(color, radius), Look.rounded(Color.WHITE, radius))

    private fun fillServices() {
        services.removeAllViews()
        val shown = ServiceChoice.phoneShown(this)
        val chosen = ServiceChoice.phone.filter { it.id in shown }
        if (chosen.isEmpty()) {
            services.addView(Look.text(this, "No services chosen yet. Tap Choose services below.", 15f, Look.DIM))
            return
        }
        for (s in chosen) {
            services.addView(row(s), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) })
        }
    }

    /** A service's row: its picture and name (a tap opens it), and its Settings button. */
    private fun row(s: ServiceChoice.PhoneService) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(64)
        setPadding(dp(12), dp(8), dp(8), dp(8))
        background = pressable(Look.CARD, Look.dpf(context, 12f))
        isClickable = true
        contentDescription = "Open ${s.name}"
        setOnClickListener { open(s) }
        // As in "Which services do you use?": its TV tile, or its phone icon's picture.
        val picture = ImageView(context).apply {
            if (s.tile != null) {
                setImageResource(s.tile)
                scaleType = ImageView.ScaleType.FIT_XY
            } else {
                setBackgroundColor(context.getColor(s.iconColor))
                setImageResource(s.iconForeground)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            Look.roundCorners(this, Look.dpf(context, 6f))
        }
        addView(picture, LinearLayout.LayoutParams(dp(80), dp(45)))
        addView(Look.text(context, s.name, 17f, bold = true).apply {
            maxLines = 2
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12); marginEnd = dp(8) })
        val settings = TextView(context).apply {
            text = "Settings"
            setTextColor(Look.TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setPadding(dp(16), 0, dp(16), 0)
            background = pressable(Look.SECONDARY, Look.dpf(context, 20f))
            isClickable = true
            contentDescription = "${s.name} settings"
            setOnClickListener { startActivity(ModsActivity.intent(this@PhoneHomeActivity, s.id)) }
        }
        addView(settings, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)))
    }

    /** One of the actions below the services: a full-width card with a title and a line under it. */
    private fun action(title: String, line: String?, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(56)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        background = pressable(Look.SECONDARY, Look.dpf(context, 12f))
        isClickable = true
        setOnClickListener { onClick() }
        addView(Look.text(context, title, 16f, bold = true))
        if (line != null) addView(Look.text(context, line, 13f, Look.DIM))
    }

    /**
     * Background play's controls are a notification (the websites' and the app's own player's):
     * while the app may not show notifications (refused when Android asked, or turned off since),
     * a card here opens the app's notification settings. Gone once they are allowed.
     */
    private fun fillNotifications() {
        notifySlot.removeAllViews()
        if (BackgroundPlay.notificationsAllowed(this)) return
        notifySlot.addView(action("Allow notifications",
            "Background play's controls (play, pause, the title) show as a notification. Notifications are off for the app.") {
            val settings = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
            try {
                startActivity(settings)
            } catch (_: ActivityNotFoundException) {
                startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
        }, params(top = 16))
    }

    private fun open(s: ServiceChoice.PhoneService) {
        // Its activity (each service has its own task, see the manifest), as its icon opens it.
        startActivity(Intent(this, s.activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Asks the launcher for a shortcut to each chosen service that has none on the home screen. */
    private fun addIcons() {
        if (pins.busy) return
        if (!ServiceChoice.pinSupported(this)) {
            Toast.makeText(this, "This home screen doesn't take icons from apps. Your services are in the app list.", Toast.LENGTH_LONG).show()
            return
        }
        val shown = ServiceChoice.phoneShown(this)
        val pinned = ServiceChoice.pinned(this)
        val missing = ServiceChoice.phone.filter { it.id in shown && it.id !in pinned }
        if (missing.isEmpty()) {
            Toast.makeText(this, "Your services are all on the home screen already.", Toast.LENGTH_LONG).show()
            return
        }
        pins.start(missing)
    }

    /**
     * Opens the guide in the default browser: an app that takes github.com links (GitHub's own) would
     * otherwise open it, asking to sign in first. With no default browser set, Android asks which.
     */
    private fun openGuide() {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse(GUIDE)).addCategory(Intent.CATEGORY_BROWSABLE)
        // The default browser is whatever opens a web address of no particular site.
        val browser = packageManager.resolveActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://")).addCategory(Intent.CATEGORY_BROWSABLE),
            PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        if (browser != null && browser != "android") view.setPackage(browser)
        try {
            startActivity(view)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No browser to open the guide: $GUIDE", Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        const val GUIDE = "https://github.com/sirkuttin/commercial-break-break/blob/main/docs/guide.md"
        val LINK = Color.rgb(0x9F, 0xB4, 0xFF)
    }
}
