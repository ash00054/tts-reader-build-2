package com.ttsreader.app.reader

import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor

/**
 * Turns a DOM subtree into paragraphs by visiting every text node in document order. Block elements
 * only mark where paragraphs break, so text that sits loose beside <p> tags is kept.
 */
object DomTextExtractor {
    private val breaking = setOf(
        "address", "article", "aside", "blockquote", "body", "br", "caption", "dd", "details", "div", "dl",
        "dt", "figcaption", "figure", "footer", "h1", "h2", "h3", "h4", "h5", "h6", "header", "hr", "li",
        "main", "nav", "ol", "p", "pre", "section", "summary", "table", "tbody", "td", "th", "tr", "ul",
    )
    private val silent = setOf("script", "style", "noscript", "template", "svg", "math", "head", "select", "button")
    private val spaces = Regex("[\\s\\u00A0\\u200B]+")

    fun paragraphs(root: Element): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var hiddenDepth = 0

        fun flush() {
            val text = current.toString().replace(spaces, " ").trim()
            if (text.any { it.isLetterOrDigit() }) result += text
            current.setLength(0)
        }

        fun isSilent(element: Element) = element.normalName() in silent || element.hasAttr("hidden") ||
            element.attr("style").replace(" ", "").contains("display:none", ignoreCase = true)

        NodeTraversor.traverse(object : NodeVisitor {
            override fun head(node: Node, depth: Int) {
                if (node is Element) {
                    if (hiddenDepth > 0 || isSilent(node)) hiddenDepth++
                    else if (node.normalName() in breaking) flush()
                } else if (node is TextNode && hiddenDepth == 0) {
                    current.append(node.wholeText)
                }
            }

            override fun tail(node: Node, depth: Int) {
                if (node !is Element) return
                if (hiddenDepth > 0) hiddenDepth--
                else if (node.normalName() in breaking) flush()
            }
        }, root)
        flush()
        return result
    }
}
