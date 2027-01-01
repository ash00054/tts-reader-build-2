package com.ttsreader.app.reader

enum class Emotion { NEUTRAL, SHOUT, JOY, TENSE, SAD }

/** strength runs from 0 to 1 and picks a point inside the emotion's range. */
data class Feeling(val emotion: Emotion, val strength: Float = 0.5f)

/**
 * Judges a quote from its own words and its tag. Narration is never passed in, so it stays neutral.
 * Order matters: anything shouted is decided before joy is considered, and "!" alone is never joy.
 */
object EmotionAnalyzer {
    private fun words(list: String) = Regex("\\b(?:$list)\\b", RegexOption.IGNORE_CASE)

    private val shoutTag = words("shouted|yelled|screamed|roared|bellowed|shrieked")
    private val urgentWords = words("run|help|stop|fire|look out|get out|get down|watch out|no|hurry|quick|now")
    private val whisperTag = words("whispered|breathed|hissed|murmured|muttered|under (?:his|her) breath")
    private val tenseTag = words("nervously|anxiously|trembling|trembled|fearfully|afraid|shakily|warned|tensely|urgently|uneasily")
    private val sadTag = words("sobbed|wept|sighed|sadly|sorrowfully|tearfully|mournfully|quietly grieving|tears|choked|miserably|dully")
    private val joyTag = words("laughed|laughing|smiled|smiling|grinned|grinning|beamed|beaming|chuckled|giggled|happily|joyfully|cheerfully|delighted|delightedly|gladly|merrily")
    private val joyWords = words("hooray|hurrah|wonderful|marvellous|marvelous|delightful|how lovely|so happy|so glad|brilliant")

    fun analyze(speech: String, cue: String): Feeling {
        val bangs = speech.count { it == '!' }
        val letters = speech.filter { it.isLetter() }
        val allCaps = letters.length >= 4 && letters.all { it.isUpperCase() }
        val strong = if (allCaps || bangs > 1) 1f else 0.5f
        return when {
            shoutTag.containsMatchIn(cue) || allCaps -> Feeling(Emotion.SHOUT, if (allCaps || bangs > 1) 1f else 0.6f)
            whisperTag.containsMatchIn(cue) -> Feeling(Emotion.TENSE, 0f)
            sadTag.containsMatchIn(cue) -> Feeling(Emotion.SAD, strong)
            joyTag.containsMatchIn(cue) || joyWords.containsMatchIn(speech) -> Feeling(Emotion.JOY, strong)
            bangs > 0 -> Feeling(Emotion.SHOUT, if (urgentWords.containsMatchIn(speech)) 0.8f else strong * 0.5f)
            tenseTag.containsMatchIn(cue) -> Feeling(Emotion.TENSE, 1f)
            else -> Feeling(Emotion.NEUTRAL)
        }
    }
}
