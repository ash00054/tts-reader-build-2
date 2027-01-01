package com.ttsreader.app.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import com.ttsreader.app.TtsReaderApp
import com.ttsreader.app.data.Settings
import com.ttsreader.app.data.SourceKind
import com.ttsreader.app.player.PlaybackService
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** The screen's view of the app-wide session and player. */
class ReaderViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TtsReaderApp
    private val session = app.session

    val settings: StateFlow<Settings> = app.currentSettings
    val state = session.state
    val playback: StateFlow<com.ttsreader.app.player.PlaybackState> = app.playback
    val voiceState = app.voice.state

    fun openUrl(input: String) = session.openUrl(input)
    fun openEpub(uri: Uri) = session.openEpub(uri)
    fun retryLast() = session.retryLast()
    fun select(chunk: Int) = session.select(chunk)
    fun step(delta: Int) = session.step(delta)
    fun savePosition() = session.savePosition()
    fun nextChapter() = session.moveChapter(1)
    fun previousChapter() = session.moveChapter(-1)
    fun selectTab(id: Long) = session.selectTab(id)
    fun newTab() = session.newTab()
    fun switchMode(mode: SourceKind) = session.switchMode(mode)
    val preloadReady = session.preloadReady
    fun closeTab(id: Long) = session.closeTab(id)
    fun scrollOf(id: Long) = session.scrollOf(id)
    fun rememberScroll(id: Long, index: Int, offset: Int) = session.rememberScroll(id, index, offset)

    fun play() {
        app.startForegroundService(Intent(app, PlaybackService::class.java).setAction(PlaybackService.PLAY))
    }

    fun pause() = command(PlaybackService.PAUSE)
    fun stop() = command(PlaybackService.STOP)

    private fun command(action: String) {
        if (app.playback.value.active) {
            app.startService(Intent(app, PlaybackService::class.java).setAction(action))
        }
    }

    fun updateSettings(change: (Settings) -> Settings) {
        app.appScope.launch { app.settings.update(change) }
    }

    fun downloadVoice() {
        app.voice.start()
    }
}
