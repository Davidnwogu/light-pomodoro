package io.github.davidnwogu.pomodoro

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first

interface CycleStore {
    suspend fun load(): PomodoroCycle
    suspend fun save(cycle: PomodoroCycle)
}

class DataStoreCycleStore(private val dataStore: DataStore<Preferences>) : CycleStore {

    override suspend fun load(): PomodoroCycle {
        val saved = dataStore.data.first()
        val completed = (saved[COMPLETED] ?: 0).coerceAtLeast(0)
        val lastFocusAt = saved[LAST_FOCUS_AT] ?: 0L
        val phase = PomodoroPhase.entries.find { it.name == saved[PHASE] }
        val duration = saved[DURATION] ?: 0L
        // Unreadable interval: keep the count, drop the interval.
        if (phase == null || (phase != PomodoroPhase.READY && duration <= 0L)) {
            return PomodoroCycle(completedFocuses = completed, lastFocusAtMs = lastFocusAt)
        }
        return PomodoroCycle(
            phase = phase,
            startedAtMs = saved[STARTED_AT] ?: 0L,
            durationMs = duration,
            completedFocuses = completed,
            lastFocusAtMs = lastFocusAt,
            alertDismissed = saved[ALERT_DISMISSED] ?: false,
        )
    }

    // One edit, so an interval is never half saved.
    override suspend fun save(cycle: PomodoroCycle) {
        dataStore.edit {
            it[PHASE] = cycle.phase.name
            it[STARTED_AT] = cycle.startedAtMs
            it[DURATION] = cycle.durationMs
            it[COMPLETED] = cycle.completedFocuses
            it[LAST_FOCUS_AT] = cycle.lastFocusAtMs
            it[ALERT_DISMISSED] = cycle.alertDismissed
        }
    }

    private companion object {
        val PHASE = stringPreferencesKey("phase")
        val STARTED_AT = longPreferencesKey("started_at_ms")
        val DURATION = longPreferencesKey("duration_ms")
        val COMPLETED = intPreferencesKey("completed_focuses")
        val LAST_FOCUS_AT = longPreferencesKey("last_focus_at_ms")
        val ALERT_DISMISSED = booleanPreferencesKey("alert_dismissed")
    }
}
