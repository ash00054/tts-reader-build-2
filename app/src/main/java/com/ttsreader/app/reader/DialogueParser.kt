package com.ttsreader.app.reader

enum class Gender { FEMALE, MALE, UNKNOWN }

data class Speaker(val name: String, val gender: Gender)

/** A quoted stretch of one paragraph. cue is the narration that says who spoke and how. */
data class Quote(val paragraph: Int, val start: Int, val end: Int, val speaker: Speaker, val cue: String)

/**
 * Finds speech and who says it. It works by rules, not understanding: explicit tags ("said Mrs. Hale"),
 * pronouns resolved to the latest matching person, and otherwise "Unknown".
 */
object DialogueParser {
    private const val VERBS = "said|says|asked|asks|replied|cried|shouted|yelled|screamed|roared|bellowed|" +
        "whispered|muttered|murmured|answered|called|exclaimed|snapped|sighed|continued|added|began|laughed|" +
        "sobbed|hissed|demanded|insisted|agreed|admitted|observed|remarked|returned|growled|breathed|urged|" +
        "warned|pleaded|announced|declared|repeated|smiled|grinned|interrupted|protested|responded|wept|begged"
    private const val TITLE = "(?:Mr|Mrs|Ms|Miss|Dr|Sir|Lady|Lord|Captain|Colonel|Professor|Aunt|Uncle|Father|Mother)"
    private const val NAME = "(?:$TITLE\\s+)?[A-Z][a-z]+(?:\\s+[A-Z][a-z]+)?"
    private const val DESCRIBED = "[Tt]he\\s+(?:[a-z]+\\s+){0,2}?(?:man|woman|boy|girl|lady|gentleman|doctor|captain|" +
        "stranger|mother|father|sister|brother|king|queen|child|nurse|officer|driver|maid|butler)\\b"
    private const val SUBJECT = "(?:(?i:he|she)\\b|$DESCRIBED|$NAME)"

    private val verbThenSubject = Regex("\\b(?:$VERBS)\\s+($SUBJECT)")
    private val subjectThenVerb = Regex("($SUBJECT)\\s+(?:[a-z]+ly\\s+)?(?:$VERBS)\\b")
    private val tagAfter = Regex("^[,;—-]?\\s*(?:(?:$VERBS)\\s+$SUBJECT|$SUBJECT\\s+(?:[a-z]+ly\\s+)?(?:$VERBS)\\b)")
    private val titled = Regex("\\b$TITLE\\s+[A-Z][a-z]+")
    private val acting = Regex("\\b([A-Z][a-z]+)\\s+(?:[a-z]+ly\\s+)?(?:[a-z]+ed|sat|stood|came|went|took|ran|rose|spoke)\\b")
    private val pronoun = Regex("\\b(he|she)\\b", RegexOption.IGNORE_CASE)
    private val spaces = Regex("\\s+")
    private val shortTitle = Regex("^(Mr|Mrs|Ms|Dr) ")
    private val titleDot = Regex("\\b(Mr|Mrs|Ms|Dr|Prof|St)\\.")

    private val notNames = setOf("The", "He", "She", "It", "They", "We", "You", "And", "But", "When", "Then",
        "There", "This", "That", "What", "Who", "Why", "How", "Where", "If", "So", "As", "At", "In", "On",
        "Of", "For", "With", "His", "Her", "Their", "My", "Your", "Our", "Its", "After", "Before", "While",
        "Nobody", "Nothing", "Everyone", "Everything", "Someone", "Something", "No", "Yes", "One", "Now",
        "Not", "All", "Each", "Soon", "Suddenly", "Finally", "Still", "Once", "Again")
    private val femaleWords = setOf("mrs", "ms", "miss", "lady", "aunt", "mother", "woman", "girl", "sister",
        "queen", "maid", "nurse", "mary", "jane", "elizabeth", "anne", "anna", "emma", "sarah", "alice", "lucy",
        "margaret", "catherine", "kate", "helen", "susan", "emily", "charlotte", "clara", "rose", "grace")
    private val maleWords = setOf("mr", "sir", "lord", "uncle", "father", "man", "boy", "gentleman", "brother",
        "king", "butler", "john", "james", "william", "george", "thomas", "henry", "charles", "edward", "robert",
        "richard", "arthur", "jack", "tom", "peter", "david", "michael", "paul", "harry", "frank", "joseph")

    private class Span(val start: Int, val end: Int)

    fun parse(paragraphs: List<String>): List<Quote> {
        val people = mutableListOf<Speaker>() // most recently mentioned last
        val quotes = mutableListOf<Quote>()
        paragraphs.forEachIndexed { index, paragraph ->
            // Dots in titles would look like sentence ends. A space keeps every offset unchanged.
            val text = titleDot.replace(paragraph) { it.groupValues[1] + " " }
            val spans = quoteSpans(text)
            var narrated = 0
            var paragraphSpeaker: Speaker? = null
            val unassigned = mutableListOf<Int>()
            spans.forEachIndexed { n, span ->
                mention(people, text.substring(narrated, maxOf(narrated, span.start)))
                val after = clauseAfter(text, span.end, spans.getOrNull(n + 1)?.start ?: text.length)
                val before = clauseBefore(text, span.start, narrated)
                val subject = subjectOf(after) ?: subjectOf(before)
                val speaker = subject?.let { resolve(people, it) } ?: paragraphSpeaker
                if (speaker == null) unassigned += quotes.size else paragraphSpeaker = speaker
                val cue = if (subjectOf(after) != null) after else "$before $after".trim()
                quotes += Quote(index, span.start, span.end, speaker ?: Speaker("Unknown", Gender.UNKNOWN), cue)
                narrated = span.end
            }
            mention(people, text.substring(narrated))
            // "Come in." Mrs Hale stepped aside. A quote with no tag belongs to whoever acts beside it.
            val beside = paragraphSpeaker ?: actorIn(people, text, spans)
            if (beside != null) unassigned.forEach { quotes[it] = quotes[it].copy(speaker = beside) }
        }
        return quotes
    }

    private fun quoteSpans(text: String): List<Span> {
        val spans = mutableListOf<Span>()
        var i = 0
        var narrationFrom = 0
        while (i < text.length) {
            val c = text[i]
            val isDouble = c == '"' || c == '“' || c == '”'
            val isSingle = c == '\'' || c == '‘' || c == '’'
            if (!isDouble && !isSingle) {
                i++
                continue
            }
            if (isDanglingClose(text, i, narrationFrom)) {
                // Wait' she said.  The opening mark is missing: the speech starts with the sentence.
                var start = text.lastIndexOfAny(charArrayOf('.', '!', '?'), i - 2).let { if (it < narrationFrom) narrationFrom else it + 1 }
                while (start < i && text[start].isWhitespace()) start++
                spans += Span(start, i + 1)
                i++
                narrationFrom = i
                continue
            }
            if (!opens(text, i)) {
                i++
                continue
            }
            val close = closingIndex(text, i, isDouble)
            // An unmatched ' is far more often an apostrophe ('tis, 'em) than speech.
            if (close < 0 && isSingle && c != '‘') {
                i++
                continue
            }
            val end = if (close < 0) text.length else close + 1
            spans += Span(i, end)
            i = end
            narrationFrom = end
        }
        return spans
    }

    private fun opens(text: String, i: Int): Boolean {
        val c = text[i]
        if (c == '“' || c == '‘') return true
        if (c == '”' || c == '’') return false
        val before = text.getOrNull(i - 1)
        val after = text.getOrNull(i + 1) ?: return false
        return (before == null || before.isWhitespace() || before in "([—-") && !after.isWhitespace()
    }

    private fun closingIndex(text: String, open: Int, isDouble: Boolean): Int {
        for (j in open + 1 until text.length) {
            val c = text[j]
            if (isDouble) {
                if (c == '"' || c == '”') return j
            } else if ((c == '\'' || c == '’') && closesSingle(text, j)) return j
        }
        return -1
    }

    /** Tells a closing ' from an apostrophe inside a word or after a plural (the boys' room). */
    private fun closesSingle(text: String, j: Int): Boolean {
        val before = text[j - 1]
        val after = text.getOrNull(j + 1)
        if (before.isWhitespace() || after?.isLetterOrDigit() == true) return false
        return before in ".,!?…;:—-" || after == null || after in ".,;:!?—)" || tagFollows(text, j + 1)
    }

    private fun isDanglingClose(text: String, i: Int, narrationFrom: Int): Boolean {
        val c = text[i]
        if (c == '“' || c == '‘') return false
        val before = text.getOrNull(i - 1) ?: return false
        val after = text.getOrNull(i + 1) ?: return false
        if (before.isWhitespace() || !after.isWhitespace() || i <= narrationFrom) return false
        val earlier = text.substring(narrationFrom, i)
        // If a matching opener is waiting, this is an ordinary closing mark.
        if (earlier.indices.any { earlier[it] in "\"“‘'" && opens(text, narrationFrom + it) }) return false
        return tagFollows(text, i + 1)
    }

    private fun tagFollows(text: String, from: Int) = tagAfter.containsMatchIn(text.substring(from).trimStart())

    private fun clauseAfter(text: String, from: Int, limit: Int): String {
        val rest = text.substring(from, limit).trim()
        val stop = rest.indexOfAny(charArrayOf('.', '!', '?'))
        return if (stop < 0) rest else rest.substring(0, stop)
    }

    private fun clauseBefore(text: String, until: Int, from: Int): String {
        val earlier = text.substring(from, maxOf(from, until)).trimEnd()
        // Only a clause that leads into the quote counts: Mrs Hale said, "..."
        if (!earlier.endsWith(",") && !earlier.endsWith(":")) return ""
        return earlier.substring(earlier.lastIndexOfAny(charArrayOf('.', '!', '?')) + 1).trim()
    }

    private fun subjectOf(clause: String): String? =
        (verbThenSubject.find(clause) ?: subjectThenVerb.find(clause))?.groupValues?.get(1)
            ?.takeIf { it.lowercase() == "he" || it.lowercase() == "she" || it !in notNames }

    private fun resolve(people: MutableList<Speaker>, subject: String): Speaker {
        val lower = subject.lowercase()
        if (lower == "he" || lower == "she") {
            val wanted = if (lower == "he") Gender.MALE else Gender.FEMALE
            people.lastOrNull { it.gender == wanted }?.let { return it }
            val unsure = people.indexOfLast { it.gender == Gender.UNKNOWN }
            if (unsure >= 0) return people[unsure].copy(gender = wanted).also { people[unsure] = it }
            return Speaker(if (wanted == Gender.MALE) "Unnamed man" else "Unnamed woman", wanted)
        }
        val name = if (lower.startsWith("the ")) "the " + subject.substring(4) else subject
        return remember(people, name)
    }

    private fun remember(people: MutableList<Speaker>, mentioned: String): Speaker {
        // Put back the dot that was blanked for sentence splitting: "Mrs  Hale" is "Mrs. Hale".
        val name = mentioned.replace(spaces, " ").replace(shortTitle, "$1. ")
        val key = name.lowercase()
        val known = people.firstOrNull { it.name.lowercase() == key || it.name.lowercase().endsWith(" $key") }
        val speaker = known ?: Speaker(name, genderOf(name))
        people.remove(speaker)
        people += speaker
        return speaker
    }

    private fun genderOf(name: String): Gender {
        val words = name.lowercase().replace(".", "").split(spaces)
        // A title decides before a first name does.
        return words.firstNotNullOfOrNull {
            when (it) {
                in femaleWords -> Gender.FEMALE
                in maleWords -> Gender.MALE
                else -> null
            }
        } ?: Gender.UNKNOWN
    }

    /** Records the people a piece of narration mentions, in order. */
    private fun mention(people: MutableList<Speaker>, narration: String) {
        val found = mutableListOf<Pair<Int, String>>()
        titled.findAll(narration).forEach { found += it.range.first to it.value }
        acting.findAll(narration).forEach {
            val name = it.groupValues[1]
            val covered = found.any { (at, full) -> it.range.first in at until at + full.length }
            if (!covered && name !in notNames) found += it.range.first to name
        }
        found.sortedBy { it.first }.forEach { remember(people, it.second) }
    }

    private fun actorIn(people: List<Speaker>, text: String, spans: List<Span>): Speaker? {
        val narration = StringBuilder()
        var from = 0
        spans.forEach { narration.append(text, from, maxOf(from, it.start)).append(' '); from = it.end }
        narration.append(text.substring(from))
        val named = people.lastOrNull { narration.contains(it.name) }
        if (named != null) return named
        val word = pronoun.find(narration)?.value?.lowercase() ?: return null
        return people.lastOrNull { it.gender == if (word == "he") Gender.MALE else Gender.FEMALE }
    }
}
