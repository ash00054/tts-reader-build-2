package com.ttsreader.app.reader

/** One sentence (or part of a long one). start and end index into the paragraphs joined by "\n". */
data class Chunk(val paragraph: Int, val start: Int, val end: Int, val text: String)

object Chunker {
    const val MAX_LENGTH = 300
    private val abbreviations = setOf("mr", "mrs", "ms", "dr", "prof", "st", "capt", "col", "gen", "lt", "sgt", "rev", "mt")
    private const val TERMINATORS = ".!?…"
    private const val CLOSERS = "\"'”’)]"

    fun chunks(paragraphs: List<String>): List<Chunk> {
        val result = mutableListOf<Chunk>()
        var base = 0
        paragraphs.forEachIndexed { index, paragraph ->
            var from = 0
            for (end in sentenceEnds(paragraph)) {
                var start = from
                while (end - start > MAX_LENGTH) {
                    val cut = softCut(paragraph, start)
                    add(result, paragraph, index, base, start, cut)
                    start = cut
                }
                add(result, paragraph, index, base, start, end)
                from = end
            }
            base += paragraph.length + 1
        }
        return result
    }

    private fun add(into: MutableList<Chunk>, paragraph: String, index: Int, base: Int, from: Int, to: Int) {
        var start = from
        var end = to
        while (start < end && paragraph[start].isWhitespace()) start++
        while (end > start && paragraph[end - 1].isWhitespace()) end--
        if (end > start) into += Chunk(index, base + start, base + end, paragraph.substring(start, end))
    }

    private fun sentenceEnds(text: String): List<Int> {
        val ends = mutableListOf<Int>()
        var i = 0
        while (i < text.length) {
            if (text[i] !in TERMINATORS) {
                i++
                continue
            }
            var end = i + 1
            while (end < text.length && (text[end] in TERMINATORS || text[end] in CLOSERS)) end++
            val next = text.drop(end).firstOrNull { !it.isWhitespace() }
            // A lower-case word after the stop means the sentence goes on: "Run!" cried the man.
            val atBoundary = (end == text.length || text[end].isWhitespace()) && next?.isLowerCase() != true
            if (atBoundary && !isAbbreviation(text, i)) ends += end
            i = end
        }
        if (ends.lastOrNull() != text.length) ends += text.length
        return ends
    }

    private fun isAbbreviation(text: String, dot: Int): Boolean {
        if (text[dot] != '.') return false
        var start = dot
        while (start > 0 && text[start - 1].isLetter()) start--
        val word = text.substring(start, dot)
        return word.lowercase() in abbreviations || (word.length == 1 && word[0].isUpperCase() && word != "I")
    }

    /** Where to break an over-long sentence: after punctuation if possible, else at a space. */
    private fun softCut(text: String, start: Int): Int {
        val window = text.substring(start, start + MAX_LENGTH)
        val punctuation = window.indexOfLast { it == ',' || it == ';' || it == ':' || it == '—' }
        if (punctuation > MAX_LENGTH / 3) return start + punctuation + 1
        val space = window.lastIndexOf(' ')
        return if (space > 0) start + space + 1 else start + MAX_LENGTH
    }
}
