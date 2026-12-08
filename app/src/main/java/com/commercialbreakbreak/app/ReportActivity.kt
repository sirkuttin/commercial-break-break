package com.commercialbreakbreak.app

import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.concurrent.Executors

/**
 * "Report a problem" (TV: the picker's bottom row and the controller guide; phones: the hub; both:
 * the prompt after a crash). The user can describe the problem, see exactly what will be sent
 * ("Show what's included"), and send it or not. Nothing leaves the device before Send.
 *
 * Send goes to the report relay ([RelaySender]) when there is one (the remote config's `reportRelay`, else [Report.RELAY_URL]); it files a
 * GitHub issue and the screen shows its number (on a TV, with a QR code of its address for the
 * phone). Without a relay, or when it fails, the report goes the no-server way: on a phone a
 * prefilled GitHub issue opens in the browser (the log shortened to fit a link, the full log offered
 * through the share sheet), on a TV a QR code of that link for the phone to open.
 */
class ReportActivity : Activity() {

    private val tv by lazy { Device.isTv(this) }
    private val kind by lazy { intent.getStringExtra(KIND) ?: "bug" }
    private val service by lazy { intent.getStringExtra(SERVICE) }
    private val handler = Handler(Looper.getMainLooper())
    private val background = Executors.newSingleThreadExecutor()

    private lateinit var description: EditText
    private lateinit var bottom: FrameLayout
    private lateinit var sendButton: TextView
    private lateinit var showButton: TextView
    private var report: Report? = null
    private var showing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(layout())
        // After setContentView: the window has its decor view then (see Look.lightBarIcons).
        if (!tv) Look.lightBarIcons(window)
        if (kind == "crash") CrashReport.asked(this)
        if (tv) sendButton.post { sendButton.requestFocus() } else description.requestFocus()
    }

    override fun onDestroy() {
        background.shutdownNow()
        super.onDestroy()
    }

    private fun dp(value: Int) = Look.dp(this, value)

    private fun layout(): View {
        val side = if (tv) Look.SAFE_SIDE else 20
        val top = if (tv) Look.SAFE_TOP else 28
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Look.BACKGROUND)
            setPadding(dp(side), dp(top), dp(side), dp(top))
            clipChildren = false
            clipToPadding = false
        }
        val heading = if (kind == "crash") "Commercial Break² closed unexpectedly" else "Report a problem"
        column.addView(Look.text(this, heading, if (tv) 26f else 22f, bold = true))
        column.addView(Look.text(this, EXPLANATION, if (tv) 15f else 14f, Look.DIM), params(top = 6))
        description = EditText(this).apply {
            hint = if (tv) "What went wrong? (optional)" else "What went wrong?"
            setHintTextColor(Look.TICK_OFF)
            setTextColor(Look.TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            maxLines = 4
            background = Look.rounded(Look.CARD, Look.dpf(context, 10f), dp(2), Look.KEY)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setOnFocusChangeListener { v, on -> v.background = Look.rounded(Look.CARD, Look.dpf(context, 10f), dp(2), if (on) Color.WHITE else Look.KEY) }
        }
        column.addView(description, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })
        sendButton = button("Send", primary = true) { send() }
        showButton = button("Show what's included", primary = false) { toggleIncluded() }
        fun row(vararg views: View) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(4), dp(4), dp(4), dp(4))
            views.forEachIndexed { i, view -> addView(view, params(start = if (i > 0) 12 else 0)) }
        }
        val cancel = button("Cancel", primary = false) { finish() }
        if (tv) {
            column.addView(row(sendButton, showButton, cancel), params(top = 12))
        } else {
            // Phones: two rows of smaller buttons, so all four fit a narrow screen.
            column.addView(row(sendButton, cancel), params(top = 12))
            column.addView(row(showButton, button("Copy", primary = false) { copy() }), params(top = 4))
        }
        bottom = FrameLayout(this)
        column.addView(bottom, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(12) })
        // Edge to edge (Android 15 and later draw under the system bars): keep between them, and
        // above the keyboard (adjustResize does nothing there).
        if (!tv && Build.VERSION.SDK_INT >= 30) {
            column.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom
                v.setPadding(dp(side) + bars.left, dp(top) + bars.top, dp(side) + bars.right, dp(top) + maxOf(bars.bottom, keyboard))
                insets
            }
        }
        return column
    }

    /** The screen's buttons: a TV's size on a TV, smaller on a phone. */
    private fun button(label: String, primary: Boolean, onClick: () -> Unit) =
        if (tv) Look.button(this, label, primary, onClick = onClick) else Look.button(this, label, primary, height = 42, size = 15f, onClick = onClick)

    private fun params(top: Int = 0, start: Int = 0) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(top)
            marginStart = dp(start)
        }

    /** The report as it stands (the description may have changed), built on a background thread. */
    private fun withReport(then: (Report) -> Unit) {
        val text = description.text.toString()
        val cached = report
        if (cached != null && cached.body.startsWith(text.trim().ifEmpty { "_No description._" })) return then(cached)
        background.execute {
            val built = runCatching { Report.build(applicationContext, kind, text, service) }
                .onFailure { Cb2Log.w(TAG, "report: $it") }.getOrNull()
            handler.post {
                if (isFinishing || built == null) return@post
                report = built
                then(built)
            }
        }
    }

    // ---- What's included ----

    private fun toggleIncluded() {
        if (showing) {
            showing = false
            bottom.removeAllViews()
            showButton.text = "Show what's included"
            return
        }
        withReport { report ->
            showing = true
            showButton.text = "Hide what's included"
            val text = if (relay() != null) report.relayText() else fallbackText(report)
            showText(text)
        }
    }

    /** The exact text, a line per row (a whole log in one text view is slow on a TV box). */
    private fun showText(text: String) {
        bottom.removeAllViews()
        val list = ListView(this).apply {
            adapter = object : ArrayAdapter<String>(this@ReportActivity, 0, text.lines()) {
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val view = (convertView as? TextView) ?: TextView(context).apply {
                        setTextColor(Look.TEXT)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (tv) 13f else 12f)
                        typeface = Typeface.MONOSPACE
                        setPadding(dp(10), dp(1), dp(10), dp(1))
                    }
                    view.text = getItem(position)
                    return view
                }
            }
            background = Look.rounded(Look.CARD, Look.dpf(context, 10f))
            divider = null
            isFastScrollEnabled = !tv
            selector = ColorDrawable(Color.argb(0x40, 0xFF, 0xFF, 0xFF))
            isFocusable = true
        }
        bottom.addView(list, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    /** What the no-server way sends: the prefilled issue's text. */
    private fun fallbackText(report: Report): String {
        val link = link(report)
        val note = if (link.shortened) "\n\n(Shortened to fit a link." + (if (tv) ")" else " The full log can be shared as a file after Send.)") else ""
        return "Title: [${report.kind}] ${report.title}\nLabels: ${report.labels.joinToString(", ")}\n\n${link.body}$note"
    }

    /**
     * The prefilled issue: on a TV only the description, the device and the newest log lines, so the
     * QR code stays small enough to scan from the couch (the settings are in the relay's reports).
     */
    private fun link(report: Report) = if (tv) Report.issueLink(report, TV_LINK, maxParts = 2) else Report.issueLink(report, PHONE_LINK)

    private fun relay(): ReportSender? = (RemoteConfig.reportRelay(this) ?: Report.RELAY_URL).takeIf { it.isNotEmpty() }?.let { RelaySender(it) }

    // ---- Sending ----

    private fun send() {
        sendButton.isEnabled = false
        withReport { report ->
            val sender = relay()
            if (sender == null) return@withReport sendWithoutServer(report)
            status("Sending…")
            background.execute {
                val result = sender.send(report)
                handler.post {
                    if (isFinishing) return@post
                    when (result) {
                        is ReportSender.Result.Sent -> sent(result)
                        is ReportSender.Result.Failed -> failed(report, result.message)
                    }
                }
            }
        }
    }

    private fun sent(result: ReportSender.Result.Sent) {
        Cb2Log.i(TAG, "sent as issue ${result.issue}")
        if (tv) {
            showQr(result.url, "Sent, thank you. It is issue #${result.issue} on GitHub (public). Scan this with your phone to follow it.")
        } else {
            status("Sent, thank you. It is issue #${result.issue} on GitHub (public).",
                "Open the issue" to { openInBrowser(result.url) }, "Done" to { finish() })
        }
    }

    private fun failed(report: Report, message: String) {
        sendButton.isEnabled = true
        status("Not sent. $message", "Send another way" to { sendWithoutServer(report) }, "Cancel" to { finish() })
    }

    /** No relay: a prefilled GitHub issue (phone: in the browser; TV: a QR code of it). */
    private fun sendWithoutServer(report: Report) {
        sendButton.isEnabled = true
        if (tv) {
            val link = link(report)
            showQr(link.url, "Scan this with your phone's camera to open the report on GitHub, then press Submit. " +
                "You need a GitHub account; issues are public." + if (link.shortened) " The log was shortened to fit." else "")
            return
        }
        val link = link(report)
        openInBrowser(link.url, browserOnly = true)
        val shortened = if (link.shortened) " The log was shortened to fit a link: attach the full log to the issue." else ""
        status("The report opened in your browser on GitHub (you need a GitHub account; issues are public). Check it and press Submit.$shortened",
            "Share the full log" to { shareLog(report) }, "Done" to { finish() })
    }

    /**
     * Opens [url] in the default browser. A new issue's link goes to the browser itself ([browserOnly]):
     * GitHub's app takes github.com links and drops the prefilled title and text.
     */
    private fun openInBrowser(url: String, browserOnly: Boolean = false) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
        if (browserOnly) {
            packageManager.resolveActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE), 0)
                ?.activityInfo?.packageName?.takeIf { it != "android" }?.let { intent.setPackage(it) }
        }
        runCatching { startActivity(intent) }
            .onFailure { Toast.makeText(this, "No browser to open it in.", Toast.LENGTH_LONG).show() }
    }

    /** Phones: the whole report as a text file, through the share sheet (Files, Drive, e-mail, …). */
    private fun shareLog(report: Report) {
        val file = ReportFiles.write(this, report.relayText())
        val uri = ReportFiles.uri(this, file)
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Commercial Break² report log")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(share, "Share the full log"))
    }

    /** Phones: the summary and the newest log lines that fit the clipboard, to paste anywhere. */
    private fun copy() {
        withReport { report ->
            val text = report.relayText().let { if (it.length > CLIP_CHARS) it.take(report.body.length + 300) + "\n" + ReportLog.tail(report.log.lines(), CLIP_CHARS - report.body.length - 400) else it }
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Commercial Break² report", text))
            Toast.makeText(this, if (text.length < report.relayText().length) "Copied (the log's newest lines)" else "Copied", Toast.LENGTH_SHORT).show()
        }
    }

    // ---- The lower part of the screen ----

    private fun status(message: String, vararg actions: Pair<String, () -> Unit>) {
        showing = false
        showButton.text = "Show what's included"
        bottom.removeAllViews()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(4), dp(4), dp(4), dp(4))
            addView(Look.text(context, message, if (tv) 17f else 15f))
            val row = LinearLayout(context).apply { clipChildren = false; clipToPadding = false }
            actions.forEachIndexed { i, (label, action) ->
                row.addView(button(label, primary = i == 0) { action() }, params(start = if (i > 0) 12 else 0))
            }
            if (actions.isNotEmpty()) addView(row, params(top = 14))
            if (actions.isNotEmpty() && tv) row.getChildAt(0).post { row.getChildAt(0).requestFocus() }
        }
        bottom.addView(box, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** TVs: [url] as a QR code beside [message], for the phone's camera. */
    private fun showQr(url: String, message: String) {
        showing = false
        showButton.text = "Show what's included"
        bottom.removeAllViews()
        val modules = runCatching { QrCode.encode(url, QrCode.Ecc.LOW) }.getOrElse {
            Cb2Log.w(TAG, "QR code: $it")
            return status("The report is too long for a QR code here. Try a shorter description.")
        }
        val image = ImageView(this).apply {
            setImageDrawable(BitmapDrawable(resources, QrCode.bitmap(modules, 4)).apply { isFilterBitmap = false })
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(image, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                clipChildren = false
                clipToPadding = false
                setPadding(dp(4), dp(4), dp(4), dp(4))
                addView(Look.text(context, message, 17f))
                val done = Look.button(context, "Done", primary = true) { finish() }
                addView(done, params(top = 16))
                done.post { done.requestFocus() }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(24) })
        }
        Cb2Log.i(TAG, "QR code: version ${(modules.size - 17) / 4}, ${url.length} characters")
        bottom.addView(row, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    companion object {
        private const val TAG = "CB2report"
        private const val KIND = "kind"
        private const val SERVICE = "service"
        /**
         * The longest link. GitHub answers a new-issue link of about 6,800 characters with an error,
         * and for one over about 5,000 drops it on the way through its sign-in page (seen 29 Nov
         * 2026), so a signed-out user would lose the text; a TV's QR code must be smaller still.
         */
        const val PHONE_LINK = 4500
        const val TV_LINK = 1800
        private const val CLIP_CHARS = 100_000

        private const val EXPLANATION = "Sends what went wrong to the developer as a GitHub issue, which anyone can read: a summary of this " +
            "device and the app's settings, and the app's log of the last 30 minutes. Names, e-mail addresses, the titles " +
            "you watched, sign-ins and web addresses are taken out first. Nothing is sent until you press Send."

        /** Opens the report screen; [kind] "bug" or "crash", [service] the service it was opened from. */
        fun open(context: Context, kind: String = "bug", service: String? = null) {
            context.startActivity(Intent(context, ReportActivity::class.java).putExtra(KIND, kind).putExtra(SERVICE, service)
                .apply { if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        }

        /**
         * After a crash, the next screen the user sees asks once: "Commercial Break² closed
         * unexpectedly. Report it?" with Report and Not now.
         */
        fun askAfterCrash(activity: Activity, service: String? = null) {
            if (!CrashReport.unasked(activity)) return
            CrashReport.asked(activity)
            val dialog = Dialog(activity)
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            val context = activity
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = Look.rounded(Look.CARD, Look.dpf(context, 16f))
                setPadding(Look.dp(context, 28), Look.dp(context, 24), Look.dp(context, 28), Look.dp(context, 24))
                clipChildren = false
                clipToPadding = false
                addView(Look.text(context, "Commercial Break² closed unexpectedly. Report it?", 20f, bold = true))
                addView(Look.text(context, "You'll see exactly what is sent before anything leaves this device.", 15f, Look.DIM),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dp(context, 8) })
                val report = Look.button(context, "Report", primary = true) { dialog.dismiss(); open(activity, "crash", service) }
                val later = Look.button(context, "Not now", primary = false) { dialog.dismiss() }
                addView(LinearLayout(context).apply {
                    clipChildren = false
                    clipToPadding = false
                    setPadding(Look.dp(context, 4), Look.dp(context, 4), Look.dp(context, 4), Look.dp(context, 4))
                    addView(report)
                    addView(later, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                        .apply { marginStart = Look.dp(context, 12) })
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dp(context, 18) })
                // TVs: the remote starts on Report (a phone shows no focus ring).
                if (Device.isTv(context)) report.post { report.requestFocus() }
            }
            dialog.setContentView(card)
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            dialog.window?.setLayout(Look.dp(context, 520).coerceAtMost(context.resources.displayMetrics.widthPixels - Look.dp(context, 32)), ViewGroup.LayoutParams.WRAP_CONTENT)
            dialog.window?.setGravity(Gravity.CENTER)
            runCatching { dialog.show() }
        }
    }
}

/** The report written to a file in the app's cache, shared through [ReportFileProvider]. */
object ReportFiles {
    private const val NAME = "commercial-break-report.txt"

    fun write(context: Context, text: String): File =
        File(context.cacheDir, "reports").apply { mkdirs() }.resolve(NAME).apply { writeText(text) }

    fun uri(context: Context, file: File): Uri = Uri.parse("content://${context.packageName}.reports/${file.name}")

    fun file(context: Context, name: String): File? =
        File(context.cacheDir, "reports").resolve(name).takeIf { name == NAME && it.exists() }
}

/**
 * Shares the report file (and nothing else) with the app the user picks in the share sheet. Not
 * exported: only apps given the link's read permission for one share can open it.
 */
class ReportFileProvider : android.content.ContentProvider() {
    override fun onCreate() = true

    override fun getType(uri: Uri) = "text/plain"

    override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor {
        val file = ReportFiles.file(context!!, uri.lastPathSegment.orEmpty()) ?: throw java.io.FileNotFoundException(uri.toString())
        return android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): android.database.Cursor? {
        val file = ReportFiles.file(context!!, uri.lastPathSegment.orEmpty()) ?: return null
        val columns = projection ?: arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE)
        return android.database.MatrixCursor(columns).apply {
            addRow(columns.map { if (it == android.provider.OpenableColumns.SIZE) file.length() else file.name }.toTypedArray())
        }
    }

    override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
