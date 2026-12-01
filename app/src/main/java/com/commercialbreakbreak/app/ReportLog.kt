package com.commercialbreakbreak.app

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The app's own log of the last 30 minutes, kept on the device only, for a report the user chooses
 * to send (see [ReportActivity]).
 *
 * It is the app's own `CB2…` log lines (service and setting changes, the player's quality and
 * fallbacks, blocked ad requests, errors, a crash) and the page scripts' own `CB2` console lines
 * (not the services' other console messages). They come straight from the app's logging calls
 * ([Cb2Log]), not from reading the app's logcat back, which a release build can't count on (some
 * devices give an app nothing, or only part, of its own logcat). Each line is redacted as it is
 * written ([Redact]): nothing personal reaches the file. The file (in the app's private storage) is
 * pruned to the last [WINDOW_MS] and at most [MAX_BYTES]. Redacting and writing run on one
 * background thread, so a logging call costs its caller next to nothing.
 */
object ReportLog {

    const val WINDOW_MS = 30 * 60 * 1000L
    const val MAX_BYTES = 2_000_000
    private const val FILE = "report-log.txt"

    /** A line as kept: when (ms) and its redacted text ("11-29 21:23:08.576 I CB2sync: …"). */
    data class Line(val at: Long, val text: String)

    /** A log line as written: when (ms), its level letter, tag and message. */
    data class Raw(val at: Long, val level: Char, val tag: String, val message: String)

    private val lines = ArrayDeque<Line>()
    private var bytes = 0
    private var file: File? = null
    private var lastPrune = 0L
    @Volatile private var started = false
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "cb2-report-log").apply { isDaemon = true } }

    /** Starts keeping the log on file (once per process, from [App]): what is kept already, then new lines. */
    fun start(context: Context) {
        if (started) return
        started = true
        val f = File(context.filesDir, FILE)
        synchronized(lines) {
            val stored = runCatching { if (f.exists()) f.readLines().mapNotNull { parseStored(it) } else emptyList() }.getOrDefault(emptyList())
            // Lines logged before the start (rarely any) come after the stored ones.
            val early = lines.toList()
            lines.clear()
            lines.addAll(stored + early)
            file = f
            prune(System.currentTimeMillis())
            rewrite()
        }
    }

    /** Keeps a line the app logged ([Cb2Log]) if it is one of the app's own; redacted off the caller's thread. */
    fun record(tag: String, message: String, level: Char) {
        if (!keep(tag, message)) return
        val raw = Raw(System.currentTimeMillis(), level, tag, message)
        runCatching { writer.execute { add(raw) } }
    }

    /** Adds a line now (the crash handler's, which can't wait for the writer). */
    fun note(tag: String, message: String, level: Char = 'I') = add(Raw(System.currentTimeMillis(), level, tag, message))

    private fun add(raw: Raw) {
        val line = runCatching { Line(raw.at, format(raw)) }.getOrNull() ?: return
        synchronized(lines) {
            lines.addLast(line)
            bytes += line.text.length + 1
            runCatching { file?.appendText("${line.at}\t${line.text}\n") }
            val now = System.currentTimeMillis()
            if (bytes > MAX_BYTES || now - lastPrune > 60_000) {
                lastPrune = now
                prune(now)
                rewrite()
            }
        }
    }

    private fun prune(now: Long) {
        val kept = prune(lines.toList(), now, WINDOW_MS, MAX_BYTES)
        lines.clear()
        lines.addAll(kept)
        bytes = kept.sumOf { it.text.length + 1 }
    }

    private fun rewrite() {
        val f = file ?: return
        runCatching { f.writeText(lines.joinToString("") { "${it.at}\t${it.text}\n" }) }
    }

    /** The log's text, oldest first; at most [maxChars], the newest lines kept (after the lines still being written). */
    fun text(maxChars: Int = Int.MAX_VALUE): String {
        runCatching { writer.submit {}.get(500, TimeUnit.MILLISECONDS) }
        return synchronized(lines) {
            prune(System.currentTimeMillis())
            tail(lines.map { it.text }, maxChars)
        }
    }

    // ---- Pure parts (unit-tested) ----

    /** The lines within [window] of [now], and within [maxBytes] (the newest kept). */
    fun prune(lines: List<Line>, now: Long, window: Long, maxBytes: Int): List<Line> {
        val recent = lines.filter { it.at >= now - window && it.at <= now + 60_000 }
        var total = 0
        var from = recent.size
        while (from > 0 && total + recent[from - 1].text.length + 1 <= maxBytes) {
            total += recent[from - 1].text.length + 1
            from--
        }
        return recent.subList(from, recent.size)
    }

    /** The last of [lines] that fit in [maxChars] (with their line ends), oldest first. */
    fun tail(lines: List<String>, maxChars: Int): String {
        var total = 0
        var from = lines.size
        while (from > 0 && total + lines[from - 1].length + 1 <= maxChars) {
            total += lines[from - 1].length + 1
            from--
        }
        return lines.subList(from, lines.size).joinToString("\n")
    }

    /** Only the app's own lines; of the page console's, only the app's page scripts' ("CB2 …"). */
    fun keep(tag: String, message: String): Boolean = when {
        !tag.startsWith("CB2") -> false
        tag == "CB2Console" -> message.startsWith("CB2 ")
        else -> true
    }

    private fun parseStored(line: String): Line? {
        val tab = line.indexOf('\t').takeIf { it > 0 } ?: return null
        val at = line.substring(0, tab).toLongOrNull() ?: return null
        return Line(at, line.substring(tab + 1))
    }

    /** "11-29 21:23:08.576 I CB2sync: …", redacted. */
    fun format(raw: Raw): String {
        val time = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.ROOT).format(Date(raw.at))
        return "$time ${raw.level} ${raw.tag}: ${Redact.line(raw.message)}"
    }
}
