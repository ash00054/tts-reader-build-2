package com.ttsreader.app.player

import com.ttsreader.app.data.clampRate
import com.ttsreader.app.data.clampSpeed
import com.ttsreader.app.reader.Emotion
import com.ttsreader.app.reader.Feeling

enum class SoundCue { ALERT, CHIME }

/** speed multiplies the reader's speed setting; pitch is added to the pitch setting. */
data class Prosody(val speed: Float, val pitch: Float, val cue: SoundCue?) {
    fun speedFor(setting: Float): Float = clampSpeed(setting * speed)
    fun pitchFor(setting: Float): Float = clampRate(setting + pitch)
}

object ProsodyMapper {
    fun map(feeling: Feeling): Prosody {
        val s = feeling.strength.coerceIn(0f, 1f)
        fun between(low: Float, high: Float) = low + (high - low) * s
        return when (feeling.emotion) {
            Emotion.NEUTRAL -> Prosody(1f, 0f, null)
            Emotion.SHOUT -> Prosody(between(1.12f, 1.20f), between(0.18f, 0.30f), SoundCue.ALERT)
            Emotion.JOY -> Prosody(between(1.05f, 1.10f), between(0.10f, 0.18f), SoundCue.CHIME)
            // Strength 0 is a whisper (lower), 1 is nervous (higher).
            Emotion.TENSE -> Prosody(between(0.92f, 0.95f), between(-0.08f, 0.12f), null)
            Emotion.SAD -> Prosody(between(0.95f, 0.88f), between(-0.05f, -0.15f), null)
        }
    }
}
