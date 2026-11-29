package com.commercialbreakbreak.app

import android.content.Context
import android.content.Intent

/**
 * The TV's Controller settings screen: app-wide mods (see [Mods]) under the screen id [SCREEN],
 * shown by [ModsActivity] like a service's Settings screen, and read here for the controller
 * guidance ([ButtonHints]) and the glyphs ([Controllers]).
 * - [HINTS]: the corner prompt, on or off (on by default);
 * - [CARD]: not a switch but a row that shows the one-time controller card again;
 * - [STYLE]: how buttons are drawn, "auto" (as the controller in use) or a family for a
 *   controller that is misdetected.
 * The guide (hold Start or press Select) always works and is not a setting.
 */
object ControllerSettings {
    /** The Settings screen's id, in place of a service's (cb2://settings/controller). */
    const val SCREEN = "controller"

    const val HINTS = "app.controllerHints"
    const val CARD = "app.controllerCard"
    const val STYLE = "app.buttonStyle"
    const val STYLE_CHOICE = "style"

    const val AUTO = "auto"
    const val STANDARD = "standard"
    const val PLAYSTATION = "playstation"
    const val NINTENDO = "nintendo"

    /** The button styles, as (stored value, label), Automatic first (the default). */
    val STYLES = listOf(AUTO to "Automatic", STANDARD to "Xbox / Shield", PLAYSTATION to "PlayStation", NINTENDO to "Nintendo")

    fun intent(context: Context): Intent = ModsActivity.intent(context, SCREEN)

    /** True unless the user turned the corner prompt off. */
    fun hintsOn(context: Context): Boolean =
        Mods.byId(HINTS)?.let { Mods.isOn(context, SCREEN, true, it) } ?: true

    /** The chosen button style (one of [STYLES]' values). */
    fun style(context: Context): String {
        val mod = Mods.byId(STYLE) ?: return AUTO
        return Mods.choice(context, SCREEN, mod, mod.choices.first { it.key == STYLE_CHOICE })
    }

    /**
     * The family to draw for a controller detected as [detected], with [style] chosen. A chosen
     * style keeps the detected family where it is one of its kind (an Xbox pad's LB and RB, a
     * DualShock's Share).
     */
    fun family(style: String, detected: PadFamily): PadFamily = when (style) {
        STANDARD -> if (detected == PadFamily.XBOX) detected else PadFamily.STANDARD
        PLAYSTATION -> if (detected.playStation) detected else PadFamily.DUALSENSE
        NINTENDO -> PadFamily.NINTENDO
        else -> detected
    }

    /** True while the one-time card is due: it shows on the next controller use where it can. */
    fun cardDue(context: Context): Boolean =
        !context.getSharedPreferences(ButtonHints.PREFS, Context.MODE_PRIVATE).getBoolean(ButtonHints.INTRO_SHOWN, false)

    /** "Show the controller basics card again": it shows on the next controller use in the picker or while browsing. */
    fun showCardAgain(context: Context) {
        context.getSharedPreferences(ButtonHints.PREFS, Context.MODE_PRIVATE).edit().remove(ButtonHints.INTRO_SHOWN).apply()
    }
}
