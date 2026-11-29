package com.commercialbreakbreak.app

import android.app.UiModeManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration

/**
 * The app runs on TVs and on phones and tablets from the same APK. TVs get each service's TV web
 * app, driven by the remote; phones and tablets get its normal mobile website, driven by touch.
 */
object Device {

    /** A TV (Android TV / Google TV): the system says so, or it has the TV (leanback) interface. */
    fun isTv(context: Context): Boolean =
        context.getSystemService(UiModeManager::class.java)?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    /**
     * Hides the phone launcher icons (the per-service activity-aliases in the manifest, and the
     * Commercial Break² hub's) on a TV. They
     * are on by default so a phone shows them straight after installing; a TV launcher that also lists
     * phone apps (Projectivy can) would otherwise show them next to the app's one TV tile.
     */
    fun hidePhoneIcons(context: Context) {
        val packages = context.packageManager
        for (alias in PHONE_ICONS) {
            val component = ComponentName(context, "${context.packageName}.$alias")
            if (packages.getComponentEnabledSetting(component) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                packages.setComponentEnabledSetting(component, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            }
        }
    }

    private val PHONE_ICONS = listOf(
        "HubPhone", "TubiPhone", "YouTubePhone", "PlutoPhone", "ParamountPhone", "XPhone", "BlueskyPhone",
        "SoundCloudPhone", "SpotifyPhone", "YouTubeMusicPhone",
    )
}
