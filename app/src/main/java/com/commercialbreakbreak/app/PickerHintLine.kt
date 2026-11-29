package com.commercialbreakbreak.app

import android.content.Context
import android.widget.TextView

/**
 * The line under the picker's tiles that says how to use them with the remote: "[OK] open   Hold
 * [OK] for Settings and home-screen tile" ([ButtonHints.PICKER_REMOTE], its keys drawn by
 * [ButtonHints.keys]). While a controller is in use, [ButtonHints.pickerLine] shows the controller's
 * version ([ButtonHints.PICKER_LINE]) in its place.
 */
class PickerHintLine(context: Context) : TextView(context) {

    init {
        setTextColor(Look.DIM)
        textSize = 18f
        text = ButtonHints.keys(context, ButtonHints.PICKER_REMOTE, controller = false, sp = 18f)
    }
}
