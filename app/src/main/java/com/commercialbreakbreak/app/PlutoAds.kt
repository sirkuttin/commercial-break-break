package com.commercialbreakbreak.app

import android.util.Log
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/**
 * Pluto TV stitches ads into its on-demand streams on the server: the DASH manifest for a movie or
 * episode is one long presentation whose Periods alternate between pieces of the title and ad or
 * promo clips, all served from the same video host, so blocking requests can't remove them.
 * Instead, rewrite the manifest: keep only the title's Periods (those whose id starts with the
 * title's clip id, which together run far longer than any ad), and close the gaps they leave.
 */
object PlutoAds {

    /** The manifest without its ad Periods, or null if it isn't a static manifest with ads. */
    fun strip(manifest: ByteArray): ByteArray? {
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(ByteArrayInputStream(manifest))
        val mpd = doc.documentElement
        if (mpd.localName != "MPD" || mpd.getAttribute("type") != "static") return null
        val children = mpd.childNodes
        val periods = (0 until children.length).map { children.item(it) }
            .filterIsInstance<Element>().filter { it.localName == "Period" }
        val durations = periods.map { isoSeconds(it.getAttribute("duration")) }
        if (periods.size < 2 || durations.any { !(it > 0) }) return null

        fun clipOf(period: Element) = period.getAttribute("id").substringBefore("-")
        val totals = periods.indices.groupBy({ clipOf(periods[it]) }, { durations[it] }).mapValues { it.value.sum() }
        if (totals.size < 2) return null
        val title = totals.maxBy { it.value }.key

        var start = 0.0
        var removed = 0.0
        var removedCount = 0
        periods.forEachIndexed { i, period ->
            if (clipOf(period) != title) {
                removed += durations[i]
                removedCount++
                mpd.removeChild(period)
            } else {
                period.setAttribute("start", seconds(start))
                start += durations[i]
            }
        }
        mpd.setAttribute("mediaPresentationDuration", seconds(start))
        Log.i("CB2", "pluto: removed $removedCount ad periods (${removed.toInt()} s)")

        val out = ByteArrayOutputStream()
        TransformerFactory.newInstance().newTransformer().transform(DOMSource(doc), StreamResult(out))
        return out.toByteArray()
    }

    private fun seconds(value: Double) = "PT" + String.format(Locale.ROOT, "%.3f", value) + "S"

    /** An ISO 8601 duration such as PT1H2M3.5S in seconds, or NaN. */
    private fun isoSeconds(value: String): Double {
        val m = Regex("""^PT(?:(\d+(?:\.\d+)?)H)?(?:(\d+(?:\.\d+)?)M)?(?:(\d+(?:\.\d+)?)S)?$""").find(value) ?: return Double.NaN
        val (h, min, s) = m.destructured
        return (h.toDoubleOrNull() ?: 0.0) * 3600 + (min.toDoubleOrNull() ?: 0.0) * 60 + (s.toDoubleOrNull() ?: 0.0)
    }
}
