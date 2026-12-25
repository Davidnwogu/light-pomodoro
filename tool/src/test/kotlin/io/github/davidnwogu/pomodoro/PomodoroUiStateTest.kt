package io.github.davidnwogu.pomodoro

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PomodoroUiStateTest {
    private val t0 = 1_800_000_000_000L
    private val focus = PomodoroDurations.FOCUS_MS
    private val ready = PomodoroCycle()
    private val focusRunning = ready.startFocus(t0)
    private val focusDone = focusRunning.advance(t0 + focus)
    private val breakRunning = focusDone.startBreak(t0 + focus)
    private val breakDone = breakRunning.advance(t0 + 2 * focus)

    private fun ui(cycle: PomodoroCycle, now: Long = t0 + focus) = PomodoroUiState.from(cycle, now)

    @Test
    fun `each state offers the actions that fit`() {
        assertEquals(listOf(PomodoroAction.START_FOCUS), ui(ready).actions)
        assertEquals(listOf(PomodoroAction.STOP), ui(focusRunning).actions)
        assertEquals(listOf(PomodoroAction.DISMISS, PomodoroAction.START_BREAK), ui(focusDone).actions)
        assertEquals(
            listOf(PomodoroAction.SKIP_BREAK, PomodoroAction.START_BREAK),
            ui(focusDone.dismissAlert()).actions,
        )
        assertEquals(listOf(PomodoroAction.SKIP_BREAK), ui(breakRunning).actions)
        assertEquals(listOf(PomodoroAction.DISMISS, PomodoroAction.START_FOCUS), ui(breakDone).actions)
        assertEquals(listOf(PomodoroAction.START_FOCUS), ui(breakDone.dismissAlert()).actions)
    }

    @Test
    fun `names, readout and count`() {
        assertEquals("Focus", ui(ready).interval)
        assertEquals("25:00", ui(ready).readout)
        assertEquals("No focus intervals done today", ui(ready).count)
        assertEquals("15:00", ui(focusRunning, t0 + 10 * 60_000).readout)
        assertEquals("Done just now", ui(focusDone).status)
        assertEquals("Done just now, long break next", ui(focusDone.copy(completedFocuses = 4)).status)
        assertEquals("1 focus interval done today", ui(focusDone).count)
        assertEquals("Break", ui(breakRunning).interval)
        assertEquals("Long break", ui(breakRunning.copy(completedFocuses = 4)).interval)
        assertEquals("4 focus intervals done today", ui(breakRunning.copy(completedFocuses = 4)).count)
    }

    @Test
    fun `reset only when there is a count and nothing runs`() {
        assertFalse(ui(ready).canReset)
        assertTrue(ui(ready.copy(completedFocuses = 1)).canReset)
        assertFalse(ui(focusRunning.copy(completedFocuses = 1)).canReset)
        assertTrue(ui(focusDone).canReset)
        assertFalse(ui(breakRunning).canReset)
    }
}
