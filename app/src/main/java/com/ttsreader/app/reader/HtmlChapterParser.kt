package com.ttsreader.app.reader

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

/** Picks the story out of a web page. */
object HtmlChapterParser {
    private val clutterName = Regex("(?i)(comments?|sidebar|advert(isement)?|ads?|share|sharing|related|promo)([-_].*)?")
    private val nextText = Regex("(?i)^\\W*next(\\s+(chapter|chap\\.?|ch\\.?|part|episode))?\\W*$")
    private val previousText = Regex("(?i)^\\W*prev(ious)?(\\s+(chapter|chap\\.?|ch\\.?|part|episode))?\\W*$")
    private val inline = setOf("p", "a", "b", "i", "em", "strong", "span", "font", "u", "small", "sup", "sub", "q", "cite")

    /** Changes the document it is given. Returns null if there is no readable text. */
    fun parse(document: Document): Chapter? {
        val next = link(document, "next", nextText, NEXT_MARKS) // read before navigation is removed
        val previous = link(document, "prev(ious)?", previousText, PREVIOUS_MARKS)
        val title = document.selectFirst("h1")?.text()?.takeIf { it.isNotBlank() } ?: document.title()
        val body = document.body()

        document.select("script, style, noscript, nav, header, footer, aside, form, iframe, button")
            .forEach { it.remove() }
        body.select("[class], [id]").filter { isClutter(it) }.forEach { it.remove() }

        val best = body.select("article, main, div, section, td").maxByOrNull { directScore(it) }
        val wholeLength = DomTextExtractor.paragraphs(body).sumOf { it.length }
        var paragraphs = best?.let { DomTextExtractor.paragraphs(it) }.orEmpty()
        // A story spread over several containers scores low in each one; then keep the whole page.
        if (paragraphs.sumOf { it.length } < wholeLength * 0.4) paragraphs = DomTextExtractor.paragraphs(body)
        return if (paragraphs.isEmpty()) null else Chapter(title, paragraphs, next, previous)
    }

    private fun isClutter(element: Element): Boolean {
        if (element.normalName() in setOf("html", "body", "article", "main")) return false
        return (element.classNames() + element.id()).any { it.isNotEmpty() && clutterName.matches(it) }
    }

    /** Text held directly by this container, in text nodes or inline children. Link text counts against it. */
    private fun directScore(element: Element): Int {
        var score = 0
        for (node in element.childNodes()) {
            if (node is TextNode) score += node.text().trim().length
            else if (node is Element && node.normalName() in inline) {
                val links = if (node.normalName() == "a") node.text().length
                else node.select("a").sumOf { it.text().length }
                score += node.text().length - 2 * links
            }
        }
        return score
    }

    /** Best evidence first. A match with no usable address does not hide a later one. */
    private fun link(document: Document, rel: String, text: Regex, marks: String): String? {
        val anchors = document.select("a[href]")
        val candidates = document.select("link[rel~=(?i)\\b$rel\\b], a[rel~=(?i)\\b$rel\\b]") +
            anchors.filter { a -> listOf(a.text(), a.attr("title"), a.attr("aria-label")).any { text.matches(it.trim()) } } +
            document.select(marks)
        return candidates.firstNotNullOfOrNull { element ->
            element.absUrl("href").takeIf {
                (it.startsWith("http://") || it.startsWith("https://")) &&
                    it.substringBefore('#') != document.location().substringBefore('#')
            }
        }
    }

    /** Ids and classes that story sites commonly give their chapter buttons. */
    const val NEXT_MARKS = "a#next_chap, a.next_chap, a#next-chapter, a.next-chapter, a.nextchap, " +
        "a.btn-next, a.next_page, .nav-next a"
    const val PREVIOUS_MARKS = "a#prev_chap, a.prev_chap, a#prev-chapter, a.prev-chapter, a.prevchap, " +
        "a.btn-prev, a.prev_page, .nav-previous a"
}
