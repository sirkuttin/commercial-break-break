package com.commercialbreakbreak.app

import android.content.Context
import android.os.Build
import android.util.Log
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A problem report: what the user wrote, a summary of the device and the app's settings, and the
 * last 30 minutes of the app's own log ([ReportLog]), all without anything personal. It is built only
 * when the user opens the report screen ([ReportActivity]), shown to them in full, and sent only when
 * they press Send: to the report relay (a GitHub issue, see tools/report-relay) where there is one,
 * else as a prefilled GitHub issue they submit themselves.
 */
data class Report(
    /** "bug", or "crash" from the prompt after a crash. */
    val kind: String,
    val title: String,
    /** The description and the summary (Markdown), at most [MAX_BODY] characters. */
    val body: String,
    val labels: List<String>,
    /** The log, at most [MAX_LOG] characters (the newest kept). */
    val log: String,
    val version: String,
) {
    companion object {
        const val REPO = "sirkuttin/commercial-break-break"
        /** The relay's limits (see tools/report-relay/worker.js). */
        const val MAX_BODY = 8000
        const val MAX_LOG = 600_000
        /**
         * The report relay's address. Empty: no relay, reports go the no-server way. It will come
         * from the remote config's `reportRelay`; until then this build constant decides.
         */
        const val RELAY_URL = ""

        /** The service ids GitHub has labels for. */
        private val SERVICE_LABELS = setOf("youtube", "tubi", "pluto", "paramount", "soundcloud", "spotify", "ytmusic", "x", "bluesky")

        /** Builds the report (reads the log and settings: a background thread is best). */
        fun build(context: Context, kind: String, description: String, service: String?): Report {
            val tv = Device.isTv(context)
            val version = Updates.installed(context)
            val labels = listOfNotNull(
                "report",
                "crash".takeIf { kind == "crash" },
                if (tv) "tv" else "phone",
                service?.takeIf { it in SERVICE_LABELS },
                "v$version",
            )
            val what = description.trim()
            val title = what.lineSequence().firstOrNull()?.take(80)?.ifBlank { null }
                ?: if (kind == "crash") "The app closed unexpectedly" else "Problem report"
            val body = (if (what.isEmpty()) "_No description._" else what) + "\n\n" + summary(context, tv, service)
            return Report(kind, title, body.take(MAX_BODY), labels, ReportLog.text(MAX_LOG), version)
        }

        /** The device and the app's state, without anything personal. */
        fun summary(context: Context, tv: Boolean, service: String?): String = buildString {
            val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
            val debug = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
            appendLine("**Device**")
            appendLine("- App: ${info?.versionName} (${info?.longVersionCode}), ${if (debug) "debug" else "release"} build")
            appendLine("- Device: ${Build.MANUFACTURER} ${Build.MODEL} (${if (tv) "TV" else "phone or tablet"}), Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("- WebView: ${runCatching { WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" } }.getOrNull() ?: "?"}")
            appendLine("- Widevine: ${PlayerDiagnostics.widevineSummary()}")
            runCatching {
                val display = context.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(android.view.Display.DEFAULT_DISPLAY)
                val hdr = display.hdrCapabilities?.supportedHdrTypes?.joinToString(",").orEmpty().ifEmpty { "none" }
                appendLine("- Screen: ${display.mode.physicalWidth}x${display.mode.physicalHeight} at ${display.mode.refreshRate.toInt()} Hz, HDR types: $hdr")
            }
            service?.let { appendLine("- Reported from: ${serviceName(it)}") }
            appendLine()
            appendLine("**Services and settings that are on**")
            val services = if (tv) ServiceChoice.tvChosen(context).map { it.id }
            else ServiceChoice.phone.filter { it.id in ServiceChoice.phoneShown(context) }.map { it.id }
            for (id in services) {
                val on = Mods.of(id, tv).filter { Mods.isOn(context, id, tv, it) }.map { it.title }
                appendLine("- ${serviceName(id)}: ${on.joinToString(", ").ifEmpty { "nothing" }}")
            }
            appendLine()
            appendLine("**The app's player**")
            for (id in listOf("pluto", "paramount")) {
                val record = PlayerFailures.record(context, id)
                val paused = if (record.paused(System.currentTimeMillis())) ", paused until ${time(record.until)}" else ""
                appendLine("- $id: ${record.inARow} hand-back(s) in a row$paused")
            }
            appendLine()
            appendLine("**Ad blocking: last acted**")
            for (id in services) for (mod in Mods.of(id, tv).filter { it.healthDays != null && Mods.isOn(context, id, tv, it) }) {
                val acted = Mods.lastActed(context, id, mod.id)
                val note = if (Mods.mayNotWork(context, id, mod)) " (may not be working)" else ""
                appendLine("- ${mod.id}: ${if (acted == 0L) "never" else time(acted)}$note")
            }
            CrashReport.last(context)?.let { crash ->
                appendLine()
                appendLine("**Last crash** (${time(crash.at)})")
                appendLine("```")
                appendLine(crash.text.take(3000))
                appendLine("```")
            }
        }

        /** A service's name as users know it ("Pluto TV"). */
        fun serviceName(id: String): String = tiles.firstOrNull { it.id == id }?.name ?: ServiceChoice.phone.firstOrNull { it.id == id }?.name ?: id

        private fun time(ms: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(Date(ms))

        // ---- The no-server way: a prefilled GitHub issue ----

        /**
         * The address of a new GitHub issue prefilled with [report], at most [maxLength] characters
         * long (browsers and GitHub refuse much longer ones; a QR code must stay readable): the
         * summary and as many of the newest log lines as fit. If even the summary is too long, its
         * least important parts go first. [Prefilled.shortened] says what was left out.
         */
        fun issueLink(report: Report, maxLength: Int, maxParts: Int = Int.MAX_VALUE): Prefilled {
            val base = "https://github.com/$REPO/issues/new?title=${enc("[${report.kind}] ${report.title}")}" +
                "&labels=${enc(report.labels.joinToString(","))}&body="
            val logLines = report.log.lines().filter { it.isNotBlank() }
            val all = summaryParts(report.body)
            val parts = all.take(maxParts.coerceAtLeast(1))
            // From the whole summary down to the description and device alone.
            for (keep in parts.size downTo 1) {
                val summary = parts.take(keep).joinToString("\n\n")
                val dropped = all.size - keep
                // The most log lines that fit: halving, then stepping back up.
                var low = 0
                var high = logLines.size
                fun body(lines: Int): String = buildString {
                    append(summary)
                    if (dropped > 0) append("\n\n_Shortened: the last $dropped part(s) of the summary were left out to fit a link._")
                    if (lines > 0) {
                        append("\n\n**Log** (last $lines of ${logLines.size} lines")
                        if (lines < logLines.size) append("; the rest was left out to fit a link")
                        append(")\n```\n")
                        append(logLines.takeLast(lines).joinToString("\n"))
                        append("\n```")
                    }
                }
                fun fits(lines: Int) = base.length + enc(body(lines)).length <= maxLength
                if (!fits(0)) continue
                while (low < high) {
                    val mid = (low + high + 1) / 2
                    if (fits(mid)) low = mid else high = mid - 1
                }
                return Prefilled(base + enc(body(low)), body(low), low < logLines.size || dropped > 0)
            }
            val body = parts.first().take(maxLength / 4)
            return Prefilled(base + enc(body), body, true)
        }

        /** The body's parts (the description, then each **section**), most important first. */
        private fun summaryParts(body: String): List<String> =
            body.split(Regex("\n\n(?=\\*\\*)")).map { it.trim() }.filter { it.isNotEmpty() }

        private fun enc(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
    }

    /** A prefilled issue: its [url], the [body] it carries, and whether anything was [shortened]. */
    data class Prefilled(val url: String, val body: String, val shortened: Boolean)

    /** The exact text a relay report sends (what "Show what's included" shows). */
    fun relayText(): String = "Title: [$kind] $title\nLabels: ${labels.joinToString(", ")}\n\n$body\n\n" +
        "Log (last 30 minutes, ${log.lines().size} lines):\n$log"

    /** The relay's request body (see tools/report-relay/worker.js). */
    fun relayJson(): String = JSONObject()
        .put("app", "commercial-break-break")
        .put("version", version)
        .put("kind", kind)
        .put("title", title)
        .put("body", body)
        .put("labels", JSONArray(labels))
        .put("log", log)
        .toString()
}

/** How a report leaves the device. Network: call [send] on a background thread. */
interface ReportSender {
    fun send(report: Report): Result

    sealed class Result {
        /** Filed as issue [issue] at [url]. */
        class Sent(val issue: Int, val url: String) : Result()
        /** Not sent; [message] says why in plain words. */
        class Failed(val message: String) : Result()
    }
}

/**
 * The report relay (tools/report-relay): POSTs the report as JSON; it answers 201 {issue, url}, or
 * {error} with 4xx/5xx (429: too many reports from here this hour).
 */
class RelaySender(private val url: String) : ReportSender {
    override fun send(report: Report): ReportSender.Result {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(report.relayJson().toByteArray()) }
            val status = connection.responseCode
            val text = (if (status < 400) connection.inputStream else connection.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
            when {
                status == 201 && json != null && json.optInt("issue") > 0 -> ReportSender.Result.Sent(json.optInt("issue"), json.optString("url"))
                status == 429 -> ReportSender.Result.Failed("Too many reports were sent from here in the last hour. Try again later, or send it another way.")
                else -> ReportSender.Result.Failed("The report service answered ${json?.optString("error")?.ifEmpty { null } ?: "HTTP $status"}.")
            }
        } catch (e: IOException) {
            Log.w("CB2report", "relay: $e")
            ReportSender.Result.Failed("The report service couldn't be reached. Check the connection, or send it another way.")
        } finally {
            connection.disconnect()
        }
    }
}

/**
 * The last crash: an uncaught exception's stack trace, redacted and kept in the app's storage, for
 * the next report and the "closed unexpectedly" prompt on the next launch.
 */
object CrashReport {
    private const val FILE = "last-crash.txt"
    private const val PREFS = "report"
    private const val PROMPTED = "crash_prompted"

    data class Crash(val at: Long, val text: String)

    /** Keeps a crash's trace before the app closes (the system's handler still runs after). */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { save(app, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun save(context: Context, thread: Thread, error: Throwable) {
        val trace = error.stackTraceToString().lines().take(80).joinToString("\n") { Redact.line(it) }
        val now = System.currentTimeMillis()
        File(context.filesDir, FILE).writeText("$now\n${thread.name}\n$trace")
        ReportLog.note("CB2crash", "the app closed: ${Redact.line(error.toString())}", 'E')
    }

    /** The last crash, or null if none was kept. */
    fun last(context: Context): Crash? = runCatching {
        val lines = File(context.filesDir, FILE).takeIf { it.exists() }?.readLines() ?: return null
        Crash(lines[0].toLong(), "Thread: ${lines[1]}\n" + lines.drop(2).joinToString("\n"))
    }.getOrNull()

    /** True if the app crashed since the user was last asked about it. */
    fun unasked(context: Context): Boolean {
        val crash = last(context) ?: return false
        return crash.at > context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(PROMPTED, 0)
    }

    /** The user was asked about the last crash (they reported it or not). */
    fun asked(context: Context) {
        val crash = last(context) ?: return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(PROMPTED, crash.at).apply()
    }
}
