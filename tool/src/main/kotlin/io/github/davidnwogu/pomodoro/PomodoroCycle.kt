package io.github.davidnwogu.pomodoro

import java.time.Instant
import java.time.ZoneId

object PomodoroDurations {
    const val FOCUS_MS = 25 * 60 * 1000L
    const val SHORT_BREAK_MS = 5 * 60 * 1000L
    const val LONG_BREAK_MS = 15 * 60 * 1000L
    const val FOCUSES_PER_LONG_BREAK = 4

    /** How long an ended interval is kept into a new day, so a break earned at 23:58 can be taken. */
    const val KEEP_INTO_NEW_DAY_MS = 60 * 60 * 1000L
}

enum class PomodoroPhase {
    /** Nothing running; the next start is a fresh focus interval. */
    READY,
    FOCUS_RUNNING,

    /** Focus reached zero: it is counted, and the tool waits for the user. */
    FOCUS_DONE,
    BREAK_RUNNING,

    /** Break reached zero: waiting for the user to start the next focus interval. */
    BREAK_DONE,
}

/**
 * The Pomodoro cycle: focus, break, and a long break after every fourth focus.
 *
 * Time is wall-clock time. The state holds the instant the interval started and its length;
 * what is left is always worked out from a caller-supplied "now", so it survives the tool being
 * closed. Nothing starts by itself: [advance] only moves a running interval to done.
 *
 * Actions that don't fit the current phase change nothing.
 */
data class PomodoroCycle(
    val phase: PomodoroPhase = PomodoroPhase.READY,
    val startedAtMs: Long = 0L,
    val durationMs: Long = 0L,
    /** Focus intervals done today; [startNewDay] clears it. */
    val completedFocuses: Int = 0,
    /** When the last counted focus ended, which is the day the count belongs to. */
    val lastFocusAtMs: Long = 0L,
    /** The user has dismissed the alert for the interval that just ended. */
    val alertDismissed: Boolean = false,
) {
    val endsAtMs: Long get() = startedAtMs + durationMs

    val isRunning: Boolean
        get() = phase == PomodoroPhase.FOCUS_RUNNING || phase == PomodoroPhase.BREAK_RUNNING

    val isDone: Boolean
        get() = phase == PomodoroPhase.FOCUS_DONE || phase == PomodoroPhase.BREAK_DONE

    /** An interval ended and the user hasn't dealt with it yet. */
    val isAlerting: Boolean get() = isDone && !alertDismissed

    /** The break that follows the latest focus. */
    val breakIsLong: Boolean
        get() = completedFocuses > 0 &&
            completedFocuses % PomodoroDurations.FOCUSES_PER_LONG_BREAK == 0

    val breakDurationMs: Long
        get() = if (breakIsLong) PomodoroDurations.LONG_BREAK_MS else PomodoroDurations.SHORT_BREAK_MS

    /** Never more than the full length, even if the phone's clock is set back. */
    fun remainingMs(nowMs: Long): Long = (endsAtMs - nowMs).coerceIn(0L, durationMs)

    /** Time since the interval ended. Display only: it never shortens the next interval. */
    fun sinceDoneMs(nowMs: Long): Long = (nowMs - endsAtMs).coerceAtLeast(0L)

    fun advance(nowMs: Long): PomodoroCycle = when {
        !isRunning || nowMs < endsAtMs -> this
        phase == PomodoroPhase.FOCUS_RUNNING ->
            copy(
                phase = PomodoroPhase.FOCUS_DONE,
                completedFocuses = completedFocuses + 1,
                lastFocusAtMs = endsAtMs,
            )
        else -> copy(phase = PomodoroPhase.BREAK_DONE)
    }

    fun startFocus(nowMs: Long): PomodoroCycle = when (phase) {
        PomodoroPhase.READY, PomodoroPhase.BREAK_DONE -> copy(
            phase = PomodoroPhase.FOCUS_RUNNING,
            startedAtMs = nowMs,
            durationMs = PomodoroDurations.FOCUS_MS,
            alertDismissed = false,
        )
        else -> this
    }

    fun startBreak(nowMs: Long): PomodoroCycle = when (phase) {
        PomodoroPhase.FOCUS_DONE -> copy(
            phase = PomodoroPhase.BREAK_RUNNING,
            startedAtMs = nowMs,
            durationMs = breakDurationMs,
            alertDismissed = false,
        )
        else -> this
    }

    /** Ends a break early, or passes on it, and waits for the user to start the next focus. */
    fun skipBreak(): PomodoroCycle = when (phase) {
        PomodoroPhase.FOCUS_DONE, PomodoroPhase.BREAK_RUNNING -> ready()
        else -> this
    }

    /** Gives up the running focus. It doesn't count, and there is no pause. */
    fun stopFocus(): PomodoroCycle = when (phase) {
        PomodoroPhase.FOCUS_RUNNING -> ready()
        else -> this
    }

    fun dismissAlert(): PomodoroCycle = if (isDone) copy(alertDismissed = true) else this

    /**
     * Starts the count and the cycle afresh once the day of the last focus is over. A running
     * interval is never cut short, and one that has just ended keeps its break for a while.
     */
    fun startNewDay(nowMs: Long, zone: ZoneId): PomodoroCycle {
        val countIsFromToday = completedFocuses == 0 || dayOf(lastFocusAtMs, zone) == dayOf(nowMs, zone)
        return when {
            countIsFromToday || phase == PomodoroPhase.BREAK_RUNNING -> this
            phase == PomodoroPhase.FOCUS_RUNNING -> copy(completedFocuses = 0, lastFocusAtMs = 0L)
            isDone && sinceDoneMs(nowMs) < PomodoroDurations.KEEP_INTO_NEW_DAY_MS -> this
            else -> PomodoroCycle()
        }
    }

    private fun dayOf(ms: Long, zone: ZoneId) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    /** Clears the count by hand. Not offered while an interval runs. */
    fun reset(): PomodoroCycle = if (isRunning) this else PomodoroCycle()

    private fun ready() =
        PomodoroCycle(completedFocuses = completedFocuses, lastFocusAtMs = lastFocusAtMs)
}
