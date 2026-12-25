package io.github.davidnwogu.pomodoro

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Restoring from saved timestamps, against a real DataStore file. */
class PomodoroTimerTest {
    private val minute = 60_000L
    private var now = 1_800_000_000_000L
    private val dir = File.createTempFile("pomodoro", "").apply { delete(); mkdirs() }
    private val file = File(dir, "state.preferences_pb")
    private val alarm = FakeAlarm()
    private var process = Job()
    private var store = openStore()
    private var timer = PomodoroTimer(store, alarm) { now }

    private class FakeAlarm : IntervalAlarm {
        var at: Long? = null
        var title: String? = null
        var accepts = true
        var cancels = 0
        override fun schedule(atMs: Long, title: String, text: String): Boolean {
            if (!accepts) return false
            at = atMs
            this.title = title
            return true
        }
        override fun cancel() {
            at = null
            cancels++
        }
    }

    private fun dataStore() = PreferenceDataStoreFactory.create(
        scope = CoroutineScope(Dispatchers.IO + process),
    ) { file }

    private fun openStore() = DataStoreCycleStore(dataStore())

    /** Everything in memory is gone; only the file and the system's alarm are left. */
    private suspend fun killProcess() {
        process.cancelAndJoin()
        process = Job()
        store = openStore()
        timer = PomodoroTimer(store, alarm) { now }
    }

    @AfterTest
    fun cleanUp() = runBlocking {
        process.cancelAndJoin()
        dir.deleteRecursively()
        Unit
    }

    @Test
    fun `first run is ready with nothing done`() = runBlocking {
        assertEquals(PomodoroCycle(), timer.resume())
        assertNull(alarm.at)
    }

    @Test
    fun `a running focus survives the process dying`() = runBlocking {
        val started = timer.perform(PomodoroAction.START_FOCUS)
        now += 10 * minute
        killProcess()

        val restored = timer.resume()
        assertEquals(started, restored)
        assertEquals(15 * minute, restored.remainingMs(now))
        assertEquals(started.endsAtMs, alarm.at)
    }

    @Test
    fun `a focus that ended while the process was dead counts exactly once`() = runBlocking {
        timer.perform(PomodoroAction.START_FOCUS)
        now += 65 * minute
        repeat(3) {
            killProcess()
            val restored = timer.resume()
            assertEquals(PomodoroPhase.FOCUS_DONE, restored.phase)
            assertEquals(1, restored.completedFocuses)
            assertEquals(40 * minute, restored.sinceDoneMs(now))
            assertTrue(restored.isAlerting)
        }
    }

    @Test
    fun `a dismissed alert stays dismissed after the process dies`() = runBlocking {
        timer.perform(PomodoroAction.START_FOCUS)
        now += 25 * minute
        timer.perform(PomodoroAction.DISMISS)
        killProcess()

        val restored = timer.resume()
        assertEquals(PomodoroPhase.FOCUS_DONE, restored.phase)
        assertFalse(restored.isAlerting)
    }

    @Test
    fun `the long break survives the process dying`() = runBlocking {
        repeat(4) {
            timer.perform(PomodoroAction.START_FOCUS)
            now += 25 * minute
            if (it < 3) timer.perform(PomodoroAction.SKIP_BREAK)
        }
        killProcess()
        timer.perform(PomodoroAction.START_BREAK)
        killProcess()

        val restored = timer.resume()
        assertEquals(PomodoroPhase.BREAK_RUNNING, restored.phase)
        assertTrue(restored.breakIsLong)
        assertEquals(15 * minute, restored.remainingMs(now))
    }

    @Test
    fun `the alarm follows the interval`() = runBlocking {
        timer.perform(PomodoroAction.START_FOCUS)
        assertEquals(now + 25 * minute, alarm.at)
        assertEquals("Focus done", alarm.title)
        timer.perform(PomodoroAction.STOP)
        assertNull(alarm.at)

        timer.perform(PomodoroAction.START_FOCUS)
        now += 25 * minute
        timer.perform(PomodoroAction.START_BREAK)
        assertEquals(now + 5 * minute, alarm.at)
        assertEquals("Break done", alarm.title)
        timer.perform(PomodoroAction.SKIP_BREAK)
        assertNull(alarm.at)
    }

    @Test
    fun `dismissing cancels the alert that is showing`() = runBlocking {
        timer.perform(PomodoroAction.START_FOCUS)
        now += 25 * minute
        val before = alarm.cancels
        timer.perform(PomodoroAction.DISMISS)
        assertEquals(before + 1, alarm.cancels)
    }

    @Test
    fun `an action that does not fit leaves the alarm alone`() = runBlocking {
        val started = timer.perform(PomodoroAction.START_FOCUS)
        timer.perform(PomodoroAction.START_FOCUS)
        timer.perform(PomodoroAction.RESET)
        assertEquals(started.endsAtMs, alarm.at)
    }

    @Test
    fun `coming back repairs an alarm lost between saving and scheduling`() = runBlocking {
        val started = timer.perform(PomodoroAction.START_FOCUS)
        alarm.at = null
        killProcess()
        timer.resume()
        assertEquals(started.endsAtMs, alarm.at)
    }

    @Test
    fun `coming back clears an alert left over from a dismissal that was cut short`() = runBlocking {
        timer.perform(PomodoroAction.START_FOCUS)
        now += 25 * minute
        store.save(timer.current().dismissAlert())
        killProcess()
        timer.resume()
        assertNull(alarm.at)
    }

    @Test
    fun `coming back leaves an alert the user has not dealt with`() = runBlocking {
        timer.perform(PomodoroAction.START_FOCUS)
        now += 25 * minute
        val before = alarm.cancels
        timer.resume()
        assertEquals(before, alarm.cancels)
    }

    @Test
    fun `a refused alarm is reported and the interval still runs`() = runBlocking {
        alarm.accepts = false
        assertEquals(PomodoroPhase.FOCUS_RUNNING, timer.perform(PomodoroAction.START_FOCUS).phase)
        assertTrue(timer.alarmRefused)
    }

    @Test
    fun `stop pressed after zero keeps the finished focus`() = runBlocking {
        timer.perform(PomodoroAction.START_FOCUS)
        now += 25 * minute + 1
        val late = timer.perform(PomodoroAction.STOP)
        assertEquals(PomodoroPhase.FOCUS_DONE, late.phase)
        assertEquals(1, late.completedFocuses)
    }

    @Test
    fun `an unreadable phase keeps the count`() = runBlocking {
        store.save(PomodoroCycle(completedFocuses = 3).startFocus(now))
        process.cancelAndJoin()
        process = Job()
        val raw = dataStore()
        raw.edit { it[stringPreferencesKey("phase")] = "NOT_A_PHASE" }
        assertEquals(PomodoroCycle(completedFocuses = 3), DataStoreCycleStore(raw).load())
    }
}
