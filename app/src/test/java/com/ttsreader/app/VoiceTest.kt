package com.ttsreader.app

import com.ttsreader.app.player.ProsodyMapper
import com.ttsreader.app.player.VoiceCast
import com.ttsreader.app.player.lookahead
import com.ttsreader.app.reader.Chunker
import com.ttsreader.app.reader.DialogueParser
import com.ttsreader.app.reader.Emotion
import com.ttsreader.app.reader.EmotionAnalyzer
import com.ttsreader.app.reader.Feeling
import com.ttsreader.app.reader.Gender
import com.ttsreader.app.reader.Script
import com.ttsreader.app.reader.Speaker
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTest {
    private fun script(vararg paragraphs: String) =
        Script.build(paragraphs.toList(), Chunker.chunks(paragraphs.toList()))

    private fun quotes(vararg paragraphs: String) = DialogueParser.parse(paragraphs.toList())

    @Test fun shoutedLineIsNeverHappy() {
        val lines = script("\"Run!\" cried the old man.")
        assertEquals("Run!", lines[0].text)
        assertEquals(Emotion.SHOUT, lines[0].feeling.emotion)
        assertEquals(Speaker("the old man", Gender.MALE), lines[0].speaker)
        assertEquals(Emotion.NEUTRAL, lines[1].feeling.emotion)
        assertEquals(null, lines[1].speaker)
        assertEquals(Emotion.SHOUT, EmotionAnalyzer.analyze("Stop!", "he shouted, smiling").emotion)
    }

    @Test fun otherEmotions() {
        assertEquals(Emotion.JOY, EmotionAnalyzer.analyze("You came!", "she laughed").emotion)
        assertEquals(Emotion.TENSE, EmotionAnalyzer.analyze("They are here.", "he whispered").emotion)
        assertEquals(Emotion.SAD, EmotionAnalyzer.analyze("He is gone.", "she sobbed").emotion)
        assertEquals(Emotion.NEUTRAL, EmotionAnalyzer.analyze("It is four o'clock.", "he said").emotion)
    }

    @Test fun quoteWithoutAnInnerCommaIsDialogue() {
        for (text in listOf("Wait' she said.", "'Wait' she said.", "‘Wait’ she said.", "\"Wait\" she said.")) {
            val lines = script(text)
            assertEquals(text, "Wait", lines[0].text)
            assertEquals(text, Gender.FEMALE, lines[0].speaker?.gender)
            assertEquals(text, "she said.", lines[1].text)
        }
    }

    @Test fun apostrophesAreNotSpeech() {
        assertTrue(quotes("It was the boys' room, and they didn't care. 'Tis late.").isEmpty())
        assertEquals(1, quotes("'I don't know the boys' names,' he said.").size)
    }

    @Test fun pronounsResolveToTheNamedPerson() {
        assertEquals("Mrs. Hale", quotes("Mrs. Hale opened the door. \"Come in,\" she said.")[0].speaker.name)
        val later = quotes("Mr. Dane sat by the fire. Mrs. Hale stood at the window.", "\"It is late,\" she said.",
            "\"So it is,\" he replied.")
        assertEquals(listOf("Mrs. Hale", "Mr. Dane"), later.map { it.speaker.name })
        assertEquals("Mrs. Hale", quotes("\"Sit,\" said Mrs. Hale. \"Please.\"")[1].speaker.name)
        assertEquals("Tom", quotes("Tom said, \"I will go.\"")[0].speaker.name)
    }

    @Test fun scriptCoversEveryWordInOrder() {
        val paragraph = "He waited. 'Is anyone there?' Nothing answered, " + "and the wind went on ".repeat(20) + "all night."
        val lines = script(paragraph)
        assertTrue(lines.all { it.text.length <= Script.MAX_LENGTH })
        assertEquals(lines.map { it.chunk }.sorted(), lines.map { it.chunk })
        fun letters(s: String) = s.filter { it.isLetterOrDigit() }
        assertEquals(letters(paragraph), letters(lines.joinToString("") { it.text }))
    }

    @Test fun prosodyStaysInsideTheRequestedRanges() {
        for (strength in listOf(0f, 0.5f, 1f)) {
            fun of(emotion: Emotion) = ProsodyMapper.map(Feeling(emotion, strength))
            fun within(value: Float, low: Float, high: Float) = assertTrue("$value", value >= low - 1e-4 && value <= high + 1e-4)
            within(of(Emotion.SHOUT).pitch, 0.18f, 0.30f); within(of(Emotion.SHOUT).speed, 1.12f, 1.20f)
            within(of(Emotion.JOY).pitch, 0.10f, 0.18f); within(of(Emotion.JOY).speed, 1.05f, 1.10f)
            within(of(Emotion.TENSE).pitch, -0.08f, 0.12f); within(of(Emotion.TENSE).speed, 0.92f, 0.95f)
            within(of(Emotion.SAD).pitch, -0.15f, -0.05f); within(of(Emotion.SAD).speed, 0.88f, 0.95f)
        }
        val neutral = ProsodyMapper.map(Feeling(Emotion.NEUTRAL))
        assertEquals(1f, neutral.speedFor(1f)); assertEquals(1f, neutral.pitchFor(1f)); assertEquals(null, neutral.cue)
        assertEquals(4f, ProsodyMapper.map(Feeling(Emotion.SHOUT, 1f)).speedFor(3.9f))
    }

    @Test fun charactersKeepTheirOwnVoice() {
        val hale = Speaker("Mrs. Hale", Gender.FEMALE)
        assertEquals(VoiceCast.voiceFor(hale, 21), VoiceCast.voiceFor(hale, 21))
        assertTrue(VoiceCast.voiceFor(hale, 21) in 20..23)
        assertNotEquals(21, VoiceCast.voiceFor(hale, 21))
        assertEquals(26, VoiceCast.voiceFor(null, 26))
    }

    @Test fun lookaheadPreparesTwoBeyondTheOnePlaying() = runBlocking {
        val produced = mutableListOf<Int>()
        val ahead = mutableListOf<Int>()
        val played = mutableListOf<Int>()
        lookahead((1..6).toList(), 2, produce = { produced += it; it * 10 }) { item, output ->
            delay(20)
            ahead += produced.size - item
            played += output
        }
        assertEquals(listOf(10, 20, 30, 40, 50, 60), played)
        assertEquals(listOf(2, 2, 2, 2, 1, 0), ahead)
    }
}
