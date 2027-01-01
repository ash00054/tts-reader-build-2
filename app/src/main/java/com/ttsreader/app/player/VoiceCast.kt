package com.ttsreader.app.player

import com.ttsreader.app.reader.Gender
import com.ttsreader.app.reader.Speaker

/** British speakers of kokoro multi-lang v1.0, by speaker id. */
object VoiceCast {
    val voices: List<Pair<Int, String>> = listOf(
        20 to "Alice", 21 to "Emma", 22 to "Isabella", 23 to "Lily",
        24 to "Daniel", 25 to "Fable", 26 to "George", 27 to "Lewis",
    )
    const val HIGHEST_ID = 27
    const val DEFAULT_NARRATOR = 21
    private val female = 20..23
    private val male = 24..27

    /** The same name always gets the same voice, and never the narrator's. */
    fun voiceFor(speaker: Speaker?, narrator: Int): Int {
        if (speaker == null) return narrator
        val pool = when (speaker.gender) {
            Gender.FEMALE -> female.toList()
            Gender.MALE -> male.toList()
            Gender.UNKNOWN -> (female + male)
        }.filter { it != narrator }
        return pool[Math.floorMod(speaker.name.lowercase().hashCode(), pool.size)]
    }
}
