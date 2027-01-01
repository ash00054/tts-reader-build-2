package com.ttsreader.app.player

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.ttsreader.app.R

/** Short effects played beside the speech. play() returns at once and never holds up the queue. */
class SoundCuePlayer(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        )
        .build()
    private val alert = pool.load(context, R.raw.alert, 1)
    private val chime = pool.load(context, R.raw.chime, 1)

    /** A cue that has not finished loading is simply skipped. */
    fun play(cue: SoundCue) {
        val sound = when (cue) {
            SoundCue.ALERT -> alert
            SoundCue.CHIME -> chime
        }
        pool.play(sound, 0.35f, 0.35f, 1, 0, 1f)
    }

    fun release() = pool.release()
}
