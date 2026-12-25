package io.github.davidnwogu.pomodoro

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class PomodoroOption(internal val key: String, val default: Boolean) {
    /** SKIP BREAK starts the next focus straight away instead of waiting for START FOCUS. */
    START_AFTER_SKIP("start_after_skip", default = false),
    ALERT_VIBRATION("alert_vibration", default = true),
    ALERT_SOUND("alert_sound", default = false),

    /** The tick on touching a button. LightOS's own haptics setting still has to be on. */
    HAPTIC_FEEDBACK("haptic_feedback", default = true),
}

data class PomodoroSettings(private val changed: Map<PomodoroOption, Boolean> = emptyMap()) {
    operator fun get(option: PomodoroOption): Boolean = changed[option] ?: option.default
}

class SettingsStore(private val dataStore: DataStore<Preferences>) {
    val settings: Flow<PomodoroSettings> = dataStore.data.map { saved ->
        PomodoroSettings(
            PomodoroOption.entries.mapNotNull { option ->
                saved[booleanPreferencesKey(option.key)]?.let { option to it }
            }.toMap()
        )
    }

    suspend fun current(): PomodoroSettings = settings.first()

    /** Read and written in one edit, so quick taps can't undo each other. */
    suspend fun toggle(option: PomodoroOption) {
        val key = booleanPreferencesKey(option.key)
        dataStore.edit { it[key] = !(it[key] ?: option.default) }
    }
}
