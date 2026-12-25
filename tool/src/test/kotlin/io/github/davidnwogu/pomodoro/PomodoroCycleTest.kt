package io.github.davidnwogu.pomodoro

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PomodoroCycleTest {
    private val t0 = 1_800_000_000_000L
    private val focus = PomodoroDurations.FOCUS_MS
    private val shortBreak = PomodoroDurations.SHORT_BREAK_MS
    private val longBreak = PomodoroDurations.LONG_BREAK_MS
    private val minute = 60_000L

    private fun focusDone(count: Int = 1) =
        PomodoroCycle(completedFocuses = count - 1).startFocus(t0).advance(t0 + focus)

    @Test
    fun `lengths are 25, 5 and 15 minutes`() {
        assertEquals(25 * minute, focus)
        assertEquals(5 * minute, shortBreak)
        assertEquals(15 * minute, longBreak)
    }

    @Test
    fun `focus ends exactly at zero and counts once`() {
        val running = PomodoroCycle().startFocus(t0)
        assertEquals(PomodoroPhase.FOCUS_RUNNING, running.advance(t0 + focus - 1).phase)

        val done = running.advance(t0 + focus)
        assertEquals(PomodoroPhase.FOCUS_DONE, done.phase)
        assertEquals(1, done.advance(t0 + focus + minute).advance(t0 + 2 * focus).completedFocuses)
    }

    @Test
    fun `only every fourth break is long`() {
        val long = (1..12).filter { focusDone(it).startBreak(t0 + focus).durationMs == longBreak }
        assertEquals(listOf(4, 8, 12), long)
    }

    @Test
    fun `a whole cycle in order`() {
        var now = t0
        var cycle = PomodoroCycle()
        val breaks = (1..5).map {
            cycle = cycle.startFocus(now)
            now += focus
            cycle = cycle.advance(now).startBreak(now)
            val length = cycle.durationMs
            now += length
            cycle = cycle.advance(now)
            assertEquals(PomodoroPhase.BREAK_DONE, cycle.phase)
            length
        }
        assertEquals(listOf(shortBreak, shortBreak, shortBreak, longBreak, shortBreak), breaks)
        assertEquals(5, cycle.completedFocuses)
    }

    @Test
    fun `skipping breaks does not move the long break`() {
        var now = t0
        var cycle = PomodoroCycle()
        repeat(4) {
            cycle = cycle.startFocus(now)
            now += focus
            cycle = cycle.advance(now)
            if (it < 3) cycle = cycle.skipBreak()
        }
        assertTrue(cycle.breakIsLong)
        assertEquals(longBreak, cycle.startBreak(now).remainingMs(now))
    }

    @Test
    fun `nothing starts by itself`() {
        val muchLater = t0 + 72 * 60 * minute
        assertEquals(PomodoroPhase.READY, PomodoroCycle().advance(muchLater).phase)
        assertEquals(PomodoroPhase.FOCUS_DONE, focusDone().advance(muchLater).phase)
        val breakDone = focusDone().startBreak(t0 + focus).advance(muchLater)
        assertEquals(PomodoroPhase.BREAK_DONE, breakDone.phase)
        assertEquals(PomodoroPhase.READY, focusDone().skipBreak().phase)
        assertEquals(PomodoroPhase.READY, focusDone().startBreak(t0 + focus).skipBreak().phase)
    }

    @Test
    fun `time spent waiting never shortens the next interval`() {
        val late = t0 + focus + 40 * minute
        val onBreak = focusDone().startBreak(late)
        assertEquals(shortBreak, onBreak.remainingMs(late))

        val later = late + 2 * 60 * minute
        assertEquals(focus, onBreak.advance(later).startFocus(later).remainingMs(later))
    }

    @Test
    fun `a stopped focus does not count and the next one is full length`() {
        val stopped = PomodoroCycle(completedFocuses = 2).startFocus(t0).stopFocus()
        assertEquals(PomodoroCycle(completedFocuses = 2), stopped)
        assertEquals(focus, stopped.startFocus(t0 + minute).remainingMs(t0 + minute))
    }

    @Test
    fun `skipping a break keeps the count`() {
        assertEquals(1, focusDone().skipBreak().completedFocuses)
        assertEquals(1, focusDone().startBreak(t0 + focus).skipBreak().completedFocuses)
    }

    @Test
    fun `an ended interval alerts until dismissed and the next one alerts again`() {
        val done = focusDone()
        assertTrue(done.isAlerting)
        assertFalse(done.dismissAlert().isAlerting)

        val breakDone = done.dismissAlert().startBreak(t0 + focus).advance(t0 + focus + shortBreak)
        assertTrue(breakDone.isAlerting)
        val focusAgain = breakDone.dismissAlert().startFocus(t0 + 2 * focus).advance(t0 + 3 * focus)
        assertTrue(focusAgain.isAlerting)
    }

    @Test
    fun `reset clears the count but never a running interval`() {
        assertEquals(PomodoroCycle(), focusDone(4).reset())
        val running = focusDone(4).startBreak(t0 + focus)
        assertEquals(running, running.reset())
    }

    @Test
    fun `actions that do not fit change nothing`() {
        val ready = PomodoroCycle()
        assertEquals(ready, ready.startBreak(t0))
        assertEquals(ready, ready.skipBreak())
        assertEquals(ready, ready.stopFocus())
        assertEquals(ready, ready.dismissAlert())

        val running = ready.startFocus(t0)
        assertEquals(running, running.startFocus(t0 + minute))
        assertEquals(running, running.startBreak(t0 + minute))
        assertEquals(running, running.skipBreak())

        assertEquals(focusDone(), focusDone().startFocus(t0 + focus))
        assertEquals(focusDone(), focusDone().stopFocus())
    }

    @Test
    fun `setting the clock back never shows more than the full length`() {
        assertEquals(focus, PomodoroCycle().startFocus(t0).remainingMs(t0 - 60 * minute))
    }
}
