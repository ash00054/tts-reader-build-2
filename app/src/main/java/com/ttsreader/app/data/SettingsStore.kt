package com.ttsreader.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.preferences by preferencesDataStore(name = "settings")

class SettingsStore(context: Context) {
    private val store = context.applicationContext.preferences

    private object Keys {
        val speed = floatPreferencesKey("speed")
        val pitch = floatPreferencesKey("pitch")
        val resume = booleanPreferencesKey("resume_last")
        val palette = stringPreferencesKey("palette")
        val dark = booleanPreferencesKey("dark_mode")
        val sfx = booleanPreferencesKey("sound_effects")
        val ads = booleanPreferencesKey("block_ads")
        val popups = booleanPreferencesKey("block_popups")
        val images = booleanPreferencesKey("load_images")
        val narrator = intPreferencesKey("narrator_voice")
        val phoneVoice = booleanPreferencesKey("phone_voice")
        val lockTaps = booleanPreferencesKey("lock_earbud_taps")
        val autoNext = booleanPreferencesKey("auto_next")
        val autoPrevious = booleanPreferencesKey("auto_previous")
        val fallback = booleanPreferencesKey("chapter_fallback")
        val preload = intPreferencesKey("preload_chapters")
        val darkStyle = stringPreferencesKey("dark_style")
        val activeTab = longPreferencesKey("active_tab")
    }

    private val data: Flow<Preferences> =
        store.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    val settings: Flow<Settings> = data.map { read(it) }

    suspend fun activeTab(): Long = data.first()[Keys.activeTab] ?: 1L

    suspend fun setActiveTab(id: Long) {
        store.edit { it[Keys.activeTab] = id }
    }

    suspend fun update(change: (Settings) -> Settings) {
        store.edit { prefs ->
            val next = change(read(prefs))
            prefs[Keys.speed] = clampSpeed(next.speed)
            prefs[Keys.pitch] = clampRate(next.pitch)
            prefs[Keys.resume] = next.resumeLast
            prefs[Keys.palette] = next.palette.name
            prefs[Keys.dark] = next.darkMode
            prefs[Keys.darkStyle] = next.darkStyle.name
            prefs[Keys.sfx] = next.soundEffects
            prefs[Keys.ads] = next.blockAds
            prefs[Keys.popups] = next.blockPopups
            prefs[Keys.images] = next.loadImages
            prefs[Keys.narrator] = next.narratorVoice
            prefs[Keys.phoneVoice] = next.phoneVoice
            prefs[Keys.lockTaps] = next.lockEarbudTaps
            prefs[Keys.autoNext] = next.autoNext
            prefs[Keys.autoPrevious] = next.autoPrevious
            prefs[Keys.fallback] = next.chapterFallback
            prefs[Keys.preload] = next.preloadChapters.coerceIn(0, MAX_PRELOAD)
        }
    }

    private fun read(prefs: Preferences): Settings {
        val d = Settings()
        return Settings(
            speed = clampSpeed(prefs[Keys.speed] ?: d.speed),
            pitch = clampRate(prefs[Keys.pitch] ?: d.pitch),
            resumeLast = prefs[Keys.resume] ?: d.resumeLast,
            palette = Palette.entries.firstOrNull { it.name == prefs[Keys.palette] } ?: d.palette,
            darkMode = prefs[Keys.dark] ?: d.darkMode,
            darkStyle = DarkStyle.entries.firstOrNull { it.name == prefs[Keys.darkStyle] } ?: d.darkStyle,
            soundEffects = prefs[Keys.sfx] ?: d.soundEffects,
            blockAds = prefs[Keys.ads] ?: d.blockAds,
            blockPopups = prefs[Keys.popups] ?: d.blockPopups,
            loadImages = prefs[Keys.images] ?: d.loadImages,
            narratorVoice = prefs[Keys.narrator] ?: d.narratorVoice,
            phoneVoice = prefs[Keys.phoneVoice] ?: d.phoneVoice,
            lockEarbudTaps = prefs[Keys.lockTaps] ?: d.lockEarbudTaps,
            autoNext = prefs[Keys.autoNext] ?: d.autoNext,
            autoPrevious = prefs[Keys.autoPrevious] ?: d.autoPrevious,
            chapterFallback = prefs[Keys.fallback] ?: d.chapterFallback,
            preloadChapters = (prefs[Keys.preload] ?: d.preloadChapters).coerceIn(0, MAX_PRELOAD),
        )
    }
}
