package com.ttsreader.app.player

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The phone's own speech engine: used before the British voice is installed, or if it fails. */
class SystemVoice(context: Context) {
    private val ready = CompletableDeferred<Boolean>()
    private val engine = TextToSpeech(context.applicationContext) { ready.complete(it == TextToSpeech.SUCCESS) }
    private var count = 0

    suspend fun speak(text: String, speed: Float, pitch: Float) {
        check(ready.await()) { "This phone has no speech engine. Get the British voice." }
        engine.setLanguage(Locale.UK)
        engine.setSpeechRate(speed)
        engine.setPitch(pitch)
        val id = "u${count++}"
        suspendCancellableCoroutine<Unit> { continuation ->
            fun finish(error: String?) {
                if (!continuation.isActive) return
                if (error == null) continuation.resume(Unit)
                else continuation.resumeWithException(IllegalStateException(error))
            }
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    if (utteranceId == id) finish(null)
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (utteranceId == id) finish("The phone's voice could not speak")
                }
                override fun onError(utteranceId: String?, errorCode: Int) {
                    if (utteranceId == id) finish("The phone's voice could not speak ($errorCode)")
                }
            })
            continuation.invokeOnCancellation { engine.stop() }
            if (engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) {
                finish("The phone's voice could not speak")
            }
        }
    }

    fun shutdown() = engine.shutdown()
}
