package com.ttsreader.app

import android.app.Application
import androidx.room.Room
import com.ttsreader.app.data.BRITISH_VOICE
import com.ttsreader.app.data.MIGRATION_1_2
import com.ttsreader.app.data.ReaderDatabase
import com.ttsreader.app.data.ReadingRepository
import com.ttsreader.app.data.ReadingSession
import com.ttsreader.app.data.Settings
import com.ttsreader.app.data.SettingsStore
import com.ttsreader.app.data.VoiceDownload
import com.ttsreader.app.data.VoiceInstaller
import com.ttsreader.app.player.KokoroEngine
import com.ttsreader.app.player.PlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Holds the single instances. A download or a save must outlive any one screen. */
class TtsReaderApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val http: OkHttpClient by lazy { OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build() }
    val settings by lazy { SettingsStore(this) }
    /** Loaded once at first use and then always current, for both the screen and the player. */
    val currentSettings by lazy { settings.settings.stateIn(appScope, SharingStarted.Eagerly, Settings()) }

    private val database by lazy { Room.databaseBuilder(this, ReaderDatabase::class.java, "reader.db").addMigrations(MIGRATION_1_2).build() }
    val reading by lazy { ReadingRepository(database.dao(), appScope) }

    /** The open book and the place in it. Shared by the screen and the playback service. */
    val session by lazy { ReadingSession(this) }
    val playback = MutableStateFlow(PlaybackState())

    /** Kept for the life of the process: loading the model takes seconds. */
    val kokoro by lazy { KokoroEngine(voice.dir) }

    val voice by lazy {
        VoiceInstaller(File(filesDir, "voices"), BRITISH_VOICE, appScope) {
            val response = http.newCall(Request.Builder().url(BRITISH_VOICE.url).build()).execute()
            val body = response.body
            if (!response.isSuccessful || body == null) {
                response.close()
                throw IOException("Voice download failed: HTTP ${response.code}")
            }
            VoiceDownload(body.byteStream(), body.contentLength())
        }
    }
}
