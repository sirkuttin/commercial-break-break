package com.commercialbreakbreak.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.TypedValue
import android.view.InputDevice
import android.view.InputEvent
import android.view.View
import kotlin.math.max

/**
 * A controller button as the app knows it: Android's key codes, which name the face buttons by
 * position as on an Xbox pad (A bottom, B right, X left, Y top) whatever is printed on them.
 * [MOVE] is the D-pad or left stick.
 */
enum class PadKey { A, B, X, Y, L1, R1, START, SELECT, MOVE, L3, R3 }

/**
 * Which controller the user holds, for drawing its buttons as they are printed. Start and Select
 * (and the shoulders) are named as on the controller.
 */
enum class PadFamily(val start: String, val select: String, val l1: String, val r1: String) {
    /** Microsoft's controllers. */
    XBOX("Menu", "View", "LB", "RB"),
    /** The Shield controller and anything unknown: Xbox-style coloured letters. */
    STANDARD("Start", "Select", "L1", "R1"),
    /** PlayStation 5 (DualSense): shapes, not letters. */
    DUALSENSE("Options", "Create", "L1", "R1"),
    /** PlayStation 4 (DualShock 4), whose Select is called Share. */
    DUALSHOCK("Options", "Share", "L1", "R1"),
    /** Nintendo Switch pads (and Switch-style ones): A and B, X and Y swapped (see [label]). */
    NINTENDO("+", "−", "L", "R");

    val playStation get() = this == DUALSENSE || this == DUALSHOCK

    /**
     * The letter printed on the face button Android reports as [key], for the letter families.
     * Android names face buttons by position (Xbox layout); a Nintendo pad prints the same letters
     * at mirrored places: AOSP's key layout for the Switch Pro controller
     * (frameworks/base/data/keyboards/Vendor_057e_Product_2009.kl) sends BUTTON_A for the button
     * labelled "B" (bottom), BUTTON_B for "A" (right), BUTTON_X for "Y" (left) and BUTTON_Y for "X"
     * (top). So the glyph shows what the user must press, not Android's name for it.
     */
    fun label(key: PadKey): String = when (key) {
        PadKey.A -> if (this == NINTENDO) "B" else "A"
        PadKey.B -> if (this == NINTENDO) "A" else "B"
        PadKey.X -> if (this == NINTENDO) "Y" else "X"
        PadKey.Y -> if (this == NINTENDO) "X" else "Y"
        PadKey.L1 -> l1
        PadKey.R1 -> r1
        PadKey.START -> start
        PadKey.SELECT -> select
        PadKey.MOVE -> "+"
        // The sticks pressed: Xbox and Nintendo print no name; LS and RS are what Xbox calls them.
        PadKey.L3 -> if (this == XBOX || this == NINTENDO) "LS" else "L3"
        PadKey.R3 -> if (this == XBOX || this == NINTENDO) "RS" else "R3"
    }

    /** The button's name in running text: PlayStation's face buttons are shapes, not letters. */
    fun name(key: PadKey): String = if (playStation) {
        when (key) {
            PadKey.A -> "✕"
            PadKey.B -> "○"
            PadKey.X -> "□"
            PadKey.Y -> "△"
            else -> label(key)
        }
    } else {
        label(key)
    }

    companion object {
        private const val MICROSOFT = 0x045E
        private const val SONY = 0x054C
        private const val NINTENDO_VENDOR = 0x057E
        /** DualShock 4 (two models) and its USB wireless adapter; Sony's other pads say Create. */
        private val DUALSHOCK_4 = setOf(0x05C4, 0x09CC, 0x0BA0)

        /**
         * The family of a controller from its USB/Bluetooth vendor and product ids, or its name when
         * the ids say nothing (Switch-style pads from other makers name themselves after it). The
         * Shield controller (NVIDIA, 0x0955) and anything unknown get the Xbox-style letters.
         */
        fun of(vendor: Int, product: Int, name: String): PadFamily {
            val n = name.lowercase()
            return when {
                vendor == MICROSOFT || "xbox" in n -> XBOX
                vendor == SONY -> if (product in DUALSHOCK_4) DUALSHOCK else DUALSENSE
                "dualshock" in n -> DUALSHOCK
                "dualsense" in n -> DUALSENSE
                vendor == NINTENDO_VENDOR || "nintendo" in n || "joy-con" in n || "switch" in n || "pro controller" in n -> NINTENDO
                else -> STANDARD
            }
        }
    }
}

/**
 * What the last input was, shared by the picker and the services (the user carries the controller
 * from one to the other): whether it came from a game controller, and which kind.
 */
object Controllers {
    var lastWasController = false
        private set
    var family = PadFamily.STANDARD
        private set
    private val families = mutableMapOf<Int, PadFamily>() // by input device id
    private val listeners = mutableSetOf<() -> Unit>()

    /** Notes an input event from a device; true if it came from a game controller. */
    fun onInput(context: Context, event: InputEvent): Boolean {
        restore(context)
        val controller = isController(event)
        val newFamily = if (controller) familyOf(context, event.deviceId) else family
        if (controller != lastWasController) {
            context.getSharedPreferences(ButtonHints.PREFS, Context.MODE_PRIVATE).edit().putBoolean(LAST_WAS_CONTROLLER, controller).apply()
        }
        if (controller != lastWasController || newFamily != family) {
            lastWasController = controller
            family = newFamily
            listeners.toList().forEach { it() }
        }
        return controller
    }

    private var restored = false

    /**
     * A new process (the app was closed, or killed in the background) starts out knowing nothing,
     * and a controller's presses in the launcher never reach the app: a service opened from the
     * launcher with the controller showed no prompt on entering. So the last input's kind is kept,
     * and taken back as the app starts, while a controller is still connected (one put away, or
     * asleep, doesn't count). Once a process.
     */
    fun restore(context: Context) {
        if (restored) return
        restored = true
        if (!context.getSharedPreferences(ButtonHints.PREFS, Context.MODE_PRIVATE).getBoolean(LAST_WAS_CONTROLLER, false)) return
        val pad = connectedController() ?: return
        lastWasController = true
        family = familyOf(context, pad)
        listeners.toList().forEach { it() }
    }

    /** A game controller connected now (its input device id), or null. */
    private fun connectedController(): Int? = InputDevice.getDeviceIds().firstOrNull { id ->
        val device = InputDevice.getDevice(id) ?: return@firstOrNull false
        !device.isVirtual && (device.supportsSource(InputDevice.SOURCE_GAMEPAD) || device.supportsSource(InputDevice.SOURCE_JOYSTICK))
    }

    private const val LAST_WAS_CONTROLLER = "last_was_controller"

    fun isController(event: InputEvent) =
        event.isFromSource(InputDevice.SOURCE_GAMEPAD) || event.isFromSource(InputDevice.SOURCE_JOYSTICK)

    /** Called on a change of [lastWasController] or [family]. */
    fun listen(listener: () -> Unit) = listeners.add(listener)
    fun forget(listener: () -> Unit) = listeners.remove(listener)

    private fun familyOf(context: Context, deviceId: Int): PadFamily {
        // Debug builds: "debug_family" in the "controller" preferences (set over run-as) stands in
        // for a PlayStation or Nintendo pad, which can't be simulated over adb.
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            val forced = context.getSharedPreferences(ButtonHints.PREFS, Context.MODE_PRIVATE).getString("debug_family", null)
            PadFamily.entries.firstOrNull { it.name == forced }?.let { return it }
        }
        val detected = families.getOrPut(deviceId) {
            val device = InputDevice.getDevice(deviceId)
            if (device == null) PadFamily.STANDARD else PadFamily.of(device.vendorId, device.productId, device.name ?: "")
        }
        // The Controller screen's "Button style", for a controller that is misdetected.
        return ControllerSettings.family(ControllerSettings.style(context), detected)
    }
}

/**
 * One controller button, drawn as on the controller in use: Xbox-style letters in their colours,
 * PlayStation shapes, Nintendo letters, shoulder and Start/Select pills, a cross for the D-pad.
 * Simple shapes and text only. [size] is the glyph's height in dp, [textSp] its letter size.
 */
class Glyph(context: Context, private val key: PadKey, private val family: PadFamily, size: Int, textSp: Float) : View(context) {

    private val density = resources.displayMetrics.density
    private val glyphHeight = (size * density).toInt()
    private val label = family.label(key)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            when (key) {
                PadKey.L1, PadKey.R1, PadKey.L3, PadKey.R3 -> textSp - 2
                PadKey.START, PadKey.SELECT -> if (family == PadFamily.NINTENDO) textSp else textSp - 3
                else -> textSp
            },
            resources.displayMetrics,
        )
    }
    private val glyphWidth = when (key) {
        // Shoulders: pills at least 1.4 times as wide as high (34 x 24 dp at 24 dp).
        PadKey.L1, PadKey.R1, PadKey.L3, PadKey.R3 -> max((glyphHeight * 1.4f).toInt(), (ink.measureText(label) + 10 * density).toInt())
        PadKey.START, PadKey.SELECT -> max(glyphHeight, (ink.measureText(label) + 14 * density).toInt())
        else -> glyphHeight
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = setMeasuredDimension(glyphWidth, glyphHeight)

    override fun onDraw(canvas: Canvas) {
        val w = glyphWidth.toFloat()
        val h = glyphHeight.toFloat()
        val (fill, text) = colours()
        paint.style = Paint.Style.FILL
        paint.color = fill
        when (key) {
            PadKey.A, PadKey.B, PadKey.X, PadKey.Y -> canvas.drawCircle(w / 2, h / 2, h / 2, paint)
            PadKey.MOVE -> canvas.drawRoundRect(RectF(0f, 0f, w, h), h / 4, h / 4, paint)
            else -> canvas.drawRoundRect(RectF(0f, 0f, w, h), 7 * density, 7 * density, paint)
        }
        when {
            key == PadKey.MOVE -> drawCross(canvas, w, h)
            family.playStation && key in faceKeys -> drawShape(canvas, w, h, text)
            else -> {
                ink.color = text
                // Centred on the letters' middle, not their baseline.
                canvas.drawText(label, w / 2, h / 2 - (ink.descent() + ink.ascent()) / 2, ink)
            }
        }
    }

    /** Background and ink (letter or shape) colours. */
    private fun colours(): Pair<Int, Int> = when {
        key !in faceKeys -> SHOULDER to Color.WHITE
        // PlayStation: the shapes in their colours on a dark button.
        family.playStation -> PS_BUTTON to when (key) {
            PadKey.A -> Color.rgb(0x7C, 0xB2, 0xE8) // cross
            PadKey.B -> Color.rgb(0xF0, 0x6B, 0x6B) // circle
            PadKey.X -> Color.rgb(0xE4, 0xA0, 0xD0) // square
            else -> Color.rgb(0x45, 0xC8, 0xA8) // triangle
        }
        // Nintendo's face buttons are all one colour, so none of Xbox's colours (they'd mismatch).
        family == PadFamily.NINTENDO -> Color.rgb(0x4A, 0x4A, 0x55) to Color.WHITE
        else -> when (key) {
            PadKey.A -> Color.rgb(0x3C, 0xA8, 0x45) to Color.WHITE
            PadKey.B -> Color.rgb(0xD8, 0x3A, 0x3A) to Color.WHITE
            PadKey.X -> Color.rgb(0x2F, 0x7C, 0xE0) to Color.WHITE
            else -> Color.rgb(0xF0, 0xB8, 0x10) to Color.rgb(0x20, 0x20, 0x20)
        }
    }

    /** ✕ ○ □ △ as strokes, so no font has to have them. */
    private fun drawShape(canvas: Canvas, w: Float, h: Float, colour: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = h * 0.09f
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = colour
        val cx = w / 2
        val cy = h / 2
        val r = h * 0.24f
        when (key) {
            PadKey.A -> {
                canvas.drawLine(cx - r, cy - r, cx + r, cy + r, paint)
                canvas.drawLine(cx - r, cy + r, cx + r, cy - r, paint)
            }
            PadKey.B -> canvas.drawCircle(cx, cy, r, paint)
            PadKey.X -> canvas.drawRect(cx - r * 0.9f, cy - r * 0.9f, cx + r * 0.9f, cy + r * 0.9f, paint)
            else -> canvas.drawPath(Path().apply {
                moveTo(cx, cy - r * 1.05f)
                lineTo(cx + r * 1.1f, cy + r * 0.8f)
                lineTo(cx - r * 1.1f, cy + r * 0.8f)
                close()
            }, paint)
        }
    }

    /** The D-pad: a plus of two bars. */
    private fun drawCross(canvas: Canvas, w: Float, h: Float) {
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        val arm = h * 0.32f
        val bar = h * 0.11f
        canvas.drawRoundRect(RectF(w / 2 - arm, h / 2 - bar, w / 2 + arm, h / 2 + bar), bar / 2, bar / 2, paint)
        canvas.drawRoundRect(RectF(w / 2 - bar, h / 2 - arm, w / 2 + bar, h / 2 + arm), bar / 2, bar / 2, paint)
    }

    private companion object {
        val faceKeys = setOf(PadKey.A, PadKey.B, PadKey.X, PadKey.Y)
        val SHOULDER = Color.rgb(0x5A, 0x5A, 0x66)
        val PS_BUTTON = Color.rgb(0x33, 0x33, 0x3D)
    }
}
