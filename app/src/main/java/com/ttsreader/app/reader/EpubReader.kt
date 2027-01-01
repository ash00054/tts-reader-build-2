package com.ttsreader.app.reader

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.util.zip.ZipFile

/** Reads EPUB 2 and 3: spine order, with titles from the navigation document or the NCX. */
object EpubReader {
    fun read(file: File): Book = ZipFile(file).use { zip ->
        fun stream(path: String) = zip.getEntry(path)?.let { zip.getInputStream(it) }
        fun xml(path: String): Document = stream(path)?.use { Jsoup.parse(it, null, "", Parser.xmlParser()) }
            ?: throw IOException("Not a valid EPUB: $path is missing")

        val opfPath = xml("META-INF/container.xml").selectFirst("rootfile")?.attr("full-path")
            ?: throw IOException("Not a valid EPUB: no package file")
        val opf = xml(opfPath)
        val items = opf.select("manifest > item, opf|manifest > opf|item").associateBy { it.attr("id") }

        val titles = mutableMapOf<String, String>()
        items.values.firstOrNull { "nav" in it.attr("properties").split(" ") }?.let { nav ->
            val navPath = resolve(opfPath, nav.attr("href"))
            xml(navPath).select("nav a[href]").forEach {
                titles.putIfAbsent(resolve(navPath, it.attr("href")), it.text())
            }
        }
        items.values.firstOrNull { it.attr("media-type") == "application/x-dtbncx+xml" }?.let { ncx ->
            val ncxPath = resolve(opfPath, ncx.attr("href"))
            xml(ncxPath).select("navPoint").forEach { point ->
                val source = point.selectFirst("content")?.attr("src") ?: return@forEach
                val label = point.selectFirst("navLabel > text")?.text().orEmpty()
                if (label.isNotBlank()) titles.putIfAbsent(resolve(ncxPath, source), label)
            }
        }

        val chapters = opf.select("spine > itemref, opf|spine > opf|itemref").mapNotNull { reference ->
            val item = items[reference.attr("idref")] ?: return@mapNotNull null
            val path = resolve(opfPath, item.attr("href"))
            val page = stream(path)?.use { Jsoup.parse(it, null, "") } ?: return@mapNotNull null
            val paragraphs = DomTextExtractor.paragraphs(page.body())
            if (paragraphs.isEmpty()) return@mapNotNull null
            val title = titles[path] ?: page.selectFirst("h1, h2")?.text() ?: page.title()
            Chapter(title, paragraphs)
        }
        if (chapters.isEmpty()) throw IOException("This EPUB has no readable text (it may be DRM protected)")
        val title = opf.getElementsByTag("dc:title").first()?.text().orEmpty()
        Book(title.ifBlank { file.nameWithoutExtension }, chapters)
    }

    private fun resolve(base: String, href: String): String {
        val clean = URLDecoder.decode(href.substringBefore('#').replace("+", "%2B"), "UTF-8")
        return URI(null, null, "/$base", null).resolve(URI(null, null, clean, null)).path.removePrefix("/")
    }
}
