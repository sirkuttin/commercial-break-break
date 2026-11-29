package com.commercialbreakbreak.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.style.ReplacementSpan
import android.util.TypedValue
import android.view.InputDevice
import android.view.InputEvent
import android.view.View
import kotlin.math.max
import kotlin.math.roundToInt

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
    /** The family the buttons are drawn as: [detected], or the Controller settings' "Button style". */
    var family = PadFamily.STANDARD
        private set
    /** The family of the controller last used, as told by its ids (the "Automatic" button style). */
    var detected = PadFamily.STANDARD
        private set
    private val families = mutableMapOf<Int, PadFamily>() // by input device id
    private val listeners = mutableSetOf<() -> Unit>()

    /** Notes an input event from a device; true if it came from a game controller. */
    fun onInput(context: Context, event: InputEvent): Boolean {
        restore(context)
        val controller = isController(event)
        if (controller) detected = detectedOf(context, event.deviceId)
        val newFamily = if (controller) ControllerSettings.family(ControllerSettings.style(context), detected) else family
        if (controller != lastWasController) {
            context.getSharedPreferences(ButtonHints.PREFS, Context.MODE_PRIVATE).edit().putBoolean(LAST_WAS_CONTROLLER, controller).apply()
        }
        if (controller != lastWasController || newFamily != family) {
            lastWasController = controller
            family = newFamily
            changed()
        }
        return controller
    }

    /** The Controller settings' "Button style" changed: everything on screen is drawn again in it. */
    fun restyle(context: Context) {
        val newFamily = ControllerSettings.family(ControllerSettings.style(context), detected)
        if (newFamily == family) return
        family = newFamily
        changed()
    }

    private fun changed() = listeners.toList().forEach { it() }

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
        detected = detectedOf(context, pad)
        family = ControllerSettings.family(ControllerSettings.style(context), detected)
        changed()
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

    /** The family of the controller [deviceId] by its ids (see [PadFamily.of]). */
    private fun detectedOf(context: Context, deviceId: Int): PadFamily {
        // Debug builds: "debug_family" in the "controller" preferences (set over run-as) stands in
        // for a controller's ids.
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            val forced = context.getSharedPreferences(ButtonHints.PREFS, Context.MODE_PRIVATE).getString("debug_family", null)
            PadFamily.entries.firstOrNull { it.name == forced }?.let { return it }
        }
        return families.getOrPut(deviceId) {
            val device = InputDevice.getDevice(deviceId)
            if (device == null) PadFamily.STANDARD else PadFamily.of(device.vendorId, device.productId, device.name ?: "")
        }
    }
}

/**
 * Draws one controller button as on the controller in use: Xbox-style letters in their colours,
 * PlayStation shapes in theirs, Nintendo letters as printed, shoulder and Start/Select pills, a
 * cross for the D-pad. Simple shapes and text only, so no font needs the symbols. [size] is the
 * glyph's height in dp, [textSp] its letter size (the mockup's: 24 dp with 14 sp letters in the
 * corner prompt, 32 with 18 in the guide). The one drawing of a button in the app: the [Glyph] view
 * and the [GlyphSpan] in running text both use it.
 *
 * Sizes are rounded to whole pixels and the letters' baseline too, so a glyph stays sharp at any
 * density (2.0 on a 1080p TV, 1.33 on a 720p one).
 */
class GlyphPainter(context: Context, private val key: PadKey, private val family: PadFamily, size: Float, textSp: Float) {

    private val density = context.resources.displayMetrics.density
    val height = (size * density).roundToInt()
    private val label = family.label(key)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            when (key) {
                PadKey.L1, PadKey.R1, PadKey.L3, PadKey.R3 -> textSp - 2
                // Nintendo's + and − are single signs: as large as a letter.
                PadKey.START, PadKey.SELECT -> if (family == PadFamily.NINTENDO) textSp + 2 else textSp - 3
                PadKey.MOVE -> textSp - 1
                else -> textSp
            },
            context.resources.displayMetrics,
        )
    }
    val width = when (key) {
        // Shoulders: pills at least 1.4 times as wide as high (34 x 24 dp at 24 dp), 5 dp beside the name.
        PadKey.L1, PadKey.R1, PadKey.L3, PadKey.R3 -> max((height * 1.4f).roundToInt(), (ink.measureText(label) + 10 * density).roundToInt())
        // Start and Select: 7 dp beside the name, never narrower than high.
        PadKey.START, PadKey.SELECT -> max(height, (ink.measureText(label) + 14 * density).roundToInt())
        else -> height
    }

    /** Draws the glyph with its top left at ([left], [top]). */
    fun draw(canvas: Canvas, left: Float, top: Float) {
        canvas.save()
        canvas.translate(left.roundToInt().toFloat(), top.roundToInt().toFloat())
        val w = width.toFloat()
        val h = height.toFloat()
        val (fill, text) = colours()
        paint.style = Paint.Style.FILL
        paint.color = fill
        when (key) {
            // Half a pixel in, so the anti-aliased edge isn't cut off by the view's bounds.
            PadKey.A, PadKey.B, PadKey.X, PadKey.Y -> canvas.drawCircle(w / 2, h / 2, h / 2 - 0.5f, paint)
            // The mockup's corners: 6 dp for the D-pad, 7 for the pills, whatever the size.
            PadKey.MOVE -> canvas.drawRoundRect(RectF(0f, 0f, w, h), 6 * density, 6 * density, paint)
            else -> canvas.drawRoundRect(RectF(0f, 0f, w, h), 7 * density, 7 * density, paint)
        }
        when {
            key == PadKey.MOVE -> drawCross(canvas, w, h)
            family.playStation && key in FACE_KEYS -> drawShape(canvas, w, h, text)
            else -> {
                ink.color = text
                // Centred on the letters' middle, not their baseline, on a whole pixel.
                val baseline = (h / 2 - (ink.descent() + ink.ascent()) / 2).roundToInt().toFloat()
                canvas.drawText(label, w / 2, baseline, ink)
            }
        }
        canvas.restore()
    }

    /** Background and ink (letter or shape) colours. */
    private fun colours(): Pair<Int, Int> = when {
        key !in FACE_KEYS -> SHOULDER to Color.WHITE
        // PlayStation: the shapes in their colours on a dark button.
        family.playStation -> PS_BUTTON to when (key) {
            PadKey.A -> Color.rgb(0x7C, 0xB2, 0xE8) // cross
            PadKey.B -> Color.rgb(0xF0, 0x6B, 0x6B) // circle
            PadKey.X -> Color.rgb(0xE4, 0xA0, 0xD0) // square
            else -> Color.rgb(0x45, 0xC8, 0xA8) // triangle
        }
        // Nintendo's face buttons are all one colour, so none of Xbox's colours (they'd mismatch).
        family == PadFamily.NINTENDO -> NINTENDO_BUTTON to Color.WHITE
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
        // At least 1.5 px, so a small glyph's shape doesn't thin out on a 720p screen.
        paint.strokeWidth = max(h * 0.09f, 1.5f)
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

    /** The D-pad: a plus of two bars, on whole pixels. */
    private fun drawCross(canvas: Canvas, w: Float, h: Float) {
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        val arm = (h * 0.32f).roundToInt().toFloat()
        val bar = max((h * 0.11f).roundToInt(), 1).toFloat()
        val cx = (w / 2).roundToInt().toFloat()
        val cy = (h / 2).roundToInt().toFloat()
        canvas.drawRoundRect(RectF(cx - arm, cy - bar, cx + arm, cy + bar), bar / 2, bar / 2, paint)
        canvas.drawRoundRect(RectF(cx - bar, cy - arm, cx + bar, cy + arm), bar / 2, bar / 2, paint)
    }

    private companion object {
        val FACE_KEYS = setOf(PadKey.A, PadKey.B, PadKey.X, PadKey.Y)
        val SHOULDER = Color.rgb(0x5A, 0x5A, 0x66)
        val PS_BUTTON = Color.rgb(0x33, 0x33, 0x3D)
        val NINTENDO_BUTTON = Color.rgb(0x4A, 0x4A, 0x55)
    }
}

/** One controller button as a view (see [GlyphPainter]): [size] dp high, its letter [textSp]. */
class Glyph(context: Context, key: PadKey, family: PadFamily, size: Int, textSp: Float) : View(context) {

    private val painter = GlyphPainter(context, key, family, size.toFloat(), textSp)

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = setMeasuredDimension(painter.width, painter.height)

    override fun onDraw(canvas: Canvas) = painter.draw(canvas, 0f, 0f)
}

/**
 * Controller buttons in running text (see [GlyphPainter]): "[L1][R1] Back / forward", the glyphs
 * [gap] dp apart, centred on the line. The line grows to fit them.
 */
class GlyphSpan(context: Context, keys: List<PadKey>, family: PadFamily, size: Float, textSp: Float, gap: Float = 4f) : ReplacementSpan() {

    private val painters = keys.map { GlyphPainter(context, it, family, size, textSp) }
    private val gapPx = (gap * context.resources.displayMetrics.density).roundToInt()
    private val height = painters.maxOf { it.height }
    private val width = painters.sumOf { it.width } + gapPx * (painters.size - 1)

    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        fm?.let { growLine(paint, it, height) }
        return width
    }

    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val middle = middleOfLetters(paint, y)
        var left = x
        for (painter in painters) {
            painter.draw(canvas, left, middle - painter.height / 2f)
            left += painter.width + gapPx
        }
    }
}

/**
 * A remote key's name in a dark pill in running text, as in "[OK] open": what the remote's keys
 * look like wherever a controller's would be glyphs (see [ButtonHints.keys]).
 */
class RemoteKeySpan(context: Context) : ReplacementSpan() {
    private val density = context.resources.displayMetrics.density
    private val height = (26 * density).roundToInt().toFloat()
    private val padding = 8 * density
    private val chip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.KEY }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textSize = 14 * density * context.resources.configuration.fontScale
    }

    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        fm?.let { growLine(paint, it, height.toInt()) }
        return width(text, start, end).roundToInt()
    }

    private fun width(text: CharSequence, start: Int, end: Int) = maxOf(height, label.measureText(text, start, end) + 2 * padding)

    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val width = width(text, start, end)
        val middle = middleOfLetters(paint, y)
        val chipTop = (middle - height / 2).roundToInt().toFloat()
        canvas.drawRoundRect(RectF(x, chipTop, x + width, chipTop + height), height / 2, height / 2, chip)
        val textWidth = label.measureText(text, start, end)
        val baseline = (chipTop + height / 2 - (label.descent() + label.ascent()) / 2).roundToInt().toFloat()
        canvas.drawText(text, start, end, x + (width - textWidth) / 2, baseline, label)
    }
}

/** Grows a text line's metrics so a key [height] px high fits it, centred on the letters. */
private fun growLine(paint: Paint, fm: Paint.FontMetricsInt, height: Int) {
    val font = paint.fontMetricsInt
    val extra = ((height - (font.descent - font.ascent)) / 2).coerceAtLeast(0)
    fm.ascent = font.ascent - extra
    fm.top = fm.ascent
    fm.descent = font.descent + extra
    fm.bottom = fm.descent
}

/** The middle of the text's letters on a line with baseline [y]: where a key sits beside them. */
private fun middleOfLetters(paint: Paint, y: Int): Float {
    val font = paint.fontMetrics
    return y + (font.ascent + font.descent) / 2
}
