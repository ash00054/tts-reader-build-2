package com.ttsreader.app.reader

/** One thing to say in one voice. speaker is null for the narrator. chunk is the on-screen sentence. */
data class Utterance(
    val chunk: Int,
    val text: String,
    val speaker: Speaker?,
    val feeling: Feeling,
)

object Script {
    /** Short pieces start sooner: a slow phone needs about as long to make speech as to say it. */
    const val MAX_LENGTH = 160
    private val quoteMarks = charArrayOf('"', '“', '”', '‘', '\'', '’', ' ')

    fun build(paragraphs: List<String>, chunks: List<Chunk>): List<Utterance> {
        val quotes = DialogueParser.parse(paragraphs).groupBy { it.paragraph }
        val bases = paragraphs.runningFold(0) { base, paragraph -> base + paragraph.length + 1 }
        val result = mutableListOf<Utterance>()
        chunks.forEachIndexed { index, chunk ->
            val text = paragraphs[chunk.paragraph]
            var from = chunk.start - bases[chunk.paragraph]
            val to = chunk.end - bases[chunk.paragraph]

            fun add(start: Int, end: Int, quote: Quote?) {
                var piece = text.substring(start, end).trim()
                if (quote != null) piece = piece.trim(*quoteMarks)
                if (piece.none { it.isLetterOrDigit() }) return
                val feeling = quote?.let {
                    EmotionAnalyzer.analyze(text.substring(it.start, it.end).trim(*quoteMarks), it.cue)
                } ?: Feeling(Emotion.NEUTRAL)
                split(piece).forEach { result += Utterance(index, it, quote?.speaker, feeling) }
            }

            for (quote in quotes[chunk.paragraph].orEmpty()) {
                if (quote.end <= from || quote.start >= to) continue
                if (quote.start > from) add(from, quote.start, null)
                add(maxOf(from, quote.start), minOf(to, quote.end), quote)
                from = minOf(to, quote.end)
            }
            if (from < to) add(from, to, null)
        }
        return result
    }

    private fun split(text: String): List<String> {
        val pieces = mutableListOf<String>()
        var rest = text
        while (rest.length > MAX_LENGTH) {
            val window = rest.substring(0, MAX_LENGTH)
            val punctuation = window.indexOfLast { it in ",;:—" }
            val cut = if (punctuation > MAX_LENGTH / 3) punctuation + 1
            else window.lastIndexOf(' ').takeIf { it > 0 } ?: MAX_LENGTH
            pieces += rest.substring(0, cut).trim()
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotEmpty()) pieces += rest
        return pieces
    }
}
