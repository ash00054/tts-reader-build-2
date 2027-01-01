package com.ttsreader.app.player

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Plays one piece of audio. Speed and pitch are re-read while it plays, so sliders act at once. */
object PcmPlayer {
    suspend fun play(audio: Audio, rates: () -> Pair<Float, Float>) = withContext(Dispatchers.IO) {
        val minimum = AudioTrack.getMinBufferSize(
            audio.sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT
        )
        check(minimum > 0) { "This phone cannot play ${audio.sampleRate} Hz audio" }
        val bufferBytes = maxOf(minimum * 4, audio.sampleRate * 4) // room for 4x playback
        // Trailing silence: fills the buffer so short words start, and leaves a breath between pieces.
        val padded = audio.samples.copyOf(audio.samples.size + maxOf(bufferBytes / 4, audio.sampleRate / 4))
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(audio.sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            )
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        try {
            var applied: Pair<Float, Float>? = null
            fun apply() {
                val next = rates()
                if (next != applied) {
                    track.playbackParams = PlaybackParams().allowDefaults().setSpeed(next.first).setPitch(next.second)
                    applied = next
                }
            }
            apply()
            track.play()
            var written = 0
            var stalled = 0
            var lastHead = -1
            while (track.playbackHeadPosition < audio.samples.size) {
                ensureActive()
                apply()
                if (written < padded.size) {
                    val count = track.write(padded, written, padded.size - written, AudioTrack.WRITE_NON_BLOCKING)
                    check(count >= 0) { "Audio output failed ($count)" }
                    written += count
                }
                delay(20)
                val head = track.playbackHeadPosition
                stalled = if (head == lastHead) stalled + 1 else 0
                lastHead = head
                check(stalled < 150) { "Audio output stopped responding" }
            }
        } finally {
            track.pause()
            track.flush()
            track.release()
        }
    }
}
