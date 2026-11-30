package com.commercialbreakbreak.app

/**
 * Takes what is personal out of a line before it is written to the report log (see [ReportLog]):
 * e-mail addresses, sign-in tokens and cookies, ids (account, device, session and title ids),
 * addresses' query strings and id-like path parts, and the names of titles the app's player was
 * handed ([secret], replaced with the service and the kind of title).
 *
 * Better to lose some detail than to keep anything personal: ids of every kind go, so a line says
 * what happened, not to whom or with what.
 */
object Redact {

    private val secrets = LinkedHashMap<String, String>()

    /**
     * Remembers [text] (a title's name, a series) to be replaced with [instead] ("<pluto episode>")
     * wherever it appears from now on in this run of the app.
     */
    fun secret(text: String?, instead: String) {
        val value = text?.trim() ?: return
        if (value.length < 3) return
        synchronized(secrets) {
            secrets.remove(value)
            secrets[value] = instead
            while (secrets.size > 200) secrets.remove(secrets.keys.first())
        }
    }

    /** Remembers a title the app's player was handed: its names become "<pluto episode>", "<paramount film>". */
    fun title(service: String, title: PlayerTitle) {
        val kind = if (title.series != null) "episode" else "film"
        secret(title.name, "<$service $kind>")
        secret(title.series, "<$service series>")
    }

    /** [line] with everything personal replaced (see the top). */
    fun line(line: String): String {
        var text = line
        val known = synchronized(secrets) { secrets.entries.sortedByDescending { it.key.length } }
        for ((secret, instead) in known) text = text.replace(secret, instead, ignoreCase = true)
        text = COOKIE.replace(text) { "${it.groupValues[1]}<cookies>" }
        text = BEARER.replace(text, "Bearer <token>")
        text = JWT.replace(text, "<token>")
        text = EMAIL.replace(text, "<email>")
        text = URL.replace(text) { url(it.value) }
        text = PAIR.replace(text) { "${it.groupValues[1]}${it.groupValues[2]}<redacted>" }
        text = JSON_PAIR.replace(text) { "\"${it.groupValues[1]}\":\"<redacted>\"" }
        text = VIDEO.replace(text) { "${it.groupValues[1]} <id>" }
        text = UUID.replace(text, "<id>")
        text = LONG_ID.replace(text, "<id>")
        text = LONG_NUMBER.replace(text, "<n>")
        return text
    }

    /**
     * An address without its query or fragment, and with id-like path parts (digits and letters
     * mixed, or long) replaced: `https://host/shows/video/<id>/?…`.
     */
    fun url(url: String): String {
        val scheme = url.substringBefore("://", "")
        if (scheme.isEmpty()) return url
        val rest = url.substringAfter("://")
        val cut = rest.indexOfFirst { it == '?' || it == '#' }
        val address = if (cut >= 0) rest.substring(0, cut) else rest
        val host = address.substringBefore('/')
        val path = address.substringAfter('/', "")
        val parts = path.split('/').map { part -> if (idLike(part)) "<id>" else part }
        val clean = if (path.isEmpty()) "$scheme://$host" else "$scheme://$host/" + parts.joinToString("/")
        return if (cut >= 0) "$clean?…" else clean
    }

    private fun idLike(part: String): Boolean {
        val name = part.substringBeforeLast('.')
        if (name.length >= 20) return true
        return name.length >= 6 && name.any { it.isDigit() } && name.any { it.isLetter() }
    }

    private val COOKIE = Regex("(?i)\\b(cookies?\\b\\s*[:=]?\\s*).*")
    private val BEARER = Regex("(?i)bearer\\s+[A-Za-z0-9._~+/=-]+")
    private val JWT = Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]*")
    private val EMAIL = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val URL = Regex("\\b[a-z][a-z0-9+.-]*://[^\\s\"'<>)\\]]+")
    private const val KEYS = "token|jwt|at|session|sessionid|session_id|ls_session|cookie|auth|authorization|password|passwd|" +
        "email|user|userid|user_id|deviceid|device_id|devicetoken|activationcode|profileid|clientid|sid|uid|key|secret"
    private val PAIR = Regex("(?i)\\b($KEYS)(\\s*[=:]\\s*)(?!<)[^\\s,;&\"')]+")
    private val JSON_PAIR = Regex("(?i)\"($KEYS)\"\\s*:\\s*\"[^\"]*\"")
    private val UUID = Regex("\\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\b")
    /** Title, account and session ids: 20 or more letters, digits, - and _ with at least one digit. */
    private val LONG_ID = Regex("\\b(?=[A-Za-z0-9_-]*\\d)[A-Za-z0-9_-]{20,}\\b")
    /** A YouTube video id after "sponsorblock" (SponsorBlock's lookups name the video). */
    private val VIDEO = Regex("(sponsorblock)\\s+[A-Za-z0-9_-]{11}\\b")
    private val LONG_NUMBER = Regex("\\b\\d{9,}\\b")
}
