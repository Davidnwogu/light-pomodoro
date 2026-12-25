package io.github.davidnwogu.pomodoro

/** What the one screen shows, worked out from the cycle. */
data class PomodoroUiState(
    val interval: String,
    val readout: String,
    val status: String?,
    val count: String,
    /** Left to right in the bottom bar. */
    val actions: List<PomodoroAction>,
    val canReset: Boolean,
) {
    companion object {
        fun from(cycle: PomodoroCycle, nowMs: Long): PomodoroUiState {
            val breakName = if (cycle.breakIsLong) "Long break" else "Break"
            val inBreak = cycle.phase == PomodoroPhase.BREAK_RUNNING || cycle.phase == PomodoroPhase.BREAK_DONE
            return PomodoroUiState(
                interval = if (inBreak) breakName else "Focus",
                readout = TimeFormat.countdown(
                    if (cycle.phase == PomodoroPhase.READY) PomodoroDurations.FOCUS_MS
                    else cycle.remainingMs(nowMs)
                ),
                status = if (cycle.isDone) doneStatus(cycle, nowMs) else null,
                count = when (cycle.completedFocuses) {
                    0 -> "No focus intervals done today"
                    1 -> "1 focus interval done today"
                    else -> "${cycle.completedFocuses} focus intervals done today"
                },
                actions = when (cycle.phase) {
                    PomodoroPhase.READY -> listOf(PomodoroAction.START_FOCUS)
                    PomodoroPhase.FOCUS_RUNNING -> listOf(PomodoroAction.STOP)
                    PomodoroPhase.FOCUS_DONE -> listOf(
                        if (cycle.isAlerting) PomodoroAction.DISMISS else PomodoroAction.SKIP_BREAK,
                        PomodoroAction.START_BREAK,
                    )
                    PomodoroPhase.BREAK_RUNNING -> listOf(PomodoroAction.SKIP_BREAK)
                    PomodoroPhase.BREAK_DONE -> listOfNotNull(
                        PomodoroAction.DISMISS.takeIf { cycle.isAlerting },
                        PomodoroAction.START_FOCUS,
                    )
                },
                canReset = !cycle.isRunning && cycle.completedFocuses > 0,
            )
        }

        private fun doneStatus(cycle: PomodoroCycle, nowMs: Long): String {
            val done = "Done ${TimeFormat.ago(cycle.sinceDoneMs(nowMs))}"
            val longBreakNext = cycle.phase == PomodoroPhase.FOCUS_DONE && cycle.breakIsLong
            return if (longBreakNext) "$done, long break next" else done
        }
    }
}
