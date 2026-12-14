package com.joao.lume.data.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Persists all [LumeSettings] reliably across app restarts.
 * Uses Kotlinx Serialization JSON stored in private SharedPreferences.
 */
class LumePreferencesRepository(context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<LumeSettings> = _settings.asStateFlow()

    fun update(transform: (LumeSettings) -> LumeSettings) {
        _settings.update { current ->
            val updated = transform(current)
            persist(updated)
            updated
        }
    }

    fun replace(newSettings: LumeSettings) {
        _settings.value = newSettings
        persist(newSettings)
    }

    fun resetPrivacySettings() {
        update {
            it.copy(
                savePlaybackHistory = true,
                saveRecentSearches = true
            )
        }
    }

    fun resetToDefaults() {
        update { current ->
            LumeSettings(
                lastPlayedTrackId = current.lastPlayedTrackId,
                lastPlayedPositionMs = current.lastPlayedPositionMs
            )
        }
    }

    fun saveLastPlaybackPosition(trackId: String?, positionMs: Long) {
        if (!_settings.value.resumeLastPlayback) return
        update {
            it.copy(
                lastPlayedTrackId = trackId,
                lastPlayedPositionMs = positionMs.coerceAtLeast(0L)
            )
        }
    }

    private fun loadSettings(): LumeSettings {
        val raw = prefs.getString(KEY_SETTINGS_JSON, null) ?: return LumeSettings()
        return try {
            json.decodeFromString<LumeSettings>(raw)
        } catch (_: Throwable) {
            LumeSettings()
        }
    }

    private fun persist(settings: LumeSettings) {
        try {
            val encoded = json.encodeToString(settings)
            prefs.edit().putString(KEY_SETTINGS_JSON, encoded).apply()
        } catch (_: Throwable) {
            // Keep in-memory state consistent
        }
    }

    companion object {
        private const val PREFS_NAME = "lume_settings_v2"
        private const val KEY_SETTINGS_JSON = "settings_json"
    }
}
