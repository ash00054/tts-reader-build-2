package com.ttsreader.app.player

import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

class Audio(val samples: FloatArray, val sampleRate: Int)

/** The British neural voice. The model is loaded once and used from one thread only. */
class KokoroEngine(private val dir: File) {
    private val thread = Executors.newSingleThreadExecutor { Thread(it, "kokoro") }.asCoroutineDispatcher()
    private var tts: OfflineTts? = null
    /** Recent sentences, so resuming after a pause does not make them again. */
    private val recent = object : LinkedHashMap<String, Audio>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Audio>) = size > 6
    }

    suspend fun synthesize(text: String, speaker: Int, speed: Float): Audio = withContext(thread) {
        val key = "$speaker|$speed|$text"
        recent[key] ?: run {
            val generated = load().generate(text, speaker, speed)
            check(generated.samples.isNotEmpty() && generated.sampleRate > 0) { "The voice produced no audio" }
            Audio(generated.samples, generated.sampleRate).also { recent[key] = it }
        }
    }

    /** Checked before the native code sees them: it aborts the whole app on a bad configuration. */
    private fun load(): OfflineTts = tts ?: run {
        fun path(name: String): String {
            val file = File(dir, name)
            check(file.exists() && (file.isDirectory || file.length() > 0)) { "Voice file missing: $name" }
            return file.absolutePath
        }
        path("espeak-ng-data/phontab")
        val config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                kokoro = OfflineTtsKokoroModelConfig(
                    model = path("model.int8.onnx"),
                    voices = path("voices.bin"),
                    tokens = path("tokens.txt"),
                    dataDir = path("espeak-ng-data"),
                    lexicon = path("lexicon-gb-en.txt"),
                    // espeak's name for British English. "en-gb" is rejected and kills the process.
                    lang = "en",
                ),
                numThreads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4),
                provider = "cpu",
            ),
        )
        val created = OfflineTts(config = config)
        check(created.numSpeakers() > VoiceCast.HIGHEST_ID) { "This voice pack has no British speakers" }
        created.also { tts = it }
    }
}
