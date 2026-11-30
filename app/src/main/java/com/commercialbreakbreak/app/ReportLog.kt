package com.commercialbreakbreak.app

import android.content.Context
import android.os.Process
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The app's own log of the last 30 minutes, kept on the device only, for a report the user chooses
 * to send (see [ReportActivity]).
 *
 * It is the app's own `CB2…` log lines (service and setting changes, the player's quality and
 * fallbacks, blocked ad requests, errors, a crash), read from the app's own log (`logcat --pid`, which
 * shows an app nothing of other apps), and the page scripts' own `CB2` console lines (not the
 * services' other console messages). Each line is redacted as it is written ([Redact]): nothing
 * personal reaches the file. The file (in the app's private storage) is pruned to the last
 * [WINDOW_MS] and at most [MAX_BYTES].
 */
object ReportLog {

    const val WINDOW_MS = 30 * 60 * 1000L
    const val MAX_BYTES = 2_000_000
    private const val FILE = "report-log.txt"
    private const val TAG = "CB2report"

    /** A line as kept: when (ms) and its redacted text ("11-29 21:23:08.576 I CB2sync: …"). */
    data class Line(val at: Long, val text: String)

    /** A logcat line (`-v epoch`): when (ms), its level letter, tag and message. */
    data class Raw(val at: Long, val level: Char, val tag: String, val message: String)

    private val lines = ArrayDeque<Line>()
    private var bytes = 0
    private var file: File? = null
    private var lastPrune = 0L
    @Volatile private var started = false

    /** Starts keeping the log (once per process, from [App]): what is kept already, then new lines. */
    fun start(context: Context) {
        if (started) return
        started = true
        val f = File(context.filesDir, FILE)
        file = f
        synchronized(lines) {
            runCatching {
                if (f.exists()) f.forEachLine { stored -> parseStored(stored)?.let { lines.addLast(it); bytes += it.text.length + 1 } }
            }
            prune(System.currentTimeMillis())
            rewrite()
        }
        Thread({ follow() }, "cb2-report-log").apply { isDaemon = true }.start()
    }

    /** Reads this process's own log as it is written (from its start), keeping the app's lines. */
    private fun follow() {
        val since = System.currentTimeMillis() - (android.os.SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime())
        val process = runCatching {
            ProcessBuilder("logcat", "-v", "epoch", "--pid=${Process.myPid()}", "-T", String.format(Locale.ROOT, "%d.%03d", since / 1000, since % 1000))
                .redirectErrorStream(true).start()
        }.getOrElse {
            Log.w(TAG, "can't read the app's log: $it")
            return
        }
        runCatching {
            process.inputStream.bufferedReader().forEachLine { text ->
                val raw = parseLogcat(text) ?: return@forEachLine
                if (keep(raw.tag, raw.message)) add(raw)
            }
        }
    }

    /** Adds a line now (the crash handler's, which can't wait for the log reader). */
    fun note(tag: String, message: String, level: Char = 'I') = add(Raw(System.currentTimeMillis(), level, tag, message))

    private fun add(raw: Raw) {
        val line = Line(raw.at, format(raw))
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

    /** The log's text, oldest first; at most [maxChars], the newest lines kept. */
    fun text(maxChars: Int = Int.MAX_VALUE): String = synchronized(lines) {
        prune(System.currentTimeMillis())
        tail(lines.map { it.text }, maxChars)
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

    private val LOGCAT = Regex("^\\s*(\\d+)\\.(\\d{3})\\s+\\d+\\s+\\d+\\s+([VDIWEFA])\\s+(.+?)\\s*:\\s(.*)$")

    fun parseLogcat(line: String): Raw? {
        val m = LOGCAT.find(line) ?: return null
        val (seconds, millis, level, tag, message) = m.destructured
        return Raw(seconds.toLong() * 1000 + millis.toLong(), level[0], tag.trim(), message)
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
