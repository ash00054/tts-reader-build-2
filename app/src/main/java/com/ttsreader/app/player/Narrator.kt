package com.ttsreader.app.player

import com.ttsreader.app.TtsReaderApp
import com.ttsreader.app.data.MAX_SPEED
import com.ttsreader.app.data.MAX_SYNTHESIS_SPEED
import com.ttsreader.app.data.MIN_RATE
import com.ttsreader.app.data.Settings
import com.ttsreader.app.data.VoiceState
import com.ttsreader.app.reader.Emotion
import com.ttsreader.app.reader.Script
import com.ttsreader.app.reader.Utterance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

data class PlaybackState(
    val active: Boolean = false,
    val playing: Boolean = false,
    val preparing: Boolean = false,
    val label: String = "",
    val message: String? = null,
)

/** Reads from the current sentence to the end of the chapter, or of the book with auto-next on. Runs until cancelled. */
class Narrator(
    private val app: TtsReaderApp,
    private val settings: StateFlow<Settings>,
    private val kokoro: KokoroEngine,
    private val system: SystemVoice,
    private val cues: SoundCuePlayer,
) {
    /** madeAt is the speed the audio was synthesised at; null audio means "use the phone's voice". */
    private class Clip(val audio: Audio?, val madeAt: Float)

    /** Where the loop believes the reader is. Anything else means the user moved. */
    var position: Pair<Int, Int>? = null
        private set
    var advancing = false
        private set

    /** Forget the old position, so changes are ignored until the new run has read the session. */
    fun reset() {
        position = null
    }

    suspend fun run() {
        val session = app.session
        session.awaitLoad()
        while (true) {
            val start = session.state.value
            if (start.chunks.isEmpty()) return
            position = start.chapter to start.current
            app.playback.update { it.copy(preparing = true) }
            val script = withContext(Dispatchers.Default) { Script.build(start.paragraphs, start.chunks) }
            lookahead(script.filter { it.chunk >= start.current }, AHEAD, ::prepare) { line, clip ->
                position = start.chapter to line.chunk
                session.select(line.chunk)
                play(line, clip)
            }
            if (!settings.value.autoNext) return
            advancing = true
            try {
                if (!session.advanceChapter()) return
            } finally {
                advancing = false
            }
        }
    }

    private suspend fun prepare(line: Utterance): Clip {
        val now = settings.value
        val speed = ProsodyMapper.map(line.feeling).speedFor(now.speed)
        if (now.phoneVoice || app.voice.state.value != VoiceState.Installed) return Clip(null, speed)
        return try {
            val made = speed.coerceAtMost(MAX_SYNTHESIS_SPEED)
            Clip(kokoro.synthesize(line.text, VoiceCast.voiceFor(line.speaker, now.narratorVoice), made), made)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fellBack(e)
            Clip(null, speed)
        } catch (e: UnsatisfiedLinkError) {
            fellBack(e)
            Clip(null, speed)
        } catch (e: OutOfMemoryError) {
            fellBack(e)
            Clip(null, speed)
        }
    }

    private fun fellBack(cause: Throwable) {
        app.playback.update { it.copy(message = "British voice failed, using the phone's voice: ${cause.message}") }
    }

    private suspend fun play(line: Utterance, clip: Clip) {
        val prosody = ProsodyMapper.map(line.feeling)
        val who = line.speaker?.name ?: "Narrator"
        val mood = if (line.feeling.emotion == Emotion.NEUTRAL) "" else " · ${line.feeling.emotion.name.lowercase()}"
        app.playback.update { it.copy(preparing = false, label = who + mood) }
        if (settings.value.soundEffects) prosody.cue?.let(cues::play)

        val audio = clip.audio
        if (audio == null) {
            val now = settings.value
            system.speak(line.text, prosody.speedFor(now.speed), prosody.pitchFor(now.pitch))
        } else {
            PcmPlayer.play(audio) {
                val now = settings.value
                // The audio already carries madeAt; only the difference is applied while playing.
                (prosody.speedFor(now.speed) / clip.madeAt).coerceIn(MIN_RATE / MAX_SYNTHESIS_SPEED, MAX_SPEED) to prosody.pitchFor(now.pitch)
            }
        }
        app.playback.update { it.copy(preparing = true) } // until the next one starts
    }

    private companion object {
        const val AHEAD = 2
    }
}
