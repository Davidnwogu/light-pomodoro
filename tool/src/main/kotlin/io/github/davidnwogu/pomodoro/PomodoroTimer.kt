package io.github.davidnwogu.pomodoro

import java.time.ZoneId
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class PomodoroAction { START_FOCUS, START_BREAK, SKIP_BREAK, STOP, DISMISS, RESET }

/** The one alarm the tool ever has: the end of the running interval. */
interface IntervalAlarm {
    /** Replaces any earlier alarm. False if the phone refused it. */
    fun schedule(atMs: Long, title: String, text: String): Boolean

    /** Drops a pending alarm and dismisses one that is already showing. */
    fun cancel()
}

/** Keeps the cycle, its saved copy and the alarm in step. */
class PomodoroTimer(
    private val store: CycleStore,
    private val alarm: IntervalAlarm,
    private val settings: suspend () -> PomodoroSettings,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val now: () -> Long,
) {
    private val mutex = Mutex()
    private var cycle: PomodoroCycle? = null

    /** Whether the running interval has an alarm behind it. */
    var alarmRefused = false
        private set

    /** The cycle as of now, loading it on first use. */
    suspend fun current(): PomodoroCycle = mutex.withLock { catchUp() }

    /**
     * Call when the tool comes to the front. Also puts the alarm right, in case the process died
     * between saving and scheduling, or Android dropped the alarm (it does on a force stop).
     */
    suspend fun resume(): PomodoroCycle = mutex.withLock {
        val current = catchUp()
        when {
            current.isRunning -> scheduleEnd(current)
            !current.isAlerting -> alarm.cancel()
        }
        current
    }

    suspend fun perform(action: PomodoroAction): PomodoroCycle = withContext(NonCancellable) {
        // Not cancellable: leaving the tool right after a tap must not lose half of it.
        mutex.withLock { performLocked(action) }
    }

    private suspend fun performLocked(action: PomodoroAction): PomodoroCycle {
        // Catch up first, so an interval that just reached zero counts before the action.
        val before = catchUp()
        val after = when (action) {
            PomodoroAction.START_FOCUS -> before.startFocus(now())
            PomodoroAction.START_BREAK -> before.startBreak(now())
            PomodoroAction.SKIP_BREAK -> skipBreak(before)
            PomodoroAction.STOP -> before.stopFocus()
            PomodoroAction.DISMISS -> before.dismissAlert()
            PomodoroAction.RESET -> before.reset()
        }.startNewDay(now(), zone())
        if (after != before) {
            // Saved before the alarm is touched: a crash in between is repaired by resume().
            save(after)
            alarm.cancel()
            alarmRefused = false
            if (after.isRunning) scheduleEnd(after)
        }
        return after
    }

    private suspend fun skipBreak(before: PomodoroCycle): PomodoroCycle {
        val skipped = before.skipBreak()
        val startNow = skipped != before && settings()[PomodoroOption.START_AFTER_SKIP]
        return if (startNow) skipped.startFocus(now()) else skipped
    }

    private suspend fun catchUp(): PomodoroCycle {
        val loaded = cycle ?: store.load().also { cycle = it }
        // Counts a focus that ended yesterday before starting the new day without it.
        val current = midnightAware(loaded).startNewDay(now(), zone())
        if (current != loaded) {
            save(current)
            // A new day also ends an alert nobody dismissed.
            if (current.phase == PomodoroPhase.READY) alarm.cancel()
        }
        return current
    }

    /**
     * A focus that ran past midnight counts for the day it ended, whether or not the tool was open
     * at midnight.
     */
    private fun midnightAware(loaded: PomodoroCycle): PomodoroCycle {
        if (loaded.phase != PomodoroPhase.FOCUS_RUNNING) return loaded.advance(now())
        val end = minOf(now(), loaded.endsAtMs)
        return loaded.startNewDay(end, zone()).advance(now())
    }

    private suspend fun save(next: PomodoroCycle) {
        store.save(next)
        cycle = next
    }

    private fun scheduleEnd(running: PomodoroCycle) {
        val message = AlertMessage.forEndOf(running)
        alarmRefused = !alarm.schedule(running.endsAtMs, message.title, message.text)
    }
}

data class AlertMessage(val title: String, val text: String) {
    companion object {
        fun forEndOf(running: PomodoroCycle): AlertMessage =
            if (running.phase == PomodoroPhase.FOCUS_RUNNING) {
                AlertMessage("Focus done", "Time for a break")
            } else {
                AlertMessage("Break done", "Ready for the next focus")
            }
    }
}
