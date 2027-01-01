package com.ttsreader.app.web

/** Turns what was typed or pasted into a loadable address. */
object UrlNormalizer {
    private val scheme = Regex("^([A-Za-z][A-Za-z0-9+.-]*)://")
    private val host = Regex("^(localhost|[\\p{L}\\p{N}_-]+(\\.[\\p{L}\\p{N}_-]+)+|\\[[0-9A-Fa-f:.]+])(:\\d{1,5})?$")

    /**
     * Adds https:// when there is no scheme. An explicit http:// is left alone.
     * Returns null when the input cannot be a web address.
     */
    fun normalize(input: String): String? {
        val text = input.trim().removeSurrounding("<", ">").removeSurrounding("\"").trim()
        if (text.isEmpty() || text.any { it.isWhitespace() }) return null
        val match = scheme.find(text)
        val protocol = match?.groupValues?.get(1)?.lowercase() ?: "https"
        if (protocol != "http" && protocol != "https") return null
        val rest = if (match != null) text.substring(match.value.length) else text.removePrefix("//")
        val end = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }.let { if (it < 0) rest.length else it }
        val authority = rest.substring(0, end)
        if (!host.matches(authority)) return null // also rejects user@host and mailto:
        return "$protocol://$rest"
    }
}
