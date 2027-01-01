package com.ttsreader.app.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState as MediaPlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.view.KeyEvent
import com.ttsreader.app.MainActivity
import com.ttsreader.app.R
import com.ttsreader.app.TtsReaderApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Keeps speech going with the screen off, and answers the notification and headset buttons. */
class PlaybackService : Service() {
    private val app get() = application as TtsReaderApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var media: MediaSession
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var audioManager: AudioManager
    private lateinit var focus: AudioFocusRequest
    private lateinit var system: SystemVoice
    private lateinit var cues: SoundCuePlayer
    private lateinit var narrator: Narrator
    private var job: Job? = null
    private var resumeOnFocus = false

    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = pause() // headphones pulled out
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        system = SystemVoice(this)
        cues = SoundCuePlayer(this)
        narrator = Narrator(app, app.currentSettings, app.kokoro, system, cues)

        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ttsreader:playback")
            .apply { setReferenceCounted(false) }

        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener { change ->
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS -> pause()
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> if (job?.isActive == true) {
                        pause(resumeLater = true)
                    }
                    AudioManager.AUDIOFOCUS_GAIN -> if (resumeOnFocus) play()
                }
            }
            .build()

        media = MediaSession(this, "TtsReader")
        media.setCallback(object : MediaSession.Callback() {
            // Hardware buttons only: the notification and on-screen buttons never come through here.
            override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                @Suppress("DEPRECATION")
                val key = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT)
                if (app.currentSettings.value.lockEarbudTaps && key?.keyCode in PLAY_PAUSE_KEYS) return true
                return super.onMediaButtonEvent(mediaButtonIntent)
            }
            override fun onPlay() = play()
            override fun onPause() = pause()
            override fun onStop() = shutDown()
            override fun onSkipToNext() = skip(1)
            override fun onSkipToPrevious() = skip(-1)
        })
        media.isActive = true

        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(
            NotificationChannel(CHANNEL, "Reading aloud", NotificationManager.IMPORTANCE_LOW)
        )

        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(noisy, filter, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(noisy, filter)

        app.session.beforeTabSwitch = { if (job?.isActive == true || resumeOnFocus) pause() }

        // A tap on another sentence, chapter or book while playing restarts from there.
        scope.launch {
            var book = app.session.state.value.book
            app.session.state.map { Triple(it.book, it.chapter, it.current) }.collect { (next, chapter, chunk) ->
                val changedBook = next !== book
                book = next
                if (job?.isActive != true || narrator.advancing || narrator.position == null) return@collect
                if (changedBook || narrator.position != (chapter to chunk)) startReading()
            }
        }
        // The partial wake lock times out by itself; renew it for as long as speech is running.
        scope.launch {
            while (isActive) {
                if (job?.isActive == true) wakeLock.acquire(WAKE_MILLIS)
                delay(WAKE_MILLIS / 2)
            }
        }
        app.playback.update { it.copy(active = true) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        enterForeground() // required promptly after every startForegroundService
        when (intent?.action) {
            PLAY -> play()
            PAUSE -> pause()
            NEXT -> skip(1)
            PREVIOUS -> skip(-1)
            STOP -> shutDown()
            else -> shutDown()
        }
        return START_NOT_STICKY
    }

    private fun play() {
        resumeOnFocus = false
        if (job?.isActive == true) return
        if (audioManager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            app.playback.update { it.copy(message = "Another app is holding the audio") }
            publish()
            return
        }
        app.playback.update { it.copy(message = null) }
        startReading()
    }

    private fun startReading() {
        val previous = job
        wakeLock.acquire(WAKE_MILLIS)
        val next = scope.launch(start = CoroutineStart.LAZY) {
            previous?.cancelAndJoin()
            try {
                narrator.run()
                finished()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                app.playback.update { it.copy(message = e.message ?: "Playback failed") }
                finished()
            }
        }
        narrator.reset()
        job = next
        app.playback.update { it.copy(playing = true, preparing = true) }
        publish()
        next.start()
    }

    /** The loop ended on its own: end of book, or an error. */
    private fun finished() {
        job = null
        releaseAudio()
        app.playback.update { it.copy(playing = false, preparing = false) }
        publish()
    }

    /** resumeLater keeps our claim on the audio, so Android tells us when a call or alert has ended. */
    private fun pause(resumeLater: Boolean = false) {
        resumeOnFocus = resumeLater
        job?.cancel()
        releaseAudio()
        app.session.savePosition()
        app.playback.update { it.copy(playing = false, preparing = false) }
        publish()
    }

    private fun releaseAudio() {
        if (wakeLock.isHeld) wakeLock.release()
        if (!resumeOnFocus) audioManager.abandonAudioFocusRequest(focus)
    }

    private fun skip(step: Int) {
        app.session.step(step)
    }

    private fun shutDown() {
        pause()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        app.session.beforeTabSwitch = null
        app.session.savePosition()
        scope.cancel()
        if (wakeLock.isHeld) wakeLock.release()
        audioManager.abandonAudioFocusRequest(focus)
        unregisterReceiver(noisy)
        media.release()
        system.shutdown()
        cues.release()
        app.playback.value = PlaybackState()
        super.onDestroy()
    }

    // ---- Notification and media session ---------------------------------------------------------

    private fun publish() {
        val playing = app.playback.value.playing
        media.setPlaybackState(
            MediaPlaybackState.Builder()
                .setActions(
                    MediaPlaybackState.ACTION_PLAY or MediaPlaybackState.ACTION_PAUSE or
                        MediaPlaybackState.ACTION_PLAY_PAUSE or MediaPlaybackState.ACTION_STOP or
                        MediaPlaybackState.ACTION_SKIP_TO_NEXT or MediaPlaybackState.ACTION_SKIP_TO_PREVIOUS
                )
                .setState(
                    if (playing) MediaPlaybackState.STATE_PLAYING else MediaPlaybackState.STATE_PAUSED,
                    MediaPlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f
                )
                .build()
        )
        media.setMetadata(
            MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title()).build()
        )
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIFICATION_ID, notification())
    }

    private fun title() = app.session.state.value.tab?.title ?: getString(R.string.app_name)

    private fun enterForeground() {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification())
        }
    }

    private fun notification(): Notification {
        val playing = app.playback.value.playing
        fun action(icon: Int, label: String, command: String) = Notification.Action.Builder(
            Icon.createWithResource(this, icon), label,
            PendingIntent.getService(
                this, command.hashCode(), Intent(this, PlaybackService::class.java).setAction(command),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        ).build()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title())
            .setContentText(if (playing) "Reading aloud" else "Paused")
            .setContentIntent(open)
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(action(android.R.drawable.ic_media_previous, "Previous", PREVIOUS))
            .addAction(
                if (playing) action(android.R.drawable.ic_media_pause, "Pause", PAUSE)
                else action(android.R.drawable.ic_media_play, "Play", PLAY)
            )
            .addAction(action(android.R.drawable.ic_media_next, "Next", NEXT))
            .addAction(action(android.R.drawable.ic_menu_close_clear_cancel, "Stop", STOP))
            .setStyle(Notification.MediaStyle().setMediaSession(media.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    companion object {
        const val PLAY = "com.ttsreader.app.PLAY"
        const val PAUSE = "com.ttsreader.app.PAUSE"
        const val STOP = "com.ttsreader.app.STOP"
        private val PLAY_PAUSE_KEYS = setOf(
            KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP,
        )
        private const val NEXT = "com.ttsreader.app.NEXT"
        private const val PREVIOUS = "com.ttsreader.app.PREVIOUS"
        private const val CHANNEL = "playback"
        private const val NOTIFICATION_ID = 1
        private const val WAKE_MILLIS = 10 * 60 * 1000L
    }
}
